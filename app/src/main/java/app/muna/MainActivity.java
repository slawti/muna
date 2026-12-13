package app.muna;

import android.app.*;
import android.content.*;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import javax.crypto.Cipher;

public final class MainActivity extends Activity {
    static { System.loadLibrary("muna_core"); }
    private static native long daysUntil(int today, int event);
    private static final int METHODS = BiometricManager.Authenticators.BIOMETRIC_STRONG
            | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
    private static final long TIMEOUT = 60_000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable expire = () -> lock("");
    private Vault vault;
    private JSONArray dates;
    private LocalDate selected;
    private CancellationSignal prompt;
    private DatePickerDialog picker;
    private long stoppedAt;

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) lock("");
            else if (dates != null) renderDates();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(null);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        vault = new Vault(getNoBackupFilesDir());
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(changes, filter);
        lock("");
    }

    private void lock(String message) {
        if (prompt != null) prompt.cancel();
        prompt = null;
        if (picker != null) picker.dismiss();
        picker = null;
        dates = null;
        selected = null;
        vault.close();
        handler.removeCallbacks(expire);
        setContentView(R.layout.locked);
        ((TextView)findViewById(R.id.status)).setText(message);
        findViewById(R.id.unlock).setOnClickListener(v -> unlock());
    }

    private void unlock() {
        if (getSystemService(BiometricManager.class).canAuthenticate(METHODS) != BiometricManager.BIOMETRIC_SUCCESS) {
            lock("Set up a device screen lock in Android settings, then try again.");
            return;
        }
        CancellationSignal attempt = new CancellationSignal();
        try {
            Cipher cipher = vault.prepare();
            BiometricPrompt systemPrompt = new BiometricPrompt.Builder(this).setTitle(getString(R.string.unlock))
                    .setAllowedAuthenticators(METHODS).build();
            prompt = attempt;
            findViewById(R.id.unlock).setEnabled(false);
            systemPrompt.authenticate(new BiometricPrompt.CryptoObject(cipher), attempt, getMainExecutor(),
                    new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationError(int error, CharSequence message) {
                    if (prompt == attempt) lock(message.toString());
                }
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    if (prompt != attempt) return;
                    prompt = null;
                    if (getSystemService(KeyguardManager.class).isDeviceLocked() || stoppedAt != 0) {
                        lock("");
                        return;
                    }
                    try {
                        byte[] data = vault.open(result.getCryptoObject().getCipher());
                        try { dates = new JSONArray(new String(data, StandardCharsets.UTF_8)); }
                        finally { Arrays.fill(data, (byte)0); }
                        showHome();
                    } catch (Exception e) { lock("Could not open the vault. Your saved dates were not changed."); }
                }
            });
        } catch (Exception e) { lock("Could not unlock the vault. Check your device screen lock and try again."); }
    }

    private void showHome() {
        setContentView(R.layout.home);
        selected = LocalDate.now();
        chooseDateLabel();
        findViewById(R.id.add).setOnClickListener(button -> {
            button.setVisibility(android.view.View.GONE);
            findViewById(R.id.editor).setVisibility(android.view.View.VISIBLE);
            findViewById(R.id.title).requestFocus();
        });
        findViewById(R.id.choose).setOnClickListener(v -> {
            picker = new DatePickerDialog(this, (view, year, month, day) -> {
                selected = LocalDate.of(year, month + 1, day);
                chooseDateLabel();
            }, selected.getYear(), selected.getMonthValue() - 1, selected.getDayOfMonth());
            picker.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            picker.show();
        });
        findViewById(R.id.save).setOnClickListener(v -> save());
        findViewById(R.id.lock).setOnClickListener(v -> lock(""));
        renderDates();
    }

    private void chooseDateLabel() {
        ((Button)findViewById(R.id.choose)).setText("Date: " + selected);
    }

    private void save() {
        EditText input = findViewById(R.id.title);
        String title = input.getText().toString().trim();
        if (title.isEmpty()) { input.setError("Enter a date name"); return; }
        try {
            JSONArray next = new JSONArray(dates.toString());
            next.put(new JSONObject().put("title", title).put("date", selected.toString()));
            byte[] data = next.toString().getBytes(StandardCharsets.UTF_8);
            try { vault.save(data); } finally { Arrays.fill(data, (byte)0); }
            dates = next;
            input.setText("");
            findViewById(R.id.editor).setVisibility(android.view.View.GONE);
            findViewById(R.id.add).setVisibility(android.view.View.VISIBLE);
            renderDates();
        } catch (Exception e) { Toast.makeText(this, "Could not save the date. Try again.", Toast.LENGTH_LONG).show(); }
    }

    private void renderDates() {
        LinearLayout list = findViewById(R.id.dates);
        list.removeAllViews();
        int today = Math.toIntExact(LocalDate.now().toEpochDay());
        TreeMap<Long,List<String>> sorted = new TreeMap<>();
        try {
            for (int i = 0; i < dates.length(); i++) {
                JSONObject record = dates.getJSONObject(i);
                LocalDate day = LocalDate.parse(record.getString("date"));
                long remaining = daysUntil(today, Math.toIntExact(day.toEpochDay()));
                sorted.computeIfAbsent(remaining, n -> new ArrayList<>()).add(record.getString("title") + " · " + day);
            }
        } catch (Exception e) { lock("Could not read the saved dates."); return; }
        if (sorted.tailMap(0L).isEmpty()) row(list, "No upcoming dates");
        sorted.tailMap(0L).forEach((n, names) -> names.forEach(name -> row(list,
                (n == 0 ? "Today" : n == 1 ? "1 day left" : n + " days left") + " — " + name)));
        if (!sorted.headMap(0L).isEmpty()) row(list, "Past");
        sorted.headMap(0L, false).descendingMap().values().forEach(names -> names.forEach(name -> row(list, name)));
    }

    private void row(LinearLayout list, String text) {
        TextView view = new TextView(this);
        view.setTextAppearance(R.style.Entry);
        view.setText(text);
        list.addView(view);
    }

    @Override protected void onStop() {
        super.onStop();
        stoppedAt = SystemClock.elapsedRealtime();
        handler.postDelayed(expire, TIMEOUT);
    }

    @Override protected void onStart() {
        super.onStart();
        handler.removeCallbacks(expire);
        if ((stoppedAt != 0 && SystemClock.elapsedRealtime() - stoppedAt >= TIMEOUT)
                || getSystemService(KeyguardManager.class).isDeviceLocked()) lock("");
        else if (dates != null) renderDates();
        stoppedAt = 0;
    }

    @Override protected void onSaveInstanceState(Bundle out) { /* Never serialize private UI. */ }

    @Override protected void onDestroy() {
        unregisterReceiver(changes);
        handler.removeCallbacks(expire);
        if (prompt != null) prompt.cancel();
        prompt = null;
        vault.close();
        super.onDestroy();
    }
}
