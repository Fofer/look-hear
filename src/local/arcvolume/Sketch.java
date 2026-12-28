package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** A scene with many small parts. It's drawn on its own canvas, in units of its own, and then copied to the pill. */
abstract class Sketch extends Scene {
    private static final float FRAME = 0.024f; // at most every other frame of the TV's
    private static final PorterDuffXfermode ADD = new PorterDuffXfermode(PorterDuff.Mode.ADD);
    private static volatile Bitmap glow;

    final float W, H; // its size, in its own units
    final int across, tall; // in pixels
    final Path path = new Path();
    float up, down; // 1 when the volume has just gone up or down, then fading
    private final Bitmap picture;
    private final Canvas canvas;
    float every = FRAME; // how long each picture stays, at least
    private float waiting = 1;
    private boolean started;

    Sketch(float dp, int high, float wide) { this(dp, high, wide, 1.25f); } // the pill can be larger

    /** It's this many units wide. Sharp is how many pixels it has to one of the pill's. */
    Sketch(float dp, int high, float wide, float sharp) {
        super(dp, high);
        W = wide;
        H = wide * h / w;
        across = Math.round(w * sharp);
        tall = Math.round(h * sharp);
        picture = Bitmap.createBitmap(across, tall, Bitmap.Config.ARGB_8888);
        canvas = canvasOn(picture);
    }

    /** A canvas in this scene's units. */
    final Canvas canvasOn(Bitmap b) {
        Canvas c = new Canvas(b);
        c.scale(b.getWidth() / W, b.getHeight() / H);
        return c;
    }

    @Override void react(boolean louder, float to) {
        if (louder) up = 1;
        else down = 1;
    }

    @Override float step(float shown, float target, float time) {
        float left = target - shown;
        return Math.abs(left) * h < 0.4f ? target : shown + left * (1 - (float) Math.exp(-3.2f * time));
    }

    @Override final void paint(Canvas to, float level, float time, int color, boolean plain) {
        waiting += time;
        if (waiting >= every || !started) {
            float dt = Math.min(0.05f, waiting);
            waiting = 0;
            if (!started) start(level);
            started = true;
            up *= fade(1.8f, dt);
            down *= fade(1.8f, dt);
            sketch(canvas, level, dt);
            plainPaint();
        }
        box.set(0, 0, w, h);
        paint.setShader(null);
        paint.setColor(plain ? 0x9CFFFFFF : 0xFFFFFFFF); // so the pill's own color comes through
        to.drawBitmap(picture, null, box, paint);
    }

    /** The first time, with the level it starts from. */
    void start(float level) { }

    abstract void sketch(Canvas c, float level, float dt);

    static Bitmap load(Context c, int id) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        return BitmapFactory.decodeResource(c.getResources(), id, o);
    }

    static float fade(float speed, float dt) { return (float) Math.exp(-speed * dt); }

    static float mix(float a, float b, float k) { return a + (b - a) * k; }

    static float limit(float x, float least, float most) { return Math.max(least, Math.min(most, x)); }

    static float smooth(float a, float b, float x) {
        x = clamp((x - a) / (b - a));
        return x * x * (3 - 2 * x);
    }

    static int rgb(float r, float g, float b) {
        return Color.rgb((int) limit(r, 0, 255), (int) limit(g, 0, 255), (int) limit(b, 0, 255));
    }

    private void plainPaint() {
        paint.setShader(null);
        paint.setXfermode(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeJoin(Paint.Join.MITER);
        paint.setColor(0xFFFFFFFF);
    }

    final Paint fill(int color) {
        plainPaint();
        paint.setColor(color);
        return paint;
    }

    final Paint line(int color, float width) {
        plainPaint();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        return paint;
    }

    /** Adds light, instead of covering. */
    final Paint light(Paint p) {
        p.setXfermode(ADD);
        return p;
    }

    final Paint downward(float from, float to, int[] colors, float[] at) {
        fill(0xFF000000).setShader(new LinearGradient(0, from, 0, to, colors, at, Shader.TileMode.CLAMP));
        return paint;
    }

    final Paint sideways(float from, float to, int[] colors, float[] at) {
        fill(0xFF000000).setShader(new LinearGradient(from, 0, to, 0, colors, at, Shader.TileMode.CLAMP));
        return paint;
    }

    final Paint round(float x, float y, float r, int[] colors, float[] at) {
        fill(0xFF000000).setShader(new RadialGradient(x, y, r, colors, at, Shader.TileMode.CLAMP));
        return paint;
    }

    /** A soft light. */
    final void glow(Canvas c, float x, float y, float r, int color, float strong) { glow(c, x - r, y - r, x + r, y + r, color, strong); }

    /** One stretched to fill this. */
    final void glow(Canvas c, float left, float top, float right, float bottom, int color, float strong) {
        if (strong < 0.01f) return;
        if (glow == null) {
            Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ALPHA_8);
            Paint p = new Paint();
            p.setShader(new RadialGradient(32, 32, 32, new int[] {0xFF000000, 0x59000000, 0},
                    new float[] {0, 0.4f, 1}, Shader.TileMode.CLAMP));
            new Canvas(b).drawRect(0, 0, 64, 64, p);
            glow = b;
        }
        box.set(left, top, right, bottom);
        c.drawBitmap(glow, null, box, light(fill(alpha(strong, color))));
    }

    final void glass(Canvas c) {
        c.drawRect(0, 0, W, H, sideways(0, W, new int[] {0x73000000, 0x1AFFFFFF, 0x3DFFFFFF, 0x0AFFFFFF, 0x00FFFFFF, 0x14FFFFFF, 0x73000000},
                new float[] {0, 0.06f, 0.13f, 0.2f, 0.8f, 0.93f, 1}));
    }
}
