package app.muna;

import android.widget.ListView;
import java.time.LocalDate;
import java.util.function.Consumer;

final class Contacts extends RecordList {
    private Contacts(ListView list) { super(list); }

    static void render(ListView list, Records records, Consumer<Records.Record> edit) {
        Contacts adapter = (Contacts) list.getAdapter();
        if (adapter == null) adapter = new Contacts(list);
        adapter.submit(list, records, true, edit);
    }

    @Override void bind(Card card, Records.Record record, int position) {
        String birthday = record.has(Records.BIRTHDAY)
                ? context.getString(R.string.contact_birthday,
                        dateFormat.format(LocalDate.parse(record.get(Records.BIRTHDAY))))
                : "";
        card.update(record.get(Records.NAME), birthday, record.get(Records.NOTES));
    }
}
