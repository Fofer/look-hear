package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Sand or water that enters an outlined pill at its top, splits, and runs down inside both sides of the outline. */
final class Tubes {
    private static final float GRAVITY = 700, START = 60; // dp per second
    private static final float STEP = 0.01f; // seconds between the distances below

    private static final class Grain {
        long born;
        int side, color;
        float pace, aside, size;
    }

    private final List<Grain> grains = new ArrayList<>();
    private final List<long[]> gushes = new ArrayList<>(); // when each one started and stopped
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float dp, width, height, inset, round, bend;
    private final float[] gone = new float[200]; // how far along something is after each step
    private long last, until;
    private float due;
    private boolean water;
    private int[] colors = {0};

    /** For a pill of this size, whose outline's middle is this far inside its edge. */
    Tubes(float dp, float width, float height, float inset) {
        this.dp = dp;
        this.width = width;
        this.height = height;
        this.inset = inset;
        round = width / 2 - inset;
        bend = round * (float) Math.PI / 2;
        paint.setStrokeCap(Paint.Cap.ROUND);
        float speed = START * dp;
        for (int i = 1; i < gone.length; i++) {
            gone[i] = gone[i - 1] + speed * STEP;
            // It hardly speeds up along the top, then falls freely down the side.
            speed += GRAVITY * dp * STEP * (float) Math.sin(Math.min(gone[i], bend) / round);
        }
    }

    void run(Pour pour, int[] colors, long ms) {
        water = pour == Pour.WATER;
        this.colors = colors;
        long now = SystemClock.uptimeMillis();
        ms = Math.round(ms * (0.85f + 0.4f * random.nextFloat()));
        if (!running()) last = now;
        if (water) {
            if (now < until) gushes.get(gushes.size() - 1)[1] = Math.max(until, now + ms);
            else gushes.add(new long[] {now, now + ms});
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

    /** Seconds until what's poured reaches this height. */
    float fall(float level) {
        float far = along(level);
        int i = 0;
        while (i < gone.length - 1 && gone[i] < far) i++;
        return i * STEP;
    }

    /** The distance from the top's middle, along the outline, down to this height. */
    private float along(float level) {
        float y = Math.max(inset, Math.min(height - width / 2, level));
        if (y >= width / 2) return bend + y - width / 2;
        return round * (float) Math.acos(Math.max(0, (width / 2 - y) / round));
    }

    private float gone(float seconds) {
        float at = Math.max(0, seconds) / STEP;
        int i = Math.min(gone.length - 2, (int) at);
        return gone[i] + (gone[i + 1] - gone[i]) * Math.min(1, at - i);
    }

    /** Where this far along is: across from the middle, for the right side, moved outward by some. */
    private float across(float far, float out) { return (round + out) * (float) Math.sin(Math.min(far, bend) / round); }

    private float down(float far, float out) {
        if (far > bend) return width / 2 + far - bend;
        return width / 2 - (round + out) * (float) Math.cos(far / round);
    }

    void draw(Canvas canvas, float level) {
        long now = SystemClock.uptimeMillis();
        float time = Math.min(50, now - last) / 1000f, end = along(level);
        last = now;
        for (int i = gushes.size() - 1; i >= 0; i--) {
            long[] g = gushes.get(i);
            float head = Math.min(end, gone((now - g[0]) / 1000f)), tail = now < g[1] ? 0 : gone((now - g[1]) / 1000f);
            if (tail >= end) {
                gushes.remove(i);
                continue;
            }
            for (int side = -1; side <= 1; side += 2) {
                drawWater(canvas, side, tail, head, 0, 2.3f, colors[0]);
                drawWater(canvas, side, tail, head, 0.4f, 0.6f, 0xD0FFFFFF); // light catching it
            }
        }
        due = !water && now < until ? due + time * 520 : 0;
        for (; due >= 1; due--) {
            Grain g = new Grain();
            g.born = now - random.nextInt(Math.max(1, Math.round(time * 1000)));
            g.side = random.nextBoolean() ? 1 : -1; // evenly, more or less
            g.pace = 0.88f + 0.24f * random.nextFloat();
            g.aside = (random.nextFloat() - 0.5f) * 1.9f * dp;
            g.size = (0.28f + 0.3f * random.nextFloat()) * dp;
            g.color = colors[random.nextInt(colors.length)];
            grains.add(g);
        }
        paint.setStyle(Paint.Style.FILL);
        for (int i = grains.size() - 1; i >= 0; i--) {
            Grain g = grains.get(i);
            float far = gone((now - g.born) / 1000f * g.pace);
            if (far >= end) {
                grains.remove(i);
                continue;
            }
            paint.setColor(g.color);
            canvas.drawCircle(width / 2 + g.side * across(far, g.aside), down(far, g.aside), g.size, paint);
        }
    }

    private void drawWater(Canvas canvas, int side, float tail, float head, float out, float wide, int color) {
        path.rewind();
        int steps = Math.max(2, Math.round((head - tail) / (3 * dp)));
        for (int i = 0; i <= steps; i++) {
            float far = tail + (head - tail) * i / steps;
            float x = width / 2 + side * across(far, out * dp), y = down(far, out * dp);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(wide * dp);
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }
}
