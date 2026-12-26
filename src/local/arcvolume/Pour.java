package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import java.util.Random;

/** What the level is made of, and pours like, when the volume changes. */
enum Pour {
    NONE("Pour color"), // what the first press of OK gives
    COLOR("Pour color"), // sand in the theme's color
    SAND("Pour like sand"),
    WATER("Pour like water");

    /** Mostly tans, with some white and a few black specks. */
    static final int[] SAND_GRAINS = {0xFFD9BE8C, 0xFFC8A873, 0xFFB8925A, 0xFFE3CFA4, 0xFFA67F4B, 0xFFCDB07E,
            0xFFD2B380, 0xFFBE9A63, 0xFFF6F0E2, 0xFFEFE3C8, 0xFFC2A06A, 0xFFDCC495, 0xFFAE8851, 0xFF2B2620};

    final String title;

    Pour(String title) { this.title = title; }

    Pour next() { return values()[(ordinal() + 1) % values().length]; }

    /** The level's color at its top or bottom. A light pill has dark text, so it needs a paler one. */
    int color(boolean top, boolean light) {
        if (this == SAND) return light ? top ? 0xFFE6D1A6 : 0xFFD9BF8C : top ? 0xFF9A7848 : 0xFF846338;
        return light ? top ? 0xFF7FB4C2 : 0xFF5E98A8 : top ? 0xFFA3CBD5 : 0xFF6E9FAD;
    }

    /** The colors of what falls, for a level of this color. */
    int[] grains(int level) {
        if (this == SAND) return SAND_GRAINS;
        if (this == WATER) return new int[] {level};
        return new int[] {level, level, Tint.mix(level, 0xFFFFFFFF, 0.2f), Tint.mix(level, 0xFF000000, 0.15f)};
    }

    /** Sand, close up: every grain its own shade, lit from the top left. A darker one suits white text. */
    static Bitmap sand(int w, int h, boolean light) {
        Random random = new Random();
        float[] bumps = new float[(w + 1) * (h + 1)];
        for (int i = 0; i < bumps.length; i++) bumps[i] = random.nextFloat();
        double a = random.nextDouble() * 6, b = random.nextDouble() * 6;
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                // Neighbors sometimes share a grain, so they aren't all one size.
                int share = random.nextInt(6);
                int from = share == 0 && x > 0 ? pixels[y * w + x - 1] : share == 1 && y > 0 ? pixels[(y - 1) * w + x] : 0;
                if (from != 0) {
                    pixels[y * w + x] = from;
                    continue;
                }
                int grain = SAND_GRAINS[random.nextInt(random.nextInt(4) == 0 ? SAND_GRAINS.length : 8)];
                float slope = bumps[y * (w + 1) + x] - bumps[(y + 1) * (w + 1) + x + 1];
                double drift = Math.sin(x * 0.05 + y * 0.021 + a) * Math.sin(y * 0.034 - x * 0.02 + b); // soft unevenness
                double shade = (light ? 1.04 : 0.69) * (1 + 0.2 * slope + 0.07 * drift) * (1.03 - 0.12 * y / h);
                pixels[y * w + x] = Color.rgb(shade(Color.red(grain), shade), shade(Color.green(grain), shade),
                        shade(Color.blue(grain), shade));
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int shade(int part, double by) { return (int) Math.max(0, Math.min(255, part * by)); }

    static Pour load(Context c) {
        boolean sand = Style.prefs(c).getBoolean("sand", false); // 2.28 had only the colored one
        try {
            return valueOf(Style.prefs(c).getString("pour", (sand ? COLOR : NONE).name()));
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }

    void save(Context c) { Style.prefs(c).edit().putString("pour", name()).apply(); }
}
