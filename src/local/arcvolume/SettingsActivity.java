package local.arcvolume;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * One page, made for a remote: the settings on the left, the choices of the highlighted one beside them, and a preview
 * that follows the highlighted choice. Right or OK goes to the choices, and left or Back returns.
 */
public class SettingsActivity extends Activity {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124, SOFT = 0xFF303134, CHOSEN = 0xFF5F6368;
    private static final int LIST_X = 35, LIST_WIDTH = 305, CHOICES_X = 365, CHOICES_WIDTH = 425, TOP = 88, FOOT = 474;
    private static final int ROW_DP = 40, THEME_DP = 34, ROW_WIDTH = 365;

    private static SettingsActivity screen; // while it's in front
    private PillHost host; // the preview
    private final List<Row> rows = new ArrayList<>();
    private final List<Section> sections = new ArrayList<>();
    private Section at; // whose choices are showing
    private Section surprise, themes, animations, volumes, changes, icons, mutes, labels, inputs, more;
    private Row highlighted; // null in the list
    private FrameLayout page;
    private Box popUp; // null unless it's open
    private TextView hint, status, system;

    // The user's own choices, or while a row is highlighted, what it would change.
    private Theme theme;
    private final Tint[] tints = new Tint[Theme.values().length]; // one for each theme
    private final boolean[] plain = new boolean[Theme.values().length]; // numbers, in an 8-bit one
    private boolean lightByDay;
    private Pour pour;
    private Rotation rotation;
    private Style style;
    private boolean warns;
    private LoudWarning warning;
    private boolean glow, growNumber;
    private Tint glowTint;
    private Move move;
    private Resize resize;
    private Icon icon;
    private MuteStyle muteStyle;
    private MuteStyle.Crossed crossed;
    private Tint muteTint;
    private FormatStyle format;
    private boolean stereo;
    private Modes allowed; // mode icons the user wants
    private boolean larger, always;
    private int stay;
    private String edited; // the input whose look is being changed, or null for the usual one
    private Context look; // where that's saved
    private List<Inputs.Input> plugged = new ArrayList<>();
    private boolean previewQuiet; // while its row is highlighted
    private Mover mover; // null unless the pill is being moved
    private final List<Runnable> values = new ArrayList<>(); // what some rows say on their right
    private Daily surprising; // what Surprise me daily shows, even while an input's own look is being changed
    private Daily daily; // today's look, which hides the theme and animation above, or null

    private Modes live = Modes.NONE; // modes on at the soundbar now
    private Format sample = Format.decode(59); // Atmos, unless the soundbar says otherwise
    private Modes previewModes = Modes.NONE; // while a mode row is highlighted
    private boolean previewStereo; // while the stereo row is highlighted
    private boolean previewTheme; // while a theme's row is highlighted, whatever the time
    private boolean previewLoud; // while the warning's row is highlighted
    private boolean previewMuted; // while a mute row is highlighted
    private Style shownStyle; // on the preview, which may not be chosen yet

    private final PillView[] themePictures = new PillView[Theme.values().length];
    private final Tint.Dots[] themeDots = new Tint.Dots[Theme.values().length];
    private final PillView[] iconPictures = new PillView[Icon.values().length];
    private final Tint.Dots[] circleDots = new Tint.Dots[Icon.values().length];
    private final List<LookPicture> looks = new ArrayList<>();
    private TextView lookName;
    private TextView whichRows;
    private PillView warningPicture, mutePicture, crossedPicture;
    private LoudWarning.Wedge warningWedge;
    private GlowView glowPicture;
    private View raisePicture, pressPicture, growRow, fontRow;
    private PillHost.SizeThumbnail sizePicture;
    private Tint.Dots glowDots, moveDots, sizeDots, muteDots, crossedDots;
    private TextView today, todayNote;
    private View anotherRow, keepRow, dailyRow;
    private boolean kept; // just now
    private boolean sure; // OK was pressed once on Reset
    private TextView reset;
    private final List<Switch> switches = new ArrayList<>();

    private final Runnable hidePreview = new Runnable() {
        @Override public void run() { host.setVisibility(View.INVISIBLE); }
    };
    private SoundSystem.Finder sounds;
    private int tries;
    private final Runnable ask = new Runnable() {
        @Override public void run() { ask(); }
    };

    /** What the preview acts out on an animation's row, as the volume may not change with nothing playing. Below 0 is muted. */
    private static final int[] ACT = {45, 75, 50, 20, 60, -1};
    private static final long ACT_MS = 1900;
    private int acting = -1; // which of those it's at, if any
    private final Runnable nextAct = new Runnable() {
        @Override public void run() {
            acting = (acting + 1) % ACT.length;
            if (VolumeNumberService.host == null) { // or the real one is in its place
                float level = setVolume(host);
                host.react(level, level > acted);
                acted = level;
            }
            host.postDelayed(this, ACT_MS);
        }
    };
    private float acted;

    private void act() {
        if (host == null) return;
        stopActing();
        acting = 0;
        acted = ACT[0] / 100f;
        host.postDelayed(nextAct, 900);
    }

    private void stopActing() {
        acting = -1;
        if (host != null) host.removeCallbacks(nextAct);
    }

    /** One choice. choose() previews it in memory; click() makes the change that gets saved. */
    private abstract class Row {
        TextView said; // what it's set to, if it says so
        String value() { return ""; }
        TextView mark; // null if something else shows it
        abstract boolean chosen();
        abstract void choose();
        void click() { choose(); }
        void left() { }
        /** What OK does here. */
        String hint() { return chosen() ? "" : "OK to choose"; }
        /** Whether going to the choices starts here. */
        boolean starts() { return chosen(); }
    }

    /** One that's on or off. */
    private abstract class Toggle extends Row {
        @Override String hint() { return chosen() ? "OK to turn it off" : "OK to turn it on"; }
        @Override boolean starts() { return false; }
    }

    /** One where OK turns it on, goes through its kinds, and turns it off. */
    private abstract class Cycle extends Toggle {
        @Override String hint() { return chosen() ? "OK for the next one, then off" : "OK to turn it on"; }
    }

    /** The settings, or the choices of one. The remote only leaves these by going to the side. */
    private abstract class Lane extends FrameLayout {
        Lane() { super(SettingsActivity.this); }

        abstract View leave(int direction);

        @Override public View focusSearch(View from, int direction) {
            if (direction == FOCUS_FORWARD || direction == FOCUS_BACKWARD) direction = direction == FOCUS_FORWARD ? FOCUS_DOWN : FOCUS_UP;
            View next = FocusFinder.getInstance().findNextFocus(this, from, direction);
            // To the side means on the same line, not to something above or below it.
            if (next != null && (direction == FOCUS_LEFT || direction == FOCUS_RIGHT) && !level(from, next)) next = null;
            if (next == null) next = leave(direction);
            return next == null ? from : next;
        }

        private boolean level(View a, View b) {
            Rect one = new Rect(0, 0, a.getWidth(), a.getHeight()), other = new Rect(0, 0, b.getWidth(), b.getHeight());
            offsetDescendantRectToMyCoords(a, one);
            offsetDescendantRectToMyCoords(b, other);
            return one.top < other.bottom && other.top < one.bottom;
        }
    }

    /** A line in the list, with what's chosen now, and its choices. */
    private class Section {
        final LinearLayout line;
        final TextView title, value;
        final Dot dot;
        final Lane lane;
        final LinearLayout choices;
        final TextView header, instead; // instead of the choices, while they do nothing
        final List<View> views = new ArrayList<>();
        final List<Row> mine = new ArrayList<>();

        Section(LinearLayout list, String name) {
            line = new LinearLayout(SettingsActivity.this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(13), 0, dp(13), 0);
            title = label(name, 16, TEXT);
            line.addView(title, new LinearLayout.LayoutParams(-2, -2));
            value = label("", 14, DIM);
            value.setGravity(Gravity.RIGHT);
            value.setMaxLines(1);
            value.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
            rest.leftMargin = dp(8);
            line.addView(value, rest);
            dot = new Dot(SettingsActivity.this);
            LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(dp(9), dp(9));
            small.leftMargin = dp(7);
            line.addView(dot, small);
            dot.setVisibility(View.GONE);
            light(line, SOFT, 9);
            line.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean focused) {
                    paint();
                    if (focused) browse(Section.this);
                }
            });
            line.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(); }
            });
            list.addView(line, new LinearLayout.LayoutParams(-1, dp(37)));

            lane = new Lane() {
                @Override View leave(int direction) { return direction == View.FOCUS_LEFT ? line : null; }
            };
            choices = column();
            header = label(name, 14, DIM);
            header.setPadding(dp(10), 0, 0, dp(6));
            choices.addView(header);
            lane.addView(choices, new FrameLayout.LayoutParams(-1, -2));
            instead = label("", 16, DIM);
            instead.setLineSpacing(0, 1.25f);
            instead.setPadding(dp(10), dp(28), dp(20), 0);
            instead.setVisibility(View.GONE);
            lane.addView(instead);
            lane.setVisibility(View.INVISIBLE);
            page.addView(lane, place(CHOICES_X, TOP, CHOICES_WIDTH, -2));
            sections.add(this);
        }

        /** OK or right on its line. */
        void open() {
            View to = entry();
            if (to != null) to.requestFocus();
        }

        /** The choice that's in use, or else the first one. Null if there's nothing to choose. */
        View entry() {
            View first = null;
            for (int i = 0; i < views.size(); i++) {
                View v = views.get(i);
                if (!v.isFocusable() || v.getVisibility() != View.VISIBLE || choices.getVisibility() != View.VISIBLE) continue;
                if (mine.get(i).starts()) return v;
                if (first == null) first = v;
            }
            return first;
        }

        /** Shows this text in place of the choices, or null for the choices. */
        void replace(String text) {
            instead.setText(text);
            instead.setVisibility(text == null ? View.GONE : View.VISIBLE);
            choices.setVisibility(text == null ? View.VISIBLE : View.INVISIBLE);
            line.setAlpha(1);
            title.setAlpha(text == null ? 1 : 0.5f);
            value.setAlpha(text == null ? 1 : 0.7f);
        }

        void say(String value) { this.value.setText(value); }

        void paint() {
            boolean lit = line.isFocused();
            line.setSelected(at == this && !lit);
            title.setTextColor(lit ? DARK : TEXT);
            value.setTextColor(lit ? CHOSEN : DIM);
        }
    }

    /** An animation in the grid. OK chooses it, or while they take turns, leaves it out or brings it back. */
    private final class LookPicture extends Row {
        final Pour look;
        final PourPicture picture = new PourPicture(SettingsActivity.this);
        View cell;

        LookPicture(Pour look) { this.look = look; }

        @Override boolean chosen() { return rotation == Rotation.SINGLE && pour == look; }
        @Override void choose() {
            pour = look;
            act();
        }
        @Override void click() {
            pour = look;
            act();
            if (!rotation.turns()) {
                rotation = Rotation.SINGLE;
                return;
            }
            Rotation.toggleHidden(SettingsActivity.this, look);
        }
        @Override void left() { stopActing(); }
        @Override String hint() {
            if (!Rotation.load(SettingsActivity.this.look).turns()) return super.hint();
            return Rotation.hidden(SettingsActivity.this).contains(look) ? "OK to bring it back" : "OK to leave it out";
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        sounds = new SoundSystem.Finder(this);
        build();
        surprise.line.requestFocus();
    }

    /** Makes the page. */
    private void build() {
        plugged = Inputs.all(this);
        switches.clear();
        load();
        page = new FrameLayout(this);
        page.setBackgroundColor(DARK);
        page.setClipChildren(false); // the larger pill is bigger than its place

        LinearLayout name = column();
        name.addView(label(getString(R.string.app_name), 25, TEXT));
        system = label("", 14, DIM);
        name.addView(system);
        status = label("Turned off. Switch on Look Hear in the TV's Accessibility settings.", 14, 0xFFFDD663);
        name.addView(status);
        page.addView(name, place(LIST_X + 13, 20, 760, -2));

        Lane left = new Lane() {
            @Override View leave(int direction) { return direction == View.FOCUS_RIGHT && at != null && at.line.isFocused() ? at.entry() : null; }
        };
        page.addView(left, place(LIST_X, TOP, LIST_WIDTH + 30, 540 - TOP));
        LinearLayout list = column();
        left.addView(list, new FrameLayout.LayoutParams(dp(LIST_WIDTH), -2));
        addSurprise(list);
        addThemes(list);
        addAnimations(list);
        addVolumes(list);
        addChanges(list);
        addIcons(list);
        addMutes(list);
        addLabels(list);
        addInputs(list);
        addMore(list);
        addFoot(left);

        hint = label("", 14, DIM);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(hint, place(CHOICES_X + 10, FOOT, CHOICES_WIDTH, 38));

        TextView caption = label("Preview", 12, DIM);
        caption.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams under = new FrameLayout.LayoutParams(dp(90), -2, Gravity.TOP | Gravity.RIGHT);
        under.setMargins(0, dp(FOOT + 10), dp(VolumeNumberService.rightDp() + (PillView.WIDTH_DP - 90) / 2), 0);
        page.addView(caption, under);
        host = new PillHost(this);
        // Exactly where the real pill opens.
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(PillHost.WIDTH_DP), dp(PillHost.HEIGHT_DP), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        p.rightMargin = dp(VolumeNumberService.rightDp() - GlowView.PAD_DP);
        page.addView(host, p);

        setContentView(page);
        mark();
        show();
    }

    private static PillView plainFace(PillView v) {
        v.setLook(Icon.NONE, Format.NONE, Modes.NONE);
        return v;
    }

    private void addSurprise(LinearLayout list) {
        surprise = new Section(list, "Surprise me daily");
        ((LinearLayout.LayoutParams) surprise.line.getLayoutParams()).bottomMargin = dp(6);
        surprise.line.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (surprising == null) popUp = new PopUp(); else surprise.open();
            }
        });
        dailyRow = addSwitch(surprise, "A new look every day", null, null, new Toggle() {
            @Override boolean chosen() { return Daily.on(SettingsActivity.this); }
            @Override void choose() { }
            @Override void click() {
                kept = false;
                if (chosen()) Daily.turn(SettingsActivity.this, false); else popUp = new PopUp();
            }
        });
        today = label("", 22, TEXT);
        today.setPadding(dp(10), dp(18), 0, 0);
        surprise.choices.addView(today);
        todayNote = label("", 15, DIM);
        todayNote.setLineSpacing(0, 1.2f);
        todayNote.setPadding(dp(10), dp(5), dp(20), dp(16));
        surprise.choices.addView(todayNote);
        anotherRow = addPlain(surprise, "Try another for today", new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() { Daily.another(SettingsActivity.this); }
            @Override String hint() { return "OK for a different look"; }
        });
        keepRow = addPlain(surprise, "Keep this look", new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() {
                dailyRow.requestFocus(); // this row is about to go
                Daily.keep(SettingsActivity.this);
                kept = true;
            }
            @Override String hint() { return "OK to make it yours and turn this off"; }
        });
    }

    private void addThemes(LinearLayout list) {
        themes = new Section(list, "Theme");
        for (final Theme t : Theme.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setTheme(t, tints[t.ordinal()]);
            themePictures[t.ordinal()] = picture;
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.setSample(Style.FILL_NUMBER, false);
            LinearLayout v = add(themes, t.title, picture, new Row() {
                @Override boolean chosen() { return theme == t && !covered(); }
                @Override boolean starts() { return theme == t; }
                @Override void choose() {
                    theme = t;
                    previewTheme = true;
                    if (covered()) pour = Pour.NONE; // or there'd be nothing to see
                }
                @Override void click() {
                    boolean was = theme == t, hid = covered();
                    theme = t;
                    if (hid || covered()) { // OK brings the theme back, in the color it had
                        choose();
                        rotation = Rotation.OFF;
                        return;
                    }
                    // If it's already chosen, OK moves on to the next color.
                    int i = t.ordinal();
                    if (was) tints[i] = tints[i].next(Tint.choices(t));
                    choose();
                }
                @Override String hint() { return chosen() ? "OK for the next color" : super.hint(); }
            });
            themeDots[t.ordinal()] = addDots(v, Tint.choices(t));
            v.getLayoutParams().height = dp(THEME_DP);
        }
        fontRow = addValue(themes, "Number font", null, null, new Row() {
            private Theme mine() { return Theme.load(look); }
            @Override boolean chosen() { return false; }
            @Override void choose() { previewTheme = true; }
            @Override void click() {
                plain[mine().ordinal()] = !plain[mine().ordinal()];
                previewTheme = true;
            }
            @Override String hint() { return plain[mine().ordinal()] ? "OK for the 8-bit one" : "OK for the same one as the rest"; }
            @Override String value() { return !blockyNow() ? "8-bit themes only" : plain[mine().ordinal()] ? "Regular" : "8-bit"; }
        });
        fontRow.getLayoutParams().height = dp(THEME_DP);
        addValue(themes, "Light by day", "Light by day, yours at night", PillHost.dayThumbnail(this), new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { lightByDay = true; }
            @Override void click() { popUp = new HoursBox(true); }
            @Override String hint() { return lightByDay ? "OK to change the hours, or turn it off" : "Light " + Theme.day(SettingsActivity.this) + ". OK to set it up"; }
            @Override String value() { return lightByDay ? Theme.day(SettingsActivity.this).toString() : "Off"; }
        });
    }

    /** Whether there's a choice of number now. */
    private boolean blockyNow() {
        Rotation r = Rotation.load(look);
        return Theme.load(look).pixels() && daily == null && !covers(Theme.load(look), r, r.current(look));
    }

    private void addAnimations(LinearLayout list) {
        animations = new Section(list, "Animation");
        animations.header.setVisibility(View.GONE); // there's no room, and the names say it
        LinearLayout modes = new LinearLayout(this);
        String[] names = {"Off", "Just one", "In order", "Shuffled"};
        for (final Rotation r : Rotation.values()) {
            addButton(animations, modes, names[r.ordinal()], new Row() {
                @Override boolean chosen() { return rotation == r; }
                @Override boolean starts() { return chosen() && r != Rotation.SINGLE; } // that one starts on its picture
                @Override void choose() { pick(r); }
                @Override void click() { pick(r); }
            });
        }
        animations.choices.addView(modes, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout middle = new LinearLayout(this);
        middle.setGravity(Gravity.CENTER_VERTICAL);
        lookName = label("", 16, TEXT);
        lookName.setPadding(dp(10), 0, 0, 0);
        middle.addView(lookName, new LinearLayout.LayoutParams(0, -2, 1));
        whichRows = addButton(animations, middle, "", new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() {
                Rotation.Rows.load(SettingsActivity.this).next(SettingsActivity.this).save(SettingsActivity.this);
                pour = rotation.current(look);
            }
            @Override String hint() { return "OK to change which ones take turns"; }
        });
        whichRows.setId(View.generateViewId());
        LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(-1, dp(30));
        m.topMargin = dp(8);
        m.bottomMargin = dp(4);
        animations.choices.addView(middle, m);

        List<Pour> all = new ArrayList<>();
        java.util.Collections.addAll(all, Pour.POURS);
        java.util.Collections.addAll(all, Pour.SCENES);
        LinearLayout line = null;
        for (int i = 0; i < all.size(); i++) {
            if (i % 7 == 0) animations.choices.addView(line = new LinearLayout(this), new LinearLayout.LayoutParams(-1, dp(74)));
            LookPicture look = new LookPicture(all.get(i));
            FrameLayout cell = new FrameLayout(this);
            cell.addView(look.picture, new FrameLayout.LayoutParams(dp(PourPicture.WIDTH_DP), dp(PourPicture.HEIGHT_DP), Gravity.CENTER));
            cell.setContentDescription(look.look.title);
            look.cell = cell;
            light(cell, CHOSEN, 9);
            looks.add(look);
            wire(animations, cell, null, look);
            line.addView(cell, new LinearLayout.LayoutParams(0, -1, 1));
        }
    }

    private void pick(Rotation r) {
        Pour before = pour;
        rotation = r;
        pour = r.current(look);
        if (r == Rotation.SINGLE && pour == Pour.NONE) pour = before != Pour.NONE ? before : Pour.LAVA;
    }

    private void addVolumes(LinearLayout list) {
        volumes = new Section(list, "Volume");
        for (final Style s : Style.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.setSample(s, false);
            add(volumes, s.title, picture, new Row() {
                @Override boolean chosen() { return style == s; }
                @Override void choose() { style = s; }
            });
        }
        warningPicture = PillView.volumeSlice(this);
        warningPicture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
        LinearLayout row = add(volumes, "Warn when loud", warningPicture, new Cycle() {
            @Override boolean chosen() { return warns; }
            @Override void choose() { warns = previewLoud = true; }
            @Override void click() {
                // OK turns it on, then goes through the volumes, then turns it off.
                if (warns) {
                    warning = warning.next();
                    warns = warning != LoudWarning.AT_50;
                } else {
                    warns = true;
                }
                previewLoud = warns;
            }
            @Override String hint() { return chosen() ? "From " + warning.volume + " percent. OK for the next one, then off" : super.hint(); }
        });
        warningWedge = new LoudWarning.Wedge(this);
        LinearLayout.LayoutParams wedge = new LinearLayout.LayoutParams(dp(LoudWarning.Wedge.WIDTH_DP), dp(16));
        wedge.rightMargin = dp(6);
        row.addView(warningWedge, 3, wedge);
    }

    private void addChanges(LinearLayout list) {
        changes = new Section(list, "When it changes");
        glowPicture = new GlowView(this, true);
        glowDots = addDots(add(changes, "Glow", glowPicture, new Cycle() {
            @Override boolean chosen() { return glow; }
            @Override void choose() { glow = true; }
            @Override void click() {
                // OK turns it on, then goes through the colors, then turns it off.
                if (glow) {
                    glowTint = glowTint.next(Tint.glows());
                    glow = glowTint != Tint.WHITE;
                } else {
                    glow = true;
                }
            }
        }), Tint.glows());
        raisePicture = new DropLightView(this, true);
        pressPicture = new WellView(this, WellView.Part.THUMBNAIL);
        FrameLayout movePicture = new FrameLayout(this);
        movePicture.addView(raisePicture);
        movePicture.addView(pressPicture);
        moveDots = addDots(add(changes, "Raise / press the pill", movePicture, new Cycle() {
            @Override boolean chosen() { return move != Move.NONE; }
            @Override void choose() { if (move == Move.NONE) move = Move.RAISE; }
            @Override void click() { move = move.next(); }
        }), new Move[] {Move.RAISE, Move.PRESS});
        sizePicture = new PillHost.SizeThumbnail(this);
        sizeDots = addDots(add(changes, "Grow / shrink the pill", sizePicture, new Cycle() {
            @Override boolean chosen() { return resize != Resize.NONE; }
            @Override void choose() { if (resize == Resize.NONE) resize = Resize.GROW; }
            @Override void click() { resize = resize.next(); }
        }), new Resize[] {Resize.GROW, Resize.SHRINK});
        growRow = add(changes, "Grow the number", PillHost.numberThumbnail(this), new Toggle() {
            @Override boolean chosen() { return growNumber; }
            @Override void choose() { growNumber = true; }
            @Override void click() { growNumber = !growNumber; }
        });
    }

    private void addIcons(LinearLayout list) {
        icons = new Section(list, "Icon");
        for (final Icon i : Icon.values()) {
            PillView picture = PillView.iconSlice(this);
            picture.setLook(i, Format.NONE, Modes.NONE);
            LinearLayout row = add(icons, i.title, picture, new Row() {
                @Override boolean chosen() { return icon == i; }
                @Override void choose() { icon = i; }
                @Override void click() {
                    // If it's already chosen, OK puts a circle behind it or takes it away.
                    boolean animated = pour != Pour.NONE;
                    if (icon == i && i.round()) i.saveCircled(SettingsActivity.this, animated, !i.circled(SettingsActivity.this, animated));
                    choose();
                }
                @Override String hint() {
                    if (!chosen() || !i.round()) return super.hint();
                    return i.circled(SettingsActivity.this, pour != Pour.NONE) ? "OK to remove the circle" : "OK to put a circle behind it";
                }
            });
            iconPictures[i.ordinal()] = picture;
            if (i.round()) circleDots[i.ordinal()] = addDots(row, Icon.Circle.values());
        }
    }

    private void addMutes(LinearLayout list) {
        mutes = new Section(list, "When it's muted");
        for (final MuteStyle m : MuteStyle.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.setMuteStyle(m, crossed, muteTint);
            picture.setSample(Style.NUMBER, true);
            LinearLayout row = add(mutes, m.title, picture, new Row() {
                @Override boolean chosen() { return muteStyle == m; }
                @Override void choose() { muteStyle = m; previewMuted = true; }
                @Override void click() {
                    // If it's already chosen, OK moves on to the next color or thing to cross out.
                    if (m == MuteStyle.WORD && muteStyle == m) muteTint = muteTint.next(Tint.mutes());
                    if (m == MuteStyle.CROSSED && muteStyle == m) crossed = crossed.next();
                    choose();
                }
                @Override String hint() {
                    if (!chosen() || m == MuteStyle.ZERO) return super.hint();
                    return m == MuteStyle.WORD ? "OK for the next color" : "OK to cross out something else";
                }
            });
            if (m == MuteStyle.WORD) {
                mutePicture = picture;
                muteDots = addDots(row, Tint.mutes());
            }
            if (m == MuteStyle.CROSSED) {
                crossedPicture = picture;
                crossedDots = addDots(row, MuteStyle.Crossed.values());
            }
        }
    }

    private void addLabels(LinearLayout list) {
        labels = new Section(list, "Sound labels");
        labels.header.setText("Surround sound");
        for (final FormatStyle f : FormatStyle.values()) {
            PillView picture = PillView.formatSlice(this);
            picture.setLook(Icon.NONE, f.apply(sample, true), Modes.NONE);
            add(labels, f.title, picture, new Row() {
                @Override boolean chosen() { return format == f; }
                @Override void choose() { format = f; }
            });
        }
        TextView also = label("Also show", 14, DIM);
        also.setPadding(dp(10), dp(12), 0, dp(6));
        labels.choices.addView(also);
        PillView plain = PillView.formatSlice(this);
        plain.setLook(Icon.NONE, Format.STEREO, Modes.NONE);
        addSwitch(labels, "Plain stereo or mono", null, plain, new Toggle() {
            @Override boolean chosen() { return stereo; }
            @Override void choose() { stereo = previewStereo = true; }
            @Override void click() {
                stereo = !stereo;
                previewStereo = true;
            }
        });
        for (final boolean night : new boolean[] {true, false}) {
            final Modes only = new Modes(night, !night);
            PillView picture = PillView.modeSlice(this);
            picture.setLook(Icon.NONE, Format.NONE, only);
            addSwitch(labels, night ? "Night Sound, when on" : "Speech Enhancement, when on", null, picture, new Toggle() {
                @Override boolean chosen() { return allowed.and(only).any(); }
                @Override void choose() {
                    allowed = new Modes(allowed.night || night, allowed.speech || !night);
                    previewModes = only;
                }
                @Override void click() {
                    allowed = new Modes(allowed.night != night, allowed.speech == night);
                }
            });
        }
    }

    private void addMore(LinearLayout list) {
        more = new Section(list, "More");
        more.say("\u203A");
        addSwitch(more, "Larger pill", "Easier to see from far away", PillHost.largerThumbnail(this), largerChoice());
        addSwitch(more, "Show on any speakers", "Not only on a soundbar or receiver", PillHost.anySpeakersThumbnail(this), alwaysChoice());
        addValue(more, "Stay on screen", null, null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() { stay = Spot.STAYS[(indexOf(Spot.STAYS, stay) + 1) % Spot.STAYS.length]; }
            @Override String hint() { return "OK for longer, then back to 3 seconds"; }
            @Override String value() { return stay + " seconds"; }
        });
        addValue(more, "Quiet at night", "Dimmer, and nothing moves", null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { previewQuiet = true; }
            @Override void click() { popUp = new HoursBox(false); }
            @Override String hint() { return Quiet.on(SettingsActivity.this) ? "OK to change the hours, or turn it off" : "OK to set it up"; }
            @Override String value() { return Quiet.on(SettingsActivity.this) ? Quiet.hours(SettingsActivity.this).toString() : "Off"; }
        });
        addValue(more, "Move the pill", "To line it up with your TV's own", null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() { mover = new Mover(); }
            @Override String hint() { return "OK to move it"; }
            @Override String value() { return Spot.moved(SettingsActivity.this) ? Spot.words(SettingsActivity.this) : "Not moved"; }
        });
    }

    private static int indexOf(int[] all, int what) {
        for (int i = 0; i < all.length; i++) if (all[i] == what) return i;
        return 0;
    }

    /** A row that says what it's set to. OK goes on to the next one. */
    private LinearLayout addValue(Section section, String text, String more, View picture, final Row choice) {
        LinearLayout row = add(section, text, picture, choice);
        row.removeView(choice.mark);
        TextView title = (TextView) row.getChildAt(picture != null ? 1 : 0);
        if (more != null) explain(row, title, text, more);
        choice.mark = null;
        final TextView v = label("", 15, DIM);
        choice.said = v;
        row.addView(v);
        values.add(new Runnable() {
            @Override public void run() { v.setText(choice.value()); }
        });
        return row;
    }

    /** Puts a smaller second line under a row's name. */
    private void explain(LinearLayout row, TextView title, String text, String more) {
        android.text.SpannableString both = new android.text.SpannableString(text + "\n" + more);
        both.setSpan(new android.text.style.RelativeSizeSpan(0.82f), text.length(), both.length(), 0);
        title.setText(both);
        title.setLineSpacing(0, 1.15f);
        row.getLayoutParams().height = dp(56);
    }

    private void addInputs(LinearLayout list) {
        inputs = new Section(list, "Inputs");
        inputs.header.setText("Pick one, then choose its theme or animation");
        if (plugged.isEmpty()) {
            inputs.replace("This TV doesn't tell apps about its inputs, so they all have the same look.");
            return;
        }
        addInput(null, "The usual look");
        for (Inputs.Input i : plugged) addInput(i.id, i.name);
    }

    private void addInput(final String id, String name) {
        final PillView picture = plainFace(PillView.volumeSlice(this));
        picture.setSample(Style.FILL_NUMBER, false);
        final LinearLayout row = add(inputs, name, picture, new Row() {
            @Override boolean chosen() { return id == null ? edited == null : id.equals(edited); }
            @Override void choose() { loadLook(id); }
            @Override void click() {
                if (chosen() && Look.has(SettingsActivity.this, id)) {
                    Look.drop(SettingsActivity.this, id);
                    edited = null;
                } else {
                    edited = id;
                }
            }
            @Override String hint() {
                boolean own = Look.has(SettingsActivity.this, id);
                if (!chosen()) return own ? "OK to change its look" : id == null ? "OK to change it" : "OK to give it its own look";
                return id == null ? "Every input without its own look has this" : own ? "OK to go back to the usual look" : "Now choose its theme or animation";
            }
        });
        final TextView title = (TextView) row.getChildAt(1);
        final String called = name;
        values.add(new Runnable() {
            @Override public void run() {
                boolean has = Look.has(SettingsActivity.this, id);
                Context c = Look.of(SettingsActivity.this, id);
                // Says which look it is, unless it's just the usual one again.
                if (has || id == null) {
                    explain(row, title, called, id == null ? lookTitle(c) : "Its own look (" + lookTitle(c) + ")");
                } else {
                    title.setText(called);
                    row.getLayoutParams().height = dp(ROW_DP);
                }
                Daily d = Daily.now(c);
                Theme t = d != null ? d.theme : Theme.now(c, Theme.load(c), Theme.lightByDay(c));
                picture.setTheme(t, d != null ? d.tint : Tint.load(c, t));
                picture.setPlainNumber(Theme.plainNumber(c, t));
            }
        });
    }

    /** A saved look in a few words, such as "Aquarium" or "Outline, Sand". */
    private String lookTitle(Context c) {
        Daily d = Daily.now(c);
        if (d != null) return d.title();
        Theme t = Theme.load(c);
        Rotation r = Rotation.load(c);
        Pour p = r.current(c);
        String theme = Theme.lightByDay(c) ? "Light by day" : t.title;
        if (r.turns()) return r == Rotation.ORDER ? "Animations in order" : "Animations, shuffled";
        return p == Pour.NONE ? theme : p.scene() || t.pixels() ? p.title : theme + ", " + p.title;
    }

    private Row largerChoice() {
        return new Toggle() {
            @Override boolean chosen() { return larger; }
            @Override void choose() { larger = true; }
            @Override void click() { larger = !larger; }
        };
    }

    private Row alwaysChoice() {
        return new Toggle() {
            @Override boolean chosen() { return always; }
            @Override void choose() { always = true; }
            @Override void click() { always = !always; }
        };
    }

    /** The two that aren't settings, below the list. */
    private void addFoot(Lane left) {
        LinearLayout foot = new LinearLayout(this);
        TextView report = button("Report your TV");
        report.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                ((TextView) v).setTextColor(focused ? DARK : TEXT);
                if (!focused) return;
                browse(null);
                hint.setText("Tells us how Look Hear works on your TV");
            }
        });
        report.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, ReportActivity.class)); }
        });
        report.setId(View.generateViewId());
        more.line.setNextFocusDownId(report.getId()); // it would go to Reset, which is closer to the middle
        foot.addView(report, new LinearLayout.LayoutParams(-2, -1));
        reset = button("Reset");
        reset.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                reset.setTextColor(focused ? DARK : TEXT);
                sure = false;
                reset.setText("Reset");
                if (!focused) return;
                browse(null);
                // Shows the original look. OK twice brings it back.
                Style.withDefaults(new Runnable() {
                    @Override public void run() { load(); }
                });
                show();
                load();
                hint.setText("Brings back the look it came with. OK twice");
            }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (sure) {
                    Style.reset(SettingsActivity.this);
                    edited = null;
                    kept = false;
                    load();
                    mark();
                    show();
                }
                reset.setText(sure ? "Done" : "OK again");
                hint.setText(sure ? "Everything is back to how it came" : "OK again to reset everything");
                sure = !sure;
            }
        });
        LinearLayout.LayoutParams next = new LinearLayout.LayoutParams(-2, -1);
        next.leftMargin = dp(10);
        foot.addView(reset, next);
        left.addView(foot, place(0, FOOT - TOP, LIST_WIDTH + 30, 38));
    }

    /** Shows a setting's choices beside the list, without changing anything. Null shows none. */
    private void browse(Section to) {
        Section from = at;
        at = to;
        highlighted = null;
        if (from != null && from != to) from.lane.setVisibility(View.INVISIBLE);
        if (to != null) to.lane.setVisibility(View.VISIBLE);
        if (from != to) kept = false;
        for (Section s : sections) s.paint();
        plain();
        load(); // drop whatever the last highlighted row was previewing
        if (to == surprise) daily = surprising;
        mark();
        show();
        hint.setText(at != null && at.entry() == null ? "" : "OK or right to choose");
    }

    /** Stops previewing anything special. */
    private void plain() {
        previewStereo = previewMuted = previewTheme = previewLoud = previewQuiet = false;
        previewModes = Modes.NONE;
    }

    @Override public void onBackPressed() {
        if (popUp != null) popUp.close(false);
        else if (mover != null) mover.close(false);
        else if (highlighted != null) at.line.requestFocus();
        else super.onBackPressed();
    }

    /** Something in front of the page, that has the remote until it closes. */
    private abstract class Box extends Lane {
        final View back = getCurrentFocus();
        final LinearLayout box = column();

        Box() {
            setBackgroundColor(0xB8000000);
            setClickable(true);
            box.setBackground(SettingsActivity.this.box(0xFF2D2E31, 18));
            box.setPadding(dp(32), dp(26), dp(32), dp(26));
        }

        void open(int width, View first) {
            addView(box, new FrameLayout.LayoutParams(dp(width), -2, Gravity.CENTER));
            page.addView(this, new FrameLayout.LayoutParams(-1, -1));
            first.requestFocus();
        }

        abstract void close(boolean yes);

        TextView answer(String text, final boolean yes) {
            TextView v = button(text);
            v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View b, boolean focused) { ((TextView) b).setTextColor(focused ? DARK : TEXT); }
            });
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View b) { close(yes); }
            });
            return v;
        }

        @Override View leave(int direction) { return null; }
    }

    /** Turns Light by day or Quiet at night on or off, and sets when it starts and ends. All of it at once, like the rest. */
    private final class HoursBox extends Box {
        private final boolean day;
        private final TextView now = label("", 16, TEXT);
        private final LinearLayout[] times = new LinearLayout[2];
        private final TextView[] said = new TextView[3];

        HoursBox(final boolean day) {
            this.day = day;
            box.addView(label(day ? "Light by day" : "Quiet at night", 24, TEXT));
            now.setLineSpacing(0, 1.2f);
            now.setPadding(0, dp(10), 0, dp(16));
            now.setMinLines(2);
            box.addView(now);
            View first = null;
            String[] names = {day ? "Light by day" : "Quiet at night", "Starts at", "Ends at"};
            for (int i = 0; i < 3; i++) {
                final int which = i;
                final LinearLayout row = new LinearLayout(SettingsActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), 0, dp(14), 0);
                light(row, SOFT, 9);
                final TextView title = label(names[i], 17, TEXT);
                row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
                said[i] = label("", 17, DIM);
                row.addView(said[i]);
                row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override public void onFocusChange(View v, boolean focused) {
                        title.setTextColor(focused ? DARK : TEXT);
                        update();
                    }
                });
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { change(which, 1); }
                });
                row.setOnKeyListener(new View.OnKeyListener() {
                    @Override public boolean onKey(View v, int key, KeyEvent e) {
                        if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                        if (e.getAction() == KeyEvent.ACTION_DOWN) change(which, key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                        return true;
                    }
                });
                box.addView(row, new LinearLayout.LayoutParams(-1, dp(44)));
                if (i == 0) first = row; else times[i - 1] = row;
            }
            TextView how = label("Left and right to change", 14, DIM);
            how.setPadding(dp(14), dp(8), 0, dp(14));
            box.addView(how);
            box.addView(answer("Done", true), new LinearLayout.LayoutParams(-2, dp(40)));
            update();
            open(460, first);
        }

        private boolean on() { return day ? Theme.lightByDay(look) : Quiet.on(SettingsActivity.this); }
        private Hours hours() { return day ? Theme.day(SettingsActivity.this) : Quiet.hours(SettingsActivity.this); }

        private void change(int which, int by) {
            boolean on = on() ^ which == 0;
            Hours h = which == 0 ? hours() : hours().move(which == 1, by);
            if (day) {
                if (which == 0) own();
                Theme.saveLightByDay(look, on);
                Theme.saveDay(SettingsActivity.this, h);
            } else {
                Quiet.save(SettingsActivity.this, on, h);
            }
            update();
        }

        private void update() {
            Hours h = hours();
            String from = Hours.name(h.from), until = Hours.name(h.until);
            now.setText(day ? "Uses the Light theme from " + from + " until " + until + ", and the theme you chose the rest of the time."
                    : "From " + from + " until " + until + ", the pill is dimmer, with no animations, glow or other movement.");
            String[] values = {on() ? "On" : "Off", from, until};
            for (int i = 0; i < 3; i++) {
                boolean lit = ((View) said[i].getParent()).isFocused();
                said[i].setText(lit ? "\u2039   " + values[i] + "   \u203A" : values[i]);
                said[i].setTextColor(lit ? DARK : DIM);
                if (i > 0) enable(times[i - 1], on());
            }
        }

        @Override void close(boolean yes) {
            popUp = null;
            load();
            back.requestFocus();
            page.removeView(this);
            load();
            mark();
            show();
        }
    }

    /** Says what Surprise me daily does before turning it on. */
    private final class PopUp extends Box {
        PopUp() {
            LinearLayout pictures = new LinearLayout(SettingsActivity.this);
            for (Object look : new Object[] {Pour.AQUARIUM, Theme.BLOCKS, Pour.FIRE, Theme.METER, Pour.TUBE_MAN, Theme.OUTLINE, Pour.ROCKET}) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(27), dp(98));
                p.rightMargin = dp(14);
                pictures.addView(look instanceof Pour ? moving((Pour) look) : still((Theme) look), p);
            }
            box.addView(pictures);
            TextView title = label("Surprise me daily", 24, TEXT);
            title.setPadding(0, dp(18), 0, dp(10));
            box.addView(title);
            TextView what = label("Wake up to a new look every day: a theme, a color and sometimes an animation, with something festive for the holidays.", 16, TEXT);
            what.setLineSpacing(0, 1.2f);
            box.addView(what);
            TextView rest = label("Your size, icon, sound labels and loud warning stay the same. Turn it off anytime to get your own look back.", 15, DIM);
            rest.setLineSpacing(0, 1.2f);
            rest.setPadding(0, dp(10), 0, dp(18));
            box.addView(rest);
            LinearLayout buttons = new LinearLayout(SettingsActivity.this);
            View yes = answer("Turn on", true);
            buttons.addView(yes, new LinearLayout.LayoutParams(-2, dp(40)));
            LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(-2, dp(40));
            second.leftMargin = dp(10);
            buttons.addView(answer("Not now", false), second);
            box.addView(buttons);
            open(560, yes);
        }

        private View moving(Pour look) {
            PourPicture v = new PourPicture(SettingsActivity.this);
            v.set(look, Tint.GRAY.top);
            return v;
        }

        /** A whole pill, scaled down. */
        private View still(Theme t) {
            PillView pill = new PillView(SettingsActivity.this);
            pill.setTheme(t, t == Theme.BLOCKS ? Tint.GREEN : t == Theme.METER ? Tint.PINK : Tint.TEAL);
            pill.setCircle(true);
            pill.setLook(Icon.ORIGINAL, Format.NONE, Modes.NONE);
            pill.set(Style.FILL_NUMBER, 54, 100, false);
            float scale = 98f / PillView.HEIGHT_DP;
            pill.setPivotX(0);
            pill.setPivotY(0);
            pill.setScaleX(scale);
            pill.setScaleY(scale);
            FrameLayout small = new FrameLayout(SettingsActivity.this);
            small.setClipChildren(false);
            // Bigger than its place until it's scaled.
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(PillView.WIDTH_DP), dp(PillView.HEIGHT_DP));
            small.addView(pill, p);
            return small;
        }

        @Override void close(boolean on) {
            popUp = null;
            if (on) Daily.turn(SettingsActivity.this, true);
            if (on || back == null) surprise.open(); else back.requestFocus();
            page.removeView(this);
            load();
            mark();
            show();
        }
    }

    /** Moves the pill with the arrows, at once, so it can be lined up with the TV's own. */
    private final class Mover extends FrameLayout {
        final PillHost pill = new PillHost(SettingsActivity.this);
        private final View from = getCurrentFocus();
        private final int left = Spot.left(SettingsActivity.this), down = Spot.down(SettingsActivity.this);
        private final FrameLayout.LayoutParams at;
        private final TextView where = label("", 20, TEXT);

        Mover() {
            super(SettingsActivity.this);
            setBackgroundColor(0xF0202124);
            setClipChildren(false);
            LinearLayout text = column();
            TextView title = label("Move the pill", 24, TEXT);
            text.addView(title);
            TextView how = label("Use the arrows to move it. Hold one to go faster.\n\nTo see your TV's own pill, press volume up or down. "
                    + "If any of it shows around this one, move this one over it.\n\nOK to keep it here, or Back to undo.", 16, TEXT);
            how.setLineSpacing(0, 1.2f);
            how.setPadding(0, dp(12), 0, 0);
            text.addView(how);
            where.setPadding(0, dp(18), 0, 0);
            text.addView(where);
            addView(text, new FrameLayout.LayoutParams(dp(440), -2, Gravity.CENTER));
            at = new FrameLayout.LayoutParams(dp(PillHost.WIDTH_DP), -1, Gravity.RIGHT);
            addView(pill, at);
            SettingsActivity.this.draw(pill);
            put();
            setFocusable(true);
            setDefaultFocusHighlightEnabled(false);
            page.addView(this, new FrameLayout.LayoutParams(-1, -1));
            requestFocus();
            see(host, false);
            see(pill, VolumeNumberService.host == null);
        }

        private void put() {
            at.rightMargin = dp(VolumeNumberService.rightDp() + Spot.left(SettingsActivity.this) - GlowView.PAD_DP);
            pill.setLayoutParams(at);
            pill.setDown(Spot.down(SettingsActivity.this));
            where.setText(Spot.moved(SettingsActivity.this) ? "Moved " + Spot.words(SettingsActivity.this) : "Not moved");
            VolumeNumberService.follow();
        }

        @Override public boolean onKeyDown(int key, KeyEvent e) {
            if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
                if (e.getRepeatCount() == 0) close(true);
                return true;
            }
            int by = e.getRepeatCount() > 3 ? 6 : 1;
            int x = key == KeyEvent.KEYCODE_DPAD_LEFT ? by : key == KeyEvent.KEYCODE_DPAD_RIGHT ? -by : 0;
            int y = key == KeyEvent.KEYCODE_DPAD_DOWN ? by : key == KeyEvent.KEYCODE_DPAD_UP ? -by : 0;
            if (x == 0 && y == 0) return super.onKeyDown(key, e);
            int right = VolumeNumberService.rightDp();
            // Always all on the screen.
            Spot.save(SettingsActivity.this, Math.max(-right, Math.min(960 - PillView.WIDTH_DP - right, Spot.left(SettingsActivity.this) + x)),
                    Math.max(-MOST_DOWN, Math.min(MOST_DOWN, Spot.down(SettingsActivity.this) + y)));
            put();
            return true;
        }

        void close(boolean keep) {
            if (!keep) Spot.save(SettingsActivity.this, left, down);
            put();
            mover = null;
            if (from != null) from.requestFocus();
            page.removeView(this);
            makeWay();
            mark();
        }
    }

    private static final int MOST_DOWN = (540 - PillView.HEIGHT_DP) / 2;

    @Override protected void onPause() {
        screen = null;
        system.removeCallbacks(ask);
        stopActing();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        screen = this;
        makeWay();
        boolean on = VolumeNumberService.enabled(this);
        status.setVisibility(on ? View.GONE : View.VISIBLE);
        if (surprising != null) { // it may be another day
            load();
            show();
        }
        boolean ask = format != FormatStyle.HIDE || allowed.any(); // turned off means no network use
        system.setVisibility(ask ? View.VISIBLE : View.GONE);
        if (!ask) return;
        system.setText("Sound system: looking\u2026");
        tries = 0;
        ask();
    }

    private void ask() {
        sounds.read(allowed, new SoundSystem.Callback() {
            @Override public void onSound(final SoundSystem.Sound sound) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (screen != SettingsActivity.this) return;
                        if (sound.name == null && ++tries < 6) { // finding one that isn't known yet takes a few seconds
                            system.postDelayed(ask, 1500);
                            return;
                        }
                        system.setText("Sound system: " + (sound.name != null ? sound.name
                                + (sound.raw != null ? ", which is new here. Report your TV to say if it works" : "")
                                : "not recognized or not playing the TV, so only the volume shows"));
                        live = sound.modes;
                        Format f = sound.format;
                        if (!f.equals(Format.NONE) && !f.ordinary()) sample = f;
                        show();
                    }
                });
            }
        });
    }

    @Override protected void onDestroy() {
        sounds.close();
        super.onDestroy();
    }

    /** The theme and animation of an input, or the usual ones. */
    private void loadLook(String input) {
        look = Look.of(this, input);
        theme = Theme.load(look);
        lightByDay = Theme.lightByDay(look);
        for (Theme t : Theme.values()) {
            tints[t.ordinal()] = Tint.load(look, t);
            plain[t.ordinal()] = Theme.plainNumber(look, t);
        }
        rotation = Rotation.load(look);
        pour = rotation.current(look);
        daily = Daily.now(look);
    }

    /** The input whose look is being changed here, or null. */
    static String editing() { return screen == null ? null : screen.edited; }

    static boolean open() { return screen != null; }

    private String nameOf(String input) {
        for (Inputs.Input i : plugged) if (i.id.equals(input)) return i.name;
        return "";
    }

    private void load() {
        loadLook(edited);
        surprising = Daily.now(this);
        if (edited != null) daily = null; // choosing a look for it takes it out of the daily ones
        stay = Spot.stay(this);
        larger = PillHost.larger(this);
        always = VolumeNumberService.always(this);
        warns = LoudWarning.enabled(this);
        warning = LoudWarning.load(this);
        style = Style.load(this);
        icon = Icon.load(this);
        format = FormatStyle.load(this);
        stereo = FormatStyle.labelsStereo(this);
        allowed = Modes.allowed(this);
        glow = GlowView.enabled(this);
        glowTint = Tint.loadGlow(this);
        move = Move.load(this);
        resize = Resize.load(this);
        growNumber = PillView.numberGrows(this);
        muteStyle = MuteStyle.load(this);
        crossed = MuteStyle.Crossed.load(this);
        muteTint = Tint.loadMute(this);
    }

    /** Whether the animations have their own look, so the theme can't be seen. Plain colors, sand and water go with any theme but the 8-bit ones. */
    private boolean covers(Theme theme, Rotation rotation, Pour pour) {
        if (theme.pixels()) return pour != Pour.NONE || rotation.turns();
        if (!rotation.turns()) return pour.scene();
        Set<Pour> out = Rotation.hidden(this);
        for (Pour p : Pour.values()) if (p.scene() && !out.contains(p)) return true;
        return false;
    }

    private boolean covered() { return covers(theme, rotation, pour); }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    /** A place on the page, in dp. */
    private FrameLayout.LayoutParams place(int x, int y, int width, int height) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(width < 0 ? width : dp(width), height < 0 ? height : dp(height));
        p.setMargins(dp(x), dp(y), 0, 0);
        return p;
    }

    /** Lets the remote highlight it. Selected shows more softly. */
    private void light(View v, int selected, int round) {
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, box(TEXT, round));
        bg.addState(new int[] {android.R.attr.state_selected}, box(selected, round));
        v.setBackground(bg);
        v.setFocusable(true);
        v.setClickable(true);
        v.setDefaultFocusHighlightEnabled(false);
    }

    private GradientDrawable box(int color, int round) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(round));
        return d;
    }

    private TextView button(String text) {
        TextView v = label(text, 15, TEXT);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(16), 0, dp(16), 0);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, box(TEXT, 9));
        bg.addState(new int[] {android.R.attr.state_selected}, box(CHOSEN, 9));
        bg.addState(new int[] {}, box(0xFF3C4043, 9));
        v.setBackground(bg);
        v.setFocusable(true);
        v.setClickable(true);
        v.setDefaultFocusHighlightEnabled(false);
        return v;
    }

    private TextView addButton(Section section, LinearLayout to, String text, Row choice) {
        TextView v = button(text);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -1);
        if (to.getChildCount() > 0) p.leftMargin = dp(8);
        to.addView(v, p);
        wire(section, v, v, choice);
        return v;
    }

    /** A row with no picture. */
    private View addPlain(Section section, String text, Row choice) {
        TextView v = button(text);
        v.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(ROW_DP));
        p.bottomMargin = dp(8);
        section.choices.addView(v, p);
        wire(section, v, v, choice);
        return v;
    }

    private LinearLayout add(Section section, String text, View picture, Row choice) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), 0, dp(12), 0);
        light(row, SOFT, 9);
        if (picture != null) row.addView(new Tile(this, picture), new LinearLayout.LayoutParams(dp(PillView.WIDTH_DP), dp(29)));
        TextView title = label(text, 16, TEXT);
        title.setPadding(dp(picture != null ? 13 : 0), 0, 0, 0);
        choice.mark = label("\u2713", 16, TEXT);
        // The check mark and any colors come right after the name.
        row.addView(title, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
        beside.leftMargin = dp(10);
        beside.rightMargin = dp(10);
        row.addView(choice.mark, beside);
        row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        section.choices.addView(row, new LinearLayout.LayoutParams(dp(ROW_WIDTH), dp(ROW_DP)));
        wire(section, row, title, choice);
        return row;
    }

    /** One with a switch in place of the check mark, and maybe a second line. */
    private LinearLayout addSwitch(Section section, String text, String more, View picture, final Row choice) {
        LinearLayout row = add(section, text, picture, choice);
        row.removeView(choice.mark);
        choice.mark = null;
        if (more != null) {
            TextView title = (TextView) row.getChildAt(picture != null ? 1 : 0);
            explain(row, title, text, more);
        }
        Switch v = new Switch(this) {
            @Override boolean on() { return choice.chosen(); }
        };
        switches.add(v);
        row.addView(v, new LinearLayout.LayoutParams(dp(31), dp(17)));
        return row;
    }

    /** Previews a choice while it's highlighted, and saves it with OK. */
    private void wire(Section section, final View v, final TextView title, final Row choice) {
        rows.add(choice);
        if (section != null) {
            section.views.add(v);
            section.mine.add(choice);
        }
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View x, boolean focused) {
                if (title != null) title.setTextColor(focused ? DARK : TEXT);
                if (choice.mark != null) choice.mark.setTextColor(focused ? DARK : TEXT);
                if (choice.said != null) choice.said.setTextColor(focused ? CHOSEN : DIM);
                if (!focused) {
                    choice.left();
                    return;
                }
                highlighted = choice;
                plain();
                load(); // drop whatever the last highlighted row was previewing
                mark(); // what's chosen, before this one's preview
                String hint = choice.hint();
                choice.choose();
                show();
                load();
                say(hint);
            }
        });
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                choice.click();
                if (popUp != null) return; // it asks first
                if (mover != null) return;
                Section in = section(choice);
                if (in == themes || in == animations) own();
                if (in == surprise || in == inputs) load(); else save();
                if (in != inputs) daily = edited != null ? null : Daily.now(SettingsActivity.this);
                mark();
                show();
                if (highlighted != null) {
                    String hint = highlighted.hint();
                    say(hint);
                }
            }
        });
    }

    private Section section(Row row) {
        for (Section s : sections) if (s.mine.contains(row)) return s;
        return null;
    }

    private void say(String what) {
        hint.setText(what.isEmpty() ? "Left to go back" : what + "  \u00B7  Left to go back");
    }

    /** An input gets its own look once one is chosen for it. */
    private void own() {
        if (edited == null) return;
        Look.give(this, edited);
        look = Look.of(this, edited);
    }

    private void save() {
        theme.save(look);
        Theme.saveLightByDay(look, lightByDay);
        PillHost.saveLarger(this, larger);
        VolumeNumberService.saveAlways(this, always);
        warning.save(this, warns);
        for (Theme t : Theme.values()) {
            tints[t.ordinal()].save(look, t);
            if (t.pixels()) Theme.savePlainNumber(look, t, plain[t.ordinal()]);
        }
        style.save(this);
        icon.save(this);
        format.save(this);
        FormatStyle.saveLabelsStereo(this, stereo);
        allowed.saveAllowed(this);
        GlowView.saveEnabled(this, glow);
        glowTint.saveGlow(this);
        move.save(this);
        resize.save(this);
        PillView.saveNumberGrows(this, growNumber);
        rotation.save(look);
        if (rotation == Rotation.SINGLE) pour.save(look); // otherwise it's only having its turn
        muteStyle.save(this);
        crossed.save(this);
        muteTint.saveMute(this);
        Spot.saveStay(this, stay);
    }

    private Tint.Dots addDots(LinearLayout row, Enum<?>[] all) {
        Tint.Dots v = new Tint.Dots(this, all);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(v.widthDp()), dp(16));
        p.rightMargin = dp(8);
        row.addView(v, 3, p);
        return v;
    }

    /** Grays out a row that can't do anything now, and skips it. */
    private static void enable(View row, boolean on) {
        row.setAlpha(on ? 1 : 0.4f);
        row.setFocusable(on);
        row.setClickable(on);
    }

    private static void see(View v, boolean on) { v.setVisibility(on ? View.VISIBLE : View.INVISIBLE); }

    /** Shows which choices are in use, here and in the list. */
    private void mark() {
        for (Row r : rows) if (r.mark != null) see(r.mark, r.chosen());
        for (Switch s : switches) s.update();
        // Only what's chosen shows its colors.
        for (Theme t : Theme.values()) {
            themeDots[t.ordinal()].choose(tints[t.ordinal()]);
            see(themeDots[t.ordinal()], t == theme && !covered());
        }
        for (Icon i : Icon.values()) {
            Tint.Dots v = circleDots[i.ordinal()];
            if (v == null) continue;
            v.choose(i.circled(this, pour != Pour.NONE) ? Icon.Circle.WITH : Icon.Circle.WITHOUT);
            see(v, icon == i);
        }
        muteDots.choose(muteTint);
        see(muteDots, muteStyle == MuteStyle.WORD);
        crossedDots.choose(crossed);
        see(crossedDots, muteStyle == MuteStyle.CROSSED);
        warningWedge.set(warning);
        see(warningWedge, warns);
        moveDots.choose(move);
        see(moveDots, move != Move.NONE);
        sizeDots.choose(resize);
        see(sizeDots, resize != Resize.NONE);
        glowDots.choose(glowTint);
        see(glowDots, glow);
        String whose = edited == null ? "" : " for " + nameOf(edited);
        themes.header.setText("Theme" + whose + (covered() ? " \u2013 OK turns off the animation" : ""));
        animations.header.setText("Animation" + whose);
        inputs.say(edited != null ? nameOf(edited) : "Same look for all");
        for (Inputs.Input i : plugged) if (edited == null && Look.has(this, i.id)) inputs.say("Different looks");
        for (Runnable v : values) v.run();
        for (int i = 0; i < Rotation.values().length; i++) animations.views.get(i).setSelected(rotation.ordinal() == i);
        for (LookPicture look : looks) look.cell.setSelected(look.chosen());

        boolean on = daily != null;
        boolean surprises = surprising != null;
        surprise.say(surprises ? "On" : "Off");
        String why = "Surprise me daily is choosing this.\n\nTo choose it yourself, turn that off, or keep today's look and change it from there.";
        themes.replace(on ? why : null);
        animations.replace(on ? why : null);
        themes.say(on ? "Chosen daily" : lightByDay ? "Light by day" : theme.title);
        themes.dot.set(tints[theme.ordinal()]);
        themes.dot.setVisibility(on || lightByDay ? View.GONE : View.VISIBLE);
        animations.say(on ? "Chosen daily" : rotation == Rotation.OFF ? "Off" : rotation == Rotation.SINGLE ? pour.title
                : rotation == Rotation.ORDER ? "In order" : "Shuffled");
        volumes.say(style.title);
        int effects = (glow ? 1 : 0) + (move != Move.NONE ? 1 : 0) + (resize != Resize.NONE ? 1 : 0) + (growNumber && style.number ? 1 : 0);
        changes.say(effects == 0 ? "Nothing extra" : effects > 1 ? effects + " effects" : glow ? "Glow" : move == Move.RAISE ? "Raise"
                : move == Move.PRESS ? "Press" : resize == Resize.GROW ? "Grow" : resize == Resize.SHRINK ? "Shrink" : "Grow the number");
        icons.say(icon == Icon.NONE ? "Hidden" : icon.title);
        mutes.say(muteStyle.title);
        labels.say(format == FormatStyle.HIDE ? "Hidden" : format.title);
        today.setText(surprises ? surprising.title() : kept ? "It's yours now" : "");
        today.setVisibility(surprises || kept ? View.VISIBLE : View.GONE);
        todayNote.setText(surprises ? "That's today's look. A new one arrives overnight."
                : kept ? "You can change it like any other look." : "A theme, a color and sometimes an animation. Your own look comes back when you turn it off.");
        anotherRow.setVisibility(surprises ? View.VISIBLE : View.GONE);
        keepRow.setVisibility(surprises ? View.VISIBLE : View.GONE);
    }

    /** Shows the highlighted choice on the preview, and on the real pill if it's open. */
    private void show() {
        if (host == null) return;
        for (Theme t : Theme.values()) {
            themePictures[t.ordinal()].setTheme(t, tints[t.ordinal()]);
            themePictures[t.ordinal()].setPlainNumber(plain[t.ordinal()]);
        }
        enable(fontRow, blockyNow());
        mutePicture.setMuteStyle(MuteStyle.WORD, crossed, muteTint);
        crossedPicture.setMuteStyle(MuteStyle.CROSSED, crossed, muteTint);
        glowPicture.setTint(glowTint);
        warningPicture.setWarnAt(warning.volume);
        warningPicture.set(Style.FILL_NUMBER, warning.volume, 100, false);
        for (Icon i : Icon.values()) iconPictures[i.ordinal()].setCircle(i.circled(this, pour != Pour.NONE));
        see(raisePicture, move != Move.PRESS);
        see(pressPicture, move == Move.PRESS);
        sizePicture.setShrinks(resize == Resize.SHRINK);

        // What's saved counts, not what's only being previewed.
        Rotation turns = Rotation.load(look);
        Set<Pour> out = Rotation.hidden(this);
        Theme now = Theme.now(this, theme, lightByDay);
        for (LookPicture look : looks) {
            look.picture.set(look.look, tints[now.ordinal()].top);
            look.picture.setAlpha(turns.turns() && out.contains(look.look) ? 0.25f : 1);
        }
        see(whichRows, turns.turns());
        for (int i = 0; i < Rotation.values().length; i++) animations.views.get(i).setNextFocusDownId(turns.turns() ? whichRows.getId() : View.NO_ID); // or it would be passed by
        whichRows.setText(Rotation.Rows.load(this).title);
        boolean picture = highlighted instanceof LookPicture;
        lookName.setText(picture ? ((LookPicture) highlighted).look.title + (turns.turns() && out.contains(pour) ? " \u2013 left out" : "")
                : turns == Rotation.OFF ? "" : turns == Rotation.SINGLE ? turns.current(look).title : "Every 15 minutes");
        enable(growRow, Style.load(this).number); // or there's nothing to grow
        shownStyle = style;
        draw(host);
        if (VolumeNumberService.host != null) draw(VolumeNumberService.host);
    }

    private void draw(PillHost to) {
        boolean quiet = previewQuiet && Quiet.on(this);
        to.setDim(quiet);
        Theme now = daily != null ? daily.theme : previewTheme ? theme : Theme.now(this, theme, lightByDay);
        to.pill.setTheme(now, daily != null ? daily.tint : tints[now.ordinal()]);
        to.pill.setPlainNumber(plain[now.ordinal()]);
        to.pill.setWarnAt(warns ? warning.volume : 0);
        boolean tv = always && !VolumeNumberService.isArcActive(getSystemService(AudioManager.class));
        to.setSize(larger, tv);
        Icon icon = tv ? this.icon.withoutSoundSystem() : this.icon;
        to.pill.setCircle(icon.circled(this, pour != Pour.NONE));
        to.pill.setLook(icon, format.apply(previewStereo ? Format.STEREO : sample, stereo),
                allowed.and(new Modes(live.night || previewModes.night, live.speech || previewModes.speech)));
        to.pill.setMuteStyle(muteStyle, crossed, muteTint);
        to.setEffects(glow && !quiet, glowTint, quiet ? Move.NONE : move, quiet ? Resize.NONE : resize, growNumber,
                quiet ? Pour.NONE : daily != null ? daily.pour : pour);
        if (quiet && now.pale()) to.pill.setTheme(Theme.FILL, Tint.GRAY);
        float volume = setVolume(to);
        to.settle(volume); // only the remote's volume keys pour, or it would at every row
        to.react(volume, true);
    }

    /** Puts the TV's volume on a pill, and returns it from 0 to 1. */
    private float setVolume(PillHost to) {
        if (to == host && acting >= 0) {
            boolean mutes = ACT[acting] < 0;
            to.pill.set(shownStyle, mutes ? 60 : ACT[acting], 100, mutes);
            return mutes ? 0 : ACT[acting] / 100f;
        }
        AudioManager audio = getSystemService(AudioManager.class);
        boolean muted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        int volume = muted ? VolumeNumberService.lastVolume : audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        if (previewLoud && to == host) volume = Math.max(volume, warning.volume * max / 100);
        to.pill.set(shownStyle, volume, max, muted || previewMuted);
        return Math.max(0, volume) / (float) max;
    }

    /** The real pill opened or closed. */
    static void pillChanged() {
        if (screen != null) screen.makeWay();
    }

    /** Hides the preview while the real pill is open in the same spot, so there's only ever one. */
    private void makeWay() {
        host.removeCallbacks(hidePreview);
        if (mover != null) {
            see(mover.pill, VolumeNumberService.host == null);
            return;
        }
        if (VolumeNumberService.host != null) {
            host.postDelayed(hidePreview, 150); // once the real one has been drawn
        } else {
            host.settle(setVolume(host));
            host.setVisibility(View.VISIBLE);
        }
    }

    private TextView label(String text, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** On to the right, off to the left. */
    private abstract static class Switch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean on;

        Switch(Context context) { super(context); }

        abstract boolean on();

        void update() {
            on = on();
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2;
            paint.setColor(on ? 0xFF1E8E3E : 0xFF80868B);
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(on ? w - r : r, r, r * 0.74f, paint);
        }
    }

    /** The theme's color, in the list. */
    private static final class Dot extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Dot(Context context) { super(context); }

        void set(Tint tint) {
            paint.setColor(tint.bottom);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float r = getWidth() / 2f;
            int color = paint.getColor();
            paint.setColor(0xFF80868B); // a rim, so white shows up when it's highlighted
            canvas.drawCircle(r, r, r, paint);
            paint.setColor(color);
            canvas.drawCircle(r, r, r - getResources().getDisplayMetrics().density * 0.7f, paint);
        }
    }
}
