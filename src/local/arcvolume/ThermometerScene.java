package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** A thermometer on a window. What's outside goes from deep winter to scorching as it gets louder. */
final class ThermometerScene extends Sketch {
    private static final float X = 55, GLASS = 12.5f, BORE = 5.2f, BULB = 29;
    private final float bulbY = H - 58, zero = H - 94, full = 40;
    // The land outside, small and so out of focus: frozen, green, golden and scorched.
    private static final int PW = 55;
    private static final int[][] SKY = {{0xFF3E5C80, 0xFF9DB9CE}, {0xFF2C6BB0, 0xFF93C0DA}, {0xFFA84E22, 0xFFF2AE4C}, {0xFF4A0C06, 0xFFE8501A}};
    private static final int[] FAR = {0xFF7E9AB4, 0xFF557A94, 0xFF8E5A48, 0xFF5E1C10}, TREES = {0xFF3E5468, 0xFF2A5A2C, 0xFF6A4A1A, 0xFF220A06},
            LAND = {0xFFB4CADC, 0xFF5C9038, 0xFFB08430, 0xFF6A200E}, NEAR = {0xFF7F9DB8, 0xFF2F6424, 0xFF7A5218, 0xFF2C0C06};
    private final int PH = Math.round(H / 2);
    private final Bitmap[] lands = new Bitmap[SKY.length];
    private final Bitmap outside = Bitmap.createBitmap(PW, PH, Bitmap.Config.ARGB_8888);
    private final Canvas out = new Canvas(outside);
    private final float[][] flakes = new float[34][]; // x, y, size, speed
    private final Bitmap plate, frost, glass;
    private final Rect strip = new Rect();
    private final List<float[]> embers = new ArrayList<>(); // x, y, across, up, age, life
    private final float[][] drops = new float[11][]; // x, y, size, speed
    private float heat = -1, wet;

    ThermometerScene(float dp, int high) {
        super(dp, high, 110);
        lands();
        plate = plate();
        for (int i = 0; i < flakes.length; i++) flakes[i] = new float[] {between(0, W), between(0, H), between(0.9f, 3.4f), between(26, 40)};
        frost = frost();
        glass = Bitmap.createBitmap(across, tall, Bitmap.Config.ARGB_8888);
        glassOn(canvasOn(glass));
        for (int i = 0; i < drops.length; i++) drops[i] = new float[] {between(6, W - 6), between(0, H), between(1.2f, 2.6f), between(5, 26)};
    }

    private float height(float level) { return mix(zero, full, level); }

    /** The same hills in every season. */
    private void lands() {
        float a = random.nextFloat(), b = random.nextFloat();
        float[] far = new float[PW], trees = new float[PW], land = new float[PW];
        for (int x = 0; x < PW; x++) {
            float u = x / (float) PW;
            far[x] = PH * (0.40f + 0.2f * noise(u * 0.22f + a, b));
            trees[x] = PH * (0.63f - 0.06f * noise(u * 0.9f + b, a) - 0.05f * noise(u * 2.4f + a, a));
            land[x] = PH * (0.67f + 0.04f * noise(u * 0.15f + b, 0.7f));
        }
        for (int k = 0; k < lands.length; k++) {
            int[] pixels = new int[PW * PH];
            for (int y = 0, at = 0; y < PH; y++) {
                for (int x = 0; x < PW; x++, at++) {
                    float u = x / (float) PW, v = y / (float) PW;
                    float cloud = clamp((noise(u * 0.3f + a, v * 0.6f + b) - 0.45f) * 2.2f), rough = noise(u * 1.1f + b, v * 2.2f + a) - 0.5f;
                    int color = Tint.mix(SKY[k][0], SKY[k][1], clamp(y / (0.6f * PH)));
                    color = Tint.mix(color, k == 0 ? 0xFFC2D2E0 : k == 1 ? 0xFFF2F6FA : k == 2 ? 0xFFFFD08A : 0xFF1E0806, cloud * (k == 3 ? 0.6f : 0.42f));
                    float down = (y - far[x]) / PH;
                    int hill = Tint.mix(FAR[k], SKY[k][1], clamp(down * 2.6f)); // hazier lower down
                    if (k == 0) hill = Tint.mix(0xFFDCE8F2, hill, clamp(down * 11 + rough * 1.6f)); // snow on top
                    color = Tint.mix(color, hill, soft(y - far[x], 1.6f));
                    int wood = shaded(TREES[k], 1 + rough * 0.9f);
                    if (k == 0) wood = Tint.mix(wood, 0xFFD4E2EE, clamp(rough * 2.4f));
                    color = Tint.mix(color, wood, soft(y - trees[x], 1.8f));
                    float close = clamp((y - land[x]) / (PH - land[x]));
                    int ground = shaded(Tint.mix(LAND[k], NEAR[k], close), 1 + rough * 0.5f);
                    if (k == 3) { // cracked, and burning underneath
                        float crack = Math.abs(noise(u * 0.8f + a, v * 1.5f + b) - 0.5f);
                        ground = Tint.mix(ground, 0xFFFF7A1C, clamp(1 - crack * 17) * (0.35f + 0.65f * close));
                    }
                    pixels[at] = Tint.mix(color, ground, soft(y - land[x], 1.4f));
                }
            }
            lands[k] = Bitmap.createBitmap(pixels, PW, PH, Bitmap.Config.ARGB_8888);
        }
    }

    private static float soft(float past, float blur) { return smooth(-blur, blur, past); }

    private static int shaded(int color, float by) { return rgb(Color.red(color) * by, Color.green(color) * by, Color.blue(color) * by); }

    /** A clear, slightly smoky plate on the window, with the scale printed on it. */
    private Bitmap plate() {
        Bitmap b = Bitmap.createBitmap(across, tall, Bitmap.Config.ARGB_8888);
        Canvas c = canvasOn(b);
        c.drawRoundRect(11, 13, W - 11, zero + 11, 9, 9, fill(0x4A0A1018));
        c.drawRoundRect(11, 13, W - 11, zero + 11, 9, 9, line(0x38FFFFFF, 0.9f));
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextSize(10.5f);
        for (int pass = 0; pass < 2; pass++) { // its shadow, then the print
            c.save();
            if (pass == 0) c.translate(0.7f, 0.9f);
            int ink = pass == 0 ? 0xC0000000 : 0xFFF4F1E8;
            for (int i = 0; i <= 50; i++) {
                float y = height(i / 50f), wide = i % 10 == 0 ? 12 : i % 5 == 0 ? 8.5f : 5;
                c.drawLine(X - GLASS - 4 - wide, y, X - GLASS - 4, y, line(ink, i % 5 == 0 ? 1.3f : 0.75f));
                c.drawLine(X + GLASS + 4, y, X + GLASS + 4 + wide, y, line(ink, i % 5 == 0 ? 1.3f : 0.75f));
                if (i % 10 != 0) continue;
                text.setColor(ink);
                text.setTextAlign(Paint.Align.RIGHT);
                c.drawText(String.valueOf(i * 2), X - GLASS - 18, y + 3.8f, text);
                text.setTextAlign(Paint.Align.LEFT);
                c.drawText(String.valueOf(i * 2), X + GLASS + 18, y + 3.8f, text);
            }
            c.restore();
        }
        // The shadow it casts, away from the light at the top left.
        for (int i = 7; i > 0; i--) {
            Paint p = line(0x10000000, 2 * GLASS + i * 2.4f);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(X + 5, 31, X + 5, bulbY, p);
            c.drawCircle(X + 5, bulbY + 6, BULB + i * 1.4f, fill(0x10000000));
        }
        return b;
    }

    /** Ice, thickest at the edges, with needles growing in. */
    private Bitmap frost() {
        int[] pixels = new int[across * tall];
        for (int y = 0, at = 0; y < tall; y++) {
            for (int x = 0; x < across; x++, at++) {
                float u = x / (float) across, v = y / (float) across, edge = Math.abs(u - 0.5f) * 2;
                float ends = Math.max(0, 1 - Math.min(y, tall - y) / (0.5f * across));
                float cloud = noise(u * 0.5f, v * 0.5f), fine = noise(u * 2.6f + 0.3f, v * 2.6f), needles = Math.abs(noise(u * 1.3f + v * 0.9f, v * 1.3f - u * 0.9f) - 0.5f) * 2;
                float thick = clamp(edge * edge * 0.75f + ends * 0.5f + (cloud - 0.5f) * 0.9f - 0.12f);
                float a = clamp(thick * (0.5f + 0.5f * fine) + thick * Math.max(0, 0.22f - needles) * 3);
                float white = 0.75f + 0.25f * fine;
                pixels[at] = Color.argb((int) (225 * a), (int) (214 * white), (int) (234 * white), (int) (250 * white));
            }
        }
        Bitmap b = Bitmap.createBitmap(pixels, across, tall, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true);
        return b;
    }

    /** What the glass itself adds, in front of what's in it. */
    private void glassOn(Canvas c) {
        float top = 18;
        path.reset();
        path.addRoundRect(X - GLASS, top, X + GLASS, bulbY, GLASS, GLASS, android.graphics.Path.Direction.CW);
        android.graphics.Path round = new android.graphics.Path();
        round.addCircle(X, bulbY, BULB, android.graphics.Path.Direction.CW);
        path.op(round, android.graphics.Path.Op.UNION);
        c.save();
        c.clipPath(path);
        c.drawRect(X - GLASS, 0, X + GLASS, bulbY - 22, sideways(X - GLASS, X + GLASS,
                new int[] {0xB8F2F8FF, 0x4AFFFFFF, 0x10FFFFFF, 0x06FFFFFF, 0x0AFFFFFF, 0x30000000, 0x66D8E8F4, 0x70FFFFFF},
                new float[] {0, 0.09f, 0.2f, 0.5f, 0.72f, 0.86f, 0.95f, 1}));
        c.restore();
        c.drawPath(path, line(0x8CE6F0F8, 1.1f));
        // The window, along the tube.
        Paint p = line(0xD8FFFFFF, 2.3f);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(X - GLASS * 0.62f, top + 13, X - GLASS * 0.62f, bulbY - BULB - 6, p);
        p.setColor(0x50FFFFFF);
        p.setStrokeWidth(1.1f);
        c.drawLine(X + GLASS * 0.66f, top + 15, X + GLASS * 0.66f, bulbY - BULB - 4, p);
        c.drawOval(X - 7, top + 2.5f, X + 5, top + 8, fill(0x70FFFFFF));
        // And on the bulb.
        c.drawCircle(X, bulbY, BULB, round(X, bulbY, BULB, new int[] {0, 0, 0x40000000, 0x50FFFFFF}, new float[] {0, 0.8f, 0.94f, 1}));
        c.save();
        c.translate(X - BULB * 0.5f, bulbY - BULB * 0.52f);
        c.rotate(-43);
        c.drawOval(-9.5f, -4, 9.5f, 4, downward(-4, 4, new int[] {0xF0FFFFFF, 0x50FFFFFF}, null));
        c.restore();
        box.set(X - BULB * 0.83f, bulbY - BULB * 0.83f, X + BULB * 0.83f, bulbY + BULB * 0.83f);
        p = line(0x66FFFFFF, 2.2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(box, 22, 52, false, p);
        clip(c, full - 10); // above the scale, so it never hides the level
    }

    /** A brass strap that holds it to the board. */
    private void clip(Canvas c, float y) {
        float half = GLASS + 11;
        c.drawRoundRect(X - half + 1.5f, y - 3, X + half + 2, y + 6.5f, 2, 2, fill(0x60000000));
        c.drawRoundRect(X - half, y - 4, X + half, y + 4, 2, 2, downward(y - 4, y + 4,
                new int[] {0xFFF6DE9A, 0xFFC9983F, 0xFF8A5F1E, 0xFFB98A3A}, new float[] {0, 0.3f, 0.8f, 1}));
        c.drawRect(X - GLASS, y - 4, X + GLASS, y + 4, sideways(X - GLASS, X + GLASS,
                new int[] {0x70000000, 0x90FFF4CC, 0x00FFFFFF, 0x80000000}, new float[] {0, 0.25f, 0.55f, 1}));
        for (int s = -1; s <= 1; s += 2) {
            float x = X + s * (GLASS + 6);
            c.drawCircle(x, y, 2.6f, round(x - 0.8f, y - 0.9f, 3.2f, new int[] {0xFFFFF0C0, 0xFF6E4A14}, null));
            c.drawLine(x - 1.7f, y + 0.8f, x + 1.7f, y - 0.8f, line(0xFF3A2508, 0.7f));
        }
    }

    /** The color at this much heat, from these for cold, warm, hot and hottest. */
    private int shade(int[] of) {
        float at = limit(heat, 0, 1) * (of.length - 1);
        int i = Math.min(of.length - 2, (int) at);
        return Tint.mix(of[i], of[i + 1], at - i);
    }

    @Override void start(float level) { heat = muted ? 0 : level; }

    @Override void sketch(Canvas c, float level, float dt) {
        heat += ((muted ? 0 : level) - heat) * (1 - fade(2.6f, dt)); // the warmth is a bit behind
        float hot = smooth(0.5f, 1, heat), cold = 1 - smooth(0.04f, 0.34f, heat), beat = 1 + 0.08f * sin(clock * 2.6f) + 0.2f * up;
        outdoors(c, hot, cold, dt);
        c.drawBitmap(plate, null, area(), fill(0xFFFFFFFF));
        float y = height(level);
        // What it lights up around it.
        float lit = smooth(0.25f, 1, heat) * beat;
        float wide = 44 + 22 * hot;
        glow(c, X, bulbY, 58 + 24 * hot, 0xFF5A14, 0.45f * lit);
        glow(c, X - wide, y - 30, X + wide, H + 10, 0xFF5012, 0.4f * lit);

        // The empty bore, then what's in it.
        c.drawRoundRect(X - GLASS, 18, X + GLASS, bulbY, GLASS, GLASS, fill(0x2EC8DCE8));
        c.drawRect(X - BORE, 27, X + BORE, bulbY, sideways(X - BORE, X + BORE, new int[] {0x70000000, 0x28000000, 0x18FFFFFF, 0x58000000}, null));
        int dark = shade(new int[] {0xFF4A0711, 0xFF6E0912, 0xFFA3130C, 0xFFE0440C}), body = shade(new int[] {0xFF93101F, 0xFFC5141E, 0xFFF0361A, 0xFFFF8A24}),
                bright = shade(new int[] {0xFFC8465A, 0xFFF0545A, 0xFFFF8E50, 0xFFFFF0B0});
        c.drawRect(X - BORE, y, X + BORE, bulbY - 14, sideways(X - BORE, X + BORE, new int[] {dark, body, bright, body, dark}, new float[] {0, 0.26f, 0.42f, 0.64f, 1}));
        c.drawOval(X - BORE, y - 2.2f, X + BORE, y + 2.2f, fill(body)); // its round top
        c.drawOval(X - BORE * 0.6f, y - 1.6f, X + BORE * 0.4f, y + 0.4f, fill(bright));
        c.drawCircle(X, bulbY, BULB - 1.5f, round(X - 7, bulbY - 8, BULB * 1.35f, new int[] {bright, body, dark}, new float[] {0, 0.42f, 1}));
        c.drawCircle(X, bulbY, BULB - 1.5f, light(round(X + 7, bulbY + 11, BULB * 0.95f, new int[] {alpha(0.35f + 0.3f * hot, body), 0}, null)));
        if (hot > 0) {
            glow(c, X, bulbY, BULB * 1.25f, 0xFFB040, 0.7f * hot * beat);
            glow(c, X - 17, y - 12, X + 17, bulbY + 20, 0xFFA030, 0.6f * hot * beat);
        }
        c.drawBitmap(glass, null, area(), fill(0xFFFFFFFF));
        if (cold > 0.01f) c.drawBitmap(frost, null, area(), fill(alpha(cold, 0xFFFFFF)));

        // As it thaws, it drips.
        wet += (smooth(0.12f, 0.22f, heat) * (1 - smooth(0.4f, 0.58f, heat)) - wet) * (1 - fade(1.5f, dt));
        for (float[] d : drops) {
            d[1] += d[3] * (0.4f + 0.6f * clamp(sin(clock * 0.9f + d[0]) + 0.5f)) * dt;
            if (d[1] > H + 8) d[1] = -8;
            if (wet < 0.02f) continue;
            c.drawOval(d[0] - d[2], d[1] - d[2] * 1.25f, d[0] + d[2], d[1] + d[2] * 1.25f, fill(alpha(0.35f * wet, 0x0A141C)));
            c.drawOval(d[0] - d[2] * 0.75f, d[1] - d[2] * 0.2f, d[0] + d[2] * 0.75f, d[1] + d[2] * 1.15f, fill(alpha(0.4f * wet, 0xDDEEFA)));
            c.drawCircle(d[0] - d[2] * 0.35f, d[1] - d[2] * 0.55f, d[2] * 0.3f, fill(alpha(0.95f * wet, 0xFFFFFF)));
        }

        float burning = smooth(0.78f, 1, heat);
        if (random.nextFloat() < dt * 24 * burning) embers.add(new float[] {between(8, W - 8), H + 2, between(-7, 7), between(45, 110), 0, between(1.2f, 3)});
        for (Iterator<float[]> i = embers.iterator(); i.hasNext(); ) {
            float[] e = i.next();
            e[4] += dt;
            e[0] += (e[2] + 12 * sin(e[4] * 5 + e[3])) * dt;
            e[1] -= e[3] * dt;
            if (e[4] > e[5]) {
                i.remove();
                continue;
            }
            float left = 1 - e[4] / e[5];
            glow(c, e[0], e[1], 5.5f, 0xFF6A14, 0.9f * left);
            c.drawCircle(e[0], e[1], 0.9f, fill(alpha(left, 0xFFE0A0)));
        }
        glass(c);
    }

    private void outdoors(Canvas c, float hot, float cold, float dt) {
        float season = limit((heat - 0.1f) / 0.26f, 0, lands.length - 1); // winter holds until 10, and it's all scorched by 88
        int i = Math.min(lands.length - 2, (int) season);
        out.drawBitmap(lands[i], 0, 0, fill(0xFFFFFFFF));
        out.drawBitmap(lands[i + 1], 0, 0, fill(alpha(smooth(0, 1, season - i), 0xFFFFFF)));
        // The air over hot ground shivers.
        float shiver = 2.2f * smooth(0.5f, 1, heat);
        if (shiver < 0.05f) {
            c.drawBitmap(outside, null, area(), fill(0xFFFFFFFF));
        } else {
            for (int row = 0; row < PH; row += 3) {
                float at = row * H / PH, aside = shiver * 0.6f * (sin(at * 0.16f + clock * 7) + sin(at * 0.071f + clock * 4.3f));
                int end = Math.min(PH, row + 4); // they overlap, or there'd be lines between them
                strip.set(0, row, PW, end);
                box.set(-2.6f + aside, at, W + 2.6f + aside, end * H / PH);
                c.drawBitmap(outside, strip, box, fill(0xFFFFFFFF));
            }
        }
        // A pale winter sun, that gets bigger and fiercer.
        float sunX = 82, sunY = H * 0.2f, r = 9 + 9 * heat;
        int sun = shade(new int[] {0xFFE4EEF8, 0xFFFFF6DC, 0xFFFFE2A0, 0xFFFFC46A}), halo = shade(new int[] {0xFFC4D6E8, 0xFFFFF0C8, 0xFFFFB850, 0xFFFF5A18});
        float wide = r * (2.6f + 2.4f * heat);
        c.drawCircle(sunX, sunY, wide, round(sunX, sunY, wide, new int[] {alpha(0.5f + 0.4f * heat, halo), alpha(0.2f + 0.2f * heat, halo), alpha(0, halo)}, new float[] {0, 0.4f, 1}));
        c.drawCircle(sunX, sunY, r, round(sunX, sunY, r, new int[] {alpha(0.6f + 0.4f * heat, sun), alpha(0.5f + 0.45f * heat, sun), alpha(0, sun)}, new float[] {0, 0.6f, 1}));
        if (hot > 0) glow(c, -40, H * 0.66f, W + 40, H * 1.3f, 0xFFFF4A10, 0.75f * hot * (1 + 0.12f * sin(clock * 5) * sin(clock * 3.1f)));
        if (cold < 0.01f) return;
        for (float[] f : flakes) {
            f[1] = (f[1] + f[3] * (0.5f + f[2] * 0.35f) * dt) % (H + 8);
            float x = f[0] + 7 * sin(clock * 0.8f + f[3]);
            c.drawCircle(x, f[1] - 4, f[2], fill(alpha(cold * (0.75f - 0.13f * f[2]), 0xFFFFFF)));
        }
    }

    private android.graphics.RectF area() {
        box.set(0, 0, W, H);
        return box;
    }
}
