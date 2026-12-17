package app.muna;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

final class AppearanceSettings {
    static String summary(Context context, Appearance p) {
        int mode = p.mode.equals("light") ? R.string.appearance_light : p.mode.equals("oled") ? R.string.appearance_oled : R.string.appearance_dark;
        String color = p.accent == context.getColor(R.color.preset_blue) ? context.getString(R.string.appearance_blue)
                : p.accent == context.getColor(R.color.preset_forest) ? context.getString(R.string.appearance_forest)
                : p.accent == context.getColor(R.color.preset_plum) ? context.getString(R.string.appearance_plum) : hex(p.accent);
        return context.getString(mode) + " · " + color;
    }

    private static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    static View create(MainActivity activity, Context themedContext) {
        Appearance p = Appearance.read(themedContext);
        View page = LayoutInflater.from(themedContext).inflate(R.layout.appearance_settings, null);
        page.setBackgroundColor(p.background);
        for (int id : new int[]{R.id.appearance_title, R.id.appearance_mode, R.id.appearance_accent, R.id.appearance_custom}) {
            ((TextView) page.findViewById(id)).setTextColor(p.ink);
        }

        String[] modes = {"light", "dark", "oled"};
        int[] modeIds = {R.id.mode_light, R.id.mode_dark, R.id.mode_oled};
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            RadioButton option = option(page, modeIds[i], p, mode.equals(p.mode));
            option.setOnClickListener(v -> { if (!mode.equals(p.mode)) activity.changeAppearance(mode, p.accent); });
        }

        EditText hex = page.findViewById(R.id.accent_hex);
        int[] colors = {R.color.preset_forest, R.color.preset_blue, R.color.preset_plum};
        int[] presetIds = {R.id.accent_forest, R.id.accent_blue, R.id.accent_plum};
        for (int i = 0; i < colors.length; i++) {
            int color = themedContext.getColor(colors[i]);
            RadioButton preset = option(page, presetIds[i], p, color == p.accent);
            preset.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, chip(themedContext, color, p.outline), null);
            preset.setOnClickListener(v -> hex.setText(hex(color)));
        }

        RadioGroup presets = (RadioGroup) page.findViewById(R.id.accent_blue).getParent();
        SeekBar[] bars = {page.findViewById(R.id.red), page.findViewById(R.id.green), page.findViewById(R.id.blue)};
        int[] channels = {R.color.channel_red, R.color.channel_green, R.color.channel_blue};
        for (int i = 0; i < bars.length; i++) {
            ColorStateList tint = ColorStateList.valueOf(themedContext.getColor(channels[i]));
            bars[i].setProgressTintList(tint);
            bars[i].setThumbTintList(tint);
            bars[i].setProgressBackgroundTintList(ColorStateList.valueOf(p.outline));
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {}
                public void onProgressChanged(SeekBar bar, int value, boolean user) {
                    if (user) hex.setText(hex(Color.rgb(bars[0].getProgress(), bars[1].getProgress(), bars[2].getProgress())));
                }
            });
        }
        TextView countdown = page.findViewById(R.id.sample_countdown);
        TextView tab = page.findViewById(R.id.sample_tab);
        TextView preview = page.findViewById(R.id.accent_preview);
        Button apply = page.findViewById(R.id.accent_apply);
        apply.setBackgroundTintList(null);
        GradientDrawable button = new GradientDrawable();
        button.setCornerRadius(page.getResources().getDimension(R.dimen.settings_radius));
        button.setStroke(page.getResources().getDimensionPixelSize(R.dimen.tab_outline_width), p.outline);
        apply.setBackground(new RippleDrawable(ColorStateList.valueOf(p.muted), button, null));
        hex.setTextColor(p.ink);
        hex.setBackgroundTintList(ColorStateList.valueOf(p.accentText));
        preview.setTextColor(p.muted);
        hex.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                String value = s.toString();
                boolean valid = SettingsColor.valid(value);
                apply.setEnabled(valid);
                presets.clearCheck();
                countdown.setVisibility(valid ? View.VISIBLE : View.GONE);
                tab.setVisibility(valid ? View.VISIBLE : View.GONE);
                if (valid) {
                    int color = Color.parseColor(value);
                    for (int i = 0; i < colors.length; i++) if (color == themedContext.getColor(colors[i])) presets.check(presetIds[i]);
                    bars[0].setProgress(Color.red(color));
                    bars[1].setProgress(Color.green(color));
                    bars[2].setProgress(Color.blue(color));
                    Appearance sample = new Appearance(themedContext, p.mode, color);
                    countdown.setTextColor(sample.accentText);
                    tab.setTextColor(sample.accentText);
                    tab.setCompoundDrawableTintList(ColorStateList.valueOf(sample.accentText));
                    GradientDrawable fill = new GradientDrawable();
                    fill.setColor(sample.selection);
                    fill.setCornerRadius(page.getResources().getDimension(R.dimen.tab_highlight_radius));
                    fill.setStroke(page.getResources().getDimensionPixelSize(R.dimen.tab_outline_width), sample.accentText);
                    tab.setBackground(fill);
                    button.setColor(color);
                    apply.setTextColor(sample.onAccent);
                    preview.setText(themedContext.getString(R.string.appearance_preview, value.toUpperCase(Locale.ROOT)));
                    preview.setCompoundDrawablesRelativeWithIntrinsicBounds(chip(themedContext, Color.parseColor(value), p.outline), null, null, null);
                } else {
                    button.setColor(p.surface);
                    apply.setTextColor(p.muted);
                    preview.setText(R.string.appearance_format);
                    preview.setCompoundDrawables(null, null, null, null);
                }
            }
        });
        hex.setText(hex(p.accent));
        Button reset = page.findViewById(R.id.appearance_reset);
        reset.setTextColor(p.accentText);
        reset.setOnClickListener(v -> activity.changeAppearance("dark", themedContext.getColor(R.color.default_accent)));
        apply.setOnClickListener(v -> activity.changeAppearance(p.mode, Color.parseColor(hex.getText().toString())));
        return page;
    }

    private static RadioButton option(View page, int id, Appearance p, boolean checked) {
        RadioButton option = page.findViewById(id);
        option.setTextColor(p.ink);
        option.setButtonTintList(ColorStateList.valueOf(p.accentText));
        option.setChecked(checked);
        return option;
    }

    private static GradientDrawable chip(Context context, int color, int outline) {
        GradientDrawable chip = new GradientDrawable();
        chip.setShape(GradientDrawable.OVAL);
        chip.setColor(color);
        chip.setStroke(Math.round(context.getResources().getDisplayMetrics().density), outline);
        int size = context.getResources().getDimensionPixelSize(R.dimen.appearance_chip_size);
        chip.setSize(size, size);
        return chip;
    }
}
