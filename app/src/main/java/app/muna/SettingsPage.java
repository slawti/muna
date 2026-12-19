package app.muna;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

final class SettingsPage extends ScrollView {
    private final MainActivity activity;
    private final ViewGroup tabs;
    private final Appearance palette;
    private final SharedPreferences navigation;
    private boolean detail;

    SettingsPage(MainActivity activity, ViewGroup tabs, boolean restoringAppearance) {
        super(tabs.getContext());
        Motion.preferHighRate(this);
        this.activity = activity;
        this.tabs = tabs;
        palette = Appearance.read(getContext());
        navigation = activity.getSharedPreferences("navigation", 0);
        setId(R.id.settings_scroll);
        setSaveEnabled(false);
        tabs.getChildAt(1).setVisibility(navigation.getBoolean("contacts", true) ? VISIBLE : GONE);
        tabs.getChildAt(2).setVisibility(navigation.getBoolean("workout", true) ? VISIBLE : GONE);
        show(restoringAppearance ? R.string.appearance_title : R.string.tab_settings);
    }

    boolean back() {
        if (!detail) return false;
        activity.getWindow().getInsetsController().hide(WindowInsets.Type.ime());
        show(R.string.tab_settings);
        return true;
    }

    private void show(int title) {
        removeAllViews();
        detail = title != R.string.tab_settings;
        setAccessibilityPaneTitle(activity.getString(title));
        LinearLayout body;
        if (title == R.string.appearance_title) {
            body = (LinearLayout) AppearanceSettings.create(activity, getContext());
        } else {
            body = new LinearLayout(getContext());
            body.setOrientation(LinearLayout.VERTICAL);
            int margin = getResources().getDimensionPixelSize(R.dimen.settings_margin);
            body.setPadding(margin, margin, margin, margin);
            TextView heading = new TextView(getContext());
            heading.setTextAppearance(R.style.Heading);
            heading.setAccessibilityHeading(true);
            heading.setText(title);
            body.addView(heading);
            if (title == R.string.bottom_navigation) {
                toggle(body, 1, "contacts");
                toggle(body, 2, "workout");
            } else if (title == R.string.backup_title) {
                TextView note = new TextView(getContext());
                note.setTextAppearance(R.style.DateDetail);
                note.setTextColor(palette.muted);
                note.setText(R.string.backup_note);
                body.addView(note);
                action(body, R.string.backup_export, activity::startExport);
                action(body, R.string.backup_restore, activity::startRestore);
            } else if (title == R.string.data_title) {
                TextView note = new TextView(getContext());
                note.setTextAppearance(R.style.DateDetail);
                note.setTextColor(palette.muted);
                note.setText(R.string.data_note);
                body.addView(note);
                action(body, R.string.clear_all, getContext().getColor(R.color.destructive_text), activity::clearAll);
            } else {
                int count = 2;
                for (int i = 1; i <= 2; i++) if (tabs.getChildAt(i).getVisibility() == VISIBLE) count++;
                category(body, R.string.appearance_title, AppearanceSettings.summary(getContext(), palette));
                category(body, R.string.bottom_navigation, activity.getString(R.string.visible_tabs, count));
                category(body, R.string.backup_title, activity.getString(R.string.backup_summary));
                category(body, R.string.data_title, activity.getString(R.string.data_summary));
            }
        }
        if (detail) {
            Button back = new Button(getContext(), null, 0, R.style.SettingsRow);
            back.setText(R.string.settings_back);
            back.setTextColor(palette.accentText);
            back.setOnClickListener(v -> back());
            body.addView(back, 0);
        }
        addView(body);
        scrollTo(0, 0);
    }

    private void toggle(LinearLayout body, int index, String key) {
        Switch row = new Switch(getContext());
        Button tab = (Button) tabs.getChildAt(index);
        row.setText(tab.getText());
        row.setTextAppearance(R.style.SettingsRow);
        row.setTextColor(palette.ink);
        row.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.appearance_chip_size) * 2);
        row.setSaveEnabled(false);
        row.setChecked(tab.getVisibility() == VISIBLE);
        row.setThumbTintList(ColorStateList.valueOf(palette.accentText));
        row.setTrackTintList(ColorStateList.valueOf(palette.outline));
        row.setOnCheckedChangeListener((button, checked) -> {
            navigation.edit().putBoolean(key, checked).apply();
            tab.setVisibility(checked ? VISIBLE : GONE);
        });
        body.addView(row);
    }

    private void action(LinearLayout body, int text, Runnable click) {
        action(body, text, palette.ink, click);
    }

    private void action(LinearLayout body, int text, int color, Runnable click) {
        Button row = new Button(getContext(), null, 0, R.style.SettingsRow);
        row.setText(text);
        row.setTextColor(color);
        GradientDrawable card = new GradientDrawable();
        card.setCornerRadius(getResources().getDimension(R.dimen.settings_radius));
        card.setColor(palette.surface);
        card.setStroke(getResources().getDimensionPixelSize(R.dimen.tab_outline_width), palette.outline);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.accentText), card, null));
        int gap = getResources().getDimensionPixelSize(R.dimen.settings_gap);
        row.setPadding(gap, gap, gap, gap);
        row.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        size.topMargin = gap;
        body.addView(row, size);
    }

    private void category(LinearLayout body, int title, String summary) {
        Button row = new Button(getContext(), null, 0, R.style.SettingsRow);
        SpannableString label = new SpannableString(activity.getString(R.string.settings_row, activity.getString(title), summary));
        label.setSpan(new RelativeSizeSpan(15f / 18), label.length() - summary.length(), label.length(), 0);
        row.setText(label);
        row.setTextColor(palette.ink);
        GradientDrawable card = new GradientDrawable();
        card.setCornerRadius(getResources().getDimension(R.dimen.settings_radius));
        card.setColor(palette.surface);
        card.setStroke(getResources().getDimensionPixelSize(R.dimen.tab_outline_width), palette.outline);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.accentText), card, null));
        int gap = getResources().getDimensionPixelSize(R.dimen.settings_gap);
        row.setPadding(gap, gap, gap, gap);
        row.setOnClickListener(v -> show(title));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        size.topMargin = gap;
        body.addView(row, size);
    }
}
