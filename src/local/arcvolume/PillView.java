package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Draws the whole pill, over the TV's own one or in the settings preview. */
class PillView extends View {
    // Size of the ARC pill in TvSystemUI.
    static final int WIDTH_DP = 48;
    static final int HEIGHT_DP = 174;

    private static final int LIGHT_FILL = 0xFFF5F7FA, TRACK = 0xFF55575C;
    private static final float EDGE = 3, METER_WIDTH = 6, METER_GAP = 9;
    // Positions inside the pill, in dp from its top.
    private static final float NUMBER_Y = 87, ICON_Y = 149;
    // Where the number goes to leave even gaps around a sound format below it.
    private static final float RAISED_NUMBER_Y = 64, NUMBER_ON_TOP_Y = 25;
    // Over an animation, what's written is smaller and stays in the top third, clear of what there is to see.
    private static final float NUMBER_OVER_Y = 23, NUMBER_OVER_SIZE = 20, NUMBER_LOUD_Y = 30;
    // With mode icons, everything moves closer to fit them in.
    private static final float NUMBER_WITH_MODES_Y = 72, NUMBER_WITH_BOTH_Y = 61, FORMAT_SHIFT = -6;
    private static final float MODES_Y = 104, MODES_BELOW_FORMAT_Y = 121, MODE_SIZE = 11;

    // A growing number's size at some volumes. It changes most where people usually listen.
    private static final float[] GROW_AT = {0, 20, 50, 100}, GROW_TO = {7, 15, 32, 38};
    private static final int SLASH = 0xFFFF4D57;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path capsule = new Path();
    private final RectF snapped = new RectF();
    private final float dp;
    private static final float CELL = 2; // an 8-bit look's pixels, in dp
    private static final float CROSSED = 0.85f; // so the red line doesn't take over the pill
    private static final float DOLBY_WIDE = 34, SONOS_WIDE = 31; // clear of the shading on the curved looks
    private Theme theme = Theme.FILL, chosen = theme; // a scene takes the place of the chosen one
    private Tint tint = Tint.GRAY, chosenTint = tint;
    private Style style = Style.NUMBER;
    private Icon icon = Icon.ORIGINAL;
    private boolean circle, iconMatches; // behind the icon, and whether it's in the theme's color
    private int sampleMatch; // a thumbnail's color for matching
    private Format format = Format.NONE;
    private Modes modes = Modes.NONE;
    // Where things are now, and where they belong. NaN means not showing.
    private float numberY = Float.NaN, formatShift = Float.NaN, modesY = Float.NaN;
    private float numberSpot, formatSpot, modesSpot;
    private float meterTop = Float.NaN, meterBottom = Float.NaN, meterTopSpot, meterBottomSpot;
    private String text = "";
    private boolean muted;
    private boolean numberGrows;
    private NumberFont numberFont; // null for the look's usual one
    private int warnAt;
    private boolean loudPicture;
    private MuteStyle muteStyle = MuteStyle.WORD;
    private MuteStyle.Crossed crossed = MuteStyle.Crossed.NUMBER;
    private Tint muteTint = Tint.GRAY;
    private float target, shown = -1;
    private Pour pour = Pour.NONE;
    private Beside beside = Beside.COVER;
    private static final float BARE_SIZE = 32, BARE_ROOM = 80; // dp, for the number on its own
    private Scene scene; // if one draws it
    private float topped = 6; // where what's kept at the top ends, in dp
    private long lastScene;
    private final Grains pouring;
    private Tubes tubes; // instead, for an outline
    private long drainsUntil, landsAt;
    private boolean splashes; // once it lands
    private boolean stirred; // since it was last settled
    private float heap; // how far the sand's middle is above its sides, in dp
    private float tilt, tilting, waves; // the water's: in dp, dp per second, and 0 to 1
    private long lastWave;
    private final float[][] ripples = new float[3][4];
    private final List<float[]> bubbles = new ArrayList<>();
    private long bornAt; // when the first bubble was
    private final Path behind = new Path();
    private final float[] rough = new float[25]; // the sand's unevenness, in dp
    private float peak = 0.5f, rest; // where its heap is, and how high it stays
    private final Random random = new Random();
    private final Path surface = new Path();
    private Shader texture;
    private boolean textureLight;

    /** The middle of the slice to show, in dp from the pill's top, or -1 for the whole pill. */
    private final float slice;
    private int tall = HEIGHT_DP;

    /** A picture of the number shows the icon instead while that's what is crossed out. */
    private float middle() { return slice == NUMBER_Y && silenced() ? iconY() : slice; }

    PillView(Context context) { this(context, -1); }

    private PillView(Context context, float slice) {
        super(context);
        this.slice = slice;
        dp = getResources().getDisplayMetrics().density;
        pouring = new Grains(dp, false);
        tubes = tubes();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    private Tubes tubes() { return new Tubes(dp, WIDTH_DP * dp, tall * dp, EDGE / 2 * dp); }

    /** How high it is, in dp. */
    void setTall(int tall) {
        if (tall == this.tall) return;
        this.tall = tall;
        pouring.stop();
        tubes = tubes();
        texture = null;
        numberY = formatShift = modesY = meterTop = meterBottom = Float.NaN; // no sliding there
        if (scene != null) scene = Scene.of(pour, getContext(), tall);
        requestLayout();
    }

    /** The middle of the icon. */
    private float iconY() { return ICON_Y + tall - HEIGHT_DP; }

    // Small pictures of one part of the pill, for the settings list.
    static PillView volumeSlice(Context c) { return new PillView(c, NUMBER_Y); }
    static PillView formatSlice(Context c) { return new PillView(c, 103); }
    static PillView modeSlice(Context c) { return new PillView(c, MODES_Y); }
    static PillView iconSlice(Context c) { return new PillView(c, ICON_Y); }

    /** Whether the Light theme fills with gray over white, instead of white over gray. */
    private boolean reversed() { return theme == Theme.LIGHT && tint == Tint.GRAY; }

    /** Light with a color: the level in that color on a white pill. */
    private boolean lightColored() { return theme == Theme.LIGHT && tint != Tint.WHITE && tint != Tint.GRAY; }

    private boolean inverted; // while the number is drawn again, white, over a level of its own color

    void setTheme(Theme theme, Tint tint) {
        chosen = theme;
        chosenTint = tint;
        dress();
        invalidate();
    }

    /** Puts on the chosen theme, or a plain one under a scene. An 8-bit one doesn't go with anything that pours either. */
    private void dress() {
        boolean plain = scene != null || (chosen.pixels() && pour != Pour.NONE);
        theme = plain ? Theme.FILL : chosen;
        tint = plain && chosenTint == Tint.WHITE ? Tint.GRAY : chosenTint; // white would hide the text
        shape();
    }

    static boolean numberGrows(Context c) { return Style.prefs(c).getBoolean("grow_number", false); }

    static void saveNumberGrows(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("grow_number", on).apply();
    }

    void setNumberGrows(boolean on) {
        numberGrows = on;
        invalidate();
    }

    /** Whether the number is in pixels, and how tall it is then. */
    private static final float SIGN = 36; // dp
    private static final int MUTED_FRAME = 0xFF8A8F9C;

    /** The color of what's written. */
    private int ink() { return theme == Theme.CONTRAST_LIGHT ? theme.ink : theme == Theme.CONTRAST && tint == Tint.WHITE ? 0xFFFFFFFF : theme.ink; }

    /** Writes an 8-bit theme's number like the rest of what's on the pill. */
    void setNumberFont(NumberFont font) {
        numberFont = font;
        invalidate();
    }

    private NumberFont font() { return pour == Pour.RACE ? NumberFont.PIXELS : NumberFont.or(numberFont, theme.pixels()); }

    private boolean pixelated() { return theme.pixels() || pour == Pour.RACE; }
    private float pixelsTall() { return pour == Pour.RACE ? (numberGrows && !muted ? numberSize() : 24 * scale) * 0.63f : numberSize() * 0.72f; }

    /** Whether an animation fills the pill, so that what's written belongs at the top. A meter or an outline leaves room for it. */
    private boolean over() { return slice < 0 && (scene != null || (pour != Pour.NONE && !metered() && !theme.edged())); }

    private float scale = 1;

    /** How big the number is next to its largest; see NumberSize. */
    void setNumberScale(float scale) {
        this.scale = scale;
        invalidate();
    }

    private float numberSize() {
        if (slice >= 0) return 16;
        float usual = (bare() ? Math.max(BARE_SIZE, theme.numberSize) : over() || snap() != null ? NUMBER_OVER_SIZE : theme.numberSize) * scale;
        if (muted && muteStyle == MuteStyle.CROSSED && !silenced()) return usual * CROSSED;
        if (!numberGrows || muted) return usual;
        float volume = shown * 100;
        int i = 1;
        while (i < GROW_AT.length - 1 && volume > GROW_AT[i]) i++;
        return scale * (GROW_TO[i - 1] + (GROW_TO[i] - GROW_TO[i - 1])
                * (volume - GROW_AT[i - 1]) / (GROW_AT[i] - GROW_AT[i - 1]));
    }

    /** Comes before set(), which decides what to write. */
    void setMuteStyle(MuteStyle muteStyle, MuteStyle.Crossed crossed, Tint muteTint) {
        this.muteTint = muteTint;
        this.muteStyle = muteStyle;
        this.crossed = crossed;
        invalidate();
    }

    /** Whether it covers the TV's pill, or leaves it showing and draws only the number next to it. */
    void setBeside(Beside beside) {
        if (beside == this.beside) return;
        this.beside = beside;
        numberY = Float.NaN;
        invalidate();
    }

    /** Only the number, and not the pill, on the real one or the preview. */
    private boolean bare() { return beside.bare() && slice < 0; }

    /** What the level is made of. */
    void setPour(Pour pour) {
        if (pour == this.pour) return;
        this.pour = pour;
        // Only the real pill uses up what was prepared for it, not the settings.
        scene = getContext() instanceof VolumeNumberService ? Backstage.take(pour, getContext(), tall) : Scene.of(pour, getContext(), tall);
        dress();
        pouring.stop();
        tubes.stop();
        drainsUntil = landsAt = 0;
        splashes = false;
        tilt = tilting = waves = heap = rest = 0;
        bubbles.clear();
        stir();
        invalidate();
    }

    void pour(boolean in, long ms) {
        long now = SystemClock.uptimeMillis();
        if (scene != null) {
            scene.react(in, target);
            if (!in) {
                pouring.stop();
                splashes = false;
                landsAt = 0;
            } else if (pour.liquid()) {
                if (!pouring.flowing()) landsAt = now + Math.round(1000 * pouring.fall(Math.max(0, drop() - scene.above())));
                pouring.run(pour, grains(), ms);
                splashes = true;
            } else if (pour == Pour.SNOW) {
                if (!splashes && now > landsAt + 800) landsAt = now + 450; // the first flakes take a moment
                splashes = true;
            } else if (pour == Pour.SMOKE) {
                if (!splashes && now > landsAt + 800) landsAt = now + 330; // it's blown in from the top
                splashes = true;
            }
            invalidate();
            return;
        }
        if (in) {
            boolean split = theme.edged();
            if (!(split ? tubes.flowing() : pouring.flowing())) { // what's left of an earlier one doesn't count
                landsAt = now + Math.round(1000 * (split ? tubes.fall(outlineLevel()) : pouring.fall(drop())));
            }
            if (split) tubes.run(pour, grains(), ms);
            else pouring.run(pour, grains(), ms);
            drainsUntil = 0;
            splashes = true;
        } else {
            pouring.stop();
        tubes.stop();
            landsAt = 0;
            splashes = false;
            drainsUntil = now + ms;
            stirUp(false);
        }
        invalidate();
    }

    /** The height where an outline's lit part starts. */
    private float outlineLevel() { return tall * dp * (style.fill ? 1 - Math.max(0, shown) : 1); }

    /** How far it is from where it pours in down to where it lands. */
    private float drop() {
        float h = tall * dp, level = Math.max(0, shown);
        if (metered()) return Float.isNaN(meterTop) ? 60 * dp : (meterBottom - meterTop) * (1 - level) * dp;
        return style.fill || scene != null ? h * (1 - level) : h;
    }

    /** Whether it runs out of the pill's bottom, or its top if it's smoke. A meter doesn't reach that far, so its level just drops. */
    boolean drainsOut() { return scene != null ? pour.in(Pour.POURS) || pour == Pour.SMOKE : !theme.column(); }

    /** Where the level was before, for a pill that's only just opening. */
    void startFrom(float level) { shown = level; }

    /** Forgets what it showed, as if it had never been drawn. */
    void rewind() {
        shown = came = last = -1;
        dial = -1;
        rolledFrom = null;
        muted = false;
        numberY = formatShift = modesY = meterTop = meterBottom = Float.NaN;
    }

    /** Shows the level where it belongs at once, with nothing moving. */
    void settle() {
        if (pour == Pour.NONE) return;
        pouring.stop();
        tubes.stop();
        bubbles.clear();
        drainsUntil = landsAt = 0;
        splashes = stirred = false;
        tilt = tilting = waves = 0;
        heap = rest;
        shown = target;
        invalidate();
    }

    /** Disturbs the surface, differently each time. */
    private void stirUp(boolean in) {
        if (scene != null) {
            scene.land();
            return;
        }
        stirred = true;
        if (pour == Pour.WATER) {
            if (waves < 0.4f) stir();
            waves = Math.min(1.3f, waves + 0.5f + 0.5f * random.nextFloat());
            if (Math.abs(tilting) < 25) tilting += (random.nextBoolean() ? 1 : -1) * (18 + 34 * random.nextFloat());
            if (!in || bubbles.size() >= 12) return;
            if (bubbles.isEmpty()) bornAt = SystemClock.uptimeMillis();
            float w = WIDTH_DP * dp, h = tall * dp, top = h * (1 - shown);
            for (int i = 3 + random.nextInt(4); i > 0; i--) {
                bubbles.add(new float[] {w * (0.3f + 0.4f * random.nextFloat()), top + (h - top) * (0.3f + 0.5f * random.nextFloat()),
                        (0.5f + 1.1f * random.nextFloat() * random.nextFloat()) * dp, 16 + 22 * random.nextFloat(),
                        SystemClock.uptimeMillis() - bornAt + 100 + 600 * random.nextFloat()});
            }
        } else {
            peak = 0.42f + 0.16f * random.nextFloat();
            rest = -0.8f + 3.2f * random.nextFloat();
            for (int i = 0; i < rough.length; i++) rough[i] = (random.nextFloat() - 0.5f) * 0.9f;
        }
    }

    /** The color of the level, whichever way the theme shows it. */
    int levelColor() {
        if (lightColored() && !loud() && !material()) return tint.top;
        return theme == Theme.LIGHT && !loud() && !material() ? reversed() ? theme.pill : LIGHT_FILL : levelTop();
    }

    /** The colors of what pours. */
    int[] grains() { return scene != null ? pour.grains(levelColor()) : loud() ? Pour.COLOR.grains(levelTop()) : pour.grains(levelColor()); }

    /** Whether the level looks like sand or water, instead of having the theme's color. */
    private boolean material() { return pour == Pour.SAND || pour == Pour.WATER; }

    /**
     * Paints with the chosen gradient, if there is one, from top to bottom of where the level can go. It stays put, so more
     * of it shows the louder it is. Returns whether it did.
     */
    private boolean gradient(float top, float bottom) {
        int[] stops = tint.gradient();
        if (stops == null || loud() || material() || bottom <= top) return false;
        paint.setShader(new LinearGradient(0, top, 0, bottom, stops, null, Shader.TileMode.CLAMP));
        return true;
    }

    /** Light in a color, with the number in the same color. */
    private boolean clashes() { return lightColored() && !loud() && !muted && textTint == tint && pour == Pour.NONE && slice < 0; }

    /** Makes the paint look like the level, whose top is at this height. Its shader has to be cleared after. */
    private void paintLevel(float top, int h) {
        paint.setColor(levelColor());
        if (pour == Pour.SAND && !loud()) paint.setShader(sandTexture());
        else if ((theme.filled() || lightColored()) && gradient(0, h)) {
            // set by gradient()
        } else if (theme.filled() || (lightColored() && !loud()) || (material() && !loud())) {
            paint.setShader(new LinearGradient(0, top, 0, h, levelTop(), levelBottom(), Shader.TileMode.CLAMP));
        }
    }

    /** Made once, as it has thousands of grains. */
    private Shader sandTexture() {
        boolean light = theme == Theme.LIGHT;
        if (texture != null && textureLight == light) return texture;
        textureLight = light;
        Bitmap b = Pour.sand(getWidth(), getHeight(), light);
        return texture = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    /** The outline of the water, from its surface down. It keeps rocking gently while the pill is open. */
    private Path waterSurface(Path to, int w, int h, float top, float later) {
        long now = SystemClock.uptimeMillis();
        float time = Math.min(50, now - lastWave) / 1000f;
        lastWave = now;
        tilting += (-95 * tilt - 2.6f * tilting) * time;
        tilt += tilting * time;
        waves = Math.max(stirred ? 0.16f : 0, waves * (float) Math.exp(-1.3f * time));
        float most = (h - top) / 2; // shallow water can't slosh as high
        double at = now / 1000.0 + later;
        to.rewind();
        float over = 4 * dp; // past the pill, so only the surface gets a bright rim
        to.moveTo(-over, h + over);
        for (int i = 0; i <= 24; i++) {
            float x = i / 24f;
            double up = 0;
            for (float[] r : ripples) up += r[0] * Math.sin(r[1] * x + r[2] * at + r[3]);
            up = (tilt * (2 * x - 1) * (later == 0 ? 1 : 0.55f) + waves * up) * dp;
            to.lineTo((w + 2 * over) * x - over, top - Math.max(-most, Math.min(most, (float) up)));
        }
        to.lineTo(w + over, h + over);
        to.close();
        if (stirred) postInvalidateOnAnimation();
        return to;
    }

    /** New ripples: how high, how close together, how fast and which way, and where they start. */
    private void stir() {
        for (int i = 0; i < ripples.length; i++) {
            ripples[i][0] = (1.5f - 0.4f * i) * (0.6f + 0.8f * random.nextFloat());
            ripples[i][1] = 3.5f + 4 * i + 3 * random.nextFloat();
            ripples[i][2] = (random.nextBoolean() ? 1 : -1) * (5 + 3 * i + 4 * random.nextFloat());
            ripples[i][3] = 6 * random.nextFloat();
        }
    }

    /**
     * Clear water: a faint tint that deepens downward, seen mostly by the light on its surface and edges.
     * What's behind it is the pill, not the screen, or the TV's own pill would show through.
     */
    private Water water = Water.MISTY;

    void setWater(Water kind) {
        water = kind;
        invalidate();
    }

    private void drawWater(Canvas canvas, int w, int h, float top) {
        boolean light = theme == Theme.LIGHT;
        canvas.save();
        canvas.clipPath(capsule);
        if (h - top > dp) {
            paint.setColor(light ? 0x50FFFFFF : water.surface); // the surface, seen at a slant to its far edge
            canvas.drawPath(waterSurface(behind, w, h, top - 2.6f * dp, 1.7f), paint);
        }
        Path near = waterSurface(surface, w, h, top, 0);
        if (loud()) {
            paintLevel(top, h);
        } else {
            paint.setColor(0xFF000000);
            paint.setShader(new LinearGradient(0, top, 0, h, light ? water.lightTop : water.top, light ? water.lightBottom : water.bottom,
                    Shader.TileMode.CLAMP));
        }
        canvas.drawPath(near, paint);
        paint.setShader(null);
        if (h - top > dp) {
            canvas.clipPath(near);
            // Light gathered by the round bottom, drifting as the water moves.
            double at = SystemClock.uptimeMillis() / 1000.0;
            glint(canvas, w * (0.56f + 0.1f * (float) Math.sin(at * 1.3)) + tilt * dp, h - 9 * dp, w * 0.62f, light ? 0x70FFFFFF : 0x40E4F6F8);
            glint(canvas, w * (0.42f + 0.16f * (float) Math.sin(at * 0.9 + 2)) - tilt * dp, top + (h - top) * 0.42f, w * 0.4f,
                    light ? 0x38FFFFFF : 0x1CE4F6F8);
            drawBubbles(canvas, top);
            // The glass: dark right at its sides, with a bright line inside the left one.
            paint.setColor(0xFF000000);
            paint.setShader(new LinearGradient(0, 0, w, 0,
                    new int[] {0x50000000, 0x10FFFFFF, 0x66FFFFFF, 0x14FFFFFF, 0, 0x08FFFFFF, 0x30FFFFFF, 0x48000000},
                    new float[] {0, 0.05f, 0.1f, 0.17f, 0.4f, 0.82f, 0.93f, 1}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0x26FFFFFF);
            paint.setStrokeWidth(5 * dp);
            canvas.drawPath(near, paint);
            paint.setColor(0xD8FFFFFF);
            paint.setStrokeWidth(1.3f * dp);
            canvas.drawPath(near, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        canvas.restore();
    }

    private void glint(Canvas canvas, float x, float y, float size, int color) {
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(x, y, size, color, color & 0xFFFFFF, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, size, paint);
        paint.setShader(null);
    }

    private void drawBubbles(Canvas canvas, float top) {
        long now = SystemClock.uptimeMillis();
        for (int i = bubbles.size() - 1; i >= 0; i--) {
            float[] b = bubbles.get(i); // across, start height, size, speed, when
            float age = (now - b[4] - bornAt) / 1000f;
            if (age < 0) continue;
            float y = b[1] - b[3] * age * dp, x = b[0] + (float) Math.sin(age * 7 + b[2]) * dp;
            if (y < top + b[2]) {
                bubbles.remove(i);
                continue;
            }
            paint.setColor(0x30FFFFFF);
            canvas.drawCircle(x, y, b[2], paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.4f * dp);
            paint.setColor(0x90FFFFFF);
            canvas.drawCircle(x, y, b[2], paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x - b[2] * 0.35f, y - b[2] * 0.35f, b[2] * 0.25f, paint);
        }
    }

    /** The top of the sand: sloping to a peak where it lands, or down to where it runs out, and never quite smooth. */
    private void sandSurface(int w, int h, float top) {
        float most = Math.min(1, (h - top) / (8 * dp));
        float over = 4 * dp;
        surface.rewind();
        surface.moveTo(-over, h + over);
        for (int i = 0; i < rough.length; i++) {
            float x = i / (rough.length - 1f), away = x - peak;
            float slope = 1 - 2.2f * (float) Math.sqrt(away * away + 0.004f);
            surface.lineTo((w + 2 * over) * x - over, top - (heap * slope + rough[i]) * most * dp);
        }
        surface.lineTo(w + over, h + over);
        surface.close();
    }

    private void drawPour(Canvas canvas, int w, int h) {
        if (metered()) {
            float half = (theme.pixels() ? 5 : METER_WIDTH / 2) * dp;
            pouring.draw(canvas, w / 2f, meterTop * dp,
                    (meterBottom - (meterBottom - meterTop) * shown) * dp, half * 0.7f);
        } else {
            boolean filled = style.fill && (theme.filled() || theme == Theme.LIGHT);
            float end = scene != null ? h * (1 - shown) - scene.above() : filled ? h * (1 - shown) : h;
            pouring.draw(canvas, w / 2f, 0, end, 2.5f * dp);
        }
        postInvalidateOnAnimation();
    }

    /** Warns from this volume in percent, or never if it's 0. */
    void setWarnAt(int warnAt) {
        this.warnAt = warnAt;
        invalidate();
    }

    private Snap only;

    /** For a thumbnail with nothing but this. */
    void setSnap(Snap only) { this.only = only; }

    /** Whether the warning comes with an emoji or a picture. */
    void setLoudPicture(boolean on) {
        loudPicture = on;
        invalidate();
    }

    /** The user's own picture that takes over the pill now, if any. */
    private Snap snap() {
        if (bare()) return null; // a picture needs the pill behind it
        if (slice >= 0 && only != null) return only;
        return muted ? muteStyle == MuteStyle.PICTURE ? Snap.MUTED : null : slice < 0 && loudPicture && loud() ? Snap.LOUD : null;
    }

    /** Only what's in a picture, no taller or wider than this. */
    private void drawSmall(Canvas canvas, Snap snap, float x, float y, float most) {
        Bitmap b = snap.load(from(snap));
        if (b == null) {
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(most * 0.8f);
            canvas.drawText(snap.sample, x, y - (paint.ascent() + paint.descent()) / 2f, paint);
            return;
        }
        Rect in = snap.inside(from(snap));
        float k = most / Math.max(in.width(), in.height()), w = in.width() * k / 2, h = in.height() * k / 2;
        snapped.set(x - w, y - h, x + w, y + h);
        canvas.drawBitmap(b, in, snapped, stamping);
    }

    private void drawSnap(Canvas canvas, Snap snap, float x) {
        Bitmap b = snap.load(from(snap));
        boolean icon = snap == Snap.ICON;
        float y = slice >= 0 ? slice : icon ? iconY() : tall / 2f;
        if (b == null) { // an example, until there is one
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize((slice >= 0 ? 20 : icon ? 28 : 34) * dp);
            canvas.drawText(snap.sample, x, y * dp - (paint.ascent() + paint.descent()) / 2f, paint);
            return;
        }
        Rect from = null;
        float w = (icon ? Snap.ICON_DP : WIDTH_DP) * dp, h = w * snap.height / snap.width;
        if (slice >= 0) { // only what's in it, as large as fits
            Rect in = snap.inside(from(snap));
            int most = Math.min(in.height(), in.width() * 3 / 2);
            from = new Rect(in.left, in.centerY() - most / 2, in.right, in.centerY() - most / 2 + most);
            h = 25 * dp;
            w = h * from.width() / from.height();
        } else if (!icon && snap.fills(getContext())) { // a taller pill cuts off its sides
            w *= tall / (float) HEIGHT_DP;
            h *= tall / (float) HEIGHT_DP;
        }
        snapped.set(x - w / 2, y * dp - h / 2, x + w / 2, y * dp + h / 2);
        canvas.save();
        if (slice < 0) canvas.clipPath(capsule);
        canvas.drawBitmap(b, from, snapped, stamping);
        canvas.restore();
    }

    private boolean loud() { return warnAt > 0 && !muted && target * 100 >= warnAt; }

    private LoudWarning heat() { return LoudWarning.at(target * 100); }

    // The color of the fill, meter or outline.
    private int levelTop() {
        return loud() ? heat().top : material() ? pour.color(true, theme == Theme.LIGHT) : theme == Theme.POCKET ? 0xFF56693A : theme.contrast() ? ink() : tint.top;
    }
    private int levelBottom() {
        return loud() ? heat().bottom : material() ? pour.color(false, theme == Theme.LIGHT) : theme == Theme.POCKET ? ink() : tint.bottom;
    }

    /** Whether the whole pill is in the color chosen for the word Mute. */
    private boolean colored() { return wordTinted() && !muteWordOnly; }

    /** The word Mute in a color, on a pill of that color or on its own. */
    private boolean wordTinted() { return muted && muteStyle == MuteStyle.WORD && muteTint != Tint.GRAY; }

    private boolean muteWordOnly;

    void setMuteWordOnly(boolean on) {
        muteWordOnly = on;
        invalidate();
    }

    private int mutePill() { return theme.pale() ? muteTint.lightMutePill : muteTint.mutePill; }

    /** What's behind everything else. */
    private int background() {
        if (colored()) return mutePill();
        if (loud()) return theme.pale() ? heat().lightPill : heat().pill;
        if (theme.filled() && tint == Tint.GRAY) return Theme.TILE;
        if (theme == Theme.POCKET && tint == Tint.GRAY) return 0xFFBDC2C6;
        if (theme == Theme.CONTRAST_LIGHT && tint == Tint.WHITE) return 0xFFFFFFFF;
        return reversed() || lightColored() ? LIGHT_FILL : theme.pill;
    }

    /** Whether it's the icon that's crossed out. */
    private boolean silenced() { return muted && muteStyle == MuteStyle.CROSSED && crossed == MuteStyle.Crossed.ICON && !bare(); }

    /** Or the number. */
    private boolean struck() { return muted && muteStyle == MuteStyle.CROSSED && !silenced() && !text.equals("Mute"); }

    /** Whether there's a road sign in the number's place. */
    private boolean signed() { return muted && pour == Pour.RACE && slice < 0; }

    /** The icon to show at the bottom. There has to be one to cross out. */
    private Icon icon() { return icon == Icon.NONE && silenced() ? Icon.ORIGINAL : icon; }

    private boolean circled() { return circle && icon().round(); }

    /** The color an icon can have to match this look, or 0 if there's none, or it would blend in. */
    static int match(Theme theme, Tint tint, Pour pour) {
        if (pour.scene() || (theme.pixels() && pour != Pour.NONE)) return 0;
        if (!theme.meterLike() && theme != Theme.OUTLINE && theme != Theme.BLOCKS) return 0;
        return pour == Pour.SAND || pour == Pour.WATER ? Tint.mix(pour.color(true, false), 0xFFFFFFFF, 0.2f) : tint.top;
    }

    private Context iconFrom; // whose picture the icon is

    void setIconFrom(Context c) {
        iconFrom = c;
        invalidate();
    }

    private Context from(Snap snap) { return snap == Snap.ICON && iconFrom != null ? iconFrom : getContext(); }

    void setSampleMatch(int color) {
        sampleMatch = color;
        invalidate();
    }

    private int iconInk(Icon icon) {
        if (iconCut && icon.matches()) return background();
        if (iconTint != Tint.GRAY && icon.matches() && !colored()) return own(iconTint);
        return iconMatches && icon.matches() ? matched() : ink();
    }

    private Tint textTint = Tint.GRAY, iconTint = Tint.GRAY; // colors of their own, or gray for none

    void setTextTint(Tint t) {
        textTint = t;
        invalidate();
    }

    void setIconTint(Tint t) {
        iconTint = t;
        invalidate();
    }

    private boolean iconCut;

    /** In the pill's own color, as if cut out of the level or the circle behind it. */
    void setIconCut(boolean on) {
        iconCut = on;
        invalidate();
    }

    /** A color of its own, darker on a pale pill so it can be read. */
    private int own(Tint t) { return theme.pale() ? t.bottom : t.top; }

    private boolean textMatches;

    /** Whether what's written is in the theme's color, where there is one. */
    void setTextMatches(boolean on) {
        textMatches = on;
        invalidate();
    }

    /** Not on the loud warning, where it would be red on red. */
    private int textInk() {
        if (onTag) return background(); // cut out of the tag
        if (bare()) return bareInk();
        if (inverted) return LIGHT_FILL;
        if (wordTinted() && muteWordOnly) return theme.pale() ? muteTint.bottom : muteTint.top;
        if (textTint != Tint.GRAY && !colored() && (slice >= 0 || !loud())) return own(textTint);
        return textMatches && (slice >= 0 || !loud()) ? matched() : ink();
    }

    /** On its own, it's over whatever is playing, so it's white unless there's a color to match or it's loud or muted. */
    private int bareInk() {
        if (loud()) return SLASH;
        if (colored()) return mutePill();
        if (wordTinted()) return muteTint.top;
        if (textTint != Tint.GRAY) return textTint.top;
        int color = textMatches ? matched() : 0;
        return color != 0 && color != ink() ? color : 0xFFFFFFFF;
    }

    private int matched() {
        if (colored()) return ink();
        if (slice >= 0 && sampleMatch != 0) return sampleMatch;
        int color = match(theme, tint, pour);
        if (color == 0) return ink();
        return theme == Theme.BLOCKS && muted ? MUTED_FRAME : loud() ? levelTop() : color;
    }

    private int button() {
        if (colored()) { // a shade away from the pill
            int c = mutePill();
            return theme.pale()
                    ? Color.rgb((Color.red(c) * 3 + 255) / 4, (Color.green(c) * 3 + 255) / 4, (Color.blue(c) * 3 + 255) / 4)
                    : Color.rgb(Color.red(c) * 3 / 4, Color.green(c) * 3 / 4, Color.blue(c) * 3 / 4);
        }
        if (loud()) return theme.pale() ? heat().lightButton : heat().button;
        if (theme == Theme.CONTRAST_LIGHT) return background();
        return theme == Theme.POCKET && tint == Tint.GRAY ? 0xFFA6ABB0 : theme.button;
    }

    /** Being muted is always written out, even if the volume isn't, unless the icon says it. */
    private boolean numbered() { return silenced() ? style.number && !text.equals("Mute") : style.number || muted; }

    private boolean metered() { return theme.column() && style.fill && !colored(); }


    /** While muted, volume is what it was before, or -1 if that's not known. */
    void set(Style style, int volume, int max, boolean muted) {
        this.style = style;
        if (last < 0 && came >= 0) last = Math.round(came * max);
        int before = last;
        came = -1;
        if ((rolls || flips) && slice < 0 && !muted && !this.muted && last >= 0 && last != volume) {
            rolledFrom = String.valueOf(last);
            rollsUp = volume > last;
            rolledAt = SystemClock.uptimeMillis();
        } else if (muted || last != volume) rolledFrom = null;
        if (sparkles && slice < 0 && !muted && last >= 0 && volume >= 0 && last / 10 != volume / 10) sparkle();
        last = muted ? -1 : volume;
        this.muted = muted;
        if (!muted || (muteStyle == MuteStyle.CROSSED && volume >= 0)) text = String.valueOf(volume);
        else text = muteStyle == MuteStyle.ZERO ? "0" : "Mute";
        target = muted || max <= 0 ? 0 : Math.min(1f, volume / (float) max);
        turnTo(target, before >= 0 && max > 0 ? Math.min(1f, before / (float) max) : target, !muted && before >= 0 && before != volume);
        if (shown < 0) shown = target; // no sweep up from zero when the pill opens
        setContentDescription(muted ? "Mute" : text);
        invalidate();
    }

    /** A volume for a thumbnail. Those only show the middle of the pill, so that's where the level is. */
    void setSample(Style style, boolean muted) {
        set(style, 50, 100, muted);
        if (text.equals("50")) text = "33";
        invalidate();
    }

    void setCircle(boolean on) {
        circle = on;
        invalidate();
    }

    void setIconMatches(boolean on) {
        iconMatches = on;
        invalidate();
    }

    void setLook(Icon icon, Format format, Modes modes) {
        this.modes = modes;
        this.icon = icon;
        this.format = format;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        texture = null;
        shape();
    }

    /** The pill's outline. */
    private void shape() {
        float w = getWidth(), h = slice < 0 ? getHeight() : tall * dp;
        capsule.reset();
        if (w <= 0) return;
        if (theme == Theme.POCKET) Pixels.box(capsule, w, h, 0, CELL * dp, 3);
        else if (pixelated()) Pixels.pill(capsule, w, h, 0, CELL * dp);
        else capsule.addRoundRect(0, 0, w, h, w / 2f, w / 2f, Path.Direction.CW);
    }

    /** The stepped border of an 8-bit theme, with the pill's color inside it. */
    private void drawFrame(Canvas canvas, int w, int h) {
        boolean pocket = theme == Theme.POCKET;
        if (slice >= 0) { // a thumbnail has its own frame
            canvas.drawColor(background());
            return;
        }
        paint.setColor(pocket ? ink() : theme.pill);
        canvas.drawPath(capsule, paint);
        if (!pocket) {
            Pixels.pill(surface, w, h, CELL * dp, CELL * dp);
            paint.setColor(muted ? MUTED_FRAME : levelTop());
            canvas.drawPath(surface, paint);
            Pixels.pill(surface, w, h, 3 * CELL * dp, CELL * dp);
        } else {
            Pixels.box(surface, w, h, 2 * CELL * dp, CELL * dp, 2);
        }
        paint.setColor(background());
        canvas.drawPath(surface, paint);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.save();
        int w = getWidth(), h = getHeight();
        if (slice >= 0) {
            canvas.translate(0, h / 2f - middle() * dp);
            h = Math.round(tall * dp);
        }
        float left = target - shown;
        boolean landed = SystemClock.uptimeMillis() >= landsAt;
        if (landed && splashes) {
            splashes = false;
            stirUp(true);
        }
        if (left > 0 && !landed) { // it can't rise until what's poured gets there
            postInvalidateOnAnimation();
        } else if (scene != null) {
            shown = scene.step(shown, target, sceneTime());
        } else if (Math.abs(left) * h > 0.5f) {
            shown += left * (pour != Pour.NONE ? 0.09f : 0.25f);
            postInvalidateOnAnimation();
        } else {
            shown = target;
        }
        if (bare()) { // nothing of the pill at all, so the TV's own shows
            drawBare(canvas);
            canvas.restore();
            return;
        }
        if (theme.pixels()) {
            drawFrame(canvas, w, h);
        } else {
            paint.setColor(background());
            canvas.drawPath(capsule, paint);
        }
        Snap snap = snap();
        if (snap == Snap.MUTED || (slice >= 0 && snap != null)) { // nothing else to see
            drawSnap(canvas, snap, w / 2f);
            canvas.restore();
            if (scene != null) postInvalidateOnAnimation(); // or it would be late when the sound's back
            return;
        }
        if (scene != null) {
            canvas.save();
            canvas.clipPath(capsule);
            scene.muted = muted;
            scene.goal = target;
            scene.clear = topped;
            Icon below = icon();
            scene.foot = below == Icon.NONE ? 5 : tall - iconY() + (circled() || below == Icon.PICTURE ? 20 : below == Icon.SONOS || below == Icon.SONOS_TEXT ? split(iconText()) > 0 ? 13 : 8 : 13);
            scene.draw(canvas, shown, sceneTime(), levelTop(), colored() || loud());
            canvas.restore();
            lastScene = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        } else if (theme.edged() && !colored()) drawEdge(canvas, w, h);
        else if (!colored() && style.fill && !theme.column()) drawFill(canvas, w, h);
        if (pouring.running() && !metered()) drawPour(canvas, w, h);
        if (tubes.running()) {
            tubes.draw(canvas, outlineLevel());
            postInvalidateOnAnimation();
        }
        if (snap != null) { // with the number, but not the rest
            drawSnap(canvas, snap, w / 2f);
            numberY = slide(numberY, NUMBER_LOUD_Y);
            formatShift = modesY = meterTop = meterBottom = Float.NaN;
            if (numbered()) drawNumber(canvas, w / 2f);
            breatheOver(canvas);
            canvas.restore();
            return;
        }
        if (inCells()) drawIconInCells(canvas, w / 2f);
        else drawWholeIcon(canvas, w / 2f);
        if (iconMoves()) postInvalidateOnAnimation();
        arrange();
        numberY = slide(numberY, numberSpot);
        formatShift = slide(formatShift, formatSpot);
        modesY = slide(modesY, modesSpot);
        meterTop = slide(meterTop, meterTopSpot);
        meterBottom = slide(meterBottom, meterBottomSpot);
        boolean metered = metered();
        boolean beside = metered && slice >= 0; // a thumbnail is too short to stack them
        if (metered) drawMeter(canvas, beside ? w * 0.78f : w / 2f);
        if (metered && pouring.running()) drawPour(canvas, w, h);
        if (numbered() && !riding()) drawNumber(canvas, beside ? w * 0.4f : w / 2f);
        if (numbered() && !riding() && clashes() && style.fill && shown > 0) {
            // The number is the level's own color, so where the level reaches it, it's white instead.
            canvas.save();
            canvas.clipRect(0, h * (1 - shown), w, h);
            inverted = true;
            drawNumber(canvas, beside ? w * 0.4f : w / 2f);
            inverted = false;
            canvas.restore();
        }
        if (!format.text.isEmpty()) {
            canvas.save();
            canvas.translate(0, formatShift * dp);
            drawFormat(canvas, w / 2f);
            canvas.restore();
        }
        if (modes.any()) drawModes(canvas, w / 2f);
        if (numbered() && riding()) drawRiding(canvas, w);
        breatheOver(canvas);
        canvas.restore();
    }

    /** Moving number: the number rides on top of the level, in a small tag, unless it's muted or loud. */
    private boolean riding() { return theme == Theme.MOVING && style.fill && !muted && !colored() && snap() == null && pour == Pour.NONE; }

    private boolean onTag; // while the number is written on its tag

    /** The tag at the level's top, kept clear of the pill's ends and the icon, with the number on it. */
    private void drawRiding(Canvas canvas, int w) {
        float number = numberSize() * 0.72f, half = number / 2 + 7;
        Icon icon = icon();
        float lowest = (icon == Icon.NONE ? tall - 12 : iconY() - (circled() || icon == Icon.PICTURE ? 18 : 14)) - half;
        float y = Math.max(6 + half, Math.min(lowest, tall * (1 - shown)));
        numberY = y;
        float in = slice >= 0 ? 3 * dp : 6 * dp, top = (y - half) * dp, bottom = (y + half) * dp, round = half * dp;
        paint.setColor(textInk());
        canvas.drawRoundRect(in, top, w - in, bottom, round, round, paint);
        onTag = true;
        drawNumber(canvas, w / 2f);
        onTag = false;
        if (shown != target) postInvalidateOnAnimation();
    }

    private boolean breathing;

    /** While muted, everything on the pill slowly fades toward the pill's color and back. The pill itself stays solid, so the TV's own never shows through. */
    void setBreathing(boolean on) {
        breathing = on;
        invalidate();
    }

    private void breatheOver(Canvas canvas) {
        if (!breathing || slice >= 0) return;
        float t = (SystemClock.uptimeMillis() % 3200) / 3200f, deep = 0.6f * (0.5f - 0.5f * (float) Math.cos(2 * Math.PI * t));
        int was = paint.getColor();
        paint.setColor(background());
        paint.setAlpha(Math.round(255 * deep));
        canvas.drawPath(capsule, paint);
        paint.setColor(was);
        postInvalidateOnAnimation();
    }

    /**
     * Only the number, at the top or in the middle of the TV's own pill, or to the left, above or below it. Nothing else is
     * drawn, in the settings' preview too, as TVs' own pills all look different.
     */
    private void drawBare(Canvas canvas) {
        float w = getWidth();
        float size = numberSize(), half = size * 0.36f; // the digits' height is about 0.72 of the size
        float x = w / 2f, gap = Beside.GAP_DP;
        if (beside == Beside.TOP) numberY = NUMBER_ON_TOP_Y;
        else if (beside == Beside.MIDDLE) numberY = tall / 2f;
        else if (beside == Beside.ABOVE) numberY = -gap - half;
        else if (beside == Beside.BELOW) numberY = tall + gap + half;
        else {
            numberY = tall / 2f;
            paint.setTextSize(size * dp);
            float wide = Math.min(paint.measureText(text), BARE_ROOM * scale * dp);
            x = -gap * dp - wide / 2;
        }
        drawNumber(canvas, x);
    }

    /** Decides where the number, format and mode icons go, depending on which of them are showing. */
    private void arrange() {
        boolean formatted = !format.text.isEmpty();
        meterTopSpot = NUMBER_Y - 11; // for the thumbnail
        meterBottomSpot = NUMBER_Y + 11;
        if (slice >= 0) { // where the thumbnails expect them
            numberSpot = formatted ? modes.any() ? NUMBER_WITH_BOTH_Y : RAISED_NUMBER_Y
                    : modes.any() ? NUMBER_WITH_MODES_Y : NUMBER_Y;
            formatSpot = !formatted ? Float.NaN : modes.any() ? FORMAT_SHIFT : 0;
            modesSpot = !modes.any() ? Float.NaN : formatted ? MODES_BELOW_FORMAT_Y : MODES_Y;
            return;
        }
        Icon icon = icon();
        // Share the free space, from the pill's top down to the icon or the pill's end.
        float top = theme.meterLike() ? 8 : theme == Theme.POCKET ? 6 : 12;
        float bottom = icon == Icon.NONE ? tall - 10 : iconY() - (circled() || icon == Icon.PICTURE ? 18 : icon == Icon.SONOS || icon == Icon.SONOS_TEXT ? split(iconText()) > 0 ? 11 : 6 : 14);
        boolean flowing = numbered() && !riding(); // a riding number goes with the level, not in the line-up
        float number = flowing ? numberSize() * 0.72f : 0, mode = modes.any() ? MODE_SIZE : 0;
        float formatTop = formatTop(), tall = formatted ? formatBottom() - formatTop : 0;
        boolean metered = metered();
        int count = (flowing ? 1 : 0) + (formatted ? 1 : 0) + (modes.any() ? 1 : 0) + (metered ? 1 : 0);
        float room = bottom - top - number - tall - mode;
        // A meter takes up whatever the gaps don't need.
        // Two or more, counting the icon, go from end to end: the first at the top, the last down by the icon
        // or the pill's end, and the rest evenly between. One alone sits in the middle.
        int things = count + (icon != Icon.NONE ? 1 : 0);
        boolean spread = !metered && count > 0 && things >= 2;
        if (spread && icon != Icon.NONE) {
            // As far from the top as the icon is from the bottom, so it looks balanced. A small one, like the Sonos
            // logo, sits higher above the end than a speaker does.
            float below = circled() || icon == Icon.PICTURE ? 18 : icon == Icon.SONOS || icon == Icon.SONOS_TEXT ? split(iconText()) > 0 ? 9 : 4 : 12;
            // Meter keeps the place it has with its meter, so the word doesn't move when the meter goes, as on a colored mute.
            float even = theme.meterLike() ? top + METER_GAP : Math.min(22, this.tall - iconY() - below);
            if (even > top) {
                room -= even - top;
                top = even;
            }
        }
        float gap = metered ? METER_GAP : spread ? room / (things - 1) : room / (count + 1);
        float meter = metered ? room - gap * (count + 1) : 0;
        boolean onTop = over();
        if (onTop) gap = 5;
        if (pour == Pour.RACE && numbered()) number = pixelsTall();
        if (signed()) number = SIGN;
        float y = !onTop ? spread ? top : top + gap : signed() ? 8 : numbered() ? Math.max(9, (pour == Pour.RACE ? NUMBER_ON_TOP_Y : NUMBER_OVER_Y) - number / 2) : 16;
        numberSpot = formatSpot = modesSpot = Float.NaN;
        if (flowing) {
            numberSpot = y + number / 2;
            y += number + gap;
        }
        if (metered) {
            meterTopSpot = y;
            meterBottomSpot = y + meter;
            y += meter + gap;
        }
        if (formatted) {
            formatSpot = y - formatTop;
            y += tall + gap;
        }
        if (modes.any()) {
            modesSpot = y + mode / 2;
            y += mode + gap;
        }
        topped = count > 0 ? y - 3 : 6;
    }

    // The edges of what drawFormat draws, in dp from the pill's top.
    private float formatTop() {
        if (format.full) return format.text.equals("Atmos") ? 95.4f : 94.8f;
        return format.dolby ? 91 : format.text.contains("\n") ? 96.5f : 101;
    }

    private float formatBottom() {
        if (format.full) return format.text.equals("Atmos") ? 108.6f : 112.3f;
        return format.dolby ? 116 : format.text.contains("\n") ? 112 : 107;
    }

    /** Moves partway to a new spot, or straight there if it wasn't showing (NaN) before. */
    private float slide(float from, float to) {
        if (Float.isNaN(from) || Float.isNaN(to) || Math.abs(to - from) <= 0.25f) return to;
        postInvalidateOnAnimation();
        return from + (to - from) * 0.25f;
    }

    /** Night Sound and Speech Enhancement, side by side and close together, plain like the other icons. */
    private void drawModes(Canvas canvas, float x) {
        boolean both = modes.night && modes.speech;
        float apart = both ? (MODE_SIZE + 3) / 2 * dp : 0; // 3dp between them
        int ink = ink();
        if (modes.night) picture(canvas, R.drawable.night, x - apart, modesY, MODE_SIZE, fading(flash.night, ink));
        if (modes.speech) picture(canvas, R.drawable.speech, x + apart, modesY, MODE_SIZE, fading(flash.speech, ink));
    }

    private Modes flash = Modes.NONE; // shown only for a moment, as it was just turned on
    private long flashGoesAt;
    static final long FLASH_MS = 2500, FADE_MS = 700;

    /** Shows these for a moment and then fades them, as they were just turned on but aren't kept on the pill. */
    void setFlash(Modes just) {
        flash = just;
        flashGoesAt = SystemClock.uptimeMillis() + FLASH_MS;
        invalidate();
    }

    private int fading(boolean flashed, int color) {
        if (!flashed) return color;
        long left = flashGoesAt - SystemClock.uptimeMillis();
        if (left <= 0) return color & 0x00FFFFFF;
        postInvalidateOnAnimation();
        if (left >= FADE_MS) return color;
        return (color & 0x00FFFFFF) | (Math.round(((color >>> 24) & 0xFF) * left / (float) FADE_MS) << 24);
    }

    private void drawFill(Canvas canvas, int w, int h) {
        float top = h * (1 - shown);
        if (pour == Pour.WATER) {
            drawWater(canvas, w, h, top);
            return;
        }
        canvas.save();
        boolean falling = pouring.running() && SystemClock.uptimeMillis() >= landsAt, draining = SystemClock.uptimeMillis() < drainsUntil;
        float heaped = falling ? 6.5f : draining ? -7 : rest;
        if (Math.abs(heaped - heap) > 0.1f || falling || draining) postInvalidateOnAnimation();
        heap += (heaped - heap) * 0.1f;
        if (pour == Pour.SAND || pour == Pour.COLOR) {
            sandSurface(w, h, top);
            canvas.clipPath(surface);
        } else {
            canvas.clipRect(0, top, w, h);
        }
        paintLevel(top, h);
        canvas.drawPath(capsule, paint);
        paint.setShader(null);
        if (pour == Pour.SAND) { // the top grains catch the light
            canvas.clipPath(capsule);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f * dp);
            paint.setColor(0x40FFF6DC);
            canvas.drawPath(surface, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        canvas.restore();
    }

    /** A border that lights up to the volume's height. */
    private void drawEdge(Canvas canvas, int w, int h) {
        float in = EDGE * dp / 2, round = w / 2f - in, first = in, last = h - in;
        if (slice >= 0) { // around the thumbnail, just inside its frame
            in += dp;
            round = Tile.ROUND_DP * dp - in;
            first = middle() * dp - getHeight() / 2f + in;
            last = middle() * dp + getHeight() / 2f - in;
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(EDGE * dp);
        paint.setColor(theme.contrast() ? 0xFF8A8D93 : TRACK);
        canvas.drawRoundRect(in, first, w - in, last, round, round, paint);
        if (style.fill) {
            canvas.save();
            canvas.clipRect(0, h * (1 - shown), w, h);
            paint.setColor(levelTop());
            if (pour == Pour.SAND && !loud()) paint.setShader(sandTexture());
            else gradient(first, last);
            canvas.drawRoundRect(in, first, w - in, last, round, round, paint);
            paint.setShader(null);
            canvas.restore();
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawMeter(Canvas canvas, float x) {
        if (theme.pixels()) {
            drawColumn(canvas, x);
            return;
        }
        if (theme == Theme.SLIDER) {
            drawSlider(canvas, x);
            return;
        }
        float half = METER_WIDTH / 2 * dp, top = meterTop * dp, bottom = meterBottom * dp;
        paint.setColor(TRACK);
        canvas.drawRoundRect(x - half, top, x + half, bottom, half, half, paint);
        if (shown <= 0) return;
        paint.setColor(levelTop());
        if (pour == Pour.SAND && !loud()) paint.setShader(sandTexture());
        else gradient(top, bottom);
        float full = Math.max(2 * half, (bottom - top) * shown); // never shorter than its round ends
        canvas.drawRoundRect(x - half, bottom - full, x + half, bottom, half, half, paint);
        paint.setShader(null);
    }

    /** Slider: a thin track, the level's color below a round knob and the track's gray above it. */
    private void drawSlider(Canvas canvas, float x) {
        float knob = (slice >= 0 ? 4 : 7.5f) * dp, half = (slice >= 0 ? 1 : 2) * dp;
        float top = meterTop * dp + knob, bottom = meterBottom * dp - knob, y = bottom - (bottom - top) * Math.max(0, shown);
        paint.setColor(TRACK);
        canvas.drawRoundRect(x - half, top - knob / 2, x + half, bottom + knob / 2, half, half, paint);
        if (shown > 0) {
            paint.setColor(levelTop());
            gradient(y, bottom);
            canvas.drawRoundRect(x - half, y, x + half, bottom + knob / 2, half, half, paint);
            paint.setShader(null);
        }
        paint.setColor(shown > 0 ? ink() : TRACK);
        canvas.drawCircle(x, y, knob, paint);
    }

    /** The level of an 8-bit theme: a stack of blocks, or a striped bar in a frame. */
    private void drawColumn(Canvas canvas, float x) {
        boolean small = slice >= 0;
        float half = (small ? 5 : 12) * dp, top = Math.round(meterTop * dp), bottom = Math.round(meterBottom * dp), line = small ? dp : CELL * dp;
        paint.setAntiAlias(false);
        if (theme == Theme.BLOCKS) {
            // Small blocks, and the top one fills up a pixel row at a time, so each press shows.
            int count = Math.max(3, Math.min(small ? 4 : 99, Math.round((bottom - top) / (7 * dp))));
            float each = (bottom - top + line) / count, exact = Math.max(0, shown) * count;
            int lit = shown <= 0 ? 0 : Math.max(1, (int) Math.ceil(exact - 0.001f));
            float part = small ? 1 : exact - (lit - 1); // how much of the top lit one is filled
            for (int i = 0; i < count; i++) {
                float to = Math.round(bottom - i * each), from = Math.round(bottom - (i + 1) * each + line);
                paint.setColor(theme.button);
                canvas.drawRect(x - half, from, x + half, to, paint);
                if (i >= lit) continue;
                if (i == lit - 1 && part < 1) from = to - Math.max(line, Math.round((to - from) * part / line) * line); // whole pixel rows
                paint.setColor(Tint.mix(levelBottom(), 0xFF000000, 0.15f));
                canvas.drawRect(x - half, from, x + half, to, paint);
                float edge = Math.min(line, (to - from) / 3);
                paint.setColor(levelTop());
                canvas.drawRect(x - half, from, x + half, to - edge, paint);
                paint.setColor(Tint.mix(levelTop(), 0xFFFFFFFF, 0.6f)); // it's lit from above
                canvas.drawRect(x - half, from, x + half - edge, from + edge, paint);
            }
        } else {
            half += small ? 0 : 2 * dp;
            paint.setColor(ink());
            canvas.drawRect(x - half, top, x + half, bottom, paint);
            paint.setColor(background());
            canvas.drawRect(x - half + line, top + line, x + half - line, bottom - line, paint);
            float in = small ? line : 2 * line, room = bottom - top - 2 * in;
            // Like a real LCD, rows turn on and off at the top, and the lit ones below never move.
            // So the stripes are counted from the bottom, and the level goes up and down a whole row at a time.
            float floor = bottom - in, from = Math.max(top + in, floor - Math.round(room * shown / line) * line);
            if (shown > 0 && from < floor) {
                paint.setColor(levelTop());
                canvas.drawRect(x - half + in, from, x + half - in, floor, paint);
                paint.setColor(levelBottom());
                for (float y = floor - line; y + line > from; y -= 2 * line) {
                    canvas.drawRect(x - half + in, Math.max(from, y), x + half - in, y + line, paint);
                }
            }
        }
        paint.setAntiAlias(true);
    }

    // The speaker's waves, which pulse with the volume.
    private static final float TURN_MS = 420;
    private boolean iconStill;
    private float dial = -1, innerFrom = 1, outerFrom = 1; // the level it goes to, and the waves' sizes before
    private int way; // 1 for louder, -1 for quieter
    private boolean pulses;
    private long turnedAt = -10000;

    /** Keeps the icon from moving, for quiet nights. */
    void setIconStill(boolean on) { iconStill = on; }

    private void turnTo(float level, float before, boolean changed) {
        if (slice >= 0) return;
        if (dial < 0) dial = before;
        if (level == dial) return;
        innerFrom = pulse(0);
        outerFrom = pulse(1);
        way = level > dial ? 1 : level < dial ? -1 : 0;
        dial = level;
        pulses = changed && !muted;
        turnedAt = SystemClock.uptimeMillis();
    }

    /** How far along the last change is, from 0 to 1. */
    private float turning() { return iconStill ? 1 : Math.min(1, (SystemClock.uptimeMillis() - turnedAt) / TURN_MS); }

    private boolean iconMoves() { return slice < 0 && turning() < 1 && icon().moves(); }

    /** The size of a wave. They swell one after the other from the speaker out when it's louder, and shrink back in when it's quieter. */
    private float pulse(int wave) {
        float t = turning();
        if (t >= 1 || slice >= 0) return 1;
        float late = way > 0 ? wave == 1 ? 0.3f : 0 : wave == 0 ? 0.15f : 0, own = Math.max(0, Math.min(1, (t - late) / 0.7f));
        float size = 1 + ((wave == 0 ? innerFrom : outerFrom) - 1) * (1 - t) * (1 - t);
        if (pulses) size += (way > 0 ? 0.28f : wave == 0 ? -0.42f : -0.3f) * (float) Math.sin(Math.PI * own);
        size = Math.max(0.55f, Math.min(1.3f, size));
        return wave == 0 ? size : Math.max(size, 0.31f + 0.51f * pulse(0)); // or they'd run into each other
    }

    private static final float ROLL_MS = 260;
    private boolean rolls, rollsUp;
    private String rolledFrom; // what the number was before, while it rolls
    private long rolledAt;
    private int last = -1; // the last volume that was written, if any
    private float came = -1; // the one from before the pill opened, from 0 to 1

    static boolean rolls(Context c) { return Style.prefs(c).getBoolean("roll_number", false); }

    static void saveRolls(Context c, boolean on) { Style.prefs(c).edit().putBoolean("roll_number", on).apply(); }

    void setRolls(boolean on) {
        rolls = on;
        if (!on && !flips) rolledFrom = null;
    }

    // Flip the number: like a split-flap board, the top half of the old number folds down over the new one.
    private static final float FLIP_MS = 340;
    private boolean flips;

    static boolean flips(Context c) { return Style.prefs(c).getBoolean("flip_number", false); }

    static void saveFlips(Context c, boolean on) { Style.prefs(c).edit().putBoolean("flip_number", on).apply(); }

    void setFlips(boolean on) {
        flips = on;
        if (!on && !rolls) rolledFrom = null;
    }

    // Sparkle on tens: a few small stars fly out from the number when the volume passes 10, 20, 30 and so on.
    private static final float SPARKLE_MS = 650;
    private boolean sparkles;
    private long sparkledAt = -10000;
    private final float[] sparks = new float[12]; // angle and speed, for each of six

    static boolean sparkles(Context c) { return Style.prefs(c).getBoolean("sparkle_tens", false); }

    static void saveSparkles(Context c, boolean on) { Style.prefs(c).edit().putBoolean("sparkle_tens", on).apply(); }

    void setSparkles(boolean on) { sparkles = on; }

    private void sparkle() {
        sparkledAt = SystemClock.uptimeMillis();
        for (int i = 0; i < 6; i++) {
            sparks[2 * i] = (float) (i * Math.PI / 3 + random.nextFloat() * 0.8f);
            sparks[2 * i + 1] = 0.7f + 0.6f * random.nextFloat();
        }
    }

    private void drawSparkles(Canvas canvas, float x) {
        float t = (SystemClock.uptimeMillis() - sparkledAt) / SPARKLE_MS;
        if (t >= 1 || Float.isNaN(numberY)) return;
        float y = numberY * dp, reach = numberSize() * 0.9f * dp;
        int was = paint.getColor();
        for (int i = 0; i < 6; i++) {
            float a = sparks[2 * i], go = reach * sparks[2 * i + 1] * (1 - (1 - t) * (1 - t));
            float sx = x + (float) Math.cos(a) * go * 0.7f, sy = y + (float) Math.sin(a) * go, r = (1 - t) * 3.2f * dp;
            paint.setColor(Tint.mix(0xFFFFFFFF, textInk(), 0.3f));
            paint.setAlpha(Math.round(255 * (1 - t)));
            Path star = new Path(); // four points, like a glint
            star.moveTo(sx, sy - 2 * r);
            star.lineTo(sx + r * 0.35f, sy - r * 0.35f);
            star.lineTo(sx + 2 * r, sy);
            star.lineTo(sx + r * 0.35f, sy + r * 0.35f);
            star.lineTo(sx, sy + 2 * r);
            star.lineTo(sx - r * 0.35f, sy + r * 0.35f);
            star.lineTo(sx - 2 * r, sy);
            star.lineTo(sx - r * 0.35f, sy - r * 0.35f);
            star.close();
            canvas.drawPath(star, paint);
        }
        paint.setColor(was);
        postInvalidateOnAnimation();
    }

    /** The old number's top half folds down over the new one, and the new one's bottom half follows, as on a split-flap board. */
    private void drawFlip(Canvas canvas, float x) {
        float t = (SystemClock.uptimeMillis() - rolledAt) / FLIP_MS;
        if (t >= 1) {
            rolledFrom = null;
            writeNumber(canvas, x);
            return;
        }
        float half = numberSize() * 0.55f * dp, y = numberY * dp, same = stays(x);
        float start = bare() ? -10 * getWidth() : 0, end = bare() ? 10 * getWidth() : getWidth(), from = same > 0 ? same : start;
        String now = text, old = rolledFrom;
        if (same > 0) { // the digits that stay, as they are
            canvas.save();
            canvas.clipRect(start, y - 2 * half, same, y + 2 * half);
            writeNumber(canvas, x);
            canvas.restore();
        }
        // Behind the flap: the new number's top half, and the old one's bottom half.
        canvas.save();
        canvas.clipRect(from, y - 2 * half, end, y);
        writeNumber(canvas, x);
        canvas.restore();
        canvas.save();
        canvas.clipRect(from, y, end, y + 2 * half);
        text = old;
        writeNumber(canvas, x);
        canvas.restore();
        // The flap, squashed as it turns: the old top half going down, then the new bottom half coming down.
        float turn = (float) Math.cos(Math.PI * t), squash = Math.max(0.02f, Math.abs(turn));
        canvas.save();
        if (turn >= 0) {
            canvas.clipRect(from, y - 2 * half, end, y);
            text = old;
        } else {
            canvas.clipRect(from, y, end, y + 2 * half);
            text = now;
        }
        canvas.scale(1, squash, 0, y);
        writeNumber(canvas, x);
        canvas.restore();
        text = now;
        postInvalidateOnAnimation();
    }

    /** Comes before set(), for a pill that's only just opening. */
    void cameFrom(float level) { came = level; }

    /** The number, or while it rolls like a car's odometer, the old one and the new one: up when it's louder. */
    private void drawNumber(Canvas canvas, float x) {
        if (sparkles && slice < 0) drawSparkles(canvas, x);
        if (flips && rolledFrom != null && !muted) {
            drawFlip(canvas, x);
            return;
        }
        float t = rolledFrom == null || muted ? 1 : (SystemClock.uptimeMillis() - rolledAt) / ROLL_MS;
        if (t >= 1) {
            rolledFrom = null;
            writeNumber(canvas, x);
            return;
        }
        t = 1 - (1 - t) * (1 - t);
        float half = numberSize() * 0.55f * dp, y = numberY * dp, way = (rollsUp ? 2 : -2) * half, same = stays(x);
        // On its own, the number can be outside the pill's bounds.
        float start = bare() ? -10 * getWidth() : 0, end = bare() ? 10 * getWidth() : getWidth();
        String now = text;
        if (same > 0) {
            canvas.save();
            canvas.clipRect(start, y - 2 * half, same, y + 2 * half);
            writeNumber(canvas, x);
            canvas.restore();
        }
        canvas.save();
        canvas.clipRect(same > 0 ? same : start, y - half, end, y + half);
        canvas.translate(0, way * (1 - t));
        writeNumber(canvas, x);
        canvas.translate(0, -way);
        text = rolledFrom;
        writeNumber(canvas, x);
        text = now;
        canvas.restore();
        postInvalidateOnAnimation();
    }

    /** Where the digits that change start, if those before them can stay where they are, or 0. All of the regular font's are as wide. */
    private float stays(float x) {
        if (font() != NumberFont.REGULAR || numberGrows || text.length() != rolledFrom.length()) return 0;
        int i = 0;
        while (i < text.length() - 1 && text.charAt(i) == rolledFrom.charAt(i)) i++;
        paint.setTextSize(numberSize() * dp);
        float wide = paint.measureText(text);
        return i == 0 || wide > (WIDTH_DP - 10) * dp ? 0 : x - wide / 2 + paint.measureText(text, 0, i);
    }

    /** The number, shrunk if it's too wide, like 100 or Mute. */
    private void writeNumber(Canvas canvas, float x) {
        if (signed()) {
            Pixels.noSound(canvas, x, numberY * dp, SIGN * dp, paint);
            return;
        }
        NumberFont font = font();
        if (font == NumberFont.PIXELS && Pixels.knows(text)) {
            paint.setColor(numberInk());
            float tall = slice >= 0 ? 12 : pixelsTall();
            if (shaded() && pour != Pour.RACE) paint.setShadowLayer(2 * dp, 0, 0.5f * dp, 0xD0000000);
            float wide = Pixels.write(canvas, text, x, numberY * dp, tall * dp, (slice >= 0 ? 24 : (pour == Pour.RACE ? 28 : 34) * scale) * dp, paint);
            paint.clearShadowLayer();
            if (struck()) slash(canvas, x, wide / 2 + 2 * dp, tall * 0.6f * dp);
            return;
        }
        float size = numberSize(), room = (bare() ? BARE_ROOM : WIDTH_DP - (numberGrows && !muted ? 8 : 10)) * scale * dp;
        if (font.drawn() && Digits.knows(text)) {
            float tall = (slice >= 0 ? 12 : size * 0.72f) * dp;
            Path p = Digits.write(font, text, x, numberY * dp, tall, slice >= 0 ? 24 * dp : room, numberGrows && !muted);
            p.computeBounds(snapped, true);
            paint.setColor(numberInk());
            if (shaded()) paint.setShadowLayer(2 * dp, 0, 0.5f * dp, 0xD0000000);
            canvas.drawPath(p, paint);
            paint.clearShadowLayer();
            if (struck()) slash(canvas, x, snapped.width() / 2 + 2 * dp, tall * 0.6f);
            return;
        }
        paint.setTextSize(size * dp);
        float wide = paint.measureText(text);
        if (wide > room) {
            // A growing number gets narrower instead, so that 100 isn't smaller than 98.
            if (numberGrows && !muted) paint.setTextScaleX(room / wide);
            else size *= room / wide;
        }
        line(canvas, text, x, numberY, size, numberInk());
        paint.setTextScaleX(1);
        if (struck()) {
            slash(canvas, x, Math.min(wide, room) / 2 + 2 * dp, size * 0.42f * dp);
        }
    }

    private boolean named() { return icon() == Icon.SONOS || icon() == Icon.SONOS_TEXT; }

    /** What the number will be again stays, but fainter, while the icon is crossed out. */
    private int numberInk() {
        int color = pour == Pour.RACE ? 0xFFFFFFFF : textInk(); // the road is as dark in every theme
        return silenced() ? (color & 0xFFFFFF) | 0x73000000 : color;
    }

    /** A red line through the number's spot, reaching this far across and up from its middle. */
    private void slash(Canvas canvas, float x, float across, float up) { slash(canvas, x, numberY * dp, across, up, background()); }

    /** And through the icon, wherever that is. */
    private void slashIcon(Canvas canvas, float x) {
        Icon what = icon();
        boolean two = named() && split(iconText()) > 0;
        float across = named() ? 17 : what == Icon.SOUNDBAR ? 15 : circled() || what == Icon.PICTURE ? 13 : 12;
        float up = named() ? two ? 11 : 7 : what == Icon.SOUNDBAR ? 9 : circled() || what == Icon.PICTURE ? 13 : 12;
        slash(canvas, x, iconY() * dp, across * dp, up * dp, circled() ? button() : background());
    }

    private void slash(Canvas canvas, float x, float y, float across, float up, int behind) {
        float thin = slice >= 0 ? 1 : CROSSED;
        paint.setStrokeCap(Paint.Cap.ROUND);
        // A gap in the pill's color keeps the slash clear of what it crosses.
        for (int i = 0; i < 2; i++) {
            paint.setColor(i == 0 ? behind : SLASH);
            paint.setStrokeWidth((i == 0 ? 5 : 2.5f) * thin * dp);
            canvas.drawLine(x - across, y + up, x + across, y - up, paint);
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    /** Draws the original speaker or the soundbar, with real holes for what's behind it to show through. */
    private void drawOpen(Canvas canvas, float x, boolean bar) {
        float y = iconY() * dp;
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        if (bar) {
            p.addRoundRect(x - 14 * dp, y - 3.5f * dp, x + 14 * dp, y + 3.5f * dp, 3.5f * dp, 3.5f * dp, Path.Direction.CW);
            for (int i = -3; i <= 3; i++) p.addCircle(x + 3 * i * dp, y, 0.55f * dp, Path.Direction.CW);
        } else {
            p.addRoundRect(x - 8 * dp, y - 10 * dp, x + 8 * dp, y + 10 * dp, 2 * dp, 2 * dp, Path.Direction.CW);
            p.addCircle(x, y - 5.3f * dp, 1.7f * dp, Path.Direction.CW);
            p.addCircle(x, y + 3 * dp, 4.05f * dp, Path.Direction.CW);
            p.addCircle(x, y + 3 * dp, 2.75f * dp, Path.Direction.CW);
        }
        if (shaded()) paint.setShadowLayer(2 * dp, 0, 0.5f * dp, 0xD0000000); // like the text's
        canvas.drawPath(p, paint);
        paint.clearShadowLayer();
    }

    /** The icon with its circle and its slash for mute. */
    private void drawWholeIcon(Canvas canvas, float x) {
        if (circled()) {
            paint.setColor(button());
            canvas.drawCircle(x, iconY() * dp, 18 * dp, paint);
        }
        paint.setColor(iconInk(icon()));
        drawIcon(canvas, x);
        if (silenced()) slashIcon(canvas, x);
    }

    // Blocks is 8-bit, so its icon is too: drawn with one dot for each of the frame's cells, then made larger without smoothing.
    // The icons are hand-drawn for it in Sprites. Only the circle and the slash for mute are made smaller to fit.
    private static final float CELLS_WIDE = 48, CELLS_TALL = 44; // dp around the icon, room for its circle
    private Bitmap cells;
    private boolean drawingCells;

    /** The Sonos's own picture, as its outline in the icon's color. A pair of speakers until the picture is known. */
    private void drawMySonos(Canvas canvas, float x) {
        Bitmap b = SonosPicture.get(getContext());
        if (b == null) {
            drawShape(canvas, Shapes.of(Icon.PAIR), x);
            return;
        }
        float most = 32 * dp, tall = 20 * dp, scale = Math.min(most / b.getWidth(), tall / b.getHeight());
        float w = b.getWidth() * scale, h = b.getHeight() * scale, y = iconY() * dp;
        Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        ink.setColorFilter(new android.graphics.PorterDuffColorFilter(paint.getColor(), android.graphics.PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(b, null, new RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2), ink);
    }

    /** How many waves the icon that follows the volume has: none at 0, then one, two or three as it gets louder. */
    private int waveCount() {
        float level = slice >= 0 ? 0.6f : target;
        return level <= 0 ? 0 : level < 0.34f ? 1 : level < 0.67f ? 2 : 3;
    }

    /** Only icons with a drawing of their own. Emoji, pictures, words and the Sonos logo keep their look. */
    private boolean inCells() { return theme == Theme.BLOCKS && Sprites.of(icon(), false) != null; }

    private void drawIconInCells(Canvas canvas, float x) {
        float cell = CELL * dp;
        int cols = (int) Math.ceil(CELLS_WIDE * dp / cell), rows = (int) Math.ceil(CELLS_TALL * dp / cell);
        // On the same grid as the frame, which starts at the pill's edge.
        float left = Math.round((x - cols * cell / 2) / cell) * cell, top = Math.round((iconY() * dp - rows * cell / 2) / cell) * cell;
        if (cells == null || cells.getWidth() != cols || cells.getHeight() != rows) cells = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888);
        else cells.eraseColor(0);
        Canvas small = new Canvas(cells);
        small.scale(1 / cell, 1 / cell);
        small.translate(-left, -top);
        drawingCells = true;
        paint.setAntiAlias(false);
        stamping.setAntiAlias(false);
        stamping.setFilterBitmap(false);
        try {
            if (circled()) {
                paint.setColor(button());
                small.drawCircle(x, iconY() * dp, 18 * dp, paint);
            }
            String[] sprite = icon() == Icon.LEVELS && !(muted && !silenced()) ? Sprites.levels(Math.min(2, waveCount()))
                    : Sprites.of(icon(), muted && !silenced());
            small.save();
            small.translate(left, top);
            small.scale(cell, cell); // back to one unit for each cell
            paint.setColor(iconInk(icon()));
            Pixels.cells(small, sprite, cols / 2 - sprite[0].length() / 2, rows / 2 - sprite.length / 2, 1, paint);
            small.restore();
            if (silenced()) slashIcon(small, x);
        } finally {
            drawingCells = false;
            paint.setAntiAlias(true);
            stamping.setAntiAlias(true);
            stamping.setFilterBitmap(true);
        }
        // Each dot is on or off, with no soft edges.
        int[] dots = new int[cols * rows];
        cells.getPixels(dots, 0, cols, 0, 0, cols, rows);
        for (int i = 0; i < dots.length; i++) dots[i] = (dots[i] >>> 24) < 128 ? 0 : dots[i] | 0xFF000000;
        cells.setPixels(dots, 0, cols, 0, 0, cols, rows);
        canvas.drawBitmap(cells, null, new RectF(left, top, left + cols * cell, top + rows * cell), null);
    }

    private void drawShape(Canvas canvas, Path shape, float x) {
        Matrix m = new Matrix();
        m.setScale(dp, dp);
        m.postTranslate(x, iconY() * dp);
        Path p = new Path();
        shape.transform(m, p);
        if (shaded() && !circled()) paint.setShadowLayer(2 * dp, 0, 0.5f * dp, 0xD0000000);
        canvas.drawPath(p, paint);
        paint.clearShadowLayer();
    }

    /** A copy of the TV's own speaker icon, with its cones in the color behind it. */
    private void drawOriginal(Canvas canvas, float x, int behind) {
        float y = iconY() * dp;
        canvas.drawRoundRect(x - 8 * dp, y - 10 * dp, x + 8 * dp, y + 10 * dp, 2 * dp, 2 * dp, paint);
        paint.setColor(behind);
        canvas.drawCircle(x, y - 5.3f * dp, 1.7f * dp, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.3f * dp);
        canvas.drawCircle(x, y + 3 * dp, 3.4f * dp, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawIcon(Canvas canvas, float x) {
        switch (icon()) {
            case SONOS:
                picture(canvas, R.drawable.sonos, x, iconY(), SONOS_WIDE);
                break;
            case PICTURE:
                drawSnap(canvas, Snap.ICON, x);
                break;
            case SONOS_TEXT:
                words(canvas, x, iconY());
                break;
            case WAVES:
                if (muted && !silenced()) picture(canvas, R.drawable.speaker_muted, x, iconY(), 24, iconInk(icon()));
                else drawShape(canvas, Shapes.waves(pulse(0), pulse(1)), x);
                break;
            case MY_SONOS:
                drawMySonos(canvas, x);
                break;
            case LEVELS:
                if (muted && !silenced()) picture(canvas, R.drawable.speaker_muted, x, iconY(), 24, iconInk(icon()));
                else drawShape(canvas, Shapes.levels(waveCount()), x);
                break;
            case SOUNDBAR:
                if (!circled()) {
                    drawOpen(canvas, x, true);
                    break;
                }
                float mid = iconY() * dp;
                canvas.drawRoundRect(x - 14 * dp, mid - 3.5f * dp, x + 14 * dp, mid + 3.5f * dp,
                        3.5f * dp, 3.5f * dp, paint);
                paint.setColor(button());
                for (int i = -3; i <= 3; i++) canvas.drawCircle(x + 3 * i * dp, mid, 0.55f * dp, paint);
                break;
            case ORIGINAL:
                if (circled()) drawOriginal(canvas, x, button());
                else drawOpen(canvas, x, false);
                break;
            default:
                if (Shapes.of(icon()) != null) drawShape(canvas, Shapes.of(icon()), x);
        }
    }

    private static final float NAME = 10; // the same, for Sonos in place of the icon
    private static final float LETTERS = 7.5f; // dp, so that 8-bit ones have three of a TV's pixels each

    /** A line of a label, in the number's font. */
    private void written(Canvas canvas, String s, float x, float y) { written(canvas, s, x, y, LETTERS, 8.5f); }

    private String sampleText; // while it's being typed

    void setSampleText(String s) {
        sampleText = s;
        invalidate();
    }

    private String iconText() { return sampleText != null ? sampleText : Icon.text(iconFrom != null ? iconFrom : getContext()); }

    private float wordsRoom() { return theme.pixels() ? 32 : 40; }

    /** Where to break the icon's words into two lines, at the space nearest the middle, or 0 if they fit on one or have no space. */
    private int split(String s) {
        paint.setTextSize(12 * dp);
        if (paint.measureText(s) <= wordsRoom() * dp) return 0;
        int best = 0;
        for (int i = s.indexOf(' '); i > 0; i = s.indexOf(' ', i + 1)) if (best == 0 || Math.abs(2 * i - s.length()) < Math.abs(2 * best - s.length())) best = i;
        return best;
    }

    /** The words in place of the icon, smaller if they're long. */
    private void words(Canvas canvas, float x, float y) {
        String s = iconText().replace('\u2019', '\'');
        boolean plain = !Pixels.knows(s); // both lines, or there would be two fonts
        int at = split(s);
        if (at == 0) {
            fitted(canvas, s, x, y, NAME, 12, plain);
            return;
        }
        fitted(canvas, s.substring(0, at), x, y - 5.5f, 7.5f, 10, plain);
        fitted(canvas, s.substring(at + 1).trim(), x, y + 5.5f, 7.5f, 10, plain);
    }

    private void fitted(Canvas canvas, String s, float x, float y, float tall, float size, boolean plain) {
        paint.setTextSize(size * dp);
        size = Math.min(size, size * wordsRoom() * dp / Math.max(1, paint.measureText(s)));
        if (plain) line(canvas, s, x, y, size, textInk());
        else written(canvas, s, x, y, tall, size);
    }

    /** This tall, or at this text size in the regular font. */
    private void written(Canvas canvas, String s, float x, float y, float tall, float size) {
        NumberFont font = font();
        if (font == NumberFont.REGULAR || !Pixels.knows(s) || !Digits.knows(s)) {
            line(canvas, s, x, y, size, textInk());
            return;
        }
        paint.setColor(textInk());
        if (shaded()) paint.setShadowLayer(2 * dp, 0, 0.5f * dp, 0xD0000000);
        if (font == NumberFont.PIXELS) Pixels.write(canvas, s, x, y * dp, tall * dp, 38 * dp, paint);
        else canvas.drawPath(Digits.write(font, s, x, y * dp, tall * dp, (theme.pixels() ? 32 : 38) * dp, false), paint);
        paint.clearShadowLayer();
    }

    private void drawFormat(Canvas canvas, float x) {
        if (format.full) {
            boolean atmos = format.text.equals("Atmos"); // Dolby draws this one as a single logo
            picture(canvas, atmos ? R.drawable.dolby_atmos : R.drawable.dolby_word, x, atmos ? 102 : 99, DOLBY_WIDE);
            if (!atmos) line(canvas, format.text, 110, 6.2f);
            return;
        }
        if (format.dolby) {
            picture(canvas, R.drawable.dolby, x, 97.5f, 19);
            line(canvas, format.text, 113, 8.2f);
            return;
        }
        String[] lines = format.text.split("\n");
        if (lines.length == 1) {
            written(canvas, lines[0], x, 104);
        } else {
            written(canvas, lines[0], x, 99.5f);
            written(canvas, lines[1], x, 109);
        }
    }

    /** Seconds since the scene was last drawn. */
    private float sceneTime() { return Math.min(50, SystemClock.uptimeMillis() - lastScene) / 1000f; }

    /** Whether what's written needs a shadow to stand out. */
    private boolean shaded() { return !drawingCells && (bare() || scene != null || (slice < 0 && snap() != null)); }

    /** Text centred on a height, both in dp. */
    private void line(Canvas canvas, String s, float y, float size) {
        line(canvas, s, getWidth() / 2f, y, size);
    }

    private void line(Canvas canvas, String s, float x, float y, float size) { line(canvas, s, x, y, size, ink()); }

    private void line(Canvas canvas, String s, float x, float y, float size, int color) {
        paint.setColor(color);
        paint.setTextSize(size * dp);
        if (shaded()) paint.setShadowLayer(2 * dp, 0, 0.5f * dp, 0xD0000000); // whatever is behind it
        canvas.drawText(s, x, y * dp - (paint.ascent() + paint.descent()) / 2f, paint);
        paint.clearShadowLayer();
    }

    /** An icon or a logo, and its shadow. They're kept, and at twice the size, as the pill can be stretched. */
    private static final class Stamp {
        final Bitmap shape, shadow;
        final int left, top; // from the shape's corner to its shadow's

        Stamp(Context c, int id, int wide, int tall, float dp) {
            Drawable d = c.getDrawable(id).mutate();
            shape = Bitmap.createBitmap(wide, tall, Bitmap.Config.ALPHA_8);
            d.setTint(0xFF000000);
            d.setBounds(0, 0, wide, tall);
            d.draw(new Canvas(shape));
            Paint soft = new Paint();
            soft.setMaskFilter(new BlurMaskFilter(FINE * 1.8f * dp, BlurMaskFilter.Blur.NORMAL));
            int[] corner = new int[2];
            shadow = shape.extractAlpha(soft, corner);
            left = corner[0];
            top = corner[1];
        }
    }

    private static final int FINE = 2;
    private final Map<Long, Stamp> stamps = new HashMap<>();
    private final Paint stamping = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private void picture(Canvas canvas, int id, float x, float y, float size) { picture(canvas, id, x, y, size, ink()); }

    private void picture(Canvas canvas, int id, float x, float y, float size, int color) {
        int wide = 2 * Math.round(size * dp / 2) * FINE;
        long key = (long) id << 16 | wide;
        Stamp s = stamps.get(key);
        if (s == null) {
            Drawable d = getContext().getDrawable(id);
            if (stamps.size() > 12) stamps.clear(); // a growing one has many sizes
            stamps.put(key, s = new Stamp(getContext(), id, wide, Math.max(1, wide * d.getIntrinsicHeight() / d.getIntrinsicWidth()), dp));
        }
        canvas.save();
        canvas.translate(Math.round(x) - wide / 2f / FINE, Math.round(y * dp) - Math.round(s.shape.getHeight() / 2f / FINE));
        canvas.scale(1f / FINE, 1f / FINE);
        if (shaded() && !(circled() && y == iconY())) { // a soft shadow, like the text's
            stamping.setColor(Math.round(0xB0 * ((color >>> 24) & 0xFF) / 255f) << 24); // fades with it
            canvas.drawBitmap(s.shadow, s.left, s.top + FINE * 0.5f * dp, stamping);
        }
        stamping.setColor(color);
        canvas.drawBitmap(s.shape, 0, 0, stamping);
        canvas.restore();
    }
}
