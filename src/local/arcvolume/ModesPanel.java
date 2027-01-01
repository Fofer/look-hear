package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/**
 * Night Sound and Speech Enhancement, beside the pill, to switch on or off with the remote. Up and down choose, OK
 * switches, Back closes. It says what the Sonos says, once it's asked.
 */
final class ModesPanel extends View {
    static final int WIDTH_DP = 250, HEIGHT_DP = 124;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private Modes modes; // null until the Sonos says
    private int at; // 0 for Night Sound, 1 for Speech Enhancement
    private boolean busy;

    ModesPanel(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
    }

    void set(Modes modes) {
        this.modes = modes;
        busy = false;
        invalidate();
    }

    void setBusy() {
        busy = true;
        invalidate();
    }

    void move(int by) {
        at = Math.max(0, Math.min(1, at + by));
        invalidate();
    }

    int at() { return at; }

    Modes modes() { return modes; }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), round = 16 * dp;
        paint.setColor(0xF0202124);
        canvas.drawRoundRect(0, 0, w, h, round, round, paint);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(12 * dp);
        paint.setColor(0xFF9AA0A6);
        canvas.drawText(busy ? "Asking the Sonos\u2026" : "OK to switch \u00b7 Back to close", 14 * dp, 22 * dp, paint);
        String[] names = {"Night Sound", "Speech Enhancement"};
        for (int i = 0; i < 2; i++) {
            float top = 32 * dp + i * 44 * dp;
            if (i == at) {
                paint.setColor(0xFFE8EAED);
                canvas.drawRoundRect(8 * dp, top, w - 8 * dp, top + 40 * dp, 10 * dp, 10 * dp, paint);
            }
            int ink = i == at ? 0xFF202124 : 0xFFE8EAED;
            paint.setColor(ink);
            paint.setTextSize(16 * dp);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(names[i], 18 * dp, top + 26 * dp, paint);
            String state = modes == null ? "\u2026" : (i == 0 ? modes.night : modes.speech) ? "On" : "Off";
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setColor(modes != null && (i == 0 ? modes.night : modes.speech) ? (i == at ? 0xFF137333 : 0xFF81C995) : ink);
            canvas.drawText(state, w - 18 * dp, top + 26 * dp, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }
    }
}
