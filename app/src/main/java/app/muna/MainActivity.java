package app.muna;

import android.app.*;
import android.content.*;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.*;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import javax.crypto.Cipher;

public class MainActivity extends Activity {
    private static final int METHODS = BiometricManager.Authenticators.BIOMETRIC_STRONG
            | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
    private static final long TIMEOUT = 60_000;
    private static final int EXPORT_FILE = 1, RESTORE_FILE = 2;
    private static final int MAX_BACKUP = 20 * 1024 * 1024 + 62;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable expire = () -> lock("");
    private VaultWork work;
    private VaultSession.Snapshot snapshot;
    private Editors editors;
    private CancellationSignal prompt;
    private byte[] pendingExport;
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
        for (int id : new int[]{R.id.unlock}) {
            Button button = screen.findViewById(id);
            if (button != null) {
                button.setBackgroundTintList(ColorStateList.valueOf(palette.accent));
                button.setTextColor(palette.onAccent);
            }
        }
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
        filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(changes, filter);
        lock("");
    }

    void endSession() {
        if (work != null) work.close();
        work = null;
        snapshot = null;
        if (pendingExport != null) Arrays.fill(pendingExport, (byte)0);
        pendingExport = null;
        if (editors != null) editors.close();
        editors = null;
        CancellationSignal previous = prompt;
        prompt = null;
        if (previous != null) previous.cancel();
        handler.removeCallbacks(expire);
    }

    final void lock(String message) {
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
                    MainActivity.this.authenticated();
                    prompt = null;
                    if (inactive()) { lock(""); return; }
                    work.submit(session -> {
                        session.open(result.getCryptoObject().getCipher());
                        return new VaultSession.Snapshot(session);
                    }, loaded -> {
                        if (inactive()) { lock(""); return; }
                        editors = new Editors(MainActivity.this);
                        unlocked(work, loaded);
                    }, () -> lock("Could not open the vault. Your saved dates were not changed."));
                }
            });
        } catch (Exception e) { lock("Could not unlock the vault. Check your device screen lock and try again."); }
    }

    @Override public void onBackPressed() {
        if (snapshot == null || !TabShell.back(this)) super.onBackPressed();
    }

    void authenticated() { }

    void unlocked(VaultWork active, VaultSession.Snapshot loaded) {
        snapshot = loaded;
        showHome();
        if (loaded.newVault) editors.welcome();
    }

    private void showHome() {
        display(R.layout.home);
        TabShell.bind(this, tabIndex);
        ColorStateList tint = ColorStateList.valueOf(Appearance.read(this).accentText);
        for (int id : new int[]{R.id.add, R.id.add_contact}) ((ImageButton)findViewById(id)).setImageTintList(tint);
        findViewById(R.id.add).setOnClickListener(v -> editors.date(null));
        findViewById(R.id.add_contact).setOnClickListener(v -> editors.contact(null));
        search(R.id.search_dates, R.id.dates);
        search(R.id.search_contacts, R.id.contacts);
        renderLists();
    }

    private void search(int field, int list) {
        EditText input = findViewById(field);
        ListView target = findViewById(list);
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(input.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setTextColor(Appearance.read(this).ink);
        input.setHintTextColor(Appearance.read(this).muted);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                RecordList adapter = (RecordList) target.getAdapter();
                if (work != null && adapter != null) adapter.setQuery(target, work, s.toString());
            }
        });
    }

    void changeAppearance(String mode, int accent) {
        if (snapshot == null) return;
        ListView home = findViewById(R.id.dates);
        ListView contacts = findViewById(R.id.contacts);
        Parcelable homeState = home.onSaveInstanceState();
        Parcelable contactsState = contacts.onSaveInstanceState();
        Appearance.save(this, mode, accent);
        showHome();
        if (snapshot == null) return;
        ((ListView)findViewById(R.id.dates)).onRestoreInstanceState(homeState);
        ((ListView)findViewById(R.id.contacts)).onRestoreInstanceState(contactsState);
    }

    void submit(long id, JSONObject replacement, Runnable success, Runnable failure) {
        submit(id, replacement, success, failure, null);
    }

    void submit(long id, JSONObject replacement, Runnable success, Runnable failure, long[] timing) {
        if (snapshot == null) return;
        work.submit(session -> {
            session.update(id, replacement, timing);
            return new VaultSession.Snapshot(session);
        }, saved -> {
            snapshot = saved;
            renderLists();
            if (snapshot != null) success.run();
        }, () -> {
            failure.run();
            Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show();
        });
    }

    void startExport() {
        if (snapshot != null) editors.exportPassword();
    }

    void startRestore() {
        if (snapshot == null) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, RESTORE_FILE);
    }

    void exportBackup(byte[] password) {
        if (snapshot == null) { Arrays.fill(password, (byte)0); return; }
        work.submit(session -> {
            byte[] document = session.documentCopy();
            try { return Backup.seal(document, password); }
            finally {
                Arrays.fill(document, (byte)0);
                Arrays.fill(password, (byte)0);
            }
        }, sealed -> {
            if (sealed == null) { toast(R.string.backup_failed); return; }
            pendingExport = sealed;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_TITLE, "muna-" + LocalDate.now() + ".muna");
            startActivityForResult(intent, EXPORT_FILE);
        }, () -> toast(R.string.backup_failed));
    }

    void restoreBackup(byte[] file, byte[] password) {
        if (snapshot == null) {
            Arrays.fill(file, (byte)0);
            Arrays.fill(password, (byte)0);
            return;
        }
        work.submit(session -> {
            byte[] document;
            try { document = Backup.open(file, password); }
            finally {
                Arrays.fill(file, (byte)0);
                Arrays.fill(password, (byte)0);
            }
            if (document == null) return null;
            int day = Math.toIntExact(LocalDate.now().toEpochDay());
            int at = java.time.LocalTime.now().toSecondOfDay() / 60;
            Records view = Records.decode(Rules.view(document, day, at));
            if (view == null) return null;
            return new Object[]{document, view.rows.length};
        }, result -> {
            if (result == null) { toast(R.string.backup_wrong_password); return; }
            Object[] parts = (Object[]) result;
            byte[] document = (byte[]) parts[0];
            editors.confirmReplace(snapshot.records.rows.length, (Integer) parts[1],
                    () -> applyRestore(document), () -> Arrays.fill(document, (byte)0));
        }, () -> toast(R.string.backup_failed));
    }

    void clearAll() {
        if (snapshot == null) return;
        editors.confirmClearAll(snapshot.records.rows.length, () -> {
            if (snapshot == null) return;
            work.submit(session -> {
                session.restore("{\"version\":2,\"nextId\":1,\"records\":[]}".getBytes(StandardCharsets.UTF_8));
                return new VaultSession.Snapshot(session);
            }, saved -> {
                snapshot = saved;
                renderLists();
                toast(R.string.clear_done);
            }, () -> toast(R.string.backup_failed));
        });
    }

    private void applyRestore(byte[] document) {
        if (snapshot == null) { Arrays.fill(document, (byte)0); return; }
        work.submit(session -> {
            session.restore(document);
            return new VaultSession.Snapshot(session);
        }, saved -> {
            snapshot = saved;
            renderLists();
            toast(R.string.backup_restored);
        }, () -> {
            Arrays.fill(document, (byte)0);
            toast(R.string.backup_failed);
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request == EXPORT_FILE) {
            byte[] sealed = pendingExport;
            pendingExport = null;
            if (sealed == null) return;
            if (snapshot == null || work == null || result != RESULT_OK || data == null) {
                Arrays.fill(sealed, (byte)0);
                return;
            }
            Uri uri = data.getData();
            work.submit(session -> {
                try (ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "w")) {
                    if (pfd == null) throw new IOException("No output");
                    FileOutputStream out = new FileOutputStream(pfd.getFileDescriptor());
                    out.write(sealed);
                    out.flush();
                    pfd.getFileDescriptor().sync();
                } finally { Arrays.fill(sealed, (byte)0); }
                return null;
            }, ignored -> toast(R.string.backup_exported), () -> {
                try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) { }
                toast(R.string.backup_failed);
            });
        } else if (request == RESTORE_FILE) {
            if (snapshot == null || work == null || result != RESULT_OK || data == null) return;
            Uri uri = data.getData();
            work.submit(session -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("No input");
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] chunk = new byte[65536];
                    int n;
                    while ((n = in.read(chunk)) >= 0) {
                        if (buffer.size() + n > MAX_BACKUP) throw new IOException("Oversized backup");
                        buffer.write(chunk, 0, n);
                    }
                    return buffer.toByteArray();
                }
            }, file -> editors.restorePassword(file), () -> toast(R.string.backup_failed));
        }
    }

    private void toast(int text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private void refreshDay() {
        if (snapshot == null) return;
        work.submit(session -> {
            session.refreshDay();
            return new VaultSession.Snapshot(session);
        }, refreshed -> {
            if (snapshot.records.projection == refreshed.records.projection) return;
            snapshot = refreshed;
            renderDates();
        }, () -> lock("Could not read the saved dates."));
    }

    private void renderLists() {
        Contacts.render(findViewById(R.id.contacts), snapshot.records, editors::contact);
        renderDates();
    }

    private void renderDates() {
        try {
            DateList.render(findViewById(R.id.dates), snapshot.records, snapshot.today, row -> {
                if (row.has(Records.NAME)) editors.birthday(row);
                else editors.date(row);
            });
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
