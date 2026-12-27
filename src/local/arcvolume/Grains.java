package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A falling stream of sand or water. No two are quite the same. */
final class Grains {
    private static final float GRAVITY = 700, START = 50; // dp per second

    private static final class Grain {
        float x, y, across, down, size;
        int color;
    }

    /** Water that started and stopped leaving at these times. */
    private static final class Gush {
        long start, end;
        float beat, wander, wide; // how it wobbles
    }

    private final List<Grain> grains = new ArrayList<>(); // or drops of a splash
    private final List<Gush> gushes = new ArrayList<>();
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final float dp;
    private long last, until;
    private float due;
    private boolean water, melting;
    private int[] stream = Pour.WATER.stream();
    private int[] colors = {0};

    Grains(float dp) {
        this.dp = dp;
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    /** Runs for about this long, or longer if it's already running. */
    void run(Pour pour, int[] colors, long ms) {
        water = pour.liquid();
        melting = pour == Pour.SNOW;
        stream = pour.stream();
        this.colors = colors;
        long now = SystemClock.uptimeMillis();
        ms = Math.round(ms * (0.85f + 0.4f * random.nextFloat()));
        if (!running()) last = now;
        if (water) {
            if (now < until) {
                gushes.get(gushes.size() - 1).end = Math.max(until, now + ms);
            } else {
                Gush g = new Gush();
                g.start = now;
                g.end = now + ms;
                g.beat = 11 + 7 * random.nextFloat();
                g.wander = 6 * random.nextFloat();
                g.wide = 0.8f + 0.5f * random.nextFloat();
                gushes.add(g);
            }
        }
        until = Math.max(until, now + ms);
    }

    void stop() {
        until = 0;
        grains.clear();
        gushes.clear();
    }

    boolean flowing() { return SystemClock.uptimeMillis() < until; }

    boolean running() { return flowing() || !grains.isEmpty() || !gushes.isEmpty(); }

    /** Moves the stream along and draws it, from one height down to another. */
    void draw(Canvas canvas, float x, float from, float to, float halfWidth) {
        long now = SystemClock.uptimeMillis();
        float time = Math.min(50, now - last) / 1000f;
        last = now;
        if (water) {
            for (int i = gushes.size() - 1; i >= 0; i--) {
                if (!drawGush(canvas, gushes.get(i), now, x, from, to, halfWidth)) gushes.remove(i);
            }
        } else {
            addSand(time, x, from, halfWidth);
        }
        for (int i = grains.size() - 1; i >= 0; i--) {
            Grain g = grains.get(i);
            g.down += GRAVITY * dp * time;
            g.y += g.down * time;
            g.x += g.across * time;
            if (g.y > to && g.down > 0) {
                grains.remove(i);
                continue;
            }
            paint.setColor(g.color);
            paint.setStrokeWidth(2 * g.size);
            // A little streak, as falling grains blur.
            canvas.drawLine(g.x, g.y - Math.abs(g.down) * 0.003f, g.x, g.y, paint);
        }
    }

    private void addSand(float time, float x, float from, float halfWidth) {
        // It comes in slight surges.
        float surge = 1 + 0.35f * (float) Math.sin(last / 90.0) * random.nextFloat();
        due = flowing() ? due + time * (melting ? 13 : 430) * surge : 0;
        for (; due >= 1; due--) {
            Grain g = new Grain();
            g.down = START * dp * (0.6f + 0.8f * random.nextFloat());
            g.x = x + (float) random.nextGaussian() * (melting ? 2.4f : 0.38f) * halfWidth;
            g.y = from + g.down * time * random.nextFloat();
            g.across = melting ? 0 : (float) random.nextGaussian() * 2.2f * dp;
            g.size = (melting ? 0.7f + 0.5f * random.nextFloat() : 0.28f + 0.32f * random.nextFloat()) * dp;
            g.color = colors[random.nextInt(colors.length)];
            grains.add(g);
        }
    }

    /** Seconds to fall this far. */
    float fall(float far) {
        float g = GRAVITY * dp, v = START * dp;
        return ((float) Math.sqrt(v * v + 2 * g * far) - v) / g;
    }

    private float fallen(float seconds) { return START * dp * seconds + GRAVITY * dp * seconds * seconds / 2; }

    /** One unbroken stream, thinner as it speeds up, that starts to come apart further down. False once it's gone. */
    private boolean drawGush(Canvas canvas, Gush g, long now, float x, float from, float to, float halfWidth) {
        float head = Math.min(to, from + fallen((now - g.start) / 1000f));
        float tail = now < g.end ? from : from + fallen((now - g.end) / 1000f);
        if (tail >= to) return false;
        int steps = Math.max(2, Math.round((head - tail) / (1.5f * dp)));
        float[] wide = new float[steps + 1], middle = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float y = tail + (head - tail) * i / steps, taken = fall(y - from);
            float left = now / 1000f - taken; // when this bit left, so its wobble falls along with it
            float speed = START + GRAVITY * taken;
            float apart = Math.min(1.5f, Math.max(0, (y - from) / dp - 55) / 60);
            float wobble = (float) (Math.sin(left * g.beat * 6.28 + g.wander) + 0.5 * Math.sin(left * g.beat * 10.3));
            wide[i] = halfWidth * g.wide * (float) Math.sqrt(START / speed) * Math.max(0, 1 + (0.12f + apart) * wobble);
            float end = Math.min(y - tail, head < to ? head - y : 99 * dp); // round ends
            wide[i] *= Math.min(1, (float) Math.sqrt(Math.max(0, end) / (2.5f * dp)) + (tail == from ? 1 : 0) * (y - from < 3 * dp ? 1 : 0));
            middle[i] = x + 0.5f * dp * (float) Math.sin(left * 9 + g.wander) * Math.min(1, taken * 5);
        }
        ribbon(wide, middle, tail, head, 1, 0); // clear water shows mostly by its edges
        paint.setColor(stream[0]);
        canvas.drawPath(shape, paint);
        ribbon(wide, middle, tail, head, 0.68f, 0);
        paint.setColor(stream[1]);
        canvas.drawPath(shape, paint);
        ribbon(wide, middle, tail, head, 0.17f, -0.4f); // light catching one side
        paint.setColor(stream[2]);
        canvas.drawPath(shape, paint);
        if (head >= to && random.nextInt(3) > 0) {
            Grain d = new Grain();
            d.x = x + (random.nextFloat() - 0.5f) * 3 * dp;
            d.y = to;
            d.down = -(35 + 85 * random.nextFloat() * random.nextFloat()) * dp;
            d.across = (float) random.nextGaussian() * 26 * dp;
            d.size = (0.35f + 0.6f * random.nextFloat()) * dp;
            d.color = stream[3];
            grains.add(d);
        }
        return true;
    }

    private void ribbon(float[] wide, float[] middle, float top, float bottom, float part, float aside) {
        shape.rewind();
        int n = wide.length - 1;
        for (int i = 0; i <= n; i++) {
            float x = middle[i] + wide[i] * (aside - part), y = top + (bottom - top) * i / n;
            if (i == 0) shape.moveTo(x, y); else shape.lineTo(x, y);
        }
        for (int i = n; i >= 0; i--) shape.lineTo(middle[i] + wide[i] * (aside + part), top + (bottom - top) * i / n);
        shape.close();
    }
}
