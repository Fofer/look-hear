package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Path;
import java.util.ArrayList;
import java.util.List;

/** A snow globe: louder shakes it up, and what settles is the level. */
final class SnowScene extends Scene {
    private static final int POINTS = 15, ALWAYS = 9;
    private final List<float[]> flakes = new ArrayList<>(); // x, y, across, down, size, phase, whether it comes back
    private final float[] bumps = new float[POINTS], next = new float[POINTS];
    private final Path drift = new Path();
    private float storm;

    SnowScene(float dp, int high) {
        super(dp, high);
        for (int i = 0; i < POINTS; i++) bumps[i] = next[i] = between(-1.5f, 1.5f);
        for (int i = 0; i < ALWAYS; i++) flakes.add(flake(between(0, h * 0.7f), 0, between(8, 14) * dp, 1));
    }

    private float[] flake(float y, float across, float down, float stays) {
        float near = random.nextFloat();
        return new float[] {between(2 * dp, w - 2 * dp), y, across, down, (0.45f + 0.95f * near * near) * dp, between(0, 6), stays};
    }

    @Override void react(boolean louder, float to) {
        if (!louder) return;
        storm = 1;
        for (int i = 0; i < 60 && flakes.size() < 170; i++) {
            flakes.add(flake(between(0.05f, 0.95f) * h * (1 - 0.6f * to), between(-55, 55) * dp, between(-70, 15) * dp, 0));
        }
        for (int i = 0; i < POINTS; i++) next[i] = between(-1.7f, 1.7f);
    }

    @Override float step(float shown, float target, float time) {
        float left = target - shown;
        return Math.abs(left) * h < 0.4f ? target : shown + left * (1 - (float) Math.exp(-2.2f * time));
    }

    private float y(int i, float top, float calm) {
        return top + (bumps[i] + 1.8f * sin(i * 0.45f + 1)) * calm * dp;
    }

    @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
        storm = Math.max(0, storm - 0.55f * time);
        float top = h * (1 - level), calm = Math.min(1, level * 7);
        if (!plain) {
            down(0, h, new int[] {0xFF101C30, 0xFF1C3050, 0xFF35527A}, new float[] {0, 0.5f, 1});
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }
        for (int i = flakes.size() - 1; i >= 0; i--) {
            float[] f = flakes.get(i);
            f[2] += (-1.6f * f[2] + (sin(clock * 2 + f[5]) * 12 + (float) Math.cos(f[1] / dp * 0.05f + clock * 5) * 90 * storm) * dp) * time;
            f[3] += ((12 + 13 * f[4] / dp) * dp - f[3]) * 1.5f * time;
            f[0] += f[2] * time;
            f[1] += f[3] * time;
            if (f[0] < dp || f[0] > w - dp) {
                f[2] *= -0.6f;
                f[0] = Math.max(dp, Math.min(w - dp, f[0]));
            }
            if (f[1] > top + 2 * dp || f[1] > h) {
                if (f[6] == 0) {
                    flakes.remove(i);
                    continue;
                }
                f[1] = -2 * dp;
                f[0] = between(2 * dp, w - 2 * dp);
            }
            float near = f[4] / dp;
            if (near > 1) { // close ones are out of focus
                puff(canvas, f[0], f[1], f[4] * 1.8f, f[4] * 1.8f, 0xD0FFFFFF);
            } else {
                paint.setColor(alpha(0.45f + 0.5f * near, 0xFFFFFFFF));
                canvas.drawCircle(f[0], f[1], f[4], paint);
            }
        }
        if (level > 0.003f) {
            for (int i = 0; i < POINTS; i++) bumps[i] += (next[i] - bumps[i]) * Math.min(1, 2 * time);
            float wide = w / (POINTS - 2f);
            drift.rewind();
            drift.moveTo(-wide, h);
            drift.lineTo(-wide, y(0, top, calm));
            for (int i = 0; i < POINTS - 1; i++) {
                float x = (i - 0.5f) * wide, y = y(i, top, calm);
                drift.quadTo(x, y, x + wide / 2, (y + y(i + 1, top, calm)) / 2);
            }
            drift.lineTo(w + wide, h);
            drift.close();
            // White on top, then the blue of snow in shade, which white text shows up on.
            down(top - 2 * dp, h, new int[] {0xFFFFFFFF, 0xFFDCE8F6, 0xFF9DB7D6, 0xFF5C7BA4},
                    new float[] {0, Math.min(0.3f, 7 * dp / (h - top + 2 * dp)), Math.min(0.55f, 22 * dp / (h - top + 2 * dp)), 1});
            canvas.drawPath(drift, paint);
            paint.setShader(null);
        }
        glass(canvas, 0);
    }
}
