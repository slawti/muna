package app.muna;

public class SettingsColorTest {
    public static void main(String[] args) {
        for (String color : new String[]{"#44658B", "#ffffff", "#000000", "#FFaa33"}) {
            if (!SettingsColor.valid(color)) throw new AssertionError(color);
        }
        for (String color : new String[]{"", "#123", "44658B", "#FFFFFFFF", "#00gg00", "#123456 "}) {
            if (SettingsColor.valid(color)) throw new AssertionError(color);
        }
    }
}
