package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;

/**
 * Gets scenes ready while the pill is closed. Some take over a tenth of a second to set up, which is long enough to see
 * the TV's own pill first.
 */
final class Backstage {
    private static final class Waiting {
        final Pour pour;
        final int high;
        final FutureTask<Scene> scene;

        Waiting(final Pour pour, final int high, final Context context, final float level) {
            this.pour = pour;
            this.high = high;
            scene = new FutureTask<>(new Callable<Scene>() {
                @Override public Scene call() {
                    Scene.noise(0, 0); // many share these clouds, which are made the first time
                    Scene s = Scene.of(pour, context, high);
                    // The first frame often has pictures to load and shapes to work out.
                    s.goal = level;
                    s.draw(new Canvas(Bitmap.createBitmap(Math.round(s.w), Math.round(s.h), Bitmap.Config.ARGB_8888)), level, 0.02f, Tint.GRAY.top, false);
                    return s;
                }
            });
        }
    }

    private static final ExecutorService builder = Executors.newSingleThreadExecutor();
    private static List<Waiting> waiting = new ArrayList<>();

    /** Has these ready, starting from this level, and lets go of any others. Only call these on the main thread. */
    static void prepare(Context context, int high, float level, Pour... looks) {
        List<Waiting> now = new ArrayList<>();
        for (Pour look : looks) {
            if (!look.scene() || find(now, look, high) != null) continue;
            Waiting w = find(waiting, look, high);
            if (w == null) builder.execute((w = new Waiting(look, high, context, level)).scene);
            now.add(w);
        }
        waiting = now;
    }

    /** Runs this, on another thread, once everything asked for so far is ready. */
    static void afterwards(Runnable next) { builder.execute(next); }

    /** The one that's ready, which is then used up, or a new one. */
    static Scene take(Pour pour, Context context, int high) {
        Waiting w = find(waiting, pour, high);
        if (w == null) return Scene.of(pour, context, high);
        waiting.remove(w);
        w.scene.run(); // if it hasn't been started, there's no need to wait for the other thread
        try {
            return w.scene.get();
        } catch (Exception e) {
            return Scene.of(pour, context, high);
        }
    }

    private static Waiting find(List<Waiting> list, Pour pour, int high) {
        for (Waiting w : list) if (w.pour == pour && w.high == high) return w;
        return null;
    }
}
