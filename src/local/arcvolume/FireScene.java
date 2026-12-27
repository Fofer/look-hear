package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;
import java.util.ArrayList;
import java.util.List;

/** A log fire: a few weak flames when it's quiet, and a roaring one when it's loud. */
final class FireScene extends Scene {
    private static final int W = 54, H = 196; // a bit over one pixel to a dp
    private static final float LOGS = 17; // how high the logs are, in dp
    private final int[] pixels = new int[W * H];
    private final Bitmap back = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888), front = back.copy(back.getConfig(), true);
    private boolean turn; // they take turns being redrawn, which is plenty for a fire
    private final float[] tongue = new float[W];
    private final List<float[]> sparks = new ArrayList<>(); // x, y, across, up, age, life
    private final Path log = new Path();
    private final float lean = between(-1, 1);
    private float rise = between(0, 50), roar, alive = 1, due;
    private boolean lit = true;

    FireScene(float dp) { super(dp); }

    @Override void react(boolean louder, float to) {
        lit = to > 0;
        if (louder) {
            roar = 1;
            for (int i = 0; i < 12; i++) spark(to);
        }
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
        rise += time * (0.62f + 0.75f * level + 0.35f * roar);
        float flicker = 0.86f + 0.28f * noise(clock * 0.9f, 0.3f);
        float strong = alive * flicker * (0.35f + 0.65f * level + 0.3f * roar);
        if (!plain) { // the back of the fireplace
            down(0, h, new int[] {0xFF0C0A0A, 0xFF17100D, 0xFF2A170E}, new float[] {0, 0.55f, 1});
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }
        puff(canvas, w / 2, h - 18 * dp, 48 * dp, (30 + 130 * level) * dp, alpha(0.5f * strong, 0xFFFF6A1E));
        drawLog(canvas, 0.02f, 0.98f, h - 11 * dp, 5.5f, 3 * lean, 1);
        drawFlames(canvas, back, turn, level, 0.8f, 0);
        drawLog(canvas, -0.12f, 0.8f, h - 4 * dp, 6, -2.5f, 2);
        drawLog(canvas, 0.45f, 1.15f, h - 6 * dp, 5, 5, 3);
        puff(canvas, w * 0.5f, h - 9 * dp, 26 * dp, 7 * dp, alpha(0.5f * (0.25f + strong), 0xFFFF7A22));
        drawFlames(canvas, front, !turn, level * 0.55f, 0.5f, 0.47f);

        due += time * (2 + 16 * level * level + 14 * roar) * alive;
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

    /** Noise that streams upward, thinning out with height until only tongues of it are left. */
    private void drawFlames(Canvas canvas, Bitmap picture, boolean anew, float level, float solid, float seed) {
        if (alive < 0.02f) return;
        if (anew) burn(picture, level, solid, seed);
        box.set(0, 0, w, h);
        paint.setColor(0xFF000000);
        canvas.drawBitmap(picture, null, box, paint);
    }

    private void burn(Bitmap picture, float level, float solid, float seed) {
        float dot = PillView.HEIGHT_DP / (float) H; // dp in a pixel
        // On average the tips reach the volume, and single tongues go beyond.
        float reach = Math.max(9, level * PillView.HEIGHT_DP - 8) * (1 + 0.22f * roar) * alive;
        for (int x = 0; x < W; x++) {
            float a = (x + 0.5f) / W * 2 - 1;
            tongue[x] = reach * (0.5f + 1.05f * noise(a * 0.32f + seed + clock * 0.06f, rise * 0.3f + seed)) * (1.08f - 0.45f * a * a);
        }
        float fine = 0.55f + 0.35f * Math.min(1, 30 / reach); // small flames have small wrinkles
        for (int y = 0, at = 0; y < H; y++) {
            float up = (H - y - 0.5f) * dot - 6;
            for (int x = 0; x < W; x++, at++) {
                float t = up / tongue[x];
                if (t > 1.3f) {
                    pixels[at] = 0;
                    continue;
                }
                float u = x * dot / 48;
                float bent = 0.13f * (noise(u * 0.7f + seed, up / 90 - rise * 0.55f) - 0.5f) * Math.min(1, Math.max(0, up) / 12);
                float n = noise((u + bent) * fine + seed, up / 150 * fine - rise * 0.62f);
                float m = noise((u + bent * 1.6f) * fine * 2.3f + 0.31f, up / 70 * fine - rise * 1.15f + seed);
                float heat = 1.12f - Math.max(0, t) + (n - 0.5f) * 1.9f * (0.35f + Math.max(0, t)) + (m - 0.5f) * 0.75f;
                heat *= clamp((up + 5) / 7);
                float body = clamp((heat - 0.22f) * 2.6f);
                if (body <= 0) {
                    pixels[at] = 0;
                    continue;
                }
                float hot = clamp((heat - 0.34f) * 1.25f);
                float r = 150 + 105 * clamp(hot * 3), g = 22 + 190 * clamp(hot * 1.45f - 0.08f) + 32 * clamp(hot * 2 - 1.1f), b = 4 + 175 * (float) Math.pow(clamp(hot * 1.15f - 0.25f), 2);
                pixels[at] = Math.round(255 * body * body * (solid + (1 - solid) * hot)) << 24 | (int) r << 16 | (int) Math.min(250, g) << 8 | (int) b;
            }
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
