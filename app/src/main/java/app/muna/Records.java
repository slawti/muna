package app.muna;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

// Immutable display rows decoded from the Rust view blob. No JSON tree is built.
final class Records {
    static final int TITLE = 0, NAME = 1, DATE = 2, TIME = 3, NOTES = 4, BIRTHDAY = 5;
    private static final byte[][] EMPTY = new byte[0][];
    static final Record NONE = new Record(-1, EMPTY);

    final int[] projection;
    final Record[] rows;
    final long[] ids;
    // Accessed only on the serial vault worker. A new snapshot invalidates the index.
    private Search search;
    private String searchLabel;

    Search search(String label) {
        if (search == null || !label.equals(searchLabel)) {
            search = new Search(this, label);
            searchLabel = label;
        }
        return search;
    }

    private Records(int[] projection, Record[] rows) {
        this.projection = projection;
        this.rows = rows;
        ids = new long[rows.length];
        for (int i = 0; i < rows.length; i++) ids[i] = rows[i].id;
    }

    static Records empty() {
        return new Records(new int[]{0}, new Record[0]);
    }

    static Records decode(byte[] blob) {
        if (blob == null) return null;
        try {
            return parse(blob);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Records parse(byte[] blob) {
        int at = 0;
        int size = readInt(blob, at);
        if (size < 1 || size > (blob.length - 8) / 4) return null;
        at += 4;
        int[] projection = new int[size];
        for (int i = 0; i < size; i++) {
            projection[i] = readInt(blob, at);
            at += 4;
        }
        int count = readInt(blob, at);
        if (count < 0 || count > (blob.length - at) / 32) return null;
        at += 4;
        Record[] rows = new Record[count];
        for (int i = 0; i < count; i++) {
            long id = readLong(blob, at);
            at += 8;
            byte[][] text = new byte[6][];
            for (int f = 0; f < 6; f++) {
                int length = readInt(blob, at);
                at += 4;
                if (length == -1) continue;
                if (length < 0 || length > blob.length - at) return null;
                text[f] = Arrays.copyOfRange(blob, at, at + length);
                at += length;
            }
            rows[i] = new Record(id, text);
        }
        return at == blob.length ? new Records(projection, rows) : null;
    }

    private static int readInt(byte[] data, int at) {
        if (at + 4 > data.length) throw new IndexOutOfBoundsException();
        return (data[at] & 0xff) << 24 | (data[at + 1] & 0xff) << 16 | (data[at + 2] & 0xff) << 8 | (data[at + 3] & 0xff);
    }

    private static long readLong(byte[] data, int at) {
        return (long) readInt(data, at) << 32 | (readInt(data, at + 4) & 0xffffffffL);
    }

    Records withProjection(int[] next) {
        return new Records(next, rows);
    }

    // Keep the published snapshot immutable, including while the staged write is pending.
    Records apply(Rules.Change change, long requested, boolean delete) {
        Records delta = decode(change.view);
        if (delta == null || delta.rows.length != (delete ? 0 : 1) || change.id <= 0) return null;
        if (!delete && delta.rows[0].id != change.id) return null;
        int index = change.index;
        Record[] next;
        if (requested == -1) {
            if (delete || index != rows.length) return null;
            next = Arrays.copyOf(rows, rows.length + 1);
        } else {
            if (index < 0 || index >= rows.length || change.id != requested || rows[index].id != requested) return null;
            if (delete) {
                next = new Record[rows.length - 1];
                System.arraycopy(rows, 0, next, 0, index);
                System.arraycopy(rows, index + 1, next, index, next.length - index);
            } else next = rows.clone();
        }
        if (!delete) next[index] = delta.rows[0];
        return new Records(delta.projection, next);
    }

    // Field order matches the Rust blob: title, name, date, time, notes, birthday.
    static final class Record {
        final long id;
        private final byte[][] text;
        private String[] cached;

        Record(long id, byte[][] text) {
            this.id = id;
            this.text = text;
        }

        // Search and visible cards can decode the same field concurrently.
        synchronized String get(int field) {
            if (text[field] == null) return "";
            if (cached == null) cached = new String[6];
            String value = cached[field];
            if (value == null) {
                value = new String(text[field], StandardCharsets.UTF_8);
                cached[field] = value;
            }
            return value;
        }

        boolean has(int field) { return text[field] != null; }
    }
}
