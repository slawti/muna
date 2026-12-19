package app.muna;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.function.Consumer;

abstract class RecordList extends BaseAdapter {
    final Context context;
    final Appearance palette;
    final DateTimeFormatter dateFormat;
    final Locale locale;
    ListRows rows;
    private String query = "";
    private Records records;
    private boolean contacts;
    private Search.Requests search;

    RecordList(ListView list) {
        Motion.preferHighRate(list);
        context = list.getContext();
        palette = Appearance.read(context);
        locale = list.getResources().getConfiguration().getLocales().get(0);
        dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale);
        list.setDivider(new ColorDrawable(0));
        list.setDividerHeight(list.getResources().getDimensionPixelSize(R.dimen.date_row_space));
        list.setSaveEnabled(false);
    }

    void submit(ListView list, Records records, boolean contacts, Consumer<Records.Record> edit) {
        if (this.records != null && this.records.rows != records.rows && query.isEmpty()) search = null;
        this.records = records;
        this.contacts = contacts;
        rows = new ListRows(searching() ? new int[]{0} : records.projection, contacts);
        if (list.getAdapter() == null) list.setAdapter(this);
        else notifyDataSetChanged();
        if (searching()) filter(list);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (view instanceof Card && position >= 0 && position < getCount() && isEnabled(position)
                    && id == getItemId(position) && ((Card) view).id == id) edit.accept(getItem(position));
        });
    }

    void setQuery(ListView list, VaultWork work, String query) {
        query = query.trim();
        if (query.equals(this.query)) return;
        this.query = query;
        if (search == null) search = new Search.Requests(work, context.getString(R.string.birthday_title, ""));
        filter(list);
    }

    private void filter(ListView list) {
        search.run(records, contacts, query, result -> {
            rows = new ListRows(result, contacts);
            notifyDataSetChanged();
            list.setSelection(0);
        }, () -> android.widget.Toast.makeText(context, R.string.search_failed, android.widget.Toast.LENGTH_SHORT).show());
    }

    boolean searching() { return !query.trim().isEmpty(); }

    @Override public int getCount() { return rows.count; }
    @Override public boolean hasStableIds() { return true; }
    @Override public boolean areAllItemsEnabled() { return false; }
    @Override public boolean isEnabled(int position) { return rows.enabled(position); }
    // Labels have no record; the click handler checks the row type before using it.
    @Override public Records.Record getItem(int position) {
        return isEnabled(position) ? records.rows[rows.index(position)] : Records.NONE;
    }
    @Override public long getItemId(int position) {
        return isEnabled(position) ? getItem(position).id : -getItemViewType(position) - 2L;
    }

    @Override public int getViewTypeCount() { return 5; }
    @Override public int getItemViewType(int position) {
        if (position == 0) return 0;
        if (position == rows.past) return 1;
        if (!isEnabled(position)) return 2;
        return !rows.contacts && position == 1 ? 3 : 4;
    }

    @Override public View getView(int position, View recycled, ViewGroup parent) {
        int type = getItemViewType(position);
        if (type < 3) {
            TextView label = recycled == null ? new TextView(context) : (TextView) recycled;
            label.setTextAppearance(type == 0 ? R.style.Heading : type == 1 ? R.style.DateHeroTitle : R.style.DateDetail);
            label.setTextColor(type == 2 ? palette.muted : palette.ink);
            label.setAccessibilityHeading(type != 2);
            if (type == 0) label.setText(rows.contacts ? R.string.tab_contacts : R.string.home);
            else if (type == 1) label.setText(R.string.date_past);
            else label.setText(searching() && rows.past < 0 ? R.string.search_none : rows.contacts ? R.string.contacts_empty : rows.past < 0
                    ? R.string.date_empty : R.string.date_no_upcoming);
            return label;
        }
        Card card = recycled == null ? new Card(type == 3) : (Card) recycled;
        card.id = getItemId(position);
        bind(card, getItem(position), position);
        return card;
    }

    abstract void bind(Card card, Records.Record record, int position);

    final class Card extends LinearLayout {
        long id;
        final TextView title, accent, detail;

        Card(boolean hero) {
            super(RecordList.this.context);
            setOrientation(VERTICAL);
            int space = getResources().getDimensionPixelSize(R.dimen.date_row_space);
            GradientDrawable surface = new GradientDrawable();
            surface.setColor(new ColorStateList(new int[][]{{android.R.attr.state_pressed},
                    {android.R.attr.state_selected}, {}}, new int[]{palette.selection, palette.selection, palette.surface}));
            surface.setCornerRadius(getResources().getDimension(R.dimen.date_card_radius));
            surface.setStroke(getResources().getDimensionPixelSize(R.dimen.date_card_stroke), palette.accentText);
            setBackground(surface);
            setPadding(space, space, space, space);
            setMinimumHeight(4 * space);
            setScreenReaderFocusable(true);
            title = text(hero ? R.style.DateHeroTitle : R.style.DateTitle, palette.ink);
            accent = text(hero ? R.style.DateHero : R.style.DateCountdown, palette.accentText);
            detail = text(R.style.DateDetail, palette.muted);
            addView(rows.contacts ? title : accent);
            addView(rows.contacts ? accent : title);
            addView(detail);
        }

        private TextView text(int style, int color) {
            TextView label = new TextView(getContext());
            label.setTextAppearance(style);
            label.setTextColor(color);
            return label;
        }

        void update(String name, String highlight, String description) {
            set(title, name);
            set(accent, highlight);
            set(detail, description);
        }

        private void set(TextView label, String value) {
            if (!value.contentEquals(label.getText())) label.setText(value);
            label.setVisibility(value.isEmpty() ? GONE : VISIBLE);
        }
    }
}
