package app.muna;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;
import java.util.function.Consumer;

final class PickerCalendar {
    private final Editors.Sheet sheet;
    private final LocalDate today = LocalDate.now();
    private final LocalDate limit;
    private final EditText year;
    private final TextView heading;
    private final LinearLayout weeks;
    private final Button prev, next, ok;
    private LocalDate selected;
    private YearMonth month;

    PickerCalendar(Editors.Sheet sheet, LocalDate value, boolean birthday, Consumer<LocalDate> save) {
        this.sheet = sheet;
        selected = value == null ? today : value;
        limit = birthday ? today : LocalDate.of(9999, 12, 31);
        month = YearMonth.from(selected);
        year = sheet.number(R.string.editor_year, Integer.toString(month.getYear()));
        sheet.action(R.string.editor_go, () -> {
            int y = sheet.read(year, 1, limit.getYear());
            if (y > 0) render(YearMonth.of(y, month.getMonth()));
        });
        LinearLayout nav = row(sheet.body);
        prev = sheet.button(() -> render(month.minusMonths(1)));
        prev.setText("‹");
        prev.setContentDescription(sheet.context.getString(R.string.editor_prev));
        nav.addView(prev, sheet.dp(48), -2);
        heading = new TextView(sheet.context);
        heading.setTextAppearance(R.style.DateTitle);
        heading.setTextColor(sheet.palette.ink);
        heading.setGravity(Gravity.CENTER);
        heading.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        nav.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        next = sheet.button(() -> render(month.plusMonths(1)));
        next.setText("›");
        next.setContentDescription(sheet.context.getString(R.string.editor_next));
        nav.addView(next, sheet.dp(48), -2);
        weeks = new LinearLayout(sheet.context);
        weeks.setOrientation(LinearLayout.VERTICAL);
        sheet.body.addView(weeks, -1, -2);
        sheet.action(android.R.string.cancel, sheet::dismiss);
        ok = sheet.action(android.R.string.ok, () -> {
            int y = sheet.read(year, 1, limit.getYear());
            if (y < 0) return;
            if (y != month.getYear()) {
                render(month.withYear(y));
                return;
            }
            save.accept(selected);
            sheet.dismiss();
        });
        sheet.style(ok, true, false);
        render(month);
        sheet.show(true);
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(sheet.context);
        row.setGravity(Gravity.CENTER);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private void cell(LinearLayout row, View view) {
        row.addView(view, new LinearLayout.LayoutParams(0, view instanceof android.widget.Space ? 0 : -2, 1));
    }

    private void render(YearMonth target) {
        YearMonth last = YearMonth.from(limit);
        month = target.isAfter(last) ? last : target;
        year.setText(Integer.toString(month.getYear()));
        prev.setEnabled(month.isAfter(YearMonth.of(1, 1)));
        next.setEnabled(month.isBefore(last));
        heading.setText(month.format(DateTimeFormatter.ofPattern("LLLL uuuu")));
        weeks.removeAllViews();
        Locale locale = Locale.getDefault();
        DayOfWeek start = WeekFields.of(locale).getFirstDayOfWeek();
        LinearLayout labels = row(weeks);
        for (int i = 0; i < 7; i++) {
            TextView label = new TextView(sheet.context);
            label.setGravity(Gravity.CENTER);
            label.setTextAppearance(R.style.DateDetail);
            label.setTextColor(sheet.palette.muted);
            label.setText(start.plus(i).getDisplayName(TextStyle.NARROW, locale));
            cell(labels, label);
        }
        int offset = Math.floorMod(month.atDay(1).getDayOfWeek().getValue() - start.getValue(), 7);
        int count = month.lengthOfMonth();
        LinearLayout week = null;
        for (int i = 0; i < (offset + count + 6) / 7 * 7; i++) {
            if (i % 7 == 0) week = row(weeks);
            int n = i - offset + 1;
            if (n < 1 || n > count) {
                cell(week, new android.widget.Space(sheet.context));
                continue;
            }
            LocalDate date = month.atDay(n);
            Button day = sheet.button(() -> {
                selected = date;
                render(month);
            });
            day.setText(Integer.toString(n));
            String full = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL));
            day.setContentDescription(date.equals(today) ? sheet.context.getString(R.string.editor_today, full) : full);
            day.setEnabled(!date.isAfter(limit));
            if (!day.isEnabled()) day.setAlpha(.45f);
            day.setSelected(date.equals(selected));
            sheet.style(day, day.isSelected(), date.equals(today));
            // Space the outlines while keeping the whole cell tappable.
            Drawable background = day.getBackground();
            day.setBackground(null);
            day.setBackground(new InsetDrawable(background, sheet.dp(2)));
            if (day.isSelected() && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                day.setAlpha(.6f);
                Motion.preferHighRate(day);
                day.animate().alpha(1).setDuration(180).start();
            }
            cell(week, day);
        }
        ok.setEnabled(month.equals(YearMonth.from(selected)) && !selected.isAfter(limit));
        ok.setAlpha(ok.isEnabled() ? 1 : .45f);
    }
}
