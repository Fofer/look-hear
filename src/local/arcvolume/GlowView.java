package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.View;

/** A soft light around the pill. It flares when the volume changes, then settles. */
class GlowView extends View {
    /** Room around the pill for the light, which is also the pill's distance from the screen edge. */
    static final int PAD_DP = 24;

    private static final int LIGHT = 0xFFDCE8FF;
    private static final float SETTLED = 0.6f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final boolean thumbnail;
    private Bitmap light;
    private float level = 1;
    private Tint tint = Tint.WHITE;

    /** A thumbnail also draws a small pill for the light to surround. */
    GlowView(Context context, boolean thumbnail) {
        super(context);
        this.thumbnail = thumbnail;
        dp = getResources().getDisplayMetrics().density;
    }

    static boolean enabled(Context c) { return Style.prefs(c).getBoolean("glow", false); }

    static void saveEnabled(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("glow", on).apply();
    }

    void flare() {
        if (thumbnail) return;
        level = 1;
        invalidate();
    }

    void setTint(Tint tint) {
        if (tint == this.tint) return;
        this.tint = tint;
        makeLight(getWidth(), getHeight());
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) { makeLight(w, h); }

    /** Blurring is slow, so it's only done when the size or color changes. */
    private void makeLight(int w, int h) {
        if (w <= 0 || h <= 0) return;
        light = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(light);
        float pad = (thumbnail ? 10 : PAD_DP) * dp, grow = (thumbnail ? 1 : 2) * dp;
        float round = Math.min(w, h) / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(tint == Tint.WHITE ? LIGHT : tint.top);
        p.setMaskFilter(new BlurMaskFilter((thumbnail ? 5 : 12) * dp, BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(pad - grow, pad - grow, w - pad + grow, h - pad + grow, round, round, p);
        p.setMaskFilter(null);
        // Nothing behind the pill itself, less a hair so no gap shows at its edge.
        float hair = thumbnail ? 0 : 0.5f * dp;
        if (thumbnail) p.setColor(Theme.TILE);
        else p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        canvas.drawRoundRect(pad + hair, pad + hair, w - pad - hair, h - pad - hair, round, round, p);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (light == null) return;
        paint.setAlpha(Math.round(255 * level));
        canvas.drawBitmap(light, 0, 0, paint);
        if (!thumbnail && level > SETTLED) {
            level = Math.max(SETTLED, level - 0.008f); // under a second
            postInvalidateOnAnimation();
        }
    }
}
