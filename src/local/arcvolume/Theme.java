package local.arcvolume;

import android.content.Context;

/** The pill's overall look. */
enum Theme {
    FILL("Fill", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 24),
    METER("Meter", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 20),
    OUTLINE("Outline", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 26),
    SLIDER("Slider", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 24),
    MOVING("Moving number", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 22),
    LIGHT("Light", 0xFFC3C8D1, 0xFF1E1F22, 0xFFD9DDE3, 24),
    BLOCKS("Blocks", 0xFF0B0C14, 0xFFFFFFFF, 0xFF262A3A, 28),
    POCKET("Pocket screen", 0xFFC3CF8A, 0xFF2F3B22, 0xFFAEBB78, 28),
    CONTRAST("High contrast", 0xFF000000, 0xFFFFEB3B, 0xFF000000, 36),
    CONTRAST_LIGHT("High contrast, light", 0xFFFFEB3B, 0xFF000000, 0xFFFFEB3B, 36);

    static final int TILE = 0xFF303134; // behind the thumbnails, and the pill when its fill is gray

    final String title;
    final int pill, ink, button; // colors
    final float numberSize; // in dp

    Theme(String title, int pill, int ink, int button, float numberSize) {
        this.title = title;
        this.pill = pill;
        this.ink = ink;
        this.button = button;
        this.numberSize = numberSize;
    }

    boolean pixels() { return this == BLOCKS || this == POCKET; }

    /** Whether the level is a border around the pill. */
    boolean edged() { return this == OUTLINE || contrast(); }

    /** One made for reading: yellow or white on black, or black on either. */
    boolean contrast() { return this == CONTRAST || this == CONTRAST_LIGHT; }

    /** Whether it has dark writing on a pale pill. */
    boolean pale() { return this == LIGHT || this == POCKET || this == CONTRAST_LIGHT; }

    /** Whether the level is a column of its own, in the space the rest leaves. */
    boolean column() { return meterLike() || pixels(); }

    /** Whether the level fills the pill from the bottom, in the theme's color or gray. */
    boolean filled() { return this == FILL || this == MOVING; }

    /** A thin level of its own between the number and the icon: Meter's bar, or Slider's track and knob. */
    boolean meterLike() { return this == METER || this == SLIDER; }

    static Theme load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString(Look.key(c, "theme"), FILL.name()));
        } catch (IllegalArgumentException e) {
            return FILL; // also what used to be Classic and Color
        }
    }

    static boolean lightByDay(Context c) { return Style.prefs(c).getBoolean(Look.key(c, "light_by_day"), false); }

    static void saveLightByDay(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean(Look.key(c, "light_by_day"), on).apply();
    }

    /** When it's day. Every input has the same hours. */
    static Hours day(Context c) {
        return new Hours(Style.prefs(c).getInt("day_from", 7), Style.prefs(c).getInt("day_until", 19));
    }

    static void saveDay(Context c, Hours day) {
        Style.prefs(c).edit().putInt("day_from", day.from).putInt("day_until", day.until).apply();
    }

    /** The theme to use right now: with lightByDay, Light during the day and a dark one at night. */
    static Theme now(Context c, Theme chosen, boolean lightByDay) {
        if (!lightByDay) return chosen;
        if (day(c).now()) return LIGHT;
        return chosen == LIGHT ? FILL : chosen;
    }

    void save(Context c) {
        Style.prefs(c).edit().putString(Look.key(c, "theme"), name()).apply();
    }
}
