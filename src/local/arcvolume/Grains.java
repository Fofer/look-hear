package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A stream of falling sand. */
final class Grains {
    private static final float GRAVITY = 700, START = 50; // dp per second
    private static final int PER_SECOND = 170;

    private static final class Grain { float x, y, across, down, size; }

    private final List<Grain> grains = new ArrayList<>();
    private final Random random = new Random();
    private final float dp;
    private long last, until;
    private float due;

    Grains(float dp) { this.dp = dp; }

    /** Runs for this long, or longer if it's already running. */
    void run(long ms) {
        long now = SystemClock.uptimeMillis();
        if (!running()) last = now;
        until = Math.max(until, now + ms);
    }

    void stop() {
        until = 0;
        grains.clear();
    }

    boolean flowing() { return SystemClock.uptimeMillis() < until; }

    boolean running() { return flowing() || !grains.isEmpty(); }

    /** Moves the sand along and draws it, from one height down to another. */
    void draw(Canvas canvas, Paint paint, float x, float from, float to, float halfWidth) {
        long now = SystemClock.uptimeMillis();
        float time = Math.min(50, now - last) / 1000f;
        last = now;
        due = flowing() ? due + time * PER_SECOND : 0;
        for (; due >= 1; due--) {
            Grain g = new Grain();
            g.down = START * dp * (0.7f + 0.6f * random.nextFloat());
            g.x = x + (random.nextFloat() + random.nextFloat() - 1) * halfWidth;
            g.y = from + g.down * time * random.nextFloat();
            g.across = (random.nextFloat() - 0.5f) * 5 * dp;
            g.size = (0.6f + 0.6f * random.nextFloat()) * dp;
            grains.add(g);
        }
        for (int i = grains.size() - 1; i >= 0; i--) {
            Grain g = grains.get(i);
            g.down += GRAVITY * dp * time;
            g.y += g.down * time;
            g.x += g.across * time;
            if (g.y > to) grains.remove(i);
            else canvas.drawCircle(g.x, g.y, g.size, paint);
        }
    }
}
