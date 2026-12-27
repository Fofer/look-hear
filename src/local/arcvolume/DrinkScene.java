package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.ArrayList;
import java.util.List;

/** Soda with a head of foam, or hot coffee with crema and steam. */
final class DrinkScene extends Scene {
    private static final int FROTH = 120, WISPS = 9;
    private final boolean coffee;
    private final Path surface = new Path(), head = new Path();
    private final List<float[]> bubbles = new ArrayList<>(); // x, y, size, phase
    private final float[][] froth = new float[FROTH][4]; // across, down, size, shade
    private final float[][] steam = new float[WISPS][4]; // age, x, pace, phase
    private final float[] streams = new float[4]; // where bubbles keep coming from
    private final float least, most;
    private float foam, foaming, tilt, tilting, waves, phase, due;

    DrinkScene(float dp, boolean coffee) {
        super(dp);
        this.coffee = coffee;
        least = coffee ? 2.4f : 3.2f;
        most = coffee ? 5 : 19;
        foam = least;
        for (float[] f : froth) {
            f[0] = random.nextFloat();
            f[1] = random.nextFloat();
            f[2] = 0.35f + 1.3f * random.nextFloat() * random.nextFloat();
            f[3] = random.nextFloat();
        }
        for (float[] s : steam) {
            s[0] = random.nextFloat();
            fresh(s);
        }
        for (int i = 0; i < streams.length; i++) streams[i] = between(0.12f, 0.88f);
    }

    private void fresh(float[] wisp) {
        wisp[1] = between(0.25f, 0.75f);
        wisp[2] = between(0.28f, 0.45f);
        wisp[3] = between(0, 6);
    }

    @Override void react(boolean louder, float to) {
        if (!louder) {
            foaming = 0;
            slosh(0.5f);
        }
    }

    @Override void land() {
        foaming = between(0.55f, 0.9f);
        slosh(1);
    }

    private void slosh(float much) {
        if (Math.abs(tilting) < 25) tilting += (random.nextBoolean() ? 1 : -1) * between(14, 40) * much;
        if (waves < 0.3f) phase = between(0, 6);
        waves = Math.min(1.2f, waves + much * between(0.4f, 0.9f));
    }

    @Override float above() { return foam * dp; }

    private float wave(float x) {
        return (tilt * (2 * x - 1) + waves * (1.3f * sin(5 * x + clock * 7 + phase) + 0.7f * sin(9 * x - clock * 9))) * dp;
    }

    @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
        tilting += (-95 * tilt - 2.8f * tilting) * time;
        tilt += tilting * time;
        waves *= (float) Math.exp(-1.5f * time);
        foaming -= time;
        if (foaming > 0) foam += (most - foam) * (1 - (float) Math.exp(-3.2f * time));
        else foam += (least - foam) * (1 - (float) Math.exp(-(coffee ? 0.9f : 0.55f) * time));
        float top = h * (1 - level), tall = h - top;
        if (tall < 0.5f) {
            bubbles.clear();
            return;
        }
        if (coffee) drawSteam(canvas, top - foam * dp, time, clamp(tall / (12 * dp)));
        float over = 3 * dp, thick = Math.min(foam * dp, tall * 0.6f), calm = Math.min(1, tall / (14 * dp));
        surface.rewind();
        head.rewind();
        surface.moveTo(-over, h + over);
        for (int i = 0; i <= 24; i++) {
            float x = i / 24f, y = top - wave(x) * calm;
            surface.lineTo(-over + (w + 2 * over) * x, y);
            // Foam climbs the glass a little and is never level.
            float lump = (0.5f * sin(x * 17 + phase) + 0.35f * sin(x * 31 + 2)) * Math.min(1.6f * dp, thick * 0.16f);
            float climb = (float) Math.pow(Math.abs(2 * x - 1), 5) * Math.min(1.5f * dp, thick * 0.3f);
            float up = y - thick - lump - climb;
            if (i == 0) head.moveTo(-over, up); else head.lineTo(-over + (w + 2 * over) * x, up);
        }
        surface.lineTo(w + over, h + over);
        surface.close();
        for (int i = 24; i >= 0; i--) {
            float x = i / 24f;
            // The underside is ragged, where foam turns into drink.
            head.lineTo(-over + (w + 2 * over) * x, top - wave(x) * calm + (0.9f + 0.6f * sin(x * 23 + phase)) * dp);
        }
        head.close();

        if (coffee) down(top, h, new int[] {0xFF4A2A15, 0xFF2A150A, 0xFF120804}, new float[] {0, 0.22f, 1});
        else down(top, h, new int[] {0xFF7A3410, 0xFF46190A, 0xFF1E0A05}, new float[] {0, 0.3f, 1});
        canvas.drawPath(surface, paint);
        // Light only gets through where the drink is thin, near the sides.
        int lit = coffee ? 0x2EA8622C : 0x70C8581A;
        across(new int[] {0x50000000, lit, 0x00000000, 0x00000000, lit, 0x50000000}, new float[] {0, 0.08f, 0.34f, 0.7f, 0.93f, 1});
        canvas.drawPath(surface, paint);
        paint.setShader(null);
        if (!coffee) drawBubbles(canvas, top, time);

        int pale = coffee ? 0xFFC58F55 : 0xFFF0DDBF, deep = coffee ? 0xFF7C4A20 : 0xFFC79A67;
        down(top - thick, top + dp, new int[] {pale, Tint.mix(pale, deep, 0.45f), deep}, new float[] {0, 0.6f, 1});
        canvas.drawPath(head, paint);
        paint.setShader(null);
        canvas.save();
        canvas.clipPath(head);
        for (float[] f : froth) {
            float x = f[0] * w + 0.6f * dp * sin(clock * 0.7f + f[3] * 9);
            float y = top - wave(f[0]) * calm - thick * 1.05f + f[1] * (thick * 1.05f + dp);
            float r = f[2] * dp * (coffee ? 0.62f : 0.75f + Math.min(0.5f, foam / 30)) * (0.7f + 0.6f * f[1]);
            paint.setColor(alpha(coffee ? 0.3f : 0.42f, f[3] < 0.5f ? deep : 0xFF8A5A2E));
            canvas.drawCircle(x, y + 0.18f * dp, r, paint);
            paint.setColor(alpha(coffee ? 0.42f : 0.75f, Tint.mix(pale, 0xFFFFFFFF, f[3] * (coffee ? 0.2f : 0.55f))));
            canvas.drawCircle(x, y, r * 0.86f, paint);
            if (r > 0.6f * dp) {
                paint.setColor(coffee ? 0x50FFE9C8 : 0xB0FFFFFF);
                canvas.drawCircle(x - r * 0.3f, y - r * 0.35f, r * 0.22f, paint);
            }
        }
        canvas.restore();
        glass(canvas, top - thick);
    }

    private void drawBubbles(Canvas canvas, float top, float time) {
        due += time * (17 + 2.2f * Math.max(0, foam - least)) * Math.min(1, (h - top) / (40 * dp) + 0.3f);
        for (; due >= 1; due--) {
            if (bubbles.size() > 70) continue;
            boolean stream = random.nextInt(3) > 0;
            float x = stream ? streams[random.nextInt(streams.length)] : random.nextFloat();
            bubbles.add(new float[] {x * w, stream ? h - 6 * dp : between(top, h), between(0.25f, 0.5f) * dp, between(0, 6)});
        }
        for (int i = bubbles.size() - 1; i >= 0; i--) {
            float[] b = bubbles.get(i);
            b[2] += 0.13f * dp * time; // they grow on the way up, and so speed up
            b[1] -= (16 * dp + 26 * b[2]) * time;
            float x = b[0] + 0.7f * dp * sin(clock * 5 + b[3]);
            if (b[1] < top) {
                bubbles.remove(i);
                continue;
            }
            paint.setColor(0x38FFC98C);
            canvas.drawCircle(x, b[1], b[2], paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.22f * dp);
            paint.setColor(0x90FFD9A8);
            canvas.drawCircle(x, b[1], b[2], paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void drawSteam(Canvas canvas, float from, float time, float strong) {
        for (float[] s : steam) {
            s[0] += time * s[2];
            if (s[0] >= 1) {
                s[0] -= 1;
                fresh(s);
            }
            float a = s[0], up = a * 58 * dp;
            float x = s[1] * w + (sin(a * 4.2f + s[3] + clock * 0.5f) * 5 + sin(a * 9 + s[3] * 2) * 1.6f) * a * dp;
            float fade = (float) Math.sin(Math.PI * Math.sqrt(a));
            puff(canvas, x, from - up, (3.5f + 8 * a) * dp, (9 + 11 * a) * dp, alpha(0.17f * fade * strong, 0xFFF4F1EC));
        }
    }
}
