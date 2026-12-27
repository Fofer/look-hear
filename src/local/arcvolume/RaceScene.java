package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** An 8-bit race car, seen from above: the louder, the further up the road and the faster. Muting it ends in a crash. */
final class RaceScene extends Sketch {
    private static final int BLACK = 0xFF0B0C14, CREAM = 0xFFE9E4D4, GRASS = 0xFF2F7D4F, BLADE = 0xFF8FD19E, TAR = 0xFF3B3F4C,
            ORANGE = 0xFFFF8A3D, PAINT = 0xFFC9CCD6, YELLOW = 0xFFFFD23F;
    private static final String[] CAR = {"...bbb...", "kk.bwb.kk", "kkbbwbbkk", "kk.bwb.kk", "...bwb...", "..blwlb..",
            "..bkkkb..", "..bkkkb..", "kkbbwbbkk", "kkbbwbbkk", "kk.bwb.kk", ".bbbbbbb."};
    // A wheel is gone, its nose is crumpled, and it's scorched.
    private static final String[] WRECK = {".........", "...db....", "...dwb.kk", "kkbdwbbkk", "kkbbdb.kk", "...dwd...",
            "..ddkbb..", "..bkkkd..", "..bdwdbkk", "..bddbbkk", "...dwd.kk", ".bbbd.bb."};
    private static final float HALF = 6, SPIN = 0.85f; // units, and seconds until it hits
    private final Path outline = new Path(), rim = new Path(), inside = new Path();
    private final Bitmap car = picture(CAR), wreck = picture(WRECK);
    private final Paint hard = new Paint(); // no smoothing, even when it's turned
    private final float[][] smoke = new float[10][5]; // x, y, age, how long it lasts, and its shade
    private float road, speed, kick; // how far and how fast it goes by, and the car's lunge
    private float over = -1, spot, back = 1; // seconds since it was muted, where it was then, and driving up again after
    private float wait;
    private boolean burst;

    RaceScene(float dp, int high) {
        super(dp, high, 24, 1);
        every = 0; // as smooth as the TV can
        Pixels.pill(outline, W, H, 0, 1);
        Pixels.pill(rim, W, H, 1, 1);
        Pixels.pill(inside, W, H, 2, 1);
        for (float[] s : smoke) s[2] = 9;
    }

    private static Bitmap picture(String[] rows) {
        Bitmap b = Bitmap.createBitmap(9, 12, Bitmap.Config.ARGB_8888);
        for (int j = 0; j < 12; j++) {
            for (int i = 0; i < 9; i++) {
                switch (rows[j].charAt(i)) {
                    case 'b': b.setPixel(i, j, 0xFF19B5C9); break;
                    case 'd': b.setPixel(i, j, 0xFF14525E); break;
                    case 'l': b.setPixel(i, j, 0xFF8FF0F5); break;
                    case 'k': b.setPixel(i, j, 0xFF11131C); break;
                    case 'w': b.setPixel(i, j, 0xFFFFF3D6); break;
                    default:
                }
            }
        }
        return b;
    }

    /** For the settings: the car from the side of the road, driving right. */
    static void picture(Canvas c, int w, int h) {
        Paint p = new Paint();
        float unit = h / 17f, wide = w / unit;
        c.save();
        c.scale(unit, unit);
        p.setColor(GRASS);
        c.drawRect(0, 0, wide, 17, p);
        p.setColor(TAR);
        c.drawRect(0, 2, wide, 15, p);
        for (float x = 0; x < wide; x += 4) {
            p.setColor(x % 8 == 0 ? ORANGE : 0xFFF6F1E2);
            c.drawRect(x, 1, x + 4, 2, p);
            c.drawRect(x, 15, x + 4, 16, p);
        }
        p.setColor(PAINT);
        for (float x = 1; x < wide; x += 10) c.drawRect(x, 8, x + 5, 9, p);
        float x = Math.round(wide / 2);
        p.setColor(YELLOW);
        c.drawRect(x - 9, 7, x - 6, 8, p);
        c.drawRect(x - 9, 9, x - 6, 10, p);
        c.rotate(90, x, 8.5f);
        c.drawBitmap(picture(CAR), x - 4.5f, 2.5f, null);
        c.restore();
    }

    @Override void react(boolean louder, float to) {
        super.react(louder, to);
        kick = louder ? 1 : -1; // so even one press of a button shows
    }

    @Override float step(float shown, float target, float time) {
        if (muted) return shown; // it crashes from where it was
        float left = target - shown, by = (0.4f + 14 * Math.abs(left)) * time;
        return Math.abs(left) <= by ? target : shown + Math.signum(left) * by;
    }

    @Override void start(float level) { spot = muted ? 0.45f : level; } // there's no telling where it was

    @Override void sketch(Canvas c, float level, float dt) {
        float bottom = H - foot / PillView.WIDTH_DP * W - HALF - 1;
        float top = Math.min(bottom, clear / PillView.WIDTH_DP * W + HALF + 1);
        if (!muted) {
            if (over >= 0) { // it's towed away, and a new one drives up
                over = -1;
                back = 0;
                for (float[] s : smoke) s[2] = 9;
            }
            back = Math.min(1, back + dt / 0.35f);
            spot = level;
        } else {
            if (over < 0) burst = false;
            over = over < 0 ? 0 : over + dt;
        }
        kick *= fade(6, dt);
        float fast = muted ? 0 : goal <= 0 ? 0 : 14 + 60 * level + 45 * up;
        speed += (fast - speed) * (1 - fade(muted ? 3.5f : 9, dt));
        road = (road + speed * dt) % 1200; // every stripe fits into that

        c.drawPath(outline, fill(BLACK));
        c.drawPath(rim, fill(CREAM));
        c.save();
        c.clipPath(inside);
        road(c);
        if (muted) crash(c, mix(bottom, top, spot), bottom, dt);
        else drive(c, mix(bottom, top, level) + (bottom + 14 - mix(bottom, top, level)) * (1 - back) * (1 - back), top, bottom);
        c.restore();
    }

    private void road(Canvas c) {
        float off = (float) Math.floor(road);
        c.drawRect(0, 0, W, H, fill(GRASS));
        c.drawRect(5, 0, 19, H, fill(TAR));
        c.drawRect(5, 0, 6, H, fill(0xFFF6F1E2));
        c.drawRect(18, 0, 19, H, fill(0xFFF6F1E2));
        for (float y = off % 12 - 12; y < H; y += 12) {
            c.drawRect(5, y, 6, y + 6, fill(ORANGE));
            c.drawRect(18, y, 19, y + 6, fill(ORANGE));
        }
        for (float y = off % 24 - 24; y < H; y += 24) {
            c.drawRect(3, y, 4, y + 2, fill(BLADE));
            c.drawRect(20, y + 11, 21, y + 13, fill(BLADE));
        }
        float from = clear / PillView.WIDTH_DP * W; // not under the number
        for (float y = off % 12 - 12; y < H; y += 12) if (y >= from) c.drawRect(11, y, 13, y + 6, fill(PAINT));
    }

    private void drive(Canvas c, float y, float top, float bottom) {
        y = Math.max(top - 1, y - 5 * kick);
        if (back >= 1) y = Math.min(bottom, y);
        if (goal > 0 && (int) (clock * 18) % 2 == 0) { // the exhaust
            float long_ = up > 0.35f ? 4 : 1;
            c.drawRect(10, y + HALF, 11, y + HALF + long_, fill(up > 0.35f ? ORANGE : YELLOW));
            c.drawRect(13, y + HALF, 14, y + HALF + long_, fill(up > 0.35f ? ORANGE : YELLOW));
        }
        put(c, car, W / 2, y, 0);
    }

    /** It spins down the road, hits the bottom, and stays there as a smoking wreck. */
    private void crash(Canvas c, float from, float bottom, float dt) {
        float part = Math.min(1, over / SPIN);
        float x = W / 2 + 4 * sin(part * Math.PI * 3) * (1 - part * 0.6f), y = mix(from, bottom, part * part);
        if (part < 1) {
            puffs(x, y, 0.05f, 0.4f, dt);
            smoke(c, dt);
            put(c, car, x, y, 30 * Math.round(part * (2 - part) * 540 / 30)); // in steps, as games did it then
            return;
        }
        float since = over - SPIN;
        if (!burst) {
            burst = true;
            speed = 0;
        }
        float jolt = since < 0.3f ? (int) (since * 30) % 2 == 0 ? 1 : -1 : 0;
        put(c, wreck, W / 2 + jolt, bottom, 120);
        if (since < 0.4f) { // bits fly off
            for (int i = 0; i < 12; i++) {
                double way = Math.PI * i / 6 + 0.2;
                float far = 3 + since * (22 + i % 3 * 9);
                float px = (float) Math.floor(W / 2 + far * Math.sin(way)), py = (float) Math.floor(bottom + far * Math.cos(way));
                c.drawRect(px, py, px + 2, py + 2, fill(i % 3 == 0 ? 0xFFFFF3D6 : i % 3 == 1 ? YELLOW : ORANGE));
            }
        }
        for (int i = 0; i < 3; i++) { // small flames
            float high = 1 + (int) (3 * noise(clock * 2.5f + i * 0.31f, 0.4f));
            c.drawRect(W / 2 - 2 + 2 * i, bottom - 1 - high, W / 2 - 1 + 2 * i, bottom, fill(i == 1 ? YELLOW : ORANGE));
        }
        puffs(W / 2, bottom - 3, 0.2f, 1.5f, dt);
        smoke(c, dt);
    }

    private void puffs(float x, float y, float often, float last, float dt) {
        if ((wait -= dt) > 0) return;
        wait = often;
        for (float[] s : smoke) {
            if (s[2] < s[3]) continue;
            s[0] = x + between(-2, 1);
            s[1] = y;
            s[2] = 0;
            s[3] = last;
            s[4] = random.nextInt(3);
            return;
        }
    }

    private void smoke(Canvas c, float dt) {
        for (float[] s : smoke) {
            if (s[2] >= s[3]) continue;
            s[2] += dt;
            s[1] -= 13 * dt;
            float size = 1 + (int) (3 * Math.min(0.99f, s[2] / s[3])), x = (float) Math.floor(s[0]), y = (float) Math.floor(s[1]);
            c.drawRect(x, y, x + size, y + size, fill(alpha(0.85f - 0.6f * s[2] / s[3], s[4] == 0 ? 0xFF8A8F9C : s[4] == 1 ? 0xFFB4B8C2 : 0xFF6D7280)));
        }
    }

    private void put(Canvas c, Bitmap b, float x, float y, float turned) {
        c.save();
        c.translate(Math.round(x * 4) / 4f, Math.round(y * 4) / 4f); // on the TV's pixels
        c.rotate(turned);
        box.set(-4.5f, -HALF, 4.5f, HALF);
        c.drawBitmap(b, null, box, hard);
        c.restore();
    }
}
