package local.arcvolume;

import android.content.Context;

/** What sits at the bottom of the pill while sound goes to the soundbar. */
enum Icon {
    ORIGINAL("Original speaker"),
    WAVES("New speaker"),
    SOUNDBAR("Soundbar"),
    SONOS("Sonos logo"),
    SONOS_TEXT("Sonos in plain text"),
    NONE("Hide");

    final String title;

    Icon(String title) { this.title = title; }

    /** For the TV's own speakers or headphones, where a soundbar or its name would be wrong. */
    Icon withoutSoundSystem() { return this == SOUNDBAR || this == SONOS || this == SONOS_TEXT ? ORIGINAL : this; }

    static Icon load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("icon", ORIGINAL.name()));
        } catch (IllegalArgumentException e) {
            return ORIGINAL;
        }
    }

    /** Can have a circle behind it. */
    boolean round() { return this == ORIGINAL || this == WAVES || this == SOUNDBAR || this == SONOS; }

    /** With a circle or not. There's a choice for animations of its own, as it hides part of them. */
    boolean circled(Context c, boolean animated) {
        return round() && Style.prefs(c).getBoolean(circle(animated), this == ORIGINAL && !animated); // like the TV's own
    }

    void saveCircled(Context c, boolean animated, boolean on) {
        Style.prefs(c).edit().putBoolean(circle(animated), on).apply();
    }

    private String circle(boolean animated) { return "circle_" + name() + (animated ? "_animated" : ""); }

    enum Circle { WITH, WITHOUT }

    void save(Context c) {
        Style.prefs(c).edit().putString("icon", name()).apply();
    }
}
