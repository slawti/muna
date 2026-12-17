package app.muna;

final class SettingsColor {
    static boolean valid(String value) {
        return value.length() == 7 && value.matches("#[0-9A-Fa-f]{6}");
    }
}
