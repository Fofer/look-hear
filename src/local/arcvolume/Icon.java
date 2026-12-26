package local.arcvolume;

import android.content.Context;

/** What sits at the bottom of the pill while sound goes to the soundbar. */
enum Icon {
    ORIGINAL("Original speaker"),
    WAVES("New speaker"),
    SOUNDBAR("Soundbar"),
    SONOS("Sonos logo"),
    SONOS_TEXT("Sonos in plain text"),
    NONE("No icon");

    final String title;

    Icon(String title) { this.title = title; }

    static Icon load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("icon", ORIGINAL.name()));
        } catch (IllegalArgumentException e) {
            return ORIGINAL;
        }
    }

    void save(Context c) {
        Style.prefs(c).edit().putString("icon", name()).apply();
    }
}
