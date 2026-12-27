package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;

/** An inflatable tube man over a blower. Air holds him up and shakes him about, and without it he folds up on the ground. */
final class TubeManScene extends Sketch {
    private static final float STEP = 1 / 120f, GRAVITY = 620, THICK = 14.5f, ARM = 5.6f, BLOWER = 40;
    private static final int BODY = 20, REACH = 8; // points in the body, and in an arm
    private static final int SHOULDER = 13, FACE = 16;
    private static final int[] RED = {0xFF8E1420, 0xFFD42A34, 0xFFF0525A, 0xFFFF9C9C}, YELLOW = {0xFFB77A08, 0xFFF2B51D, 0xFFFFD65A, 0xFFFFF0B4};
    private static final int[] FLAGS = {0xFFE8434B, 0xFFF6C037, 0xFFF4F6F8, 0xFF3FB56B};

    /** Points in a row, a fixed distance apart: where they are, and where they just were. */
    private static final class Chain {
        final float[] x, y, oldX, oldY;

        Chain(int points) {
            x = new float[points];
            y = new float[points];
            oldX = new float[points];
            oldY = new float[points];
        }

        void put(int i, float toX, float toY) {
            x[i] = oldX[i] = toX;
            y[i] = oldY[i] = toY;
        }
    }

    private final Chain body = new Chain(BODY);
    private final Chain[] arms = {new Chain(REACH), new Chain(REACH)};
    private final float ground = H - BLOWER;
    private float air, length, slump, last = -1, owed, fan;
    private float kink = 2, kinkSide = 1, nextKink; // a gust on its way up the body, from 0 to 1

    TubeManScene(float dp, int high) { super(dp, high, 110); }

    @Override void react(boolean louder, float to) {
        super.react(louder, to);
        float change = last < 0 ? 0.1f : Math.abs(to - last);
        last = to;
        if (louder) slump = 0;
        else slump = Math.min(1, Math.max(slump, 0.5f + 3 * change));
    }

    private boolean off(float level) { return muted || level < 0.005f && goal < 0.005f; }

    private float fullLength(float level) { return limit(H * level - BLOWER, 62, H - BLOWER - 34); }

    @Override void start(float level) {
        if (last < 0) last = goal;
        boolean off = off(level);
        length = off ? 150 : fullLength(level);
        air = off ? 0 : 1;
        for (int i = 0; i < BODY; i++) body.put(i, W / 2, ground - length * i / (BODY - 1));
        for (int a = 0; a < 2; a++) {
            for (int i = 0; i < REACH; i++) arms[a].put(i, body.x[SHOULDER] + (a * 2 - 1) * i * 5, body.y[SHOULDER] - i * 2);
        }
        for (int i = 0; i < 150; i++) move(level);
    }

    private void move(float level) {
        boolean off = off(level);
        slump *= fade(1.5f, STEP);
        // Little air at a low volume, so he can hardly stand.
        float to = off ? 0 : (0.62f + 0.38f * smooth(0.05f, 0.4f, level)) * (1 - 0.95f * smooth(0.12f, 0.6f, slump)) + 0.25f * up;
        air += (to - air) * (1 - fade(to > air ? 5 : 7, STEP));
        float want = off ? 150 : fullLength(level);
        // He's folded up before he gets shorter.
        length += (want - length) * (1 - fade(want > length ? 6 : 1.7f, STEP));
        kink += STEP * 1.5f;
        nextKink -= STEP;
        if (nextKink < 0) {
            kink = 0;
            kinkSide = random.nextInt(4) == 0 ? kinkSide : -kinkSide;
            nextKink = between(0.55f, 1.25f);
        }

        float part = length / (BODY - 1), firm = clamp(air), limp = 1 - firm;
        for (int i = 1; i < BODY; i++) {
            float f = i / (float) (BODY - 1), near = Math.max(0, 1 - Math.abs(f - kink) * 5);
            float gust = 2 * noise(f * 0.3f - clock * 0.42f, 0.2f) - 1;
            float side = firm * (0.25f + 0.75f * f) * (3300 * gust + 500 * sin(clock * 8 - f * 8)) + firm * kinkSide * near * 3600;
            side -= firm * (body.x[i] - W / 2) * 34; // or he'd lean on the glass
            // Limp, it goes back and forth in folds.
            side += limp * (i > FACE - 2 ? 520 : i / 4 % 2 == 0 ? 330 : -330);
            float lift = GRAVITY - 1750 * firm * (1 - 0.95f * near);
            fly(body, i, side, lift, 0.982f);
        }
        for (int turn = 0; turn < 7; turn++) {
            body.x[0] = W / 2;
            body.y[0] = ground;
            for (int i = 1; i < BODY - 1; i++) straighten(body, i, 0.075f * firm * firm);
            for (int i = 1; i < BODY; i++) hold(body, i, part, i == 1);
            for (int i = 1; i < BODY; i++) {
                float f = i / (float) (BODY - 1);
                // The folds lie on top of each other.
                float floor = i > FACE - 2 ? H - 26 : ground - 4 - 30 * f * limp; // and his head hangs down beside them
                body.x[i] = limit(body.x[i], THICK * 0.75f, W - THICK * 0.75f);
                if (body.y[i] > floor) {
                    body.y[i] = floor;
                    body.oldX[i] += (body.x[i] - body.oldX[i]) * 0.2f; // it rubs
                }
            }
        }

        float reach = limit(length * 0.3f, 26, 74) / (REACH - 1);
        for (int a = 0; a < 2; a++) {
            Chain arm = arms[a];
            int out = a * 2 - 1;
            for (int i = 1; i < REACH; i++) {
                float f = i / (float) (REACH - 1);
                float side = firm * (out * 650 + 2400 * f * (2 * noise(f * 0.1f - clock * 0.5f, 0.45f + 0.3f * a) - 1));
                float lift = GRAVITY + firm * (-900 + 2600 * f * (2 * noise(0.5f + f * 0.1f - clock * 0.55f, 0.1f + 0.35f * a) - 1));
                fly(arm, i, side, lift, 0.98f);
            }
            for (int turn = 0; turn < 4; turn++) {
                arm.x[0] = body.x[SHOULDER];
                arm.y[0] = body.y[SHOULDER];
                for (int i = 1; i < REACH - 1; i++) straighten(arm, i, 0.1f * firm);
                for (int i = 1; i < REACH; i++) {
                    hold(arm, i, reach, i == 1);
                    arm.x[i] = limit(arm.x[i], 4, W - 4);
                    arm.y[i] = Math.min(arm.y[i], H - 22);
                }
            }
        }
    }

    private static void fly(Chain c, int i, float side, float lift, float keep) {
        float x = c.x[i], y = c.y[i];
        c.x[i] += (x - c.oldX[i]) * keep + side * STEP * STEP;
        c.y[i] += (y - c.oldY[i]) * keep + lift * STEP * STEP;
        c.oldX[i] = x;
        c.oldY[i] = y;
    }

    /** Pushes a point toward the middle of its neighbors, and them away from it. */
    private static void straighten(Chain c, int i, float strong) {
        float dx = ((c.x[i - 1] + c.x[i + 1]) / 2 - c.x[i]) * strong, dy = ((c.y[i - 1] + c.y[i + 1]) / 2 - c.y[i]) * strong;
        c.x[i] += dx;
        c.y[i] += dy;
        c.x[i - 1] -= dx / 2;
        c.y[i - 1] -= dy / 2;
        c.x[i + 1] -= dx / 2;
        c.y[i + 1] -= dy / 2;
    }

    private static void hold(Chain c, int i, float apart, boolean fixed) {
        float dx = c.x[i] - c.x[i - 1], dy = c.y[i] - c.y[i - 1], d = (float) Math.sqrt(dx * dx + dy * dy) + 0.001f;
        float off = (d - apart) / d * (fixed ? 1 : 0.5f);
        c.x[i] -= dx * off;
        c.y[i] -= dy * off;
        if (fixed) return;
        c.x[i - 1] += dx * off;
        c.y[i - 1] += dy * off;
    }

    /** One stretch of cloth tube, between the points halfway to its neighbors. */
    private void tube(Canvas c, Chain k, int i, float thick, int[] colors) {
        int n = k.x.length;
        float x = k.x[i], y = k.y[i];
        float x0 = i == 0 ? x : (k.x[i - 1] + x) / 2, y0 = i == 0 ? y : (k.y[i - 1] + y) / 2;
        float x1 = i == n - 1 ? x : (k.x[i + 1] + x) / 2, y1 = i == n - 1 ? y : (k.y[i + 1] + y) / 2;
        stretch(x0, y0, x, y, x1, y1, 0.8f, 0.8f); // no gaps
        c.drawPath(path, line(colors[0], 2 * thick));
        stretch(x0, y0, x, y, x1, y1, i == 0 ? 0 : 5, i == n - 1 ? 0 : 5); // these are moved aside, so they need more
        shine(c, thick, 0.1f, 1.62f, colors[1]);
        shine(c, thick, 0.3f, 0.86f, colors[2]);
        shine(c, thick, 0.45f, 0.24f, colors[3]);
    }

    /** A curve that goes on straight for this much at its ends. */
    private void stretch(float x0, float y0, float x, float y, float x1, float y1, float before, float after) {
        float d0 = (float) Math.hypot(x - x0, y - y0) + 0.001f, d1 = (float) Math.hypot(x1 - x, y1 - y) + 0.001f;
        path.reset();
        path.moveTo(x0 - (x - x0) / d0 * before, y0 - (y - y0) / d0 * before);
        path.lineTo(x0, y0);
        path.quadTo(x, y, x1, y1);
        path.lineTo(x1 + (x1 - x) / d1 * after, y1 + (y1 - y) / d1 * after);
    }

    private void shine(Canvas c, float thick, float aside, float wide, int color) {
        c.save();
        c.translate(-aside * thick * 0.85f, -aside * thick * 0.5f);
        c.drawPath(path, line(color, wide * thick));
        c.restore();
    }

    /** Ribbons from the end of a tube, blowing the way it points. */
    private void ribbons(Canvas c, Chain k, float thick, int count, float long1, int[] colors, float seed) {
        int n = k.x.length - 1;
        float dx = k.x[n] - k.x[n - 1], dy = k.y[n] - k.y[n - 1], d = (float) Math.sqrt(dx * dx + dy * dy) + 0.001f;
        dx /= d;
        dy /= d;
        float firm = clamp(air);
        for (int i = 0; i < count; i++) {
            float at = count == 1 ? 0 : 2f * i / (count - 1) - 1, x = k.x[n] - dy * at * thick * 0.75f, y = k.y[n] + dx * at * thick * 0.75f;
            float wave = firm * 6 * sin(clock * 13 + i * 1.9f + seed), wave2 = firm * 8 * sin(clock * 11 + i * 2.3f + seed + 1);
            float sag = (1 - firm) * long1 * 0.7f, spread = at * long1 * 0.35f;
            path.reset();
            path.moveTo(x - dx * 2, y - dy * 2);
            path.quadTo(x + dx * long1 * 0.5f - dy * (spread * 0.4f + wave), y + dy * long1 * 0.5f + dx * (spread * 0.4f + wave),
                    x + dx * long1 - dy * (spread + wave2), Math.min(H - 18, y + dy * long1 + dx * (spread + wave2) + sag));
            Paint p = line(colors[i % 2 == 0 ? 1 : 2], thick * 1.5f / count + 0.8f);
            c.drawPath(path, p);
        }
    }

    private void face(Canvas c, float thick) {
        float dx = body.x[FACE + 1] - body.x[FACE - 1], dy = body.y[FACE + 1] - body.y[FACE - 1];
        boolean out = air < 0.3f;
        c.save();
        c.translate(body.x[FACE], body.y[FACE]);
        c.rotate((float) Math.toDegrees(Math.atan2(dx, -dy)));
        float s = thick / 14.5f, wide = clamp((air - 0.3f) * 1.6f);
        c.scale(s, s);
        for (int i = -1; i <= 1; i += 2) {
            if (out) { // shut
                c.drawLine(i * 5.6f - 3, -4, i * 5.6f + 3, -4, line(0xFF3A060B, 1.7f));
                continue;
            }
            c.drawOval(i * 5.6f - 4.6f, -10.5f, i * 5.6f + 4.6f, 0.5f, fill(0xFFFFFFFF));
            c.drawCircle(i * 5.6f + 1.6f * sin(clock * 5), -4.6f + 1.4f * sin(clock * 3.7f), 2.3f, fill(0xFF16181C));
        }
        path.reset();
        path.moveTo(-8, 4);
        path.quadTo(0, 6 + 1.5f * wide, 8, 4);
        path.quadTo(5.5f, 7 + 8 * wide, 0, 7 + 8.5f * wide);
        path.quadTo(-5.5f, 7 + 8 * wide, -8, 4);
        path.close();
        c.drawPath(path, fill(0xFF3A060B));
        if (wide > 0.25f) {
            c.save();
            c.clipPath(path);
            c.drawRect(-8, 3, 8, 7.6f, fill(0xFFFFFFFF));
            c.restore();
        }
        c.restore();
    }

    @Override void sketch(Canvas c, float level, float dt) {
        owed += dt;
        for (; owed >= STEP; owed -= STEP) move(level);
        c.drawRect(0, 0, W, H, downward(0, H, new int[] {0xFF1F4E86, 0xFF4C88BC, 0xFF93B7CC}, new float[] {0, 0.6f, 1}));
        // The car lot's flags.
        for (int row = 0; row < 2; row++) {
            float top = 36 + 34 * row, sway = 2.5f * sin(clock * 1.6f + row * 2);
            path.reset();
            path.moveTo(0, top);
            path.quadTo(W / 2, top + 26 + sway, W, top - 6);
            c.drawPath(path, line(0x99FFFFFF, 1));
            for (int i = 0; i < 7; i++) {
                float t = (i + 0.5f) / 7, x = W * t, y = (1 - t) * (1 - t) * top + 2 * t * (1 - t) * (top + 26 + sway) + t * t * (top - 6);
                float blow = 3.5f * sin(clock * 6 + i * 1.3f + row);
                path.reset();
                path.moveTo(x - 5, y);
                path.lineTo(x + 5, y);
                path.lineTo(x + blow, y + 13);
                path.close();
                c.drawPath(path, fill(alpha(0.72f, FLAGS[(i + row) % FLAGS.length])));
            }
        }
        c.drawRect(0, H - 24, W, H, downward(H - 24, H, new int[] {0xFF4A4F57, 0xFF2C2F35}, null));

        float firm = clamp(air), thick = THICK * (0.72f + 0.28f * firm);
        c.drawOval(W / 2 - 34, H - 22, W / 2 + 34, H - 12, fill(0x50000000));
        c.drawRoundRect(W / 2 - 23, ground - 2, W / 2 + 23, H - 14, 5, 5, downward(ground, H - 14, new int[] {0xFF3D434C, 0xFF1C1F24}, null));
        fan += dt * 22 * firm;
        c.drawCircle(W / 2, H - 27, 9.5f, fill(0xFF0E1013));
        for (int i = 0; i < 4; i++) {
            float turn = fan + i * 1.571f;
            c.drawLine(W / 2, H - 27, W / 2 + 8 * sin(turn + 1.571f), H - 27 + 8 * sin(turn), line(0xFF7C8792, 2.6f));
        }
        c.drawCircle(W / 2, H - 27, 9.5f, line(0xFFF2B51D, 1.6f));

        for (int i = 0; i < BODY; i++) {
            if (i == SHOULDER + 1) { // the arms are behind his head, when that hangs down
                for (int a = 0; a < 2; a++) {
                    float arm = ARM * (0.75f + 0.25f * firm);
                    ribbons(c, arms[a], arm, 3, 13, YELLOW, a * 3);
                    for (int j = 0; j < REACH; j++) tube(c, arms[a], j, arm, YELLOW);
                }
                tube(c, body, SHOULDER, thick, RED); // over where they start
            }
            if (i == BODY - 1) ribbons(c, body, thick, 6, 24, YELLOW, 0);
            tube(c, body, i, thick, RED);
        }
        face(c, thick);
    }
}
