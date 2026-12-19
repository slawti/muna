package app.muna;

import android.text.format.DateFormat;
import android.widget.ListView;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

final class DateList extends RecordList {
    private int today;
    private DateTimeFormatter timeFormat;

    private DateList(ListView list) { super(list); }

    static void render(ListView list, Records records, int today, Consumer<Records.Record> edit) {
        DateList adapter = (DateList) list.getAdapter();
        if (adapter == null) adapter = new DateList(list);
        adapter.today = today;
        adapter.timeFormat = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(adapter.locale,
                DateFormat.is24HourFormat(list.getContext()) ? "Hm" : "hm"), adapter.locale);
        adapter.submit(list, records, false, edit);
    }

    @Override void bind(Card card, Records.Record record, int position) {
        int offset = rows.offset(position);
        boolean birthday = rows.projection[offset] < 0;
        int days = rows.projection[offset + 1];
        String title = birthday ? context.getString(R.string.birthday_title, record.get(Records.NAME))
                : record.get(Records.TITLE);
        String countdown = days < 0 ? "" : days == 0 ? context.getString(R.string.date_today)
                : context.getString(days == 1 ? R.string.date_one_left : R.string.date_days_left, days);
        String date = dateFormat.format(ListRows.displayDate(birthday ? "" : record.get(Records.DATE), today, days));
        String time = record.get(Records.TIME);
        if (!birthday && !time.isEmpty()) date += " · " + timeFormat.format(LocalTime.parse(time));
        card.update(title, countdown, date);
    }
}
