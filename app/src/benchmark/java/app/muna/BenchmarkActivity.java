package app.muna;

import android.os.Build;
import android.os.Handler;
import android.view.*;
import android.widget.ListView;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.Arrays;
import java.util.Locale;

public final class BenchmarkActivity extends MainActivity {
    private final Handler timer = new Handler(android.os.Looper.getMainLooper());
    private final StringBuilder report = new StringBuilder();
    private final long[] saves = new long[30];
    private final long[] frames = new long[4096];
    private VaultWork run;
    private int count, missed, lost;
    private Window.OnFrameMetricsAvailableListener listener;

    @Override void unlocked(VaultWork active, VaultSession.Snapshot ignored) {
        if (!getPackageName().equals("app.muna.benchmark") || Build.VERSION.SDK_INT < 31) {
            lock("Requires Muna Benchmark on Android 12 or newer.");
            return;
        }
        run = active;
        report.setLength(0);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        load(100);
    }

    @Override void endSession() {
        run = null;
        timer.removeCallbacksAndMessages(null);
        stopFrames();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.endSession();
    }

    @Override protected void onStop() {
        if (run != null) lock("Run interrupted. Unlock to restart.");
        super.onStop();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        return run != null || super.dispatchTouchEvent(event);
    }

    private void load(int size) {
        run.submit(session -> {
            session.restore(Fixtures.document(size));
            if (session.records().rows.length != size) throw new IllegalStateException();
            return new VaultSession.Snapshot(session);
        }, loaded -> {
            tabIndex = 0;
            super.unlocked(run, loaded);
            if (run == null) return;
            ListView home = findViewById(R.id.dates);
            // Leap-day birthdays sort ahead of the edited event.
            home.setSelection(1 + size / 4);
            report.append(size).append(" records\n");
            timer.postDelayed(() -> edit(size, -5), 500);
        }, () -> lock("Synthetic data setup failed."));
    }

    private void edit(int size, int sample) {
        JSONObject draft = new JSONObject();
        try {
            draft.put("title", "Event " + (sample + 5)).put("date", "2099-01-01");
        } catch (org.json.JSONException e) { throw new AssertionError(e); }
        VaultWork current = run;
        long start = System.nanoTime();
        submit(1, draft, () -> {
            View root = getWindow().getDecorView();
            root.getViewTreeObserver().registerFrameCommitCallback(() -> {
                if (run != current) return;
                if (sample >= 0) saves[sample] = System.nanoTime() - start;
                if (sample + 1 < saves.length) edit(size, sample + 1);
                else {
                    summarize("Save", saves, saves.length);
                    scroll(size, 0);
                }
            });
            root.invalidate();
        }, () -> lock("Synthetic save failed."));
    }

    private void summarize(String label, long[] values, int n) {
        Arrays.sort(values, 0, n);
        double median = (values[(n-1)/2] + values[n/2]) / 2e6;
        report.append(String.format(Locale.US, "%s median/p95 %.2f/%.2f ms\n", label, median,
                values[(95*n-1)/100] / 1e6));
    }

    private void stopFrames() {
        if (listener != null) getWindow().removeOnFrameMetricsAvailableListener(listener);
        listener = null;
    }

    private void scroll(int size, int tab) {
        ((ViewGroup)findViewById(R.id.tab_bar)).getChildAt(tab).performClick();
        ListView list = findViewById(tab == 0 ? R.id.dates : R.id.contacts);
        timer.postDelayed(() -> {
            count = missed = lost = 0;
            listener = (window, metrics, dropped) -> {
                long duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION);
                long deadline = metrics.getMetric(FrameMetrics.DEADLINE);
                lost += dropped;
                if (duration <= 0 || deadline <= 0 || count == frames.length) { lost++; return; }
                frames[count++] = duration;
                if (duration > deadline) missed++;
            };
            getWindow().addOnFrameMetricsAvailableListener(listener, timer);
            move(list, size, tab, 0);
        }, 500);
    }

    private void move(ListView list, int size, int tab, int seconds) {
        if (seconds < 10) {
            int direction = seconds % 2 == 0 ? 1 : -1;
            list.smoothScrollBy(direction * list.getHeight() * 2, 1000);
            timer.postDelayed(() -> move(list, size, tab, seconds + 1), 1000);
            return;
        }
        if (count == 0) { lock("Frame metrics unavailable."); return; }
        summarize(tab == 0 ? "Home" : "Contacts", frames, count);
        report.append(missed).append('/').append(count).append(" late, ").append(lost).append(" missing samples\n");
        if (size == 10000) {
            // Let the last scroll and scrollbar fade finish before sampling.
            timer.postDelayed(() -> {
                count = lost = 0;
                timer.postDelayed(() -> {
                    if (!list.isShown() || !list.hasWindowFocus()) { lock("Idle test interrupted."); return; }
                    report.append(tab == 0 ? "Home" : "Contacts").append(" idle 10s: ")
                            .append(count).append(" frames, ").append(lost).append(" missing samples\n");
                    finishList(size, tab);
                }, 10000);
            }, 2000);
        } else finishList(size, tab);
    }

    private void finishList(int size, int tab) {
        stopFrames();
        if (tab == 0) scroll(size, 1);
        else run.submit(session -> peak(), peak -> {
            report.append("Process peak RSS: ").append(peak).append("\n\n");
            if (size < 10000) load(size * 10);
            else checkBackup();
        }, () -> lock("Memory measurement failed."));
    }

    private void checkBackup() {
        run.submit(session -> {
            byte[] source = Fixtures.document(100);
            byte[] password = "synthetic benchmark".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] file = Backup.seal(source, password);
            if (file == null || !Arrays.equals(source, Backup.open(file, password))) return false;
            if (Backup.open(file, new byte[16]) != null) return false;
            file[file.length - 1] ^= 1;
            return Backup.open(file, password) == null && session.records().rows.length == 10000;
        }, passed -> {
            report.append("Synthetic backup round trip, wrong password, damage: ").append(passed ? "PASS" : "FAIL");
            android.util.Log.i("MunaBenchmark", report.toString());
            lock(report.toString());
        }, () -> lock("Backup checks failed."));
    }

    private static String peak() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("VmHWM:")) return line.substring(6).trim();
            }
        } catch (java.io.IOException ignored) { }
        return "unavailable";
    }
}
