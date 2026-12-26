package local.arcvolume;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Remote-friendly settings; the preview follows the highlighted row. */
public class SettingsActivity extends Activity {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124;

    private Theme theme;
    private Tint tint;
    private PillView tintPicture;
    private Tint.Dots dots;
    private Style style;
    private Icon icon;
    private FormatStyle format;
    private boolean stereo;
    private Modes allowed; // mode icons the user wants
    private Modes live = Modes.NONE; // modes on at the soundbar now
    private Modes previewModes = Modes.NONE; // while a mode row is highlighted
    private boolean previewStereo; // while a stereo row is highlighted
    private Format sample = Format.decode(59); // Atmos, unless the soundbar says otherwise
    private final List<Row> rows = new ArrayList<>();
    private boolean glow;
    private PillView preview;
    private PillHost host;
    private boolean grow;
    private TextView status;
    private TextView system;
    private SoundSystem.Finder sounds;

    /** One row. choose() previews it in memory; click() makes the change that gets saved. */
    private abstract class Row {
        TextView mark;
        abstract boolean chosen();
        abstract void choose();
        void click() { choose(); }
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
        main.addView(label("ARC Volume Number", 24, TEXT));
        status = label("Turned off. Switch on ARC Volume Number in the TV's Accessibility settings.",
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
        header(left, "Theme");
        for (final Theme t : Theme.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setTheme(t, tint);
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.set(Style.FILL_NUMBER, 50, 100, false);
            LinearLayout v = add(left, t.title, picture, new Row() {
                @Override boolean chosen() { return theme == t; }
                @Override void choose() { theme = t; }
                @Override void click() {
                    // With Color already chosen, OK moves on to the next color.
                    if (t == Theme.COLOR && theme == t) tint = tint.next();
                    theme = t;
                }
            });
            if (t == theme) focus = v;
            if (t == Theme.COLOR) {
                tintPicture = picture;
                dots = new Tint.Dots(this);
                LinearLayout.LayoutParams d = new LinearLayout.LayoutParams(dp(Tint.Dots.WIDTH_DP), dp(16));
                d.rightMargin = dp(8);
                v.addView(dots, 2, d);
            }
        }
        header(left, "When the volume changes");
        add(left, "Glow", new GlowView(this, true), new Row() {
            @Override boolean chosen() { return glow; }
            @Override void choose() { glow = true; }
            @Override void click() { glow = !glow; }
        });
        add(left, "Grow", PillHost.thumbnail(this), new Row() {
            @Override boolean chosen() { return grow; }
            @Override void choose() { grow = true; }
            @Override void click() { grow = !grow; }
        });
        header(middle, "Volume");
        for (final Style s : Style.values()) {
            PillView picture = PillView.volumeSlice(this);
            picture.setLook(Icon.NONE, Format.NONE, Modes.NONE);
            picture.set(s, 50, 100, false);
            add(middle, s.title, picture, new Row() {
                @Override boolean chosen() { return style == s; }
                @Override void choose() { style = s; }
            });
        }
        header(right, "Sound format");
        for (final FormatStyle f : FormatStyle.values()) {
            PillView picture = PillView.formatSlice(this);
            picture.setLook(Icon.NONE, f.apply(sample, true), Modes.NONE);
            add(right, f.title, picture, new Row() {
                @Override boolean chosen() { return format == f; }
                @Override void choose() { format = f; }
            });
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
        header(middle, "Icon");
        for (final Icon i : Icon.values()) {
            PillView picture = PillView.iconSlice(this);
            picture.setLook(i, Format.NONE, Modes.NONE);
            add(middle, i.title, picture, new Row() {
                @Override boolean chosen() { return icon == i; }
                @Override void choose() { icon = i; }
            });
        }

        header(right, "Plain stereo or mono");
        for (final boolean on : new boolean[] {true, false}) {
            PillView picture = PillView.formatSlice(this);
            picture.setLook(Icon.NONE, on ? Format.STEREO : Format.NONE, Modes.NONE);
            add(right, on ? "Label it" : "No label", picture, new Row() {
                @Override boolean chosen() { return stereo == on; }
                @Override void choose() { stereo = on; previewStereo = true; }
            });
        }

        host = new PillHost(this, true);
        preview = host.pill;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                dp(PillHost.WIDTH_DP), dp(PillHost.HEIGHT_DP));
        p.setMargins(dp(34 - GlowView.PAD_DP), 0, dp(12 - GlowView.PAD_DP), 0);
        root.setClipToPadding(false);
        root.addView(host, p);
        setContentView(root);
        mark();
        show();
        focus.requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        boolean on = false;
        for (AccessibilityServiceInfo i : getSystemService(AccessibilityManager.class)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            on |= getPackageName().equals(i.getResolveInfo().serviceInfo.packageName);
        }
        status.setVisibility(on ? View.GONE : View.VISIBLE);
        boolean ask = format != FormatStyle.HIDE || allowed.any(); // turned off means no network use
        system.setVisibility(ask ? View.VISIBLE : View.GONE);
        if (!ask) return;
        system.setText("Sound system: looking\u2026");
        sounds.read(allowed, new SoundSystem.Callback() {
            @Override public void onSound(final SoundSystem.Sound sound) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        system.setText("Sound system: " + (sound.name != null ? sound.name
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
        tint = Tint.load(this);
        style = Style.load(this);
        icon = Icon.load(this);
        format = FormatStyle.load(this);
        stereo = FormatStyle.labelsStereo(this);
        allowed = Modes.allowed(this);
        glow = GlowView.enabled(this);
        grow = PillHost.growEnabled(this);
    }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private void header(LinearLayout list, String text) {
        TextView v = label(text, 13, DIM);
        v.setPadding(0, dp(10), 0, dp(3));
        list.addView(v);
    }

    private LinearLayout add(LinearLayout list, String text, View picture, final Row choice) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(2), dp(10), dp(2));
        row.setFocusable(true);
        row.setClickable(true);
        GradientDrawable lit = new GradientDrawable();
        lit.setColor(TEXT);
        lit.setCornerRadius(dp(8));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, lit);
        row.setBackground(bg);
        row.setDefaultFocusHighlightEnabled(false);

        GradientDrawable corners = new GradientDrawable();
        corners.setColor(Theme.CLASSIC.pill);
        corners.setCornerRadius(dp(6));
        picture.setBackground(corners);
        picture.setClipToOutline(true);
        GradientDrawable rim = new GradientDrawable(); // so dark themes stand out from the background
        rim.setStroke(dp(1), Theme.CLASSIC.button);
        rim.setCornerRadius(dp(6));
        picture.setForeground(rim);
        row.addView(picture, new LinearLayout.LayoutParams(dp(PillView.WIDTH_DP), dp(32)));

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
                if (!focused) return;
                previewStereo = false;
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
                tint.save(SettingsActivity.this);
                style.save(SettingsActivity.this);
                icon.save(SettingsActivity.this);
                format.save(SettingsActivity.this);
                FormatStyle.saveLabelsStereo(SettingsActivity.this, stereo);
                allowed.saveAllowed(SettingsActivity.this);
                GlowView.saveEnabled(SettingsActivity.this, glow);
                PillHost.saveGrowEnabled(SettingsActivity.this, grow);
                mark();
                show();
            }
        });
        list.addView(row);
        return row;
    }

    private void mark() {
        for (Row r : rows) r.mark.setVisibility(r.chosen() ? View.VISIBLE : View.INVISIBLE);
    }

    private void show() {
        if (preview == null) return;
        AudioManager audio = getSystemService(AudioManager.class);
        preview.setTheme(theme, tint);
        tintPicture.setTheme(Theme.COLOR, tint);
        dots.choose(tint);
        preview.setLook(icon, format.apply(previewStereo ? Format.STEREO : sample, stereo),
                allowed.and(new Modes(live.night || previewModes.night, live.speech || previewModes.speech)));
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        preview.set(style, volume, max, false);
        host.setEffects(glow, grow);
        host.react(volume / (float) max, true);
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
}
