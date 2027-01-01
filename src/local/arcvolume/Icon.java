package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;

/** What sits at the bottom of the pill while sound goes to the soundbar. */
enum Icon {
    ORIGINAL("Original speaker"),
    WAVES("Speaker"),
    LEVELS("Speaker that follows the volume"), // no waves when quiet, up to three when loud
    SOUNDBAR("Soundbar"),
    PAIR("Speaker pair"), // see Shapes for these
    TV("TV and soundbar"),
    SUB("Soundbar and sub"),
    HEADPHONES("Headphones"),
    NOTES("Music note"),
    SONOS("Sonos logo"),
    MY_SONOS("Your Sonos"), // its own picture, in outline
    SONOS_TEXT("Custom text"), // Sonos, or the user's own words
    PICTURE("Emoji or picture"), // see Snap
    NONE("Hide");

    final String title;

    Icon(String title) { this.title = title; }

    /** For the TV's own speakers or headphones, where a soundbar or its name would be wrong. */
    Icon withoutSoundSystem(Context c) {
        return this == SOUNDBAR || this == TV || this == SUB || this == SONOS || this == MY_SONOS || this == SONOS_TEXT && !ownText(c) ? ORIGINAL : this;
    }

    static final int MOST_TEXT = 12; // letters

    /** The words for SONOS_TEXT. */
    static String text(Context c) { return ownText(c) ? typed(c) : "Sonos"; }

    static boolean ownText(Context c) { return Style.prefs(c).getBoolean(Look.key(c, "icon_text_own"), false) && !typed(c).isEmpty(); }

    /** What the user last typed, even if it isn't in use. */
    static String typed(Context c) { return Style.prefs(c).getString(Look.key(c, "icon_text"), ""); }

    /** Null is for Sonos. */
    static void saveText(Context c, String own) {
        SharedPreferences.Editor e = Style.prefs(c).edit().putBoolean(Look.key(c, "icon_text_own"), own != null);
        if (own != null) e.putString(Look.key(c, "icon_text"), own);
        e.apply();
    }

    static Icon load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString(Look.key(c, "icon"), ORIGINAL.name()));
        } catch (IllegalArgumentException e) {
            return ORIGINAL;
        }
    }

    /** One of those that share a line in the settings. */
    boolean extra() { return ordinal() <= NOTES.ordinal(); }

    /** The next of those. */
    Icon next() { return this == NOTES ? ORIGINAL : values()[ordinal() + 1]; }

    /** Moves when the volume changes: the speaker's waves pulse. */
    boolean moves() { return this == WAVES; }

    /** Can have a circle behind it. */
    boolean round() { return matches() || this == SONOS; }

    /** Can be in the theme's color. A logo keeps its own. */
    boolean matches() { return this != SONOS && this != SONOS_TEXT && this != PICTURE && this != NONE; }

    /**
     * Whether there's a circle behind it, whichever icon it is. Animations have a choice of their own, as a circle
     * hides part of them. Each icon used to have one, so until it's chosen again it's that of the icon in use.
     */
    static boolean circled(Context c, boolean animated) {
        Icon i = load(c);
        return Style.prefs(c).getBoolean(Look.key(c, "icon_circle" + animated(animated)),
                Style.prefs(c).getBoolean(Look.key(c, "circle_" + i + animated(animated)), i == ORIGINAL && !animated)); // like the TV's own
    }

    static void saveCircled(Context c, boolean animated, boolean on) {
        Style.prefs(c).edit().putBoolean(Look.key(c, "icon_circle" + animated(animated)), on).apply();
    }

    /** Whether it's in the theme's color, where it can be. */
    static boolean colored(Context c, boolean animated) {
        return Style.prefs(c).getBoolean(Look.key(c, "icon_color" + animated(animated)),
                Style.prefs(c).getBoolean(Look.key(c, "match_" + load(c) + animated(animated)), false));
    }

    static void saveColored(Context c, boolean animated, boolean on) {
        Style.prefs(c).edit().putBoolean(Look.key(c, "icon_color" + animated(animated)), on).apply();
    }

    private static String animated(boolean animated) { return animated ? "_animated" : ""; }

    void save(Context c) {
        for (boolean animated : new boolean[] {false, true}) { // these stay as they are when the icon changes
            saveCircled(c, animated, circled(c, animated));
            saveColored(c, animated, colored(c, animated));
        }
        Style.prefs(c).edit().putString(Look.key(c, "icon"), name()).apply();
    }
}
