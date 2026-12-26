package local.arcvolume;

import android.content.Context;

/** The pill's overall look. */
enum Theme {
    FILL("Fill", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 24),
    METER("Meter", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 20),
    OUTLINE("Outline", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 26),
    LIGHT("Light", 0xFFC3C8D1, 0xFF1E1F22, 0xFFD9DDE3, 24);

    static final int TILE = 0xFF303134; // behind the thumbnails, and the pill when its fill is gray

    final String title;
    final int pill, ink, button; // colors
    final float numberSize; // in dp

    Theme(String title, int pill, int ink, int button, float numberSize) {
        this.title = title;
        this.pill = pill;
        this.ink = ink;
        this.button = button;
        this.numberSize = numberSize;
    }

    static Theme load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("theme", FILL.name()));
        } catch (IllegalArgumentException e) {
            return FILL; // also what used to be Classic and Color
        }
    }

    void save(Context c) {
        Style.prefs(c).edit().putString("theme", name()).apply();
    }
}
