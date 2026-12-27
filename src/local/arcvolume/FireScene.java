package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;
import java.util.ArrayList;
import java.util.List;

/** A log fire: an even bed of flames as high as the volume. It simmers, and only roars from about half way up. */
final class FireScene extends Scene {
    private static final int W = 54; // a bit over one pixel to a dp
    private static final float LOGS = 17, BASE = 5; // how high the logs and the foot of the flames are, in dp
    private final int H = Math.round(high * 196f / 174);
    private final int[] pixels = new int[W * H];
    private final Bitmap back = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888), front = back.copy(back.getConfig(), true);
    private boolean turn; // they take turns being redrawn, which is plenty for a fire
    private final float[] tongue = new float[W];
    private float[] below = new float[W], row = new float[W]; // how strongly the last line of pixels burned, and this one
    private final List<float[]> sparks = new ArrayList<>(); // x, y, across, up, age, life
    private final Path log = new Path();
    private final float lean = between(-1, 1);
    private float rise = between(0, 50), roar, alive = 1, due;
    private boolean lit = true;

    FireScene(float dp, int high) { super(dp, high); }

    @Override void react(boolean louder, float to) {
        lit = to > 0;
        if (louder) {
            roar = 1;
            for (int i = 0; i < 1 + 14 * wild(to); i++) spark(to);
        }
    }

    /** From 0, simmering, to 1, roaring. */
    private static float wild(float level) {
        float x = clamp((level - 0.45f) / 0.5f);
        return x * x * (3 - 2 * x);
    }

    private void spark(float level) {
        if (sparks.size() > 45) return;
        sparks.add(new float[] {between(0.2f, 0.8f) * w, h - between(LOGS * 0.6f, LOGS + 60 * level) * dp,
                between(-9, 9) * dp, between(28, 60 + 70 * level) * dp, 0, between(0.5f, 1.5f)});
    }

    @Override float step(float shown, float target, float time) {
        float left = target - shown;
        return Math.abs(left) * h < 0.4f ? target : shown + left * (1 - (float) Math.exp(-(left > 0 ? 4 : 2.2f) * time));
    }

    @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
        turn = !turn;
        roar *= (float) Math.exp(-1.4f * time);
        alive += ((lit ? 1 : 0) - alive) * Math.min(1, (lit ? 4 : 2.5f) * time);
        float wild = wild(level);
        rise += time * (0.85f + 0.55f * level + 0.6f * wild + 0.3f * roar * (0.3f + 0.7f * wild));
        float flicker = 0.86f + 0.28f * noise(clock * 0.9f, 0.3f);
        float strong = alive * flicker * (0.15f + 0.85f * level + 0.2f * roar * wild);
        if (!plain) { // the back of the fireplace
            down(0, h, new int[] {0xFF0C0A0A, 0xFF17100D, 0xFF2A170E}, new float[] {0, 0.55f, 1});
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }
        puff(canvas, w / 2, h - 18 * dp, 48 * dp, (30 + 130 * level) * dp, alpha(0.36f * strong, 0xFFFF5A16));
        drawLog(canvas, 0.02f, 0.98f, h - 11 * dp, 5.5f, 3 * lean, 1);
        drawFlames(canvas, back, turn, level, wild, 0);
        drawLog(canvas, -0.12f, 0.8f, h - 4 * dp, 6, -2.5f, 2);
        drawLog(canvas, 0.45f, 1.15f, h - 6 * dp, 5, 5, 3);
        puff(canvas, w * 0.5f, h - 9 * dp, 26 * dp, 7 * dp, alpha(0.5f * (0.25f + strong), 0xFFFF7A22));
        drawFlames(canvas, front, !turn, level * 0.5f, wild, 0.47f);

        due += time * (0.3f + 2 * level + 16 * wild + 10 * roar * wild) * alive;
        for (; due >= 1; due--) spark(level);
        for (int i = sparks.size() - 1; i >= 0; i--) {
            float[] s = sparks.get(i);
            s[4] += time;
            if (s[4] > s[5]) {
                sparks.remove(i);
                continue;
            }
            s[2] += (noise(s[1] / h * 2, clock * 0.4f + i * 0.17f) - 0.5f) * 260 * dp * time;
            s[0] += s[2] * time;
            s[1] -= s[3] * time;
            float left = 1 - s[4] / s[5];
            paint.setColor(alpha(left * 1.6f, Tint.mix(0xFFFF4A10, 0xFFFFE09A, left)));
            canvas.drawCircle(s[0], s[1], (0.3f + 0.35f * left) * dp, paint);
        }
        across(new int[] {0x8C000000, 0x00000000, 0x00000000, 0x8C000000}, new float[] {0, 0.2f, 0.8f, 1}); // the pill is round
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    /** Flames that stay in one piece, with an even top that gets more ragged the wilder it is. */
    private void drawFlames(Canvas canvas, Bitmap picture, boolean anew, float level, float wild, float seed) {
        if (alive < 0.02f) return;
        if (anew) burn(picture, level, wild, seed);
        box.set(0, 0, w, h);
        paint.setColor(0xFF000000);
        canvas.drawBitmap(picture, null, box, paint);
    }

    private void burn(Bitmap picture, float level, float wild, float seed) {
        float dot = high / (float) H; // dp in a pixel
        float reach = Math.max(2.5f, level * high - BASE) * alive * (1 + 0.08f * roar * wild);
        reach *= 1 + 0.5f * clamp((level - 0.8f) / 0.18f); // near the top it fills the pill
        // The top moves up and down by this much. It's kept small, to show what the volume is.
        float uneven = Math.min(reach * 0.4f, 6 + 9 * wild);
        for (int x = 0; x < W; x++) {
            float a = x / (float) W;
            float lick = noise(a * 0.42f + seed + clock * 0.03f, rise * 0.55f + seed) - 0.5f;
            tongue[x] = Math.max(1.5f, reach * 1.06f + 2 * uneven * lick);
            below[x] = 9;
        }
        float ragged = 0.34f + 0.2f * wild, soft = 5 - 1.8f * wild;
        for (int y = H - 1; y >= 0; y--) { // upward, as each flame has to grow out of what's below it
            float up = (H - y - 0.5f) * dot - BASE;
            for (int x = 0, at = y * W; x < W; x++, at++) {
                float t = Math.max(0, up) / tongue[x];
                // Flames next to it help, which keeps them from ending in straight lines.
                float under = 0.5f * below[x] + 0.25f * (below[Math.max(0, x - 1)] + below[Math.min(W - 1, x + 1)]);
                if (t > 1.35f || under <= 0.04f) {
                    pixels[at] = 0;
                    row[x] = 0;
                    continue;
                }
                float u = x * dot / 48;
                float bent = 0.1f * (noise(u * 0.7f + seed, up / 110 - rise * 0.55f) - 0.5f) * Math.min(1, Math.max(0, up) / 14);
                float n = noise((u + bent) * 0.75f + seed, up / 170 - rise * 0.6f);
                float m = noise((u + bent * 1.6f) * 1.5f + 0.31f, up / 90 - rise * 1.45f + seed);
                float edge = 1 - t + ((n - 0.5f) * 1.3f + (m - 0.5f) * 0.7f) * ragged * Math.min(1, 1.4f * t);
                edge = Math.min(edge, under + 0.015f); // nothing burns by itself in the air
                row[x] = Math.max(0, edge);
                float body = clamp(edge * soft) * clamp((up + 5) / 6);
                if (body <= 0) {
                    pixels[at] = 0;
                    continue;
                }
                // Dark red at the tips and between the flames, through orange, to yellow only where it's hottest.
                float hot = 0.24f + 0.56f * clamp(edge) + (n - 0.5f) * 0.75f + (m - 0.5f) * 0.6f;
                hot = clamp(hot * (0.58f + 0.42f * clamp((m - 0.25f) * 3.5f)) * (0.66f + 0.34f * clamp((n - 0.25f) * 4)));
                float red = 255 * clamp(hot * 2.3f + 0.12f), green = 222 * clamp(hot * 1.4f - 0.2f);
                float blue = 4 + 130 * (float) Math.pow(clamp(hot * 1.6f - 0.85f), 2);
                pixels[at] = Math.round(255 * body * (0.55f + 0.45f * clamp(hot * 2.6f))) << 24 | (int) red << 16 | (int) green << 8 | (int) blue;
            }
            float[] swap = below;
            below = row;
            row = swap;
        }
        picture.setPixels(pixels, 0, W, 0, 0, W, H);
    }

    /** Charred bark, with embers glowing in its cracks. */
    private void drawLog(Canvas canvas, float from, float to, float y, float thick, float slope, int seed) {
        float x0 = from * w, x1 = to * w;
        log.rewind();
        int steps = 14;
        for (int i = 0; i <= 2 * steps + 1; i++) {
            boolean over = i <= steps;
            float a = (over ? i : 2 * steps + 1 - i) / (float) steps;
            float rough = (noise(a * 0.9f + seed * 0.37f, over ? 0.2f : 0.7f) - 0.5f) * 3.2f;
            float px = x0 + (x1 - x0) * a, py = y + (slope * (a - 0.5f) + (over ? -1 : 1) * (thick - 1 + rough) * (a == 0 || a == 1 ? 0.7f : 1)) * dp;
            if (i == 0) log.moveTo(px, py); else log.lineTo(px, py);
        }
        log.close();
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, y - thick * dp, 0, y + thick * dp, new int[] {0xFF6A3A20, 0xFF33201A, 0xFF120C0A},
                new float[] {0, 0.45f, 1}, Shader.TileMode.CLAMP));
        canvas.drawPath(log, paint);
        paint.setShader(null);
        canvas.save();
        canvas.clipPath(log);
        for (int i = 0; i < 16; i++) {
            float a = noise(i * 0.173f, seed * 0.29f + 0.1f), c = noise(i * 0.311f + 0.5f, seed * 0.41f);
            float px = x0 + (x1 - x0) * ((i + a) / 16f), py = y + (slope * ((i + a) / 16f - 0.5f) + (c - 0.5f) * 3.2f * thick) * dp;
            float pulse = noise(i * 0.23f, clock * 0.13f + seed), glow = (0.35f + 0.65f * alive) * clamp(pulse * 2.4f - 0.55f);
            puff(canvas, px, py, (2 + 4 * a) * dp, (0.8f + 1.3f * c) * dp, alpha(glow, 0xFFFF5A14));
            puff(canvas, px, py, (1 + 2.2f * a) * dp, (0.35f + 0.5f * c) * dp, alpha(glow * 0.9f, 0xFFFFC060));
        }
        canvas.restore();
    }
}
