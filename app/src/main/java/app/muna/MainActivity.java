package app.muna;

import android.app.*;
import android.content.*;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.*;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import javax.crypto.Cipher;

public final class MainActivity extends Activity {
    static { System.loadLibrary("muna_core"); }
    static native long daysUntil(int today, int event);
    private static final int METHODS = BiometricManager.Authenticators.BIOMETRIC_STRONG
            | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
    private static final long TIMEOUT = 60_000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable expire = () -> lock("");
    private Vault vault;
    private JSONArray dates;
    private LocalDate selected;
    private CancellationSignal prompt;
    private final List<Dialog> dialogs = new ArrayList<>();
    private long stoppedAt;
    int tabIndex;

    private void display(int layout) {
        Appearance palette = Appearance.read(this);
        Context themed = palette.themedContext(this);
        View screen = LayoutInflater.from(themed).inflate(layout, null);
        screen.setBackgroundColor(palette.background);
        getWindow().setBackgroundDrawable(new ColorDrawable(palette.background));
        setContentView(screen);
        int bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(palette.mode.equals("light") ? bars : 0, bars);
        ((ImageView)screen.findViewById(R.id.brand_mark)).setImageTintList(ColorStateList.valueOf(palette.accentText));
        for (int id : new int[]{R.id.unlock, R.id.add, R.id.save}) {
            Button button = screen.findViewById(id);
            if (button != null) {
                button.setBackgroundTintList(ColorStateList.valueOf(palette.accent));
                button.setTextColor(palette.onAccent);
            }
        }
        Button lock = screen.findViewById(R.id.lock);
        if (lock != null) lock.setTextColor(palette.accentText);
    }

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) lock("");
            else if (dates != null) renderDates();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(null);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setDecorFitsSystemWindows(false);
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
        dismissDialogs();
        dates = null;
        selected = null;
        vault.close();
        handler.removeCallbacks(expire);
        tabIndex = 0;
        display(R.layout.locked);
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
                        selected = LocalDate.now();
                        showHome();
                    } catch (Exception e) { lock("Could not open the vault. Your saved dates were not changed."); }
                }
            });
        } catch (Exception e) { lock("Could not unlock the vault. Check your device screen lock and try again."); }
    }

    void showSecure(Dialog dialog) {
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d -> dialogs.remove(dialog));
        dialogs.add(dialog);
        dialog.show();
    }

    private void dismissDialogs() {
        for (Dialog dialog : new ArrayList<>(dialogs)) dialog.dismiss();
        dialogs.clear();
    }

    private void showHome() {
        display(R.layout.home);
        TabShell.bind(this, tabIndex);
        chooseDateLabel();
        findViewById(R.id.add).setOnClickListener(button -> {
            button.setVisibility(android.view.View.GONE);
            findViewById(R.id.home_scroll).setVisibility(android.view.View.GONE);
            findViewById(R.id.editor).setVisibility(android.view.View.VISIBLE);
            findViewById(R.id.title).requestFocus();
        });
        findViewById(R.id.choose).setOnClickListener(v -> {
            showSecure(new DatePickerDialog(v.getContext(), (view, year, month, day) -> {
                selected = LocalDate.of(year, month + 1, day);
                chooseDateLabel();
            }, selected.getYear(), selected.getMonthValue() - 1, selected.getDayOfMonth()));
        });
        findViewById(R.id.save).setOnClickListener(v -> save());
        findViewById(R.id.lock).setOnClickListener(v -> lock(""));
        Contacts.render(this, dates);
        renderDates();
    }

    private void chooseDateLabel() {
        ((Button)findViewById(R.id.choose)).setText("Date: " + selected);
    }

    void changeAppearance(String mode, int accent) {
        if (dates == null) return;
        ScrollView home = findViewById(R.id.home_scroll);
        ViewGroup pages = findViewById(R.id.pages);
        int homeY = home.getScrollY();
        int contactsY = findViewById(R.id.contacts_scroll).getScrollY();
        int settingsY = pages.getChildAt(tabIndex).getScrollY();
        boolean editing = findViewById(R.id.editor).getVisibility() == View.VISIBLE;
        String draft = ((EditText)findViewById(R.id.title)).getText().toString();
        Appearance.save(this, mode, accent);
        showHome();
        if (dates == null) return;
        if (editing) {
            findViewById(R.id.add).setVisibility(View.GONE);
            findViewById(R.id.home_scroll).setVisibility(View.GONE);
            findViewById(R.id.editor).setVisibility(View.VISIBLE);
            ((EditText)findViewById(R.id.title)).setText(draft);
        }
        restoreScroll(findViewById(R.id.home_scroll), homeY);
        restoreScroll(findViewById(R.id.contacts_scroll), contactsY);
        ViewGroup newPages = findViewById(R.id.pages);
        restoreScroll(newPages.getChildAt(tabIndex), settingsY);
    }

    private void restoreScroll(View view, int y) {
        if (y == 0) return;
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (b <= t) return;
                v.removeOnLayoutChangeListener(this);
                v.scrollTo(0, y);
            }
        });
    }

    private void save() {
        EditText input = findViewById(R.id.title);
        String title = input.getText().toString().trim();
        if (title.isEmpty()) { input.setError("Enter a date name"); return; }
        if (!update(-1, new JSONObject(Map.of("title", title, "date", selected.toString())))) return;
        getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.setText("");
        findViewById(R.id.editor).setVisibility(View.GONE);
        findViewById(R.id.home_scroll).setVisibility(View.VISIBLE);
        findViewById(R.id.add).setVisibility(View.VISIBLE);
    }

    boolean update(int index, JSONObject replacement) {
        if (dates == null) return false;
        try {
            JSONArray next = new JSONArray(dates.toString());
            if (index == -1) next.put(replacement);
            else if (replacement == null) next.remove(index);
            else next.put(index, replacement);
            byte[] data = next.toString().getBytes(StandardCharsets.UTF_8);
            try { vault.save(data); } finally { Arrays.fill(data, (byte)0); }
            dates = next;
        } catch (Exception e) {
            Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show();
            return false;
        }
        Contacts.render(this, dates);
        renderDates();
        return dates != null;
    }

    private void renderDates() {
        LinearLayout list = findViewById(R.id.dates);
        int today = Math.toIntExact(LocalDate.now().toEpochDay());
        try {
            DateList.render(list, dates, today);
        } catch (Exception e) { lock("Could not read the saved dates."); }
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
        dismissDialogs();
        unregisterReceiver(changes);
        handler.removeCallbacks(expire);
        if (prompt != null) prompt.cancel();
        prompt = null;
        vault.close();
        super.onDestroy();
    }
}
