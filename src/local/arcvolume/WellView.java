package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.View;

/**
 * The hole a pressed pill sinks into. It stays the pill's full size, so the TV's own pill
 * can't show around the smaller, sunken one.
 */
class WellView extends View {
    /** BACK goes behind the pill and FRONT over it. THUMBNAIL is a small picture of it all. */
    enum Part { BACK, FRONT, THUMBNAIL }

    private static final int WALL = 0xFF08090A, SHADE = 0xE6000000, LIP = 0xCCDCE8FF;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final Part part;
    private Bitmap edges;
    private float depth;

    WellView(Context context, Part part) {
        super(context);
        this.part = part;
        dp = getResources().getDisplayMetrics().density;
        if (part == Part.THUMBNAIL) depth = 1;
    }

    /** From 0, level with the screen, to 1. */
    void setDepth(float depth) {
        this.depth = Math.max(0, Math.min(1, depth));
        invalidate();
    }

    private Path capsule(float x, float y, float w, float h) {
        Path p = new Path();
        float round = Math.min(w, h) / 2;
        p.addRoundRect(x, y, x + w, y + h, round, round, Path.Direction.CW);
        return p;
    }

    private Path hole() {
        float x = part == Part.THUMBNAIL ? 9 * dp : 0, y = part == Part.THUMBNAIL ? 7 * dp : 0;
        return capsule(x, y, getWidth() - 2 * x, getHeight() - 2 * y);
    }

    /** The light comes from the top left, so that side is in shade and the opposite lip is lit. */
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (part == Part.BACK || w <= 0 || h <= 0) return;
        edges = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(edges);
        float size = part == Part.THUMBNAIL ? 0.45f : 1;
        drawEdge(canvas, SHADE, 5 * size, 8 * size, 9 * size);
        drawEdge(canvas, LIP, -1.2f * size, -1.6f * size, 1.5f * size);
        Paint inside = new Paint(Paint.ANTI_ALIAS_FLAG);
        inside.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        Bitmap mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(mask).drawPath(hole(), new Paint(Paint.ANTI_ALIAS_FLAG));
        canvas.drawBitmap(mask, 0, 0, inside);
    }

    /** Everything outside the hole, moved over so its blurred edge falls inside. */
    private void drawEdge(Canvas canvas, int color, float right, float down, float blur) {
        Path outside = hole();
        outside.offset(right * dp, down * dp);
        float far = 60 * dp;
        outside.addRect(-far, -far, getWidth() + far, getHeight() + far, Path.Direction.CW);
        outside.setFillType(Path.FillType.EVEN_ODD);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setMaskFilter(new BlurMaskFilter(blur * dp, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(outside, p);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (depth <= 0) return;
        paint.setAlpha(255);
        if (part != Part.FRONT) {
            paint.setColor(WALL);
            canvas.drawPath(hole(), paint);
        }
        if (part == Part.THUMBNAIL) {
            paint.setColor(Theme.FILL.button);
            canvas.drawPath(capsule(11 * dp, 8.5f * dp, getWidth() - 22 * dp, getHeight() - 17 * dp), paint);
        }
        if (edges == null) return;
        paint.setAlpha(Math.round(255 * depth));
        canvas.drawBitmap(edges, 0, 0, paint);
    }
}
