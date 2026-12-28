package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Fish in water as high as the volume. More of them come out as it rises, and when it's muted they're left on the sand. */
final class AquariumScene extends Sketch {
    private static final int PW = 55, STRIPS = 16;
    private static final float PI = (float) Math.PI;
    /** The top of the sand in the picture, every 5 units, in a scene of 400. */
    private static final float[] SAND = {380.79f, 381.52f, 381.78f, 381.53f, 380.97f, 380.43f, 379.79f, 378.58f, 377.34f, 376.58f, 375.71f,
            374.82f, 374.13f, 373.53f, 373.31f, 373.17f, 373.03f, 373.12f, 373.83f, 374.99f, 376.17f, 377.38f, 378.67f};
    private static final float[][] WEEDS = {{8, 120}, {13, 165}, {19, 95}, {24, 70}, {86, 80}, {91, 140}, {97, 175}, {102, 105}, {58, 34}}; // where, how tall
    private static volatile Bitmap[] kinds; // the last ones loaded
    private static Bitmap sand;
    private final int PH = Math.round(H / 2);
    private final int[] pixels = new int[PW * PH];
    private final Bitmap water = Bitmap.createBitmap(PW, PH, Bitmap.Config.ARGB_8888);
    private final float[] mesh = new float[(STRIPS + 1) * 4];
    private final List<Fish> fish = new ArrayList<>();
    private final List<float[]> bubbles = new ArrayList<>(); // x, y, speed, size
    private final List<float[]> drops = new ArrayList<>(); // x, y, across, down, age

    private final class Fish {
        final int kind;
        final float size, depth, speed = between(9, 17), phase = between(0, 6);
        float x = between(25, 85), y, facing, turning, there, angle, spin, falling, sliding, wait, flips;
        boolean dry;

        Fish(int kind, float size, float depth, int side) {
            this.kind = kind;
            this.size = size;
            this.depth = depth;
            facing = turning = side;
        }
    }

    AquariumScene(Context context, float dp, int high) {
        super(dp, high, 110);
        if (kinds == null) {
            Bitmap all = load(context, R.drawable.fish);
            sand = load(context, R.drawable.sand);
            kinds = new Bitmap[] {Bitmap.createBitmap(all, 0, 0, 132, 96), Bitmap.createBitmap(all, 0, 96, 132, 96), Bitmap.createBitmap(all, 0, 192, 132, 96)};
        }
        float[][] each = {{0, 0.4f, 0.2f}, {2, 0.36f, 0.62f}, {1, 0.46f, 0.42f}, {0, 0.31f, 0.85f}, {1, 0.33f, 0.1f}, {2, 0.42f, 0.76f}};
        for (int i = 0; i < each.length; i++) fish.add(new Fish((int) each[i][0], each[i][1], each[i][2], i % 2 == 0 ? -1 : 1));
    }

    private float sand(float x) {
        float at = limit(x / 5, 0, SAND.length - 1.001f);
        int i = (int) at;
        return mix(SAND[i], SAND[i + 1], at - i) + H - 400;
    }

    private float swims(Fish f, float top) {
        float floor = sand(f.x) - 10 * f.size;
        return top + 16 * f.size + 14 + (floor - top - 46 * f.size - 14) * f.depth + 5 * sin(clock * 0.7f + f.phase);
    }

    @Override void start(float level) {
        for (int i = 0; i < fish.size(); i++) {
            Fish f = fish.get(i);
            f.there = i < 2 + level * 4.6f ? 1 : 0;
            f.y = Math.min(sand(f.x) - 10 * f.size, swims(f, H * (1 - level)));
        }
    }

    @Override void sketch(Canvas c, float level, float dt) {
        float top = H * (1 - level);
        drawWater(top);
        box.set(0, 0, W, H);
        c.drawBitmap(water, null, box, fill(0xFFFFFFFF));
        box.set(0, H - 60, W, H);
        c.drawBitmap(sand, null, box, fill(0xFFFFFFFF));
        if (level > 0.05f) ripples(c);
        weeds(c, top);
        for (int i = 0; i < fish.size(); i++) fish(c, fish.get(i), i, level, top, dt);
        if (level > 0.05f && random.nextFloat() < dt * 5) bubbles.add(new float[] {between(68, 72), sand(70), between(48, 80), between(0.9f, 2.4f)});
        Paint p = line(0x80E1F8FF, 0.8f);
        for (Iterator<float[]> i = bubbles.iterator(); i.hasNext(); ) {
            float[] b = i.next();
            b[1] -= b[2] * dt;
            if (b[1] < top + 2) i.remove();
            else c.drawCircle(b[0] + 2.5f * sin(b[1] * 0.07f + b[3] * 4), b[1], b[3], p);
        }
        p = fill(0xD9FFFFFF);
        for (float[] b : bubbles) {
            float x = b[0] + 2.5f * sin(b[1] * 0.07f + b[3] * 4) - b[3] * 0.5f, y = b[1] - b[3] * 0.6f;
            c.drawRect(x, y, x + 0.9f, y + 0.9f, p);
        }
        for (Iterator<float[]> i = drops.iterator(); i.hasNext(); ) {
            float[] d = i.next();
            d[4] += dt;
            d[3] += 420 * dt;
            d[0] += d[2] * dt;
            d[1] += d[3] * dt;
            if (d[4] > 0.5f) i.remove();
            else c.drawCircle(d[0], d[1], 1.1f, fill(alpha(1 - d[4] / 0.5f, 0xD2EBF5)));
        }
        if (level > 0.004f) {
            path.reset();
            for (int x = 0; x <= W; x += 2) {
                float v = top + 3.6f * (noise(x / 160f + clock * 0.1f, clock * 0.07f) - 0.5f) + 1.1f * sin(x * 0.08f + clock * 2);
                if (x == 0) path.moveTo(x, v);
                else path.lineTo(x, v);
            }
            c.drawPath(path, line(0x29C8F0FA, 7));
            c.drawPath(path, line(0xBFEBFCFF, 1.3f));
        }
        glass(c);
    }

    private void drawWater(float top) {
        float t = clock;
        for (int j = 0, at = 0; j < PH; j++) {
            float y = j * 2;
            if (y < top) { // the empty tank
                for (int i = 0; i < PW; i++, at++) {
                    float k = 0.55f + 0.4f * (1 - Math.abs(i / (float) PW - 0.35f));
                    pixels[at] = rgb(30 * k, 35 * k, 41 * k);
                }
                continue;
            }
            float deep = (y - top) / 330, dim = (float) Math.exp(-deep * 1.25f), reach = (float) Math.exp(-deep * 1.7f), skin = (float) Math.exp(-(y - top) / 7) * 0.22f;
            for (int i = 0; i < PW; i++, at++) {
                float ray = smooth(0.42f, 0.75f, noise((i * 2 + (y - top) * 0.16f) / 260 + t * 0.008f, t * 0.02f)) * reach * 0.6f;
                float l = dim * (1 + 0.3f * (noise(i / 140f + t * 0.015f, j / 140f - t * 0.01f) - 0.5f)) + 0.5f * ray;
                pixels[at] = rgb(8 + 64 * l * l + 90 * ray * l + 120 * skin, 38 + 142 * l + 50 * ray + 100 * skin, 66 + 140 * l + 34 * ray + 90 * skin);
            }
        }
        water.setPixels(pixels, 0, PW, 0, 0, PW, PH);
    }

    /** Light on the sand, from the waves. */
    private void ripples(Canvas c) {
        c.save();
        path.reset();
        path.moveTo(0, H);
        for (int x = 0; x <= W; x += 5) path.lineTo(x, sand(x));
        path.lineTo(W, H);
        c.clipPath(path);
        for (int x = 0; x < W; x += 3) {
            for (float y = H - 31; y < H; y += 3) {
                float a = Math.abs(noise(x / 120f + clock * 0.03f, y / 60f + clock * 0.02f) - 0.5f);
                float b = Math.abs(noise(x / 110f - clock * 0.025f, y / 55f + 0.4f) - 0.5f), q = (float) Math.exp(-(a + b) * 24);
                if (q > 0.12f) c.drawRect(x, y, x + 3, y + 3, light(fill(alpha(q * 0.4f, 0xFFF5D2))));
            }
        }
        c.restore();
    }

    private void weeds(Canvas c, float top) {
        for (int i = 0; i < WEEDS.length; i++) {
            float x = WEEDS[i][0], from = sand(x), wet = clamp((from - top) / 40), lies = 1 - wet;
            float up = Math.min(WEEDS[i][1], Math.max(6, (from - top) * 0.96f)), px = x, py = from + 4;
            for (int k = 1; k <= 14; k++) {
                float f = k / 14f, nx = x + (i % 2 == 1 ? 1 : -1) * (10 * f * f + lies * 42 * f) + f * 8 * sin(clock * 0.9f + i * 1.7f + f * 3.2f) * wet;
                float ny = from + 4 - up * f * (1 - 0.93f * lies), s = (0.5f + 0.5f * f) * (i % 3 == 1 ? 0.8f : 1);
                Paint p = line(rgb(38 * s + 22 * f, 104 * s + 30 * f, 48 * s), (5.4f - 4.4f * f * f) * (i == 8 ? 0.8f : 1));
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(px, py, nx, ny, p);
                p.setColor(alpha(0.2f * f, 0xBEE682));
                p.setStrokeWidth(0.9f);
                c.drawLine(px - 1, py, nx - 1, ny, p);
                px = nx;
                py = ny;
            }
        }
    }

    private void fish(Canvas c, Fish f, int i, float level, float top, float dt) {
        boolean on = i < 2 + level * 4.6f || (muted || f.dry) && i < 3;
        f.there += ((on ? 1 : 0) - f.there) * (1 - fade(2.5f, dt));
        if (f.there < 0.03f) return;
        float floor = sand(f.x) - 10 * f.size;
        if (floor - top < 30 * f.size + 6) flop(f, i, floor, dt);
        else {
            f.dry = false;
            f.sliding = f.falling = 0;
            f.angle -= f.angle * (1 - fade(5, dt));
            f.y += (swims(f, top) - f.y) * (1 - fade(1.8f, dt));
            f.x += f.turning * f.speed * (1 + 1.5f * up) * dt;
            if (f.x > W - 22) f.facing = -1;
            if (f.x < 22) f.facing = 1;
            f.turning += (f.facing - f.turning) * (1 - fade(3.2f, dt));
        }
        boolean active = f.falling != 0 || f.flips > 0;
        float beat = f.dry ? active ? 26 : 3 : 6 + f.speed * 0.24f, amount = f.dry ? active ? 1.1f : 0.22f : 0.62f;
        float side = Math.abs(f.turning) < 0.16f ? f.turning < 0 ? -0.16f : 0.16f : f.turning, k = f.size * f.there;
        c.save();
        c.translate(f.x, f.y);
        c.rotate((float) Math.toDegrees(f.dry ? f.angle : 0.06f * sin(clock * 0.8f + f.phase) * f.turning));
        c.scale(-side * k, k);
        if (f.dry && f.falling == 0) c.drawOval(-48, 13, 48, 27, fill(0x47281A0A));
        float x = -60, step = 132f / STRIPS; // its tail swings toward you and away, so the back half gets shorter
        for (int s = 0; s <= STRIPS; s++) {
            float at = s / (float) STRIPS, y = -48 + (f.dry ? 16 * at * at * sin(clock * beat + f.phase) * amount : 0);
            mesh[2 * s] = mesh[2 * (s + STRIPS + 1)] = x;
            mesh[2 * s + 1] = y;
            mesh[2 * (s + STRIPS + 1) + 1] = y + 96;
            x += step * Math.cos(amount * at * at * 1.5f * sin(clock * beat - at * 4.4f + f.phase));
        }
        c.drawBitmapMesh(kinds[f.kind], STRIPS, 1, mesh, 0, null, 0, fill(0xFFFFFFFF));
        c.restore();
    }

    /** Out of the water: it drops to the sand and jumps about now and then. */
    private void flop(Fish f, int i, float floor, float dt) {
        if (!f.dry) {
            f.dry = true;
            f.wait = between(0.1f, 0.8f);
            f.spin = between(-2, 2);
        }
        f.falling += 640 * dt;
        f.y += f.falling * dt;
        f.x += f.sliding * dt;
        f.angle += f.spin * dt;
        f.wait -= dt;
        if (f.y > floor) {
            f.y = floor;
            f.falling *= -0.22f;
            if (Math.abs(f.falling) < 25) f.falling = 0;
            f.sliding *= fade(9, dt);
            float flat = Math.round(f.angle / PI) * PI + 0.12f * (i % 2 == 1 ? 1 : -1);
            f.angle += (flat - f.angle) * (1 - fade(9, dt));
            f.spin *= fade(9, dt);
            f.flips = Math.max(0, f.flips - dt);
            if (f.wait < 0) {
                f.wait = between(0.22f, 1.25f);
                f.falling = -between(70, 190);
                f.sliding = between(-42, 42);
                f.spin = between(-9, 9);
                f.flips = 0.4f;
                for (int k = 0; k < 5; k++) drops.add(new float[] {f.x + between(-9, 9), floor + 4, between(-50, 50), -between(30, 110), 0});
            }
        }
        f.x = limit(f.x, 20, W - 20);
    }
}
