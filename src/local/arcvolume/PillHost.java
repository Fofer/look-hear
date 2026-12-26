package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

/** The pill with its optional effects, and room around it for them. */
class PillHost extends FrameLayout {
    /** The side room is also the pill's distance from the screen edge. */
    static final int WIDTH_DP = PillView.WIDTH_DP + 2 * GlowView.PAD_DP;
    static final int HEIGHT_DP = PillView.HEIGHT_DP + 2 * 44;

    // A hair bigger than the TV's pill, so its edge can't show around a pill that covers it.
    private static final float COVER = 1.015f;
    // Sizes for the grow effect. Never below COVER, which would show the TV's pill behind.
    private static final float QUIET = 1.03f, LOUD = 1.10f, BOUNCE = 0.05f;

    final PillView pill;
    private final FrameLayout moving;
    private final GlowView glow;
    private static final float LARGER = 1.25f;
    /** The real pill's window, with room for the larger size. */
    static final int WINDOW_WIDTH_DP = Math.round(WIDTH_DP * LARGER), WINDOW_HEIGHT_DP = Math.round(HEIGHT_DP * LARGER);

    private boolean grows;
    private float size = 1;

    PillHost(Context context) {
        super(context);
        float dp = getResources().getDisplayMetrics().density;
        moving = new FrameLayout(context);
        moving.setClipChildren(false);
        setClipChildren(false);
        glow = new GlowView(context, false);
        pill = new PillView(context);
        moving.addView(glow, new LayoutParams(Math.round(WIDTH_DP * dp),
                Math.round((PillView.HEIGHT_DP + 2 * GlowView.PAD_DP) * dp), Gravity.CENTER));
        moving.addView(pill, new LayoutParams(Math.round(PillView.WIDTH_DP * dp),
                Math.round(PillView.HEIGHT_DP * dp), Gravity.CENTER));
        moving.setScaleX(COVER);
        moving.setScaleY(COVER);
        addView(moving);
    }

    static boolean growEnabled(Context c) { return Style.prefs(c).getBoolean("grow", false); }

    static void saveGrowEnabled(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("grow", on).apply();
    }

    static boolean larger(Context c) { return Style.prefs(c).getBoolean("larger", false); }

    static void saveLarger(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("larger", on).apply();
    }

    /** Comes before setEffects(), which applies it. */
    void setLarger(boolean on) { size = on ? LARGER : 1; }

    void setEffects(boolean glows, Tint light, boolean grows, boolean numberGrows) {
        pill.setNumberGrows(numberGrows);
        glow.setTint(light);
        this.grows = grows;
        glow.setVisibility(glows ? VISIBLE : INVISIBLE);
        if (!grows) {
            moving.animate().cancel();
            moving.setScaleX(COVER * size);
            moving.setScaleY(COVER * size);
        }
    }

    /** Fades the light in, for when the pill itself has to appear at once. */
    void fadeGlowIn() {
        glow.setAlpha(0);
        glow.animate().alpha(1).setDuration(200);
    }

    /** Plays the effects for a volume from 0 to 1. */
    void react(float volume, boolean louder) {
        glow.flare();
        if (!grows) return;
        final float rest = (QUIET + (LOUD - QUIET) * volume) * size;
        float peak = louder ? rest + BOUNCE * size : Math.max(COVER * size, rest - BOUNCE * size);
        moving.animate().scaleX(peak).scaleY(peak).setDuration(110)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        moving.animate().scaleX(rest).scaleY(rest).setDuration(260);
                    }
                });
    }

    /** A picture of the larger size for the settings list. */
    static View largerThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                paint.setColor(Tint.GRAY.top);
                canvas.drawRoundRect(x - 11 * dp, y - 7 * dp, x - 5 * dp, y + 7 * dp, 3 * dp, 3 * dp, paint);
                paint.setColor(Theme.FILL.ink);
                canvas.drawRoundRect(x + 1 * dp, y - 11 * dp, x + 11 * dp, y + 11 * dp, 5 * dp, 5 * dp, paint);
            }
        };
    }

    /** A picture of day and night for the settings list. */
    static View dayThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float w = getWidth(), y = getHeight() / 2f, x = w / 4;
                paint.setColor(0xFFF5F7FA);
                canvas.drawRect(0, 0, w / 2, getHeight(), paint);
                paint.setColor(Theme.LIGHT.ink);
                canvas.drawCircle(x, y, 3.2f * dp, paint);
                paint.setStrokeWidth(1.3f * dp);
                for (int i = 0; i < 8; i++) {
                    float cos = (float) Math.cos(i * Math.PI / 4) * dp, sin = (float) Math.sin(i * Math.PI / 4) * dp;
                    canvas.drawLine(x + 5 * cos, y + 5 * sin, x + 7 * cos, y + 7 * sin, paint);
                }
                android.graphics.drawable.Drawable moon = getContext().getDrawable(R.drawable.night).mutate();
                moon.setTint(Theme.FILL.ink);
                int half = Math.round(6 * dp), cx = Math.round(w * 3 / 4), cy = Math.round(y);
                moon.setBounds(cx - half, cy - half, cx + half, cy + half);
                moon.draw(canvas);
            }
        };
    }

    /** A picture of the growing number for the settings list. */
    static View numberThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(Theme.FILL.ink);
                paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                paint.setTextAlign(Paint.Align.CENTER);
                float base = getHeight() / 2f + 7 * dp;
                for (int i = 0; i < 3; i++) {
                    paint.setTextSize((9 + 5.5f * i) * dp);
                    canvas.drawText(String.valueOf(i + 1), getWidth() / 2f + (new float[] {-12, -2.5f, 10})[i] * dp, base, paint);
                }
            }
        };
    }

    /** A picture of the growing pill for the settings list. */
    static View thumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                paint.setColor(Theme.FILL.ink);
                canvas.drawRoundRect(x - 10 * dp, y - 5 * dp, x + 10 * dp, y + 5 * dp, 5 * dp, 5 * dp, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f * dp);
                for (int i = 1; i <= 2; i++) {
                    paint.setAlpha(i == 1 ? 150 : 70);
                    float g = 3.2f * i * dp, r = 5 * dp + g;
                    canvas.drawRoundRect(x - 10 * dp - g, y - r, x + 10 * dp + g, y + r, r, r, paint);
                }
                paint.setStyle(Paint.Style.FILL);
            }
        };
    }
}
