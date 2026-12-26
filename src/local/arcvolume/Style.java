package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;

/** How the volume is drawn inside the pill, and where that choice is saved. */
enum Style {
    NUMBER("Number only", "Shows the volume, like 34", true, false),
    FILL("Level only", "The pill shows how high the volume is", false, true),
    FILL_NUMBER("Number and level", "Both together", true, true);

    final String title, summary;
    final boolean number, fill;

    Style(String title, String summary, boolean number, boolean fill) {
        this.title = title;
        this.summary = summary;
        this.number = number;
        this.fill = fill;
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static Style load(Context c) {
        try {
            return valueOf(prefs(c).getString("style", NUMBER.name()));
        } catch (IllegalArgumentException e) {
            return NUMBER;
        }
    }

    void save(Context c) {
        prefs(c).edit().putString("style", name()).apply();
    }
}
