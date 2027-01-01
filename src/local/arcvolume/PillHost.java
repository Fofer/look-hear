package local.arcvolume;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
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
    // The shrink effect starts from a bigger pill, for the same reason.
    private static final float ROOMY = 1.12f;
    // The raise effect. The pill grows more than it moves up, or the TV's own would show below it.
    private static final float RAISED = 0.07f, RAISED_UP_DP = 3;
    private static final float PRESSED = 0.035f;
    private static final long RAISED_MS = 1300, PRESSED_MS = 350; // after the last change

    final PillView pill;
    private final FrameLayout moving;
    private final GlowView glow;
    private final RippleView ripple;
    private boolean ripples;
    private final DropLightView dropLight;
    private final WellView back, front;
    private final PourView drain;
    private Pour pour = Pour.NONE;
    private float volume = -1; // the last one it reacted to
    private static final float LARGER = 1.25f;
    private static final int TV_TALL_DP = 275; // just over the TV's own for its built-in speakers
    private static final float TV_LARGER = TV_TALL_DP / (float) PillView.HEIGHT_DP;
    /** The real pill's window, with room for the larger size. It's as tall as the screen, for what drains out. */
    static final int WINDOW_WIDTH_DP = Math.round(WIDTH_DP * TV_LARGER);

    private Resize resize = Resize.NONE;
    private Move move = Move.NONE;
    private float height, goal; // see setHeight()
    private ValueAnimator moves;
    private static final int SLIDE_DP = 40;
    private ValueAnimator slides; // in or out
    private boolean leaving;
    private final Runnable settle = new Runnable() {
        @Override public void run() { moveTo(0); }
    };
    private float size = 1;
    private static final float DIM = 0.5f;
    private boolean dimmed;
    private int tall = PillView.HEIGHT_DP;

    PillHost(Context context) {
        super(context);
        float dp = getResources().getDisplayMetrics().density;
        moving = new FrameLayout(context);
        moving.setClipChildren(false);
        setClipChildren(false);
        glow = new GlowView(context, false);
        pill = new PillView(context);
        dropLight = new DropLightView(context, false);
        moving.addView(dropLight, new LayoutParams(Math.round((PillView.WIDTH_DP + 2 * DropLightView.SIDE_DP) * dp),
                Math.round((PillView.HEIGHT_DP + 2 * DropLightView.END_DP) * dp), Gravity.CENTER));
        moving.addView(glow, new LayoutParams(Math.round(WIDTH_DP * dp),
                Math.round((PillView.HEIGHT_DP + 2 * GlowView.PAD_DP) * dp), Gravity.CENTER));
        ripple = new RippleView(context);
        moving.addView(ripple, new LayoutParams(Math.round(WIDTH_DP * dp),
                Math.round((PillView.HEIGHT_DP + 2 * GlowView.PAD_DP) * dp), Gravity.CENTER));
        drain = new PourView(context);
        back = new WellView(context, WellView.Part.BACK);
        front = new WellView(context, WellView.Part.FRONT);
        for (View v : new View[] {drain, back, pill, front}) {
            moving.addView(v, new LayoutParams(Math.round(PillView.WIDTH_DP * dp),
                    Math.round(PillView.HEIGHT_DP * dp), Gravity.CENTER));
        }
        moving.setScaleX(COVER);
        moving.setScaleY(COVER);
        addView(moving);
    }

    /** The real pill's window, in dp. It's wider for the number on its own to the left of the TV's pill. */
    static int windowWidthDp(Context c) { return WINDOW_WIDTH_DP + (Beside.load(c) == Beside.LEFT ? Beside.LEFT_ROOM_DP : 0); }

    /** Keeps the pill where it was in a window made wider on the left by this much, in dp. */
    void setLeftRoom(int roomDp) {
        int px = Math.round(roomDp * getResources().getDisplayMetrics().density);
        if (moving.getPaddingLeft() != px) moving.setPadding(px, 0, 0, 0);
    }

    void setBeside(Beside beside) { pill.setBeside(beside); }

    /** Slowly dims and brightens what's on it while muted. */
    void setBreathing(boolean on) { pill.setBreathing(on); }

    /** Moves it down from the middle of the screen, or up. What it pours out still goes all the way to the bottom. */
    void setDown(int down) { moving.setTranslationY(down * getResources().getDisplayMetrics().density); }

    /** An onn. box slides its own pill in and out, so ours has to go along with it, or it would show. */
    static final boolean BOX_SLIDES = "onn".equalsIgnoreCase(Build.MANUFACTURER);

    static boolean slides(Context c) { return Style.prefs(c).getBoolean("slide", BOX_SLIDES); }

    static void saveSlides(Context c, boolean on) { Style.prefs(c).edit().putBoolean("slide", on).apply(); }

    /** Comes in from the right, just as the box's own pill does behind it. Measured from a recording of an onn. 4K Plus. */
    void slideIn() {
        ValueAnimator in = ValueAnimator.ofFloat(1, 0);
        in.setDuration(770);
        in.setInterpolator(new DecelerateInterpolator(2.5f));
        in.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) { setAside((Float) a.getAnimatedValue()); }
        });
        slide(in);
        setAside(1);
    }

    /** Leaves with the box's own pill, and then runs this. */
    void slideOut(final Runnable then) {
        ValueAnimator out = ValueAnimator.ofFloat(0, 1);
        out.setDuration(350);
        out.setInterpolator(null); // steady, as the two below have their own curves
        out.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                float t = (Float) a.getAnimatedValue();
                setAside(t * t * t);
                moving.setAlpha(1 - (float) Math.pow(t, 6));
            }
        });
        out.addListener(new AnimatorListenerAdapter() {
            private boolean stopped;
            @Override public void onAnimationCancel(Animator a) { stopped = true; }
            @Override public void onAnimationEnd(Animator a) { if (!stopped) then.run(); }
        });
        leaving = true;
        slide(out);
    }

    /** The volume changed again while it was leaving. */
    void comeBack() {
        if (!leaving) return;
        leaving = false;
        slides.cancel();
        setAside(0);
        moving.setAlpha(1);
    }

    private void slide(ValueAnimator next) {
        if (slides != null) slides.cancel();
        slides = next;
        next.start();
    }

    private void setAside(float aside) { moving.setTranslationX(aside * SLIDE_DP * getResources().getDisplayMetrics().density); }

    /** Less bright, but still solid, so the TV's own pill can't show through. */
    void setDim(boolean dim) {
        if (dim == dimmed) return;
        dimmed = dim;
        Paint paint = null;
        if (dim) {
            ColorMatrix darker = new ColorMatrix();
            darker.setScale(DIM, DIM, DIM, 1);
            paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(darker));
        }
        moving.setLayerType(dim ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, paint);
    }

    static boolean larger(Context c) { return Style.prefs(c).getBoolean("larger", false); }

    static void saveLarger(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("larger", on).apply();
    }

    /** How high the pill is drawn, in dp, before any scaling. */
    static int high(boolean larger, boolean tvSpeakers) { return tvSpeakers && !larger ? TV_TALL_DP : PillView.HEIGHT_DP; }

    /**
     * Comes before setEffects(), which applies it. For the TV's own speakers it has to cover the taller pill the
     * Hisense shows then. It's stretched to that height, or if it's larger, scaled up to it.
     */
    void setSize(boolean larger, boolean tvSpeakers) {
        size = !larger ? 1 : tvSpeakers ? TV_LARGER : LARGER;
        int to = high(larger, tvSpeakers);
        if (to == tall) return;
        int more = Math.round(to * getResources().getDisplayMetrics().density) - Math.round(tall * getResources().getDisplayMetrics().density);
        tall = to;
        pill.setTall(to);
        for (int i = 0; i < moving.getChildCount(); i++) moving.getChildAt(i).getLayoutParams().height += more;
        moving.requestLayout();
    }

    /** For the number and the rings. */
    void setMore(boolean rolls, boolean ripples, boolean iconStill) {
        pill.setIconStill(iconStill);
        pill.setRolls(rolls);
        if (this.ripples && !ripples) ripple.stop();
        this.ripples = ripples;
    }

    void setEffects(boolean glows, Tint light, Move move, Resize resize, boolean numberGrows,
            Pour pour) {
        if (pour != this.pour) drain.stop();
        this.pour = pour;
        pill.setPour(pour);
        if (move != this.move) {
            removeCallbacks(settle);
            if (moves != null) moves.cancel();
            this.move = move;
            goal = 0;
            setHeight(0);
        }
        pill.setNumberGrows(numberGrows);
        glow.setTint(light);
        boolean changed = resize != this.resize;
        this.resize = resize;
        glow.setVisibility(glows ? VISIBLE : INVISIBLE);
        if (resize == Resize.NONE || changed) {
            float still = (resize == Resize.SHRINK ? ROOMY : COVER) * size;
            moving.animate().cancel();
            moving.setScaleX(still);
            moving.setScaleY(still);
        }
    }

    /** Fades the light in, for when the pill itself has to appear at once. */
    void fadeGlowIn() {
        glow.setAlpha(0);
        glow.animate().alpha(1).setDuration(200);
    }

    /** What the volume was before this pill opened, from 0 to 1. */
    void startFrom(float volume) {
        this.volume = volume;
        if (pour != Pour.NONE) pill.startFrom(volume);
        pill.cameFrom(volume);
    }

    /** Draws it once where nobody sees it, as the first time takes the longest. */
    void rehearse(float level) {
        startFrom(level);
        measure(MeasureSpec.makeMeasureSpec(Math.round(windowWidthDp(getContext()) * getResources().getDisplayMetrics().density), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(getResources().getDisplayMetrics().heightPixels, MeasureSpec.EXACTLY));
        layout(0, 0, getMeasuredWidth(), getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        draw(new Canvas(b));
        b.recycle();
        rewind();
    }

    private void rewind() {
        pill.rewind();
        ripple.stop();
        glow.flare(); // it had started to fade
        volume = -1;
    }

    /** Stops drawing, so nothing moves while its window waits. */
    void conceal() { moving.setVisibility(INVISIBLE); }

    void reveal() {
        rewind();
        moving.setVisibility(VISIBLE);
    }

    /** Takes this as the volume without pouring anything, for a preview. */
    void settle(float volume) {
        this.volume = volume;
        pill.settle();
    }

    /** Plays the effects for a volume from 0 to 1. */
    void react(float volume, boolean louder) {
        glow.flare();
        if (ripples) ripple.ring();
        if (pour != Pour.NONE && volume != this.volume) {
            // Longer for bigger changes, like muting.
            long ms = this.volume < 0 ? 450 : Math.min(1200, 450 + Math.round(1500 * Math.abs(volume - this.volume)));
            pill.pour(louder, ms);
            if (louder || !pill.drainsOut()) drain.stop();
            else drain.drain(pour, pill.grains(), ms);
        }
        this.volume = volume;
        if (move != Move.NONE) move();
        if (resize == Resize.NONE) return;
        boolean shrinks = resize == Resize.SHRINK;
        final float rest = (shrinks ? ROOMY : QUIET + (LOUD - QUIET) * volume) * size;
        float peak = shrinks ? COVER * size : louder ? rest + BOUNCE * size : Math.max(COVER * size, rest - BOUNCE * size);
        moving.animate().scaleX(peak).scaleY(peak).setDuration(110)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        moving.animate().scaleX(rest).scaleY(rest).setDuration(260);
                    }
                });
    }

    /** Lifts or presses the pill, and puts it back once the volume has been left alone. */
    private void move() {
        removeCallbacks(settle);
        postDelayed(settle, move == Move.RAISE ? RAISED_MS : PRESSED_MS);
        float to = move == Move.RAISE ? 1 : -1;
        if (goal != to) moveTo(to);
    }

    private void moveTo(float to) {
        goal = to;
        if (moves != null) moves.cancel();
        moves = ValueAnimator.ofFloat(height, to);
        if (move == Move.PRESS) { // down fast, then it springs back
            moves.setDuration(to < 0 ? 110 : 320);
            moves.setInterpolator(to < 0 ? new DecelerateInterpolator() : new OvershootInterpolator(2));
        } else {
            moves.setDuration(to > 0 ? 320 : 450);
            moves.setInterpolator(to > 0 ? new OvershootInterpolator(1.4f) : new AccelerateDecelerateInterpolator());
        }
        moves.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) { setHeight((Float) a.getAnimatedValue()); }
        });
        moves.start();
    }

    /** From -1, pressed into the screen, to about 1, raised off it. */
    void setHeight(float height) {
        this.height = height;
        float up = Math.max(0, height);
        dropLight.setHeight(move == Move.PRESS ? 0 : up); // not while springing back from a press
        back.setDepth(-height);
        front.setDepth(-height);
        scale(glow, 1 + RAISED * up, up);
        scale(ripple, 1 + RAISED * up, up);
        scale(pill, height < 0 ? 1 + PRESSED * height : 1 + RAISED * up, up);
    }

    private void scale(View v, float scale, float up) {
        v.setScaleX(scale);
        v.setScaleY(scale);
        v.setTranslationY(-RAISED_UP_DP * up * getResources().getDisplayMetrics().density);
    }

    /** A picture of the larger size for the settings list. */
    static View largerThumbnail(Context context) {
        SizeChoice v = new SizeChoice(context);
        v.set(true);
        return v;
    }

    /** The small pill and the large one side by side, with the chosen one in white. */
    static final class SizeChoice extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean large;

        SizeChoice(Context context) { super(context); }

        void set(boolean large) {
            this.large = large;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density, x = getWidth() / 2f, y = getHeight() / 2f;
            paint.setColor(large ? Tint.GRAY.top : Theme.FILL.ink);
            canvas.drawRoundRect(x - 11 * dp, y - 7 * dp, x - 5 * dp, y + 7 * dp, 3 * dp, 3 * dp, paint);
            paint.setColor(large ? Theme.FILL.ink : Tint.GRAY.top);
            canvas.drawRoundRect(x + 1 * dp, y - 11 * dp, x + 11 * dp, y + 11 * dp, 5 * dp, 5 * dp, paint);
        }
    }

    /** A TV with sound coming out of it. */
    static View anySpeakersThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f - dp;
                paint.setColor(Theme.FILL.ink);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f * dp);
                paint.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawRoundRect(x - 9 * dp, y - 6 * dp, x + 9 * dp, y + 6 * dp, 1.5f * dp, 1.5f * dp, paint);
                canvas.drawLine(x - 4 * dp, y + 9 * dp, x + 4 * dp, y + 9 * dp, paint);
                for (int i = 0; i < 2; i++) {
                    float r = (4 + 4 * i) * dp;
                    paint.setAlpha(i == 0 ? 255 : 140);
                    canvas.drawArc(x + 9 * dp - r, y - r, x + 9 * dp + r, y + r, -40, 80, false, paint);
                    canvas.drawArc(x - 9 * dp - r, y - r, x - 9 * dp + r, y + r, 140, 80, false, paint);
                }
                paint.setAlpha(255);
            }
        };
    }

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

    /** Only the number, with a shadow, as it shows over the TV's own pill, for the settings list. */
    static View besideThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                paint.setColor(Theme.FILL.ink);
                paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(12 * dp);
                paint.setShadowLayer(2 * dp, 0, 0.5f * dp, 0xD0000000);
                canvas.drawText("34", x, y + 4.5f * dp, paint);
                paint.clearShadowLayer();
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

    /** A number halfway between two others. */
    static View rollThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(Theme.FILL.ink);
                paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(15 * dp);
                float x = getWidth() / 2f, base = getHeight() / 2f + 5.5f * dp;
                paint.setAlpha(255);
                canvas.drawText("2", x, base, paint);
                paint.setAlpha(110);
                canvas.drawText("1", x, base - 15 * dp, paint);
                canvas.drawText("3", x, base + 15 * dp, paint);
            }
        };
    }

    /** A split-flap card, the top half of the new number folding down. */
    static View flipThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                paint.setColor(Theme.FILL.ink);
                paint.setAlpha(60);
                canvas.drawRoundRect(x - 8 * dp, y - 11 * dp, x + 8 * dp, y + 11 * dp, 2.5f * dp, 2.5f * dp, paint);
                paint.setAlpha(255);
                paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(17 * dp);
                canvas.drawText("2", x, y + 6 * dp, paint);
                paint.setColor(0xFF202124); // the hinge across the middle
                canvas.drawRect(x - 8 * dp, y - 0.6f * dp, x + 8 * dp, y + 0.6f * dp, paint);
            }
        };
    }

    /** A glint beside a ten. */
    static View sparkleThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path star = new android.graphics.Path();

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f - 3 * dp, y = getHeight() / 2f;
                paint.setColor(Theme.FILL.ink);
                paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(15 * dp);
                canvas.drawText("10", x, y + 5.5f * dp, paint);
                glint(canvas, x + 11 * dp, y - 7 * dp, 4.5f * dp);
                paint.setAlpha(150);
                glint(canvas, x - 11 * dp, y + 7 * dp, 2.5f * dp);
                paint.setAlpha(255);
            }

            private void glint(Canvas canvas, float cx, float cy, float r) { // four points, thin waist
                float w = r * 0.28f;
                star.reset();
                star.moveTo(cx, cy - r);
                star.quadTo(cx + w, cy - w, cx + r, cy);
                star.quadTo(cx + w, cy + w, cx, cy + r);
                star.quadTo(cx - w, cy + w, cx - r, cy);
                star.quadTo(cx - w, cy - w, cx, cy - r);
                canvas.drawPath(star, paint);
            }
        };
    }

    static View rippleThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                paint.setColor(Theme.FILL.ink);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(x, y, 2.5f * dp, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f * dp);
                for (int i = 1; i <= 2; i++) {
                    paint.setAlpha(i == 1 ? 180 : 90);
                    canvas.drawCircle(x, y, (2.5f + 4 * i) * dp, paint);
                }
                paint.setAlpha(255);
            }
        };
    }

    static View slideThumbnail(Context context) {
        final float dp = context.getResources().getDisplayMetrics().density;
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                float x = getWidth() / 2f, y = getHeight() / 2f;
                paint.setColor(Theme.FILL.ink);
                for (int i = 2; i >= 0; i--) { // where it was, fainter
                    float left = x - 8 * dp + 6 * i * dp;
                    paint.setAlpha(i == 0 ? 255 : i == 1 ? 110 : 50);
                    canvas.drawRoundRect(left, y - 8 * dp, left + 5 * dp, y + 8 * dp, 2.5f * dp, 2.5f * dp, paint);
                }
                paint.setAlpha(255);
            }
        };
    }

    /** A picture of the growing or shrinking pill for the settings list. */
    static class SizeThumbnail extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean shrinks;

        SizeThumbnail(Context context) { super(context); }

        void setShrinks(boolean shrinks) {
            this.shrinks = shrinks;
            invalidate();
        }

        /** Rings that fade in the direction it's heading. */
        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density;
            float x = getWidth() / 2f, y = getHeight() / 2f;
            paint.setColor(Theme.FILL.ink);
            paint.setStrokeWidth(1.2f * dp);
            for (int i = 0; i <= 2; i++) {
                paint.setStyle(i == 0 ? Paint.Style.FILL : Paint.Style.STROKE);
                paint.setAlpha(new int[] {255, 150, 70}[shrinks ? 2 - i : i]);
                float g = 3.2f * i * dp, r = 5 * dp + g;
                canvas.drawRoundRect(x - 10 * dp - g, y - r, x + 10 * dp + g, y + r, r, r, paint);
            }
        }
    }
}
