package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.ArrayList;
import java.util.List;

/** A drink with its own color, foam and fizz. Coffee steams, and wine leaves legs on the glass. */
final class DrinkScene extends Scene {
    private static final int FROTH = 120, WISPS = 9;
    private final boolean steams, legs;
    private final int[] body; // from its surface down
    private final int lit, pale, deep, fizz; // its thin sides, the foam's top and bottom, and the bubbles
    private final float settle, fizzy, fine, frothy; // how fast foam goes, how many bubbles, their size, and how clearly foam is made of them
    private final Path surface = new Path(), head = new Path();
    private final List<float[]> bubbles = new ArrayList<>(); // x, y, size, phase
    private final float[][] froth = new float[FROTH][4]; // across, down, size, shade
    private final float[][] steam = new float[WISPS][4]; // age, x, pace, phase
    private final float[] streams = new float[4]; // where bubbles keep coming from
    private final float least, most; // foam, in dp
    private final float[][] trails = new float[7][3]; // across, width, length
    private float foam, foaming, tilt, tilting, waves, phase, due, wet, wetTop, last;
    private float heady = 1, fizzing = 1; // this pour's foam, next to the usual, and its bubbles

    /** How much foam a pour makes, from a little to a lot. Each has its turn, so two in a row are never alike. */
    private static final float[] HEADS = {0.45f, 0.75f, 1, 1.22f};
    private static final List<Integer> heads = new ArrayList<>();
    private static int lastHead = -1;

    private float nextHead() {
        if (heads.isEmpty()) {
            for (int i = 0; i < HEADS.length; i++) heads.add(i);
            java.util.Collections.shuffle(heads, random);
            if (heads.get(HEADS.length - 1) == lastHead) java.util.Collections.swap(heads, 0, HEADS.length - 1);
        }
        lastHead = heads.remove(heads.size() - 1);
        return HEADS[lastHead] + between(-0.07f, 0.07f);
    }

    DrinkScene(float dp, int high, Pour drink) {
        super(dp, high);
        steams = drink == Pour.COFFEE;
        legs = drink == Pour.WINE;
        switch (drink) {
            case COFFEE:
                body = new int[] {0xFF4A2A15, 0xFF2A150A, 0xFF120804};
                lit = 0x2EA8622C; pale = 0xFFC58F55; deep = 0xFF7C4A20; fizz = 0;
                least = 2.4f; most = 5; settle = 0.9f; fizzy = 0; fine = 0.62f; frothy = 0.42f;
                break;
            case BEER:
                body = new int[] {0xFFE9A52C, 0xFFCF7F16, 0xFF8E4A0B};
                lit = 0x60FFD36A; pale = 0xFFFFFBF0; deep = 0xFFE3C48C; fizz = 0xFFFFF0C4;
                least = 8; most = 25; settle = 0.3f; fizzy = 24; fine = 0.6f; frothy = 0.7f;
                break;
            case CHAMPAGNE:
                body = new int[] {0xFFDDC27A, 0xFFC4A254, 0xFF8F6E2E};
                lit = 0x58FFF3C0; pale = 0xFFFFFDF4; deep = 0xFFE8D7A6; fizz = 0xFFFFFCEB;
                least = 1.1f; most = 21; settle = 1.7f; fizzy = 58; fine = 0.5f; frothy = 0.8f;
                break;
            case WINE:
                body = new int[] {0xFF7C1024, 0xFF4C0715, 0xFF220309};
                lit = 0x60C02440; pale = 0xFFB8485C; deep = 0xFF7A1528; fizz = 0;
                least = 0.55f; most = 1.8f; settle = 1.4f; fizzy = 0; fine = 0.4f; frothy = 0;
                break;
            default: // soda
                body = new int[] {0xFF7A3410, 0xFF46190A, 0xFF1E0A05};
                lit = 0x70C8581A; pale = 0xFFF0DDBF; deep = 0xFFC79A67; fizz = 0xFFFFD9A8;
                least = 3.2f; most = 19; settle = 0.55f; fizzy = 17; fine = 0.75f; frothy = 0.75f;
        }
        for (float[] t : trails) {
            t[0] = random.nextFloat();
            t[1] = between(0.5f, 1.3f);
            t[2] = between(0.45f, 1);
        }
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
            slosh(legs ? 1 : 0.5f);
            if (wet < 0.1f) wetTop = last;
            wet = 1;
        }
    }

    @Override void land() {
        foaming = between(0.45f, 1);
        if (frothy > 0 && !legs) {
            heady = nextHead();
            fizzing = between(0.7f, 1.4f);
        }
        slosh(legs ? 1.5f : 1);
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
        if (foaming > 0) foam += (least + (most - least) * heady - foam) * (1 - (float) Math.exp(-3.2f * time));
        else foam += (least - foam) * (1 - (float) Math.exp(-settle * time));
        float top = h * (1 - level), tall = h - top;
        last = top;
        if (legs) drawLegs(canvas, top, time);
        if (tall < 0.5f) {
            bubbles.clear();
            return;
        }
        if (steams) drawSteam(canvas, top - foam * dp, time, clamp(tall / (12 * dp)));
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

        down(top, h, body, new float[] {0, 0.28f, 1});
        canvas.drawPath(surface, paint);
        // Light only gets through where the drink is thin, near the sides.
        across(new int[] {0x50000000, lit, 0x00000000, 0x00000000, lit, 0x50000000}, new float[] {0, 0.08f, 0.34f, 0.7f, 0.93f, 1});
        canvas.drawPath(surface, paint);
        paint.setShader(null);
        if (fizzy > 0) drawBubbles(canvas, top, time);

        down(top - thick, top + dp, new int[] {pale, Tint.mix(pale, deep, 0.45f), deep}, new float[] {0, 0.6f, 1});
        canvas.drawPath(head, paint);
        paint.setShader(null);
        canvas.save();
        canvas.clipPath(head);
        if (frothy > 0) for (float[] f : froth) {
            float x = f[0] * w + 0.6f * dp * sin(clock * 0.7f + f[3] * 9);
            float y = top - wave(f[0]) * calm - thick * 1.05f + f[1] * (thick * 1.05f + dp);
            float r = f[2] * dp * (fine + (steams ? 0 : Math.min(0.5f, foam / 30))) * (0.7f + 0.6f * f[1]);
            paint.setColor(alpha(0.55f * frothy, f[3] < 0.5f ? deep : Tint.mix(deep, 0xFF000000, 0.3f)));
            canvas.drawCircle(x, y + 0.18f * dp, r, paint);
            paint.setColor(alpha(frothy, Tint.mix(pale, 0xFFFFFFFF, f[3] * (steams ? 0.2f : 0.55f))));
            canvas.drawCircle(x, y, r * 0.86f, paint);
            if (r > 0.6f * dp) {
                paint.setColor(steams ? 0x50FFE9C8 : 0xB0FFFFFF);
                canvas.drawCircle(x - r * 0.3f, y - r * 0.35f, r * 0.22f, paint);
            }
        }
        canvas.restore();
        glass(canvas, top - thick);
    }

    /** What clings to the glass where the wine was, running down in streaks. */
    private void drawLegs(Canvas canvas, float top, float time) {
        wet *= (float) Math.exp(-0.75f * time);
        float tall = top - wetTop;
        if (wet < 0.03f || tall < dp) return;
        down(wetTop, top, new int[] {alpha(0.1f * wet, body[0]), alpha(0.42f * wet, body[0])}, null);
        canvas.drawRect(0, wetTop, w, top, paint);
        paint.setShader(null);
        float run = clamp((1 - wet) * 2.2f + 0.15f);
        for (float[] t : trails) {
            float x = (0.06f + 0.88f * t[0]) * w, end = wetTop + tall * Math.min(1, run * t[2] * 1.3f), half = t[1] * dp;
            paint.setColor(alpha(0.55f * wet, lit));
            canvas.drawRoundRect(x - half * 0.5f, wetTop, x + half * 0.5f, end, half, half, paint);
            canvas.drawCircle(x, end, half, paint);
        }
    }

    private void drawBubbles(Canvas canvas, float top, float time) {
        due += time * (fizzy * fizzing + 2.2f * Math.max(0, foam - least)) * Math.min(1, (h - top) / (40 * dp) + 0.3f);
        for (; due >= 1; due--) {
            if (bubbles.size() > 110) continue;
            boolean stream = random.nextInt(3) > 0;
            float x = stream ? streams[random.nextInt(streams.length)] : random.nextFloat();
            bubbles.add(new float[] {x * w, stream ? h - 6 * dp : between(top, h), between(0.33f, 0.66f) * fine * dp, between(0, 6)});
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
            paint.setColor(alpha(0.22f, fizz));
            canvas.drawCircle(x, b[1], b[2], paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.22f * dp);
            paint.setColor(alpha(0.6f, fizz));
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
