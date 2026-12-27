package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

/** A lamp full of glowing liquid, whose wax rises as high as the volume, in the theme's color. */
final class LavaScene extends Scene {
    private static final int W = PillView.WIDTH_DP, BLOBS = 9;
    private final int H = high;
    private final int[] pixels = new int[W * H];
    private final Bitmap picture = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final float[] swing = new float[BLOBS], side = new float[BLOBS], size = new float[BLOBS],
            pace = new float[BLOBS], x = new float[BLOBS], y = new float[BLOBS], strong = new float[BLOBS], there = new float[BLOBS];
    private float heat;

    LavaScene(float dp, int high) {
        super(dp, high);
        for (int i = 0; i < BLOBS; i++) {
            swing[i] = between(0, 6);
            side[i] = between(-13, 13);
            size[i] = between(4, 7.6f);
            pace[i] = between(0.22f, 0.5f);
            there[i] = -1;
        }
    }

    @Override void react(boolean louder, float to) { heat = Math.max(heat, louder ? 1 : 0.45f); }

    @Override float step(float shown, float target, float time) {
        float left = target - shown;
        return Math.abs(left) * h < 0.4f ? target : shown + left * (1 - (float) Math.exp(-2.6f * time)); // it's thick
    }

    @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
        heat *= (float) Math.exp(-0.45f * time);
        float top = H * (1 - level), tall = H - top;
        float many = 3.5f + level * 10;
        for (int i = 0; i < BLOBS; i++) {
            swing[i] += time * 1.5f * pace[i] * (1 + 2.4f * heat);
            // New ones swell up, and old ones melt away.
            float goal = clamp(many - i);
            there[i] = there[i] < 0 ? goal : there[i] + (goal - there[i]) * Math.min(1, 1.6f * time);
            float r = size[i] * Math.min(1, tall / 34 + 0.2f) * there[i];
            x[i] = W / 2f + side[i] * (float) Math.cos(swing[i] * 0.37f + side[i]);
            // Every third one stays near the level, to show where it is, and the rest go all the way down and up.
            float room = i % 3 == 0 ? Math.min(tall, r + 16) : tall;
            y[i] = top + r + Math.max(0, room - r) * (0.5f + 0.5f * (float) Math.cos(swing[i]));
            strong[i] = r * r;
        }
        float red = Color.red(color), green = Color.green(color), blue = Color.blue(color);
        for (int py = 0, at = 0; py < H; py++) {
            float deep = py / (float) H; // the bulb is at the bottom
            boolean clear = py < top - 34; // no wax gets this high
            float near = clamp((py - top + 34) / 26);
            for (int px = 0; px < W; px++, at++) {
                float under = py - H - 4;
                float field = 90 / (under * under + 18), gx = 0, gy = -field * 0.05f;
                for (int i = 0; i < BLOBS && !clear; i++) {
                    if (strong[i] < 0.1f) continue;
                    float dx = px + 0.5f - x[i], dy = (py + 0.5f - y[i]) * 0.86f, far = 1 / (dx * dx + dy * dy + 2.5f);
                    float f = strong[i] * far;
                    field += f;
                    gx += f * dx * far;
                    gy += f * dy * far;
                }
                float wax = clamp((field - 0.92f) * 8), core = clamp(1.25f * (1 - 1 / Math.max(1, field)));
                float steep = (float) Math.sqrt(gx * gx + gy * gy) + 1e-4f, edge = 1 - core;
                // Lit from below, with a soft shine from the room at the top left.
                float shine = Math.max(0, (-0.55f * gx - 0.83f * gy) / steep);
                float light = 0.42f + 0.26f * deep + 0.5f * core + 0.4f * edge * Math.max(0, gy / steep) * deep;
                float white = 0.12f * core * core + 0.55f * (float) Math.pow(shine, 7) * edge * core;
                float dim = 0.17f + 0.2f * deep + 0.12f * near * clamp(field); // the liquid, glowing near the wax
                float rim = 1 - 0.55f * (float) Math.pow(Math.abs(px + 0.5f - W / 2f) / (W / 2f), 4);
                pixels[at] = Math.round(255 * (plain ? 0.45f + 0.55f * wax : 1)) << 24 | mix(red, wax, light, white, dim, rim) << 16
                        | mix(green, wax, light, white, dim, rim) << 8 | mix(blue, wax, light, white, dim, rim);
            }
        }
        picture.setPixels(pixels, 0, W, 0, 0, W, H);
        box.set(0, 0, w, h);
        paint.setColor(0xFF000000);
        canvas.drawBitmap(picture, null, box, paint);
        glass(canvas, 0);
    }

    private static int mix(float part, float wax, float light, float white, float dim, float rim) {
        float lit = part * light;
        lit += (255 - lit) * white;
        return (int) Math.max(0, Math.min(255, (part * dim + (lit - part * dim) * wax) * rim));
    }
}
