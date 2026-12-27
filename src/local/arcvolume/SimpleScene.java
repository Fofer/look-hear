package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The ones that are drawn more like cartoons: a rocket, a vine, a balloon and holiday lights. */
final class SimpleScene extends Sketch {
    private static final int[] BULBS = {0xFF4646, 0xFFC432, 0x46CD64, 0x5096FF, 0xFF6EDC};
    private final Pour kind;
    private final float[][] stars = new float[26][], snow = new float[20][];
    private final float[][] clouds = {{10, 60, 1}, {52, 150, 0.8f}, {24, 235, 1.1f}};
    private final List<float[]> bits = new ArrayList<>(); // x, y, across, down, age, life
    private boolean popped;
    private float balloonY = Float.NaN;

    SimpleScene(float dp, int high, Pour kind) {
        super(dp, high, 80);
        this.kind = kind;
        for (int i = 0; i < stars.length; i++) stars[i] = new float[] {between(0, W), between(0, H), between(0.4f, 1.1f), between(0, 6)};
        for (int i = 0; i < snow.length; i++) snow[i] = new float[] {between(0, W), between(0, H), between(8, 20)};
    }

    @Override void start(float level) { popped = muted && level < 0.02f; }

    @Override void sketch(Canvas c, float level, float dt) {
        switch (kind) {
            case ROCKET: rocket(c, level, dt); break;
            case VINE: vine(c, level, dt); break;
            case BALLOON: balloon(c, level, dt); break;
            default: lights(c, level, dt);
        }
    }

    private void back(Canvas c, int top, int bottom) { c.drawRect(0, 0, W, H, downward(0, H, new int[] {top, bottom}, null)); }

    /** Moves the loose bits, and drops the ones that are done. */
    private void move(float weight, float dt) {
        for (Iterator<float[]> i = bits.iterator(); i.hasNext(); ) {
            float[] b = i.next();
            b[4] += dt;
            b[3] += weight * dt;
            b[0] += b[2] * dt;
            b[1] += b[3] * dt;
            if (b[4] > b[5]) i.remove();
        }
    }

    private void rocket(Canvas c, float level, float dt) {
        back(c, 0xFF070B1E, 0xFF29386A);
        for (float[] s : stars) c.drawCircle(s[0], s[1], s[2], fill(alpha(0.35f + 0.3f * sin(clock * 2 + s[3]), 0xFFFFFF)));
        c.drawRect(0, H - 15, W, H, fill(0xFF39424D));
        c.drawRect(20, H - 19, 60, H - 14, fill(0xFF545F6C));
        float fire = muted && level < 0.02f ? 0 : 0.35f + level * 0.9f + up * 0.6f;
        float x = 40 + (level > 0.02f ? 0.9f * sin(clock * 31) * (0.3f + level) : 0), y = H - 41 - (H - 78) * level;
        if (fire > 0 && random.nextFloat() < dt * 70 * fire) {
            bits.add(new float[] {x + between(-3, 3), y + 24, between(-9, 9), between(50, 95), 0, between(0.5f, 1.2f)});
        }
        move(0, dt);
        for (float[] b : bits) {
            if (b[1] > H - 19) { // it spreads out over the ground
                b[1] = H - 19;
                b[3] = 0;
                b[2] *= 1.09f;
            }
            c.drawCircle(b[0], b[1], 3 + 7 * b[4], fill(alpha(0.32f * (1 - b[4] / b[5]), 0xC8CEDA)));
        }
        if (fire > 0) {
            glow(c, x, y + 26, 34 * fire, 0xFF9632, 0.8f);
            float[][] flames = {{7, 46}, {5, 33}, {2.6f, 19}};
            int[] colors = {0xFFFF7A1F, 0xFFFFC23C, 0xFFFFFBE0};
            for (int i = 0; i < 3; i++) {
                float half = flames[i][0], end = flames[i][1] * fire * between(0.85f, 1.15f);
                path.reset();
                path.moveTo(x - half, y + 19);
                path.quadTo(x - half, y + 19 + end * 0.5f, x, y + 19 + end);
                path.quadTo(x + half, y + 19 + end * 0.5f, x + half, y + 19);
                c.drawPath(path, fill(colors[i]));
            }
        }
        path.reset();
        for (int s = -1; s <= 1; s += 2) {
            path.moveTo(x + 9 * s, y + 4);
            path.lineTo(x + 17 * s, y + 22);
            path.lineTo(x + 7 * s, y + 17);
            path.close();
        }
        c.drawPath(path, fill(0xFFD8433F));
        path.reset();
        path.moveTo(x, y - 27);
        path.cubicTo(x + 13, y - 11, x + 11, y + 8, x + 7, y + 19);
        path.lineTo(x - 7, y + 19);
        path.cubicTo(x - 11, y + 8, x - 13, y - 11, x, y - 27);
        c.drawPath(path, fill(0xFFEEF1F5));
        c.save();
        c.clipPath(path);
        c.drawRect(x - 14, y - 28, x + 14, y - 15, fill(0xFFD8433F));
        c.drawRect(x + 3, y - 28, x + 15, y + 22, fill(0x291E2846));
        c.restore();
        c.drawCircle(x, y - 5, 5, fill(0xFF8C97A6));
        c.drawCircle(x, y - 5, 3.5f, fill(0xFF4DB3E6));
    }

    private float stem(float y) { return 40 + 19 * sin(y * 0.034f + 0.6f) + 1.6f * sin(clock * 1.1f + y * 0.02f); }

    private void vine(Canvas c, float level, float dt) {
        back(c, 0xFF1D2A33, 0xFF22372C);
        float top = H - 8 - (H - 26) * Math.max(muted ? 0.12f : 0.04f, level);
        path.reset();
        path.moveTo(stem(H), H);
        for (float y = H; y >= top; y -= 4) path.lineTo(stem(y), y);
        path.lineTo(stem(top), top);
        Paint p = line(0xFF2F6B37, 4.6f);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(path, p);
        p.setColor(0xFF5FA24F);
        p.setStrokeWidth(2);
        c.drawPath(path, p);
        path.reset();
        for (float a = 0; a < 9; a += 0.4f) { // the curl at its tip
            float r = 6 - a * 0.6f, x = stem(top) + (float) Math.cos(a) * r - 4, y = top - 3 - sin(a) * r;
            if (a == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        c.drawPath(path, p);
        int[] petals = {0xFFFF8FB4, 0xFFFFD166, 0xFFC79BFF};
        for (int i = 0; i < H / 13.5f; i++) {
            float y = H - 20 - i * 13.5f, grown = clamp((y - top) / 26), x = stem(y);
            if (grown <= 0) continue;
            int side = i % 2 == 1 ? 1 : -1;
            if (i % 4 == 2 && grown > 0.35f) {
                float r = 6.2f * clamp((grown - 0.35f) * 1.6f) * (muted ? 0.6f : 1), fx = x + side * 11;
                for (int k = 0; k < 5; k++) {
                    double a = k * 1.257 + i;
                    c.drawCircle(fx + (float) Math.cos(a) * r * 0.8f, y + sin(a) * r * 0.8f, r * 0.62f, fill(petals[(i >> 2) % 3]));
                }
                c.drawCircle(fx, y, r * 0.42f, fill(0xFFFFF3C4));
                continue;
            }
            c.save();
            c.translate(x, y);
            c.rotate((float) Math.toDegrees((side > 0 ? -0.35 : Math.PI + 0.35) + 0.09 * Math.sin(clock * 1.5 + i)));
            c.scale(grown, grown);
            path.reset();
            path.moveTo(0, 0);
            path.quadTo(10, -11, 23, 0);
            path.quadTo(10, 9, 0, 0);
            c.drawPath(path, fill(i % 3 != 0 ? 0xFF4C9A4A : 0xFF6BB85A));
            c.drawLine(2, 0, 19, 0, line(0x80143C19, 0.8f));
            c.restore();
        }
        if (down > 0.3f && random.nextFloat() < dt * 26) {
            bits.add(new float[] {between(14, 66), top + between(-20, 20), between(-10, 10), between(18, 34), 0, 3});
        }
        move(8, dt);
        for (float[] b : bits) {
            c.save();
            c.translate(b[0] + 5 * sin(b[4] * 4), b[1]);
            c.rotate((float) Math.toDegrees(b[4] * 3));
            c.drawOval(-3.4f, -2, 3.4f, 2, fill(alpha(1 - b[4] / b[5], 0xFF96B9)));
            c.restore();
        }
    }

    private void balloon(Canvas c, float level, float dt) {
        back(c, 0xFF4A86C4, 0xFFA9CFE8);
        for (float[] q : clouds) {
            q[0] = (q[0] + dt * 3) % 120;
            Paint p = fill(0x66FFFFFF);
            c.drawCircle(q[0] - 20 - 9 * q[2], q[1], 7 * q[2], p);
            c.drawCircle(q[0] - 20, q[1] - 4, 9 * q[2], p);
            c.drawCircle(q[0] - 20 + 9 * q[2], q[1], 7 * q[2], p);
        }
        float r = 13 + 15 * level, x = 40 + 4 * sin(clock * 0.9f), y = H - r - 22 - (H - 2 * r - 30) * level + 2.5f * sin(clock * 1.4f);
        if (muted && !popped) {
            popped = true;
            for (int i = 0; i < 24; i++) {
                float speed = between(70, 190);
                bits.add(new float[] {x, Float.isNaN(balloonY) ? y : balloonY, (float) Math.cos(i * 0.262) * speed, sin(i * 0.262) * speed, 0, 0.8f});
            }
        }
        if (!muted) popped = false;
        if (!popped) {
            balloonY = y;
            path.reset();
            path.moveTo(x, y + r * 1.2f + 4);
            path.cubicTo(x + 9 * sin(clock * 1.7f), y + r + 36, x - 9 * sin(clock * 1.4f), y + r + 60, 40, Math.max(H, y + r + 40));
            c.drawPath(path, line(0xD9FFFFFF, 1.1f));
            path.reset();
            path.moveTo(x - 4, y + r * 1.2f + 6);
            path.lineTo(x + 4, y + r * 1.2f + 6);
            path.lineTo(x, y + r * 1.1f);
            c.drawPath(path, fill(0xFFC22B38));
            c.drawOval(x - r, y - r * 1.18f, x + r, y + r * 1.18f, round(x - r * 0.25f, y - r * 0.3f, r * 1.45f,
                    new int[] {0xFFFF9A9A, 0xFFEE4452, 0xFFA51C2C}, new float[] {0.05f, 0.38f, 1}));
            c.save();
            c.translate(x - r * 0.42f, y - r * 0.5f);
            c.rotate(29);
            c.drawOval(-r * 0.13f, -r * 0.27f, r * 0.13f, r * 0.27f, fill(0x99FFFFFF));
            c.restore();
        }
        move(210, dt);
        for (float[] b : bits) {
            c.save();
            c.translate(b[0], b[1]);
            c.rotate((float) Math.toDegrees(b[4] * 9));
            c.drawOval(-4.4f, -2.2f, 4.4f, 2.2f, fill(alpha(1 - b[4] / b[5], 0xE23846)));
            c.restore();
        }
    }

    private void lights(Canvas c, float level, float dt) {
        back(c, 0xFF0D1A16, 0xFF16302A);
        for (float[] s : snow) {
            s[1] = (s[1] + s[2] * dt) % H;
            c.drawCircle(s[0] + 3 * sin(clock + s[2]), s[1], 1.1f, fill(0x80FFFFFF));
        }
        int bulbs = Math.round(27 * H / 290);
        float turns = 17 * H / 290;
        path.reset();
        for (int i = 0; i <= 100; i++) {
            float f = i / 100f, x = 40 + 30 * sin(f * turns), y = H - 12 - f * (H - 26);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        c.drawPath(path, line(0xFF2F6B45, 2.2f));
        for (int i = 0; i < bulbs; i++) {
            float f = (i + 0.4f) / bulbs, x = 40 + 30 * sin(f * turns), y = H - 12 - f * (H - 26);
            float on = muted ? 0 : clamp((level - f) * bulbs + 0.6f) * (0.72f + 0.28f * sin(clock * 3.2f + i * 2.1f)), k = 0.24f + 0.76f * on;
            int q = BULBS[i % 5];
            if (on > 0.03f) glow(c, x, y + 5, 19, q, 0.75f * on);
            c.drawRect(x - 2, y - 1, x + 2, y + 3, fill(0xFF22402F));
            c.drawOval(x - 3.7f, y + 1.4f, x + 3.7f, y + 12.6f, fill(rgb((q >> 16) * k, (q >> 8 & 255) * k, (q & 255) * k)));
            c.drawCircle(x - 1.2f, y + 5, 1.1f, fill(alpha(0.25f + 0.6f * on, 0xFFFFFF)));
        }
    }
}
