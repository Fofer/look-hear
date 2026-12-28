package local.arcvolume;

import android.content.Context;

/** How surround sound is written in the pill. Plain stereo and mono are labelled or hidden separately. */
enum FormatStyle {
    LOGO("Dolby symbol"),
    FULL("Full Dolby logo"),
    TEXT("Plain text"),
    SHORT("Plain text, shorter"),
    HIDE("Hide");

    final String title;

    FormatStyle(String title) { this.title = title; }

    static FormatStyle load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("format", HIDE.name()));
        } catch (IllegalArgumentException e) {
            return HIDE;
        }
    }

    void save(Context c) {
        Style.prefs(c).edit().putString("format", name()).apply();
    }

    /** Whether plain stereo and mono get a label too. */
    static boolean labelsStereo(Context c) {
        return Style.prefs(c).getBoolean("stereo", false);
    }

    static void saveLabelsStereo(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("stereo", on).apply();
    }

    Format apply(Format f, boolean labelStereo) {
        if (f.ordinary() ? !labelStereo : this == HIDE) return Format.NONE;
        return this == TEXT ? f.plain() : this == SHORT ? f.brief() : this == FULL ? f.full() : f;
    }
}
