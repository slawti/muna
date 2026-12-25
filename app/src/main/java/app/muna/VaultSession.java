package app.muna;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import javax.crypto.Cipher;
import org.json.JSONObject;

final class VaultSession {
    private final Vault vault;
    private Records records;
    private int today;
    private int minute;
    private byte[] document;

    VaultSession(File directory) { vault = new Vault(directory); }

    void revoke() { vault.revoke(); }

    // Published objects are read-only. Each edit builds a fresh view.
    static final class Snapshot {
        final Records records;
        final int today;
        final boolean newVault;

        Snapshot(VaultSession session) {
            records = session.records;
            today = session.today;
            newVault = session.vault.createdOnOpen();
        }
    }

    boolean isOpen() { return records != null; }

    Cipher prepare() throws Exception {
        close();
        return vault.prepare();
    }

    private static int day() { return Math.toIntExact(LocalDateTime.now().toLocalDate().toEpochDay()); }

    private static int minute() { return LocalDateTime.now().toLocalTime().toSecondOfDay() / 60; }

    // Null when Rust rejects the document; callers translate that into an IOException.
    private static Records read(byte[] data, int day, int at) {
        Records view = Records.decode(Rules.view(data, day, at));
        if (view == null) throw new IllegalArgumentException();
        return view;
    }

    void open(Cipher authenticated) throws Exception {
        byte[] data = vault.open(authenticated);
        byte[] converted = null;
        try {
            int day = day(), at = minute();
            int start = 0;
            while (start < data.length && Character.isWhitespace(data[start])) start++;
            if (start < data.length && data[start] == '[') {
                converted = Rules.migrate(data, day);
                if (converted == null) throw new IOException("Invalid legacy vault");
            }
            byte[] current = converted == null ? data : converted;
            Records view;
            try { view = read(current, day, at); }
            catch (IllegalArgumentException e) { throw new IOException("Invalid records"); }
            if (converted != null && view.rows.length > 0) vault.save(converted);
            records = view;
            document = current;
            today = day;
            minute = at;
        } finally {
            if (data != document) Arrays.fill(data, (byte)0);
            if (converted != null && converted != document) Arrays.fill(converted, (byte)0);
        }
    }

    void update(long id, JSONObject replacement) throws Exception {
        update(id, replacement, null);
    }

    void update(long id, JSONObject replacement, long[] timing) throws Exception {
        if (timing != null) timing[1] = System.nanoTime();
        if (!isOpen() || (id == -1 && replacement == null)) throw new IOException();
        int day = day(), at = minute();
        byte[] draft = replacement == null ? null : replacement.toString().getBytes(StandardCharsets.UTF_8);
        Rules.Change change;
        if (timing != null) timing[2] = System.nanoTime();
        try { change = Rules.editTimed(document, id, draft, day, at, timing); }
        finally { if (draft != null) Arrays.fill(draft, (byte)0); }
        if (timing != null) timing[3] = System.nanoTime();
        if (change == null) throw new IOException("Invalid edit");
        try {
            Records view = records.apply(change, id, replacement == null);
            if (view == null) throw new IOException("Invalid edit");
            if (timing != null) timing[4] = System.nanoTime();
            vault.save(change.data, timing);
            Arrays.fill(document, (byte)0);
            document = change.data;
            records = view;
            today = day;
            minute = at;
        } finally {
            Arrays.fill(change.view, (byte)0);
            if (change.data != document) Arrays.fill(change.data, (byte)0);
        }
    }

    void refreshDay() throws Exception {
        int day = day(), at = minute();
        if (today == day && minute == at) return;
        Records view;
        try { view = read(document, day, at); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid records"); }
        // Same rows: keep the decoded texts and replace only the order.
        records = view.ids.length == records.ids.length && Arrays.equals(view.ids, records.ids)
                ? records.withProjection(view.projection) : view;
        today = day;
        minute = at;
    }

    Records records() { return records; }
    int today() { return today; }

    byte[] documentCopy() { return document.clone(); }

    // Takes ownership of data; it becomes the committed document and is cleared on close.
    void restore(byte[] data) throws Exception {
        if (!isOpen()) throw new IOException();
        int day = day(), at = minute();
        Records view;
        try { view = read(data, day, at); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid records"); }
        vault.save(data);
        Arrays.fill(document, (byte)0);
        document = data;
        records = view;
        today = day;
        minute = at;
    }

    void close() {
        if (document != null) Arrays.fill(document, (byte)0);
        document = null;
        records = null;
        vault.close();
    }
}
