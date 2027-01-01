package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * The picture of the Sonos in use, as the Sonos app shows it, kept on the TV so the pill never waits for the network.
 * It comes from the Sonos itself. The pill draws its outline in the icon's color, as the picture is dark.
 */
final class SonosPicture {
    private SonosPicture() { }

    private static Bitmap cached;
    private static long cachedAt;

    private static File file(Context c) { return new File(c.getFilesDir(), "sonos.png"); }

    /** Fetches and keeps the picture of the Sonos at this address, unless it's already the one kept. On a background thread. */
    static void keep(Context c, String address) {
        if (address.equals(Style.prefs(c).getString("sonos_picture_of", null)) && file(c).exists()) return;
        Bitmap b = Sonos.picture(address);
        if (b == null) return;
        Bitmap trimmed = trim(b);
        try (FileOutputStream out = new FileOutputStream(file(c))) {
            trimmed.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            return;
        }
        Style.prefs(c).edit().putString("sonos_picture_of", address).apply();
    }

    /** The kept picture, trimmed to what's in it, or null if there's none yet. */
    static synchronized Bitmap get(Context c) {
        File f = file(c);
        if (!f.exists()) return null;
        if (cached == null || cachedAt != f.lastModified()) {
            cached = BitmapFactory.decodeFile(f.getPath());
            cachedAt = f.lastModified();
        }
        return cached;
    }

    /** Without the clear space around it, so it can be sized like the other icons. */
    private static Bitmap trim(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), left = w, top = h, right = -1, bottom = -1;
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((px[y * w + x] >>> 24) < 24) continue;
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
            }
        }
        if (right < left) return b;
        return Bitmap.createBitmap(b, left, top, right - left + 1, bottom - top + 1);
    }
}
