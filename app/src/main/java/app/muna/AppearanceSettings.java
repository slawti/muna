package app.muna;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;

import java.util.Locale;

final class AppearanceSettings {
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

        int[] colors = {R.color.preset_forest, R.color.preset_blue, R.color.preset_plum};
        int[] presetIds = {R.id.accent_forest, R.id.accent_blue, R.id.accent_plum};
        for (int i = 0; i < colors.length; i++) {
            int color = themedContext.getColor(colors[i]);
            RadioButton preset = option(page, presetIds[i], p, color == p.accent);
            preset.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, chip(themedContext, color, p.outline), null);
            preset.setOnClickListener(v -> activity.changeAppearance(p.mode, color));
        }

        EditText hex = page.findViewById(R.id.accent_hex);
        TextView preview = page.findViewById(R.id.accent_preview);
        Button apply = page.findViewById(R.id.accent_apply);
        hex.setTextColor(p.ink);
        hex.setBackgroundTintList(ColorStateList.valueOf(p.accentText));
        preview.setTextColor(p.muted);
        hex.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                String value = s.toString();
                boolean valid = value.matches("#[0-9A-Fa-f]{6}");
                apply.setEnabled(valid);
                apply.setBackgroundTintList(ColorStateList.valueOf(valid ? p.accent : p.selection));
                apply.setTextColor(valid ? p.onAccent : p.muted);
                if (valid) {
                    preview.setText(themedContext.getString(R.string.appearance_preview, value.toUpperCase(Locale.ROOT)));
                    preview.setCompoundDrawablesRelativeWithIntrinsicBounds(chip(themedContext, Color.parseColor(value), p.outline), null, null, null);
                } else {
                    preview.setText(R.string.appearance_format);
                    preview.setCompoundDrawables(null, null, null, null);
                }
            }
        });
        hex.setText(String.format(Locale.ROOT, "#%06X", p.accent & 0xFFFFFF));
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
