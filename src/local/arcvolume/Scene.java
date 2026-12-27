package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import java.util.Random;

/** A moving picture that fills the pill up to the volume, in place of the theme's level. */
abstract class Scene {
    final float dp, w, h;
    final int high; // in dp
    final Random random = new Random();
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final RectF box = new RectF();
    private static Bitmap puff;
    boolean muted; // these four are set before it's drawn
    float clear = 6; // how much of the top the number needs, in dp
    float foot = 5; // and how much of the bottom the icon does
    float goal; // the level it's on its way to
    float clock = 50 * random.nextFloat(); // seconds

    Scene(float dp, int high) {
        this.dp = dp;
        this.high = high;
        w = PillView.WIDTH_DP * dp;
        h = high * dp;
    }

    static Scene of(Pour pour, Context context, int high) {
        float dp = context.getResources().getDisplayMetrics().density;
        switch (pour) {
            case LAVA: return new LavaScene(dp, high);
            case SODA: case COFFEE: case BEER: case CHAMPAGNE: case WINE: return new DrinkScene(dp, high, pour);
            case MERCURY: return new MercuryScene(dp, high);
            case SNOW: return new SnowScene(dp, high);
            case CANDLE: return new CandleScene(dp, high);
            case FIRE: return new FireScene(dp, high);
            case SMOKE: return new SmokeScene(dp, high);
            case STORM: return new StormScene(dp, high);
            case AQUARIUM: return new AquariumScene(context, dp, high);
            case PLASMA: return new PlasmaScene(dp, high);
            case POPCORN: return new PopcornScene(context, dp, high);
            case FIREWORKS: return new FireworksScene(dp, high);
            case TOWER: return new TowerScene(context, dp, high);
            case BLOCKS: return new BlocksScene(dp, high);
            case RACE: return new RaceScene(dp, high);
            case THERMOMETER: return new ThermometerScene(dp, high);
            case TUBE_MAN: return new TubeManScene(dp, high);
            case ROCKET: case VINE: case BALLOON: case LIGHTS: return new SimpleScene(dp, high, pour);
            default: return null;
        }
    }

    /** The volume changed, to this level from 0 to 1. */
    void react(boolean louder, float to) { }

    /** What was poured, or shaken up, arrived. */
    void land() { }

    /** Moves the level along. */
    float step(float shown, float target, float time) {
        float left = target - shown;
        return Math.abs(left) * h < 0.4f ? target : shown + left * (1 - (float) Math.exp(-5.5f * time));
    }

    /** How far it reaches above the level. */
    float above() { return 0; }

    /** Draws it with this much time since the last one. Plain leaves out any backdrop, to show the pill's color. */
    final void draw(Canvas canvas, float level, float time, int color, boolean plain) {
        clock += time;
        paint(canvas, Math.max(0, Math.min(1, level)), time, color, plain);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
    }

    abstract void paint(Canvas canvas, float level, float time, int color, boolean plain);

    float between(float a, float b) { return a + random.nextFloat() * (b - a); }

    float sin(double x) { return (float) Math.sin(x); }

    void down(float top, float bottom, int[] colors, float[] at) {
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, top, 0, bottom, colors, at, Shader.TileMode.CLAMP));
    }

    void across(int[] colors, float[] at) {
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, 0, w, 0, colors, at, Shader.TileMode.CLAMP));
    }

    /** The round glass in front, from this height down. */
    void glass(Canvas canvas, float top) {
        across(new int[] {0x60000000, 0x18FFFFFF, 0x48FFFFFF, 0x0CFFFFFF, 0, 0, 0x14FFFFFF, 0x60000000},
                new float[] {0, 0.06f, 0.12f, 0.2f, 0.4f, 0.8f, 0.92f, 1});
        canvas.drawRect(0, top, w, h, paint);
        paint.setShader(null);
    }

    /** A soft round spot. */
    void puff(Canvas canvas, float x, float y, float across, float tall, int color) {
        if (puff == null) {
            Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ALPHA_8);
            Paint p = new Paint();
            p.setShader(new RadialGradient(32, 32, 32, new int[] {0xFF000000, 0x9C000000, 0x30000000, 0},
                    new float[] {0, 0.35f, 0.7f, 1}, Shader.TileMode.CLAMP));
            new Canvas(b).drawRect(0, 0, 64, 64, p);
            puff = b;
        }
        paint.setShader(null);
        paint.setColor(color);
        box.set(x - across, y - tall, x + across, y + tall);
        canvas.drawBitmap(puff, null, box, paint);
    }

    private static final int GRID = 256;
    private static float[] clouds;

    /** Cloudy noise from 0 to 1, repeating every 1. */
    static float noise(float x, float y) {
        if (clouds == null) clouds = clouds();
        float gx = (x - (float) Math.floor(x)) * GRID, gy = (y - (float) Math.floor(y)) * GRID;
        int ix = (int) gx, iy = (int) gy, right = ix + 1 & GRID - 1, below = (iy + 1 & GRID - 1) * GRID;
        float fx = gx - ix, fy = gy - iy;
        ix &= GRID - 1;
        iy = (iy & GRID - 1) * GRID;
        float top = clouds[iy + ix] + (clouds[iy + right] - clouds[iy + ix]) * fx;
        float bottom = clouds[below + ix] + (clouds[below + right] - clouds[below + ix]) * fx;
        return top + (bottom - top) * fy;
    }

    private static float[] clouds() {
        Random random = new Random();
        float[] sum = new float[GRID * GRID];
        float strong = 0.5f, least = 9, most = -9;
        for (int cells = 6; cells <= 96; cells *= 2, strong /= 2) {
            float[] dots = new float[cells * cells];
            for (int i = 0; i < dots.length; i++) dots[i] = random.nextFloat();
            for (int y = 0, at = 0; y < GRID; y++) {
                float v = y * cells / (float) GRID, fy = v - (int) v;
                int y0 = (int) v * cells, y1 = ((int) v + 1) % cells * cells;
                fy = fy * fy * (3 - 2 * fy);
                for (int x = 0; x < GRID; x++, at++) {
                    float u = x * cells / (float) GRID, fx = u - (int) u;
                    int x0 = (int) u, x1 = (x0 + 1) % cells;
                    fx = fx * fx * (3 - 2 * fx);
                    float a = dots[y0 + x0] + (dots[y0 + x1] - dots[y0 + x0]) * fx, b = dots[y1 + x0] + (dots[y1 + x1] - dots[y1 + x0]) * fx;
                    sum[at] += strong * (a + (b - a) * fy);
                }
            }
        }
        for (float s : sum) {
            least = Math.min(least, s);
            most = Math.max(most, s);
        }
        for (int i = 0; i < sum.length; i++) sum[i] = (sum[i] - least) / (most - least);
        return sum;
    }

    static float clamp(float x) { return Math.max(0, Math.min(1, x)); }

    static int alpha(float a, int color) { return Math.round(255 * clamp(a)) << 24 | color & 0xFFFFFF; }

    /** A picture of something moving, for the settings list while none of the animations is on. */
    static View motionThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                for (int i = 0; i < 4; i++) { // a ball, with where it just was behind it
                    float at = x + (-10.5f + 6.5f * i) * dp, r = (4.2f + 1.1f * i) * dp;
                    paint.setColor(Theme.TILE);
                    canvas.drawCircle(at, y, r + 1.2f * dp, paint);
                    paint.setColor(alpha(new float[] {0.16f, 0.32f, 0.55f, 1}[i], Theme.FILL.ink));
                    canvas.drawCircle(at, y, r, paint);
                }
            }
        };
    }

    /** A still of one, for the settings list. */
    static final class Thumbnail extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Pour pour;
        private int color;
        private Bitmap still;
        private BitmapShader shader;

        Thumbnail(Context context) { super(context); }

        void set(Pour pour, int color) {
            if (pour == this.pour && color == this.color) return;
            this.pour = pour;
            this.color = color;
            shader = null;
            if (pour == Pour.RACE) { // it's drawn sideways here
                invalidate();
                return;
            }
            Scene scene = of(pour, getContext(), PillView.HEIGHT_DP);
            scene.goal = 0.5f;
            still = Bitmap.createBitmap(Math.round(scene.w), Math.round(scene.h), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(still);
            for (int i = 0; i < 24; i++) {
                still.eraseColor(Theme.TILE);
                scene.draw(canvas, 0.5f, 0.05f, color, false);
            }
            invalidate();
        }

        /** What to show of it: the middle, from 0 at the top to 1, and how much of the pill's height, in dp. */
        private float[] framing() {
            switch (pour) {
                case LAVA: return new float[] {0.65f, 48};
                case CANDLE: return new float[] {0.56f, 48};
                case FIRE: return new float[] {0.7f, 60};
                case SMOKE: return new float[] {0.68f, 60};
                case STORM: return new float[] {0.47f, 48};
                case AQUARIUM: return new float[] {0.71f, 58};
                case PLASMA: return new float[] {0.73f, 78};
                case POPCORN: return new float[] {0.49f, 34};
                case FIREWORKS: return new float[] {0.52f, 40};
                case ROCKET: return new float[] {0.54f, 56};
                case VINE: return new float[] {0.64f, 44};
                case BALLOON: return new float[] {0.49f, 46};
                case LIGHTS: return new float[] {0.72f, 62};
                case TOWER: return new float[] {0.6f, 50};
                case BLOCKS: return new float[] {0.6f, 48};
                case TUBE_MAN: return new float[] {0.56f, 36};
                case THERMOMETER: return new float[] {0.8f, 58};
                default: return new float[] {0.523f, 29}; // around the surface
            }
        }

        /** Whether the sides are filled in with its reflection, and not with the color at its edges. */
        private boolean mirrored() {
            return pour != Pour.LAVA && pour != Pour.TUBE_MAN && pour != Pour.PLASMA && pour != Pour.ROCKET && pour != Pour.BALLOON && pour != Pour.THERMOMETER && pour != Pour.TOWER;
        }

        @Override protected void onDraw(Canvas canvas) {
            if (pour == Pour.RACE) {
                RaceScene.picture(canvas, getWidth(), getHeight());
                return;
            }
            if (still == null) return;
            if (shader == null) {
                shader = new BitmapShader(still, mirrored() ? Shader.TileMode.MIRROR : Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                float[] show = framing();
                float size = getHeight() / (show[1] / PillView.HEIGHT_DP * still.getHeight());
                Matrix m = new Matrix();
                m.setScale(size, size);
                m.postTranslate((getWidth() - still.getWidth() * size) / 2, getHeight() / 2f - show[0] * still.getHeight() * size);
                shader.setLocalMatrix(m);
            }
            paint.setShader(shader);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }
    }
}
