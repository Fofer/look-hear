package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/** A plasma globe whose lightning reaches up to the volume. */
final class PlasmaScene extends Sketch {
    private static final int POINTS = 32;
    private static final float X = 55, R = 33;
    private static final float[][] PASSES = {{9, 0.045f}, {4.4f, 0.13f}, {1.9f, 0.42f}, {0.95f, 0.95f}}; // width, strength
    private static final int[] COLORS = {0x783CFF, 0xA050FF, 0xDC8CFF, 0xFFEEFF};
    private final float Y = H - 52;
    private final float[][] arcs = new float[9][]; // seed, where it reaches, time left, where it's going, how far below the top
    private final float[] px = new float[POINTS + 1], py = new float[POINTS + 1];
    private final Bitmap haze = Bitmap.createBitmap(across / 3, tall / 3, Bitmap.Config.ARGB_8888); // the wide ones are too soft to need more
    private final Canvas onHaze = canvasOn(haze);
    private float on = 1;

    PlasmaScene(float dp, int high) {
        super(dp, high, 110);
        for (int i = 0; i < arcs.length; i++) arcs[i] = new float[] {between(0, 9), between(0.1f, 0.9f), 0, 0.5f, 0};
    }

    @Override void start(float level) { on = muted && level < 0.02f ? 0 : 1; }

    @Override void sketch(Canvas c, float level, float dt) {
        c.drawRect(0, 0, W, H, downward(0, H, new int[] {0xFF07050D, 0xFF150B26}, null));
        on += ((muted ? 0 : 1) - on) * (1 - fade(muted ? 7 : 4, dt));
        float power = on * (0.86f + 0.14f * noise(clock * 1.9f, 0.2f)), top = Math.min(H * (1 - level) + 4, Y - R - 6), rise = Y - R - top;
        haze.eraseColor(0);
        glow(onHaze, X, Y, 130, 0x6E32DC, 0.34f * power * (0.5f + level));
        glow(onHaze, X, Y - R - rise * 0.5f, 85, 0x461EAA, 0.24f * power * level);
        float count = 1.4f + level * 7.4f;
        for (int i = 0; i < arcs.length; i++) {
            float strong = clamp(count - i) * power;
            if (strong > 0.03f) arc(c, arcs[i], i, level, strong, top, rise, dt);
        }
        box.set(0, 0, W, H);
        c.drawBitmap(haze, null, box, light(fill(0xFFFFFFFF)));
        globe(c, power);
        path.reset();
        path.moveTo(35, Y + R - 7);
        path.quadTo(55, Y + R + 3, 75, Y + R - 7);
        path.lineTo(86, H);
        path.lineTo(24, H);
        c.drawPath(path, sideways(22, 88, new int[] {0xFF0C0B10, 0xFF4A4655, 0xFF26232E, 0xFF09080C}, new float[] {0, 0.3f, 0.5f, 1}));
        glass(c);
    }

    private void arc(Canvas c, float[] a, int i, float level, float strong, float top, float rise, float dt) {
        float t = clock, seed = a[0];
        a[2] -= dt;
        if (a[2] < 0) { // it finds a new spot
            a[2] = between(0.35f, 1.8f);
            a[3] = between(0.04f, 0.96f);
            a[4] = i < 2 ? between(0, 0.04f) : between(0, 0.34f);
        }
        a[1] += (a[3] - a[1]) * (1 - fade(3.4f, dt));
        float toX = mix(7, W - 7, a[1]), toY = top + rise * a[4], angle = (float) Math.atan2(toY - Y, (toX - X) * 1.5f);
        float fromX = X + (float) Math.cos(angle) * 9, fromY = Y + sin(angle) * 9;
        for (int k = 0; k <= POINTS; k++) {
            float f = k / (float) POINTS, ease = f * f * (3 - 2 * f), bend = sin(Math.PI * Math.min(1, f * 1.08f)) * (8 + 20 * f) + 2.5f;
            float off = (noise(f * 0.55f + seed, t * 0.16f + seed) - 0.5f) * 2 * bend + (noise(f * 2.4f - t * 0.5f, seed + t * 0.33f) - 0.5f) * 7 * Math.min(1, f * 4);
            px[k] = limit(mix(fromX, toX, (float) Math.pow(ease, 0.8)) + off, 3, W - 3);
            py[k] = Math.max(top - 3, mix(fromY, toY, f) + (noise(f * 1.8f + t * 0.3f, seed) - 0.5f) * 9 * f);
        }
        stroke(c, px, py, POINTS + 1, 16, 1 + 0.35f * level, strong);
        path.reset();
        for (int b = 0; b < 3; b++) {
            int j = 17 + b * 5, side = (b + i) % 2 == 1 ? 1 : -1;
            for (int k = 0; k <= 7; k++) {
                float f = k / 7f;
                float x = limit(px[j] + side * f * (15 + 9 * b) + (noise(f + seed + b, t * 0.5f) - 0.5f) * 13 * f, 2, W - 2);
                // It gives up short of the top instead of running along it.
                float y = py[j] - Math.min(24 + 12 * b, Math.max(0, py[j] - top) * 0.9f) * f + (noise(t * 0.4f, f + seed + b) - 0.5f) * 12 * f;
                if (k == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
        }
        strokes(c, 0, 0.42f, strong * 0.65f);
        glow(c, px[POINTS], py[POINTS], 17, 0xFF78BE, 0.55f * strong);
        glow(c, px[POINTS], py[POINTS], 6, 0xFFE1F5, 0.7f * strong);
    }

    /** Four times over, from a wide haze to a bright core, and weaker toward its end. */
    private void stroke(Canvas c, float[] x, float[] y, int n, int piece, float wide, float strong) {
        for (int from = 0; from < n - 1; from += piece) {
            float f = from / (float) n;
            path.reset();
            path.moveTo(x[from], y[from]);
            for (int k = from + 1; k < n && k <= from + piece; k++) path.lineTo(x[k], y[k]);
            strokes(c, f, wide, strong);
        }
    }

    private void strokes(Canvas c, float f, float wide, float strong) {
        for (int p = 0; p < PASSES.length; p++) {
            Paint paint = light(line(alpha(PASSES[p][1] * strong * (1 - 0.35f * f), COLORS[p]), Math.max(0.6f, PASSES[p][0] * wide * (1.15f - 0.55f * f))));
            (p < 2 ? onHaze : c).drawPath(path, paint);
        }
    }

    private void globe(Canvas c, float power) {
        c.save();
        path.reset();
        path.addCircle(X, Y, R, android.graphics.Path.Direction.CW);
        c.clipPath(path);
        c.drawCircle(X, Y, R, round(X, Y, R, new int[] {alpha(0.75f * power, 0xFFD7FF), alpha(0.36f * power, 0xBE5AFF),
                alpha(0.1f + 0.14f * power, 0x5A32BE), alpha(0.16f + 0.14f * power, 0x9682DC), 0x80D6CEFF}, new float[] {0, 0.3f, 0.75f, 0.93f, 1}));
        c.drawRect(X - 2.5f, Y + 7, X + 2.5f, Y + 7 + R, downward(Y, Y + R, new int[] {0xFF4B465A, 0xFF1C1924}, null));
        int[] off = {0x8D879B, 0x5B566A, 0x2B2836}, lit = {0xFFFFFF, 0xEAB8FF, 0x8540C8}, ball = new int[3];
        float k = clamp(power * 1.5f);
        for (int i = 0; i < 3; i++) ball[i] = Tint.mix(0xFF000000 | off[i], 0xFF000000 | lit[i], k);
        c.drawCircle(X, Y, 8.5f, round(X - 2, Y - 2, 10, ball, new float[] {0, 0.5f, 1}));
        c.drawCircle(X - 13, Y - 17, 15, round(X - 13, Y - 17, 15, new int[] {0xBFFFFFFF, 0x33FFFFFF, 0x00FFFFFF}, new float[] {0, 0.35f, 1}));
        box.set(X - R + 4, Y - R + 4, X + R - 4, Y + R - 4);
        c.drawArc(box, 20, 52, false, line(0x52FFFFFF, 1.6f));
        c.restore();
    }
}
