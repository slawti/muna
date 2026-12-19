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
        if (size < 1) return null;
        at += 4;
        int[] projection = new int[size];
        for (int i = 0; i < size; i++) {
            projection[i] = readInt(blob, at);
            at += 4;
        }
        int count = readInt(blob, at);
        if (count < 0) return null;
        at += 4;
        Record[] rows = new Record[count];
        for (int i = 0; i < count; i++) {
            long id = readLong(blob, at);
            at += 8;
            byte[][] text = new byte[6][];
            for (int f = 0; f < 6; f++) {
                int length = readInt(blob, at);
                at += 4;
                if (length < 0) continue;
                if (at + length > blob.length) return null;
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
