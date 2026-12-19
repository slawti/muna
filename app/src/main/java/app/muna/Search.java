package app.muna;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;

// Filters the Rust projection; indices still refer to the unfiltered record array.
// Built once per search session so each keystroke scans precomputed lowercase text.
final class Search {
    private final String[] text;

    // Each list owns its request sequence. Only the serial vault worker touches the index.
    static final class Requests {
        private final VaultWork work;
        private final String label;
        private volatile int latest;
        private Records.Record[] source;
        private Search index;

        Requests(VaultWork work, String label) {
            this.work = work;
            this.label = label;
        }

        void run(Records records, boolean contacts, String query, Consumer<int[]> show, Runnable failed) {
            int ticket = ++latest;
            if (query.trim().isEmpty()) {
                show.accept(records.projection);
                return;
            }
            work.submit(session -> {
                if (ticket != latest) return null;
                if (source != records.rows) {
                    index = new Search(records, label);
                    source = records.rows;
                }
                return ticket == latest ? index.filter(records.projection, contacts, query) : null;
            }, result -> {
                if (ticket == latest && result != null) show.accept(result);
            }, () -> { if (ticket == latest) failed.run(); });
        }
    }

    // The label makes words the list actually shows, such as "birthday", searchable.
    Search(Records records, String label) {
        String birthday = label.toLowerCase(Locale.ROOT);
        text = new String[records.rows.length];
        for (int i = 0; i < text.length; i++) {
            Records.Record row = records.rows[i];
            StringBuilder line = new StringBuilder();
            for (int field : new int[]{Records.TITLE, Records.NAME, Records.TIME, Records.NOTES}) {
                line.append(row.get(field)).append('\n');
            }
            if (row.has(Records.BIRTHDAY)) line.append(birthday);
            text[i] = line.toString().toLowerCase(Locale.ROOT);
        }
    }

    int[] filter(int[] projection, boolean contacts, String query) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return projection;
        if (contacts) {
            int count = projection[0];
            int[] result = new int[1 + count];
            int kept = 0;
            for (int i = 0; i < count; i++) {
                int index = projection[1 + i];
                if (matches(index, needle)) result[++kept] = index;
            }
            result[0] = kept;
            return Arrays.copyOf(result, kept + 1);
        }
        int start = 1 + projection[0];
        int size = (projection.length - start) / 2;
        int[] result = new int[1 + 2 * size];
        int kept = 0;
        for (int i = 0; i < size; i++) {
            int index = projection[start + 2 * i];
            if (!matches(index < 0 ? ~index : index, needle)) continue;
            result[1 + 2 * kept] = index;
            result[2 + 2 * kept] = projection[start + 2 * i + 1];
            kept++;
        }
        result[0] = 0;
        return Arrays.copyOf(result, 1 + 2 * kept);
    }

    private boolean matches(int index, String needle) {
        return index >= 0 && index < text.length && text[index] != null && text[index].contains(needle);
    }
}
