package local.arcvolume;

import android.content.Context;

/** Whether the pill rises off the screen or gets pressed into it when the volume changes. */
enum Move {
    NONE, RAISE, PRESS;

    Move next() { return values()[(ordinal() + 1) % values().length]; }

    static Move load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("move", NONE.name()));
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }

    void save(Context c) { Style.prefs(c).edit().putString("move", name()).apply(); }
}
