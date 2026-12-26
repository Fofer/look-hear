package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Draws the volume over the TV's pill. The TV's own icon can't be changed, so any
 * other icon means drawing a whole matching pill on top; the settings preview does too.
 */
class PillView extends View {
    // Size of the ARC pill in TvSystemUI.
    static final int WIDTH_DP = 48;
    static final int HEIGHT_DP = 174;

    static final int PILL = 0xFF303134;
    private static final int BUTTON = 0xFF424347;
    private static final int INK = 0xFFF8F9FA;
    // Translucent, because the fill can be drawn on top of the pill's own icons.
    private static final int FILL = 0x59FFFFFF;
    // Positions inside the pill, in dp from its top.
    private static final float PLUS_Y = 25, NUMBER_Y = 87, ICON_Y = 149;
    // Where the number goes to leave even gaps around a sound format below it.
    private static final float RAISED_NUMBER_Y = 64;
    // With mode icons, everything moves closer to fit them in.
    private static final float NUMBER_WITH_MODES_Y = 72, NUMBER_WITH_BOTH_Y = 61, FORMAT_SHIFT = -6;
    private static final float MODES_Y = 104, MODES_BELOW_FORMAT_Y = 121, MODE_SIZE = 11;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path capsule = new Path();
    private final boolean preview;
    private final float dp;
    private Style style = Style.NUMBER;
    private Icon icon = Icon.ORIGINAL;
    private Format format = Format.NONE;
    private Modes modes = Modes.NONE;
    // Where things are now, and where they belong. NaN means not showing.
    private float numberY = Float.NaN, formatShift = Float.NaN, modesY = Float.NaN;
    private float numberSpot, formatSpot, modesSpot;
    private String text = "";
    private boolean muted;
    private float target, shown = -1;

    /** The middle of the slice to show, in dp from the pill's top, or -1 for the whole pill. */
    private final float slice;

    PillView(Context context, boolean preview) { this(context, preview, -1); }

    private PillView(Context context, boolean preview, float slice) {
        super(context);
        this.preview = preview;
        this.slice = slice;
        dp = getResources().getDisplayMetrics().density;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    // Small pictures of one part of the pill, for the settings list.
    static PillView volumeSlice(Context c) { return new PillView(c, true, NUMBER_Y); }
    static PillView formatSlice(Context c) { return new PillView(c, true, 103); }
    static PillView modeSlice(Context c) { return new PillView(c, true, MODES_Y); }
    static PillView iconSlice(Context c) { return new PillView(c, true, ICON_Y); }

    void set(Style style, int volume, int max, boolean muted) {
        this.style = style;
        this.muted = muted;
        text = muted ? "Mute" : String.valueOf(volume);
        target = muted || max <= 0 ? 0 : Math.min(1f, volume / (float) max);
        if (shown < 0) shown = target; // no sweep up from zero when the pill opens
        setContentDescription(text);
        invalidate();
    }

    void setLook(Icon icon, Format format, Modes modes) {
        this.modes = modes;
        this.icon = icon;
        this.format = format;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        capsule.reset();
        capsule.addRoundRect(0, 0, w, slice < 0 ? h : HEIGHT_DP * dp, w / 2f, w / 2f, Path.Direction.CW);
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (slice >= 0) {
            canvas.translate(0, h / 2f - slice * dp);
            h = Math.round(HEIGHT_DP * dp);
        }
        boolean whole = preview || icon != Icon.ORIGINAL;
        if (whole) {
            paint.setColor(PILL);
            canvas.drawPath(capsule, paint);
            paint.setColor(BUTTON);
            canvas.drawCircle(w / 2f, PLUS_Y * dp, 18 * dp, paint);
            if (icon != Icon.SONOS && icon != Icon.SONOS_TEXT && icon != Icon.NONE) {
                canvas.drawCircle(w / 2f, ICON_Y * dp, 18 * dp, paint);
            }
        }
        if (style.fill) drawFill(canvas, w, h);
        if (whole) {
            paint.setColor(INK);
            canvas.drawRect(w / 2f - 6 * dp, (PLUS_Y - 1) * dp, w / 2f + 6 * dp, (PLUS_Y + 1) * dp, paint);
            canvas.drawRect(w / 2f - dp, (PLUS_Y - 6) * dp, w / 2f + dp, (PLUS_Y + 6) * dp, paint);
            drawIcon(canvas, w / 2f);
        }
        arrange();
        numberY = slide(numberY, numberSpot);
        formatShift = slide(formatShift, formatSpot);
        modesY = slide(modesY, modesSpot);
        if (style.number) line(canvas, text, numberY, 16);
        if (!format.text.isEmpty()) {
            canvas.save();
            canvas.translate(0, formatShift * dp);
            drawFormat(canvas, w / 2f);
            canvas.restore();
        }
        if (modes.any()) drawModes(canvas, w / 2f);
    }

    /** Decides where the number, format and mode icons go, depending on which of them are showing. */
    private void arrange() {
        boolean formatted = !format.text.isEmpty();
        if (slice >= 0 || (style.number && icon != Icon.NONE)) {
            // Placed by eye around the icon.
            numberSpot = formatted ? modes.any() ? NUMBER_WITH_BOTH_Y : RAISED_NUMBER_Y
                    : modes.any() ? NUMBER_WITH_MODES_Y : NUMBER_Y;
            formatSpot = !formatted ? Float.NaN : modes.any() ? FORMAT_SHIFT : 0;
            modesSpot = !modes.any() ? Float.NaN : formatted ? MODES_BELOW_FORMAT_Y : MODES_Y;
            return;
        }
        // Otherwise share the free space, from the plus button down to the icon or the pill's end.
        float top = PLUS_Y + 18;
        float bottom = icon == Icon.NONE ? 164 : icon == Icon.SONOS || icon == Icon.SONOS_TEXT ? 143 : ICON_Y - 18;
        float number = style.number ? 12 : 0, mode = modes.any() ? MODE_SIZE : 0;
        float formatTop = formatTop(), tall = formatted ? formatBottom() - formatTop : 0;
        int count = (style.number ? 1 : 0) + (formatted ? 1 : 0) + (modes.any() ? 1 : 0);
        float gap = (bottom - top - number - tall - mode) / (count + 1);
        float y = top + gap;
        numberSpot = formatSpot = modesSpot = Float.NaN;
        if (style.number) {
            numberSpot = y + number / 2;
            y += number + gap;
        }
        if (formatted) {
            formatSpot = y - formatTop;
            y += tall + gap;
        }
        if (modes.any()) modesSpot = y + mode / 2;
    }

    // The edges of what drawFormat draws, in dp from the pill's top.
    private float formatTop() {
        if (format.full) return format.text.equals("Atmos") ? 94 : 93.5f;
        return format.dolby ? 91 : format.text.contains("\n") ? 96.5f : 101;
    }

    private float formatBottom() {
        if (format.full) return format.text.equals("Atmos") ? 110 : 113.5f;
        return format.dolby ? 116 : format.text.contains("\n") ? 112 : 107;
    }

    /** Moves partway to a new spot, or straight there if it wasn't showing (NaN) before. */
    private float slide(float from, float to) {
        if (Float.isNaN(from) || Float.isNaN(to) || Math.abs(to - from) <= 0.25f) return to;
        postInvalidateOnAnimation();
        return from + (to - from) * 0.25f;
    }

    private void drawModes(Canvas canvas, float x) {
        float apart = modes.night && modes.speech ? 8 * dp : 0;
        if (modes.night) picture(canvas, R.drawable.night, x - apart, modesY, MODE_SIZE);
        if (modes.speech) picture(canvas, R.drawable.speech, x + apart, modesY, MODE_SIZE);
    }

    private void drawFill(Canvas canvas, int w, int h) {
        canvas.save();
        canvas.clipRect(0, h * (1 - shown), w, h);
        paint.setColor(FILL);
        canvas.drawPath(capsule, paint);
        canvas.restore();
        float gap = target - shown;
        if (Math.abs(gap) * h > 0.5f) {
            shown += gap * 0.25f;
            postInvalidateOnAnimation();
        } else {
            shown = target;
        }
    }

    private void drawIcon(Canvas canvas, float x) {
        switch (icon) {
            case SONOS:
                picture(canvas, R.drawable.sonos, x, ICON_Y, 37);
                break;
            case SONOS_TEXT:
                line(canvas, "Sonos", ICON_Y, 12);
                break;
            case WAVES:
                picture(canvas, muted ? R.drawable.speaker_muted : R.drawable.speaker, x, ICON_Y, 24);
                break;
            case SOUNDBAR:
                float mid = ICON_Y * dp;
                canvas.drawRoundRect(x - 14 * dp, mid - 3.5f * dp, x + 14 * dp, mid + 3.5f * dp,
                        3.5f * dp, 3.5f * dp, paint);
                paint.setColor(BUTTON);
                for (int i = -3; i <= 3; i++) canvas.drawCircle(x + 3 * i * dp, mid, 0.55f * dp, paint);
                break;
            case ORIGINAL: // only reached in the preview: a copy of the TV's own icon
                float y = ICON_Y * dp;
                canvas.drawRoundRect(x - 8 * dp, y - 10 * dp, x + 8 * dp, y + 10 * dp, 2 * dp, 2 * dp, paint);
                paint.setColor(BUTTON);
                canvas.drawCircle(x, y - 5.3f * dp, 1.7f * dp, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.3f * dp);
                canvas.drawCircle(x, y + 3 * dp, 3.4f * dp, paint);
                paint.setStyle(Paint.Style.FILL);
                break;
            default:
        }
    }

    private void drawFormat(Canvas canvas, float x) {
        if (format.full) {
            boolean atmos = format.text.equals("Atmos"); // Dolby draws this one as a single logo
            picture(canvas, atmos ? R.drawable.dolby_atmos : R.drawable.dolby_word, x, atmos ? 102 : 98.5f, 41);
            if (!atmos) line(canvas, format.text, 111, 6.6f);
            return;
        }
        if (format.dolby) {
            picture(canvas, R.drawable.dolby, x, 97.5f, 19);
            line(canvas, format.text, 113, 8.2f);
            return;
        }
        String[] lines = format.text.split("\n");
        if (lines.length == 1) {
            line(canvas, lines[0], 104, 8.5f);
        } else {
            line(canvas, lines[0], 99.5f, 8.5f);
            line(canvas, lines[1], 109, 8.5f);
        }
    }

    /** Text centred on a height, both in dp. */
    private void line(Canvas canvas, String s, float y, float size) {
        paint.setColor(INK);
        paint.setTextSize(size * dp);
        canvas.drawText(s, getWidth() / 2f, y * dp - (paint.ascent() + paint.descent()) / 2f, paint);
    }

    private void picture(Canvas canvas, int id, float x, float y, float size) {
        Drawable d = getContext().getDrawable(id);
        int half = Math.round(size * dp / 2), cx = Math.round(x), cy = Math.round(y * dp);
        int tall = half * d.getIntrinsicHeight() / d.getIntrinsicWidth();
        d.setBounds(cx - half, cy - tall, cx + half, cy + tall);
        d.draw(canvas);
    }
}
