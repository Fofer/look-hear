package local.arcvolume;

import android.content.Context;

/**
 * Whether it covers the TV's own pill, or leaves that pill showing and puts only the number on it or next to it, with no
 * pill of its own. There's no spot to the right, as the TV's pill is at the screen's right edge.
 */
enum Beside {
    COVER("Cover the TV's pill"), TOP("At the top"), MIDDLE("In the middle"), LEFT("To the left"), ABOVE("Above"), BELOW("Below");

    final String title;

    Beside(String title) { this.title = title; }

    static final Beside[] SPOTS = {TOP, MIDDLE, LEFT, ABOVE, BELOW};

    /** Whether only the number shows, on or next to the TV's pill. */
    boolean bare() { return this != COVER; }

    /** The next place for the number, then back to covering the TV's pill. */
    Beside next() { return values()[(ordinal() + 1) % values().length]; }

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
