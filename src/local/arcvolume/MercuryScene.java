package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.util.ArrayList;
import java.util.List;

/** Liquid metal. It has no color of its own, so what shows is a room with a window, bent by its surface. */
final class MercuryScene extends Scene {
    private static final int W = 2 * PillView.WIDTH_DP, ROOM = 256;
    private static volatile float[] room;
    private final int H = 2 * high;
    private final int[] pixels = new int[W * H];
    private final Bitmap picture = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final float[] rowAcross = new float[H], rowDown = new float[H], columnDown = new float[W], edge = new float[W];
    private final List<float[]> beads = new ArrayList<>(); // x, y, size, wait, speed
    private final float[] skin = new float[W * H], dents = new float[W * H]; // what keeps it from being a perfect mirror
    private final float[] stuck = new float[W]; // how far its edge has crept up the glass, unevenly
    private final List<float[]> crumbs = new ArrayList<>(); // tiny drops that stay on the glass: x, y, size
    private float speed, stirred = 0.1f, last, tilt, tilting;

    MercuryScene(float dp, int high) {
        super(dp, high);
        if (room == null) room = furnish();
        float a = random.nextFloat(), b = random.nextFloat();
        for (int y = 0, at = 0; y < H; y++) {
            for (int x = 0; x < W; x++, at++) {
                float u = x / (float) W, v = y / (float) W;
                // Faint patches of dull film, and a little dust.
                skin[at] = 0.38f * clamp((noise(u * 0.16f + a, v * 0.13f + b) - 0.5f) * 3);
                if (random.nextInt(1500) == 0) skin[at] = -between(0.2f, 0.6f);
                // It's a liquid, so it only bends in long smooth curves.
                dents[at] = 0.5f * sin(u * 3.4f + v * 1.3f + 9 * a) * sin(v * 2.1f - u * 1.1f + 9 * b) + 0.22f * sin(v * 4.6f + u * 2.3f + 7 * a + 5 * b);
            }
        }
        for (int x = 0; x < W; x++) {
            stuck[x] = 1.9f * sin(x * 0.05f + 9 * a) + 0.8f * sin(x * 0.13f + 9 * b);
        }
        for (int i = 0; i < 9; i++) {
            float size = between(0.25f, 0.6f) + 0.7f * (float) Math.pow(random.nextFloat(), 4);
            crumbs.add(new float[] {between(0.06f, 0.94f) * w, between(0.12f, 0.9f) * h, size * dp});
        }
    }

    /** The room it reflects, squashed flat: brightness from 0 to 1. */
    private static float[] furnish() {
        float[] a = new float[ROOM * ROOM];
        for (int y = 0; y < ROOM; y++) {
            for (int x = 0; x < ROOM; x++) {
                float u = x / (float) ROOM, v = y / (float) ROOM;
                // A bright, plain room, so it looks like polished metal. Dark shapes, bent by the surface, looked like something inside it.
                float b = v < 0.12f ? 0.92f : v < 0.6f ? 0.78f - 0.22f * v : 0.52f + 0.12f * (v - 0.6f); // ceiling, wall, floor
                if (v > 0.6f && v < 0.62f) b = 0.8f; // skirting
                boolean window = u > 0.13f && u < 0.35f && v > 0.14f && v < 0.52f;
                if (window) {
                    boolean bar = Math.abs(u - 0.245f) < 0.007f || Math.abs(v - 0.31f) < 0.009f;
                    b = bar ? 0.62f : 0.99f - 0.2f * (v - 0.14f);
                }
                if (u > 0.1f && u < 0.4f && v > 0.7f && v < 0.93f) b = 0.74f; // its light on the floor
                if (u > 0.68f && u < 0.72f && v > 0.18f && v < 0.6f) b = 0.9f; // a door left open
                if (u > 0.84f && u < 0.89f && v > 0.22f && v < 0.44f) b = 0.98f; // a lamp
                b -= 0.12f * (float) Math.exp(-Math.pow((u - 0.55f) / 0.18f, 2)) * (v > 0.2f ? 1 : 0); // a soft shade in the middle, for depth
                a[y * ROOM + x] = b;
            }
        }
        for (int pass = 0; pass < 2; pass++) { // soften the edges
            float[] to = new float[a.length];
            for (int y = 0; y < ROOM; y++) {
                for (int x = 0; x < ROOM; x++) {
                    float sum = 0;
                    for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) sum += a[in(y + j) * ROOM + in(x + i)];
                    to[y * ROOM + x] = sum / 25;
                }
            }
            a = to;
        }
        return a;
    }

    private static int in(int i) { return Math.max(0, Math.min(ROOM - 1, i)); }

    @Override void react(boolean louder, float to) {
        if (louder) return; // nothing moves until what's poured lands
        stirred = Math.min(1, stirred + 0.35f);
        slosh();
        for (int i = 2 + random.nextInt(3); i > 0 && beads.size() < 9; i--) { // left behind on the glass
            beads.add(new float[] {between(0.12f, 0.88f) * w, last + between(1, 7) * dp, between(0.8f, 2.3f) * dp, between(0.1f, 0.9f), 0});
        }
    }

    @Override void land() {
        stirred = Math.min(1, stirred + 0.6f);
        slosh();
    }

    private void slosh() {
        if (Math.abs(tilting) < 60) tilting += (random.nextBoolean() ? 1 : -1) * between(35, 95);
    }

    /** Heavy and quick, so it overshoots. */
    @Override float step(float shown, float target, float time) {
        for (int i = 0; i < 4; i++) {
            speed += (-130 * (shown - target) - 8 * speed) * time / 4;
            shown += speed * time / 4;
        }
        stirred = Math.max(stirred, Math.min(1, Math.abs(speed) * 1.1f));
        if (shown <= 0 || shown >= 1) speed = 0;
        return Math.max(0, Math.min(1, shown));
    }

    @Override void paint(Canvas canvas, float level, float time, int color, boolean plain) {
        stirred = Math.max(0.1f, stirred * (float) Math.exp(-1.1f * time));
        last = h * (1 - level);
        tilting += (-150 * tilt - 3.4f * tilting) * time;
        tilt += tilting * time;
        float top = H * (1 - level), tall = H - top;
        if (tall > 1) {
            float bulge = Math.min(15, tall * 0.5f) * (1 + 0.5f * Math.max(-0.6f, Math.min(0.8f, speed))), shake = 0.055f * stirred;
            for (int x = 0; x < W; x++) {
                float a = (x + 0.5f) / W * 2 - 1;
                edge[x] = top + (stuck[x] + tilt * a) * Math.min(1, tall / 30) + bulge * (a < 0 ? 1.12f : 0.8f) * (float) Math.pow(Math.abs(a), a < 0 ? 2.6f : 3.4f) + stirred * 2.6f * Math.min(1, tall / 30)
                        * (sin(a * 3.1f + clock * 9) + 0.6f * sin(a * 5.3f - clock * 12));
                columnDown[x] = shake * (sin(a * 4 + clock * 5) + 0.7f * sin(a * 7.7f - clock * 6.4f));
            }
            for (int y = 0; y < H; y++) {
                rowAcross[y] = shake * (sin(y * 0.045f + clock * 4) + 0.7f * sin(y * 0.11f - clock * 6) + 0.4f * sin(y * 0.23f + clock * 9));
                rowDown[y] = shake * 0.6f * sin(y * 0.08f - clock * 5);
            }
            for (int y = 0, at = 0; y < H; y++) {
                float below = Math.max(0, y + 0.5f - (H - W / 2f)), half = (float) Math.sqrt(Math.max(1, W * W / 4f - below * below));
                float bottom = 1 - half / (W / 2f);
                for (int x = 0; x < W; x++, at++) {
                    float deep = y + 0.5f - edge[x];
                    if (deep < -0.5f) {
                        pixels[at] = 0;
                        continue;
                    }
                    float a = Math.max(-1, Math.min(1, (x + 0.5f - W / 2f) / half)), wide = Math.abs(a);
                    // The rounder it gets toward an edge, the more of the room is squeezed in there.
                    float curl = 1 / (1 + deep * deep * 0.012f);
                    float round = 0.5f * wide + 0.5f * wide * wide * wide * wide;
                    float bent = dents[at] * (1 + 1.2f * stirred);
                    float u = 0.5f + 0.5f * (a < 0 ? -round : round) * (1 - 0.35f * curl) + (rowAcross[y] + 0.2f * bent) * (1 - 0.8f * wide);
                    float v = 0.13f + deep / 190 * 0.75f - 0.3f * curl * (1 - 0.5f * wide) + 0.35f * bottom + columnDown[x] + rowDown[y] + 0.2f * bent;
                    float b = room[in((int) (v * ROOM)) * ROOM + in((int) (u * ROOM))];
                    if (deep < 3.5f) b += (0.97f - b) * (1 - Math.abs(deep - 1.7f) / 1.8f) * (0.35f + 0.6f * clamp(0.6f + 1.4f * dents[at])); // the sky along its top
                    b *= 1 - 0.55f * (float) Math.pow(wide, 10); // darker where it curves away at the sides
                    b = b * b * (3 - 2 * Math.min(1, b)) * 0.35f + b * 0.65f; // hard contrast, like a mirror
                    float s = skin[at];
                    b = s < 0 ? b * (1 + s) : b + (0.58f + 0.1f * (1 - wide) - b) * s; // film scatters light, dust blocks it
                    float g = Math.min(250, 255 * b + 8);
                    pixels[at] = Math.round(255 * clamp(deep + 0.5f)) << 24 | (int) (g * 0.96f) << 16 | (int) (g * 0.98f) << 8 | (int) g;
                }
            }
            picture.setPixels(pixels, 0, W, 0, 0, W, H);
            box.set(0, 0, w, h);
            paint.setColor(0xFF000000);
            canvas.drawBitmap(picture, null, box, paint);
        }
        for (float[] c : crumbs) {
            if (c[1] < last - 3 * dp) {
                drawBead(canvas, c[0], c[1], c[2], 0);
            } else if (c[1] > last + 14 * dp) { // swallowed, so another is left somewhere else
                c[0] = between(0.06f, 0.94f) * w;
                c[1] = between(0.05f, 0.95f) * h;
            }
        }
        for (int i = beads.size() - 1; i >= 0; i--) {
            float[] b = beads.get(i);
            b[3] -= time;
            if (b[3] < 0) b[4] += (b[3] < -0.35f ? 260 : 18) * dp * time; // clings, then lets go
            b[1] += b[4] * time;
            if (b[1] > last + 2 * dp || b[1] > h) {
                beads.remove(i);
                stirred = Math.min(1, stirred + 0.15f);
                continue;
            }
            drawBead(canvas, b[0], b[1], b[2], Math.min(0.5f, b[4] / (200 * dp)));
        }
    }

    private void drawBead(Canvas canvas, float x, float y, float r, float stretch) {
        if (r < 0.75f * dp) { // too small to see a room in
            paint.setColor(0xFF7D858D);
            canvas.drawCircle(x, y, r, paint);
            paint.setColor(0xFFE9EDF1);
            canvas.drawCircle(x - r * 0.25f, y - r * 0.3f, r * 0.45f, paint);
            return;
        }
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(1 - 0.4f * stretch, 1 + stretch);
        paint.setColor(0xFFB9C0C7);
        canvas.drawCircle(0, 0, r, paint);
        paint.setColor(0xFF4B5158);
        canvas.drawCircle(0, 0, r * 0.86f, paint);
        paint.setColor(0xFF1B1E22);
        canvas.drawCircle(r * 0.08f, r * 0.12f, r * 0.55f, paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawRect(-r * 0.5f, -r * 0.55f, -r * 0.12f, -r * 0.15f, paint);
        canvas.restore();
    }
}
