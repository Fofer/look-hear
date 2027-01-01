package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Volumes, in percent, from which the pill can start to warn, and its color from each one up. */
enum LoudWarning {
    AT_30(30, 0xFFD6CF3A, 0xFFA59F12, 0xFF3D3A00, 0xFF292700, 0xFFF4F0B0, 0xFFFAF8D9),
    AT_40(40, 0xFFE3BF2C, 0xFFB5920C, 0xFF453500, 0xFF2E2300, 0xFFFFEDB0, 0xFFFFF6D9),
    AT_50(50, 0xFFE0B020, 0xFFB38600, 0xFF4D3A00, 0xFF332600, 0xFFFFEBB0, 0xFFFFF5D9),
    AT_60(60, 0xFFFF9A3D, 0xFFD9661A, 0xFF733000, 0xFF4D2000, 0xFFFFD2A6, 0xFFFFE6CF),
    AT_70(70, 0xFFFF6A2B, 0xFFC94410, 0xFF701C00, 0xFF4A1200, 0xFFFFBFA3, 0xFFFFDFD1),
    AT_80(80, 0xFFFF3B30, 0xFFC01818, 0xFF6E0A0A, 0xFF480505, 0xFFFFB0AA, 0xFFFFD7D4);

    final int volume;
    final int top, bottom; // of the fill
    final int pill, button, lightPill, lightButton; // light ones are for the Light theme

    LoudWarning(int volume, int top, int bottom, int pill, int button, int lightPill, int lightButton) {
        this.volume = volume;
        this.top = top;
        this.bottom = bottom;
        this.pill = pill;
        this.button = button;
        this.lightPill = lightPill;
        this.lightButton = lightButton;
    }

    /** The color for a volume in percent, hotter the louder it is. */
    static LoudWarning at(float volume) {
        LoudWarning hottest = values()[0];
        for (LoudWarning w : values()) if (volume >= w.volume) hottest = w;
        return hottest;
    }

    LoudWarning next() { return values()[(ordinal() + 1) % values().length]; }

    static boolean enabled(Context c) { return Style.prefs(c).getBoolean("warn", false); }

    static LoudWarning load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("warn_at", AT_50.name()));
        } catch (IllegalArgumentException e) {
            return AT_50;
        }
    }

    void save(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("warn", on).putString("warn_at", name()).apply();
    }

    /** A thin wedge that rises through the colors, like the volume, and is faint below where the warning starts. */
    static final class Wedge extends View {
        static final int WIDTH_DP = 44;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private LoudWarning start = AT_50;

        Wedge(Context context) { super(context); }

        void set(LoudWarning start) {
            this.start = start;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density, w = getWidth(), y = getHeight() / 2f, half = 6 * dp;
            int n = values().length;
            float from = start.ordinal() / (float) n;
            int[] colors = new int[n * 8];
            float[] at = new float[colors.length];
            for (int i = 0; i < colors.length; i++) {
                at[i] = i / (colors.length - 1f);
                float to = at[i] * (n - 1);
                LoudWarning a = values()[(int) to], b = values()[Math.min(n - 1, (int) to + 1)];
                int color = Tint.mix(Tint.mix(a.top, a.bottom, 0.35f), Tint.mix(b.top, b.bottom, 0.35f), to - (int) to);
                colors[i] = at[i] < from ? color & 0xFFFFFF | 0x50000000 : color;
            }
            path.reset();
            path.moveTo(0, y + half - 1.2f * dp);
            path.lineTo(w, y - half);
            path.lineTo(w, y + half);
            path.lineTo(0, y + half);
            path.close();
            paint.setColor(0xFF000000);
            paint.setShader(new LinearGradient(0, 0, w, 0, colors, at, Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
        }
    }
}
