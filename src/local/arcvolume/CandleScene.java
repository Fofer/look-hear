package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import java.util.ArrayList;
import java.util.List;

/** A candle that melts as it gets lower, with wax running down it. Muting blows it out. */
final class CandleScene extends Scene {
    private static final int FW = 2 * PillView.WIDTH_DP, FH = 132, POINTS = 17; // the flame's picture, two pixels to a dp
    private static final float ROOM = 27; // kept free for the flame at full volume, in dp
    private final int[] pixels = new int[FW * FH];
    private final Bitmap picture = Bitmap.createBitmap(FW, FH, Bitmap.Config.ARGB_8888);
    private final float[] rim = new float[POINTS], back = new float[POINTS];
    private final float[] nextRim = new float[POINTS], nextBack = new float[POINTS]; // what they're melting into
    private final List<float[]> drips = new ArrayList<>(); // across, width, length, how long it's getting, pace, fading if above 0
    private float melt, due, notch;
    private final List<float[]> smoke = new ArrayList<>(); // age, y, pace, phase
    private final Path path = new Path(), wax = new Path();
    private final float bend = between(1.2f, 2.6f) * (random.nextBoolean() ? 1 : -1), wick = between(0.44f, 0.56f);
    private float flame = 1, flare, gust, ember = 1;
    private boolean lit = true, first = true;
    private float last;

    CandleScene(float dp, int high) {
        super(dp, high);
        reshape();
        System.arraycopy(nextRim, 0, rim, 0, POINTS);
        System.arraycopy(nextBack, 0, back, 0, POINTS);
        for (int i = 0; i < 6; i++) {
            drip(i == 0 ? notch : between(0.04f, 0.96f), i == 0 ? between(26, 44) : between(9, 27));
            drips.get(i)[2] = drips.get(i)[3];
        }
    }

    /** Gives the top a new uneven shape to melt into. */
    private void reshape() {
        float slant = between(1.2f, 2.8f) * (random.nextBoolean() ? 1 : -1);
        float a = between(0, 6), b = between(0, 6);
        notch = between(0.12f, 0.88f);
        for (int i = 0; i < POINTS; i++) {
            float x = i / (POINTS - 1f);
            float uneven = 0.9f * sin(x * 7 + a) + 0.6f * sin(x * 15 + b) + between(-0.25f, 0.25f);
            float spill = 2.6f * (float) Math.exp(-90 * (x - notch) * (x - notch)); // where it runs over
            nextRim[i] = -(slant * (2 * x - 1) + uneven) + spill + 1.4f;
            nextBack[i] = -(slant * (2 * x - 1) * 0.8f + 0.8f * sin(x * 9 + b)) - 2.2f;
        }
    }

    private void drip(float across, float length) {
        drips.add(new float[] {across, between(1.5f, 3), 0, length, between(0.7f, 2.2f), 0});
        int many = 0;
        for (float[] d : drips) if (d[5] == 0) many++;
        for (float[] d : drips) {
            if (many <= 11) break;
            if (d[5] > 0) continue;
            d[5] = 0.01f; // the oldest one melts into the rest
            many--;
        }
    }

    @Override void react(boolean louder, float to) {
        boolean was = lit;
        lit = to > 0;
        if (!lit && was) {
            gust = random.nextBoolean() ? 1 : -1;
            for (int i = 0; i < 26; i++) smoke.add(new float[] {-0.12f - 0.055f * i, last, between(0.8f, 1.15f), i * 0.33f});
        } else {
            flare = louder ? 1.25f : -0.4f;
            reshape();
            if (louder) {
                drip(notch, between(14, 34));
                if (random.nextBoolean()) drip(between(0.05f, 0.95f), between(8, 20));
            } else { // it got lower by melting, so there's more to run down
                melt = 1;
                for (float[] d : drips) {
                    if (random.nextInt(3) == 0) continue;
                    d[3] += between(5, 22);
                    d[1] = Math.min(4.2f, d[1] + between(0, 0.6f));
                }
                drip(notch, between(30, 60));
                for (int i = 1 + random.nextInt(3); i > 0; i--) drip(between(0.04f, 0.96f), between(12, 42));
            }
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
        boolean fresh = first;
        first = false;
        if (lit) flame += (1 - flame) * Math.min(1, 6 * time);
        else flame = Math.max(0, flame - 5.5f * time);
        flare *= (float) Math.exp(-1.6f * time);
        gust *= (float) Math.exp(-2.4f * time);
        ember += ((lit ? 1 : 0) - ember) * Math.min(1, 1.1f * time);
        float top = h - level * (h - ROOM * dp), calm = Math.min(1, (h - top) / (12 * dp));
        if (!fresh) run((last - top) / dp, time);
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

    /** Lets the wax run, for a top that has gone up by this much. */
    private void run(float up, float time) {
        melt *= (float) Math.exp(-0.8f * time);
        float ease = Math.min(1, 1.6f * time);
        for (int i = 0; i < POINTS; i++) {
            rim[i] += (nextRim[i] - rim[i]) * ease;
            back[i] += (nextBack[i] - back[i]) * ease;
        }
        if (lit) due += time * (0.35f + 1.5f * melt);
        if (due > 1) {
            due = between(-0.5f, 0.3f);
            drip(random.nextInt(3) == 0 ? notch : between(0.04f, 0.96f), between(8, 24 + 24 * melt));
        }
        for (int i = drips.size() - 1; i >= 0; i--) {
            float[] d = drips.get(i);
            // What has run down stays where it is, though melting brings most of it along.
            float moved = up < 0 ? 0.3f * up : up;
            d[2] = Math.max(0, d[2] + moved);
            d[3] = Math.max(4 + 2 * d[4], d[3] + moved);
            float slow = 0.25f + 1.5f * noise(i * 0.137f, clock * 0.21f * d[4]); // it sticks, then runs on
            d[2] += Math.max(0, Math.min(d[3] - d[2], (d[3] - d[2]) * 0.8f + 4)) * slow * d[4] * (1 + 0.8f * melt) * time;
            if (d[2] > 75 && d[5] == 0) d[5] = 0.01f;
            if (d[5] > 0) d[5] += 0.7f * time;
            if (d[5] >= 1) drips.remove(i);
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
            float x = d[0] * w, r = d[1] * dp * (1 - d[5]) * Math.min(1, 0.35f + d[2] / 9), end = top + (d[2] + 3) * dp;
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
        // What has run all the way down piles up, the more the lower the candle has burned.
        float pile = Math.min((h - top) * 0.55f, (3 + 17 * top / h) * dp);
        for (int i = 0; i < 6; i++) {
            float x = w * (0.02f + 0.19f * i + 0.05f * sin(i * 2.3f + wick * 40)), half = (8 + 3 * sin(i * 1.7f + bend * 5)) * dp;
            float rise = pile * (0.6f + 0.25f * sin(i * 2.9f + bend * 9) + 0.12f * Math.abs(i - 2.5f));
            puff(canvas, x + dp, h - rise * 0.5f, half * 1.25f, rise * 0.85f, 0x4A2A1504); // its shadow
            box.set(x - half, h - rise, x + half, h + rise);
            down(h - rise, h, new int[] {Tint.mix(0xFF9C7649, 0xFFCF9F60, clamp(glow * 0.6f)), 0xFF7C5A38}, null);
            canvas.drawOval(box, paint);
            puff(canvas, x - half * 0.25f, h - rise * 0.8f, half * 0.45f, rise * 0.13f, 0x50FFEFD0);
        }
        paint.setStyle(Paint.Style.STROKE);
        // Light caught along the lip.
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
