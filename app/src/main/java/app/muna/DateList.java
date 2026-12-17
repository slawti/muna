package app.muna;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

final class DateList {
    static void render(LinearLayout list, JSONArray dates, int today, int[] projection) throws JSONException {
        Context context = list.getContext();
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                .withLocale(list.getResources().getConfiguration().getLocales().get(0));

        list.removeAllViews();
        Appearance palette = Appearance.read(context);
        int first = 1 + projection[0];
        if (first == projection.length || projection[first + 1] < 0) {
            int message = first == projection.length ? R.string.date_empty : R.string.date_no_upcoming;
            text(list, context.getString(message), R.style.DateDetail, palette.muted);
        }
        boolean past = false;
        for (int i = first; i < projection.length; i += 2) {
            int index = projection[i], remaining = projection[i + 1];
            JSONObject record = dates.getJSONObject(index < 0 ? ~index : index);
            String title = index < 0 ? context.getString(R.string.birthday_title, record.getString("name"))
                    : record.getString("title");
            if (!past && remaining < 0) {
                past = true;
                TextView heading = text(list, context.getString(R.string.date_past), R.style.DateHeroTitle, palette.ink);
                heading.setPadding(0, list.getResources().getDimensionPixelSize(R.dimen.date_row_space), 0, 0);
                heading.setAccessibilityHeading(true);
            }
            LinearLayout row = card(list, palette);
            boolean hero = i == first && !past;
            if (!past) {
                String countdown = remaining == 0 ? context.getString(R.string.date_today)
                        : context.getString(remaining == 1 ? R.string.date_one_left : R.string.date_days_left, remaining);
                text(row, countdown, hero ? R.style.DateHero : R.style.DateCountdown, palette.accentText);
            }
            text(row, title, hero ? R.style.DateHeroTitle : R.style.DateTitle, palette.ink);
            String date = format.format(LocalDate.ofEpochDay((long) today + remaining));
            text(row, date, R.style.DateDetail, palette.muted);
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
