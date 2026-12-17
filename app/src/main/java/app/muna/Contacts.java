package app.muna;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashMap;

final class Contacts {
    private static String label(Context context, LocalDate birthday) {
        return context.getString(R.string.contact_birthday,
                birthday.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)));
    }

    static void render(MainActivity activity, JSONArray records, int[] projection) {
        LinearLayout list = activity.findViewById(R.id.contacts);
        Context context = list.getContext();
        Appearance palette = Appearance.read(context);
        Button add = activity.findViewById(R.id.add_contact);
        add.setBackgroundTintList(ColorStateList.valueOf(palette.accent));
        add.setTextColor(palette.onAccent);
        add.setOnClickListener(v -> new Contacts(activity, context, -1, new JSONObject()));
        list.removeAllViews();
        for (int i = 1; i <= projection[0]; i++) {
            int index = projection[i];
            JSONObject contact = records.optJSONObject(index);
            LinearLayout row = DateList.card(list, palette);
            DateList.text(row, contact.optString("name"), R.style.DateHeroTitle, palette.ink);
            if (!contact.isNull("birthday")) {
                String birthday = label(context, LocalDate.parse(contact.optString("birthday")));
                DateList.text(row, birthday, R.style.DateDetail, palette.accentText);
            }
            String notes = contact.optString("notes");
            if (!notes.isEmpty()) DateList.text(row, notes, R.style.DateDetail, palette.muted);
            DateList.text(row, context.getString(R.string.edit_contact), R.style.DateCountdown, palette.accentText);
            row.setFocusable(true);
            long id = contact.optLong("id");
            row.setOnClickListener(v -> new Contacts(activity, context, id, contact));
        }
        if (list.getChildCount() == 0) {
            DateList.text(list, context.getString(R.string.contacts_empty), R.style.DateDetail, palette.muted);
        }
    }

    private final Button choose, remove;
    private LocalDate birthday;

    private Contacts(MainActivity activity, Context context, long id, JSONObject contact) {
        View form = LayoutInflater.from(context).inflate(R.layout.contact_editor, null);
        EditText name = form.findViewById(R.id.contact_name);
        EditText notes = form.findViewById(R.id.contact_notes);
        name.setText(contact.optString("name"));
        notes.setText(contact.optString("notes"));
        choose = form.findViewById(R.id.birthday);
        remove = form.findViewById(R.id.remove_birthday);
        setBirthday(contact.isNull("birthday") ? null : LocalDate.parse(contact.optString("birthday")));
        remove.setOnClickListener(v -> setBirthday(null));
        choose.setOnClickListener(v -> {
            LocalDate initial = birthday == null ? LocalDate.now() : birthday;
            DatePickerDialog picker = new DatePickerDialog(context,
                    (view, year, month, day) -> setBirthday(LocalDate.of(year, month + 1, day)),
                    initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            activity.showSecure(picker);
        });
        AlertDialog editor = new AlertDialog.Builder(context)
                .setTitle(id < 0 ? R.string.add_contact : R.string.edit_contact)
                .setView(form).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_contact, null).create();
        View delete = form.findViewById(R.id.delete_contact);
        delete.setVisibility(id < 0 ? View.GONE : View.VISIBLE);
        delete.setOnClickListener(v -> activity.showSecure(new AlertDialog.Builder(context)
                .setMessage(context.getString(R.string.confirm_contact, contact.optString("name")))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete_contact, (dialog, which) -> {
                    submit(activity, editor, id, null, name, notes, delete);
                }).create()));
        activity.showSecure(editor);
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) {
                name.setError(context.getString(R.string.missing_name));
                name.requestFocus();
                return;
            }
            HashMap<String, String> fields = new HashMap<>();
            fields.put("name", title);
            fields.put("notes", notes.getText().toString());
            if (birthday != null) fields.put("birthday", birthday.toString());
            submit(activity, editor, id, new JSONObject(fields), name, notes, delete);
        });
    }

    private void submit(MainActivity activity, AlertDialog editor, long id, JSONObject fields,
                        EditText name, EditText notes, View delete) {
        Button save = editor.getButton(AlertDialog.BUTTON_POSITIVE);
        if (!save.isEnabled()) return;
        View[] controls = {name, notes, choose, remove, delete, save, editor.getButton(AlertDialog.BUTTON_NEGATIVE)};
        for (View control : controls) control.setEnabled(false);
        editor.setCancelable(false);
        activity.update(id, fields, saved -> {
            if (saved) editor.dismiss();
            else {
                for (View control : controls) control.setEnabled(true);
                editor.setCancelable(true);
            }
        });
    }

    private void setBirthday(LocalDate value) {
        birthday = value;
        if (value == null) choose.setText(R.string.add_birthday);
        else choose.setText(label(choose.getContext(), value));
        remove.setVisibility(value == null ? View.GONE : View.VISIBLE);
    }
}
