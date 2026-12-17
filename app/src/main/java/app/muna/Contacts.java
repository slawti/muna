package app.muna;

import android.widget.ListView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.function.Consumer;

final class Contacts extends RecordList {
    private Contacts(ListView list) { super(list); }

    static void render(ListView list, JSONArray records, int[] projection, Consumer<JSONObject> edit) {
        Contacts adapter = (Contacts) list.getAdapter();
        if (adapter == null) adapter = new Contacts(list);
        adapter.submit(list, records, new ListRows(projection, true), edit);
    }

    @Override void bind(Card card, JSONObject record, int position) {
        String birthday = record.isNull("birthday") ? "" : context.getString(R.string.contact_birthday,
                dateFormat.format(LocalDate.parse(record.optString("birthday"))));
        card.update(record.optString("name"), birthday, record.optString("notes"));
    }
}
