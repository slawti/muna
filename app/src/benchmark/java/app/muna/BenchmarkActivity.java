package app.muna;

import android.os.Build;
import android.os.Handler;
import android.view.*;
import android.widget.ListView;
import android.widget.EditText;
import android.widget.TextView;
import android.database.DataSetObserver;
import android.os.Debug;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.Arrays;
import java.util.Locale;

public final class BenchmarkActivity extends MainActivity {
    private static final double MIB = 1024.0 * 1024.0;
    private final Handler timer = new Handler(android.os.Looper.getMainLooper());
    private final StringBuilder report = new StringBuilder();
    private final long[] saves = new long[30];
    private final long[][] stages = new long[11][saves.length];
    private final long[] frames = new long[4096];
    private VaultWork run;
    private int count, missed, lost;
    private Window.OnFrameMetricsAvailableListener listener;
    private String lockedMemory;

    private int prepared;
    private long authStart;

    @Override void authenticated() { authStart = System.nanoTime(); }

    @Override void unlocked(VaultWork active, VaultSession.Snapshot loaded) {
        long opened = System.nanoTime();
        if (!getPackageName().equals("app.muna.benchmark") || Build.VERSION.SDK_INT < 31) {
            lock("Requires Muna Benchmark on Android 12 or newer.");
            return;
        }
        run = active;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int size = prepared;
        prepared = 0;
        if (size == 0) {
            report.setLength(0);
            load(100);
            return;
        }
        if (loaded.records.rows.length != size) { lock("Unexpected dataset size."); return; }
        super.unlocked(active, loaded);
        if (run == null) return;
        frame(() -> {
            long end = System.nanoTime();
            if (lockedMemory != null) {
                report.append(lockedMemory);
                lockedMemory = null;
            }
            report.append(String.format(Locale.US, "%d records\nUnlock open + UI = %.2f + %.2f = %.2f ms\n",
                    size, (opened-authStart)/1e6, (end-opened)/1e6, (end-authStart)/1e6));
            report.append(memory("unlock"));
            timer.postDelayed(() -> search(size, 0, 0), 500);
        });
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
            return size;
        }, ready -> {
            prepared = ready;
            lock(ready + " synthetic records ready. Unlock to measure.");
            lockedMemory = memory("lock");
        }, () -> lock("Synthetic data setup failed."));
    }

    private void frame(Runnable done) {
        VaultWork current = run;
        View root = getWindow().getDecorView();
        root.getViewTreeObserver().registerFrameCommitCallback(() -> {
            if (run == current) done.run();
        });
        root.invalidate();
    }

    private void search(int size, int tab, int step) {
        boolean contacts = tab == 1;
        ListView list = findViewById(contacts ? R.id.contacts : R.id.dates);
        EditText input = findViewById(contacts ? R.id.search_contacts : R.id.search_dates);
        RecordList adapter = (RecordList)list.getAdapter();
        String query = new String[]{"s", "synthetic", "absent", ""}[step];
        Runnable timeout = () -> lock("Search timed out.");
        timer.postDelayed(timeout, 10000);
        long[] text = new long[1];
        long start = System.nanoTime();
        adapter.registerDataSetObserver(new DataSetObserver() {
            @Override public void onChanged() {
                adapter.unregisterDataSetObserver(this);
                long filtered = System.nanoTime();
                frame(() -> {
                    long end = System.nanoTime();
                    timer.removeCallbacks(timeout);
                    int expected = contacts ? size/2 : size*3/4;
                    if (step == 2) expected = 0;
                    else if (!contacts && step != 3) expected--;
                    ListRows rows = adapter.rows;
                    int actual = rows.count - rows.first - (rows.past >= 0 ? 1 : 0);
                    if (actual != expected || !query.contentEquals(input.getText()) || text[0] == 0) {
                        lock("Unexpected search result."); return;
                    }
                    report.append(String.format(Locale.US, "%s %s text/data/frame %.2f/%.2f/%.2f ms\n",
                            contacts ? "Contacts" : "Home", new String[]{"first", "warm", "empty", "clear"}[step],
                            (text[0]-start)/1e6, (filtered-start)/1e6, (end-start)/1e6));
                    if (step == 0 && !contacts) report.append(memory("first search"));
                    if (step < 3) search(size, tab, step+1);
                    else {
                        ((ViewGroup)findViewById(R.id.tab_bar)).getChildAt(1-tab).performClick();
                        if (!contacts) timer.postDelayed(() -> search(size, 1, 0), 500);
                        else {
                            // Leap-day birthdays sort ahead of the edited event.
                            ((ListView)findViewById(R.id.dates)).setSelection(1 + size / 4);
                            timer.postDelayed(() -> edit(size, -5), 500);
                        }
                    }
                });
            }
        });
        frame(() -> text[0] = System.nanoTime());
        input.setText(query);
    }

    private void edit(int size, int sample) {
        JSONObject draft = new JSONObject();
        try {
            draft.put("title", "Event " + (sample + 5)).put("date", "2099-01-01");
        } catch (org.json.JSONException e) { throw new AssertionError(e); }
        VaultWork current = run;
        // Slot zero is a Rust duration. Other slots are Java monotonic timestamps.
        long[] timing = new long[10];
        long start = System.nanoTime();
        submit(1, draft, () -> {
            View root = getWindow().getDecorView();
            root.getViewTreeObserver().registerFrameCommitCallback(() -> {
                if (run != current) return;
                if (sample >= 0) {
                    long end = System.nanoTime();
                    saves[sample] = end - start;
                    stages[0][sample] = timing[0];
                    stages[1][sample] = timing[1] - start;
                    for (int i = 2; i <= 9; i++) stages[i][sample] = timing[i] - timing[i-1];
                    stages[3][sample] -= timing[0];
                    stages[10][sample] = end - timing[9];
                }
                if (sample + 1 < saves.length) edit(size, sample + 1);
                else {
                    summarize("Save", saves, saves.length);
                    report.append("Median ms Rust/queue/setup/JNI/decode/encrypt/write/sync/verify/move/UI:");
                    for (long[] stage : stages) {
                        Arrays.sort(stage);
                        report.append(String.format(Locale.US, " %.2f", (stage[14]+stage[15])/2e6));
                    }
                    report.append('\n');
                    report.append(memory("save"));
                    scroll(size, 0);
                }
            });
            root.invalidate();
        }, () -> lock("Synthetic save failed."), timing);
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
                    report.append(memory(tab == 0 ? "idle Home" : "idle Contacts"));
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
            lock("");
            report.append(memory("lock"));
            ((TextView)findViewById(R.id.status)).setText(report.toString());
            android.util.Log.i("MunaBenchmark", report.toString());
        }, () -> lock("Backup checks failed."));
    }

    private static String memory(String point) {
        Runtime runtime = Runtime.getRuntime();
        long javaUsed = runtime.totalMemory() - runtime.freeMemory();
        long nativeAllocated = Debug.getNativeHeapAllocatedSize();
        long[] rss = status("VmRSS:", "VmHWM:");
        Debug.MemoryInfo info = new Debug.MemoryInfo();
        Debug.getMemoryInfo(info);
        return String.format(Locale.US,
                "Memory %s: Java %.1f/%.1f MiB, native %.1f/%.1f MiB, RSS %d kB, peak %d kB, PSS %d kB\n",
                point, javaUsed / MIB, runtime.totalMemory() / MIB,
                nativeAllocated / MIB, Debug.getNativeHeapSize() / MIB,
                rss[0], rss[1], info.getTotalPss());
    }

    private static String peak() {
        long[] rss = status("VmHWM:");
        return rss[0] < 0 ? "unavailable" : rss[0] + " kB";
    }

    private static long[] status(String... keys) {
        long[] values = new long[keys.length];
        Arrays.fill(values, -1);
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                for (int i = 0; i < keys.length; i++) {
                    if (line.startsWith(keys[i])) {
                        String value = line.substring(keys[i].length()).trim();
                        values[i] = Long.parseLong(value.endsWith("kB") ? value.substring(0, value.length() - 2).trim() : value);
                    }
                }
            }
        } catch (java.io.IOException | NumberFormatException ignored) { }
        return values;
    }
}
