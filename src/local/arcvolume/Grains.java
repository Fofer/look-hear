package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** A falling stream of sand or water, that can splash on the floor. No two are quite the same. */
final class Grains {
    private static final float GRAVITY = 700, START = 50; // dp per second
    private static final float REACH = 58; // how far a splash gets to either side, in dp. The window ends just after.

    private static final class Grain {
        float x, y, across, down, size;
        float rests; // seconds left of lying on the floor, or 0 if it's in the air
        boolean again; // it has already hit the floor once
        int color;
    }

    /** Water that started and stopped leaving at these times. */
    private static final class Gush {
        long start, end;
        float beat, wander, wide; // how it wobbles
        float glug, glugs; // how much it comes in pulses, and how many a second
        float apart; // how far down it starts to break up, in dp
        float splash, many, lean; // how hard and how much it splashes, and how much more to one side, from -1 to 1
        float run; // how far the puddle spreads, next to the most
        boolean landed;
    }

    /** Ways a liquid can pour. Each has its turn before any comes again, as the race car's crashes do. */
    private static final int STEADY = 0, GLUG = 1, SPLASHY = 2, TRICKLE = 3, KINDS = 4;
    private static final List<Integer> kinds = new ArrayList<>();
    private static int lastKind = -1;

    private int nextKind() {
        if (kinds.isEmpty()) {
            for (int i = 0; i < KINDS; i++) kinds.add(i);
            Collections.shuffle(kinds, random);
            if (kinds.get(KINDS - 1) == lastKind) Collections.swap(kinds, 0, KINDS - 1);
        }
        return lastKind = kinds.remove(kinds.size() - 1);
    }

    private float between(float from, float to) { return from + (to - from) * random.nextFloat(); }

    /** Picks how this one pours, a little different from the last. */
    private void style(Gush g) {
        g.beat = 11 + 7 * random.nextFloat();
        g.wander = 6 * random.nextFloat();
        g.lean = between(-0.45f, 0.45f);
        g.glugs = between(4, 6.5f);
        switch (nextKind()) {
            case GLUG: // comes out in gulps, like from a bottle
                g.wide = between(1, 1.3f); g.glug = between(0.35f, 0.55f); g.apart = between(45, 65);
                g.splash = between(1, 1.25f); g.many = between(0.9f, 1.2f); g.run = between(0.8f, 1);
                break;
            case SPLASHY: // fast and wide, breaking up early and splashing far
                g.wide = between(1.1f, 1.35f); g.glug = between(0.05f, 0.15f); g.apart = between(32, 48);
                g.splash = between(1.2f, 1.45f); g.many = between(1.2f, 1.5f); g.run = 1;
                g.lean = between(-0.7f, 0.7f);
                break;
            case TRICKLE: // thin and careful
                g.wide = between(0.6f, 0.8f); g.glug = between(0, 0.08f); g.apart = between(70, 95);
                g.splash = between(0.55f, 0.75f); g.many = between(0.5f, 0.7f); g.run = between(0.55f, 0.75f);
                break;
            default: // steady
                g.wide = between(0.85f, 1.15f); g.glug = between(0, 0.1f); g.apart = between(55, 75);
                g.splash = between(0.8f, 1); g.many = between(0.85f, 1.05f); g.run = between(0.75f, 0.95f);
        }
    }

    private final List<Grain> grains = new ArrayList<>(); // or drops of a splash
    private final List<Gush> gushes = new ArrayList<>();
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final float dp;
    private final boolean floor;
    private float pool, spread, clock; // the puddle's depth from 0 to 1, how far it has run in dp, and seconds for its ripples
    private float run = 0.85f; // how far the last pour's puddle spreads, next to the most
    private long last, until;
    private float due;
    private boolean water, melting;
    private int[] stream = Pour.WATER.stream();
    private int[] colors = {0};

    Grains(float dp, boolean floor) {
        this.dp = dp;
        this.floor = floor;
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
                style(g);
                gushes.add(g);
            }
        }
        until = Math.max(until, now + ms);
    }

    void stop() {
        until = 0;
        grains.clear();
        gushes.clear();
        pool = spread = 0;
    }

    boolean flowing() { return SystemClock.uptimeMillis() < until; }

    boolean running() { return flowing() || !grains.isEmpty() || !gushes.isEmpty() || pool > 0; }

    /** Moves the stream along and draws it, from one height down to another. */
    void draw(Canvas canvas, float x, float from, float to, float halfWidth) {
        long now = SystemClock.uptimeMillis();
        float time = Math.min(50, now - last) / 1000f;
        last = now;
        if (water) {
            for (int i = gushes.size() - 1; i >= 0; i--) {
                if (!drawGush(canvas, gushes.get(i), now, time, x, from, to, halfWidth)) gushes.remove(i);
            }
        } else {
            addSand(time, x, from, halfWidth);
        }
        if (pool > 0) drawPool(canvas, time, x, to);
        for (int i = grains.size() - 1; i >= 0; i--) {
            Grain g = grains.get(i);
            if (g.rests > 0) { // sand lying in a heap, which slumps as it goes
                g.rests -= time;
                g.x += (g.x - x) * 0.7f * time;
                g.y = Math.min(to, g.y + 3.5f * dp * time);
                if (g.rests <= 0) {
                    grains.remove(i);
                    continue;
                }
                paint.setColor(faded(g.color, Math.min(1, g.rests * 2.5f)));
                canvas.drawCircle(g.x, g.y, g.size, paint);
                continue;
            }
            g.down += GRAVITY * dp * time;
            g.y += g.down * time;
            g.x += g.across * time;
            if (g.y > to && g.down > 0) {
                if (!floor || !lands(g, x, to)) grains.remove(i);
                continue;
            }
            paint.setColor(floor ? faded(g.color, (REACH - Math.abs(g.x - x) / dp) / 10) : g.color);
            paint.setStrokeWidth(2 * g.size);
            // A little streak, as falling grains blur.
            canvas.drawLine(g.x, g.y - Math.abs(g.down) * 0.003f, g.x, g.y, paint);
        }
    }

    private static int faded(int color, float by) {
        return Math.round((color >>> 24) * Math.max(0, Math.min(1, by))) << 24 | color & 0xFFFFFF;
    }

    /** Something hit the floor. Sand bounces or lies down, and drops break into smaller ones. False if it's gone. */
    private boolean lands(Grain g, float x, float to) {
        if (water || melting) {
            pool = Math.min(1, pool + (melting ? 0.05f : 0.006f));
            if (!g.again && grains.size() < 260 && (melting || g.size > 0.75f * dp && random.nextBoolean())) {
                for (int i = 0; i < (melting ? 4 : 2); i++) {
                    drop(g.x, to, (float) random.nextGaussian() * 26, 40 + 60 * random.nextFloat(), 0.3f + 0.3f * random.nextFloat()).again = true;
                }
            }
            return false;
        }
        if (!g.again && random.nextInt(4) == 0) {
            g.again = true;
            g.y = to;
            g.down = -(30 + 115 * random.nextFloat() * random.nextFloat()) * dp;
            g.across = (float) random.nextGaussian() * 30 * dp;
            return true;
        }
        if (random.nextInt(3) == 0) return false;
        float off = g.again ? (g.x - x) / dp : (float) random.nextGaussian() * 7.5f, high = Math.max(0, 7.5f - Math.abs(off) * 0.5f);
        g.x = x + off * dp;
        g.y = to - high * random.nextFloat() * dp;
        g.rests = 0.5f + 0.9f * random.nextFloat();
        return true;
    }

    private Grain drop(float x, float to, float across, float up, float size) {
        Grain d = new Grain();
        d.x = x;
        d.y = to;
        d.across = across * dp;
        d.down = -up * dp;
        d.size = size * dp;
        d.color = stream[random.nextInt(4) == 0 ? 2 : random.nextInt(3) == 0 ? 1 : 3];
        grains.add(d);
        return d;
    }

    /** A crown of this many drops, thrown up and out to both sides, more to one side if it leans. */
    private void crown(float x, float to, int many, float strong, float lean) {
        for (int i = 0; i < many && grains.size() < 260; i++) {
            float side = (random.nextFloat() < 0.5f + lean / 2 ? 1 : -1) * (12 + 85 * random.nextFloat()), big = random.nextFloat();
            drop(x + side * 0.05f * dp, to, side * strong, (90 + 240 * random.nextFloat()) * strong, 0.45f + 1.25f * big * big);
        }
    }

    /** What has landed, running out to the sides and thinning until it's gone. */
    private void drawPool(Canvas canvas, float time, float x, float to) {
        clock += time;
        boolean fed = false;
        for (Gush g : gushes) {
            fed |= g.landed;
            run = g.run;
        }
        spread += ((fed ? 40 * run : (REACH - 4) * Math.min(1, run + 0.15f)) - spread) * Math.min(1, (fed ? 3.2f : 1.6f) * time);
        if (!fed) pool -= (0.4f + 1.5f * pool) * time;
        if (pool <= 0.01f) {
            pool = spread = 0;
            return;
        }
        float deep = (melting ? 2 : 6.5f) * (float) Math.pow(pool, 0.75), run = spread * (melting ? 0.4f : 1), shows = Math.min(1, pool * 4);
        int steps = 48;
        shape.rewind();
        shape.moveTo(x - run * dp, to + dp);
        for (int i = 0; i <= steps; i++) {
            float a = 2f * i / steps - 1, off = a * run;
            // Rings run outward from where it's hit, higher in the middle.
            float ring = (float) (Math.sin(Math.abs(off) * 0.42f - clock * 17) + 0.5 * Math.sin(off * 0.71f + clock * 11));
            float high = deep * (float) Math.pow(1 - a * a, 0.7) * (0.66f + (fed ? 0.2f : 0.2f * pool) * ring);
            if (fed) high += (5 + 2.5f * (float) Math.sin(clock * 37)) * (float) Math.exp(-off * off / 26);
            shape.lineTo(x + off * dp, to - Math.max(0, high) * dp);
        }
        shape.lineTo(x + run * dp, to + dp);
        shape.close();
        paint.setColor(faded(stream[0], shows * 0.85f));
        canvas.drawPath(shape, paint);
        paint.setColor(faded(stream[1], shows));
        canvas.drawPath(shape, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.8f * dp);
        paint.setColor(faded(stream[2], shows * 0.42f));
        canvas.drawPath(shape, paint);
        paint.setStyle(Paint.Style.FILL);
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
    private boolean drawGush(Canvas canvas, Gush g, long now, float time, float x, float from, float to, float halfWidth) {
        float head = Math.min(to, from + fallen((now - g.start) / 1000f));
        float tail = now < g.end ? from : from + fallen((now - g.end) / 1000f);
        if (tail >= to) {
            if (floor) crown(x, to, Math.round(16 * g.many), 0.8f * g.splash, g.lean); // the last of it
            return false;
        }
        int steps = Math.max(2, Math.round((head - tail) / (1.5f * dp)));
        float[] wide = new float[steps + 1], middle = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float y = tail + (head - tail) * i / steps, taken = fall(y - from);
            float left = now / 1000f - taken; // when this bit left, so its wobble falls along with it
            float speed = START + GRAVITY * taken;
            float apart = Math.min(1.5f, Math.max(0, (y - from) / dp - g.apart) / 60);
            float wobble = (float) (Math.sin(left * g.beat * 6.28 + g.wander) + 0.5 * Math.sin(left * g.beat * 10.3));
            float gulp = 1 + g.glug * (float) Math.sin(left * g.glugs * 6.28 + g.wander);
            wide[i] = halfWidth * g.wide * gulp * (float) Math.sqrt(START / speed) * Math.max(0, 1 + (0.12f + apart) * wobble);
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
        if (head >= to && floor) {
            if (!g.landed) crown(x, to, Math.round(26 * g.many), 1.05f * g.splash, g.lean);
            g.landed = true;
            pool = Math.min(1, pool + 2.6f * time);
            due += 105 * time * g.many;
            crown(x, to, (int) due, (0.55f + 0.4f * random.nextFloat()) * g.splash, g.lean);
            due -= (int) due;
        } else if (head >= to && random.nextInt(3) > 0) {
            Grain d = new Grain();
            d.x = x + (random.nextFloat() - 0.5f) * 3 * dp;
            d.y = to;
            d.down = -(35 + 85 * random.nextFloat() * random.nextFloat()) * dp;
            d.across = ((float) random.nextGaussian() + g.lean) * 26 * g.splash * dp;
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
