package local.arcvolume;

import android.content.Context;

/** How the soundbar's sound format is written in the pill. */
enum FormatStyle {
    LOGO("Dolby symbol"),
    FULL("Full Dolby logo"),
    TEXT("Plain text"),
    HIDE("Hide");

    final String title;

    FormatStyle(String title) { this.title = title; }

    static FormatStyle load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("format", LOGO.name()));
        } catch (IllegalArgumentException e) {
            return LOGO;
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
        return this == HIDE || (f.ordinary() && !labelStereo) ? Format.NONE : this == TEXT ? f.plain() : this == FULL ? f.full() : f;
    }
}
