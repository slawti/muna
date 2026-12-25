package app.muna;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;

final class FixturesTest {
    public static void main(String[] args) throws Exception {
        if (!FixturesTest.class.desiredAssertionStatus()) throw new AssertionError("Use -ea");
        int today = (int) LocalDate.of(2025, 2, 28).toEpochDay();
        int upcomingDays = (int) LocalDate.of(2099, 1, 1).toEpochDay() - today;
        for (int count : new int[]{100, 1_000, 10_000}) {
            byte[] data = Fixtures.document(count);
            assert Arrays.equals(data, Fixtures.document(count));
            JSONObject vault = new JSONObject(new String(data, StandardCharsets.UTF_8));
            JSONArray records = vault.getJSONArray("records");
            assert vault.getInt("version") == 2 && vault.getInt("nextId") == count + 1;
            assert records.length() == count;
            for (int i = 0; i < count; i++) assert records.getJSONObject(i).getLong("id") == i + 1;

            JSONObject first = records.getJSONObject(0);
            assert first.getString("date").equals("2099-01-01");
            JSONObject leap = records.getJSONObject(1), notes = records.getJSONObject(3);
            assert leap.getString("birthday").equals("2000-02-29");
            assert leap.getString("name").equals(notes.getString("name"));
            assert !notes.has("birthday") && notes.getString("notes").length() >= 4096;

            Records view = Records.decode(Rules.view(data, today, 0));
            int[] projection = view.projection;
            assert view.rows.length == count && view.ids[0] == 1 && view.ids[count - 1] == count;
            assert projection != null && projection[0] == count / 2;
            int home = 1 + projection[0];
            assert projection.length == home + 2 * (3 * count / 4);
            assert projection[home] == ~1 && projection[home + 1] == 0;
            int firstDate = home + 2 * (count / 4);
            assert projection[firstDate] == 0 && projection[firstDate + 1] == upcomingDays;
            assert projection[projection.length - 1] < 0;

            JSONObject draft = new JSONObject().put("title", "Edited benchmark event")
                    .put("date", first.getString("date"));
            long[] timing = new long[10];
            Rules.Change change = Rules.editTimed(data, 1, draft.toString().getBytes(StandardCharsets.UTF_8), today, 0, timing);
            assert timing[0] > 0;
            assert change != null && change.id == 1 && change.index == 0;
            Records changedView = view.apply(change, 1, false);
            checkReopen(changedView, change.data, today);
            assert changedView.rows[0] != view.rows[0];
            byte[] same = draft.toString().getBytes(StandardCharsets.UTF_8);
            Rules.Change repeated = Rules.edit(change.data, 1, same, today, 0);
            assert repeated.data != change.data && Arrays.equals(repeated.data, change.data);
            int mid = count / 2 + 1;
            Rules.Change middle = Rules.edit(change.data, mid, same, today, 0);
            checkReopen(changedView.apply(middle, mid, false), middle.data, today);
            for (int i = 1; i < count; i++) assert changedView.rows[i] == view.rows[i];
            assert view.apply(change, 2, false) == null;
            assert view.apply(change, 1, true) == null;
            assert view.apply(new Rules.Change(change.data, change.view, count, 1), 1, false) == null;
            assert Records.decode(Arrays.copyOf(change.view, change.view.length - 1)) == null;
            assert change.view.length < change.data.length;
            Rules.Change removed = Rules.edit(change.data, 2, null, today, 0);
            Records fewer = changedView.apply(removed, 2, true);
            checkReopen(fewer, removed.data, today);
            assert fewer.rows[1] == changedView.rows[2];
            JSONObject contact = new JSONObject(leap.toString());
            contact.remove("id");
            Rules.Change added = Rules.edit(removed.data, -1, contact.toString().getBytes(StandardCharsets.UTF_8), today, 0);
            Records more = fewer.apply(added, -1, false);
            checkReopen(more, added.data, today);
            assert more.rows[0] == fewer.rows[0] && more.rows[count-1].id == count + 1;
            assert Arrays.equals(projection, changedView.projection);
            assert changedView.rows[0].get(Records.TITLE).equals("Edited benchmark event");
            JSONObject edited = new JSONObject(new String(change.data, StandardCharsets.UTF_8));
            JSONArray saved = edited.getJSONArray("records");
            assert edited.getInt("nextId") == count + 1 && saved.length() == count;
            assert saved.getJSONObject(0).similar(draft.put("id", 1));
            for (int i = 1; i < count; i++) assert saved.getJSONObject(i).similar(records.getJSONObject(i));
        }
        System.out.println("FixturesTest passed at 100, 1000 and 10000 records");
    }

    private static void checkReopen(Records actual, byte[] data, int today) {
        Records expected = Records.decode(Rules.view(data, today, 0));
        assert Arrays.equals(actual.ids, expected.ids);
        assert Arrays.equals(actual.projection, expected.projection);
        for (int i = 0; i < expected.rows.length; i++) {
            for (int field = 0; field <= Records.BIRTHDAY; field++) {
                assert actual.rows[i].has(field) == expected.rows[i].has(field);
                assert actual.rows[i].get(field).equals(expected.rows[i].get(field));
            }
        }
    }
}
