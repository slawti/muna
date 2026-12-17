package app.muna;

import java.time.LocalDate;

// Positions include a page heading, optional empty message and optional Past heading.
final class ListRows {
    final int[] projection;
    final boolean contacts;
    final int first, past, count;

    ListRows(int[] projection, boolean contacts) {
        this.projection = projection;
        this.contacts = contacts;
        int start = 1 + projection[0];
        int size = contacts ? projection[0] : (projection.length - start) / 2;
        int low = contacts ? size : 0, high = size;
        while (low < high) {
            int mid = (low + high) / 2;
            if (projection[start + 2 * mid + 1] < 0) high = mid;
            else low = mid + 1;
        }
        first = low == 0 ? 2 : 1;
        past = low < size ? first + low : -1;
        count = first + size + (past >= 0 ? 1 : 0);
    }

    boolean enabled(int position) {
        return position >= first && position != past;
    }

    int offset(int position) {
        if (contacts) return position;
        int row = position - first - (past >= 0 && position > past ? 1 : 0);
        return 1 + projection[0] + row * 2;
    }

    int index(int position) {
        int index = projection[offset(position)];
        return index < 0 ? ~index : index;
    }

    static LocalDate displayDate(String date, int today, int days) {
        // Timed entries earlier today also have days = -1. Only birthdays need projection.
        return date.isEmpty() ? LocalDate.ofEpochDay((long) today + days) : LocalDate.parse(date);
    }
}
