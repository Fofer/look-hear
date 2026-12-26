package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.Arrays;

/** The color of a theme's fill, meter or outline, or of the glow. Each remembers its own. */
enum Tint {
    GRAY(0xFF7C7D80, 0xFF77787A),
    WHITE(0xFFFFFFFF, 0xFFFFFFFF),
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

    /** The colors a theme comes in. The first is its plain one. */
    static Tint[] choices(Theme theme) {
        if (theme == Theme.LIGHT) return new Tint[] {WHITE, GRAY}; // white over gray, or the reverse
        Tint[] colors = Arrays.copyOfRange(values(), 1, values().length);
        colors[0] = theme == Theme.FILL ? GRAY : WHITE; // white would hide the text on a fill
        return colors;
    }

    /** The glow's colors. White is its plain one. */
    static Tint[] glows() { return Arrays.copyOfRange(values(), 1, values().length); }

    /** The one after this, going back to the first after the last. */
    Tint next(Tint[] all) {
        return all[(Arrays.asList(all).indexOf(this) + 1) % all.length];
    }

    private static String key(Theme theme) { return theme == Theme.FILL ? "tint" : "tint_" + theme.name(); }

    static Tint load(Context c, Theme theme) { return load(c, key(theme), choices(theme)[0]); }

    static Tint loadGlow(Context c) { return load(c, "glow_tint", WHITE); }

    private static Tint load(Context c, String key, Tint usual) {
        try {
            return valueOf(Style.prefs(c).getString(key, usual.name()));
        } catch (IllegalArgumentException e) {
            return usual;
        }
    }

    void save(Context c, Theme theme) {
        Style.prefs(c).edit().putString(key(theme), name()).apply();
    }

    void saveGlow(Context c) { Style.prefs(c).edit().putString("glow_tint", name()).apply(); }

    /** A row of dots, one per color or other choice, with the chosen one bigger. */
    static final class Dots extends View {
        private static final int STEP_DP = 10;
        private final Enum<?>[] all;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Enum<?> chosen;

        Dots(Context context, Enum<?>[] all) {
            super(context);
            this.all = all;
        }

        int widthDp() { return STEP_DP * all.length; }

        void choose(Enum<?> choice) {
            chosen = choice;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density, y = getHeight() / 2f;
            for (int i = 0; i < all.length; i++) {
                Tint t = all[i] instanceof Tint ? (Tint) all[i] : GRAY;
                int color = all[i] instanceof LoudWarning ? ((LoudWarning) all[i]).bottom : t.bottom;
                float x = (i + 0.5f) * STEP_DP * dp, r = (all[i] == chosen ? 5 : 3) * dp;
                if (t == WHITE) { // a rim, to show up on the highlighted row
                    paint.setColor(0xFF80868B);
                    canvas.drawCircle(x, y, r, paint);
                    r -= dp;
                }
                paint.setColor(color);
                canvas.drawCircle(x, y, r, paint);
            }
        }
    }
}
