package app.muna;

import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.TextView;

final class TabShell {
    static void bind(MainActivity activity, int initialTab) {
        View shell = activity.findViewById(R.id.shell);
        View masthead = activity.findViewById(R.id.masthead);
        shell.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            masthead.setVisibility(insets.isVisible(WindowInsets.Type.ime()) ? View.GONE : View.VISIBLE);
            return insets;
        });
        shell.requestApplyInsets();

        ViewGroup pages = activity.findViewById(R.id.pages);
        ViewGroup tabs = activity.findViewById(R.id.tab_bar);
        View highlight = activity.findViewById(R.id.tab_highlight);
        Motion.preferHighRate(highlight);
        Appearance palette = Appearance.read(tabs.getContext());
        activity.findViewById(R.id.tab_surface).setBackgroundColor(palette.surface);
        activity.findViewById(R.id.tab_divider).setBackgroundColor(palette.outline);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(palette.selection);
        fill.setStroke(tabs.getResources().getDimensionPixelSize(R.dimen.tab_highlight_stroke), palette.accentText);
        fill.setCornerRadius(tabs.getResources().getDimension(R.dimen.tab_highlight_radius));
        highlight.setBackground(fill);
        ColorStateList label = new ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                new int[]{palette.accentText, palette.muted});
        LayoutInflater inflater = LayoutInflater.from(pages.getContext());
        for (int i = 0; i < tabs.getChildCount(); i++) {
            int index = i;
            Button tab = (Button) tabs.getChildAt(i);
            if (i == 3) {
                pages.addView(new SettingsPage(activity, tabs, initialTab == 3));
            } else if (i == 1) {
                inflater.inflate(R.layout.contacts, pages, true);
            } else if (i == 2) {
                View page = inflater.inflate(R.layout.tab_placeholder, pages, false);
                TextView title = page.findViewById(R.id.page_title);
                TextView message = page.findViewById(R.id.page_message);
                title.setText(tab.getText());
                title.setTextColor(palette.ink);
                message.setText(R.string.workout_placeholder);
                message.setTextColor(palette.muted);
                pages.addView(page);
            }
            pages.getChildAt(i).setAccessibilityPaneTitle(tab.getText());
            pages.getChildAt(i).setVisibility(i == initialTab ? View.VISIBLE : View.GONE);
            tab.setSelected(i == initialTab);
            tab.setTextColor(label);
            tab.setCompoundDrawableTintList(label);
            tab.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                if (tab.isSelected()) positionHighlight(highlight, tab, false);
            });
            tab.setOnClickListener(v -> {
                if (index == 3) ((SettingsPage) pages.getChildAt(index)).back();
                if (tab.isSelected()) return;
                activity.tabIndex = index;
                activity.getWindow().getInsetsController().hide(WindowInsets.Type.ime());
                for (int j = 0; j < tabs.getChildCount(); j++) {
                    tabs.getChildAt(j).setSelected(j == index);
                    pages.getChildAt(j).setVisibility(j == index ? View.VISIBLE : View.GONE);
                }
                positionHighlight(highlight, tab, ValueAnimator.areAnimatorsEnabled());
            });
        }
    }

    static boolean back(MainActivity activity) {
        ViewGroup pages = activity.findViewById(R.id.pages);
        return activity.tabIndex == 3 && pages != null && ((SettingsPage) pages.getChildAt(3)).back();
    }

    private static void positionHighlight(View highlight, View tab, boolean animate) {
        ViewGroup.LayoutParams size = highlight.getLayoutParams();
        if (size.width != tab.getWidth() || size.height != tab.getHeight()) {
            size.width = tab.getWidth();
            size.height = tab.getHeight();
            highlight.setLayoutParams(size);
        }
        highlight.animate().cancel();
        if (animate) highlight.animate().translationX(tab.getLeft()).setDuration(180).start();
        else highlight.setTranslationX(tab.getLeft());
    }
}
