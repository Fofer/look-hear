package local.arcvolume;

import android.content.Context;

/** The pill's overall look. */
enum Theme {
    CLASSIC("Classic", 0xFF303134, 0xFFF8F9FA, 0xFF424347, 16), // matches the TV's own pill
    COLOR("Color", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 24),
    METER("Meter", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 20),
    OUTLINE("Outline", 0xFF1E1F22, 0xFFF8F9FA, 0xFF424347, 26),
    LIGHT("Light", 0xFFF1F3F6, 0xFF1E1F22, 0xFFD9DDE3, 24);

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
            return valueOf(Style.prefs(c).getString("theme", CLASSIC.name()));
        } catch (IllegalArgumentException e) {
            return CLASSIC;
        }
    }

    void save(Context c) {
        Style.prefs(c).edit().putString("theme", name()).apply();
    }
}
