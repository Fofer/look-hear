package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.view.View;

/** The faint light the pill casts below it, to the right, as it rises off the screen. */
class DropLightView extends View {
    /** Room around the pill for the light. */
    static final int SIDE_DP = 36, END_DP = 44;

    private static final float DROP_DP = 17; // how far away the light falls at full height
    private static final double ANGLE = Math.toRadians(35); // to the right of straight down
    private static final int LIGHT = 0xF3EFE8, LAYERS = 5;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float dp;
    private final boolean thumbnail;
    private Bitmap light;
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

    private float drop() { return (thumbnail ? 5 : DROP_DP) * dp; }

    /**
     * Blurring is slow, so it's done once and the result is faded and moved.
     * Real light is crisper near what casts it, and spreads and dims further away, so it's made of layers.
     */
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w <= 0 || h <= 0) return;
        light = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(light);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float right = drop() * (float) Math.sin(ANGLE), down = drop() * (float) Math.cos(ANGLE);
        for (int i = 1; i <= LAYERS; i++) {
            float far = i / (float) LAYERS;
            p.setColor(Math.round((thumbnail ? 90 : 44) * (1.15f - 0.6f * far)) << 24 | LIGHT);
            p.setMaskFilter(new BlurMaskFilter((thumbnail ? 1 + 3 * far : 4 + 13 * far) * dp,
                    BlurMaskFilter.Blur.NORMAL));
            canvas.save();
            canvas.translate(right * far, down * far);
            shape(canvas, w, h, p);
            canvas.restore();
        }
        if (thumbnail) return;
        // Dimmer toward the top, so it isn't an even copy of the pill.
        Paint fade = new Paint();
        fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        fade.setShader(new LinearGradient(0, END_DP * dp, w * 0.3f, h - END_DP * dp,
                0x40000000, 0xFF000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, fade);
    }

    private void shape(Canvas canvas, int w, int h, Paint p) {
        float x = (thumbnail ? 10 : SIDE_DP) * dp, y = (thumbnail ? 9 : END_DP) * dp;
        float round = Math.min(w - 2 * x, h - 2 * y) / 2;
        canvas.drawRoundRect(x, y, w - x, h - y, round, round, p);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (light == null || height <= 0) return;
        float back = drop() * (height - 1); // it slides out from under the pill
        paint.setAlpha(Math.round(255 * Math.min(1, height)));
        canvas.drawBitmap(light, back * (float) Math.sin(ANGLE), back * (float) Math.cos(ANGLE), paint);
        if (!thumbnail) return;
        paint.setAlpha(255);
        paint.setColor(Theme.FILL.pill);
        shape(canvas, getWidth(), getHeight(), paint);
    }
}
