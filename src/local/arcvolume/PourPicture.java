package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A small pill with an animation in it, for the settings. They're drawn on other threads, as some take a while. */
final class PourPicture extends View {
    static final int WIDTH_DP = 18, HEIGHT_DP = 65; // the pill's own shape
    private static final Map<String, Bitmap> ready = new HashMap<>(); // only used on the main thread
    private static final Map<String, List<PourPicture>> waiting = new HashMap<>(); // for one being drawn
    private static ExecutorService painter;
    private static final int THREAD_PRIORITY = 5; // below the pill, but not as slow as in the background

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private String wanted;
    private Bitmap picture;

    PourPicture(Context context) { super(context); }

    void set(final Pour pour, final int color) {
        // Only these two have the theme's color.
        final String key = pour + (pour == Pour.LAVA || pour == Pour.COLOR ? " " + color : "");
        if (key.equals(wanted)) return;
        wanted = key;
        Bitmap done = ready.get(key);
        if (done != null) {
            show(done);
            return;
        }
        List<PourPicture> others = waiting.get(key);
        if (others != null) { // it's on its way
            others.add(this);
            return;
        }
        waiting.put(key, others = new ArrayList<>());
        others.add(this);
        if (painter == null) painter = Executors.newFixedThreadPool(2);
        final Context context = getContext().getApplicationContext() != null ? getContext().getApplicationContext() : getContext();
        painter.execute(new Runnable() {
            @Override public void run() {
                android.os.Process.setThreadPriority(THREAD_PRIORITY);
                final Bitmap b;
                try {
                    b = draw(context, pour, color);
                } catch (RuntimeException | OutOfMemoryError e) {
                    return; // only a picture, so it stays blank
                }
                new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                    @Override public void run() {
                        ready.put(key, b);
                        for (PourPicture v : waiting.remove(key)) if (key.equals(v.wanted)) v.show(b);
                    }
                });
            }
        });
    }

    private void show(Bitmap b) {
        picture = b;
        invalidate();
    }

    static Bitmap draw(Context context, Pour pour, int color) {
        float dp = context.getResources().getDisplayMetrics().density;
        int w = Math.round(PillView.WIDTH_DP * dp), h = Math.round(PillView.HEIGHT_DP * dp);
        Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(full);
        float level = 0.62f;
        if (pour.scene()) {
            Scene scene = Scene.of(pour, context, PillView.HEIGHT_DP);
            scene.goal = level;
            for (int i = 0; i < 24; i++) {
                full.eraseColor(Theme.TILE);
                scene.draw(canvas, level, 0.05f, color, false);
            }
        } else {
            full.eraseColor(Theme.TILE);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float top = h * (1 - level), heap = pour == Pour.WATER ? 0 : 7 * dp;
            android.graphics.Path surface = new android.graphics.Path();
            surface.moveTo(0, top + heap);
            for (int i = 1; i <= 24; i++) {
                float x = i / 24f;
                float up = pour == Pour.WATER ? 2.5f * dp * (float) Math.sin(x * 9) : heap - 2 * heap * (float) Math.sin(x * Math.PI);
                surface.lineTo(w * x, top + up);
            }
            surface.lineTo(w, h);
            surface.lineTo(0, h);
            surface.close();
            p.setColor(pour == Pour.WATER ? pour.color(true, false) : color);
            if (pour == Pour.SAND) {
                p.setShader(new BitmapShader(Pour.sand(w, h, false), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            } else if (pour == Pour.WATER) {
                p.setShader(new android.graphics.LinearGradient(0, top, 0, h, pour.color(true, false), pour.color(false, false), Shader.TileMode.CLAMP));
            }
            // What's falling in.
            float half = (pour == Pour.WATER ? 4 : 2.5f) * dp;
            canvas.drawRect(w / 2f - half, 0, w / 2f + half, top, p);
            canvas.drawPath(surface, p);
        }
        // Kept at the size it's shown.
        int small = Math.round(WIDTH_DP * dp * 1.5f), tall = Math.round(HEIGHT_DP * dp * 1.5f);
        Bitmap b = Bitmap.createScaledBitmap(full, small, tall, true);
        if (b != full) full.recycle();
        return b;
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        if (picture == null) {
            paint.setShader(null);
            paint.setColor(Theme.TILE);
        } else {
            BitmapShader shader = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(w / picture.getWidth(), h / picture.getHeight());
            shader.setLocalMatrix(m);
            paint.setColor(0xFF000000);
            paint.setShader(shader);
        }
        canvas.drawRoundRect(0, 0, w, h, w / 2, w / 2, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE); // so dark ones stand out from the background
        float line = getResources().getDisplayMetrics().density * 0.8f;
        paint.setStrokeWidth(line);
        paint.setColor(Theme.FILL.button);
        canvas.drawRoundRect(line / 2, line / 2, w - line / 2, h - line / 2, w / 2, w / 2, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
