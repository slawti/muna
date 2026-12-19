package app.muna;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class Editors {
    private final MainActivity activity;
    private final ArrayList<Sheet> sheets = new ArrayList<>();

    Editors(MainActivity activity) { this.activity = activity; }

    void date(Records.Record item) { new Form(item, true, false); }
    void contact(Records.Record item) { new Form(item, false, false); }
    void birthday(Records.Record item) { new Form(item, false, true); }

    void close() {
        while (!sheets.isEmpty()) sheets.remove(sheets.size() - 1).dismiss();
    }

    void welcome() {
        Sheet sheet = new Sheet(activity.getString(R.string.welcome_question));
        sheet.expand.setVisibility(View.GONE);
        sheet.style(sheet.action(R.string.backup_restore, () -> {
            sheet.dismiss();
            activity.startRestore();
        }), true, false);
        sheet.action(R.string.welcome_start_fresh, sheet::dismiss);
        sheet.show(false);
    }

    void confirmClearAll(int count, Runnable yes) {
        clearConfirm(activity.getString(R.string.clear_confirm_first, count), () ->
                clearConfirm(activity.getString(R.string.clear_confirm_second), yes));
    }

    private void clearConfirm(String text, Runnable yes) {
        Sheet confirm = new Sheet(text);
        confirm.expand.setVisibility(View.GONE);
        confirm.window.setGravity(Gravity.CENTER);
        confirm.destructive(R.string.clear_all, () -> { confirm.dismiss(); yes.run(); });
        confirm.action(android.R.string.cancel, confirm::dismiss);
        confirm.show(false);
    }

    void exportPassword() {
        passwordSheet(R.string.backup_export_title, true, activity::exportBackup);
    }

    void restorePassword(byte[] file) {
        passwordSheet(R.string.backup_restore_title, false, password -> activity.restoreBackup(file, password));
    }

    void confirmReplace(int current, int incoming, Runnable yes, Runnable cancel) {
        Sheet confirm = new Sheet(activity.getString(R.string.backup_confirm_replace, current, incoming));
        confirm.expand.setVisibility(View.GONE);
        confirm.window.setGravity(Gravity.CENTER);
        confirm.destructive(R.string.backup_replace, () -> { confirm.dismiss(); yes.run(); });
        confirm.action(android.R.string.cancel, () -> { confirm.dismiss(); cancel.run(); });
        confirm.show(false);
    }

    private void passwordSheet(int title, boolean repeat, java.util.function.Consumer<byte[]> done) {
        Sheet sheet = new Sheet(activity.getString(title));
        EditText first = sheet.password(R.string.backup_password);
        EditText second = repeat ? sheet.password(R.string.backup_password_confirm) : null;
        sheet.label(repeat ? R.string.backup_warning : R.string.backup_restore_hint);
        sheet.actions(android.R.string.ok, () -> {
            byte[] password = first.getText().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (password.length < 8 || password.length > 128) {
                java.util.Arrays.fill(password, (byte)0);
                first.setError(activity.getString(R.string.backup_password_error));
                return;
            }
            if (repeat && !first.getText().toString().equals(second.getText().toString())) {
                java.util.Arrays.fill(password, (byte)0);
                second.setError(activity.getString(R.string.backup_password_mismatch));
                return;
            }
            sheet.dismiss();
            done.accept(password);
        });
        sheet.show(false);
    }

    private final class Form {
        final Sheet sheet;
        final long id;
        final HashMap<String, String> fields = new HashMap<>();
        final boolean event, birthdayOnly;
        final Button choose;
        Button remove, clock, clear;
        EditText name, notes;
        LocalDate day;
        LocalTime time;
        boolean saving;

        Form(Records.Record record, boolean event, boolean birthdayOnly) {
            this.event = event;
            this.birthdayOnly = birthdayOnly;
            id = record == null ? -1 : record.id;
            String title = record == null ? "" : record.get(event ? Records.TITLE : Records.NAME);
            String stored = record == null ? "" : record.get(event ? Records.DATE : Records.BIRTHDAY);
            day = stored.isEmpty() ? (event ? LocalDate.now() : null) : LocalDate.parse(stored);
            sheet = new Sheet(birthdayOnly ? activity.getString(R.string.birthday_title, title)
                    : activity.getString(event ? (id < 0 ? R.string.add_date : R.string.editor_edit_date)
                    : (id < 0 ? R.string.add_contact : R.string.edit_contact)));
            if (birthdayOnly) {
                // The stable ID travels separately. Preserve even absent optional fields.
                if (record != null) {
                    if (record.has(Records.NAME)) fields.put("name", record.get(Records.NAME));
                    if (record.has(Records.NOTES)) fields.put("notes", record.get(Records.NOTES));
                }
            } else {
                name = sheet.input(event ? R.string.date_name : R.string.contact_name, title, false);
            }
            sheet.label(event ? R.string.editor_date : R.string.editor_birthday);
            choose = sheet.action(0, () -> new PickerCalendar(new Sheet(activity.getString(
                    event ? R.string.editor_date : R.string.editor_birthday)), day, !event, this::setDay));
            if (event) {
                sheet.label(R.string.editor_time);
                clock = sheet.action(0, this::pickTime);
                clear = sheet.action(R.string.editor_remove_time, () -> setTime(null));
                String storedTime = record == null ? "" : record.get(Records.TIME);
                setTime(storedTime.isEmpty() ? null : LocalTime.parse(storedTime));
            } else if (!birthdayOnly) {
                remove = sheet.action(R.string.remove_birthday, () -> {
                    if (stored.isEmpty()) setDay(null);
                    else confirm(R.string.editor_confirm_birthday,
                            title, R.string.remove_birthday, () -> setDay(null));
                });
            }
            setDay(day);
            if (!birthdayOnly) notes = sheet.input(R.string.contact_notes,
                    record == null ? "" : record.get(Records.NOTES), true);
            sheet.actions(R.string.save_contact, this::save);
            if (id >= 0) {
                int delete = birthdayOnly ? R.string.remove_birthday : event ? R.string.editor_delete_date : R.string.delete_contact;
                int message = birthdayOnly ? R.string.editor_confirm_birthday : event ? R.string.editor_confirm_date : R.string.confirm_contact;
                sheet.body.addView(new View(sheet.context), MATCH_PARENT, sheet.dp(20));
                sheet.action(delete, () -> confirm(message, title, delete,
                        () -> submit(birthdayOnly ? new JSONObject(fields) : null)));
            }
            sheet.show(false);
        }

        void confirm(int message, String title, int action, Runnable yes) {
            Sheet confirm = new Sheet(activity.getString(message, title));
            confirm.expand.setVisibility(View.GONE);
            confirm.window.setGravity(Gravity.CENTER);
            confirm.destructive(action, () -> { confirm.dismiss(); yes.run(); });
            confirm.action(android.R.string.cancel, confirm::dismiss);
            confirm.show(false);
        }

        void setDay(LocalDate value) {
            day = value;
            choose.setText(day == null ? activity.getString(R.string.add_birthday)
                    : day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)));
            if (remove != null) remove.setVisibility(day == null ? View.GONE : View.VISIBLE);
        }

        void setTime(LocalTime value) {
            time = value;
            clock.setText(time == null ? activity.getString(R.string.editor_add_time) : time.format(
                    DateTimeFormatter.ofPattern(DateFormat.is24HourFormat(activity) ? "HH:mm" : "h:mm a")));
            clear.setVisibility(time == null ? View.GONE : View.VISIBLE);
        }

        void pickTime() {
            Sheet picker = new Sheet(activity.getString(R.string.editor_time));
            boolean full = DateFormat.is24HourFormat(activity);
            LocalTime initial = time == null ? LocalTime.now() : time;
            EditText hour = picker.number(R.string.editor_hour, initial.format(
                    DateTimeFormatter.ofPattern(full ? "HH" : "hh", Locale.ROOT)));
            EditText minute = picker.number(R.string.editor_minute, initial.format(DateTimeFormatter.ofPattern("mm", Locale.ROOT)));
            Button period = picker.action(0, () -> {});
            if (full) period.setVisibility(View.GONE);
            else {
                String[] periods = java.text.DateFormatSymbols.getInstance().getAmPmStrings();
                period.setSelected(initial.getHour() >= 12);
                period.setText(periods[period.isSelected() ? 1 : 0]);
                period.setOnClickListener(v -> {
                    v.setSelected(!v.isSelected());
                    period.setText(periods[v.isSelected() ? 1 : 0]);
                });
            }
            picker.actions(android.R.string.ok, () -> {
                int h = picker.read(hour, full ? 0 : 1, full ? 23 : 12);
                if (h < 0) return;
                int m = picker.read(minute, 0, 59);
                if (m < 0) return;
                setTime(LocalTime.of(full ? h : h % 12 + (period.isSelected() ? 12 : 0), m));
                picker.dismiss();
            });
            picker.show(true);
        }

        void save() {
            HashMap<String, String> draft = new HashMap<>(fields);
            if (!birthdayOnly) {
                String title = name.getText().toString().trim();
                if (title.isEmpty()) {
                    name.requestFocus();
                    name.setError(activity.getString(R.string.missing_name));
                    return;
                }
                draft.put(event ? "title" : "name", title);
                draft.put("notes", notes.getText().toString());
            }
            if (day != null) draft.put(event ? "date" : "birthday", day.toString());
            if (time != null) draft.put("time", time.toString());
            submit(new JSONObject(draft));
        }

        void busy(boolean value) {
            saving = value;
            sheet.dialog.setCancelable(!value);
            for (int i = 0; i < sheet.body.getChildCount(); i++) sheet.body.getChildAt(i).setEnabled(!value);
        }

        void submit(JSONObject draft) {
            if (saving) return;
            busy(true);
            activity.submit(id, draft, sheet::dismiss, () -> busy(false));
        }
    }

    final class Sheet {
        final Appearance palette = Appearance.read(activity);
        final Context context = palette.themedContext(activity);
        final Dialog dialog = new Dialog(context);
        final LinearLayout body = new LinearLayout(context);
        final ScrollView scroll = new ScrollView(context);
        final Window window = dialog.getWindow();
        final Button expand;

        Sheet(String title) {
            Motion.preferHighRate(scroll);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.BOTTOM);
            window.setWindowAnimations(0);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            scroll.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            scroll.setSaveFromParentEnabled(false);
            scroll.setFillViewport(true);
            GradientDrawable panel = shape(palette.surface, palette.muted);
            float r = dp(16);
            panel.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            scroll.setBackground(panel);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(20), dp(12), dp(20), dp(20));
            scroll.addView(body);
            dialog.setContentView(scroll);
            dialog.setOnDismissListener(d -> {
                sheets.remove(this);
                body.removeAllViews();
            });
            TextView heading = new TextView(context);
            heading.setTextAppearance(R.style.DateHeroTitle);
            heading.setTextColor(palette.ink);
            heading.setText(title);
            heading.setAccessibilityHeading(true);
            body.addView(heading);
            expand = action(R.string.editor_expand, this::expand);
        }

        int dp(int n) { return Math.round(n * context.getResources().getDisplayMetrics().density); }

        void expand() {
            expand.setVisibility(View.GONE);
            window.setLayout(MATCH_PARENT, MATCH_PARENT);
        }

        void show(boolean expanded) {
            sheets.add(this);
            if (expanded) expand();
            else window.setLayout(MATCH_PARENT, WRAP_CONTENT);
            dialog.show();
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                scroll.setTranslationY(dp(72));
                scroll.animate().translationY(0).setDuration(180).start();
            }
        }

        void dismiss() {
            scroll.animate().cancel();
            dialog.dismiss();
        }

        GradientDrawable shape(int fill, int border) {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(fill);
            shape.setCornerRadius(dp(16));
            shape.setStroke(dp(1), border);
            return shape;
        }

        TextView label(int text) {
            TextView label = new TextView(context);
            label.setTextAppearance(R.style.DateDetail);
            label.setTextColor(palette.muted);
            label.setText(text);
            label.setPadding(0, dp(12), 0, dp(4));
            body.addView(label);
            return label;
        }

        EditText input(int text, String value, boolean multiline) {
            EditText field = new EditText(context);
            field.setId(View.generateViewId());
            label(text).setLabelFor(field.getId());
            field.setSaveEnabled(false);
            field.setTextAppearance(R.style.DateTitle);
            field.setTextColor(palette.ink);
            field.setMinHeight(dp(48));
            if (multiline) field.setMinLines(3);
            field.setGravity(Gravity.TOP | Gravity.START);
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                    | (multiline ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
            field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            field.setBackground(shape(palette.background, palette.muted));
            field.setPadding(dp(12), dp(12), dp(12), dp(12));
            field.setOnFocusChangeListener((v, focused) -> {
                v.setBackground(shape(palette.background, focused ? palette.accentText : palette.muted));
                if (focused && dialog.isShowing()) expand();
            });
            field.setText(value);
            body.addView(field);
            return field;
        }

        EditText number(int text, String value) {
            EditText field = input(text, value, false);
            field.setInputType(InputType.TYPE_CLASS_NUMBER);
            field.setSelectAllOnFocus(true);
            return field;
        }

        int read(EditText field, int min, int max) {
            try {
                int value = Integer.parseInt(field.getText().toString());
                if (value >= min && value <= max) return value;
            } catch (NumberFormatException ignored) { /* Show the range below. */ }
            field.requestFocus();
            field.setError(context.getString(R.string.editor_range, min, max));
            return -1;
        }

        void style(Button button, boolean filled, boolean today) {
            button.setTextColor(filled ? palette.onAccent : palette.accentText);
            GradientDrawable bg = shape(filled ? palette.accent : palette.surface,
                    today ? (filled ? palette.onAccent : palette.ink) : palette.accentText);
            if (today) bg.setStroke(dp(3), filled ? palette.onAccent : palette.ink);
            button.setBackground(new RippleDrawable(ColorStateList.valueOf(filled ? palette.onAccent : palette.accentText), bg, null));
        }

        Button button(Runnable click) {
            Button b = new Button(context, null, android.R.attr.borderlessButtonStyle);
            b.setAllCaps(false);
            b.setTextAppearance(R.style.DateCountdown);
            b.setPadding(dp(2), dp(6), dp(2), dp(6));
            b.setMinWidth(dp(48));
            b.setMinHeight(dp(48));
            b.setOnClickListener(v -> click.run());
            style(b, false, false);
            return b;
        }

        Button action(int text, Runnable click) {
            Button b = button(click);
            if (text != 0) b.setText(text);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
            lp.topMargin = dp(8);
            body.addView(b, lp);
            return b;
        }

        void actions(int positive, Runnable click) {
            action(android.R.string.cancel, this::dismiss);
            style(action(positive, click), true, false);
        }

        Button destructive(int text, Runnable click) {
            Button b = action(text, click);
            b.setTextColor(Color.WHITE);
            b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff),
                    shape(context.getColor(R.color.destructive), palette.ink), null));
            return b;
        }

        EditText password(int text) {
            EditText field = input(text, "", false);
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            return field;
        }
    }
}
