package local.arcvolume;

import android.content.Context;
import java.util.Calendar;

/** The pill's overall look. */
enum Theme {
    FILL("Fill", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 24),
    METER("Meter", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 20),
    OUTLINE("Outline", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 26),
    LIGHT("Light", 0xFFC3C8D1, 0xFF1E1F22, 0xFFD9DDE3, 24),
    BLOCKS("Blocks", 0xFF0B0C14, 0xFFFFFFFF, 0xFF262A3A, 28),
    POCKET("Pocket screen", 0xFFC3CF8A, 0xFF2F3B22, 0xFFAEBB78, 28),
    CONTRAST("High contrast", 0xFF000000, 0xFFFFEB3B, 0xFF000000, 36);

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
    boolean edged() { return this == OUTLINE || this == CONTRAST; }

    /** Whether it has dark writing on a pale pill. */
    boolean pale() { return this == LIGHT || this == POCKET; }

    /** Whether the level is a column of its own, in the space the rest leaves. */
    boolean column() { return this == METER || pixels(); }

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

    /** The theme to use right now: with lightByDay, Light from 7 to 7 and a dark one at night. */
    static Theme now(Theme chosen, boolean lightByDay) {
        if (!lightByDay) return chosen;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 7 && hour < 19) return LIGHT;
        return chosen == LIGHT ? FILL : chosen;
    }

    void save(Context c) {
        Style.prefs(c).edit().putString(Look.key(c, "theme"), name()).apply();
    }
}
