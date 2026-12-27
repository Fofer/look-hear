package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.util.ArrayList;
import java.util.List;

/** Smoke that's blown in from the top and hangs in the pill, up to the volume. Quieter lets some out again. */
final class SmokeScene extends Scene {
    private static final int W = PillView.WIDTH_DP;
    private static final int PALE = 0xFFC9CED6;
    private final int H = high;
    private final int[] pixels = new int[W * H];
    private final Bitmap picture = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final List<float[]> puffs = new ArrayList<>(); // x, y, across, down, age, life, in or out
    private float blowing, leaving, due, stirred, churn = between(0, 1);

    SmokeScene(float dp, int high) { super(dp, high); }

    @Override void react(boolean louder, float to) {
        blowing = louder ? 0.75f : 0; // seconds
        leaving = louder ? 0 : 0.7f;
        if (!louder) stirred = Math.max(stirred, 0.7f);
    }

    @Override void land() { stirred = 1; }

    @Override float step(float shown, float target, float time) {
        float left = target - shown;
        return Math.abs(left) * h < 0.4f ? target : shown + left * (1 - (float) Math.exp(-3.2f * time));
    }

    @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
        stirred *= (float) Math.exp(-0.9f * time);
        churn += time * (0.035f + 0.16f * stirred);
        float top = H * (1 - level) - 7 * level, there = clamp(level * H / 7);
        for (int y = 0, at = 0; y < H; y++) {
            float v = y / 115f;
            for (int x = 0; x < W; x++, at++) {
                float under = y - top;
                if (under < -30 || there <= 0) {
                    pixels[at] = 0;
                    continue;
                }
                float u = x / 115f;
                // Bent twice, which curls it.
                float bx = noise(u * 0.55f + churn * 0.4f, v * 0.55f + churn * 0.23f) - 0.5f;
                float by = noise(v * 0.55f + 0.4f, u * 0.55f - churn * 0.31f) - 0.5f;
                float su = u + 0.5f * bx, sv = v + 0.5f * by + churn * 0.55f;
                float n = noise(su, sv), lit = noise(su - 0.012f, sv - 0.02f);
                float in = clamp((under + (n - 0.5f) * 26) / 11 + 0.4f);
                float thick = in * clamp(0.74f + 1.5f * (n - 0.5f));
                if (under < 4) thick = Math.max(thick, 0.32f * clamp((n - 0.5f) * 4) * clamp(1 + under / 30)); // wisps
                float light = clamp(0.4f + 3.2f * (n - lit) + 0.45f * (n - 0.5f));
                float edge = Math.abs(x + 0.5f - W / 2f) / (W / 2f), round = 1 - 0.4f * edge * edge * edge;
                int part = (int) ((78 + 102 * light) * round);
                pixels[at] = Math.round(235 * thick * there) << 24 | part << 16 | Math.min(255, part + 4) << 8 | Math.min(255, part + 12);
            }
        }
        picture.setPixels(pixels, 0, W, 0, 0, W, H);
        box.set(0, 0, w, h);
        paint.setColor(0xFF000000);
        canvas.drawBitmap(picture, null, box, paint);
        float surface = h * (1 - level);
        due += time * (blowing > 0 ? 150 : 70);
        for (; due >= 1; due--) {
            if (blowing > 0) {
                puffs.add(new float[] {w / 2 + between(-1, 1) * dp, -3 * dp, between(-13, 13) * dp, between(230, 330) * dp, 0, between(0.6f, 1), 1});
            } else if (leaving > 0) {
                puffs.add(new float[] {between(0.15f, 0.85f) * w, surface + between(-4, 16) * dp, 0, -between(120, 230) * dp, 0, between(0.6f, 1.1f), 0});
            }
        }
        blowing -= time;
        leaving -= time;
        for (int i = puffs.size() - 1; i >= 0; i--) {
            float[] p = puffs.get(i);
            p[4] += time;
            if (p[4] > p[5]) {
                puffs.remove(i);
                continue;
            }
            boolean in = p[6] > 0;
            if (in && p[1] > surface - 4 * dp) { // it billows out where it hits the rest
                p[3] *= (float) Math.exp(-9 * time);
                p[2] += (p[2] < 0 ? -1 : 1) * 160 * dp * time;
            } else if (!in) {
                p[2] = (w / 2 - p[0]) * 1.6f + (noise(p[1] / h, clock * 0.3f + i * 0.13f) - 0.5f) * 90 * dp; // toward the top
            }
            p[0] += p[2] * time;
            p[1] += p[3] * time;
            float old = p[4] / p[5], size = (in ? 3 + 20 * p[4] : 8 + 12 * p[4]) * dp;
            puff(canvas, p[0], p[1], size, size * (in ? 2.2f : 1.35f), alpha((in ? 0.3f : 0.24f) * (1 - old) * Math.min(1, p[4] * 25), PALE));
        }
        glass(canvas, 0);
    }

    /** What's let out, rising from behind the pill's top. */
    static final class Plume extends Scene {
        private final List<float[]> puffs = new ArrayList<>(); // x, y, across, up, age, life
        private float wait, left, due;

        Plume(float dp, int high) { super(dp, high); }

        void run(long ms) {
            if (left <= 0) wait = 0.16f; // until it gets to the top
            left = 0.35f + ms / 1500f;
        }

        void stop() { left = 0; } // what's already out drifts away

        boolean running() { return left > 0 || !puffs.isEmpty(); }

        @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
            wait -= time;
            if (wait <= 0 && left > 0) {
                left -= time;
                due += 85 * time;
                for (; due >= 1; due--) {
                    puffs.add(new float[] {w / 2 + between(-10, 10) * dp, 9 * dp, between(-16, 16) * dp, between(90, 210) * dp, 0, between(0.9f, 1.9f)});
                }
            }
            for (int i = puffs.size() - 1; i >= 0; i--) {
                float[] p = puffs.get(i);
                p[4] += time;
                if (p[4] > p[5]) {
                    puffs.remove(i);
                    continue;
                }
                p[3] += (34 * dp - p[3]) * Math.min(1, 2.4f * time); // pushed out, then it only drifts
                p[2] += (noise(p[1] / h * 0.7f, clock * 0.22f + i * 0.07f) - 0.5f) * 170 * dp * time;
                p[0] += p[2] * time;
                p[1] -= p[3] * time;
                float old = p[4] / p[5], size = (8 + 12 * p[4]) * dp;
                puff(canvas, p[0], p[1], size, size * 1.15f, alpha(0.24f * (1 - old) * (1 - old * 0.4f), PALE));
            }
        }
    }
}
