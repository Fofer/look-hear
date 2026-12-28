package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;

/** How the number is written. Each theme remembers its own. */
enum NumberFont {
    REGULAR("Regular"), PIXELS("8-bit"), DIGITAL("Digital"), DOTS("Dots"), ROUND("Rounded");

    final String title;

    NumberFont(String title) { this.title = title; }

    /** Whether Digits draws it. */
    boolean drawn() { return this == DIGITAL || this == DOTS || this == ROUND; }

    NumberFont next() { return values()[(ordinal() + 1) % values().length]; }

    /** What was chosen, or else what goes with the look. */
    static NumberFont or(NumberFont chosen, boolean pixels) { return chosen != null ? chosen : pixels ? PIXELS : REGULAR; }

    /** The one chosen for a theme, or null for its usual one. */
    static NumberFont load(Context c, Theme t) {
        SharedPreferences p = Style.prefs(c);
        try {
            String name = p.getString(Look.key(c, "number_font_" + t.name()), null);
            if (name != null) return valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return p.getBoolean(Look.key(c, "plain_number_" + t.name()), false) ? REGULAR : null; // from version 2.64
    }

    /** Whether what's written is in the theme's color, where there is one. */
    static boolean matches(Context c) { return Style.prefs(c).getBoolean(Look.key(c, "font_matches"), false); }

    static void saveMatches(Context c, boolean on) { Style.prefs(c).edit().putBoolean(Look.key(c, "font_matches"), on).apply(); }

    static void save(Context c, Theme t, NumberFont font) {
        SharedPreferences.Editor e = Style.prefs(c).edit().remove(Look.key(c, "plain_number_" + t.name()));
        String key = Look.key(c, "number_font_" + t.name());
        if (font == null) e.remove(key); else e.putString(key, font.name());
        e.apply();
    }
}
