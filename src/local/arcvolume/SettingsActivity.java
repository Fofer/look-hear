package local.arcvolume;

import android.app.Activity;
import android.graphics.Paint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Remote-friendly settings; the preview follows the highlighted row. */
public class SettingsActivity extends Activity {
    private static final int RESET_DP = 64;
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124;

    private Theme theme;
    // One for each theme.
    private final Tint[] tints = new Tint[Theme.values().length];
    private final PillView[] themePictures = new PillView[tints.length];
    private final Tint.Dots[] dots = new Tint.Dots[tints.length];
    private Style style;
    private Icon icon;
    private final PillView[] iconPictures = new PillView[Icon.values().length];
    private final Tint.Dots[] circleDots = new Tint.Dots[Icon.values().length];
    private FormatStyle format;
    private boolean stereo;
    private Modes allowed; // mode icons the user wants
    private Modes live = Modes.NONE; // modes on at the soundbar now
    private Modes previewModes = Modes.NONE; // while a mode row is highlighted
    private boolean previewStereo; // while a stereo row is highlighted
    private Format sample = Format.decode(59); // Atmos, unless the soundbar says otherwise
    private final List<Row> rows = new ArrayList<>();
    private boolean glow;
    private Tint glowTint;
    private GlowView glowPicture;
    private Tint.Dots glowDots;
    private static SettingsActivity screen; // while it's in front
    private PillHost host; // the preview
    private Style shownStyle; // on the preview, which may not be chosen yet
    private final Runnable hidePreview = new Runnable() {
        @Override public void run() { host.setVisibility(View.INVISIBLE); }
    };
    private Move move;
    private View raisePicture, pressPicture;
    private Tint.Dots moveDots;
    private Resize resize;
    private PillHost.SizeThumbnail sizePicture;
    private Tint.Dots sizeDots;
    private boolean growNumber;
    private Pour pour;
    private Rotation rotation;
    private Set<Pour> hidden;
    private Pour sceneAt = Pour.LAVA, pourAt = Pour.COLOR; // what the two rows show while they all take turns
    private Rotation.Thumbnail rotationPicture;
    private TextView rotationTitle, animationsHeader, themeHeader;
    private Tint.Dots rotationDots;
    private LinearLayout anyRow, largerRow; // the switches at the top
    private Switch anySwitch, largerSwitch;
    // The rows that don't matter while the last choice of their section, Hide, is chosen.
    private final LinearLayout[] iconRows = new LinearLayout[Icon.values().length - 1], formatRows = new LinearLayout[FormatStyle.values().length - 1];
    private LinearLayout stereoRow;
    private Rotation.RowsThumbnail rowsPicture; // which rows take turns
    private LinearLayout rowsRow;
    private LinearLayout[] lookRows; // scenes and pours
    private View rotationRow, firstVolume; // above and below them
    private TextView rowsTitle;
    private Tint.Dots rowsDots;
    private final LinearLayout[] themeRows = new LinearLayout[Theme.values().length];
    private PourView.Thumbnail pourPicture;
    private Scene.Thumbnail pourScene, scenePicture;
    private View motionPicture;
    private TextView pourTitle, sceneTitle;
    private Tint.Dots pourDots, sceneDots;
    private MuteStyle muteStyle;
    private MuteStyle.Crossed crossed;
    private Tint muteTint;
    private PillView mutePicture;
    private Tint.Dots muteDots;
    private PillView crossedPicture;
    private Tint.Dots crossedDots;
    private boolean lightByDay;
    private boolean larger;
    private boolean always;
    private View growRow, aboveGrow;
    private boolean warns;
    private LoudWarning warning;
    private PillView warningPicture;
    private LoudWarning.Wedge warningWedge;
    private boolean previewTheme; // while a theme's row is highlighted, whatever the time
    private boolean previewLoud; // while the warning's row is highlighted
    private boolean previewMuted; // while a mute row is highlighted
    private TextView status;
    private TextView system;
    private SoundSystem.Finder sounds;
    private int tries;
    private final Runnable ask = new Runnable() {
        @Override public void run() { ask(); }
    };

    /** One row. choose() previews it in memory; click() makes the change that gets saved. */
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

    private abstract class Row {
        TextView mark;
        abstract boolean chosen();
        abstract void choose();
        void click() { choose(); }
        void left() { }
        /** OK was held down. False if that's the same as pressing it. */
        boolean hold() { return false; }
    }

    /** A row of looks: OK chooses the next one, or only looks through them while they all take turns. */
    private abstract class Looks extends Row {
        final Pour[] looks;
        Looks(Pour[] looks) { this.looks = looks; }
        abstract Pour at();
        abstract void move(Pour to);
        @Override boolean chosen() { return rotation.turns() ? Rotation.Rows.load(SettingsActivity.this).has(looks[0]) : pour.in(looks); }
        @Override void choose() {
            if (rotation.turns() || !chosen()) pour = at();
            act();
        }
        @Override void click() {
            act();
            boolean first = !rotation.turns() && (rotation == Rotation.OFF || !pour.in(looks)); // it isn't in use yet
            pour = first ? at() : (rotation.turns() ? at() : pour).next(looks);
            if (pour == Pour.NONE) pour = looks[0];
            move(pour);
            if (!rotation.turns()) {
                rotation = Rotation.SINGLE;
                return;
            }
            if (!hidden.contains(pour)) Rotation.start(SettingsActivity.this, pour); // so the next change of volume shows it
        }
        @Override void left() { stopActing(); }
        @Override boolean hold() {
            if (!rotation.turns()) return false;
            Rotation.toggleHidden(SettingsActivity.this, at());
            return true;
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        load();
        sounds = new SoundSystem.Finder(this);

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(DARK);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(dp(48), 0, dp(48), 0);

        LinearLayout main = column();
        LinearLayout name = new LinearLayout(this); // side by side, as there's no room for another line
        name.addView(label(getString(R.string.app_name), 24, TEXT));
        TextView tagline = label(getString(R.string.tagline), 14, DIM);
        tagline.setPadding(dp(12), 0, 0, 0);
        name.addView(tagline);
        main.addView(name);
        status = label("Turned off. Switch on Look Hear in the TV's Accessibility settings.",
                14, 0xFFFDD663);
        main.addView(status);
        system = label("", 14, DIM);
        main.addView(system);
        LinearLayout columns = new LinearLayout(this);
        LinearLayout left = column(), middle = column(), right = column();
        for (LinearLayout list : new LinearLayout[] {left, middle, right}) {
            LinearLayout.LayoutParams third = new LinearLayout.LayoutParams(0, -2, 1);
            if (list != left) third.leftMargin = dp(12);
            columns.addView(list, third);
        }
        main.addView(columns);
        root.addView(main, new LinearLayout.LayoutParams(0, -2, 1));

        View focus = null;
        themeHeader = header(left, "Theme");
        for (final Theme t : Theme.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setTheme(t, tints[t.ordinal()]);
            themePictures[t.ordinal()] = picture;
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.setSample(Style.FILL_NUMBER, false);
            LinearLayout v = add(left, t.title, picture, new Row() {
                @Override boolean chosen() { return theme == t && !covered(); }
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
            });
            themeRows[t.ordinal()] = v;
            if (t == theme) focus = v;
            dots[t.ordinal()] = addDots(v, Tint.choices(t));
        }
        add(left, "Light by day", PillHost.dayThumbnail(this), new Row() {
            @Override boolean chosen() { return lightByDay; }
            @Override void choose() { lightByDay = true; }
            @Override void click() { lightByDay = !lightByDay; }
        });
        animationsHeader = header(middle, "Animations");
        rotationPicture = new Rotation.Thumbnail(this);
        LinearLayout rotationRow = add(middle, "", rotationPicture, new Row() {
            @Override boolean chosen() { return false; } // its dots show it
            @Override void choose() { }
            @Override void click() {
                follow();
                rotation = rotation.next();
                pour = rotation.current(SettingsActivity.this);
                if (rotation == Rotation.SINGLE && pour == Pour.NONE) pour = sceneAt;
            }
        });
        rotationTitle = (TextView) rotationRow.getChildAt(1);
        rotationDots = addDots(rotationRow, Rotation.values());
        rowsPicture = new Rotation.RowsThumbnail(this);
        rowsRow = add(middle, "", rowsPicture, new Row() {
            @Override boolean chosen() { return false; } // its dots show it
            @Override void choose() { }
            @Override void click() {
                Rotation.Rows.load(SettingsActivity.this).next(SettingsActivity.this).save(SettingsActivity.this);
                pour = rotation.current(SettingsActivity.this);
                if (pour.in(Pour.SCENES)) sceneAt = pour;
                if (pour.in(Pour.POURS)) pourAt = pour;
            }
        });
        rowsTitle = (TextView) rowsRow.getChildAt(1);
        rowsDots = addDots(rowsRow, Rotation.Rows.values());
        scenePicture = new Scene.Thumbnail(this);
        motionPicture = Scene.motionThumbnail(this);
        FrameLayout scenes = new FrameLayout(this);
        scenes.addView(motionPicture);
        scenes.addView(scenePicture);
        LinearLayout sceneRow = add(middle, "Scenes", scenes, new Looks(Pour.SCENES) {
            @Override Pour at() { return sceneAt; }
            @Override void move(Pour to) { sceneAt = to; }
        });
        sceneTitle = (TextView) sceneRow.getChildAt(1);
        sceneDots = addDots(sceneRow, Pour.SCENES);
        pourPicture = new PourView.Thumbnail(this);
        pourScene = new Scene.Thumbnail(this);
        FrameLayout pours = new FrameLayout(this);
        pours.addView(pourPicture);
        pours.addView(pourScene);
        LinearLayout pourRow = add(middle, "Pour", pours, new Looks(Pour.POURS) {
            @Override Pour at() { return pourAt; }
            @Override void move(Pour to) { pourAt = to; }
        });
        pourTitle = (TextView) pourRow.getChildAt(1);
        pourDots = addDots(pourRow, Pour.POURS);
        lookRows = new LinearLayout[] {sceneRow, pourRow};
        header(middle, "Volume");
        final int volumeAt = middle.getChildCount();
        for (final Style s : Style.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.setSample(s, false);
            add(middle, s.title, picture, new Row() {
                @Override boolean chosen() { return style == s; }
                @Override void choose() { style = s; }
            });
        }
        warningPicture = PillView.volumeSlice(this);
        warningPicture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
        LinearLayout warningRow = add(middle, "Warn when loud", warningPicture, new Row() {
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
        });
        warningWedge = new LoudWarning.Wedge(this);
        LinearLayout.LayoutParams wedge = new LinearLayout.LayoutParams(dp(LoudWarning.Wedge.WIDTH_DP), dp(16));
        wedge.rightMargin = dp(6);
        warningRow.addView(warningWedge, 2, wedge);
        header(middle, "When the volume changes");
        glowPicture = new GlowView(this, true);
        LinearLayout glowRow = add(middle, "Glow", glowPicture, new Row() {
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
        });
        glowDots = addDots(glowRow, Tint.glows());
        // OK goes through these two like the colors, then turns it off.
        raisePicture = new DropLightView(this, true);
        pressPicture = new WellView(this, WellView.Part.THUMBNAIL);
        FrameLayout movePicture = new FrameLayout(this);
        movePicture.addView(raisePicture);
        movePicture.addView(pressPicture);
        moveDots = addDots(add(middle, "Raise / press the pill", movePicture, new Row() {
            @Override boolean chosen() { return move != Move.NONE; }
            @Override void choose() { if (move == Move.NONE) move = Move.RAISE; }
            @Override void click() { move = move.next(); }
        }), new Move[] {Move.RAISE, Move.PRESS});
        sizePicture = new PillHost.SizeThumbnail(this);
        sizeDots = addDots(add(middle, "Grow / shrink the pill", sizePicture, new Row() {
            @Override boolean chosen() { return resize != Resize.NONE; }
            @Override void choose() { if (resize == Resize.NONE) resize = Resize.GROW; }
            @Override void click() { resize = resize.next(); }
        }), new Resize[] {Resize.GROW, Resize.SHRINK});
        growRow = add(middle, "Grow the number", PillHost.numberThumbnail(this), new Row() {
            @Override boolean chosen() { return growNumber; }
            @Override void choose() { growNumber = true; }
            @Override void click() { growNumber = !growNumber; }
        });
        aboveGrow = middle.getChildAt(middle.getChildCount() - 2);
        aboveGrow.setId(View.generateViewId());
        header(right, "When it's muted");
        for (final MuteStyle m : MuteStyle.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.setMuteStyle(m, crossed, muteTint);
            picture.setSample(Style.NUMBER, true);
            LinearLayout row = add(right, m.title, picture, new Row() {
                @Override boolean chosen() { return muteStyle == m; }
                @Override void choose() { muteStyle = m; previewMuted = true; }
                @Override void click() {
                    // If it's already chosen, OK moves on to the next color or thing to cross out.
                    if (m == MuteStyle.WORD && muteStyle == m) muteTint = muteTint.next(Tint.mutes());
                    if (m == MuteStyle.CROSSED && muteStyle == m) crossed = crossed.next();
                    choose();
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
        header(right, "Surround sound");
        for (final FormatStyle f : FormatStyle.values()) {
            PillView picture = PillView.formatSlice(this);
            picture.setLook(Icon.NONE, f.apply(sample, true), Modes.NONE);
            LinearLayout row = add(right, f.title, picture, new Row() {
                @Override boolean chosen() { return format == f; }
                @Override void choose() { format = f; }
            });
            if (f != FormatStyle.HIDE) formatRows[f.ordinal()] = row;
        }
        header(right, "Plain stereo or mono");
        for (final boolean on : new boolean[] {true, false}) {
            PillView picture = PillView.formatSlice(this);
            picture.setLook(Icon.NONE, on ? Format.STEREO : Format.NONE, Modes.NONE);
            LinearLayout row = add(right, on ? "Label it" : "Hide", picture, new Row() {
                @Override boolean chosen() { return stereo == on; }
                @Override void choose() { stereo = on; previewStereo = true; }
            });
            if (on) stereoRow = row;
        }
        header(right, "Show an icon when it's on");
        for (final boolean night : new boolean[] {true, false}) {
            final Modes only = new Modes(night, !night);
            PillView picture = PillView.modeSlice(this);
            picture.setLook(Icon.NONE, Format.NONE, only);
            add(right, night ? "Night Sound" : "Speech Enhancement", picture, new Row() {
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
        firstVolume = middle.getChildAt(volumeAt);
        firstVolume.setId(View.generateViewId());
        this.rotationRow = rotationRow;
        rotationRow.setId(View.generateViewId());
        header(left, "Icon");
        for (final Icon i : Icon.values()) {
            PillView picture = PillView.iconSlice(this);
            picture.setLook(i, Format.NONE, Modes.NONE);
            LinearLayout row = add(left, i.title, picture, new Row() {
                @Override boolean chosen() { return icon == i; }
                @Override void choose() { icon = i; }
                @Override void click() {
                    // If it's already chosen, OK puts a circle behind it or takes it away.
                    boolean animated = pour != Pour.NONE;
                    if (icon == i && i.round()) i.saveCircled(SettingsActivity.this, animated, !i.circled(SettingsActivity.this, animated));
                    choose();
                }
            });
            iconPictures[i.ordinal()] = picture;
            if (i != Icon.NONE) iconRows[i.ordinal()] = row;
            if (i.round()) circleDots[i.ordinal()] = addDots(row, Icon.Circle.values());
        }

        host = new PillHost(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                dp(PillHost.WIDTH_DP), dp(PillHost.HEIGHT_DP));
        // Exactly where the real pill opens: against the edge, which the root's padding keeps things off.
        int shift = 24 - VolumeNumberService.rightDp(); // these margins suit a pill 24 dp from the edge
        p.setMargins(dp(46 + shift), 0, dp(-48 - shift), 0);
        root.setClipToPadding(false);
        root.setClipChildren(false); // the larger pill is bigger than its place
        root.addView(host, p);
        FrameLayout screen = new FrameLayout(this);
        screen.addView(root);
        LinearLayout corner = column();
        addReset(corner);
        FrameLayout.LayoutParams under = new FrameLayout.LayoutParams(dp(RESET_DP), -2, Gravity.BOTTOM | Gravity.RIGHT);
        // Centered under the preview.
        under.setMargins(0, 0, dp(VolumeNumberService.rightDp() + (PillView.WIDTH_DP - RESET_DP) / 2), dp(14));
        screen.addView(corner, under);
        // These are about all of it, so they're level with the name, as switches.
        LinearLayout top = new LinearLayout(this);
        largerRow = add(top, "Larger pill", PillHost.largerThumbnail(this), new Row() {
            @Override boolean chosen() { return larger; }
            @Override void choose() { larger = true; }
            @Override void click() { larger = !larger; }
        });
        largerSwitch = addSwitch(largerRow);
        anyRow = add(top, "Show on any speakers", PillHost.anySpeakersThumbnail(this), new Row() {
            @Override boolean chosen() { return always; }
            @Override void choose() { always = true; }
            @Override void click() { always = !always; }
        });
        anySwitch = addSwitch(anyRow);
        anyRow.setId(View.generateViewId());
        right.getChildAt(1).setNextFocusUpId(anyRow.getId()); // it's right above that column
        ((LinearLayout.LayoutParams) anyRow.getLayoutParams()).leftMargin = dp(8);
        FrameLayout.LayoutParams over = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        over.rightMargin = dp(VolumeNumberService.rightDp());
        screen.addView(top, over);
        LinearLayout below = column();
        View report = addReport(below);
        report.setId(View.generateViewId());
        report.setNextFocusUpId(anyRow.getId());
        corner.getChildAt(0).setNextFocusUpId(report.getId()); // past the preview
        anyRow.setNextFocusDownId(report.getId()); // it's right below the switch
        FrameLayout.LayoutParams third = new FrameLayout.LayoutParams(dp(RESET_DP), -2, Gravity.TOP | Gravity.RIGHT);
        third.rightMargin = under.rightMargin;
        third.topMargin = dp(52); // about right, as moving with the remote goes by this and not the translation
        screen.addView(below, third);
        main.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                top.setTranslationY(Math.max(dp(4), t + name.getTop() + (name.getHeight() - top.getMeasuredHeight()) / 2f));
                below.setTranslationY(top.getTranslationY() + top.getMeasuredHeight() + dp(6) - third.topMargin);
            }
        });
        setContentView(screen);
        mark();
        show();
        focus.requestFocus();
    }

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

    private void load() {
        theme = Theme.load(this);
        lightByDay = Theme.lightByDay(this);
        larger = PillHost.larger(this);
        always = VolumeNumberService.always(this);
        warns = LoudWarning.enabled(this);
        warning = LoudWarning.load(this);
        for (Theme t : Theme.values()) tints[t.ordinal()] = Tint.load(this, t);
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
        rotation = Rotation.load(this);
        hidden = Rotation.hidden(this);
        pour = rotation.current(this);
        follow();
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

    /** The two rows start looking through from the look that was chosen. */
    private void follow() {
        if (rotation.turns()) return;
        if (pour.in(Pour.SCENES)) sceneAt = pour;
        if (pour.in(Pour.POURS)) pourAt = pour;
    }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private TextView header(LinearLayout list, String text) {
        TextView v = label(text, 13, DIM);
        v.setPadding(0, dp(10), 0, dp(3));
        list.addView(v);
        return v;
    }

    private LinearLayout add(LinearLayout list, String text, View picture, final Row choice) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(1), dp(10), dp(1));
        row.setFocusable(true);
        row.setClickable(true);
        GradientDrawable lit = new GradientDrawable();
        lit.setColor(TEXT);
        lit.setCornerRadius(dp(8));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, lit);
        row.setBackground(bg);
        row.setDefaultFocusHighlightEnabled(false);

        row.addView(new Tile(this, picture), new LinearLayout.LayoutParams(dp(PillView.WIDTH_DP), dp(29)));

        final TextView title = label(text, 14, TEXT);
        title.setPadding(dp(10), 0, 0, 0);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView mark = label("\u2713", 15, TEXT);
        row.addView(mark);
        choice.mark = mark;
        rows.add(choice);

        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                title.setTextColor(focused ? DARK : TEXT);
                mark.setTextColor(focused ? DARK : TEXT);
                if (!focused) {
                    choice.left();
                    return;
                }
                previewStereo = false;
                previewMuted = false;
                previewTheme = false;
                previewLoud = false;
                previewModes = Modes.NONE;
                load(); // drop whatever the last highlighted row was previewing
                choice.choose();
                show();
                load();
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                choice.click();
                theme.save(SettingsActivity.this);
                Theme.saveLightByDay(SettingsActivity.this, lightByDay);
                PillHost.saveLarger(SettingsActivity.this, larger);
                VolumeNumberService.saveAlways(SettingsActivity.this, always);
                warning.save(SettingsActivity.this, warns);
                for (Theme t : Theme.values()) tints[t.ordinal()].save(SettingsActivity.this, t);
                style.save(SettingsActivity.this);
                icon.save(SettingsActivity.this);
                format.save(SettingsActivity.this);
                FormatStyle.saveLabelsStereo(SettingsActivity.this, stereo);
                allowed.saveAllowed(SettingsActivity.this);
                GlowView.saveEnabled(SettingsActivity.this, glow);
                glowTint.saveGlow(SettingsActivity.this);
                move.save(SettingsActivity.this);
                resize.save(SettingsActivity.this);
                PillView.saveNumberGrows(SettingsActivity.this, growNumber);
                rotation.save(SettingsActivity.this);
                if (rotation == Rotation.SINGLE) pour.save(SettingsActivity.this); // otherwise it's only having its turn
                muteStyle.save(SettingsActivity.this);
                crossed.save(SettingsActivity.this);
                muteTint.saveMute(SettingsActivity.this);
                mark();
                show();
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (!choice.hold()) return false;
                mark();
                show();
                return true;
            }
        });
        list.addView(row);
        return row;
    }

    private View addReport(LinearLayout list) {
        ImageView picture = new ImageView(this);
        picture.setImageResource(R.drawable.report);
        picture.setScaleType(ImageView.ScaleType.CENTER);
        LinearLayout row = add(list, "Report\nyour TV", picture, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
        });
        narrow(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, ReportActivity.class)); }
        });
        return row;
    }

    /** Puts the name below the picture, for the corner. Returns the name. */
    private TextView narrow(LinearLayout row) {
        TextView title = (TextView) row.getChildAt(1);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dp(6), 0, dp(5));
        row.removeViewAt(2); // it never has a check mark
        title.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        title.setPadding(0, dp(3), 0, 0);
        title.setGravity(Gravity.CENTER);
        title.setTextSize(12);
        title.setLines(2);
        return title;
    }

    /** Highlighting it previews the original look; OK twice brings that back. */
    private void addReset(LinearLayout list) {
        final String text = "Reset to\ndefaults";
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.reset);
        arrow.setScaleType(ImageView.ScaleType.CENTER);
        final TextView[] title = new TextView[1];
        final boolean[] sure = new boolean[1];
        LinearLayout row = add(list, text, arrow, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() {
                Style.withDefaults(new Runnable() {
                    @Override public void run() { load(); }
                });
            }
            @Override void left() {
                sure[0] = false;
                title[0].setText(text);
            }
        });
        title[0] = narrow(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (sure[0]) {
                    Style.reset(SettingsActivity.this);
                    load();
                    mark();
                    show();
                }
                title[0].setText(sure[0] ? "Done" : "Press OK\nagain");
                sure[0] = !sure[0];
            }
        });
    }

    private Tint.Dots addDots(LinearLayout row, Enum<?>[] all) {
        Tint.Dots v = new Tint.Dots(this, all);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(v.widthDp()), dp(16));
        p.rightMargin = dp(5);
        row.addView(v, 2, p);
        return v;
    }

    /** Puts a switch in place of the check mark. */
    private Switch addSwitch(LinearLayout row) {
        row.removeViewAt(2);
        row.getChildAt(1).setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        Switch v = new Switch(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(26), dp(15));
        p.leftMargin = dp(12);
        row.addView(v, p);
        return v;
    }

    /** Grays out a row that can't do anything now, and skips it. */
    private static void enable(View row, boolean on) {
        row.setAlpha(on ? 1 : 0.4f);
        row.setFocusable(on);
        row.setClickable(on);
    }

    /** Grays out rows that don't matter now. They can still be picked, and look normal while they're highlighted. */
    private static void dim(boolean dim, LinearLayout... all) {
        for (LinearLayout row : all) row.setAlpha(dim && !row.hasFocus() ? 0.4f : 1);
    }

    private void mark() {
        for (Row r : rows) r.mark.setVisibility(r.chosen() ? View.VISIBLE : View.INVISIBLE);
        // Only what's chosen shows its colors.
        for (Theme t : Theme.values()) {
            dots[t.ordinal()].choose(tints[t.ordinal()]);
            dots[t.ordinal()].setVisibility(t == theme && !covered() ? View.VISIBLE : View.INVISIBLE);
        }
        for (Icon i : Icon.values()) {
            Tint.Dots v = circleDots[i.ordinal()];
            if (v == null) continue;
            v.choose(i.circled(this, pour != Pour.NONE) ? Icon.Circle.WITH : Icon.Circle.WITHOUT);
            v.setVisibility(icon == i ? View.VISIBLE : View.INVISIBLE);
        }
        muteDots.choose(muteTint);
        muteDots.setVisibility(muteStyle == MuteStyle.WORD ? View.VISIBLE : View.INVISIBLE);
        crossedDots.choose(crossed);
        crossedDots.setVisibility(muteStyle == MuteStyle.CROSSED ? View.VISIBLE : View.INVISIBLE);
        warningWedge.set(warning);
        warningWedge.setVisibility(warns ? View.VISIBLE : View.INVISIBLE);
        boolean all = rotation.turns();
        hidden = Rotation.hidden(this);
        for (Tint.Dots v : new Tint.Dots[] {pourDots, sceneDots}) v.setHidden(all ? hidden : EnumSet.noneOf(Pour.class));
        pourDots.choose(all ? pourAt : pour);
        pourDots.setVisibility(all || pour.in(Pour.POURS) ? View.VISIBLE : View.INVISIBLE);
        sceneDots.choose(all ? sceneAt : pour);
        sceneDots.setVisibility(all || pour.in(Pour.SCENES) ? View.VISIBLE : View.INVISIBLE);
        rotationDots.choose(rotation);
        anySwitch.set(always);
        largerSwitch.set(larger);
        rowsDots.choose(Rotation.Rows.load(this));
        moveDots.choose(move);
        moveDots.setVisibility(move != Move.NONE ? View.VISIBLE : View.INVISIBLE);
        sizeDots.choose(resize);
        sizeDots.setVisibility(resize != Resize.NONE ? View.VISIBLE : View.INVISIBLE);
        glowDots.choose(glowTint);
        glowDots.setVisibility(glow ? View.VISIBLE : View.INVISIBLE);
    }

    /** Shows the current choices on the preview, and on the real pill if it's open. */
    private void show() {
        if (host == null) return;
        for (Theme t : Theme.values()) themePictures[t.ordinal()].setTheme(t, tints[t.ordinal()]);
        mutePicture.setMuteStyle(MuteStyle.WORD, crossed, muteTint);
        crossedPicture.setMuteStyle(MuteStyle.CROSSED, crossed, muteTint);
        glowPicture.setTint(glowTint);
        warningPicture.setWarnAt(warning.volume);
        warningPicture.set(Style.FILL_NUMBER, warning.volume, 100, false);
        for (Icon i : Icon.values()) iconPictures[i.ordinal()].setCircle(i.circled(this, pour != Pour.NONE));
        raisePicture.setVisibility(move == Move.PRESS ? View.INVISIBLE : View.VISIBLE);
        pressPicture.setVisibility(move == Move.PRESS ? View.VISIBLE : View.INVISIBLE);
        Theme now = previewTheme ? theme : Theme.now(theme, lightByDay);
        // Named after what's chosen, not what's only being previewed, which would look chosen.
        Rotation turns = Rotation.load(this);
        Pour saved = turns.current(this);
        boolean all = turns.turns(), pours = all || saved.in(Pour.POURS), scenes = all || saved.in(Pour.SCENES);
        Pour poured = all ? pourAt : pours ? saved : Pour.COLOR, scene = all ? sceneAt : saved;
        int color = tints[now.ordinal()].top;
        if (poured.scene()) pourScene.set(poured, color); else pourPicture.set(poured, color);
        pourScene.setVisibility(poured.scene() ? View.VISIBLE : View.INVISIBLE);
        pourPicture.setVisibility(poured.scene() ? View.INVISIBLE : View.VISIBLE);
        pourTitle.setText(pours ? poured.title : "Pour");
        if (scenes) scenePicture.set(scene, color);
        scenePicture.setVisibility(scenes ? View.VISIBLE : View.INVISIBLE);
        motionPicture.setVisibility(scenes ? View.INVISIBLE : View.VISIBLE);
        sceneTitle.setText(scenes ? scene.title : "Scenes");
        Set<Pour> out = Rotation.hidden(this);
        strike(pourTitle, all && out.contains(poured));
        strike(sceneTitle, all && out.contains(scene));
        rotationPicture.set(turns);
        rotationTitle.setText(turns.title);
        Rotation.Rows rows = Rotation.Rows.load(this);
        rowsPicture.set(rows);
        rowsTitle.setText(rows.title);
        enable(rowsRow, all);
        for (LinearLayout row : lookRows) enable(row, turns != Rotation.OFF); // or OK there would turn them back on
        boolean off = turns == Rotation.OFF; // past them, not on to another column
        rotationRow.setNextFocusDownId(off ? firstVolume.getId() : View.NO_ID);
        firstVolume.setNextFocusUpId(off ? rotationRow.getId() : View.NO_ID);
        animationsHeader.setText(all ? "Animations \u2013 hold OK to hide one" : "Animations");
        boolean own = covers(Theme.load(this), turns, saved);
        themeHeader.setText(own ? "Theme \u2013 OK turns off the animation" : "Theme");
        dim(own, themeRows);
        // What's saved counts, not what's only being previewed.
        dim(Icon.load(this) == Icon.NONE, iconRows);
        dim(FormatStyle.load(this) == FormatStyle.HIDE, formatRows);
        dim(!FormatStyle.labelsStereo(this), stereoRow);
        boolean grows = Style.load(this).number; // or there's nothing to grow
        enable(growRow, grows);
        aboveGrow.setNextFocusDownId(grows ? View.NO_ID : aboveGrow.getId()); // not on to another column
        sizePicture.setShrinks(resize == Resize.SHRINK);
        shownStyle = style;
        draw(host);
        if (VolumeNumberService.host != null) draw(VolumeNumberService.host);
    }

    /** Crosses out a look that doesn't get a turn. */
    private static void strike(TextView title, boolean out) {
        int flags = title.getPaintFlags();
        title.setPaintFlags(out ? flags | Paint.STRIKE_THRU_TEXT_FLAG : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
        title.setAlpha(out ? 0.5f : 1);
        ((LinearLayout) title.getParent()).getChildAt(0).setAlpha(out ? 0.4f : 1);
    }

    private void draw(PillHost to) {
        Theme now = previewTheme ? theme : Theme.now(theme, lightByDay);
        to.pill.setTheme(now, tints[now.ordinal()]);
        to.pill.setWarnAt(warns ? warning.volume : 0);
        boolean tv = always && !VolumeNumberService.isArcActive(getSystemService(AudioManager.class));
        to.setSize(larger, tv);
        Icon icon = tv ? this.icon.withoutSoundSystem() : this.icon;
        to.pill.setCircle(icon.circled(this, pour != Pour.NONE));
        to.pill.setLook(icon, format.apply(previewStereo ? Format.STEREO : sample, stereo),
                allowed.and(new Modes(live.night || previewModes.night, live.speech || previewModes.speech)));
        to.pill.setMuteStyle(muteStyle, crossed, muteTint);
        to.setEffects(glow, glowTint, move, resize, growNumber, pour);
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
    private static final class Switch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean on;

        Switch(Context context) { super(context); }

        void set(boolean on) {
            this.on = on;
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
}
