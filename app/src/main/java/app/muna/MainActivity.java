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
import java.time.LocalDate;
import java.util.*;
import javax.crypto.Cipher;

public final class MainActivity extends Activity {
    private static final int METHODS = BiometricManager.Authenticators.BIOMETRIC_STRONG
            | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
    private static final long TIMEOUT = 60_000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable expire = () -> lock("");
    private VaultWork work;
    private VaultSession.Snapshot snapshot;
    private boolean savingDate;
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
            else refreshDay();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(null);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setDecorFitsSystemWindows(false);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(changes, filter);
        lock("");
    }

    private void endSession() {
        if (work != null) work.close();
        work = null;
        snapshot = null;
        savingDate = false;
        CancellationSignal previous = prompt;
        prompt = null;
        if (previous != null) previous.cancel();
        dismissDialogs();
        selected = null;
        handler.removeCallbacks(expire);
    }

    private void lock(String message) {
        endSession();
        tabIndex = 0;
        display(R.layout.locked);
        ((TextView)findViewById(R.id.status)).setText(message);
        findViewById(R.id.unlock).setOnClickListener(v -> unlock());
    }

    private void unlock() {
        if (work != null) return;
        if (getSystemService(BiometricManager.class).canAuthenticate(METHODS) != BiometricManager.BIOMETRIC_SUCCESS) {
            lock("Set up a device screen lock in Android settings, then try again.");
            return;
        }
        findViewById(R.id.unlock).setEnabled(false);
        work = new VaultWork(new VaultSession(getNoBackupFilesDir()), getMainExecutor());
        work.submit(VaultSession::prepare, this::authenticate,
                () -> lock("Could not unlock the vault. Check your device screen lock and try again."));
    }

    private boolean inactive() {
        return stoppedAt != 0 || getSystemService(KeyguardManager.class).isDeviceLocked();
    }

    private void authenticate(Cipher cipher) {
        if (inactive()) { lock(""); return; }
        CancellationSignal attempt = new CancellationSignal();
        try {
            BiometricPrompt systemPrompt = new BiometricPrompt.Builder(this).setTitle(getString(R.string.unlock))
                    .setAllowedAuthenticators(METHODS).build();
            prompt = attempt;
            systemPrompt.authenticate(new BiometricPrompt.CryptoObject(cipher), attempt, getMainExecutor(),
                    new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationError(int error, CharSequence message) {
                    if (prompt == attempt) lock(message.toString());
                }
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    if (prompt != attempt) return;
                    prompt = null;
                    if (inactive()) { lock(""); return; }
                    work.submit(session -> {
                        session.open(result.getCryptoObject().getCipher());
                        return new VaultSession.Snapshot(session);
                    }, loaded -> {
                        if (inactive()) { lock(""); return; }
                        snapshot = loaded;
                        selected = LocalDate.now();
                        showHome();
                    }, () -> lock("Could not open the vault. Your saved dates were not changed."));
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
        Contacts.render(this, snapshot.records, snapshot.projection);
        renderDates();
    }

    private void chooseDateLabel() {
        ((Button)findViewById(R.id.choose)).setText("Date: " + selected);
    }

    void changeAppearance(String mode, int accent) {
        if (snapshot == null || savingDate) return;
        ScrollView home = findViewById(R.id.home_scroll);
        ViewGroup pages = findViewById(R.id.pages);
        int homeY = home.getScrollY();
        int contactsY = findViewById(R.id.contacts_scroll).getScrollY();
        int settingsY = pages.getChildAt(tabIndex).getScrollY();
        boolean editing = findViewById(R.id.editor).getVisibility() == View.VISIBLE;
        String draft = ((EditText)findViewById(R.id.title)).getText().toString();
        Appearance.save(this, mode, accent);
        showHome();
        if (snapshot == null) return;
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
        if (savingDate || snapshot == null) return;
        EditText input = findViewById(R.id.title);
        String title = input.getText().toString().trim();
        if (title.isEmpty()) { input.setError("Enter a date name"); return; }
        dateSaving(true);
        update(-1, new JSONObject(Map.of("title", title, "date", selected.toString())), saved -> {
            dateSaving(false);
            if (!saved) return;
            input.setText("");
            findViewById(R.id.editor).setVisibility(View.GONE);
            findViewById(R.id.home_scroll).setVisibility(View.VISIBLE);
            findViewById(R.id.add).setVisibility(View.VISIBLE);
        });
        getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    private void dateSaving(boolean busy) {
        savingDate = busy;
        for (int id : new int[]{R.id.title, R.id.choose, R.id.save}) findViewById(id).setEnabled(!busy);
    }

    void update(long id, JSONObject replacement, java.util.function.Consumer<Boolean> done) {
        if (snapshot == null) return;
        work.submit(session -> {
            session.update(id, replacement);
            return new VaultSession.Snapshot(session);
        }, saved -> {
            snapshot = saved;
            Contacts.render(this, saved.records, saved.projection);
            renderDates();
            if (snapshot != null) done.accept(true);
        }, () -> {
            done.accept(false);
            Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show();
        });
    }

    private void refreshDay() {
        if (snapshot == null) return;
        work.submit(session -> {
            session.refreshDay();
            return new VaultSession.Snapshot(session);
        }, refreshed -> {
            if (snapshot.projection == refreshed.projection) return;
            snapshot = refreshed;
            renderDates();
        }, () -> lock("Could not read the saved dates."));
    }

    private void renderDates() {
        LinearLayout list = findViewById(R.id.dates);
        try {
            DateList.render(list, snapshot.records, snapshot.today, snapshot.projection);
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
        else refreshDay();
        stoppedAt = 0;
    }

    @Override protected void onSaveInstanceState(Bundle out) { /* Never serialize private UI. */ }

    @Override protected void onDestroy() {
        endSession();
        unregisterReceiver(changes);
        super.onDestroy();
    }
}
