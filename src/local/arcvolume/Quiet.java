package local.arcvolume;

import android.content.Context;
import java.util.Calendar;

/** Quiet at night: a dimmer pill where nothing moves, from an hour the user chooses until 7 in the morning. */
final class Quiet {
    static final int OFF = 0;
    static final int[] FROM = {OFF, 21, 22, 23, 24};
    private static final int UNTIL = 7;

    static int load(Context c) { return Style.prefs(c).getInt("quiet", OFF); }

    static void save(Context c, int from) { Style.prefs(c).edit().putInt("quiet", from).apply(); }

    static boolean now(Context c) { return at(load(c), Calendar.getInstance().get(Calendar.HOUR_OF_DAY)); }

    static boolean at(int from, int hour) { return from != OFF && (hour < UNTIL || hour >= from); }

    static String title(int from) { return from == OFF ? "Off" : from == 24 ? "From midnight" : "From " + (from - 12) + " pm"; }
}
