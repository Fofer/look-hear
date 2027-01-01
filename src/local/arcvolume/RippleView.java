package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Rings that spread out from the pill, one for each change. It's as large as the glow. */
class RippleView extends View {
    private static final long LASTS = 750, APART = 130; // ms, for a ring and between the two of a change
    private static final int LIGHT = 0xFFDCE8FF;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp = getResources().getDisplayMetrics().density;
    private final long[] from = new long[6]; // the last few rings, so that a held button has some too
    private int next;

    RippleView(Context context) {
        super(context);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(LIGHT);
    }

    static boolean enabled(Context c) { return Style.prefs(c).getBoolean("ripple", false); }

    static void saveEnabled(Context c, boolean on) { Style.prefs(c).edit().putBoolean("ripple", on).apply(); }

    void ring() {
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < 2; i++) {
            from[next] = now + i * APART;
            next = (next + 1) % from.length;
        }
        invalidate();
    }

    void stop() {
        java.util.Arrays.fill(from, 0);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        boolean more = false;
        for (long at : from) {
            if (at == 0 || now - at >= LASTS) continue;
            more = true;
            if (now >= at) draw(canvas, (now - at) / (float) LASTS);
        }
        if (more) postInvalidateOnAnimation();
    }

    /** One that has come this far, from 0 to 1. */
    void draw(Canvas canvas, float t) {
        float out = 1 - (1 - t) * (1 - t), thick = (1.6f - 0.8f * t) * dp; // thin from the start, so it's a hint and not a flash
        float in = GlowView.PAD_DP * dp * (1 - out) + thick / 2; // from the pill's edge to this view's
        float round = getWidth() / 2f - in;
        paint.setAlpha(Math.round(160 * (1 - t)));
        paint.setStrokeWidth(thick);
        canvas.drawRoundRect(in, in, getWidth() - in, getHeight() - in, round, round, paint);
    }
}
