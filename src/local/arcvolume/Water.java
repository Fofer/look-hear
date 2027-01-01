package local.arcvolume;

import android.content.Context;

/** The kinds of water it can pour: how clear it is, and its tint, on a dark pill and on a light one. */
enum Water {
    MISTY("Misty", 0x38C4E0E6, 0x2EB9DCE3, 0x665F9DAD, 0x405A9AAB, 0x8C4F8FA2),
    CLEAR("Clear", 0x30E8F8FB, 0x10D8F0F5, 0x2CA8D4DE, 0x185A9AAB, 0x404F8FA2),
    OCEAN("Ocean", 0x3870D8C0, 0x4032B39A, 0xA00E6F5E, 0x5048A898, 0xA02A8070),
    TROPICAL("Tropical", 0x3890E8F5, 0x4045D2E8, 0xA01290C0, 0x5050C0D8, 0xA01E88B0);

    final String title;
    final int surface, top, bottom, lightTop, lightBottom; // the surface seen at a slant, and the water from top to bottom

    Water(String title, int surface, int top, int bottom, int lightTop, int lightBottom) {
        this.title = title;
        this.surface = surface;
        this.top = top;
        this.bottom = bottom;
        this.lightTop = lightTop;
        this.lightBottom = lightBottom;
    }

    Water next() { return values()[(ordinal() + 1) % values().length]; }

    static Water load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString(Look.key(c, "water"), MISTY.name()));
        } catch (IllegalArgumentException e) {
            return MISTY;
        }
    }

    void save(Context c) { Style.prefs(c).edit().putString(Look.key(c, "water"), name()).apply(); }
}
