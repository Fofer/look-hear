package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Looper;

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

    private static boolean ignoreSaved;

    /** Runs something that loads settings as if none had ever been saved. */
    static void withDefaults(Runnable load) {
        ignoreSaved = true;
        load.run();
        ignoreSaved = false;
    }

    /**
     * New installs start as the TV's own pill with only the number added, and a reset goes back to that. Until 2.64 it
     * started with the number, a Dolby label and two icons, so an update keeps those for anyone who never chose.
     */
    static void settle(Context c) {
        SharedPreferences p = prefs(c);
        if (p.contains("basics")) return;
        SharedPreferences.Editor e = p.edit().putBoolean("basics", true);
        if (updated(c)) {
            if (!p.contains("style")) e.putString("style", NUMBER.name());
            if (!p.contains("format")) e.putString("format", FormatStyle.LOGO.name());
            if (!p.contains("night")) e.putBoolean("night", true);
            if (!p.contains("speech")) e.putBoolean("speech", true);
        }
        e.apply();
    }

    private static boolean updated(Context c) {
        try {
            PackageInfo i = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return i.lastUpdateTime > i.firstInstallTime;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Forgets every choice, but not which soundbar was found. */
    static void reset(Context c) {
        SharedPreferences p = prefs(c);
        String soundbar = p.getString("soundbar", null), model = p.getString("model", null);
        p.edit().clear().putBoolean("basics", true).putString("soundbar", soundbar).putString("model", model).apply();
    }

    static SharedPreferences prefs(Context c) {
        if (ignoreSaved && Looper.myLooper() == Looper.getMainLooper()) {
            return c.getSharedPreferences("defaults", Context.MODE_PRIVATE); // never written to
        }
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static Style load(Context c) {
        try {
            return valueOf(prefs(c).getString("style", FILL_NUMBER.name()));
        } catch (IllegalArgumentException e) {
            return FILL_NUMBER;
        }
    }

    void save(Context c) {
        prefs(c).edit().putString("style", name()).apply();
    }
}
