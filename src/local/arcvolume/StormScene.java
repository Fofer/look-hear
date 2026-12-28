package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Rain that fills the pill. It gets darker and stormier with the volume, and clears up when it's muted. */
final class StormScene extends Sketch {
    private static final int PW = 55, DROPS = 230;
    private static volatile Bitmap bead;
    private final int PH = Math.round(H / 2);
    private final int[] pixels = new int[PW * PH];
    private final Bitmap sky = Bitmap.createBitmap(PW, PH, Bitmap.Config.ARGB_8888);
    private final List<Path> bolts = new ArrayList<>();
    private final List<Float> widths = new ArrayList<>();
    private final float[] x = new float[DROPS], y = new float[DROPS], speed = new float[DROPS];
    private final float[] lines = new float[4 * DROPS];
    private final List<float[]> splashes = new ArrayList<>(); // x, y, across, down, age
    private final float[][] beads = new float[26][]; // x, y, size, speed
    private float flash, again, clear, boltX = 55;

    StormScene(float dp, int high) {
        super(dp, high, 110);
        for (int i = 0; i < DROPS; i++) {
            x[i] = between(-10, W + 30);
            y[i] = between(0, H);
            speed[i] = between(0.85f, 1.15f) * new float[] {430, 620, 860}[i % 3];
        }
        for (int i = 0; i < beads.length; i++) {
            beads[i] = new float[] {between(3, W - 3), between(10, H), between(0.05f, 0.17f) * (random.nextInt(5) == 0 ? 1.6f : 1), 0};
        }
    }

    @Override void start(float level) { clear = muted && level < 0.02f ? 1 : 0; }

    private void bolt(float fromX, float fromY, float to, float wide, int fork) {
        Path p = new Path();
        p.moveTo(fromX, fromY);
        float px = fromX, py = fromY, drift = between(-0.5f, 0.5f);
        while (py < to) {
            py += between(3, 9);
            px = limit(px + drift * 4 + between(-6, 6), 6, W - 6);
            if (random.nextFloat() < 0.12f) drift = between(-0.9f, 0.9f);
            p.lineTo(px, py);
            if (fork < 2 && random.nextFloat() < 0.11f) bolt(px, py, py + between(24, 80), wide * 0.45f, fork + 1);
        }
        bolts.add(p);
        widths.add(wide);
    }

    @Override void sketch(Canvas c, float level, float dt) {
        float top = H * (1 - level), fierce = Math.max(0, level - 0.35f) / 0.65f;
        clear += ((muted ? 1 : 0) - clear) * (1 - fade(1.8f, dt));
        flash *= fade(flash > 0.6f ? 14 : 5, dt);
        if (!muted && level > 0.3f && random.nextFloat() < dt * (0.12f + 1.7f * fierce * fierce)) {
            flash = 1;
            again = random.nextFloat() < 0.6f ? 0.11f : 0;
            bolts.clear();
            widths.clear();
            boltX = between(25, 85);
            bolt(boltX, between(50, 85), Math.max(110, top - 1), 1.7f, 0);
        }
        if (again > 0) {
            again -= dt;
            if (again <= 0) flash = 0.85f;
        }
        drawSky(top / 2, fierce);
        box.set(0, 0, W, H);
        c.drawBitmap(sky, null, box, fill(0xFFFFFFFF));
        if (clear > 0.4f) {
            float a = (clear - 0.4f) / 0.6f;
            glow(c, 74, 56, 44, 0xE1E6F0, 0.35f * a);
            c.drawCircle(74, 56, 13, round(70, 52, 19, new int[] {alpha(a, 0xFFFDF0), alpha(a, 0xD9D8CC)}, null));
        }
        if (flash > 0.04f) {
            c.save();
            c.clipRect(0, 0, W, top);
            float on = Math.min(1, flash * 1.3f);
            for (int i = 0; i < bolts.size(); i++) {
                float wide = widths.get(i);
                c.drawPath(bolts.get(i), light(line(alpha(0.1f * on, 0x788CFF), wide * 7)));
                c.drawPath(bolts.get(i), light(line(alpha(0.28f * on, 0xAAB9FF), wide * 3)));
                c.drawPath(bolts.get(i), light(line(alpha(on, 0xFFFFFF), wide)));
            }
            c.restore();
        }
        rain(c, level, top, dt);
        c.drawRect(0, top - 46, W, top + 4, downward(top - 46, top + 4,
                new int[] {0x00B2C2CE, alpha(muted ? 0.03f : 0.1f + 0.3f * level, 0xB2C2CE)}, null));
        if (level < 0.004f) {
            drawBeads(c, level, dt);
            return;
        }
        path.reset();
        for (int px = 0; px <= W; px += 2) {
            float v = top + (0.8f + 2.2f * level) * (noise(px / 190f + clock * 0.11f, clock * 0.09f) - 0.5f) * 2.4f
                    + (1 + 2 * level) * 0.7f * sin(px * 0.09f + clock * 2.3f);
            if (px == 0) path.moveTo(px, v);
            else path.lineTo(px, v);
        }
        c.drawPath(path, line(alpha(0.1f, 0xD6E6F0), 6));
        c.drawPath(path, line(alpha(0.5f + 0.4f * flash, 0xD6E6F0), 1.2f));
        Paint p = fill(0);
        for (Iterator<float[]> i = splashes.iterator(); i.hasNext(); ) {
            float[] s = i.next();
            s[4] += dt;
            s[3] += 420 * dt;
            s[0] += s[2] * dt;
            s[1] += s[3] * dt;
            if (s[4] > 0.24f || s[1] > top + 1) {
                i.remove();
                continue;
            }
            p.setColor(alpha(0.8f * (1 - s[4] / 0.24f), 0xDEEAF3));
            c.drawRect(s[0], s[1], s[0] + 1.2f, s[1] + 1.2f, p);
        }
        drawBeads(c, level, dt);
    }

    /** The clouds, with the water under them. */
    private void drawSky(float top, float fierce) {
        float t = clock, about = boltX / 2;
        for (int j = 0, at = 0; j < PH; j++) {
            float v = j / 150f;
            if (j > top + 3) {
                float deep = (j - top) / (PH - top + 1);
                for (int i = 0; i < PW; i++, at++) {
                    float u = i / 150f, q = noise(u * 1.2f + t * 0.02f, v * 2.4f - t * 0.03f);
                    float r = noise(u * 2.2f - t * 0.05f + q * 0.2f, v * 4 + t * 0.04f), shine = smooth(0.6f, 0.78f, r) * (1 - deep) * 0.35f;
                    float l = (1 - 0.72f * deep) * (0.8f + 0.4f * q) + shine + flash * 0.7f * (1 - deep);
                    pixels[at] = rgb(34 * l + 20 * shine, 62 * l + 34 * shine, 82 * l + 38 * shine);
                }
                continue;
            }
            float k = j / (float) PH;
            for (int i = 0; i < PW; i++, at++) {
                float u = i / 150f;
                float bx = noise(u * 0.6f + t * 0.006f, v * 0.5f) - 0.5f, by = noise(v * 0.6f + 0.4f, u * 0.6f - t * 0.005f) - 0.5f;
                float su = u * 0.8f + bx * 0.5f + t * 0.012f, sv = v * 1.25f + by * 0.45f;
                float n = noise(su, sv), n2 = noise(su - 0.018f, sv - 0.03f);
                float dense = smooth(1.05f - 0.35f * fierce, 0.25f, k - 0.55f * (n - 0.5f)), lit = clamp(0.5f + (n - n2) * 5.5f);
                float gray = mix(0.62f, 0.17f + 0.05f * (1 - fierce), dense) * (0.55f + 0.75f * lit) * (1 - 0.35f * fierce) + 0.17f * n + 0.13f;
                float bright = 0;
                if (flash > 0.01f) {
                    float ax = i - about, ay = j - 34;
                    bright = flash * (0.35f + 1.5f * (float) Math.exp(-(ax * ax / 420 + ay * ay / 900))) * (0.35f + 0.9f * n);
                }
                float r = gray * 150 + bright * 205, g = gray * 166 + bright * 215, b = gray * 184 + bright * 250;
                if (clear > 0.01f) {
                    float o = clear * smooth(0.75f - 0.6f * clear, 0.95f - 0.5f * clear, n + 0.45f * clear);
                    r = mix(r, 10 + 34 * k, o);
                    g = mix(g, 16 + 44 * k, o);
                    b = mix(b, 36 + 62 * k, o);
                }
                pixels[at] = rgb(r, g, b);
            }
        }
        sky.setPixels(pixels, 0, PW, 0, 0, PW, PH);
    }

    private void rain(Canvas c, float level, float top, float dt) {
        float count = muted ? 0 : 14 + 216 * (float) Math.pow(level, 1.15);
        for (int z = 0; z < 3; z++) {
            int n = 0;
            float length = new float[] {11, 19, 32}[z];
            for (int i = z; i < DROPS; i += 3) {
                y[i] += speed[i] * dt;
                if (y[i] > top) {
                    if (i < count && z > 0 && splashes.size() < 90 && random.nextFloat() < 0.6f) {
                        for (int k = 0; k < 3; k++) splashes.add(new float[] {x[i], top, between(-26, 26), between(-75, -28), 0});
                    }
                    y[i] -= top + between(10, 90);
                    x[i] = between(-10, W + 30);
                }
                if (i >= count) continue;
                lines[n++] = x[i];
                lines[n++] = y[i];
                lines[n++] = x[i] + length * 0.09f;
                lines[n++] = y[i] - length;
            }
            c.drawLines(lines, 0, n, line(alpha(new float[] {0.24f, 0.3f, 0.22f}[z] + 0.25f * flash, flash > 0.2f ? 0xEBF0FF : 0xC4D4E2),
                    new float[] {0.6f, 0.85f, 1.25f}[z]));
        }
    }

    /** The drops on the glass. */
    private void drawBeads(Canvas c, float level, float dt) {
        if (bead == null) bead = bead();
        for (float[] b : beads) {
            if (!muted && random.nextFloat() < dt * 0.12f * level) b[3] = between(30, 90);
            b[3] *= fade(0.7f, dt);
            b[1] += b[3] * dt;
            if (b[1] > H + 9) {
                b[1] = -8;
                b[0] = between(3, W - 3);
                b[3] = 0;
            }
            float k = b[2], up = 24 * k * (1 + b[3] / 90);
            box.set(b[0] - 20 * k, b[1] - up, b[0] + 20 * k, b[1] - up + 48 * k * (1 + b[3] / 60));
            c.drawBitmap(bead, null, box, fill(0xFFFFFFFF));
        }
    }

    private static Bitmap bead() {
        int[] p = new int[40 * 48];
        for (int j = 0; j < 48; j++) {
            for (int i = 0; i < 40; i++) {
                float a = (i + 0.5f - 20) / 17, b = (j + 0.5f - 25) / (j < 25 ? 22 : 19), d = a * a + b * b;
                if (d > 1) continue;
                float edge = (float) Math.pow(d, 1.6), shine = (float) Math.exp(-((a + 0.35f) * (a + 0.35f) + (b + 0.45f) * (b + 0.45f)) * 34);
                float k = mix(70, 205, smooth(-0.7f, 0.9f, b)) * (1 - 0.55f * edge);
                p[j * 40 + i] = alpha(0.3f + 0.45f * edge + shine, rgb(k * 0.86f + 255 * shine, k * 0.94f + 255 * shine, k + 255 * shine));
            }
        }
        return Bitmap.createBitmap(p, 40, 48, Bitmap.Config.ARGB_8888);
    }
}
