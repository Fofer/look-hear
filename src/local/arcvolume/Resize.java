package local.arcvolume;

import android.content.Context;

/** Whether the pill grows or shrinks when the volume changes. */
enum Resize {
    NONE, GROW, SHRINK;

    Resize next() { return values()[(ordinal() + 1) % values().length]; }

    static Resize load(Context c) {
        boolean grow = Style.prefs(c).getBoolean("grow", false); // how it was saved until 2.25
        try {
            return valueOf(Style.prefs(c).getString("resize", (grow ? GROW : NONE).name()));
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }

    void save(Context c) { Style.prefs(c).edit().putString("resize", name()).apply(); }
}
