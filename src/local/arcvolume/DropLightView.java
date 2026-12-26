package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The light the pill casts below it, to the right, as it rises off the screen: a drop shadow, but bright. */
class DropLightView extends View {
    /** Room around the pill for the light. */
    static final int SIDE_DP = 36, END_DP = 44;

    private static final float DROP_DP = 20; // how far away the light falls at full height
    private static final double ANGLE = Math.toRadians(35); // to the right of straight down
    private static final int LIGHT = 0xDCE8FF;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float dp;
    private final boolean thumbnail;
    private Bitmap near, far;
    private float height;

    /** A thumbnail also draws a small raised pill. */
    DropLightView(Context context, boolean thumbnail) {
        super(context);
        this.thumbnail = thumbnail;
        dp = getResources().getDisplayMetrics().density;
        if (thumbnail) height = 1;
    }

    /** From 0, on the screen, to about 1. */
    void setHeight(float height) {
        this.height = height;
        invalidate();
    }

    /** Blurring is slow, so it's done once and the results are faded and moved. */
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w <= 0 || h <= 0) return;
        near = blur(w, h, thumbnail ? 1.5f : 4, 0x99);
        far = blur(w, h, thumbnail ? 4 : 13, 0xF2);
    }

    private Bitmap blur(int w, int h, float radius, int alpha) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(alpha << 24 | LIGHT);
        p.setMaskFilter(new BlurMaskFilter(radius * dp, BlurMaskFilter.Blur.NORMAL));
        shape(new Canvas(b), w, h, p);
        return b;
    }

    private void shape(Canvas canvas, int w, int h, Paint p) {
        float x = (thumbnail ? 10 : SIDE_DP) * dp, y = (thumbnail ? 9 : END_DP) * dp;
        float round = Math.min(w - 2 * x, h - 2 * y) / 2;
        canvas.drawRoundRect(x, y, w - x, h - y, round, round, p);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (near == null || height <= 0) return;
        float drop = (thumbnail ? 5 : DROP_DP) * dp * height, up = Math.min(1, height);
        float right = drop * (float) Math.sin(ANGLE), down = drop * (float) Math.cos(ANGLE);
        paint.setAlpha(Math.round(255 * up));
        canvas.drawBitmap(far, right, down, paint);
        // The tight one shows first, then fades some as the pill leaves the screen.
        paint.setAlpha(Math.round(255 * Math.min(1, 4 * up) * (1 - 0.5f * up)));
        canvas.drawBitmap(near, right * 0.25f, down * 0.25f, paint);
        if (!thumbnail) return;
        paint.setAlpha(255);
        paint.setColor(Theme.FILL.pill);
        shape(canvas, getWidth(), getHeight(), paint);
    }
}
