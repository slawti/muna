package app.muna;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;

// Desktop JVM only. Compare the old parsed rows with the new binary view.
final class Benchmark {
    static native long daysUntil(int today, int event);
    static native int birthdayDaysUntil(int year, int ordinal, int birthday);
    static final int TODAY = 19783;
    static final String[] DATES = {"2024-03-02", "2000-02-29", "2024-02-29", null, "2024-03-01",
            "1999-03-01", "2024-02-29", "1999-12-31", "2025-01-01", "1999-01-01"};

    static int[] original(int size) {
        int[] out = new int[1 + size / 2 + size / 10 * 18];
        int pos = 1;
        List<int[]> rows = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            boolean contact = i % 2 == 1;
            if (contact) out[pos++] = i;
            String iso = DATES[i % 10];
            if (iso == null) continue;
            LocalDate date = LocalDate.parse(iso);
            int days = contact ? birthdayDaysUntil(2024, 61, date.withYear(2000).getDayOfYear())
                    : (int) daysUntil(TODAY, (int) date.toEpochDay());
            rows.add(new int[]{contact ? ~i : i, days});
        }
        out[0] = pos - 1;
        rows.sort(Comparator.comparingLong(r -> r[1] < 0 ? (long) Integer.MAX_VALUE - r[1] : r[1]));
        for (int[] row : rows) {
            out[pos++] = row[0];
            out[pos++] = row[1];
        }
        return out;
    }

    static void time(String label, Supplier<int[]> operation, int[] expected) {
        long[] samples = new long[101];
        for (int i = -20; i < samples.length; i++) {
            long start = System.nanoTime();
            int[] result = operation.get();
            long elapsed = System.nanoTime() - start;
            if (!Arrays.equals(expected, result)) throw new AssertionError(label);
            if (i >= 0) samples[i] = elapsed;
        }
        Arrays.sort(samples);
        System.out.printf("%s median/p95 us %.1f / %.1f%n", label, samples[50]/1e3, samples[95]/1e3);
    }

    public static void main(String[] args) {
        if (Rules.view(new byte[]{'['}, TODAY, 0) != null) throw new AssertionError();
        StringJoiner block = new StringJoiner(",");
        for (int i = 0; i < DATES.length; i++) {
            if (DATES[i] == null) block.add("{\"name\":\"Contact\",\"notes\":\"" + "x".repeat(4096) + "\"}");
            else if (i % 2 == 1) block.add("{\"name\":\"Contact\",\"notes\":\"\",\"birthday\":\"" + DATES[i] + "\"}");
            else block.add("{\"title\":\"Event\",\"date\":\"" + DATES[i] + "\"}");
        }
        for (int size : new int[]{100, 1000, 10000}) {
            byte[] data = ("[" + String.join(",", Collections.nCopies(size/10, block.toString())) + "]").getBytes(StandardCharsets.UTF_8);
            byte[] current = Rules.migrate(data, TODAY);
            Records before = Records.decode(Rules.view(current, TODAY, 0));
            int[] expected = original(size);
            time(size + " per-row", () -> original(size), expected);
            time(size + " batch", () -> Records.decode(Rules.view(current, TODAY, 0)).projection, expected);
            byte[] draft = "{\"name\":\"Edited\",\"notes\":\"changed\"}".getBytes(StandardCharsets.UTF_8);
            time(size + " v2 edit", () -> {
                Rules.Change change = Rules.edit(current, 4, draft, TODAY, 0);
                if (change.id != 4 || change.index != 3) throw new AssertionError();
                return before.apply(change, 4, false).projection;
            }, expected);
        }
    }
}
