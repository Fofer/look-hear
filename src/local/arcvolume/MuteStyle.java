package local.arcvolume;

import android.content.Context;

/** How the pill shows that the sound is muted. */
enum MuteStyle {
    WORD("The word Mute"),
    RED("Red pill"),
    ZERO("Zero"),
    CROSSED("Crossed out");

    /** What gets crossed out. */
    enum Crossed {
        NUMBER, ORIGINAL, SPEAKER, LOGO;

        Crossed next() { return values()[(ordinal() + 1) % values().length]; }

        static Crossed load(Context c) {
            try {
                return valueOf(Style.prefs(c).getString("crossed", NUMBER.name()));
            } catch (IllegalArgumentException e) {
                return NUMBER;
            }
        }

        void save(Context c) {
            Style.prefs(c).edit().putString("crossed", name()).apply();
        }
    }

    final String title;

    MuteStyle(String title) { this.title = title; }

    static MuteStyle load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("mute", WORD.name()));
        } catch (IllegalArgumentException e) {
            return CROSSED; // what 2.8 and 2.9 had as separate choices
        }
    }

    void save(Context c) {
        Style.prefs(c).edit().putString("mute", name()).apply();
    }
}
