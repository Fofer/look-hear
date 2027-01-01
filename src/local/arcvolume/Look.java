package local.arcvolume;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

/**
 * An input's own theme and animation, icon, or font. Loading or saving one with this in place of the usual context gives
 * that input's. It can have any of the three without the others. Everything else, such as the size, is the same for all of them.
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

    static boolean hasIcon(Context c, String input) { return input != null && Style.prefs(c).getBoolean("own_icon@" + input, false); }

    static boolean any(Context c, String input) { return has(c, input) || hasIcon(c, input) || hasFont(c, input); }

    /** Where the input's icon is saved: its own, or the usual one. */
    static Context icon(Context c, String input) { return hasIcon(c, input) ? new Look(c, input) : c; }

    static boolean hasFont(Context c, String input) { return input != null && Style.prefs(c).getBoolean("own_font@" + input, false); }

    /** Where the input's font is saved. An own look came with one. */
    static Context font(Context c, String input) { return hasFont(c, input) ? new Look(c, input) : of(c, input); }

    static void giveFont(Context c, String input) {
        if (input == null || hasFont(c, input)) return;
        if (!has(c, input)) copyFonts(c, new Look(c, input));
        Style.prefs(c).edit().putBoolean("own_font@" + input, true).apply();
    }

    private static void copyFonts(Context c, Look to) {
        for (Theme t : Theme.values()) NumberFont.save(to, t, NumberFont.load(c, t));
        NumberFont.saveMatches(to, NumberFont.matches(c));
        Tint.loadText(c).saveText(to);
        NumberSize.load(c).save(to);
    }

    /** Gives an input its own icon, which starts as the usual one. */
    static void giveIcon(Context c, String input) {
        if (input == null || hasIcon(c, input)) return;
        Look to = new Look(c, input);
        Icon.load(c).save(to);
        if (!Icon.typed(c).isEmpty()) Icon.saveText(to, Icon.typed(c));
        if (!Icon.ownText(c)) Icon.saveText(to, null);
        for (boolean animated : new boolean[] {false, true}) {
            Icon.saveCircled(to, animated, Icon.circled(c, animated));
            Icon.saveColored(to, animated, Icon.colored(c, animated));
        }
        Tint.loadIcon(c).saveIcon(to);
        Tint.saveIconCut(to, Tint.iconCut(c));
        Style.prefs(c).edit().putBoolean("own_icon@" + input, true).apply();
    }

    /** Gives an input its own look, which starts as a copy of the usual one. */
    static void give(Context c, String input) {
        if (has(c, input)) return;
        Look to = new Look(c, input);
        Theme.load(c).save(to);
        Theme.saveLightByDay(to, Theme.lightByDay(c));
        for (Theme t : Theme.values()) {
            Tint.load(c, t).save(to, t);
        }
        if (!hasFont(c, input)) copyFonts(c, to);
        Rotation.load(c).save(to);
        Pour.load(c).save(to);
        Water.load(c).save(to);
        Style.prefs(c).edit().putBoolean("own@" + input, true).apply();
    }

    /** Back to the usual look and icon. */
    static void drop(Context c, String input) {
        Snap.ICON.forget(new Look(c, input));
        SharedPreferences p = Style.prefs(c);
        SharedPreferences.Editor e = p.edit();
        for (String key : p.getAll().keySet()) if (key.endsWith("@" + input)) e.remove(key);
        e.apply();
    }
}
