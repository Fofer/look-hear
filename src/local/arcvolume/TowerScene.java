package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import java.util.ArrayList;
import java.util.List;

/** A tower of wooden blocks as high as the volume. Muting pulls one out badly, and it all comes down. */
final class TowerScene extends Sketch {
    private static final float THICK = 16, PI = (float) Math.PI;
    private static Bitmap ends;
    private static volatile Bitmap sides; // the last one loaded, as other threads may draw this too
    private final float FLOOR = H - 12;
    private final int LAYERS = (int) (FLOOR / THICK);
    private final Bitmap wall;
    private final List<Block> blocks = new ArrayList<>(), loose = new ArrayList<>();
    private final Rect from = new Rect();
    private boolean falling;
    private float fell, tilt, tilting, letGo; // seconds, radians, and the layer down to which they've come loose
    private boolean letting;
    private int layers, pulled; // when it was muted

    private static final class Block {
        int layer, place, picture;
        boolean side, gap; // seen from its long side, or pulled out earlier
        float wide, middle, there;
        boolean standing, free;
        float x, y, angle, vx, vy, spin;
    }

    TowerScene(Context context, float dp, int high) {
        super(dp, high, 110);
        if (sides == null) {
            ends = load(context, R.drawable.wood_ends);
            sides = load(context, R.drawable.wood);
        }
        int[] p = new int[55 * 100];
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 55; x++) {
                float far = (float) Math.hypot((x * 2 - 42) / 110f, (y * 4 - 120) / 330f), l = (1.1f - 0.55f * far) * (1 + 0.05f * (noise(x / 35f, y / 35f) - 0.5f));
                p[y * 55 + x] = rgb(74 * l, 70 * l, 68 * l);
            }
        }
        wall = Bitmap.createBitmap(p, 55, 100, Bitmap.Config.ARGB_8888);
        for (int l = 0; l < LAYERS; l++) {
            boolean side = l % 2 == 1;
            for (int i = 0; i < (side ? 1 : 3); i++) {
                Block b = new Block();
                b.layer = l;
                b.place = i;
                b.side = side;
                b.wide = side ? 82 : 26.6f;
                b.middle = side ? between(-1.5f, 1.5f) : (i - 1) * 27.6f + between(-0.7f, 0.7f);
                b.picture = random.nextInt(side ? 8 : 12);
                b.gap = !side && l > 2 && l < 20 && (l * 5 + i * 7) % 13 == 3;
                blocks.add(b);
            }
        }
    }

    @Override void start(float level) {
        for (Block b : blocks) b.there = b.layer < level * LAYERS - 0.4f ? 1 : 0;
    }

    private void block(Canvas c, Block b, float x, float y, float angle, float seen) {
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.toDegrees(angle));
        box.set(-b.wide / 2, -THICK / 2, b.wide / 2, THICK / 2);
        if (b.side) from.set(0, b.picture * 32, 164, b.picture * 32 + 32);
        else from.set(b.picture % 4 * 53, b.picture / 4 * 32, b.picture % 4 * 53 + 53, b.picture / 4 * 32 + 32);
        c.drawBitmap(b.side ? sides : ends, from, box, fill(alpha(seen, 0xFFFFFF)));
        c.restore();
    }

    @Override void sketch(Canvas c, float level, float dt) {
        box.set(0, 0, W, H);
        c.drawBitmap(wall, null, box, fill(0xFFFFFFFF));
        c.drawRect(0, FLOOR - 3, W, H, downward(FLOOR - 4, H, new int[] {0xFF7A5232, 0xFF3D2615}, null));
        if (muted && !falling) topple();
        if (!muted && falling) {
            falling = false;
            loose.clear();
            for (Block b : blocks) b.there = 0;
        }
        if (falling) fall(c, dt);
        else stand(c, level, dt);
        c.drawRect(0, 0, W, H, sideways(0, W, new int[] {0x4D140A04, 0x12FFEBC8, 0x6B140A04}, new float[] {0, 0.35f, 1}));
    }

    private void stand(Canvas c, float level, float dt) {
        float n = level * LAYERS, sway = level * level * (0.007f + 0.03f * (up + down)) * sin(clock * 2.1f);
        for (Block b : blocks) {
            boolean on = b.layer < n - 0.4f;
            b.there += ((on ? 1 : 0) - b.there) * (1 - fade(on ? 7 : 5, dt));
            if (b.there < 0.04f || b.gap && b.layer < n - 3) continue;
            float away = 1 - b.there, up = (b.layer + 0.5f) * THICK + (on ? away * 70 : 0), a = sway * b.layer / LAYERS * 1.4f;
            block(c, b, 55 + b.middle + (on ? 0 : away * 95 * (b.layer % 3 != 0 ? 1 : -1)) + up * sin(a), FLOOR - up, a, Math.min(1, b.there * 1.5f));
        }
    }

    private void topple() {
        falling = true;
        letting = false;
        fell = tilt = tilting = 0;
        layers = 0;
        for (Block b : blocks) if (b.there > 0.5f) layers = Math.max(layers, b.layer + 1);
        pulled = Math.max(0, Math.min(layers - 3, Math.round(layers * 0.32f)));
        pulled -= pulled % 2;
        for (Block b : blocks) {
            b.free = false;
            b.standing = b.there > 0.5f && !(b.gap && b.layer < layers - 3);
        }
    }

    private void loosen(Block b, float x, float y, float angle, float vx, float vy, float spin) {
        b.free = true;
        b.x = x;
        b.y = y;
        b.angle = angle;
        b.vx = vx;
        b.vy = vy;
        b.spin = spin;
        loose.add(b);
    }

    private void fall(Canvas c, float dt) {
        fell += dt;
        if (fell > 0.6f && layers > pulled + 1) {
            tilting += 5 * sin(tilt + 0.05f) * (1 + 8 * tilt) * dt;
            tilt += tilting * dt;
        }
        float lean = tilt + (fell < 0.6f ? 0.009f * sin(fell * 13) * smooth(0.15f, 0.5f, fell) : 0);
        if (tilt > 0.2f) {
            if (!letting) letGo = layers - 1;
            letting = true;
            letGo -= dt * (letGo > pulled ? 24 : 9);
        }
        for (Block b : blocks) {
            if (!b.standing || b.free) continue;
            float x = 55 + b.middle, y = FLOOR - (b.layer + 0.5f) * THICK, a = 0;
            if (b.layer > pulled) { // it all tips over the edge of the ones that are left
                float up = (b.layer - pulled - 0.5f) * THICK, off = b.middle - 14;
                a = lean * (1 + 0.028f * (b.layer - pulled));
                float cos = (float) Math.cos(a), sin = sin(a);
                x = 69 + off * cos + up * sin;
                y = FLOOR - (pulled + 1) * THICK + off * sin - up * cos;
            }
            if (b.layer == pulled && b.place == 2) {
                float out = smooth(0, 0.4f, fell);
                x += 30 * out;
                if (out >= 1) {
                    loosen(b, x, y, 0, 34, 0, 1.6f);
                    continue;
                }
            }
            if (letting && b.layer > letGo && b.layer != 0 && !(b.layer == 1 && layers > 4)) {
                float up = Math.max(0, b.layer - pulled) * THICK;
                boolean above = b.layer > pulled;
                loosen(b, x, y, a, above ? tilting * up * (float) Math.cos(a) + between(-8, 8) : between(14, 58),
                        above ? tilting * up * sin(a) : -between(0, 30), (above ? tilting : 0) + between(-0.6f, 2.4f));
                continue;
            }
            block(c, b, x, y, a, 1);
        }
        for (Block b : loose) {
            b.vy += 760 * dt;
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            b.angle += b.spin * dt;
            float half = Math.abs(sin(b.angle)) * b.wide / 2 + Math.abs((float) Math.cos(b.angle)) * THICK / 2;
            if (b.y + half > FLOOR) {
                b.y = FLOOR - half;
                if (b.vy > 0) {
                    float hit = Math.min(1, b.vy / 60);
                    b.vy *= -0.26f;
                    b.vx *= 0.72f;
                    b.spin = b.spin * 0.5f + between(-1, 1) * hit;
                }
                if (Math.abs(b.vy) < 26) {
                    b.vy = 0;
                    b.angle += (Math.round(b.angle / PI) * PI - b.angle) * (1 - fade(12, dt));
                    b.spin *= fade(10, dt);
                    b.vx *= fade(5, dt);
                }
            }
            if (b.x > -60 && b.x < W + 60) block(c, b, b.x, b.y, b.angle, 1);
        }
    }
}
