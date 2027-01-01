package local.arcvolume;

import android.content.Context;

/** How the pill shows that the sound is muted. */
enum MuteStyle {
    WORD("The word"), // Mute, in a pill of any color
    ZERO("Zero"),
    CROSSED("Crossed out"),
    PICTURE("Emoji or picture"); // see Snap

    /** What gets crossed out: the icon, where it is, or the number. */
    enum Crossed {
        ICON("your icon"), NUMBER("the number");

        final String title;

        Crossed(String title) { this.title = title; }

        Crossed next() { return this == ICON ? NUMBER : ICON; }

        static Crossed load(Context c) {
            try {
                String name = Style.prefs(c).getString("crosses", null);
                if (name != null) return valueOf(name);
            } catch (IllegalArgumentException e) {
                return ICON; // there used to be more of them
            }
            // Until 2.64 it began with the number, and an icon had to be chosen again here.
            boolean number = MuteStyle.load(c) == CROSSED && Style.prefs(c).getString("crossed", NUMBER.name()).equals(NUMBER.name());
            return number ? NUMBER : ICON;
        }

        void save(Context c) {
            Style.prefs(c).edit().putString("crosses", name()).apply();
        }
    }

    final String title;

    MuteStyle(String title) { this.title = title; }

    /** Whether the word's color goes only on the word, and the pill stays as it is. */
    static boolean wordOnly(Context c) { return Style.prefs(c).getBoolean("mute_word_only", false); }

    static void saveWordOnly(Context c, boolean on) { Style.prefs(c).edit().putBoolean("mute_word_only", on).apply(); }

    static MuteStyle load(Context c) {
        String name = Style.prefs(c).getString("mute", WORD.name());
        if (name.equals("RED")) return WORD; // the red pill until 2.17; see Tint.loadMute
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return CROSSED; // what 2.8 and 2.9 had as separate choices
        }
    }

    void save(Context c) {
        Style.prefs(c).edit().putString("mute", name()).apply();
    }
}
