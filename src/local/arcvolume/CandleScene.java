package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import java.util.ArrayList;
import java.util.List;

/** A candle that's burned unevenly. Muting blows it out. */
final class CandleScene extends Scene {
    private static final int FW = 2 * PillView.WIDTH_DP, FH = 132, POINTS = 17; // the flame's picture, two pixels to a dp
    private static final float ROOM = 27; // kept free for the flame at full volume, in dp
    private final int[] pixels = new int[FW * FH];
    private final Bitmap picture = Bitmap.createBitmap(FW, FH, Bitmap.Config.ARGB_8888);
    private final float[] rim = new float[POINTS], back = new float[POINTS];
    private final float[][] drips = new float[6][3]; // across, width, length
    private final List<float[]> smoke = new ArrayList<>(); // age, y, pace, phase
    private final Path path = new Path(), wax = new Path();
    private final float bend = between(1.2f, 2.6f) * (random.nextBoolean() ? 1 : -1), wick = between(0.44f, 0.56f);
    private float flame = 1, flare, gust, ember = 1;
    private boolean lit = true, first = true;
    private float last;

    CandleScene(float dp) {
        super(dp);
        float slant = between(1.2f, 2.8f) * (random.nextBoolean() ? 1 : -1), notch = between(0.15f, 0.85f);
        float a = between(0, 6), b = between(0, 6);
        for (int i = 0; i < POINTS; i++) {
            float x = i / (POINTS - 1f);
            float uneven = 0.9f * sin(x * 7 + a) + 0.6f * sin(x * 15 + b) + between(-0.25f, 0.25f);
            float spill = 2.6f * (float) Math.exp(-90 * (x - notch) * (x - notch)); // where it ran over
            rim[i] = -(slant * (2 * x - 1) + uneven) + spill + 1.4f;
            back[i] = -(slant * (2 * x - 1) * 0.8f + 0.8f * sin(x * 9 + b)) - 2.2f;
        }
        for (int i = 0; i < drips.length; i++) {
            drips[i][0] = i == 0 ? notch : between(0.04f, 0.96f);
            drips[i][1] = between(1.5f, 3);
            drips[i][2] = i == 0 ? between(26, 44) : between(9, 27);
        }
    }

    @Override void react(boolean louder, float to) {
        boolean was = lit;
        lit = to > 0;
        if (!lit && was) {
            gust = random.nextBoolean() ? 1 : -1;
            for (int i = 0; i < 26; i++) smoke.add(new float[] {-0.12f - 0.055f * i, last, between(0.8f, 1.15f), i * 0.33f});
        } else {
            flare = louder ? 1 : -0.4f;
            gust = between(-0.35f, 0.35f);
        }
    }

    @Override float step(float shown, float target, float time) {
        float left = target - shown;
        return Math.abs(left) * h < 0.4f ? target : shown + left * (1 - (float) Math.exp(-(left > 0 ? 4.5f : 2.6f) * time));
    }

    private void edge(Path to, float[] points, float top, float calm) {
        float wide = w / (POINTS - 2f);
        for (int i = 0; i < POINTS - 1; i++) {
            float x = (i - 0.5f) * wide, y = top + points[i] * calm * dp;
            to.quadTo(x, y, x + wide / 2, top + (points[i] + points[i + 1]) / 2 * calm * dp);
        }
    }

    @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
        if (first) lit = level > 0 || lit;
        first = false;
        if (lit) flame += (1 - flame) * Math.min(1, 6 * time);
        else flame = Math.max(0, flame - 5.5f * time);
        flare *= (float) Math.exp(-2.1f * time);
        gust *= (float) Math.exp(-2.4f * time);
        ember += ((lit ? 1 : 0) - ember) * Math.min(1, 1.1f * time);
        float top = h - level * (h - ROOM * dp), calm = Math.min(1, (h - top) / (12 * dp));
        last = top;
        float flicker = 1 + 0.05f * sin(clock * 11.3f) + 0.045f * sin(clock * 17.9f + 1) + 0.03f * sin(clock * 31) + 0.05f * sin(clock * 2.7f);
        float glow = flame * flicker * (1 + 0.5f * flare);
        float wickX = wick * w, tipX = wickX + bend * dp * 0.8f, tipY = top - 4.6f * dp;
        if (glow > 0.02f) {
            puff(canvas, wickX, top - 14 * dp, 46 * dp, 52 * dp, alpha(0.3f * glow, 0xFFFF9A3C));
            puff(canvas, wickX, top - 13 * dp, 21 * dp, 28 * dp, alpha(0.26f * glow, 0xFFFFC070));
        }
        if (h - top > 0.5f * dp) drawWax(canvas, top, calm, glow);

        if (level > 0.004f || flame > 0.02f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            path.rewind();
            path.moveTo(wickX, top + dp);
            path.quadTo(wickX - bend * 0.25f * dp, top - 3 * dp, tipX, tipY);
            paint.setStrokeWidth(1.25f * dp);
            paint.setColor(0xFF1E130D);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(ember, 0xFFFF7A2E));
            canvas.drawCircle(tipX, tipY, 0.75f * dp, paint);
        }
        if (flame > 0.03f) drawFlame(canvas, (wickX + tipX) / 2, top - 1.2f * dp, flicker);
        for (int i = smoke.size() - 1; i >= 0; i--) {
            float[] s = smoke.get(i);
            s[0] += time;
            if (s[0] < 0) continue;
            if (s[0] > 2.4f) {
                smoke.remove(i);
                continue;
            }
            float up = s[0] * 34 * s[2] * dp, loose = s[0] * s[0];
            float x = tipX + (sin(s[0] * 3.4f + s[3] * 0.6f) * 1.4f * loose + sin(s[3] + s[0] * 2) * 2.2f * loose) * dp;
            puff(canvas, x, s[1] - 5 * dp - up, (1.6f + 3.4f * s[0]) * dp, (4 + 4 * s[0]) * dp,
                    alpha(0.3f * (1 - s[0] / 2.4f), 0xFFC9CDD4));
        }
    }

    private void drawWax(Canvas canvas, float top, float calm, float glow) {
        float over = 4 * dp;
        // The far side of the rim, then the melted pool, then the near side in front of it.
        path.rewind();
        path.moveTo(-over, h + over);
        path.lineTo(-over, top + back[0] * calm * dp);
        edge(path, back, top, calm);
        path.lineTo(w + over, h + over);
        path.close();
        paint.setColor(Tint.mix(0xFF7A5A3A, 0xFFE9B568, clamp(glow * 0.85f)));
        canvas.drawPath(path, paint);
        box.set(w * 0.1f, top - 1.7f * calm * dp, w * 0.92f, top + 3.6f * dp);
        paint.setColor(Tint.mix(0xFF5E4329, 0xFFFFD98E, clamp(glow * 0.8f)));
        canvas.drawOval(box, paint);
        puff(canvas, wick * w - 3 * dp, top + 0.2f * dp, 7 * dp, 1.1f * dp, alpha(0.8f * glow, 0xFFFFFFFF));

        wax.rewind();
        wax.moveTo(-over, h + over);
        wax.lineTo(-over, top + rim[0] * calm * dp);
        edge(wax, rim, top, calm);
        wax.lineTo(w + over, h + over);
        wax.close();
        // The flame shines a little way into the wax.
        int high = Tint.mix(0xFFAE9068, 0xFFFFD48C, clamp(glow * 0.9f)), mid = Tint.mix(0xFF96774F, 0xFFD39A58, clamp(glow * 0.9f));
        down(top, top + 95 * dp, new int[] {high, mid, 0xFF8F6A43, 0xFF6B4C30}, new float[] {0, 0.22f, 0.55f, 1});
        canvas.drawPath(wax, paint);
        paint.setShader(null);
        canvas.save();
        canvas.clipPath(wax);
        for (float[] d : drips) {
            float x = d[0] * w, r = d[1] * dp, end = top + (d[2] + 3) * dp;
            path.rewind(); // narrow above, with a bead at its end
            path.moveTo(x - r * 1.5f, top - 4 * dp);
            path.cubicTo(x - r * 0.5f, top + 5 * dp, x - r * 0.75f, end - 5 * dp, x - r, end - r);
            path.cubicTo(x - r * 1.05f, end + r * 0.6f, x + r * 1.05f, end + r * 0.6f, x + r, end - r);
            path.cubicTo(x + r * 0.7f, end - 5 * dp, x + r * 0.55f, top + 5 * dp, x + r * 1.7f, top - 4 * dp);
            path.close();
            canvas.save();
            canvas.translate(0.7f * dp, 0.9f * dp); // its shadow
            paint.setColor(0x34301804);
            canvas.drawPath(path, paint);
            canvas.restore();
            paint.setColor(0xFF000000);
            paint.setShader(new LinearGradient(x - r, 0, x + r, 0, new int[] {0x3AFFE9C4, 0x4CFFF0D4, 0x0CFFE0B0, 0x2A3A1D06},
                    new float[] {0, 0.3f, 0.65f, 1}, Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
            paint.setShader(null);
            puff(canvas, x - r * 0.3f, end - r * 0.7f, r * 0.45f, r * 0.7f, 0x60FFF6E4);
        }
        paint.setStyle(Paint.Style.STROKE); // light caught along the lip
        paint.setStrokeWidth(1.3f * dp);
        paint.setColor(alpha(0.25f + 0.5f * clamp(glow), 0xFFFFEFC8));
        canvas.drawPath(wax, paint);
        paint.setStyle(Paint.Style.FILL);
        across(new int[] {0x781E0E04, 0x10000000, 0x14FFF0D0, 0x00000000, 0x20180A02, 0x8A1E0E04},
                new float[] {0, 0.16f, 0.34f, 0.55f, 0.82f, 1});
        canvas.drawRect(0, top - 6 * dp, w, h, paint);
        paint.setShader(null);
        canvas.restore();
    }

    /** Pixel by pixel, as nothing about a flame has an outline. */
    private void drawFlame(Canvas canvas, float x, float base, float flicker) {
        float tall = Math.min(FH - 4, 2 * 27 * flame * flicker * (1 + 0.7f * flare));
        float lean = 1.8f * sin(clock * 1.9f) + 1.1f * sin(clock * 4.7f + 2) + 0.5f * sin(clock * 9.1f) + 17 * gust;
        float wideLeft = 10.2f + 1.1f * sin(clock * 3.1f) + 0.6f * sin(clock * 8.3f), wideRight = 9.2f + 1.2f * sin(clock * 3.7f + 2) + 0.6f * sin(clock * 7.1f);
        float strong = (float) Math.sqrt(flame) * (1 + 0.16f * flare);
        for (int y = 0, at = 0; y < FH; y++) {
            float t = (FH - 1 - y) / tall; // 0 at the wick, 1 at the tip
            if (t > 1.02f) {
                for (int i = 0; i < FW; i++) pixels[at++] = 0;
                continue;
            }
            float in = Math.max(0, Math.min(1, t)), shape = 2.05f * (float) (Math.pow(in + 0.015f, 0.4f) * Math.pow(1.0001f - in, 0.82f));
            float middle = FW / 2f + lean * in * in + 1.5f * in * sin(in * 5.5f - clock * 9) + 0.8f * in * sin(in * 11 - clock * 15);
            float left = Math.max(0.6f, wideLeft * strong * shape), right = Math.max(0.6f, wideRight * strong * shape);
            float hot = clamp((in - 0.1f) * 4) * clamp((1.05f - in) * 2.2f), low = clamp(1 - in * 4.2f);
            for (int i = 0; i < FW; i++) {
                float away = i + 0.5f - middle, d = away < 0 ? -away / left : away / right;
                if (d > 1.35f) {
                    pixels[at++] = 0;
                    continue;
                }
                float body = clamp((1.35f - d) / 0.6f);
                body = body * body * (3 - 2 * body);
                float core = clamp(1.15f - d * d * 1.25f) * hot;
                float dark = low * clamp(1 - d * 1.3f); // clear around the wick
                float a = body * (0.35f + 0.65f * clamp(core * 1.6f + 0.25f * hot)) * (1 - 0.62f * dark) * clamp((1.02f - in) * 9);
                float r = 255, g = 118 + 126 * clamp(core * 1.35f), b = 18 + 190 * clamp(core * 1.5f - 0.45f);
                float cold = low * 0.85f * clamp(d * 1.2f + 0.25f); // the blue at its foot
                r += (62 - r) * cold;
                g += (104 - g) * cold;
                b += (240 - b) * cold;
                a *= 1 - 0.4f * cold;
                pixels[at++] = Math.round(255 * clamp(a)) << 24 | (int) r << 16 | (int) g << 8 | (int) b;
            }
        }
        picture.setPixels(pixels, 0, FW, 0, 0, FW, FH);
        box.set(x - FW / 4f * dp, base - FH / 2f * dp, x + FW / 4f * dp, base);
        paint.setShader(null);
        paint.setColor(0xFF000000);
        canvas.drawBitmap(picture, null, box, paint);
    }
}
