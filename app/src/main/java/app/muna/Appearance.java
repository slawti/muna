package app.muna;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.ContextThemeWrapper;

/** Only these display preferences are available before the vault opens. */
final class Appearance {
    final String mode;
    final int background, surface, ink, muted, accent, accentText, onAccent, outline, selection;

    static Appearance read(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
        String mode = prefs.getString("mode", "dark");
        return new Appearance(context, mode, prefs.getInt("accent", context.getColor(R.color.default_accent)));
    }

    static void save(Context context, String mode, int accent) {
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit()
                .putString("mode", mode).putInt("accent", accent).apply();
    }

    Context themedContext(Context base) {
        ContextThemeWrapper wrapper = new ContextThemeWrapper(base, R.style.Muna);
        Configuration config = new Configuration();
        config.uiMode = mode.equals("light") ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES;
        wrapper.applyOverrideConfiguration(config);
        return wrapper;
    }

    Appearance(Context context, String mode, int accent) {
        this.mode = mode;
        this.accent = accent | Color.BLACK;
        Context themed = themedContext(context);
        background = mode.equals("oled") ? Color.BLACK : themed.getColor(R.color.paper);
        surface = mode.equals("oled") ? themed.getColor(R.color.oled_surface) : themed.getColor(R.color.card_surface);
        ink = themed.getColor(R.color.ink);
        muted = themed.getColor(R.color.muted);
        outline = themed.getColor(R.color.divider);
        selection = mix(background, this.accent, 0.18f);
        onAccent = contrast(Color.WHITE, this.accent) > contrast(Color.BLACK, this.accent) ? Color.WHITE : Color.BLACK;
        int readable = this.accent;
        for (int step = 1; step <= 20 && (contrast(readable, background) < 4.5
                || contrast(readable, surface) < 4.5 || contrast(readable, selection) < 4.5); step++) {
            readable = mix(this.accent, ink, step / 20f);
        }
        accentText = readable;
    }

    private static int mix(int from, int to, float ratio) {
        return Color.rgb(Math.round(Color.red(from) * (1 - ratio) + Color.red(to) * ratio),
                Math.round(Color.green(from) * (1 - ratio) + Color.green(to) * ratio),
                Math.round(Color.blue(from) * (1 - ratio) + Color.blue(to) * ratio));
    }

    private static double contrast(int first, int second) {
        double a = Color.luminance(first), b = Color.luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }
}
