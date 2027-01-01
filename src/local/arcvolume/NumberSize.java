package local.arcvolume;

import android.content.Context;

/** How big the number starts out, before it grows. It's saved with the font. */
enum NumberSize {
    SMALL("Small", 0.66f), MEDIUM("Medium", 0.82f), LARGE("Large", 1);

    final String title;
    final float scale;

    NumberSize(String title, float scale) {
        this.title = title;
        this.scale = scale;
    }

    NumberSize next() { return values()[(ordinal() + 1) % values().length]; }

    static NumberSize load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString(Look.key(c, "number_size"), MEDIUM.name()));
        } catch (IllegalArgumentException e) {
            return MEDIUM;
        }
    }

    void save(Context c) { Style.prefs(c).edit().putString(Look.key(c, "number_size"), name()).apply(); }
}
