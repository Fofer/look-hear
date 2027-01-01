package local.arcvolume;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * A small sign in the corner that stays while the TV is muted, after the pill has gone, so a silent TV doesn't look
 * broken. It can say how long it's been muted, and breathe.
 */
final class MuteBadge extends View {
    private static final int TALL_DP = 40;
    static final int MARGIN_DP = 28, TOP_DP = 100; // below the clock and profile picture the Apple TV puts at the top right
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable speaker;
    private final float dp;
    private long since; // when it was muted, in uptime
    private boolean timed;
    private ObjectAnimator breath;

    MuteBadge(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        speaker = c.getDrawable(R.drawable.speaker_muted).mutate();
        speaker.setTint(0xFFF8F9FA);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(15 * dp);
    }

    /** Whether it's kept on screen while muted, how long it says it's been, and whether it breathes. */
    static boolean on(Context c) { return Style.prefs(c).getBoolean("mute_badge", false); }

    static void save(Context c, boolean on) { Style.prefs(c).edit().putBoolean("mute_badge", on).apply(); }

    static boolean timed(Context c) { return Style.prefs(c).getBoolean("mute_timed", false); }

    static void saveTimed(Context c, boolean on) { Style.prefs(c).edit().putBoolean("mute_timed", on).apply(); }

    static boolean breathes(Context c) { return Style.prefs(c).getBoolean("mute_breathe", false); }

    static void saveBreathes(Context c, boolean on) { Style.prefs(c).edit().putBoolean("mute_breathe", on).apply(); }

    /** Slowly dims and brightens a view while muted, or stops. */
    static ObjectAnimator breathe(View v, ObjectAnimator running, boolean on) {
        if (running != null) running.cancel();
        v.setAlpha(1);
        if (!on) return null;
        ObjectAnimator a = ObjectAnimator.ofFloat(v, "alpha", 1f, 0.45f);
        a.setDuration(1600);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.start();
        return a;
    }

    void set(long since, boolean timed, boolean breathes) {
        this.since = since;
        this.timed = timed;
        breath = breathe(this, breath, breathes);
        requestLayout();
        invalidate();
    }

    void stop() { breath = breathe(this, breath, false); }

    private String words() {
        long minutes = (SystemClock.uptimeMillis() - since) / 60_000;
        return !timed ? null : minutes < 1 ? "Muted" : "Muted " + minutes + " min";
    }

    WindowManager.LayoutParams place() {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.RIGHT;
        p.x = Math.round(MARGIN_DP * dp);
        p.y = Math.round(TOP_DP * dp);
        return p;
    }

    @Override protected void onMeasure(int w, int h) {
        String s = words();
        float wide = TALL_DP * dp + (s == null ? 0 : paint.measureText(s) + 4 * dp);
        setMeasuredDimension(Math.round(wide), Math.round(TALL_DP * dp));
    }

    @Override protected void onDraw(Canvas canvas) {
        float h = getHeight(), w = getWidth();
        paint.setColor(0xD01E1F22);
        canvas.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        int icon = Math.round(22 * dp), left = Math.round((h - icon) / 2);
        speaker.setBounds(left, left, left + icon, left + icon);
        speaker.draw(canvas);
        String s = words();
        if (s != null) {
            paint.setColor(0xFFF8F9FA);
            canvas.drawText(s, h - 4 * dp, h / 2 + 5.5f * dp, paint);
        }
    }
}
