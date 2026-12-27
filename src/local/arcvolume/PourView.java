package local.arcvolume;

import android.content.Context;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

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

    /** A picture of it pouring in, for the settings list. */
    static class Thumbnail extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private Pour pour = Pour.COLOR;
        private int color;
        private Shader sand;

        Thumbnail(Context context) { super(context); }

        void set(Pour pour, int color) {
            this.pour = pour == Pour.NONE ? Pour.COLOR : pour;
            this.color = color;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
            shape.rewind();
            if (pour == Pour.WATER) {
                paint.setColor(0x90CFE6EC);
                paint.setStrokeWidth(2.6f * dp);
                canvas.drawLine(w / 2, 0, w / 2, h - 9 * dp, paint);
                shape.moveTo(-dp, h + dp);
                for (int i = 0; i <= 24; i++) {
                    shape.lineTo(-dp + (w + 2 * dp) * i / 24, h - (11 + 1.5f * (float) Math.sin(i * 0.55) + (float) Math.sin(i * 1.3 + 1)) * dp);
                }
                shape.lineTo(w + dp, h + dp);
                shape.close();
                paint.setColor(0xFF000000);
                paint.setShader(new LinearGradient(0, h - 12 * dp, 0, h, 0x55B9DCE3, 0x995F9DAD,
                        Shader.TileMode.CLAMP));
                canvas.drawPath(shape, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(0.8f * dp);
                paint.setColor(0xD8FFFFFF);
                canvas.drawPath(shape, paint);
                paint.setStyle(Paint.Style.FILL);
                return;
            }
            int[] grains = pour.grains(color);
            Random random = new Random(4);
            paint.setColor(color);
            if (pour == Pour.SAND) {
                if (sand == null) {
                    sand = new BitmapShader(Pour.sand(Math.round(w), Math.round(h), true), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                }
                paint.setShader(sand);
            }
            shape.moveTo(w * 0.05f, h);
            shape.quadTo(w * 0.42f, h - 8 * dp, w * 0.5f, h - 11 * dp);
            shape.quadTo(w * 0.58f, h - 8 * dp, w * 0.95f, h);
            canvas.drawPath(shape, paint);
            paint.setShader(null);
            for (int i = 0; i < 70; i++) {
                paint.setColor(grains[random.nextInt(grains.length)]);
                canvas.drawCircle(w / 2 + (float) random.nextGaussian() * 1.1f * dp, (h - 10 * dp) * random.nextFloat(),
                        (0.35f + 0.3f * random.nextFloat()) * dp, paint);
            }
        }
    }
}
