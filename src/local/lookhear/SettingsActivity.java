package local.lookhear;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
public class SettingsActivity extends Activity implements PhoneServer.Listener {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124, SOFT = 0xFF303134, CHOSEN = 0xFF5F6368;
    private static final int LIST_X = 35, LIST_WIDTH = 305, CHOICES_X = 365, CHOICES_WIDTH = 425, TOP = 100, FOOT = 474, PANEL_X = 145, PANEL_WIDTH = 590, TILES_WIDTH = 810, SCAN_X = 743, SCAN_WIDTH = 122;
    private static final int ROW_DP = 40, LABEL_DP = 36, THEME_DP = 32, ROW_WIDTH = 365;

    private static SettingsActivity screen; // while it's in front
    // There are two designs: Tiles, whose choices open in a panel on top, and List, with the choices beside it.
    private boolean tiles; // the usual one
    private Lane panel; // null in the list
    private TextView done;
    private final LinearLayout[] tileRows = new LinearLayout[2];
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
    private final NumberFont[] fonts = new NumberFont[Theme.values().length]; // null for its usual one
    private boolean lightByDay;
    private Pour pour;
    private Rotation rotation;
    private Style style;
    private boolean warns;
    private LoudWarning warning;
    private boolean glow, growNumber, rollNumber, ripple, slide, flipNumber, sparkle;
    private Icon extra = Icon.ORIGINAL; // the last one seen of those that share a line
    private PillView extraPicture;
    private TextView extraName;
    private Tint.Dots extraDots;
    private View circleRow, colorIconRow;
    private Tint glowTint;
    private Move move;
    private Beside beside;
    private Resize resize;
    private Icon icon;
    private MuteStyle muteStyle;
    private MuteStyle.Crossed crossed;
    private Tint muteTint;
    private boolean muteWordOnly; // the color on the word only, not the pill
    private FormatStyle format;
    private boolean stereo;
    private Modes allowed; // mode icons the user wants
    private boolean larger, always;
    private boolean loudPicture; // with the warning
    private int stay;
    private String edited; // the input whose look is being changed, or null for the usual one
    private Context look; // where that's saved
    private Context iconLook; // where its icon is saved
    private Context fontLook; // and its font
    private boolean textMatches;
    private Water water = Water.MISTY;
    private Tint numberTint = Tint.GRAY; // a color of the number's own, or gray for none
    private NumberSize numberSize;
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
    private final List<PillView> written = new ArrayList<>(); // small pictures of text in the number's font
    private final PillView[] iconPictures = new PillView[Icon.values().length];
    private final List<LookPicture> looks = new ArrayList<>();
    private TextView lookName;
    private TextView whichRows;
    private PillView warningPicture, mutePicture, crossedPicture;
    private LoudWarning.Wedge warningWedge;
    private GlowView glowPicture;
    private View raisePicture, pressPicture, growRow, rollRow, fontRow;
    private View colorRow, sizeRow, largerRow;
    private TextView themeNote;
    private PillHost.SizeThumbnail sizePicture;
    private Tint.Dots glowDots, muteDots, crossedDots, besideDots;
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
        boolean text() { return false; } // or whether it's about the font
        boolean shared() { return false; } // or whether every input has the same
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
        final FrameLayout face; // only a tile has one
        final TextView title, value;
        final Dot dot;
        final Lane lane;
        final LinearLayout choices;
        final TextView header, instead; // instead of the choices, while they do nothing
        final List<View> views = new ArrayList<>();
        final List<Row> mine = new ArrayList<>();

        Section(LinearLayout list, String name) {
            line = new LinearLayout(SettingsActivity.this);
            line.setGravity(tiles ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
            line.setPadding(dp(tiles ? 5 : 13), 0, dp(tiles ? 5 : 13), 0);
            title = label(name, 16, TEXT);
            face = new FrameLayout(SettingsActivity.this);
            if (tiles) {
                line.setOrientation(LinearLayout.VERTICAL);
                line.addView(face, new LinearLayout.LayoutParams(-1, dp(80)));
            }
            line.addView(title, new LinearLayout.LayoutParams(-2, -2));
            value = label("", 14, DIM);
            value.setGravity(Gravity.RIGHT);
            value.setMaxLines(1);
            value.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams rest = tiles ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(0, -2, 1);
            if (tiles) rest.topMargin = dp(3); else rest.leftMargin = dp(8);
            line.addView(value, rest);
            dot = new Dot(SettingsActivity.this);
            LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(dp(9), dp(9));
            small.leftMargin = dp(7);
            line.addView(dot, small);
            dot.setVisibility(View.GONE);
            light(line, SOFT, 9);
            if (tiles) {
                StateListDrawable bg = new StateListDrawable();
                bg.addState(new int[] {android.R.attr.state_focused}, box(TEXT, 14));
                bg.addState(new int[] {}, box(0xFF2A2B2E, 14));
                line.setBackground(bg);
            }
            line.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean focused) {
                    paint();
                    if (focused) browse(Section.this);
                }
            });
            line.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(); }
            });
            if (tiles) {
                LinearLayout.LayoutParams tile = new LinearLayout.LayoutParams(0, -1, 1);
                LinearLayout to = tileRows[sections.size() / 5 % 2];
                if (to.getChildCount() > 0) tile.leftMargin = dp(10);
                to.addView(line, tile);
            } else {
                list.addView(line, new LinearLayout.LayoutParams(-1, dp(37)));
            }

            lane = new Lane() {
                @Override View leave(int direction) { return tiles ? direction == View.FOCUS_DOWN ? done : null : direction == View.FOCUS_LEFT ? line : null; }
            };
            choices = column();
            header = label(name, tiles ? 20 : 14, tiles ? TEXT : DIM);
            header.setPadding(dp(10), 0, 0, dp(tiles ? 8 : 6));
            choices.addView(header);
            lane.addView(choices, new FrameLayout.LayoutParams(-1, -2));
            instead = label("", 16, DIM);
            instead.setLineSpacing(0, 1.25f);
            instead.setPadding(dp(10), dp(28), dp(20), 0);
            instead.setVisibility(View.GONE);
            lane.addView(instead);
            lane.setVisibility(View.INVISIBLE);
            if (tiles) panel.addView(lane, place(PANEL_X + 28, 42, PANEL_WIDTH - 56, -2)); else page.addView(lane, place(CHOICES_X, TOP, CHOICES_WIDTH, -2));
            sections.add(this);
        }

        /** OK or right on its line. */
        void open() {
            View to = entry();
            if (tiles) {
                for (Section s : sections) see(s.lane, s == this);
                at = this;
                see(panel, true);
                if (to == null) to = done;
            }
            if (to != null) to.requestFocus();
        }

        /** What a tile shows, made twice as big. */
        void face(View picture) {
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(PillView.WIDTH_DP), dp(29), Gravity.CENTER);
            Tile v = new Tile(SettingsActivity.this, picture);
            v.setScaleX(2);
            v.setScaleY(2);
            face.setClipChildren(false);
            face.addView(v, p);
        }

        /** Or small pills. */
        void faces(View... pills) {
            LinearLayout all = new LinearLayout(SettingsActivity.this);
            for (View v : pills) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(PourPicture.WIDTH_DP), dp(PourPicture.HEIGHT_DP));
                p.leftMargin = p.rightMargin = dp(5);
                all.addView(v, p);
            }
            face.addView(all, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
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
            title.setAlpha(text == null ? 1 : 0.4f);
            face.setAlpha(text == null ? 1 : 0.4f);
            value.setAlpha(text == null ? 1 : 0.5f);
        }

        void say(String value) { this.value.setText(value); }

        void paint() {
            boolean lit = line.isFocused();
            line.setSelected(!tiles && at == this && !lit);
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
            if (look == Pour.WATER && chosen()) water = water.next(); // OK again for the next kind of water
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
            if (look == Pour.WATER && chosen()) return water.title + ". OK for " + water.next().title.toLowerCase(java.util.Locale.ROOT);
            if (!Rotation.load(SettingsActivity.this.look).turns()) return super.hint();
            return Rotation.hidden(SettingsActivity.this).contains(look) ? "OK to bring it back" : "OK to leave it out";
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Style.settle(this);
        sounds = new SoundSystem.Finder(this);
        if (state != null) edited = state.getString("edited");
        build();
        volumes.line.requestFocus();
        if (state != null) returnTo(state.getInt("section", -1), state.getInt("row", -1));
    }

    // The TV may close this page while another one is on top. Then it opens again in the same place.
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        int section = sections.indexOf(at), row = section < 0 ? -1 : at.mine.indexOf(highlighted);
        state.putInt("section", section);
        state.putInt("row", row);
        state.putString("edited", edited);
    }

    private void returnTo(int section, int row) {
        if (section < 0 || section >= sections.size()) return;
        Section s = sections.get(section);
        s.line.requestFocus();
        if (row < 0 || row >= s.views.size()) return;
        if (tiles) s.open();
        s.views.get(row).requestFocus();
    }

    private SharedPreferences menu() { return getSharedPreferences("trial", MODE_PRIVATE); }

    /** Makes the page, or makes it again in the other design. */
    private void build() {
        CharSequence found = system == null ? "" : system.getText();
        int off = status == null ? View.VISIBLE : status.getVisibility();
        if (host != null) {
            stopActing();
            host.removeCallbacks(hidePreview);
        }
        rows.clear();
        written.clear();
        sections.clear();
        looks.clear();
        values.clear();
        mover = null;
        plugged = Inputs.all(this);
        switches.clear();
        at = null;
        highlighted = null;
        host = null;
        tiles = true; // the list is gone, though its layout code is still here
        load();
        page = new FrameLayout(this);
        page.setBackgroundColor(DARK);
        page.setClipChildren(false); // the larger pill is bigger than its place

        LinearLayout name = column();
        name.addView(label(getString(R.string.app_name), 25, TEXT));
        // The sound system, which opens its own page: which Sonos, and whether to show on any speakers.
        LinearLayout sound = new LinearLayout(this);
        sound.setGravity(Gravity.CENTER_VERTICAL);
        system = button(found.length() > 0 ? found.toString() : "Sound system");
        system.setTextSize(14);
        system.setPadding(dp(12), 0, dp(12), 0);
        system.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                system.setTextColor(focused ? DARK : TEXT);
                if (!focused) return;
                browse(null);
                hint.setText("OK for the soundbar or receiver it found, and to show on any speakers");
            }
        });
        system.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                back = true;
                startActivity(new Intent(SettingsActivity.this, SoundActivity.class));
            }
        });
        sound.addView(system, new LinearLayout.LayoutParams(-2, dp(30)));
        status = label("Turned off. Switch on Look Hear in the TV's Accessibility settings.", 14, 0xFFFDD663);
        status.setVisibility(off);
        status.setPadding(dp(12), 0, 0, 0);
        sound.addView(status);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.topMargin = dp(4);
        name.addView(sound, gap);
        page.addView(name, place(LIST_X + 13, 20, 760, -2));

        Lane left = new Lane() {
            @Override View leave(int direction) {
                if (direction == View.FOCUS_UP) return system; // up from the top row goes to the sound system
                return !tiles && direction == View.FOCUS_RIGHT && at != null && at.line.isFocused() ? at.entry() : null;
            }
        };
        page.addView(left, place(LIST_X, TOP, tiles ? TILES_WIDTH : LIST_WIDTH + 38, 540 - TOP));
        LinearLayout list = column();
        left.addView(list, new FrameLayout.LayoutParams(dp(tiles ? TILES_WIDTH : LIST_WIDTH), -2));
        if (tiles) {
            for (int i = 0; i < tileRows.length; i++) {
                tileRows[i] = new LinearLayout(this);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(150));
                p.bottomMargin = dp(10);
                list.addView(tileRows[i], p);
            }
            makePanel();
        }
        addVolumes(list);
        addChanges(list);
        addIcons(list);
        addLabels(list);
        addMutes(list);
        addThemes(list);
        addAnimations(list);
        addInputs(list);
        addSurprise(list);
        addMore(list);
        addFoot(left);
        makeScan();
        if (tiles) addFaces();

        hint = label("", 14, DIM);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(hint, tiles ? place(LIST_X + 13, 434, TILES_WIDTH, 32) : place(CHOICES_X + 10, FOOT, CHOICES_WIDTH, 38));

        TextView caption = label("Preview", 12, DIM);
        caption.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams under = new FrameLayout.LayoutParams(dp(90), -2, Gravity.TOP | Gravity.RIGHT);
        under.setMargins(0, dp(FOOT + 10), dp(VolumeNumberService.rightDp() + (PillView.WIDTH_DP - 90) / 2), 0);
        page.addView(caption, under);
        if (tiles) page.addView(panel, new FrameLayout.LayoutParams(-1, -1)); // not over the preview
        host = new PillHost(this);
        // Exactly where the real pill opens.
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(PillHost.WIDTH_DP), dp(PillHost.HEIGHT_DP), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        p.rightMargin = dp(VolumeNumberService.rightDp() - GlowView.PAD_DP);
        page.addView(host, p);

        setContentView(page);
        mark();
        show();
    }

    /** What the choices of a tile open in. */
    private void makePanel() {
        panel = new Lane() {
            @Override View leave(int direction) { return null; }
        };
        panel.setBackgroundColor(0xB8000000);
        panel.setVisibility(View.INVISIBLE);
        View back = new View(this);
        back.setBackground(box(0xFF2D2E31, 18));
        panel.addView(back, place(PANEL_X, 22, PANEL_WIDTH, 496));
        done = button("Done");
        done.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                done.setTextColor(focused ? DARK : TEXT);
                if (!focused) return;
                highlighted = null;
                plain();
                load();
                mark();
                show();
                panelHint.setText("OK to close");
            }
        });
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closePanel(); }
        });
        panel.addView(done, place(PANEL_X + 38, 464, -2, 38));
        panelHint = label("", 14, DIM);
        panelHint.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(panelHint, place(PANEL_X + 130, 464, PANEL_WIDTH - 150, 38));
    }

    private void closePanel() {
        at.line.requestFocus();
        see(panel, false);
        scan();
    }

    private boolean panelOpen() { return tiles && panel.getVisibility() == View.VISIBLE; }

    private PillView themeFace, volumeFace, iconFace, muteFace, formatFace;
    private PourPicture lookFace;
    private TextView panelHint;

    private final PourPicture[] surpriseFaces = new PourPicture[3];
    private static final java.util.Set<Pour> lastFaces = new java.util.HashSet<>(); // so the next three are all different

    /** Three animations at random for Surprise me daily's tile, from the ones it can choose. */
    private void shuffleFaces() {
        if (surpriseFaces[0] == null) return;
        java.util.List<Pour> from = new java.util.ArrayList<>(java.util.Arrays.asList(Pour.SCENES));
        from.add(Pour.SAND);
        from.add(Pour.WATER);
        from.add(Pour.SNOW);
        java.util.List<Pour> all = new java.util.ArrayList<>(from);
        from.removeAll(Rotation.hidden(this));
        if (from.size() < surpriseFaces.length) from = all;
        java.util.Collections.shuffle(from);
        java.util.Collections.sort(from, new java.util.Comparator<Pour>() { // last time's go to the end
            @Override public int compare(Pour x, Pour y) { return Boolean.compare(lastFaces.contains(x), lastFaces.contains(y)); }
        });
        lastFaces.clear();
        for (int i = 0; i < surpriseFaces.length; i++) {
            surpriseFaces[i].set(from.get(i), Tint.PINK.top); // only the lava lamp uses the color
            lastFaces.add(from.get(i));
        }
    }

    private void addFaces() {
        for (int i = 0; i < surpriseFaces.length; i++) surpriseFaces[i] = new PourPicture(this);
        surprise.faces(surpriseFaces);
        themes.face(themeFace = plainFace(PillView.volumeSlice(this)));
        themeFace.setSample(Style.FILL_NUMBER, false);
        animations.faces(lookFace = new PourPicture(this));
        volumes.face(volumeFace = plainFace(PillView.volumeSlice(this)));
        changes.face(new GlowView(this, true));
        icons.face(iconFace = PillView.iconSlice(this));
        mutes.face(muteFace = plainFace(PillView.volumeSlice(this)));
        labels.face(formatFace = PillView.formatSlice(this));
        PillView game = plainFace(PillView.volumeSlice(this));
        game.setTheme(Theme.BLOCKS, Tint.GREEN);
        game.setSample(Style.FILL_NUMBER, false);
        inputs.face(game);
        more.face(PillHost.anySpeakersThumbnail(this));
    }

    private static final String PHONE = "OK to change it with your phone";

    private static final String WORDS = "OK for Sonos or your own words";

    /** Opens the page with the icon's words. */
    private void type() {
        back = true;
        startActivity(new Intent(this, TextActivity.class).putExtra(PhoneActivity.INPUT, edited).putExtra(PhoneActivity.CALLED, edited == null ? null : nameOf(edited)));
    }

    /** Opens the page with the code. It begins with this one, or if null, with the first. */
    private void phone(Snap first) {
        back = true;
        startActivity(new Intent(this, PhoneActivity.class).putExtra(PhoneActivity.INPUT, edited).putExtra(PhoneActivity.CALLED, edited == null ? null : nameOf(edited)).putExtra(PhoneActivity.SECRET, secret).putExtra(PhoneActivity.FIRST, first == null ? null : first.name()));
    }

    // The same code, below the switch for the loud one. It works while that's on screen.
    private String secret = PhoneServer.secret();
    private PhoneServer server;
    private boolean lockedOut;
    private View scan;
    private ReportActivity.Code scanCode;
    private TextView scanSays;

    private void makeScan() {
        LinearLayout all = column(); // beside the choices
        scanCode = new ReportActivity.Code(this);
        all.addView(scanCode, new LinearLayout.LayoutParams(dp(SCAN_WIDTH), dp(SCAN_WIDTH)));
        scanSays = label("", 13, DIM);
        scanSays.setLineSpacing(0, 1.1f);
        scanSays.setPadding(dp(tiles ? 7 : 0), dp(tiles ? 0 : 8), 0, dp(8));
        if (tiles) all.setBackground(box(0xFF2D2E31, 12)); // or the tiles behind it would show through
        all.addView(scanSays, new LinearLayout.LayoutParams(dp(SCAN_WIDTH), -2));
        (tiles ? panel : page).addView(all, place(SCAN_X, 150, SCAN_WIDTH, -2));
        scan = all;
        scan.setVisibility(View.GONE);
    }

    /** Shows the code while it's of use, and only then can a phone connect. */
    private void scan() {
        if (scan == null) return;
        boolean want = LoudWarning.enabled(this) && Snap.loud(this)
                && at == volumes && (!tiles || panelOpen());
        scan.setVisibility(want ? View.VISIBLE : View.GONE);
        if (!want || screen != this) { // under another page it stays, to come back to
            if (server != null) server.close();
            server = null;
            if (lockedOut) secret = PhoneServer.secret();
            lockedOut = false;
            return;
        }
        if (server != null && scanCode.getTag() != null) return;
        String where = null;
        try {
            if (server == null) server = new PhoneServer(this, secret, edited, edited == null ? null : nameOf(edited), this);
            where = server.address();
        } catch (java.io.IOException e) {
            android.util.Log.w("LookHearPhone", "can't start", e);
        }
        scanCode.setTag(where);
        scanCode.setVisibility(where == null ? View.INVISIBLE : View.VISIBLE);
        scanSays.setText(where == null ? "Connect this TV to your home network to choose one with your phone." : "Scan this with your phone to choose the emoji or picture. There\u2019s a larger code in More.");
        if (where != null) scanCode.set(QrCode.of("http://" + where + "#" + Snap.LOUD.name().toLowerCase(java.util.Locale.ROOT)));
    }

    @Override public void changed(Snap snap, final boolean added) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (screen != SettingsActivity.this) return;
                scanSays.setText(added ? "It\u2019s on the TV now. You can choose another." : "It\u2019s back to normal.");
                load();
                mark();
                show();
            }
        });
    }

    @Override public void settingsLoaded() {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (screen != SettingsActivity.this) return;
                load();
                mark();
                show();
            }
        });
    }

    @Override public void locked() {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                lockedOut = true;
                scanCode.setVisibility(View.INVISIBLE);
                scanSays.setText("Something tried too many wrong addresses. Leave this setting and come back for a new code.");
            }
        });
    }

    /** Which of them are in use, and on which inputs if the icon isn't for all of them. Empty if none is. */
    private String snaps() {
        List<String> on = new ArrayList<>();
        for (Inputs.Input i : plugged) if (Look.hasIcon(this, i.id) && Snap.ICON.used(new Look(this, i.id))) on.add(i.name);
        String named = "icon on HDMI: ";
        for (int i = 0; i < on.size(); i++) named += (i == 0 ? "" : i == on.size() - 1 ? " and " : ", ") + on.get(i);
        String all = snaps(named);
        return all.length() <= 44 ? all : snaps("icon on " + on.size() + (on.size() == 1 ? " HDMI input" : " HDMI inputs"));
    }

    private String snaps(String onInputs) {
        String all = Snap.MUTED.used(this) ? ", muted" : "";
        if (Snap.ICON.used(this)) all += ", icon";
        else if (!onInputs.equals("icon on HDMI: ") && !onInputs.equals("icon on 0 HDMI inputs")) all += ", " + onInputs;
        if (Snap.LOUD.used(this)) all += ", loud";
        return all.isEmpty() ? "" : all.substring(2, 3).toUpperCase(java.util.Locale.ROOT) + all.substring(3);
    }

    private static PillView plainFace(PillView v) {
        v.setLook(Icon.NONE, Format.NONE, Modes.NONE);
        return v;
    }

    private void showFaces() {
        Theme now = daily != null ? daily.theme : theme;
        Tint tint = daily != null ? daily.tint : tints[now.ordinal()];
        themeFace.setTheme(now, tint);
        themeFace.setNumberFont(fonts[now.ordinal()]);
        themeFace.setTextMatches(textMatches);
        themeFace.setTextTint(numberTint);
        Pour shown = daily != null ? daily.pour : pour;
        lookFace.set(shown == Pour.NONE ? Pour.AQUARIUM : shown, tint.top);
        lookFace.setAlpha(shown == Pour.NONE ? 0.45f : 1);
        volumeFace.setSample(style, false);
        iconFace.setLook(icon, Format.NONE, Modes.NONE);
        iconFace.setSampleMatch(match());
        circle(iconFace);
        iconFace.setIconFrom(iconLook);
        muteFace.setLook(icon, Format.NONE, Modes.NONE);
        circle(muteFace);
        muteFace.setIconFrom(iconLook);
        muteFace.setSampleMatch(match());
        muteFace.setMuteStyle(muteStyle, crossed, muteTint);
        muteFace.setMuteWordOnly(muteWordOnly);
        muteFace.setSample(Style.NUMBER, true);
        formatFace.setNumberFont(fontNow());
        formatFace.setTextMatches(textMatches);
        formatFace.setSampleMatch(match());
        iconFace.setNumberFont(fontNow());
        iconFace.setTextMatches(textMatches);
        iconFace.setTextTint(numberTint);
        formatFace.setLook(Icon.NONE, format.apply(sample, true), Modes.NONE);
    }

    private void addSurprise(LinearLayout list) {
        surprise = new Section(list, "Surprise me daily");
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
        themeNote = label(DAILY, 16, DIM);
        themeNote.setLineSpacing(0, 1.25f);
        themeNote.setPadding(dp(10), dp(4), dp(20), dp(16));
        themes.choices.addView(themeNote);
        for (final Theme t : Theme.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setTheme(t, tints[t.ordinal()]);
            themePictures[t.ordinal()] = picture;
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.setSample(Style.FILL_NUMBER, false);
            if (t == Theme.CONTRAST_LIGHT) { // it shares High contrast's tile, so these are never shown
                themeDots[t.ordinal()] = new Tint.Dots(this, Tint.choices(t));
                continue;
            }
            final boolean both = t == Theme.CONTRAST; // High contrast and its light one, in their two colors each
            LinearLayout v = add(themes, t.title, picture, new Row() {
                @Override boolean chosen() { return (both ? theme.contrast() : theme == t) && !covered(); }
                @Override boolean starts() { return both ? theme.contrast() : theme == t; }
                @Override void choose() {
                    if (!both || !theme.contrast()) theme = t;
                    previewTheme = true;
                    if (covered()) pour = Pour.NONE; // or there'd be nothing to see
                }
                @Override void click() {
                    boolean was = both ? theme.contrast() : theme == t, hid = covered();
                    if (!was) theme = t;
                    if (hid || covered()) { // OK brings the theme back, in the color it had
                        choose();
                        rotation = Rotation.OFF;
                        return;
                    }
                    if (was) nextColor(theme);
                    choose();
                }
                @Override String hint() { return chosen() ? "OK for the next color" : super.hint(); }
            });
            if (both) contrastTitle = (TextView) v.getChildAt(1);
            themeDots[t.ordinal()] = addDots(v, Tint.choices(t));
        }
        grid(themes, themes.views.size(), 3, 88, 1.05f); // three rows of three, with Light by day and Pill size below
        themes.choices.addView(under("With any theme", 6));
        addValue(themes, "Light by day", null, PillHost.dayThumbnail(this), new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { lightByDay = true; }
            @Override void click() { popUp = new HoursBox(true); }
            @Override String hint() { return lightByDay ? "OK to change the hours, or turn it off" : "Yours at night, light " + Theme.day(SettingsActivity.this) + ". OK to set it up"; }
            @Override String value() { return lightByDay ? Theme.day(SettingsActivity.this).toString() : "Off"; }
        }).getLayoutParams().height = dp(LABEL_DP);
        final PillHost.SizeChoice sizes = new PillHost.SizeChoice(this);
        largerRow = addValue(themes, "Pill size", null, sizes, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() { larger = !larger; }
            @Override String hint() { return larger ? "OK for the original size" : "OK for the large one"; }
            @Override String value() { return larger ? "Large" : "Original"; }
            @Override boolean shared() { return true; }
        });
        values.add(new Runnable() {
            @Override public void run() { sizes.set(larger); }
        });
        largerRow.getLayoutParams().height = dp(LABEL_DP);
        // Side by side, as buttons of their own, as they go with every theme.
        LinearLayout pair = new LinearLayout(this);
        pair.setBaselineAligned(false);
        int at = themes.choices.indexOfChild(themes.views.get(themes.views.size() - 2));
        for (int n = themes.views.size() - 2; n < themes.views.size(); n++) {
            View row = themes.views.get(n);
            themes.choices.removeView(row);
            row.setBackground(tileBack());
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1);
            if (pair.getChildCount() > 0) p.leftMargin = dp(10);
            pair.addView(row, p);
        }
        themes.choices.addView(pair, at, new LinearLayout.LayoutParams(-1, -2));
    }

    private TextView contrastTitle;

    /** Whether there's a Sonos, found or chosen, for its logo and its picture. */
    private boolean hasSonos() { return new Sonos(this).saved() != null || SonosPicture.get(this) != null; }

    /** OK on a chosen theme goes on to its next color. High contrast goes yellow, white, then the light one's yellow and white. */
    private void nextColor(Theme t) {
        int i = t.ordinal();
        Tint[] all = Tint.choices(t);
        boolean last = tints[i] == all[all.length - 1];
        if (t.contrast() && last) {
            theme = t == Theme.CONTRAST ? Theme.CONTRAST_LIGHT : Theme.CONTRAST;
            tints[theme.ordinal()] = Tint.choices(theme)[0];
            return;
        }
        tints[i] = tints[i].next(all);
    }

    /** An input's font goes with every theme, as it can share those with the others. */
    private void setFont(NumberFont font) {
        if (edited == null) fonts[theme.ordinal()] = font; else java.util.Arrays.fill(fonts, font);
    }

    private NumberFont fontNow() { return racing() ? NumberFont.PIXELS : NumberFont.or(fonts[theme.ordinal()], theme.pixels() && !covered()); }

    private boolean racing() { return rotation == Rotation.SINGLE && pour == Pour.RACE; }

    /** The color an icon can match now, or 0. */
    private static String titled(Theme t, boolean lightByDay) { return t.title + (lightByDay && t != Theme.LIGHT ? ", Light by day" : ""); }

    /** The color that goes with the theme that's chosen, even if Light by day hides it now, or 0. */
    private int match() {
        Theme t = daily != null ? daily.theme : theme;
        return PillView.match(t, daily != null ? daily.tint : tints[t.ordinal()], daily != null ? daily.pour : pour);
    }

    private void circle(PillView v) {
        v.setCircle(Icon.circled(iconLook, pour != Pour.NONE));
        v.setIconMatches(Icon.colored(iconLook, pour != Pour.NONE));
        v.setIconTint(Tint.loadIcon(iconLook));
        v.setIconCut(Tint.iconCut(iconLook));
    }

    // The icon's colors, in the order OK goes through them: white, the theme's if it has one, the pill's, then the others.
    private static final int ICON_USUAL = 0, ICON_THEME = 1, ICON_CUT = 2, ICON_OWN = 3;

    private int iconColorNow() {
        if (Tint.iconCut(iconLook)) return ICON_CUT;
        if (Tint.loadIcon(iconLook) != Tint.GRAY) return ICON_OWN;
        return Icon.colored(iconLook, pour != Pour.NONE) && match() != 0 ? ICON_THEME : ICON_USUAL;
    }

    /** The next color's kind, and for one of its own, which. */
    private Object[] iconColorNext() {
        Tint[] own = Tint.own();
        Tint t = Tint.loadIcon(iconLook);
        switch (iconColorNow()) {
            case ICON_USUAL: return match() != 0 ? new Object[] {ICON_THEME, Tint.GRAY} : new Object[] {ICON_CUT, Tint.GRAY};
            case ICON_THEME: return new Object[] {ICON_CUT, Tint.GRAY};
            case ICON_CUT: return new Object[] {ICON_OWN, own[0]};
            default: return t == own[own.length - 1] ? new Object[] {ICON_USUAL, Tint.GRAY} : new Object[] {ICON_OWN, t.next(own)};
        }
    }

    private String iconColorName(int kind, Tint t) {
        return kind == ICON_OWN ? t.title() : kind == ICON_THEME ? "The theme's" : kind == ICON_CUT ? "The pill's color" : usualInk();
    }

    /** Whether the number shows, so its size, color and font mean something. */
    private boolean numbered() { return style.number || beside.bare(); }

    /** What the usual color of writing is called, in the theme that's chosen. */
    private String usualInk() {
        Theme t = daily != null ? daily.theme : theme;
        return t == Theme.CONTRAST ? "Yellow" : t == Theme.POCKET ? "Dark green" : t.pale() ? "Black" : "White";
    }

    /** Where OK goes from a color: the usual one, then the theme's if it has one, then each of the others, then back. */
    private Tint nextTint(Tint now, boolean matching) {
        Tint[] own = Tint.own();
        if (now != Tint.GRAY) return now == own[own.length - 1] ? Tint.GRAY : now.next(own);
        return matching || match() == 0 ? own[0] : Tint.GRAY;
    }

    private Tint.Dots numberDots, iconDots;

    /** The dots for a color: the usual white first, then the colors of their own. */
    private static Tint[] inkChoices() {
        Tint[] own = Tint.own(), all = new Tint[own.length + 1];
        all[0] = Tint.WHITE;
        System.arraycopy(own, 0, all, 1, own.length);
        return all;
    }

    /** The dot for a color: its own, the theme's, or the usual white. */
    private Tint inkDot(Tint t, boolean matching) {
        if (t != Tint.GRAY) return t;
        return matching && match() != 0 ? tints[(daily != null ? daily.theme : theme).ordinal()] : Tint.WHITE;
    }

    private String colorName(Tint t, boolean matching) {
        return t != Tint.GRAY ? t.title() : matching && match() != 0 ? "The theme's" : usualInk();
    }

    private void addAnimations(LinearLayout list) {
        animations = new Section(list, "Animation");
        if (!tiles) animations.header.setVisibility(View.GONE); // there's no room, and the names say it
        LinearLayout modes = new LinearLayout(this);
        String[] names = {"Off", "Just one", "In order", "Shuffled"};
        for (final Rotation r : Rotation.values()) {
            addButton(animations, modes, names[r.ordinal()], new Row() {
                @Override boolean chosen() { return rotation == r; }
                @Override boolean starts() { return chosen() && r != Rotation.SINGLE; } // that one starts on its picture
                @Override void choose() { pick(r); }
                @Override void click() { pick(r); }
            }).setBackground(litBack(0xFF3C4043, 9));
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
            light(cell, SOFT, 9);
            cell.setBackground(litBack(0, 9));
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
                @Override boolean chosen() { return style == s && !beside.bare(); }
                @Override boolean starts() { return chosen(); }
                @Override void choose() {
                    style = s;
                    beside = Beside.COVER;
                }
            });
        }
        // No pill of its own: the TV's stays, and only the number is added, on it or next to it.
        besideDots = addDots(add(volumes, "On the TV's pill", PillHost.besideThumbnail(this), new Cycle() {
            @Override boolean chosen() { return beside.bare(); }
            @Override void choose() { if (!beside.bare()) beside = Beside.TOP; }
            @Override void click() { beside = beside.next(); }
            @Override String hint() { return chosen() ? beside.title + ". OK for the next place, then off" : "OK to keep the TV's own pill and add only the number"; }
        }), Beside.SPOTS);
        grid(volumes, volumes.views.size(), 4, 100, 1.2f); // all four across, so the rest fits below
        volumes.choices.addView(under("The number", 8));
        fontRow = addValue(volumes, "Number font", null, null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { previewTheme = true; }
            @Override void click() {
                setFont(fontNow().next());
                previewTheme = true;
            }
            @Override String hint() { return "OK for the next one"; }
            @Override String value() { return daily != null ? "Chosen daily" : fontNow().title; }
            @Override boolean text() { return true; }
        });
        sizeRow = addValue(volumes, "Number size", null, null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { previewTheme = true; }
            @Override void click() {
                numberSize = numberSize.next();
                previewTheme = true;
            }
            @Override String hint() { return "OK for the next size"; }
            @Override String value() { return numberSize.title; }
            @Override boolean text() { return true; }
        });
        colorRow = addValue(volumes, "Number color", null, null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { previewTheme = true; }
            @Override void click() {
                boolean matching = textMatches && match() != 0;
                Tint next = nextTint(numberTint, matching);
                textMatches = next == Tint.GRAY && numberTint == Tint.GRAY && !matching;
                numberTint = next;
                previewTheme = true;
            }
            @Override String hint() {
                boolean matching = textMatches && match() != 0;
                Tint next = nextTint(numberTint, matching);
                return "OK for " + colorName(next, next == Tint.GRAY && numberTint == Tint.GRAY && !matching).toLowerCase(java.util.Locale.ROOT);
            }
            @Override String value() { return ""; }
            @Override boolean text() { return true; }
        });
        for (View v : new View[] {sizeRow, colorRow, fontRow}) v.getLayoutParams().height = dp(LABEL_DP);
        numberDots = addDots((LinearLayout) colorRow, inkChoices());
        flush(numberDots);
        explainPlain((LinearLayout) colorRow, "Number color", false);
        volumes.choices.addView(under("When it's loud, and your own pictures", 8));
        addLoud();
        addPhone();
    }

    private void addChanges(LinearLayout list) {
        changes = new Section(list, "When it changes");
        add(changes, "Slide in", PillHost.slideThumbnail(this), new Toggle() {
            @Override boolean chosen() { return slide; }
            @Override void choose() {
                slide = true;
                host.slideIn();
            }
            @Override void click() { slide = !slide; }
        });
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
        moveRow = (add(changes, "Raise the pill", movePicture, new Cycle() {
            @Override boolean chosen() { return move != Move.NONE; }
            @Override void choose() { if (move == Move.NONE) move = Move.RAISE; }
            @Override void click() { move = move.next(); }
            @Override String hint() { return move == Move.NONE ? "OK to raise it" : move == Move.RAISE ? "OK to press it in instead" : "OK to turn it off"; }
        }));
        sizePicture = new PillHost.SizeThumbnail(this);
        pillSizeRow = (add(changes, "Grow the pill", sizePicture, new Cycle() {
            @Override boolean chosen() { return resize != Resize.NONE; }
            @Override void choose() { if (resize == Resize.NONE) resize = Resize.GROW; }
            @Override void click() { resize = resize.next(); }
            @Override String hint() { return resize == Resize.NONE ? "OK to grow it" : resize == Resize.GROW ? "OK to shrink it instead" : "OK to turn it off"; }
        }));
        add(changes, "Ripple", PillHost.rippleThumbnail(this), new Toggle() {
            @Override boolean chosen() { return ripple; }
            @Override void choose() {
                ripple = true;
                act();
            }
            @Override void click() { ripple = !ripple; }
        });
        growRow = add(changes, "Grow the number", PillHost.numberThumbnail(this), new Toggle() {
            @Override boolean chosen() { return growNumber; }
            @Override void choose() { growNumber = true; }
            @Override void click() { growNumber = !growNumber; }
        });
        rollRow = add(changes, "Roll the number", PillHost.rollThumbnail(this), new Toggle() {
            @Override boolean chosen() { return rollNumber; }
            @Override void choose() {
                rollNumber = true;
                act(); // it only rolls when it changes
            }
            @Override void click() {
                rollNumber = !rollNumber;
                if (rollNumber) flipNumber = false; // one or the other
            }
        });
        flipRow = add(changes, "Flip the number", PillHost.flipThumbnail(this), new Toggle() {
            @Override boolean chosen() { return flipNumber; }
            @Override void choose() {
                flipNumber = true;
                act();
            }
            @Override void click() {
                flipNumber = !flipNumber;
                if (flipNumber) rollNumber = false; // one or the other
            }
        });
        sparkleRow = add(changes, "Sparkle on tens", PillHost.sparkleThumbnail(this), new Toggle() {
            @Override boolean chosen() { return sparkle; }
            @Override void choose() {
                sparkle = true;
                act();
            }
            @Override void click() { sparkle = !sparkle; }
        });
        grid(changes, 3);
    }

    /**
     * Lays a section's rows out as tiles, a picture above the name, so a long list fits on one screen. Each keeps
     * what it did as a row; up, down and the sides go between them.
     */
    private void grid(Section section, int columns) { grid(section, section.views.size(), columns, 112, 1.4f); }

    private void grid(Section section, int count, int columns, int tallDp, float bigger) { grid(section, 0, count, columns, tallDp, bigger); }

    /** So many of a section's rows, from this one, as tiles where they were. */
    private void grid(Section section, int from, int count, int columns, int tallDp, float bigger) {
        LinearLayout across = null;
        int at = section.choices.indexOfChild(section.views.get(from));
        for (int n = from; n < from + count; n++) {
            LinearLayout row = (LinearLayout) section.views.get(n);
            Row choice = section.mine.get(n);
            section.choices.removeView(row);
            row.removeView(choice.mark); // a button that's lit when it's on says so, with no check mark
            choice.mark = null;
            buttons.put(row, choice);
            row.setBackground(tileBack());
            if (across == null || across.getChildCount() == columns) {
                across = new LinearLayout(this);
                across.setBaselineAligned(false); // or a name on two lines pushes its tile down
                LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, -2);
                if (n > from) line.topMargin = dp(10);
                section.choices.addView(across, at++, line);
            }
            row.setOrientation(LinearLayout.VERTICAL);
            row.setGravity(Gravity.CENTER);
            row.setPadding(dp(6), dp(4), dp(6), dp(4));
            for (int i = 0; i < row.getChildCount(); i++) {
                View part = row.getChildAt(i);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
                if (part instanceof Tile) {
                    p = new LinearLayout.LayoutParams(dp(PillView.WIDTH_DP), dp(29));
                    part.setScaleX(bigger);
                    part.setScaleY(bigger);
                    p.topMargin = dp(Math.round(15 * (bigger - 1))); // room for it, made bigger
                    p.bottomMargin = dp(Math.round(30 * (bigger - 1)));
                } else if (part instanceof TextView && i <= 1 && !((TextView) part).getText().toString().equals("\u2713")) {
                    TextView title = (TextView) part;
                    title.setPadding(0, 0, 0, 0);
                    title.setGravity(Gravity.CENTER);
                    title.setTextSize(15);
                } else if (part instanceof Tint.Dots) {
                    p = (LinearLayout.LayoutParams) part.getLayoutParams();
                    p.rightMargin = 0;
                    p.topMargin = dp(5);
                } else {
                    p.topMargin = dp(3);
                }
                part.setLayoutParams(p);
            }
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, dp(tallDp), 1);
            if (across.getChildCount() > 0) cell.leftMargin = dp(10);
            across.addView(row, cell);
        }
        while (across != null && across.getChildCount() < columns) across.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); // the last row lines up
    }

    private View flipRow, sparkleRow;
    private LinearLayout moveRow, pillSizeRow;
    private final java.util.Map<View, Row> buttons = new java.util.LinkedHashMap<>(); // tiles lit while they're on
    private static final int ON = 0xFF33415A, ON_RING = 0xFF8AB4F8;

    /** A tile's look: white while highlighted, lit blue while on, and dark otherwise. */
    private StateListDrawable tileBack() { return litBack(0xFF2A2B2E, 12); }

    /** The same for anything else that's chosen, over its own usual color. */
    private StateListDrawable litBack(int usual, int round) {
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused, android.R.attr.state_activated}, ring(TEXT, round));
        bg.addState(new int[] {android.R.attr.state_focused}, box(TEXT, round));
        bg.addState(new int[] {android.R.attr.state_activated}, ring(ON, round));
        bg.addState(new int[] {}, box(usual, round));
        return bg;
    }

    /** A row that's lit while it's the one chosen, in place of its check mark. */
    private void litRow(LinearLayout row, Row choice) {
        row.removeView(choice.mark);
        choice.mark = null;
        buttons.put(row, choice);
        row.setBackground(litBack(0, 9));
    }

    private GradientDrawable ring(int fill, int round) {
        GradientDrawable d = box(fill, round);
        d.setStroke(dp(2), ON_RING);
        return d;
    }

    private boolean builtWithSonos; // whether the Icon choices were made with the Sonos ones

    private void addIcons(LinearLayout list) {
        icons = new Section(list, "Icon");
        builtWithSonos = hasSonos();
        for (final Icon i : Icon.values()) {
            if (i == Icon.ORIGINAL) addExtras();
            if (i.extra()) continue;
            if ((i == Icon.SONOS || i == Icon.MY_SONOS) && !builtWithSonos) continue; // its logo and picture, only with one
            final PillView picture = PillView.iconSlice(this);
            picture.setLook(i, Format.NONE, Modes.NONE);
            if (i == Icon.SONOS_TEXT) values.add(new Runnable() { // says Text until there are words of one's own, so it isn't mistaken for the Sonos logo
                @Override public void run() { picture.setSampleText(Icon.ownText(SettingsActivity.this) ? null : "Text"); }
            });
            final LinearLayout iconRow = add(icons, i.title, picture, new Row() {
                @Override boolean chosen() { return icon == i; }
                @Override void choose() { icon = i; }
                @Override void click() {
                    ownIcon();
                    if (i == Icon.PICTURE) phone(Snap.ICON);
                    if (i == Icon.SONOS_TEXT) type();
                    choose();
                }
                @Override String hint() {
                    if (i == Icon.PICTURE) return chosen() ? PHONE : "OK to choose it with your phone";
                    if (i == Icon.SONOS_TEXT) return WORDS;
                    return super.hint();
                }
            });
            iconPictures[i.ordinal()] = picture;
            written.add(picture);
        }
        grid(icons, icons.views.size(), builtWithSonos ? 3 : 2, 92, 1.2f); // three and three, or two and two without a Sonos
        circleRow = addSwitch(icons, "Background circle", null, null, new Toggle() {
            @Override boolean chosen() { return icon.round() && Icon.circled(iconLook, pour != Pour.NONE); }
            @Override void choose() { }
            @Override void click() {
                ownIcon();
                Icon.saveCircled(iconLook, pour != Pour.NONE, !Icon.circled(iconLook, pour != Pour.NONE));
            }
        });
        colorIconRow = addValue(icons, "Icon color", null, null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { previewTheme = true; }
            @Override void click() {
                ownIcon();
                previewTheme = true;
                Object[] next = iconColorNext();
                int kind = (Integer) next[0];
                Icon.saveColored(iconLook, pour != Pour.NONE, kind == ICON_THEME);
                Tint.saveIconCut(iconLook, kind == ICON_CUT);
                ((Tint) next[1]).saveIcon(iconLook);
            }
            @Override String hint() {
                Object[] next = iconColorNext();
                return "OK for " + iconColorName((Integer) next[0], (Tint) next[1]).toLowerCase(java.util.Locale.ROOT);
            }
            @Override String value() {
                return "";
            }
        });
        Tint[] inks = inkChoices(), withCut = new Tint[inks.length + 1];
        withCut[0] = inks[0];
        withCut[1] = Tint.GRAY; // the pill's color
        System.arraycopy(inks, 1, withCut, 2, inks.length - 1);
        iconDots = addDots((LinearLayout) colorIconRow, withCut);
        flush(iconDots);
        explainPlain((LinearLayout) colorIconRow, "Icon color", true);
        circleRow.getLayoutParams().height = dp(LABEL_DP);
    }

    /** One line for several icons, where OK goes through them like a theme's colors. */
    private void addExtras() {
        extraPicture = PillView.iconSlice(this);
        LinearLayout row = add(icons, extra.title, extraPicture, new Row() {
            @Override boolean chosen() { return icon.extra(); }
            @Override void choose() {
                icon = extra;
                if (icon.moves()) act(); // it only moves when the volume does
            }
            @Override void click() {
                ownIcon();
                icon = icon.extra() ? icon.next() : extra;
                if (icon.moves()) act(); else stopActing();
            }
            @Override String hint() { return chosen() ? "OK for the next icon" : "OK to choose, then again for more icons"; }
        });
        row.getLayoutParams().height = dp(LABEL_DP);
        extraName = (TextView) row.getChildAt(1);
        extraDots = addDots(row, new Icon[] {Icon.ORIGINAL, Icon.WAVES, Icon.LEVELS, Icon.SOUNDBAR, Icon.PAIR, Icon.TV, Icon.SUB, Icon.HEADPHONES, Icon.NOTES});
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
                    if (m == MuteStyle.PICTURE) phone(Snap.MUTED);
                    choose();
                }
                @Override String hint() {
                    if (m == MuteStyle.PICTURE) return chosen() ? PHONE : "OK to choose it with your phone";
                    if (!chosen() || m == MuteStyle.ZERO) return super.hint();
                    return m == MuteStyle.WORD ? "OK for the next color" : "Crosses out " + crossed.title + ". OK for " + crossed.next().title;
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
            litRow(row, mutes.mine.get(mutes.mine.size() - 1));
        }
        final LinearLayout wordOnly = addSwitch(mutes, "Color only the word", null, null, new Toggle() {
            @Override boolean chosen() { return muteWordOnly; }
            @Override void choose() { previewMuted = true; }
            @Override void click() {
                muteWordOnly = !muteWordOnly;
                previewMuted = true;
            }
            @Override String hint() { return muteWordOnly ? "OK to color the whole pill" : "OK to keep the pill as it is and color only the word"; }
        });
        wordOnly.getLayoutParams().height = dp(LABEL_DP);
        final LinearLayout sign = addSwitch(mutes, "Keep a sign on screen", null, null, new Toggle() {
            @Override boolean chosen() { return MuteBadge.on(SettingsActivity.this); }
            @Override String hint() { return chosen() ? "OK to turn it off" : "OK for a sign in the corner until it's unmuted"; }
            @Override void choose() {
                previewMuted = true;
                showSign(MuteBadge.timed(SettingsActivity.this)); // up in the corner, where it will be
            }
            @Override void click() {
                MuteBadge.save(SettingsActivity.this, !chosen());
                previewMuted = true;
                showSign(MuteBadge.timed(SettingsActivity.this));
            }
            @Override void left() { showSign(null); }
        });
        final LinearLayout howLong = addSwitch(mutes, "Say how long", null, null, new Toggle() {
            @Override boolean chosen() { return MuteBadge.timed(SettingsActivity.this); }
            @Override String hint() { return chosen() ? "OK to turn it off" : "OK to say how long on the sign, such as Muted 3 min"; }
            @Override void choose() {
                previewMuted = true;
                showSign(true);
            }
            @Override void click() {
                MuteBadge.saveTimed(SettingsActivity.this, !chosen());
                showSign(true);
            }
            @Override void left() { showSign(null); }
        });
        final LinearLayout breathe = addSwitch(mutes, "Breathe", null, null, new Toggle() {
            @Override boolean chosen() { return MuteBadge.breathes(SettingsActivity.this); }
            @Override String hint() { return chosen() ? "OK to turn it off" : "OK to dim and brighten slowly while muted"; }
            @Override void choose() {
                previewMuted = true;
                if (MuteBadge.on(SettingsActivity.this)) showSign(MuteBadge.timed(SettingsActivity.this)); // it breathes too
            }
            @Override void click() {
                MuteBadge.saveBreathes(SettingsActivity.this, !chosen());
                previewMuted = true;
                if (MuteBadge.on(SettingsActivity.this)) showSign(MuteBadge.timed(SettingsActivity.this));
            }
            @Override void left() { showSign(null); }
        });
        for (View v : new View[] {sign, howLong, breathe}) v.getLayoutParams().height = dp(LABEL_DP);
        values.add(new Runnable() {
            @Override public void run() {
                enable(wordOnly, muteStyle == MuteStyle.WORD && muteTint != Tint.GRAY);
                enable(howLong, MuteBadge.on(SettingsActivity.this));
            }
        });
    }

    private MuteBadge signPreview;

    /** The muted sign in the top corner as it will look, saying how long or not; null takes it away. */
    private void showSign(Boolean timed) {
        if (signPreview == null) {
            signPreview = new MuteBadge(this);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
            p.topMargin = dp(MuteBadge.TOP_DP);
            p.rightMargin = dp(MuteBadge.MARGIN_DP);
            addContentView(signPreview, p);
        }
        if (timed == null) {
            signPreview.stop();
            signPreview.setVisibility(View.GONE);
            return;
        }
        signPreview.set(android.os.SystemClock.uptimeMillis() - 3 * 60_000, timed, MuteBadge.breathes(this)); // as if muted 3 minutes ago
        signPreview.setVisibility(View.VISIBLE);
    }

    private static final String DAILY = "Surprise me daily is choosing this.\n\nTo choose it yourself, turn that off, or keep today's look and change it from there.";

    private static final String DETECTED = "Detected automatically from what's playing";

    /** A small heading among the choices. */
    private TextView under(String text, int above) {
        TextView v = label(text, 14, DIM);
        v.setPadding(dp(10), dp(above), 0, dp(4));
        return v;
    }

    private void addLabels(LinearLayout list) {
        labels = new Section(list, "Sound labels");
        labels.header.setText(tiles ? "Sound labels" : DETECTED);
        if (tiles) labels.choices.addView(under(DETECTED, 0));
        labels.choices.addView(under("Surround sound", tiles ? 8 : 4));
        for (final FormatStyle f : FormatStyle.values()) {
            PillView picture = PillView.formatSlice(this);
            picture.setLook(Icon.NONE, f.apply(sample, true), Modes.NONE);
            written.add(picture);
            add(labels, f.title, picture, new Row() {
                @Override boolean chosen() { return format == f; }
                @Override void choose() { format = f; }
            }).getLayoutParams().height = dp(LABEL_DP);
        }
        grid(labels, FormatStyle.values().length, FormatStyle.values().length, 92, 1.2f); // side by side, so it all fits
        labels.choices.addView(under("Also show", 8));
        PillView plain = PillView.formatSlice(this);
        plain.setLook(Icon.NONE, Format.STEREO, Modes.NONE);
        written.add(plain);
        addSwitch(labels, "Plain stereo or mono", null, plain, new Toggle() {
            @Override boolean chosen() { return stereo; }
            @Override void choose() { stereo = previewStereo = true; }
            @Override void click() {
                stereo = !stereo;
                previewStereo = true;
            }
        }).getLayoutParams().height = dp(LABEL_DP);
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
            }).getLayoutParams().height = dp(LABEL_DP);
        }
        addSwitch(labels, "Switch them with OK", null, null, new Toggle() {
            @Override boolean chosen() { return VolumeNumberService.remoteModes(SettingsActivity.this); }
            @Override void choose() { }
            @Override void click() { VolumeNumberService.saveRemoteModes(SettingsActivity.this, !chosen()); }
            @Override String hint() {
                return chosen() ? "OK to turn it off" : "With a Sonos, OK while the pill is showing opens Night Sound and Speech Enhancement";
            }
        }).getLayoutParams().height = dp(LABEL_DP);
    }

    /** The warning when it's loud, with Volume as it's about the volume. */
    private void addLoud() {
        warningPicture = PillView.volumeSlice(this);
        warningPicture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
        // What counts as loud is up to each home: OK goes from off through 30 to 80, then off, and the line says which.
        LinearLayout row = addValue(volumes, "Warn when loud", null, warningPicture, new Row() {
            @Override boolean chosen() { return warns; }
            @Override void choose() { previewLoud = true; }
            @Override void click() {
                LoudWarning[] all = LoudWarning.values();
                if (!warns) {
                    warns = true;
                    warning = all[0];
                } else if (warning == all[all.length - 1]) {
                    warns = false;
                } else {
                    warning = warning.next();
                }
                previewLoud = warns;
            }
            @Override String hint() {
                LoudWarning[] all = LoudWarning.values();
                return !warns ? "OK to warn from " + all[0].volume : warning == all[all.length - 1] ? "OK to turn it off" : "OK for from " + warning.next().volume;
            }
            @Override String value() { return warns ? "From " + warning.volume : "Off"; }
        });
        warningWedge = new LoudWarning.Wedge(this);
        LinearLayout.LayoutParams wedge = new LinearLayout.LayoutParams(dp(LoudWarning.Wedge.WIDTH_DP), dp(16));
        wedge.rightMargin = dp(6);
        row.addView(warningWedge, tiles ? 2 : 3, wedge);
        row.getLayoutParams().height = dp(LABEL_DP);
        PillView loud = PillView.volumeSlice(this);
        loud.setLook(Icon.NONE, Format.NONE, Modes.NONE);
        loud.setSnap(Snap.LOUD);
        addSwitch(volumes, "Emoji or picture when loud", null, loud, new Toggle() {
            @Override boolean chosen() { return warns && loudPicture; }
            @Override void choose() { warns = loudPicture = previewLoud = true; }
            @Override void click() {
                loudPicture = !chosen();
                warns = previewLoud = true;
                if (loudPicture) phone(Snap.LOUD); // straight to choosing it
            }
            @Override String hint() { return chosen() ? "OK to turn it off" : "OK to choose one with your phone"; }
        }).getLayoutParams().height = dp(LABEL_DP);
    }

    private void addMore(LinearLayout list) {
        more = new Section(list, "More");
        more.say("\u203A");
        more.value.setTextSize(24); // the arrow is small beside the others' words, so it's bigger
        more.value.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        more.value.setIncludeFontPadding(false);
        addValue(more, "Move the pill", "To line it up with your TV's own", null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() { mover = new Mover(); }
            @Override String hint() { return "OK to move it"; }
            @Override String value() { return Spot.moved(SettingsActivity.this) ? Spot.words(SettingsActivity.this) : "Not moved"; }
        });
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
        addValue(more, "Saved looks", "Keep up to five, go back to one, or copy one to another TV", null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() {
                back = true; // the look may change there
                startActivity(new Intent(SettingsActivity.this, SavedActivity.class));
            }
            @Override String hint() { return "OK to save this look, or use one you saved"; }
            @Override String value() { int n = Backup.count(SettingsActivity.this); return n == 0 ? "None" : n + " of " + Backup.SLOTS; }
        });
        LinearLayout site = new LinearLayout(this); // where it comes from, for the rest of what it can do
        site.setGravity(Gravity.CENTER_VERTICAL);
        site.setPadding(dp(10), dp(8), 0, 0);
        ReportActivity.Code code = new ReportActivity.Code(this);
        code.set(QrCode.of(SITE));
        site.addView(code, new LinearLayout.LayoutParams(dp(100), dp(100)));
        updater = new Updater();
        site.addView(updater.all, new LinearLayout.LayoutParams(0, -2, 1));
        more.choices.addView(site);
    }

    private static final String SITE = "https://github.com/Fofer/look-hear";

    private Updater updater;

    /** Which version this is, with a button that looks on GitHub for a newer one, downloads it and has Android install it. */
    private final class Updater {
        private static final String USUAL = "Scan for how it all works and what's new.", CHECK = "Check for updates";

        final LinearLayout all = column();
        private final TextView says = label("", 14, DIM), button = button(CHECK);
        private Update found;
        private Runnable next; // what OK does, or null while it's busy
        private String hint;
        private boolean allowing;

        private final Runnable look = new Runnable() {
            @Override public void run() { look(); }
        };
        private final Runnable news = new Runnable() {
            @Override public void run() { popUp = new NewsBox(found.version, found.news(version()), get); }
        };
        private final Runnable get = new Runnable() {
            @Override public void run() { get(); }
        };

        Updater() {
            all.setPadding(dp(16), 0, 0, 0);
            LinearLayout line = new LinearLayout(SettingsActivity.this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(label("Look Hear version " + version(), 16, TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(button, new LinearLayout.LayoutParams(-2, dp(36)));
            all.addView(line, new LinearLayout.LayoutParams(-1, -2));
            says.setLineSpacing(0, 1.15f);
            says.setPadding(0, dp(6), 0, 0);
            all.addView(says);
            button.setBackground(litBack(0xFF3C4043, 9));
            Row row = new Row() {
                @Override boolean chosen() { return found != null; } // blue while there's one to get
                @Override void choose() { }
                @Override void click() { if (next != null) next.run(); }
                @Override String hint() { return hint; }
            };
            wire(more, button, button, row);
            buttons.put(button, row);
            set(CHECK, USUAL, "OK to look on GitHub for a newer version", look);
        }

        private void set(String onButton, String what, String hint, Runnable then) {
            button.setText(onButton);
            button.setActivated(found != null);
            says.setText(what + "\n" + SITE.replace("https://", ""));
            this.hint = hint;
            next = then;
            if (button.isFocused()) say(hint);
        }

        private void later(final Runnable r) {
            runOnUiThread(new Runnable() {
                @Override public void run() { if (!isDestroyed()) r.run(); }
            });
        }

        private void look() {
            set("Checking\u2026", USUAL, "", null);
            new Thread("update-look") {
                @Override public void run() {
                    Update u = null;
                    try {
                        u = Update.newest();
                    } catch (java.io.IOException | RuntimeException e) {
                        android.util.Log.w("LookHear", "no answer about updates: " + e);
                    }
                    final Update got = u;
                    later(new Runnable() {
                        @Override public void run() {
                            found = got != null && got.newerThan(version()) ? got : null;
                            if (got == null) set("Try again", "GitHub didn't answer. Is the TV online?", "OK to look again", look);
                            else if (found == null) set("Up to date", USUAL, "You have the newest version. OK to look again", look);
                            else set("Update to " + found.version, USUAL, "OK to see what's new, and install it", news);
                        }
                    });
                }
            }.start();
        }

        private void get() {
            if (!getPackageManager().canRequestPackageInstalls()) { // Android has each app allowed once
                set("Allow updates", "First, turn on Look Hear on the TV's next screen, then press Back. It's only needed once.", "OK to open that screen", new Runnable() {
                    @Override public void run() {
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    android.net.Uri.parse("package:" + getPackageName())));
                            allowing = true;
                        } catch (RuntimeException e) {
                            set("Try again", "Look for Install unknown apps in the TV's settings, and turn on Look Hear there.", "OK once it's on", get);
                        }
                    }
                });
                return;
            }
            final Update u = found;
            set("Downloading\u2026", USUAL, "", null);
            new Thread("update-get") {
                @Override public void run() {
                    try {
                        java.io.File apk = u.download(SettingsActivity.this, new Update.Progress() {
                            @Override public void percent(final int done) {
                                later(new Runnable() {
                                    @Override public void run() { button.setText("Downloading " + done + "%"); }
                                });
                            }
                        });
                        if (screen != SettingsActivity.this) { // nobody's here to say yes
                            later(new Runnable() {
                                @Override public void run() { set("Update to " + u.version, USUAL, "OK to see what's new, and install it", news); }
                            });
                            return;
                        }
                        later(new Runnable() {
                            @Override public void run() { set("Installing\u2026", "The TV asks first. Look Hear closes while it's updated.", "", null); }
                        });
                        Update.install(getApplicationContext(), apk, new Update.Result() {
                            @Override public void failed(String why) { if (why != null) again(why); }
                        });
                    } catch (java.io.IOException | RuntimeException e) {
                        android.util.Log.w("LookHear", "couldn't update: " + e);
                        again("The download didn't work. Nothing was changed.");
                    }
                }
            }.start();
        }

        private void again(final String why) {
            later(new Runnable() {
                @Override public void run() { set("Try again", why, "OK to try again", get); }
            });
        }

        /** Back from the screen where it's allowed. */
        void returned() {
            if (!allowing) return;
            allowing = false;
            get();
        }
    }

    private static CharSequence styled(String text, int color, int sp) {
        android.text.SpannableString t = new android.text.SpannableString(text);
        t.setSpan(new android.text.style.ForegroundColorSpan(color), 0, t.length(), 0);
        t.setSpan(new android.text.style.AbsoluteSizeSpan(sp, true), 0, t.length(), 0);
        return t;
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    private void addPhone() {
        addValue(volumes, "Emoji or picture", null, null, new Row() {
            @Override boolean chosen() { return false; }
            @Override void choose() { }
            @Override void click() { phone(null); }
            @Override String hint() { return "OK for a code to scan, for muted, the icon or loud"; }
            @Override String value() { return snaps().isEmpty() ? "None" : "In use"; }
        }).getLayoutParams().height = dp(LABEL_DP);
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

    /**
     * Says under a color's name why the theme's color isn't among its choices now. An icon that can't be colored at all
     * is grayed out, and the remote skips it.
     */
    private void explainPlain(final LinearLayout row, final String text, final boolean icons) {
        final TextView title = (TextView) row.getChildAt(0);
        values.add(new Runnable() {
            @Override public void run() {
                boolean none = icons ? !icon.matches() : !numbered();
                String why = !none ? null : !icons ? "There's no number in this style" : icon == Icon.NONE ? "There's no icon to color" : "This icon keeps its own color";
                enable(row, !none);
                if (icons) iconDots.choose(Tint.iconCut(iconLook) ? Tint.GRAY : inkDot(Tint.loadIcon(iconLook), Icon.colored(iconLook, pour != Pour.NONE)));
                else numberDots.choose(inkDot(numberTint, textMatches));
                if (why == null) title.setText(text); else explain(row, title, text, why);
                row.getLayoutParams().height = dp(why == null ? LABEL_DP : 48);
                row.requestLayout();
            }
        });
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
        inputs = new Section(list, "HDMI inputs");
        inputs.header.setText("Pick an HDMI input, then choose its theme, animation, icon or font");
        if (plugged.isEmpty()) {
            inputs.replace("This TV or device doesn't tell apps about its inputs, so they all have the same look.");
            return;
        }
        addInput(null, "The usual look");
        for (Inputs.Input i : plugged) addInput(i.id, i.name);
    }

    private void addInput(final String id, String name) {
        final PillView picture = plainFace(PillView.volumeSlice(this));
        picture.setSample(Style.FILL_NUMBER, false);
        final String called = name;
        final LinearLayout row = add(inputs, name, picture, new Row() {
            @Override boolean chosen() { return id == null ? edited == null : id.equals(edited); }
            @Override void choose() { loadLook(id); }
            @Override void click() {
                if (chosen() && Look.any(SettingsActivity.this, id)) {
                    popUp = new ForgetBox(id, called);
                } else {
                    edited = id;
                }
            }
            @Override String hint() {
                boolean own = Look.any(SettingsActivity.this, id);
                if (!chosen()) return own ? "OK to change its look" : id == null ? "OK to change it" : "OK to give it its own look";
                return id == null ? "Every input without its own look has this" : own ? "OK to go back to the usual look" : "Now choose its theme, animation, icon or font";
            }
        });
        litRow(row, inputs.mine.get(inputs.mine.size() - 1));
        final TextView title = (TextView) row.getChildAt(1);
        values.add(new Runnable() {
            @Override public void run() {
                boolean has = Look.any(SettingsActivity.this, id);
                Context c = Look.of(SettingsActivity.this, id);
                // Says which look it is, unless it's just the usual one again.
                if (has || id == null) {
                    String own = id == null ? lookTitle(c) : ownTitle(id);
                    explain(row, title, called, own);
                    if (!tiles && own.length() > 42) row.getLayoutParams().height = dp(74); // it takes two lines
                } else {
                    title.setText(called);
                    row.getLayoutParams().height = dp(ROW_DP);
                }
                Daily d = Daily.now(c);
                Theme t = d != null ? d.theme : Theme.now(c, Theme.load(c), Theme.lightByDay(c));
                picture.setTheme(t, d != null ? d.tint : Tint.load(c, t));
                Context font = Look.font(SettingsActivity.this, id);
                picture.setNumberFont(NumberFont.load(font, t));
                picture.setTextMatches(NumberFont.matches(font));
            }
        });
    }

    /** What an input has of its own, such as "Its own: Blocks, emoji or picture icon, 8-bit font". */
    private String ownTitle(String input) {
        List<String> all = new ArrayList<>();
        Context c = Look.of(this, input), font = Look.font(this, input);
        if (Look.has(this, input)) all.add(lookTitle(c));
        if (Look.hasIcon(this, input)) {
            Icon i = Icon.load(Look.icon(this, input));
            all.add(i == Icon.ORIGINAL ? "speaker icon" : i == Icon.PICTURE ? "emoji or picture icon" : i == Icon.NONE ? "no icon"
                    : i == Icon.SONOS ? i.title : i == Icon.SONOS_TEXT ? "\u201C" + Icon.text(Look.icon(this, input)) + "\u201D in text" : (i == Icon.TV ? i.title : i.title.toLowerCase(java.util.Locale.ROOT)) + " icon");
        }
        if (Look.hasFont(this, input)) {
            Theme t = Theme.now(c, Theme.load(c), Theme.lightByDay(c));
            all.add(NumberFont.or(NumberFont.load(font, t), t.pixels()).title.toLowerCase(java.util.Locale.ROOT) + " font" + (NumberFont.matches(font) ? " in color" : ""));
        }
        return "Its own: " + android.text.TextUtils.join(", ", all);
    }

    /** A saved look in a few words, such as "Aquarium" or "Outline, Sand". */
    private String lookTitle(Context c) {
        Daily d = Daily.now(c);
        if (d != null) return d.title();
        Theme t = Theme.load(c);
        Rotation r = Rotation.load(c);
        Pour p = r.current(c);
        String theme = titled(t, Theme.lightByDay(c));
        if (r.turns()) return r == Rotation.ORDER ? "Animations in order" : "Animations, shuffled";
        return p == Pour.NONE ? theme : p.scene() || t.pixels() ? p.title : theme + ", " + p.title;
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
        // Turns it off for a while, without going to Android's accessibility settings.
        final TextView power = button("");
        powerLook(power, VolumeNumberService.on(this));
        power.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                powerLook(power, VolumeNumberService.on(SettingsActivity.this));
                if (!focused) return;
                browse(null);
                hint.setText(VolumeNumberService.on(SettingsActivity.this) ? "OK to disable it, and see the TV's own pill" : "OK to enable it again");
            }
        });
        power.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !VolumeNumberService.on(SettingsActivity.this);
                VolumeNumberService.saveOn(SettingsActivity.this, on);
                powerLook(power, on);
                hint.setText(on ? "Enabled. OK to disable it" : "Disabled until you enable it here. OK to enable it");
                show(); // the preview shows the TV's own pill while it's off
            }
        });
        power.setId(View.generateViewId());
        foot.addView(power, new LinearLayout.LayoutParams(-2, -1));
        TextView report = button("Send TV report");
        report.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                ((TextView) v).setTextColor(focused ? DARK : TEXT);
                if (!focused) return;
                browse(null);
                hint.setText("Tell us how Look Hear works on your TV, with your phone");
            }
        });
        report.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, ReportActivity.class)); }
        });
        more.line.setNextFocusDownId(power.getId()); // it would go to one closer to the middle
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(-2, -1);
        second.leftMargin = dp(7);
        foot.addView(report, second);
        TextView thanks = button("Send thanks");
        thanks.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                ((TextView) v).setTextColor(focused ? DARK : TEXT);
                if (!focused) return;
                browse(null);
                hint.setText("Ko-fi or Buy Me a Coffee, with your phone");
            }
        });
        thanks.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, ThanksActivity.class)); }
        });
        LinearLayout.LayoutParams third = new LinearLayout.LayoutParams(-2, -1);
        third.leftMargin = dp(7);
        foot.addView(thanks, third);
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
                hint.setText("Back to your TV's own look, plus the number. OK twice");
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
                hint.setText(sure ? "It's your TV's own look again, plus the number" : "OK again to reset everything");
                sure = !sure;
            }
        });
        LinearLayout.LayoutParams next = new LinearLayout.LayoutParams(-2, -1);
        next.leftMargin = dp(7);
        foot.addView(reset, next);
        for (int i = 0; i < foot.getChildCount(); i++) foot.getChildAt(i).setPadding(dp(13), 0, dp(13), 0); // or it would reach the hint
        left.addView(foot, place(0, FOOT - TOP, tiles ? TILES_WIDTH : LIST_WIDTH + 38, 38));
    }

    /** Shows a setting's choices beside the list, without changing anything. Null shows none. */
    private void browse(Section to) {
        Section from = at;
        at = to;
        highlighted = null;
        if (from != null && from != to) from.lane.setVisibility(View.INVISIBLE);
        if (to != null && !tiles) to.lane.setVisibility(View.VISIBLE);
        if (from != to) kept = false;
        for (Section s : sections) s.paint();
        plain();
        load(); // drop whatever the last highlighted row was previewing
        if (to == surprise) daily = surprising;
        mark();
        show();
        hint.setText(at == inputs && plugged.isEmpty() ? "Not available on this TV or device" : tiles ? "OK to open" : at != null && at.entry() == null ? "" : "OK or right to choose");
    }

    /** Stops previewing anything special. */
    private void plain() {
        previewStereo = previewMuted = previewTheme = previewLoud = previewQuiet = false;
        previewModes = Modes.NONE;
    }

    @Override public void onBackPressed() {
        if (popUp != null) popUp.close(false);
        else if (mover != null) mover.close(false);
        else if (panelOpen()) closePanel();
        else if (highlighted != null && !tiles) at.line.requestFocus();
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

    /** Asks before an input loses its own look, as that can't be undone. */
    private final class ForgetBox extends Box {
        private final String input;

        ForgetBox(String input, String name) {
            this.input = input;
            box.addView(label("Reset " + name + "?", 24, TEXT));
            TextView what = label("This puts it back to the usual look, and erases the theme, animation, icon or font you chose for it.\n\nAre you sure?", 16, TEXT);
            what.setLineSpacing(0, 1.2f);
            what.setPadding(0, dp(10), 0, dp(20));
            box.addView(what);
            LinearLayout buttons = new LinearLayout(SettingsActivity.this);
            TextView no = answer("Cancel", false);
            buttons.addView(no, new LinearLayout.LayoutParams(-2, dp(40)));
            LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, dp(40));
            beside.leftMargin = dp(10);
            buttons.addView(answer("Reset", true), beside);
            box.addView(buttons);
            open(460, no);
        }

        @Override void close(boolean yes) {
            popUp = null;
            if (yes) {
                Look.drop(SettingsActivity.this, input);
                edited = null;
                daily = Daily.now(SettingsActivity.this);
            }
            load();
            back.requestFocus();
            page.removeView(this);
            load();
            mark();
            show();
        }
    }

    private boolean askedAboutOld;

    private boolean oldOne() {
        try {
            getPackageManager().getPackageInfo(OldBox.OLD, 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Before 2.94 Look Hear had another name inside Android, so it's still there next to this one. Offers to remove it. */
    private final class OldBox extends Box {
        private static final String OLD = "local.arcvolume";

        OldBox() {
            box.addView(label("Remove the older Look Hear?", 24, TEXT));
            TextView why = label("An older version is still on this TV. While both are on, you may see two pills.\n\n"
                    + "This one starts with its own settings, so look at the older one first if there's a look you want to copy.", 16, TEXT);
            why.setLineSpacing(0, 1.2f);
            why.setPadding(0, dp(12), 0, dp(20));
            box.addView(why);
            LinearLayout buttons = new LinearLayout(SettingsActivity.this);
            TextView yes = answer("Remove it", true);
            buttons.addView(yes, new LinearLayout.LayoutParams(-2, dp(40)));
            LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, dp(40));
            beside.leftMargin = dp(10);
            buttons.addView(answer("Not now", false), beside);
            box.addView(buttons);
            open(560, yes);
        }

        @Override void close(boolean yes) {
            if (yes) { // the TV asks too, and this closes once it's gone
                try {
                    startActivity(new Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + OLD)));
                    return;
                } catch (RuntimeException e) {
                    android.util.Log.w("LookHear", "couldn't remove the old one: " + e);
                }
            }
            popUp = null;
            if (back != null) back.requestFocus();
            page.removeView(this);
        }
    }

    /** What's new in an update, to read before installing it. */
    private final class NewsBox extends Box {
        private final Runnable update;

        NewsBox(String version, CharSequence news, Runnable update) {
            this.update = update;
            box.addView(label("What's new in Look Hear " + version, 24, TEXT));
            final TextView text = label("", 15, TEXT);
            text.setText(news.length() > 0 ? news : "There are no notes for this one.");
            text.setLineSpacing(0, 1.2f);
            text.setPadding(0, 0, dp(14), 0); // clear of the scroll bar
            final android.widget.ScrollView scroll = new android.widget.ScrollView(SettingsActivity.this) {
                @Override protected void onMeasure(int w, int h) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(dp(300), MeasureSpec.AT_MOST)); } // as tall as the notes, up to this
            };
            scroll.setFocusable(false); // up and down move it from the buttons
            scroll.setScrollbarFadingEnabled(false);
            scroll.addView(text);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(12);
            p.bottomMargin = dp(18);
            box.addView(scroll, p);
            LinearLayout buttons = new LinearLayout(SettingsActivity.this);
            buttons.setGravity(Gravity.CENTER_VERTICAL);
            TextView yes = answer("Update now", true), no = answer("Not now", false);
            buttons.addView(yes, new LinearLayout.LayoutParams(-2, dp(40)));
            LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, dp(40));
            beside.leftMargin = dp(10);
            buttons.addView(no, beside);
            final TextView more = label("Up and down to read more", 14, DIM);
            more.setPadding(dp(16), 0, 0, 0);
            more.setVisibility(View.INVISIBLE);
            buttons.addView(more);
            box.addView(buttons);
            View.OnKeyListener keys = new View.OnKeyListener() {
                @Override public boolean onKey(View v, int key, KeyEvent e) {
                    if (key != KeyEvent.KEYCODE_DPAD_UP && key != KeyEvent.KEYCODE_DPAD_DOWN) return false;
                    if (e.getAction() == KeyEvent.ACTION_DOWN) scroll.smoothScrollBy(0, dp(key == KeyEvent.KEYCODE_DPAD_UP ? -100 : 100));
                    return true;
                }
            };
            yes.setOnKeyListener(keys);
            no.setOnKeyListener(keys);
            open(620, yes);
            scroll.post(new Runnable() {
                @Override public void run() { if (text.getHeight() > scroll.getHeight()) more.setVisibility(View.VISIBLE); }
            });
        }

        @Override void close(boolean yes) {
            popUp = null;
            back.requestFocus();
            page.removeView(this);
            if (yes) update.run();
        }
    }

    /** Says what Surprise me daily does before turning it on. */
    private final class PopUp extends Box {
        PopUp() {
            LinearLayout pictures = new LinearLayout(SettingsActivity.this);
            // From one side of the box to the other, to show how many kinds there are.
            Object[] all = {Pour.AQUARIUM, Theme.BLOCKS, Pour.FIRE, Theme.METER, Pour.TUBE_MAN, Theme.OUTLINE, Pour.ROCKET,
                    Theme.SLIDER, Pour.LAVA, Theme.POCKET, Pour.FIREWORKS, Theme.MOVING, Pour.BEER};
            for (int i = 0; i < all.length; i++) {
                if (i > 0) pictures.addView(new View(SettingsActivity.this), new LinearLayout.LayoutParams(0, 1, 1));
                Object look = all[i];
                pictures.addView(look instanceof Pour ? moving((Pour) look) : still((Theme) look), new LinearLayout.LayoutParams(dp(27), dp(98)));
            }
            box.addView(pictures, new LinearLayout.LayoutParams(-1, -2));
            TextView title = label("Surprise me daily", 24, TEXT);
            title.setPadding(0, dp(18), 0, dp(10));
            box.addView(title);
            TextView what = label("Wake up to a new look every day: a theme, a color and sometimes an animation, with something festive for the holidays.", 16, TEXT);
            what.setLineSpacing(0, 1.2f);
            box.addView(what);
            TextView rest = label("Your size, icon, sound labels and loud warning stay the same. Any animation you leave out, under "
                    + "Animation with In order or Shuffled, is left out here too. Turn it off anytime to get your own look back.", 15, DIM);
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
            pill.setTheme(t, t == Theme.BLOCKS ? Tint.GREEN : t == Theme.METER ? Tint.PINK : t == Theme.POCKET ? Tint.LIME
                    : t == Theme.SLIDER ? Tint.ORANGE : t == Theme.MOVING ? Tint.PURPLE : Tint.TEAL);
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
        scan();
        system.removeCallbacks(ask);
        stopActing();
        super.onPause();
    }

    private boolean back; // from another page

    @Override protected void onResume() {
        super.onResume();
        if (icons != null && hasSonos() != builtWithSonos) { // a Sonos was found or chosen, or is gone: Icon's choices change
            recreate();
            return;
        }
        screen = this;
        makeWay();
        shuffleFaces();
        boolean on = VolumeNumberService.enabled(this);
        status.setVisibility(on ? View.GONE : View.VISIBLE);
        if (surprising != null || back) { // it may be another day, or there may be a new picture
            back = false;
            load();
            mark();
            show();
        } else {
            scan();
        }
        if (updater != null) updater.returned();
        if (popUp instanceof OldBox) { // back from removing it, or not
            if (!oldOne()) popUp.close(false);
        } else if (popUp == null && !askedAboutOld && oldOne()) {
            askedAboutOld = true;
            page.post(new Runnable() { // once something has the focus, to go back to
                @Override public void run() { if (popUp == null && !isDestroyed()) popUp = new OldBox(); }
            });
        }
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
                                + (sound.raw != null ? ", which is new here. Send TV report to say if it works" : "")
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
        if (isFinishing()) Update.forget();
        sounds.close();
        super.onDestroy();
    }

    /** The theme and animation of an input, or the usual ones. */
    private void loadLook(String input) {
        look = Look.of(this, input);
        iconLook = Look.icon(this, input);
        fontLook = Look.font(this, input);
        icon = Icon.load(iconLook);
        theme = Theme.load(look);
        lightByDay = Theme.lightByDay(look);
        for (Theme t : Theme.values()) {
            tints[t.ordinal()] = Tint.load(look, t);
            fonts[t.ordinal()] = NumberFont.load(fontLook, t);
        }
        textMatches = NumberFont.matches(fontLook);
        numberTint = Tint.loadText(fontLook);
        water = Water.load(look);
        numberSize = NumberSize.load(fontLook);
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
        loudPicture = Snap.loud(this);
        style = Style.load(this);
        format = FormatStyle.load(this);
        stereo = FormatStyle.labelsStereo(this);
        allowed = Modes.allowed(this);
        glow = GlowView.enabled(this);
        glowTint = Tint.loadGlow(this);
        move = Move.load(this);
        beside = Beside.load(this);
        resize = Resize.load(this);
        growNumber = PillView.numberGrows(this);
        rollNumber = PillView.rolls(this);
        flipNumber = PillView.flips(this);
        sparkle = PillView.sparkles(this);
        ripple = RippleView.enabled(this);
        slide = PillHost.slides(this);
        muteStyle = MuteStyle.load(this);
        crossed = MuteStyle.Crossed.load(this);
        muteTint = Tint.loadMute(this);
        muteWordOnly = MuteStyle.wordOnly(this);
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

    /** Green with a check while it's on, red while it's off, so no one wonders why nothing shows. */
    private void powerLook(TextView v, boolean on) {
        grayWhileOff(v, on);
        boolean focused = v.isFocused();
        v.setText(on ? "\u2713 Enabled" : "\u2715 Disabled");
        int color = on ? (focused ? 0xFF81C995 : 0xFF1E8E3E) : (focused ? 0xFFF28B82 : 0xFFC5221F);
        v.setBackground(box(color, 9));
        v.setTextColor(focused ? DARK : 0xFFFFFFFF);
    }

    private TextView offNote;

    /** While it's disabled, everything it would change is gray and can't be chosen, so it's clear why nothing happens. */
    private void grayWhileOff(TextView power, boolean on) {
        for (Section section : sections) {
            section.line.setAlpha(on ? 1 : 0.3f);
            section.line.setFocusable(on);
        }
        if (system != null) {
            system.setAlpha(on ? 1 : 0.3f);
            system.setFocusable(on);
        }
        if (offNote == null && system != null) {
            offNote = label("Disabled. Enable it at the bottom left to change the look.", 14, 0xFFF28B82);
            offNote.setPadding(dp(12), 0, 0, 0);
            ((LinearLayout) system.getParent()).addView(offNote);
        }
        if (offNote != null) offNote.setVisibility(on ? View.GONE : View.VISIBLE);
        if (!on && panelOpen()) closePanel();
        if (!on) power.post(new Runnable() { // from a tile that can't be chosen now, to the switch
            @Override public void run() {
                View at = getCurrentFocus();
                if (at == null || !at.isFocusable()) power.requestFocus();
            }
        });
    }

    private TextView button(String text) {
        TextView v = label(text, 15, TEXT);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(16), 0, dp(16), 0);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, box(TEXT, 9));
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
        if (tiles) {
            row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(choice.mark);
        } else { // the check mark and any colors come right after the name
            row.addView(title, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
            beside.leftMargin = dp(10);
            beside.rightMargin = dp(10);
            row.addView(choice.mark, beside);
            row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        }
        section.choices.addView(row, new LinearLayout.LayoutParams(tiles ? -1 : dp(ROW_WIDTH), dp(ROW_DP)));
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
                if (choice.text()) ownFont(); else if ((in == themes && !choice.shared()) || in == animations) own();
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
        String back = panelOpen() ? "Back to close" : tiles ? "" : "Left to go back";
        (panelOpen() ? panelHint : hint).setText(what.isEmpty() ? back : back.isEmpty() ? what : what + "  \u00B7  " + back);
    }

    /** An input gets its own look once one is chosen for it. */
    private void own() {
        if (edited == null) return;
        Look.give(this, edited);
        look = Look.of(this, edited);
        fontLook = Look.font(this, edited);
    }

    private void ownFont() {
        if (edited == null) return;
        Look.giveFont(this, edited);
        fontLook = Look.font(this, edited);
    }

    private void ownIcon() {
        if (edited == null) return;
        Look.giveIcon(this, edited);
        iconLook = Look.icon(this, edited);
    }

    private void save() {
        theme.save(look);
        Theme.saveLightByDay(look, lightByDay);
        PillHost.saveLarger(this, larger);
        VolumeNumberService.saveAlways(this, always);
        warning.save(this, warns);
        Snap.saveLoud(this, loudPicture);
        for (Theme t : Theme.values()) {
            tints[t.ordinal()].save(look, t);
            NumberFont.save(fontLook, t, fonts[t.ordinal()]);
        }
        NumberFont.saveMatches(fontLook, textMatches);
        numberTint.saveText(fontLook);
        water.save(look);
        numberSize.save(fontLook);
        style.save(this);
        icon.save(iconLook);
        format.save(this);
        FormatStyle.saveLabelsStereo(this, stereo);
        allowed.saveAllowed(this);
        GlowView.saveEnabled(this, glow);
        glowTint.saveGlow(this);
        move.save(this);
        beside.save(this);
        resize.save(this);
        PillView.saveNumberGrows(this, growNumber);
        PillView.saveRolls(this, rollNumber);
        PillView.saveFlips(this, flipNumber);
        PillView.saveSparkles(this, sparkle);
        RippleView.saveEnabled(this, ripple);
        PillHost.saveSlides(this, slide);
        rotation.save(look);
        if (rotation == Rotation.SINGLE) pour.save(look); // otherwise it's only having its turn
        muteStyle.save(this);
        crossed.save(this);
        muteTint.saveMute(this);
        MuteStyle.saveWordOnly(this, muteWordOnly);
        Spot.saveStay(this, stay);
    }

    private Tint.Dots addDots(LinearLayout row, Enum<?>[] all) {
        Tint.Dots v = new Tint.Dots(this, all);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(v.widthDp()), dp(16));
        p.rightMargin = dp(8);
        row.addView(v, tiles ? 2 : 3, p);
        return v;
    }

    /** Dots where a row's word would be: the last one's edge meets the right, like "Medium" above it. */
    private void flush(Tint.Dots dots) {
        ((LinearLayout.LayoutParams) dots.getLayoutParams()).rightMargin = -dp(3);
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
        for (java.util.Map.Entry<View, Row> b : buttons.entrySet()) b.getKey().setActivated(b.getValue().chosen());
        for (Switch s : switches) s.update();
        // Only what's chosen shows its colors.
        for (Theme t : Theme.values()) {
            themeDots[t.ordinal()].choose(tints[t.ordinal()]);
            themeDots[t.ordinal()].setVisibility(t == theme && !covered() ? View.VISIBLE : View.GONE); // so the rest sit in the middle of their tiles
        }
        themeDots[Theme.CONTRAST.ordinal()].choose(tints[theme.contrast() ? theme.ordinal() : Theme.CONTRAST.ordinal()]); // the one tile has both
        themeDots[Theme.CONTRAST.ordinal()].setVisibility(theme.contrast() && !covered() ? View.VISIBLE : View.GONE);
        if (contrastTitle != null) contrastTitle.setText(theme == Theme.CONTRAST_LIGHT ? Theme.CONTRAST_LIGHT.title : Theme.CONTRAST.title);
        muteDots.choose(muteTint);
        see(muteDots, muteStyle == MuteStyle.WORD);
        crossedDots.choose(crossed);
        see(crossedDots, muteStyle == MuteStyle.CROSSED);
        warningWedge.set(warning);
        see(warningWedge, warns);
        ((TextView) moveRow.getChildAt(1)).setText(move == Move.PRESS ? "Press the pill" : move == Move.RAISE ? "Raise the pill" : "Press or raise the pill"); // names the one that's on
        besideDots.choose(beside);
        see(besideDots, beside.bare());
        ((TextView) pillSizeRow.getChildAt(1)).setText(resize == Resize.SHRINK ? "Shrink the pill" : resize == Resize.GROW ? "Grow the pill" : "Grow or shrink the pill");
        glowDots.choose(glowTint);
        see(glowDots, glow);
        String whose = edited == null ? "" : " for " + nameOf(edited);
        themes.header.setText("Theme" + whose + (covered() ? " \u2013 OK turns off the animation" : ""));
        animations.header.setText("Animation" + whose);
        icons.header.setText("Icon" + whose);
        inputs.say(plugged.isEmpty() ? "Not available" : edited != null ? nameOf(edited) : "Same look for all");
        for (Inputs.Input i : plugged) if (edited == null && Look.any(this, i.id)) inputs.say("Different looks");
        for (Runnable v : values) v.run();
        for (int i = 0; i < Rotation.values().length; i++) animations.views.get(i).setActivated(rotation.ordinal() == i);
        for (LookPicture look : looks) look.cell.setActivated(look.chosen());

        boolean on = daily != null;
        boolean surprises = surprising != null;
        surprise.say(surprises ? "On" : "Off");
        for (View v : themes.views) v.setVisibility(on && v != largerRow ? View.GONE : View.VISIBLE); // the size is still a choice
        themeNote.setVisibility(on ? View.VISIBLE : View.GONE);
        animations.replace(on ? DAILY : null);
        themes.say(on ? "Chosen daily" : titled(theme, lightByDay && !tiles));
        themes.dot.set(tints[theme.ordinal()]);
        themes.dot.setVisibility(on || tiles ? View.GONE : View.VISIBLE);
        animations.say(on ? "Chosen daily" : rotation == Rotation.OFF ? "Off" : rotation == Rotation.SINGLE ? pour.title
                : rotation == Rotation.ORDER ? "In order" : "Shuffled");
        volumes.say(beside.bare() ? "Number only, " + beside.title.toLowerCase(java.util.Locale.ROOT) : style.title);
        int effects = (glow ? 1 : 0) + (move != Move.NONE ? 1 : 0) + (resize != Resize.NONE ? 1 : 0) + (growNumber && style.number ? 1 : 0)
                + (rollNumber && style.number ? 1 : 0) + (ripple ? 1 : 0) + (slide ? 1 : 0)
                + (flipNumber && style.number ? 1 : 0) + (sparkle && style.number ? 1 : 0);
        changes.say(effects == 0 ? "Nothing extra" : effects > 1 ? effects + " effects" : glow ? "Glow" : move == Move.RAISE ? "Raise"
                : move == Move.PRESS ? "Press" : resize == Resize.GROW ? "Grow" : resize == Resize.SHRINK ? "Shrink" : ripple ? "Ripple" : slide ? "Slide in" : growNumber ? "Grow the number" : "Roll the number");
        icons.say(icon == Icon.NONE ? "Hidden" : icon.title);
        mutes.say(muteStyle.title);
        labels.say(format == FormatStyle.HIDE ? "Hidden" : format.title);
        today.setText(surprises ? surprising.title() : kept ? "It's yours now" : "");
        today.setVisibility(surprises || kept ? View.VISIBLE : View.GONE);
        todayNote.setText(surprises ? "That's today's look. A new one arrives overnight."
                : kept ? "You can change it like any other look." : "A theme, a color and sometimes an animation. Your own look comes back when you turn it off.");
        anotherRow.setVisibility(surprises ? View.VISIBLE : View.GONE);
        keepRow.setVisibility(surprises ? View.VISIBLE : View.GONE);
        if (tiles) showFaces();
    }

    /** Shows the highlighted choice on the preview, and on the real pill if it's open. */
    private void show() {
        if (host == null) return;
        for (Theme t : Theme.values()) {
            themePictures[t.ordinal()].setTheme(t, tints[t.ordinal()]);
            themePictures[t.ordinal()].setNumberFont(fonts[t.ordinal()]);
            themePictures[t.ordinal()].setTextMatches(textMatches);
            themePictures[t.ordinal()].setTextTint(numberTint);
        }
        if (theme == Theme.CONTRAST_LIGHT) { // High contrast's tile shows whichever of the two is chosen
            themePictures[Theme.CONTRAST.ordinal()].setTheme(Theme.CONTRAST_LIGHT, tints[Theme.CONTRAST_LIGHT.ordinal()]);
            themePictures[Theme.CONTRAST.ordinal()].setNumberFont(fonts[Theme.CONTRAST_LIGHT.ordinal()]);
        }
        enable(fontRow, daily == null && !racing() && numbered());
        enable(sizeRow, numbered());
        mutePicture.setMuteStyle(MuteStyle.WORD, crossed, muteTint);
        mutePicture.setMuteWordOnly(muteWordOnly);
        crossedPicture.setLook(icon, Format.NONE, Modes.NONE);
        circle(crossedPicture);
        crossedPicture.setIconFrom(iconLook);
        crossedPicture.setSampleMatch(match());
        crossedPicture.setMuteStyle(MuteStyle.CROSSED, crossed, muteTint);
        for (PillView v : written) {
            v.setNumberFont(fontNow());
            v.setTextMatches(textMatches);
            v.setTextTint(numberTint);
            v.setSampleMatch(match());
        }
        crossedPicture.setNumberFont(fontNow());
        crossedPicture.setTextMatches(textMatches);
        crossedPicture.setTextTint(numberTint);
        glowPicture.setTint(glowTint);
        warningPicture.setWarnAt(warning.volume);
        warningPicture.set(Style.FILL_NUMBER, warning.volume, 100, false);
        if (icon.extra()) extra = icon;
        extraName.setText(extra.title);
        extraDots.choose(extra);
        extraPicture.setLook(extra, Format.NONE, Modes.NONE);
        circle(extraPicture);
        extraPicture.setSampleMatch(match());
        enable(colorIconRow, Icon.load(iconLook).matches());
        enable(circleRow, Icon.load(iconLook).round()); // what is saved, as going past "Hide" previews it
        for (Icon i : Icon.values()) {
            if (iconPictures[i.ordinal()] == null) continue;
            iconPictures[i.ordinal()].setSampleMatch(match());
            circle(iconPictures[i.ordinal()]);
            iconPictures[i.ordinal()].setIconFrom(iconLook);
        }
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
        enable(rollRow, Style.load(this).number);
        enable(flipRow, Style.load(this).number);
        enable(growRow, Style.load(this).number); // or there's nothing to grow
        enable(sparkleRow, Style.load(this).number);
        shownStyle = VolumeNumberService.on(this) ? style : Style.FILL; // off, it's the TV's own pill, which has no number
        draw(host);
        if (VolumeNumberService.host != null) draw(VolumeNumberService.host);
        scan();
    }

    private void draw(PillHost to) {
        boolean quiet = previewQuiet && Quiet.on(this);
        to.setDim(quiet);
        Theme now = daily != null ? daily.theme : previewTheme ? theme : Theme.now(this, theme, lightByDay);
        to.pill.setTheme(now, daily != null ? daily.tint : tints[now.ordinal()]);
        to.pill.setNumberFont(fonts[now.ordinal()]);
        to.pill.setTextMatches(textMatches);
        to.pill.setTextTint(numberTint);
        to.pill.setNumberScale(numberSize.scale);
        to.pill.setWarnAt(warns ? warning.volume : 0);
        boolean tv = always && !VolumeNumberService.isArcActive(getSystemService(AudioManager.class));
        boolean bare = beside.bare(); // the number on its own has none of the pill's effects
        to.setBeside(beside);
        to.setSize(larger && !bare, tv);
        Icon icon = tv ? this.icon.withoutSoundSystem(iconLook) : this.icon;
        to.pill.setIconFrom(iconLook);
        circle(to.pill);
        to.pill.setLook(icon, format.apply(previewStereo ? Format.STEREO : sample, stereo),
                allowed.and(new Modes(live.night || previewModes.night, live.speech || previewModes.speech)));
        to.pill.setLoudPicture(loudPicture);
        to.pill.setMuteStyle(muteStyle, crossed, muteTint);
        to.pill.setMuteWordOnly(muteWordOnly);
        to.setBreathing(to == host && previewMuted && MuteBadge.breathes(this) && !quiet);
        to.setMore(rollNumber && !quiet, ripple && !quiet && !bare, quiet);
        to.pill.setFlips(flipNumber && !quiet);
        to.pill.setSparkles(sparkle && !quiet);
        boolean still = quiet || bare;
        to.pill.setWater(water);
        to.setEffects(glow && !still, glowTint, still ? Move.NONE : move, still ? Resize.NONE : resize, growNumber,
                still ? Pour.NONE : daily != null ? daily.pour : pour);
        if (quiet && now.pale()) to.pill.setTheme(Theme.FILL, Tint.GRAY);
        if (to == host && !VolumeNumberService.on(this)) { // off: what the TV shows by itself
            to.setBeside(Beside.COVER);
            to.setSize(false, tv);
            to.pill.setTheme(Theme.FILL, Tint.GRAY);
            to.pill.setTextTint(Tint.GRAY);
            to.pill.setTextMatches(false);
            to.pill.setWarnAt(0);
            to.pill.setCircle(false);
            to.pill.setIconMatches(false);
            to.pill.setIconTint(Tint.GRAY);
            to.pill.setIconCut(false);
            to.pill.setLook(Icon.ORIGINAL, Format.NONE, Modes.NONE);
            to.pill.setMuteStyle(MuteStyle.CROSSED, MuteStyle.Crossed.ICON, Tint.GRAY);
            to.setMore(false, false, false);
            to.setEffects(false, glowTint, Move.NONE, Resize.NONE, false, Pour.NONE);
        }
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
