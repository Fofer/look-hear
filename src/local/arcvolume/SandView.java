package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The sand that runs out of the pill, down to the bottom of the screen. It's the pill's size, but draws below itself. */
class SandView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Grains grains;
    private final int[] spot = new int[2];
    private final float dp;

    SandView(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        grains = new Grains(dp);
    }

    void drain(int color, long ms) {
        paint.setColor(color);
        grains.run(ms);
        invalidate();
    }

    void stop() {
        grains.stop();
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!grains.running()) return;
        getLocationInWindow(spot);
        float bottom = (getRootView().getHeight() - spot[1]) / ((View) getParent()).getScaleY();
        // It starts a little inside, hidden by the pill.
        grains.draw(canvas, paint, getWidth() / 2f, getHeight() - 5 * dp, bottom, 2.5f * dp);
        postInvalidateOnAnimation();
    }

    static boolean enabled(Context c) { return Style.prefs(c).getBoolean("sand", false); }

    static void saveEnabled(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("sand", on).apply();
    }

    /** A picture of sand pouring in, for the settings list. */
    static View thumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float w = getWidth(), h = getHeight();
                paint.setColor(0xFFE0B020);
                canvas.drawOval(w * 0.12f, h - 9 * dp, w * 0.88f, h + 9 * dp, paint);
                float[] across = {0.4f, -0.8f, 0.9f, -0.3f, 0.7f, -1, 0.2f, 1.1f, -0.6f};
                for (int i = 0; i < across.length; i++) {
                    canvas.drawCircle(w / 2 + across[i] * 1.6f * dp, (1.5f + 2.1f * i) * dp, 1.05f * dp, paint);
                }
            }
        };
    }
}
