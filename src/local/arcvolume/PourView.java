package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;

/** What runs out of the pill, down to the bottom of the screen, or up if it's smoke. It's the pill's size, but draws outside itself. */
class PourView extends View {
    private final Grains grains;
    private final int[] spot = new int[2];
    private final float dp;
    private final SmokeScene.Plume plume;
    private long last;

    PourView(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        grains = new Grains(dp, true);
        plume = new SmokeScene.Plume(dp, PillView.HEIGHT_DP);
    }

    void drain(Pour pour, int[] colors, long ms) {
        if (pour == Pour.SMOKE) {
            if (!plume.running()) last = SystemClock.uptimeMillis();
            plume.run(ms);
        } else grains.run(pour, colors, ms);
        invalidate();
    }

    void stop() {
        grains.stop();
        plume.stop();
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (plume.running()) {
            long now = SystemClock.uptimeMillis();
            plume.draw(canvas, 0, Math.min(50, now - last) / 1000f, 0, false);
            last = now;
            postInvalidateOnAnimation();
        }
        if (!grains.running()) return;
        getLocationInWindow(spot);
        float bottom = (getRootView().getHeight() - spot[1]) / ((View) getParent()).getScaleY();
        // It starts a little inside, hidden by the pill.
        grains.draw(canvas, getWidth() / 2f, getHeight() - 5 * dp, bottom, 2.5f * dp);
        postInvalidateOnAnimation();
    }
}
