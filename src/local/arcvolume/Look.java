package local.arcvolume;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

/**
 * An input's own theme and animation. Loading or saving one with this in place of the usual context gives that input's.
 * Everything else, such as the size and the icon, is the same for all of them.
 */
final class Look extends ContextWrapper {
    private final String input;

    Look(Context c, String input) {
        super(c);
        this.input = input;
    }

    /** Where something is saved: for one input, or for all those without a look of their own. */
    static String key(Context c, String name) { return c instanceof Look ? name + "@" + ((Look) c).input : name; }

    static boolean has(Context c, String input) { return input != null && Style.prefs(c).getBoolean("own@" + input, false); }

    /** The input's own look, or the usual one. */
    static Context of(Context c, String input) { return has(c, input) ? new Look(c, input) : c; }

    /** Gives an input its own look, which starts as a copy of the usual one. */
    static void give(Context c, String input) {
        if (has(c, input)) return;
        Look to = new Look(c, input);
        Theme.load(c).save(to);
        Theme.saveLightByDay(to, Theme.lightByDay(c));
        for (Theme t : Theme.values()) {
            Tint.load(c, t).save(to, t);
            if (t.pixels()) Theme.savePlainNumber(to, t, Theme.plainNumber(c, t));
        }
        Rotation.load(c).save(to);
        Pour.load(c).save(to);
        Style.prefs(c).edit().putBoolean("own@" + input, true).apply();
    }

    /** Back to the usual look. */
    static void drop(Context c, String input) {
        SharedPreferences p = Style.prefs(c);
        SharedPreferences.Editor e = p.edit();
        for (String key : p.getAll().keySet()) if (key.endsWith("@" + input)) e.remove(key);
        e.apply();
    }
}
