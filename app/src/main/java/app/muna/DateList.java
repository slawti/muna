package app.muna;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class DateList {
    private static native int birthdayDaysUntil(int todayYear, int todayDay, int leapBirthdayDay);

    private static final class Entry {
        final String title, date;
        final long remaining;

        Entry(String title, String date, long remaining) {
            this.title = title;
            this.date = date;
            this.remaining = remaining;
        }
    }

    static void render(LinearLayout list, JSONArray dates, int today) throws JSONException {
        Context context = list.getContext();
        LocalDate todayDate = LocalDate.ofEpochDay(today);
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                .withLocale(list.getResources().getConfiguration().getLocales().get(0));
        List<Entry> upcoming = new ArrayList<>(), past = new ArrayList<>();
        for (int i = 0; i < dates.length(); i++) {
            JSONObject record = dates.getJSONObject(i);
            try {
                if (record.has("name")) {
                    if (record.isNull("birthday")) continue;
                    LocalDate birthday = LocalDate.parse(record.getString("birthday"));
                    int remaining = birthdayDaysUntil(todayDate.getYear(), todayDate.getDayOfYear(),
                            birthday.withYear(2000).getDayOfYear());
                    String title = context.getString(R.string.birthday_title, record.getString("name"));
                    upcoming.add(new Entry(title, format.format(todayDate.plusDays(remaining)), remaining));
                    continue;
                }
                LocalDate date = LocalDate.parse(record.getString("date"));
                long remaining = MainActivity.daysUntil(today, Math.toIntExact(date.toEpochDay()));
                (remaining < 0 ? past : upcoming).add(new Entry(record.getString("title"), format.format(date), remaining));
            } catch (DateTimeException | ArithmeticException e) {
                throw new JSONException("Invalid saved date");
            }
        }
        Comparator<Entry> byDay = Comparator.comparingLong(entry -> entry.remaining);
        upcoming.sort(byDay);
        past.sort(byDay.reversed());

        list.removeAllViews();
        Appearance palette = Appearance.read(context);
        if (upcoming.isEmpty()) {
            int message = past.isEmpty() ? R.string.date_empty : R.string.date_no_upcoming;
            text(list, context.getString(message), R.style.DateDetail, palette.muted);
        }
        for (int i = 0; i < upcoming.size(); i++) {
            Entry entry = upcoming.get(i);
            LinearLayout row = card(list, palette);
            String countdown = entry.remaining == 0 ? context.getString(R.string.date_today)
                    : context.getString(entry.remaining == 1 ? R.string.date_one_left : R.string.date_days_left, entry.remaining);
            text(row, countdown, i == 0 ? R.style.DateHero : R.style.DateCountdown, palette.accentText);
            text(row, entry.title, i == 0 ? R.style.DateHeroTitle : R.style.DateTitle, palette.ink);
            text(row, entry.date, R.style.DateDetail, palette.muted);
        }
        if (!past.isEmpty()) {
            TextView heading = text(list, context.getString(R.string.date_past), R.style.DateHeroTitle, palette.ink);
            heading.setPadding(0, list.getResources().getDimensionPixelSize(R.dimen.date_row_space), 0, 0);
            heading.setAccessibilityHeading(true);
            for (Entry entry : past) {
                LinearLayout row = card(list, palette);
                text(row, entry.title, R.style.DateTitle, palette.ink);
                text(row, entry.date, R.style.DateDetail, palette.muted);
            }
        }
    }

    static LinearLayout card(LinearLayout list, Appearance palette) {
        LinearLayout row = new LinearLayout(list.getContext());
        row.setOrientation(LinearLayout.VERTICAL);
        int space = list.getResources().getDimensionPixelSize(R.dimen.date_row_space);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(palette.surface);
        surface.setCornerRadius(list.getResources().getDimension(R.dimen.date_card_radius));
        surface.setStroke(list.getResources().getDimensionPixelSize(R.dimen.date_card_stroke), palette.accentText);
        row.setBackground(surface);
        row.setPadding(space, space, space, space);
        row.setScreenReaderFocusable(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        if (list.getChildCount() > 0) params.topMargin = space;
        list.addView(row, params);
        return row;
    }

    static TextView text(LinearLayout row, String label, int appearance, int color) {
        TextView text = new TextView(row.getContext());
        text.setTextAppearance(appearance);
        text.setTextColor(color);
        text.setText(label);
        row.addView(text);
        return text;
    }
}
