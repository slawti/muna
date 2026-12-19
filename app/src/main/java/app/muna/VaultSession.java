package app.muna;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import javax.crypto.Cipher;
import org.json.JSONArray;
import org.json.JSONObject;

final class VaultSession {
    private final Vault vault;
    private JSONArray records;
    private int[] projection;
    private int today;
    private int minute;
    private byte[] document;

    VaultSession(File directory) { vault = new Vault(directory); }

    void revoke() { vault.revoke(); }

    // Published objects are read-only. Each edit builds a fresh array and projection.
    static final class Snapshot {
        final JSONArray records;
        final int[] projection;
        final int today;
        final boolean newVault;

        Snapshot(VaultSession session) {
            records = session.records;
            projection = session.projection;
            today = session.today;
            newVault = session.vault.createdOnOpen();
        }
    }

    boolean isOpen() { return records != null; }

    Cipher prepare() throws Exception {
        close();
        return vault.prepare();
    }

    void open(Cipher authenticated) throws Exception {
        byte[] data = vault.open(authenticated);
        byte[] converted = null;
        try {
            LocalDateTime now = LocalDateTime.now();
            int day = Math.toIntExact(now.toLocalDate().toEpochDay());
            int at = now.toLocalTime().toSecondOfDay() / 60;
            int start = 0;
            while (start < data.length && Character.isWhitespace(data[start])) start++;
            if (start < data.length && data[start] == '[') {
                converted = Rules.migrate(data, day);
                if (converted == null) throw new IOException("Invalid legacy vault");
            }
            byte[] current = converted == null ? data : converted;
            int[] rows = validated(current, day, at);
            JSONArray loaded = new JSONObject(new String(current, StandardCharsets.UTF_8)).getJSONArray("records");
            if (converted != null && loaded.length() > 0) vault.save(converted);
            records = loaded;
            document = current;
            projection = rows;
            today = day;
            minute = at;
        } finally {
            if (data != document) Arrays.fill(data, (byte)0);
            if (converted != null && converted != document) Arrays.fill(converted, (byte)0);
        }
    }

    void update(long id, JSONObject replacement) throws Exception {
        if (!isOpen() || (id == -1 && replacement == null)) throw new IOException();
        LocalDateTime now = LocalDateTime.now();
        int day = Math.toIntExact(now.toLocalDate().toEpochDay());
        int at = now.toLocalTime().toSecondOfDay() / 60;
        byte[] draft = replacement == null ? null : replacement.toString().getBytes(StandardCharsets.UTF_8);
        Rules.Change change;
        try { change = Rules.edit(document, id, draft, day, at); }
        finally { if (draft != null) Arrays.fill(draft, (byte)0); }
        if (change == null) throw new IOException("Invalid edit");
        try {
            // Mirror the Rust change for the UI without parsing the whole document again.
            JSONArray next = new JSONArray();
            JSONObject changed = replacement == null ? null : new JSONObject(replacement.toString()).put("id", change.id);
            for (int i = 0; i < records.length(); i++) {
                if (i != change.index) next.put(records.getJSONObject(i));
                else if (changed != null) next.put(changed);
            }
            if (change.index == records.length()) next.put(changed);
            vault.save(change.data);
            Arrays.fill(document, (byte)0);
            document = change.data;
            records = next;
            projection = change.projection;
            today = day;
            minute = at;
        } finally {
            if (change.data != document) Arrays.fill(change.data, (byte)0);
        }
    }

    private static int[] validated(byte[] data, int day, int at) throws IOException {
        int[] rows = Rules.project(data, day, at);
        if (rows == null) throw new IOException("Invalid records");
        return rows;
    }

    void refreshDay() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        int day = Math.toIntExact(now.toLocalDate().toEpochDay());
        int at = now.toLocalTime().toSecondOfDay() / 60;
        if (today == day && minute == at) return;
        int[] rows = validated(document, day, at);
        if (today != day || !Arrays.equals(rows, projection)) projection = rows;
        today = day;
        minute = at;
    }

    JSONArray records() { return records; }
    int[] projection() { return projection; }
    int today() { return today; }

    byte[] documentCopy() { return document.clone(); }

    // Takes ownership of data; it becomes the committed document and is cleared on close.
    void restore(byte[] data) throws Exception {
        if (!isOpen()) throw new IOException();
        LocalDateTime now = LocalDateTime.now();
        int day = Math.toIntExact(now.toLocalDate().toEpochDay());
        int at = now.toLocalTime().toSecondOfDay() / 60;
        int[] rows = validated(data, day, at);
        JSONArray loaded = new JSONObject(new String(data, StandardCharsets.UTF_8)).getJSONArray("records");
        vault.save(data);
        Arrays.fill(document, (byte)0);
        document = data;
        records = loaded;
        projection = rows;
        today = day;
        minute = at;
    }

    void close() {
        if (document != null) Arrays.fill(document, (byte)0);
        document = null;
        records = null;
        projection = null;
        vault.close();
    }
}
