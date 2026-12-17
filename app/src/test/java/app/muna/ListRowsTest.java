package app.muna;

import java.time.LocalDate;

public final class ListRowsTest {
    public static void main(String[] args) {
        int[] mixed = {2, 3, 0, ~0, 0, 2, 1, 1, -1};
        ListRows contacts = new ListRows(mixed, true);
        assert contacts.count == 3 && contacts.index(1) == 3 && contacts.index(2) == 0;
        ListRows home = new ListRows(mixed, false);
        assert home.count == 5 && home.index(1) == 0 && home.index(2) == 2;
        assert !home.enabled(0) && !home.enabled(3) && home.index(4) == 1;
        ListRows past = new ListRows(new int[]{0, 0, -1}, false);
        assert past.count == 4 && !past.enabled(1) && past.past == 2 && past.index(3) == 0;
        for (boolean contact : new boolean[]{true, false}) {
            ListRows empty = new ListRows(new int[]{0}, contact);
            assert empty.count == 2 && !empty.enabled(1) && empty.past == -1;
        }
        LocalDate today = LocalDate.parse("2026-02-27");
        int day = (int) today.toEpochDay();
        assert ListRows.displayDate(today.toString(), day, -1).equals(today);
        assert ListRows.displayDate("", day, 1).equals(today.plusDays(1));
        int[] large = new int[20001];
        for (int i = 0; i < 10000; i++) {
            large[2 * i + 1] = i;
            large[2 * i + 2] = i < 7000 ? i : -1;
        }
        ListRows rows = new ListRows(large, false);
        assert rows.past == 7001 && rows.count == 10002 && rows.index(10001) == 9999;
    }
}
