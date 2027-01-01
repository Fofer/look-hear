package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import java.util.Arrays;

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
    PINK(0xFFFF7CCB, 0xFFD63A9B, 0xFFC1348C, 0xFFFF7CCB),
    // Gradients, only for Fill. Their colors drift slowly while the pill shows.
    RAINBOW(0xFFFF6B6B, 0xFF6C9BFF, 0xFF6B3FD4, 0xFFA97BFF),
    SUNSET(0xFFFFB347, 0xFFD6336C, 0xFFB0305A, 0xFFFF8FA3),
    AURORA(0xFF5EF2C2, 0xFF7B5CFF, 0xFF1A7E6D, 0xFF5EF2C2),
    TWILIGHT(0xFFB08BFF, 0xFF2F4FA8, 0xFF3D3A8C, 0xFFB08BFF);

    /** A gradient's colors, from the top, or null for one color. */
    int[] gradient() {
        switch (this) {
            case RAINBOW: return new int[] {0xFFFF6B6B, 0xFFFFB347, 0xFFFFE066, 0xFF6BD68A, 0xFF4FC3F7, 0xFF7E8CFF, 0xFFC17BFF, 0xFFFF6B6B};
            case SUNSET: return new int[] {0xFFFFD27A, 0xFFFF9A5A, 0xFFFF5E7E, 0xFFB0407A, 0xFFFF9A5A, 0xFFFFD27A};
            case AURORA: return new int[] {0xFF5EF2C2, 0xFF3BBACD, 0xFF7B5CFF, 0xFF3BBACD, 0xFF5EF2C2};
            case TWILIGHT: return new int[] {0xFFFFA8C5, 0xFFB08BFF, 0xFF5B6CE0, 0xFF2F4FA8, 0xFFB08BFF, 0xFFFFA8C5};
            default: return null;
        }
    }

    /** The single colors, without the gradients. */
    private static Tint[] plain() { return Arrays.copyOfRange(values(), 0, PINK.ordinal() + 1); }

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
        if (theme == Theme.FILL) { // gray first, as white would hide the text, and the gradients last
            Tint[] colors = Arrays.copyOfRange(values(), 1, values().length);
            colors[0] = GRAY;
            return colors;
        }
        if (theme == Theme.LIGHT) { // white over gray, the reverse, or a color on white
            Tint[] colors = plain();
            colors[0] = WHITE;
            colors[1] = GRAY;
            return colors;
        }
        if (theme == Theme.POCKET) return new Tint[] {LIME, GRAY}; // the two kinds of screen
        if (theme.contrast()) return new Tint[] {GOLD, WHITE}; // yellow or white, with black
        Tint[] colors = Arrays.copyOfRange(plain(), 1, plain().length);
        if (theme == Theme.BLOCKS) { // green first, as they were
            colors[0] = GREEN;
            colors[Arrays.asList(values()).indexOf(GREEN) - 1] = WHITE;
            return colors;
        }
        colors[0] = theme == Theme.FILL ? GRAY : WHITE; // white would hide the text on a fill
        return colors;
    }

    /** The glow's colors. White is its plain one. */
    static Tint[] glows() { return Arrays.copyOfRange(plain(), 1, plain().length); }

    /** The colors of a muted pill. Gray leaves it in the theme's own. */
    static Tint[] mutes() {
        Tint[] colors = glows();
        colors[0] = GRAY;
        return colors;
    }

    /** The colors of the number or icon's own, when not white or the theme's. Gray means none. */
    static Tint[] own() { return Arrays.copyOfRange(plain(), 2, plain().length); }

    /** Its name, as the settings say it. */
    String title() { return name().charAt(0) + name().substring(1).toLowerCase(java.util.Locale.ROOT); }

    static Tint loadText(Context c) { return load(c, Look.key(c, "number_tint"), GRAY); }

    void saveText(Context c) { Style.prefs(c).edit().putString(Look.key(c, "number_tint"), name()).apply(); }

    static Tint loadIcon(Context c) { return load(c, Look.key(c, "icon_tint"), GRAY); }

    void saveIcon(Context c) { Style.prefs(c).edit().putString(Look.key(c, "icon_tint"), name()).apply(); }

    /** Whether the icon is in the pill's own color, as if cut out of the level or its circle. */
    static boolean iconCut(Context c) { return Style.prefs(c).getBoolean(Look.key(c, "icon_cut"), false); }

    static void saveIconCut(Context c, boolean on) { Style.prefs(c).edit().putBoolean(Look.key(c, "icon_cut"), on).apply(); }

    /** The one after this, going back to the first after the last. */
    Tint next(Tint[] all) {
        return all[(Arrays.asList(all).indexOf(this) + 1) % all.length];
    }

    private static String key(Theme theme) { return theme == Theme.FILL ? "tint" : "tint_" + theme.name(); }

    static Tint load(Context c, Theme theme) { return load(c, Look.key(c, key(theme)), choices(theme)[0]); }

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
        Style.prefs(c).edit().putString(Look.key(c, key(theme)), name()).apply();
    }

    void saveGlow(Context c) { Style.prefs(c).edit().putString("glow_tint", name()).apply(); }

    void saveMute(Context c) { Style.prefs(c).edit().putString("mute_tint", name()).apply(); }

    /** A row of dots, one per color or other choice, with the chosen one bigger. */
    static final class Dots extends View {
        private static final int SPARE = 2, STEP = 9; // dp at each end, as the chosen one is wider, and between them
        private Enum<?>[] all;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Enum<?> chosen;

        Dots(Context context, Enum<?>[] all) {
            super(context);
            this.all = all;
        }

        int widthDp() { return STEP * all.length + 2 * SPARE; }

        void choose(Enum<?> choice) {
            chosen = choice;
            invalidate();
        }

        /** Shows other choices, but no more than at first. */
        void offer(Enum<?>[] choices) {
            all = choices;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density;
            for (int i = 0; i < all.length; i++) {
                Tint t = all[i] instanceof Tint ? (Tint) all[i] : GRAY;
                float y = getHeight() / 2f, x = (SPARE + (i + 0.5f) * STEP) * dp, r = (all[i] == chosen ? 5 : 3) * dp;
                if (t == WHITE) { // a rim, to show up on the highlighted row
                    paint.setColor(0xFF80868B);
                    canvas.drawCircle(x, y, r, paint);
                    r -= dp;
                }
                int[] stops = t.gradient();
                if (stops != null) { // a little gradient, so it's clear it isn't one color
                    paint.setShader(new android.graphics.LinearGradient(x, y - r, x, y + r, stops, null, android.graphics.Shader.TileMode.CLAMP));
                    canvas.drawCircle(x, y, r, paint);
                    paint.setShader(null);
                    continue;
                }
                paint.setColor(t.bottom);
                canvas.drawCircle(x, y, r, paint);
            }
        }
    }
}
