package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** A popcorn machine, filled up to the volume. */
final class PopcornScene extends Sketch {
    private static final int KINDS = 22, EACH = 64, SHADOW = 40; // pixels
    private static Bitmap shadows, machine, kettle;
    private static volatile Bitmap corn; // the last one loaded, as other threads may draw this too
    private final List<Piece> pieces = new ArrayList<>(); // from the bottom up
    private final List<float[]> popping = new ArrayList<>(); // x, y, across, down, age, spin, kind, size
    private final Bitmap pile = Bitmap.createBitmap(across, tall, Bitmap.Config.ARGB_8888); // the ones that lie still
    private final Canvas onPile = canvasOn(pile);
    private final Rect from = new Rect();
    private int piled;
    private boolean wasMuted;
    private float late; // until one last one pops

    private static final class Piece {
        float x, y, angle, size, there;
        int kind;
    }

    PopcornScene(Context context, float dp, int high) {
        super(dp, high, 110);
        if (corn == null) {
            shadows = load(context, R.drawable.corn_shadow);
            machine = load(context, R.drawable.machine);
            kettle = load(context, R.drawable.kettle);
            corn = load(context, R.drawable.corn);
        }
        for (int r = 0; r < (int) (H / 12.4f) + 2; r++) {
            for (int i = 0; i < 6; i++) {
                Piece p = new Piece();
                p.x = i * 22 + (r % 2 == 1 ? 11 : 0) - 2 + between(-5, 5);
                p.y = H + 2 - r * 12.4f + between(-4, 4);
                p.angle = between(-0.4f, 0.4f);
                p.size = between(0.52f, 0.68f) * 72;
                p.kind = random.nextInt(KINDS);
                pieces.add(p);
            }
        }
    }

    @Override void start(float level) {
        for (Piece p : pieces) p.there = p.y > H * (1 - level) + 11 ? 1 : 0;
        wasMuted = muted;
    }

    private void piece(Canvas c, int kind, float x, float y, float angle, float size, float seen, boolean shadow) {
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.toDegrees(angle));
        Paint p = fill(alpha(seen, 0xFFFFFF));
        if (shadow) {
            c.save();
            c.translate(0.8f, 2.6f);
            p.setColor(alpha(seen * 0.85f, 0xFFFFFF));
            float half = size * 0.625f;
            box.set(-half, -half, half, half);
            from.set(kind % 11 * SHADOW, kind / 11 * SHADOW, (kind % 11 + 1) * SHADOW, (kind / 11 + 1) * SHADOW);
            c.drawBitmap(shadows, from, box, p);
            c.restore();
            p.setColor(alpha(seen, 0xFFFFFF));
        }
        box.set(-size / 2, -size / 2, size / 2, size / 2);
        from.set(kind % 11 * EACH, kind / 11 * EACH, (kind % 11 + 1) * EACH, (kind / 11 + 1) * EACH);
        c.drawBitmap(corn, from, box, p);
        c.restore();
    }

    /** Draws the ones that lie still only once. */
    private void pile(float top) {
        int still = 0;
        while (still < pieces.size() && pieces.get(still).there == 1 && pieces.get(still).y > top + 11) still++;
        if (still < piled) { // some are leaving, and so will the rest down to where the volume is going
            pile.eraseColor(0);
            piled = 0;
            float end = Math.max(top, H * (1 - goal)) + 11;
            int stay = 0;
            while (stay < still && pieces.get(stay).y > end) stay++;
            still = stay;
        }
        for (; piled < still; piled++) {
            Piece p = pieces.get(piled);
            piece(onPile, p.kind, p.x, p.y, p.angle, p.size, 1, true);
        }
    }

    @Override void sketch(Canvas c, float level, float dt) {
        float top = H * (1 - level);
        int sign = 52; // pixels, which aren't stretched in a taller pill
        from.set(0, sign, machine.getWidth(), machine.getHeight());
        box.set(0, 35, W, H);
        c.drawBitmap(machine, from, box, fill(0xFFFFFFFF));
        from.set(0, 0, machine.getWidth(), sign);
        box.set(0, 0, W, 35);
        c.drawBitmap(machine, from, box, fill(0xFFFFFFFF));
        c.save();
        c.clipRect(0, 35, W, H);
        glow(c, 55, 40, 95, 0xFFBE5A, 0.34f * (muted ? 0.4f : 0.92f + 0.08f * sin(clock * 2)));
        c.restore();
        c.save();
        c.translate(55, 64);
        c.rotate(muted ? 0 : (float) Math.toDegrees(0.1f + 0.025f * sin(clock * 9)));
        box.set(-32, -20, 32, 22);
        c.drawBitmap(kettle, null, box, fill(0xFFFFFFFF));
        for (int i = 0; i < 7; i++) piece(c, i, -17 + i * 6, -14 + (muted ? 0 : 1.6f * Math.abs(sin(clock * 8 + i * 2))), 0, 15, 1, false);
        c.restore();

        for (Piece p : pieces) {
            boolean on = p.y > top + 11;
            p.there += ((on ? 1 : 0) - p.there) * (1 - fade(on ? 8 : 11, dt));
            if (on && p.there > 0.985f) p.there = 1;
        }
        pile(top);
        box.set(0, 0, W, H);
        c.drawBitmap(pile, null, box, fill(0xFFFFFFFF));
        for (int i = piled; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            if (p.there < 0.04f) continue;
            float away = 1 - p.there;
            piece(c, p.kind, p.x, p.y - (p.y > top + 11 ? away * 46 : -away * 16), p.angle + away * 2, p.size * (0.75f + 0.25f * p.there),
                    Math.min(1, p.there * 1.6f), true);
        }
        if (level > 0.003f) c.drawRect(0, top, W, H, downward(top, H, new int[] {0x18603808, 0x5C542C08}, null));

        if (!muted && level > 0.015f && random.nextFloat() < dt * (1.6f + level * 9 + up * 22)) {
            popping.add(new float[] {between(70, 80), 78, between(-46, 22), -between(0, 60), 0, between(-8, 8), random.nextInt(KINDS), between(0.36f, 0.48f) * 72});
        }
        if (muted && !wasMuted) late = 1.5f;
        wasMuted = muted;
        if (late > 0 && (late -= dt) <= 0 && muted) popping.add(new float[] {52, H - 6, 9, -330, 0, 5, 3, 33});
        for (Iterator<float[]> i = popping.iterator(); i.hasNext(); ) {
            float[] p = i.next();
            p[4] += dt;
            p[3] += 470 * dt;
            p[0] += p[2] * dt;
            p[1] += p[3] * dt;
            if (p[3] > 0 && p[1] > top + 8 || p[4] > 3) i.remove();
            else piece(c, (int) p[6], p[0], p[1], p[4] * p[5], p[7] * Math.min(1, p[4] * 14 + 0.25f), 1, false);
        }
        glass(c);
    }
}
