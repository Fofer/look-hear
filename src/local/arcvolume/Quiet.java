package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;

/** Quiet at night: a dimmer pill where nothing moves, between the hours the user chooses. */
final class Quiet {
    private static final String ON = "quiet"; // the hour it starts, with 24 for midnight, or 0 if it's off

    static boolean on(Context c) { return Style.prefs(c).getInt(ON, 0) != 0; }

    /** Kept while it's off, too. */
    static Hours hours(Context c) {
        SharedPreferences p = Style.prefs(c);
        int from = p.getInt(ON, 0);
        return new Hours(from != 0 ? from % 24 : p.getInt("quiet_from", 22), p.getInt("quiet_until", 7));
    }

    static void save(Context c, boolean on, Hours hours) {
        Style.prefs(c).edit().putInt(ON, !on ? 0 : hours.from == 0 ? 24 : hours.from)
                .putInt("quiet_from", hours.from).putInt("quiet_until", hours.until).apply();
    }

    static boolean now(Context c) { return on(c) && hours(c).now(); }
}
