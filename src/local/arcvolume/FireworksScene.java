package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Fireworks over a city, bursting as high as the volume. */
final class FireworksScene extends Sketch {
    private static final PorterDuffXfermode ERASE = new PorterDuffXfermode(PorterDuff.Mode.DST_OUT);
    private static final int[][] KINDS = {{0xFFB046, 0xFFE2A0}, {0xFF4640, 0xFFBE96}, {0x5AAAFF, 0xDCF0FF}, {0x78F08C, 0xECFFDC},
            {0xCE6EFF, 0xFADCFF}, {0xFFD678, 0xFFFAE2}};
    private final Bitmap trails = Bitmap.createBitmap(across, tall, Bitmap.Config.ARGB_8888);
    private final Canvas onTrails = canvasOn(trails);
    private final Bitmap blurred = Bitmap.createBitmap(Math.max(1, across / 5), Math.max(1, tall / 5), Bitmap.Config.ARGB_8888);
    private final Canvas onBlurred = canvasOn(blurred);
    private final List<float[]> rockets = new ArrayList<>(), flashes = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final float[][] stars = new float[44][];
    private final List<float[]> houses = new ArrayList<>(), windows = new ArrayList<>();
    private float due, fading, lit;
    private int spot = -1;

    private static final class Spark {
        float x, y, vx, vy, age, life;
        int color, hot;
        boolean willow, twinkles;
    }

    FireworksScene(float dp, int high) {
        super(dp, high, 110, 1);
        for (int i = 0; i < stars.length; i++) stars[i] = new float[] {between(0, W), between(0, H * 0.9f), between(0.6f, 1.1f), between(0, 6)};
        for (int i = 0; i < 14; i++) {
            float x = i * 8.2f - 2, up = between(8, 30), wide = between(6, 11);
            houses.add(new float[] {x, H - up, x + wide - 1, H});
            for (float y = H - up + 3; y < H; y += 4) {
                for (float a = x + 1.4f; a < x + wide - 2; a += 2.6f) if (random.nextInt(5) < 2) windows.add(new float[] {a, y});
            }
        }
    }

    @Override void sketch(Canvas c, float level, float dt) {
        c.drawRect(0, 0, W, H, downward(0, H, new int[] {0xFF03040D, 0xFF0B0F26, 0xFF1D1A33}, new float[] {0, 0.7f, 1}));
        for (float[] s : stars) c.drawRect(s[0], s[1], s[0] + s[2], s[1] + s[2], fill(alpha(0.25f + 0.2f * sin(clock * 1.7f + s[3]), 0xFFFFFF)));
        float top = H * (1 - level), size = 15 + 21 * clamp(level * 1.6f) * clamp((1 - level) * 3 + 0.75f);
        due -= dt;
        if (!muted && level > 0.02f && due < 0) {
            due = mix(0.17f, 0.07f, level);
            spot = (spot + 2) % 5; // spread out evenly
            float from = 55 + between(-12, 12);
            rockets.add(new float[] {from, 14 + spot * 20.5f + between(-5, 5), Math.min(H - 34, top + between(-2, 7)), 0, between(0.5f, 0.62f), from, H - 20});
        }
        fading += dt;
        if (fading > 0.06f) { // often enough, and in steps big enough to reach zero
            Paint p = fill(alpha(1 - fade(5.6f, fading), 0));
            p.setXfermode(ERASE);
            onTrails.drawRect(0, 0, W, H, p);
            fading = 0;
        }
        for (Iterator<float[]> i = rockets.iterator(); i.hasNext(); ) {
            float[] r = i.next();
            r[3] += dt / r[4];
            float f = 1 - (float) Math.pow(1 - Math.min(1, r[3]), 2.1), x = mix(r[0], r[1], f), y = mix(H - 20, r[2], f);
            onTrails.drawLine(r[5], r[6], x, y, light(line(alpha(0.55f * (1.15f - r[3]), 0xFFC46E), 1.1f)));
            r[5] = x;
            r[6] = y;
            if (r[3] < 1) continue;
            burst(r[1], r[2], size);
            i.remove();
        }
        sparks(dt);
        for (Iterator<float[]> i = flashes.iterator(); i.hasNext(); ) {
            float[] f = i.next();
            f[2] += dt;
            float o = (float) Math.exp(-f[2] * 7);
            glow(c, f[0], f[1], size * 2.2f, (int) f[3], 0.42f * o);
            if (o > 0.35f) glow(c, f[0], f[1], 6, 0xFFFFFF, o * 0.8f);
            glow(c, f[0] + f[2] * 4, f[1] + f[2] * 3, size * 1.3f, 0x787896, 0.07f * Math.max(0, 1 - f[2] / 2));
            lit = Math.max(lit, o);
            if (f[2] > 2) i.remove();
        }
        blurred.eraseColor(0);
        box.set(0, 0, W, H);
        onBlurred.drawBitmap(trails, null, box, fill(0xFFFFFFFF));
        c.drawBitmap(blurred, null, box, light(fill(0x80FFFFFF)));
        c.drawBitmap(trails, null, box, light(fill(0xFFFFFFFF)));
        lit *= fade(6, dt);
        for (float[] b : houses) c.drawRect(b[0], b[1], b[2], b[3], fill(rgb(8 + 26 * lit, 9 + 22 * lit, 18 + 26 * lit)));
        Paint p = fill(0x8CFFCE78);
        for (float[] b : windows) c.drawRect(b[0], b[1], b[0] + 1, b[1] + 1.4f, p);
    }

    private void burst(float x, float y, float size) {
        int[] kind = KINDS[random.nextInt(KINDS.length)], second = random.nextFloat() < 0.3f ? KINDS[random.nextInt(KINDS.length)] : kind;
        boolean willow = random.nextFloat() < 0.22f;
        float speed = size * between(2.5f, 3.2f);
        for (int i = 0, n = 46 + random.nextInt(20); i < n && sparks.size() < 700; i++) {
            float z = between(-1, 1), a = between(0, 6.283f), flat = (float) Math.sqrt(1 - z * z), v = speed * (i % 4 == 0 ? 0.55f : 1) * between(0.92f, 1.06f);
            Spark s = new Spark();
            s.x = x;
            s.y = y;
            s.vx = (float) Math.cos(a) * flat * v;
            s.vy = z * v;
            s.life = willow ? between(1, 1.7f) : between(0.65f, 1.15f);
            s.color = (i % 4 == 0 ? second : kind)[0];
            s.hot = (i % 4 == 0 ? second : kind)[1];
            s.willow = willow;
            s.twinkles = random.nextFloat() < 0.35f;
            sparks.add(s);
        }
        flashes.add(new float[] {x, y, 0, kind[0]});
    }

    private void sparks(float dt) {
        float slow = fade(3, dt), slower = fade(2.3f, dt);
        Paint p = light(line(0, 1));
        int kept = 0;
        for (int i = 0; i < sparks.size(); i++) {
            Spark s = sparks.get(i);
            s.age += dt;
            if (s.age > s.life) continue;
            sparks.set(kept++, s);
            float drag = s.willow ? slower : slow, x = s.x, y = s.y, left = 1 - s.age / s.life;
            s.vx *= drag;
            s.vy = s.vy * drag + (s.willow ? 34 : 20) * dt;
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            boolean fresh = s.age < 0.035f;
            p.setColor(alpha(left * (s.twinkles && left < 0.5f ? random.nextBoolean() ? 1.3f : 0.15f : 1), fresh ? 0xFFFFFF : left > 0.85f ? s.hot : s.color));
            p.setStrokeWidth(fresh ? 1.5f : 0.75f + 0.6f * left);
            onTrails.drawLine(x, y, s.x + 0.01f, s.y, p);
        }
        while (sparks.size() > kept) sparks.remove(sparks.size() - 1);
    }
}
