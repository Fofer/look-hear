package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

/** The color of a theme's fill, meter or outline, of the glow, or of a muted pill. Each remembers its own. */
enum Tint {
    GRAY(0xFF7C7D80, 0xFF77787A, 0, 0),
    WHITE(0xFFFFFFFF, 0xFFFFFFFF, 0, 0),
    RED(0xFFFF7082, 0xFFD13A52, 0xFFC62F3B, 0xFFF23A32),
    ORANGE(0xFFFF9A3D, 0xFFD9661A, 0xFFB05315, 0xFFFF9A3D),
    GOLD(0xFFE0B020, 0xFFB38600, 0xFF8C6900, 0xFFE0B020),
    LIME(0xFF9CC93A, 0xFF6F9A14, 0xFF577810, 0xFF9CC93A),
    GREEN(0xFF45BF80, 0xFF1E8F57, 0xFF1A7E4D, 0xFF45BF80),
    TEAL(0xFF3BBACD, 0xFF16869C, 0xFF14798C, 0xFF3BBACD),
    BLUE(0xFF6C9BFF, 0xFF3D63D8, 0xFF3D63D8, 0xFF6C9BFF),
    PURPLE(0xFFA97BFF, 0xFF6B3FD4, 0xFF6B3FD4, 0xFFA97BFF),
    PINK(0xFFFF7CCB, 0xFFD63A9B, 0xFFC1348C, 0xFFFF7CCB);

    final int top, bottom;
    final int mutePill, lightMutePill; // dark enough for white text, and bright enough for dark text

    Tint(int top, int bottom, int mutePill, int lightMutePill) {
        this.top = top;
        this.bottom = bottom;
        this.mutePill = mutePill;
        this.lightMutePill = lightMutePill;
    }

    static int mix(int from, int to, float part) {
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * part);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * part);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * part);
        return Color.rgb(r, g, b);
    }

    /** The colors a theme comes in. The first is its plain one. */
    static Tint[] choices(Theme theme) {
        if (theme == Theme.LIGHT) return new Tint[] {WHITE, GRAY}; // white over gray, or the reverse
        if (theme == Theme.POCKET) return new Tint[] {LIME, GRAY}; // the two kinds of screen
        Tint[] colors = Arrays.copyOfRange(values(), 1, values().length);
        if (theme == Theme.BLOCKS) { // green first, as they were
            colors[0] = GREEN;
            colors[Arrays.asList(values()).indexOf(GREEN) - 1] = WHITE;
            return colors;
        }
        colors[0] = theme == Theme.FILL ? GRAY : WHITE; // white would hide the text on a fill
        return colors;
    }

    /** The glow's colors. White is its plain one. */
    static Tint[] glows() { return Arrays.copyOfRange(values(), 1, values().length); }

    /** The colors of a muted pill. Gray leaves it in the theme's own. */
    static Tint[] mutes() {
        Tint[] colors = glows();
        colors[0] = GRAY;
        return colors;
    }

    /** The one after this, going back to the first after the last. */
    Tint next(Tint[] all) {
        return all[(Arrays.asList(all).indexOf(this) + 1) % all.length];
    }

    private static String key(Theme theme) { return theme == Theme.FILL ? "tint" : "tint_" + theme.name(); }

    static Tint load(Context c, Theme theme) { return load(c, key(theme), choices(theme)[0]); }

    static Tint loadGlow(Context c) { return load(c, "glow_tint", WHITE); }

    static Tint loadMute(Context c) {
        // Until 2.17, a red pill was its own way to show mute.
        boolean red = "RED".equals(Style.prefs(c).getString("mute", null));
        return load(c, "mute_tint", red ? RED : GRAY);
    }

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

    void saveMute(Context c) { Style.prefs(c).edit().putString("mute_tint", name()).apply(); }

    /** A row of dots, one per color or other choice, with the chosen one bigger. */
    static final class Dots extends View {
        private static final int SPARE = 2; // dp at each end, as the chosen one is wider
        private final float step;
        private final int lines;
        private final Enum<?>[] all;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Enum<?> chosen;
        private Set<? extends Enum<?>> hidden = Collections.emptySet();

        Dots(Context context, Enum<?>[] all) {
            super(context);
            this.all = all;
            step = all[0] instanceof Pour && all.length > 6 ? 5.5f : 9; // leaves room for long names
            lines = all.length > 10 && all[0] instanceof Pour ? 2 : 1;
        }

        int widthDp() { return Math.round(step * ((all.length + lines - 1) / lines)) + 2 * SPARE; }

        /** These are only outlines. */
        void setHidden(Set<? extends Enum<?>> hidden) {
            this.hidden = hidden;
            invalidate();
        }

        void choose(Enum<?> choice) {
            chosen = choice;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density;
            int each = (all.length + lines - 1) / lines;
            for (int i = 0; i < all.length; i++) {
                Tint t = all[i] instanceof Tint ? (Tint) all[i] : GRAY;
                int color = t.bottom;
                float y = getHeight() / 2f + (lines == 1 ? 0 : (i / each - 0.5f) * 6.5f * dp);
                float x = (SPARE + (i % each + 0.5f) * step) * dp, r = (all[i] == chosen ? 5 : 3) * (step < 9 ? 0.64f : 1) * dp;
                if (t == WHITE) { // a rim, to show up on the highlighted row
                    paint.setColor(0xFF80868B);
                    canvas.drawCircle(x, y, r, paint);
                    r -= dp;
                }
                paint.setColor(color);
                if (hidden.contains(all[i]) || all[i] == Icon.Circle.WITHOUT) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(0.8f * dp);
                    r -= 0.4f * dp;
                }
                canvas.drawCircle(x, y, r, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }
}
