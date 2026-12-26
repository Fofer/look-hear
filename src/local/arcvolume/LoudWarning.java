package local.arcvolume;

import android.content.Context;

/** The volume, in percent, from which the pill turns orange. */
enum LoudWarning {
    AT_50(50), AT_60(60), AT_70(70), AT_80(80);

    final int volume;

    LoudWarning(int volume) { this.volume = volume; }

    LoudWarning next() { return values()[(ordinal() + 1) % values().length]; }

    static boolean enabled(Context c) { return Style.prefs(c).getBoolean("warn", false); }

    static LoudWarning load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("warn_at", AT_50.name()));
        } catch (IllegalArgumentException e) {
            return AT_50;
        }
    }

    void save(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("warn", on).putString("warn_at", name()).apply();
    }
}
