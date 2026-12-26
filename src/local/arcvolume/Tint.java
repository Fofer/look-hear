package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The Color theme's fill, from its top to its bottom. */
enum Tint {
    RED(0xFFFF7082, 0xFFD13A52),
    ORANGE(0xFFFF9A3D, 0xFFD9661A),
    GOLD(0xFFE0B020, 0xFFB38600),
    LIME(0xFF9CC93A, 0xFF6F9A14),
    GREEN(0xFF45BF80, 0xFF1E8F57),
    TEAL(0xFF3BBACD, 0xFF16869C),
    BLUE(0xFF6C9BFF, 0xFF3D63D8),
    PURPLE(0xFFA97BFF, 0xFF6B3FD4),
    PINK(0xFFFF7CCB, 0xFFD63A9B);

    final int top, bottom;

    Tint(int top, int bottom) {
        this.top = top;
        this.bottom = bottom;
    }

    Tint next() { return values()[(ordinal() + 1) % values().length]; }

    static Tint load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("tint", BLUE.name()));
        } catch (IllegalArgumentException e) {
            return BLUE;
        }
    }

    void save(Context c) {
        Style.prefs(c).edit().putString("tint", name()).apply();
    }

    /** A row of dots, one per color, with the chosen one bigger. */
    static final class Dots extends View {
        static final int WIDTH_DP = 104;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Tint chosen = BLUE;

        Dots(Context context) { super(context); }

        void choose(Tint tint) {
            chosen = tint;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density, step = getWidth() / (float) values().length;
            for (Tint t : values()) {
                paint.setColor(t.bottom);
                canvas.drawCircle(step * (t.ordinal() + 0.5f), getHeight() / 2f, (t == chosen ? 5.5f : 3.5f) * dp, paint);
            }
        }
    }
}
