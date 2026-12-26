package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The shadow the pill casts as it rises off the screen: the higher it is, the lower and softer the shadow. */
class ShadowView extends View {
    /** Room around the pill for the shadow. */
    static final int SIDE_DP = 36, END_DP = 44;

    private static final float DROP_DP = 11; // how far the shadow falls at full height
    private static final int BRIGHT = 0xFFB4BCC8; // a shadow wouldn't show on a dark thumbnail

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float dp;
    private final boolean thumbnail;
    private Bitmap near, far;
    private float height;

    /** A thumbnail also draws a small raised pill. */
    ShadowView(Context context, boolean thumbnail) {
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
        near = blur(w, h, thumbnail ? 1.5f : 3, 0x80);
        far = blur(w, h, thumbnail ? 3.5f : 13, 0xB3);
    }

    private Bitmap blur(int w, int h, float radius, int alpha) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(alpha << 24);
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
        if (thumbnail) canvas.drawColor(BRIGHT);
        float drop = (thumbnail ? 3.5f : DROP_DP) * dp * height, up = Math.min(1, height);
        paint.setAlpha(Math.round(255 * up));
        canvas.drawBitmap(far, 0, drop, paint);
        // The tight one shows first, then fades some as the pill leaves the screen.
        paint.setAlpha(Math.round(255 * Math.min(1, 4 * up) * (1 - 0.5f * up)));
        canvas.drawBitmap(near, 0, drop * 0.25f, paint);
        if (!thumbnail) return;
        paint.setAlpha(255);
        paint.setColor(Theme.FILL.pill);
        shape(canvas, getWidth(), getHeight(), paint);
    }
}
