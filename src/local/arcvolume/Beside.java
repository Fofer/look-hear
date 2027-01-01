package local.arcvolume;

import android.content.Context;

/**
 * Whether it covers the TV's own pill, or leaves that pill showing and puts only the number on it or next to it, with no
 * pill of its own. That's the None theme. There's no spot to the right, as the TV's pill is at the screen's right edge.
 */
enum Beside {
    COVER("Cover the TV's pill"), MIDDLE("In the middle"), ABOVE("Above"), BELOW("Below"), LEFT("To the left");

    final String title;

    Beside(String title) { this.title = title; }

    static final Beside[] SPOTS = {MIDDLE, ABOVE, BELOW, LEFT};

    /** Whether only the number shows, on or next to the TV's pill. */
    boolean bare() { return this != COVER; }

    /** The next place for the number, round and round. */
    Beside next() { return this == LEFT ? MIDDLE : values()[ordinal() + 1]; }

    /** The gap between the TV's pill and the number, in dp. */
    static final int GAP_DP = 14;

    /** Room in the window to the left of the pill, as the usual window is only a little wider than the pill. */
    static final int LEFT_ROOM_DP = 90;

    static Beside load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("beside", COVER.name()));
        } catch (IllegalArgumentException e) {
            return COVER;
        }
    }

    void save(Context c) { Style.prefs(c).edit().putString("beside", name()).apply(); }
}
