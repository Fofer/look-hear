package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** An emoji or a picture the user put on the pill with a phone. It's kept in the app's own storage, and nothing sends it anywhere. */
enum Snap {
    MUTED("\uD83E\uDD2B", 240, 870), // in place of everything else
    ICON("\uD83C\uDF7F", 240, 240), // in place of the icon
    LOUD("\uD83D\uDE49", 240, 870); // under the number

    static final int ICON_DP = 36; // the others are as large as the pill

    final String sample; // until there's one
    final int width, height; // in pixels
    // By file name, as an input can have an icon of its own.
    private final Map<String, Bitmap> cached = new HashMap<>();
    private final Map<String, Rect> insides = new HashMap<>();

    Snap(String sample, int width, int height) {
        this.sample = sample;
        this.width = width;
        this.height = height;
    }

    private String own(Context c) { return Look.key(c, "snap_" + name()).replaceAll("[^A-Za-z0-9_]", "_") + ".png"; }

    /** An input's own, if there is one, or else the usual one. */
    private String name(Context c) {
        String own = own(c);
        return cached.containsKey(own) || new File(c.getFilesDir(), own).exists() ? own : "snap_" + name() + ".png";
    }

    /** Null if there isn't one. */
    synchronized Bitmap load(Context c) {
        String name = name(c);
        Bitmap b = cached.get(name);
        if (b == null) {
            File file = new File(c.getFilesDir(), name);
            if (file.exists()) b = BitmapFactory.decodeFile(file.getPath());
            if (b != null) cached.put(name, b);
        }
        return b;
    }

    /** The part of it that isn't see-through, for the small pictures in the settings. */
    synchronized Rect inside(Context c) {
        Bitmap b = load(c);
        String name = name(c);
        if (insides.containsKey(name) || b == null) return insides.get(name);
        int w = b.getWidth(), h = b.getHeight();
        int[] pixels = new int[w * h];
        b.getPixels(pixels, 0, w, 0, 0, w, h);
        Rect r = new Rect(w, h, 0, 0);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) if (pixels[y * w + x] >>> 24 > 16) r.union(x, y, x + 1, y + 1);
        }
        if (r.isEmpty()) r = new Rect(0, 0, w, h);
        insides.put(name, r);
        return r;
    }

    /** Whether it covers the whole pill, whatever its height. */
    boolean fills(Context c) { return Style.prefs(c).getBoolean("snap_fills_" + name(), false); }

    /** Keeps it, and puts it to use. */
    synchronized void save(Context c, Bitmap b, boolean fills) throws IOException {
        File next = new File(c.getFilesDir(), "new.png");
        try (FileOutputStream out = new FileOutputStream(next)) {
            if (!b.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("couldn't write it");
        }
        if (!next.renameTo(new File(c.getFilesDir(), own(c)))) throw new IOException("couldn't keep it");
        cached.put(own(c), b);
        insides.remove(own(c));
        Style.prefs(c).edit().putBoolean("snap_fills_" + name(), fills).apply();
        use(c, true);
    }

    synchronized void forget(Context c) {
        new File(c.getFilesDir(), own(c)).delete();
        cached.remove(own(c));
        insides.remove(own(c));
    }

    /** Deletes it, and goes back to what's usually there. */
    synchronized void remove(Context c) {
        forget(c);
        if (used(c) || this == LOUD) use(c, false);
    }

    boolean used(Context c) {
        return this == MUTED ? MuteStyle.load(c) == MuteStyle.PICTURE : this == ICON ? Icon.load(c) == Icon.PICTURE : loud(c) && LoudWarning.enabled(c);
    }

    private void use(Context c, boolean on) {
        if (this == MUTED) (on ? MuteStyle.PICTURE : MuteStyle.WORD).save(c);
        if (this == ICON) (on ? Icon.PICTURE : c instanceof Look ? usual(c) : Icon.ORIGINAL).save(c);
        if (this != LOUD) return;
        saveLoud(c, on);
        if (on) LoudWarning.load(c).save(c, true); // or it would never show
    }

    /** The icon for all inputs, which an input without a picture of its own goes back to. */
    private static Icon usual(Context c) { return Icon.load(((Look) c).getBaseContext()); }

    /** Whether the loud warning has one. */
    static boolean loud(Context c) { return Style.prefs(c).getBoolean("loud_picture", false); }

    static void saveLoud(Context c, boolean on) {
        SharedPreferences.Editor e = Style.prefs(c).edit();
        e.putBoolean("loud_picture", on).apply();
    }
}
