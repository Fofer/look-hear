package local.arcvolume;

import android.content.Context;

/** How far the user has moved the pill, in dp, for a TV that draws its own somewhere else. And how long it stays. */
final class Spot {
    static final int[] STAYS = {3, 4, 5, 6, 7, 8}; // seconds. Any less, and the TV's own pill would outlast it

    static int left(Context c) { return Style.prefs(c).getInt("move_left", 0); }

    static int down(Context c) { return Style.prefs(c).getInt("move_down", 0); }

    static boolean moved(Context c) { return left(c) != 0 || down(c) != 0; }

    /** Such as "12 left, 3 up", to compare or pass on. Empty if it hasn't been moved. */
    static String words(Context c) {
        int left = left(c), down = down(c);
        String across = left == 0 ? "" : Math.abs(left) + (left > 0 ? " left" : " right");
        String up = down == 0 ? "" : Math.abs(down) + (down > 0 ? " down" : " up");
        return across + (across.isEmpty() || up.isEmpty() ? "" : ", ") + up;
    }

    static void save(Context c, int left, int down) {
        Style.prefs(c).edit().putInt("move_left", left).putInt("move_down", down).apply();
    }

    static int stay(Context c) { return Style.prefs(c).getInt("stay", STAYS[0]); }

    static void saveStay(Context c, int seconds) { Style.prefs(c).edit().putInt("stay", seconds).apply(); }
}
