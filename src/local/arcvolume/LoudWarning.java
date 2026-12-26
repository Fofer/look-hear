package local.arcvolume;

import android.content.Context;

/** Volumes, in percent, from which the pill can start to warn, and its color from each one up. */
enum LoudWarning {
    AT_50(50, 0xFFE0B020, 0xFFB38600, 0xFF4D3A00, 0xFF332600, 0xFFFFEBB0, 0xFFFFF5D9),
    AT_60(60, 0xFFFF9A3D, 0xFFD9661A, 0xFF733000, 0xFF4D2000, 0xFFFFD2A6, 0xFFFFE6CF),
    AT_70(70, 0xFFFF6A2B, 0xFFC94410, 0xFF701C00, 0xFF4A1200, 0xFFFFBFA3, 0xFFFFDFD1),
    AT_80(80, 0xFFFF3B30, 0xFFC01818, 0xFF6E0A0A, 0xFF480505, 0xFFFFB0AA, 0xFFFFD7D4);

    final int volume;
    final int top, bottom; // of the fill
    final int pill, button, lightPill, lightButton; // light ones are for the Light theme

    LoudWarning(int volume, int top, int bottom, int pill, int button, int lightPill, int lightButton) {
        this.volume = volume;
        this.top = top;
        this.bottom = bottom;
        this.pill = pill;
        this.button = button;
        this.lightPill = lightPill;
        this.lightButton = lightButton;
    }

    /** The color for a volume in percent, hotter the louder it is. */
    static LoudWarning at(float volume) {
        LoudWarning hottest = AT_50;
        for (LoudWarning w : values()) if (volume >= w.volume) hottest = w;
        return hottest;
    }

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
