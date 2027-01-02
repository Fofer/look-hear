package local.arcvolume;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * The sound system: which Sonos to listen to, and whether to show on any speakers. Usually it's found by itself: the
 * only Sonos with a TV plugged in, or the one whose volume matches the TV's. A streaming box can't match volumes, and a
 * Sonos on another part of the network can't be found, so here it can be chosen or typed.
 */
public class SoundActivity extends Activity {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124;
    private static final int ON = 0xFF33415A, ON_RING = 0xFF8AB4F8; // lit blue while chosen, the same as the tiles in Settings

    private LinearLayout list;
    private final java.util.Map<String, android.graphics.Bitmap> pictures = new java.util.concurrent.ConcurrentHashMap<>();
    private TextView searching, any, denon, why, limit, limitWhy;
    private volatile int limitNow = -1; // the Sonos's volume limit, or -1 until it says
    private String limitOf; // which Sonos it's for

    @Override protected void onResume() {
        super.onResume();
        Front.enter(); // the remote's OK is this screen's, and the pill stays out of the way
    }

    @Override protected void onPause() {
        Front.leave();
        super.onPause();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(DARK);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(label("Sound system", 24, TEXT));
        TextView about = label("Look Hear looks for your soundbar or receiver on the home network, for its sound format and real volume. "
                + "It works with Sonos, and others are being tested. With any other, the pill follows the TV's own volume. "
                + "If yours isn't found, Send TV report helps.", 14, DIM);
        about.setLineSpacing(0, 1.15f);
        about.setPadding(0, dp(8), 0, 0);
        list.addView(about);

        // Whether it shows at all comes first, as it decides which speakers below are worth choosing.
        any = choice(anyText(), new Runnable() {
            @Override public void run() {
                VolumeNumberService.saveAlways(SoundActivity.this, !VolumeNumberService.always(SoundActivity.this));
                recreate(); // the other speakers come or go
            }
        }, 16);
        any.requestFocus();
        choice("Find it by itself", new Runnable() {
            @Override public void run() {
                Sonos.saveManual(SoundActivity.this, null);
                finish();
            }
        }, 8).setActivated(Sonos.manual(this) == null);
        choice("Type a Sonos's address", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SoundActivity.this, AddressActivity.class));
                finish();
            }
        }, 8);
        searching = label("Looking on the network…", 14, DIM);
        searching.setPadding(dp(16), dp(10), 0, dp(2));
        list.addView(searching);
        denon = choice(denonText(), new Runnable() {
            @Override public void run() {
                DenonWatch.save(SoundActivity.this, !DenonWatch.on(SoundActivity.this));
                denon.setText(denonText());
            }
        }, 20);
        why = label("A Denon or Marantz takes one app at a time on this connection, so while it's on, another app "
                + "such as Home Assistant may not get in.", 13, DIM);
        why.setPadding(dp(16), dp(6), 0, 0);
        list.addView(why);
        boolean known = DenonWatch.on(this); // shown only once one is found, or if it's on already
        denon.setVisibility(known ? View.VISIBLE : View.GONE);
        why.setVisibility(known ? View.VISIBLE : View.GONE);
        limit = choice("", new Runnable() {
            @Override public void run() { nextLimit(); }
        }, 10);
        limitWhy = label("The loudest this Sonos goes, for everything it plays, kept in the Sonos itself. "
                + "The volume still counts to 100, over a smaller range.", 13, DIM);
        limitWhy.setPadding(dp(16), dp(6), 0, 0);
        list.addView(limitWhy);
        limit.setVisibility(View.GONE); // only once the Sonos says it has one
        limitWhy.setVisibility(View.GONE);
        list.setPadding(dp(48), dp(28), dp(48), dp(28));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this); // whatever is found, all of it can be reached
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list, new FrameLayout.LayoutParams(-1, -2)); // nothing else on this screen, so all the way across
        screen.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(screen);
        find();
    }

    private String denonText() {
        return "Denon or Marantz volume: " + (DenonWatch.on(this) ? "Listening" : "Off");
    }

    private static final int[] LIMITS = {100, 95, 90, 85, 80, 75, 70, 65, 60, 55, 50, 45, 40}; // none, then 5 at a time

    private void showLimit() {
        boolean known = limitNow > 0;
        limit.setVisibility(known ? View.VISIBLE : View.GONE);
        limitWhy.setVisibility(known ? View.VISIBLE : View.GONE);
        if (known) limit.setText("Volume limit: " + (limitNow >= 100 ? "None" : limitNow + "%"));
    }

    /** None, then 95% down to 40% in fives, then none again. It's set on the Sonos right away. */
    private void nextLimit() {
        if (limitNow <= 0 || limitOf == null) return;
        int i = 0;
        while (i < LIMITS.length && LIMITS[i] > limitNow) i++; // the one it's at, or the next below
        if (i < LIMITS.length && LIMITS[i] == limitNow) i++;
        final int next = LIMITS[i % LIMITS.length];
        final String address = limitOf;
        limit.setText("Volume limit: setting\u2026");
        new Thread("sonos-limit") {
            @Override public void run() {
                final boolean took = Sonos.setLimit(address, next);
                final int now = Sonos.limit(address);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (now > 0) limitNow = now;
                        showLimit();
                        if (!took) limit.setText(limit.getText() + " (the Sonos didn't take it)");
                    }
                });
            }
        }.start();
    }

    private String anyText() {
        return "Show on any speakers: " + (VolumeNumberService.always(this) ? "On" : "Off, only on a soundbar, receiver or amp");
    }

    /** The Sonos speakers with a TV plugged in, by room and model. */
    private void find() {
        new Thread("sonos-list") {
            @Override public void run() {
                final Sonos sonos = new Sonos(SoundActivity.this);
                boolean receiver = false;
                Denon denons = new Denon(SoundActivity.this);
                for (Nearby.Device d : Nearby.search()) receiver |= denons.makes(d);
                final boolean hasReceiver = receiver;
                final String bar = sonos.saved();
                final int hasLimit = bar == null ? -1 : Sonos.limit(bar);
                final List<String[]> found = new ArrayList<>();
                List<String> everyone = new ArrayList<>(sonos.search());
                if (!everyone.isEmpty()) { // the rooms as the Sonos app lists them, without surrounds and subs
                    List<String> rooms = Sonos.rooms(everyone.get(0));
                    if (!rooms.isEmpty()) everyone = rooms;
                }
                for (String address : everyone) {
                    String name = Sonos.name(address);
                    if (name == null) continue; // not answering
                    found.add(new String[] {address, name, sonos.input(address) > 0 ? "tv" : ""});
                    android.graphics.Bitmap picture = Sonos.picture(address);
                    if (picture != null) pictures.put(address, picture);
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (hasReceiver) {
                            denon.setVisibility(View.VISIBLE);
                            why.setVisibility(View.VISIBLE);
                        }
                        show(found, sonos.saved(), hasReceiver);
                        limitOf = bar;
                        limitNow = hasLimit;
                        showLimit();
                    }
                });
            }
        }.start();
    }

    private void show(List<String[]> found, String using, boolean receiver) {
        if (isFinishing()) return;
        int at = list.indexOfChild(searching);
        list.removeView(searching);
        if (found.isEmpty()) {
            String says = receiver ? "Found a Denon or Marantz receiver. Its volume can be followed below."
                    : Sonos.manual(this) != null ? "Using the Sonos at " + Sonos.manual(this) + "."
                    : "Nothing it knows was found, so the pill follows the TV's own volume. A Sonos on another part of the network can be typed in.";
            TextView none = label(says, 14, DIM);
            none.setLineSpacing(0, 1.15f);
            none.setPadding(dp(16), dp(10), 0, dp(2));
            list.addView(none, at);
            return;
        }
        List<String[]> withTv = new ArrayList<>(), others = new ArrayList<>();
        for (String[] s : found) (s[2].isEmpty() ? others : withTv).add(s);
        java.util.Comparator<String[]> order = new java.util.Comparator<String[]>() {
            @Override public int compare(String[] a, String[] b) {
                int first = Boolean.compare(!soundbar(a[1]), !soundbar(b[1])); // soundbars first, as they're most likely the TV's
                if (first == 0) first = room(a[1]).compareToIgnoreCase(room(b[1])); // then by room, as Sonos lists them differently each time
                return first != 0 ? first : a[0].compareTo(b[0]);
            }
        };
        java.util.Collections.sort(withTv, order);
        java.util.Collections.sort(others, order);
        if (!withTv.isEmpty()) at = tiles(withTv, others.isEmpty() ? "Sonos" : "Sonos with a TV", using, at);
        if (!VolumeNumberService.always(this)) others.clear(); // off, it only shows on a soundbar, receiver or amp, so those are all
        if (others.isEmpty()) return;
        if (withTv.isEmpty()) {
            tiles(others, "Sonos", using, at);
            return;
        }
        // The rest fold away, as they're only for sound sent straight to them, such as AirPlay from an Apple TV.
        final int from = at + 1, count = others.size();
        boolean inUse = false;
        for (String[] o : others) inUse |= o[0].equals(Sonos.manual(this));
        final TextView more = choice("", null, 10);
        list.removeView(more);
        list.addView(more, at++, row(10));
        final int end = tiles(others, "For sound sent straight to them, such as AirPlay from an Apple TV", using, at);
        final List<View> folded = new ArrayList<>();
        for (int i = from; i < end; i++) folded.add(list.getChildAt(i));
        final boolean[] open = {inUse};
        final Runnable show = new Runnable() {
            @Override public void run() {
                for (View v : folded) v.setVisibility(open[0] ? View.VISIBLE : View.GONE);
                more.setText((open[0] ? "Hide" : "Show") + " other Sonos speakers (" + count + ")");
            }
        };
        show.run();
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                open[0] = !open[0];
                show.run();
            }
        });
    }

    private static boolean soundbar(String name) { return name.matches(".*\\b(Arc|Beam|Ray|Playbar|Playbase)\\b.*"); }

    /** Sonos speakers side by side, under a heading. Returns where the next thing goes. */
    private int tiles(List<String[]> found, String title, String using, int at) {
        TextView heading = label(title, 14, DIM);
        heading.setPadding(dp(16), dp(12), 0, 0);
        list.addView(heading, at++);
        String manual = Sonos.manual(this);
        int perRow = Math.min(found.size(), 6); // one row across for most homes, all the same width
        LinearLayout across = null;
        for (final String[] s : found) {
            if (across == null || across.getChildCount() == perRow) {
                across = new LinearLayout(this);
                across.setBaselineAligned(false); // or a name on two lines pushes its tile down
                across.setOrientation(LinearLayout.HORIZONTAL);
                across.setWeightSum(Math.max(perRow, 4)); // two or three don't stretch out into long bars
                LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, -2);
                under.topMargin = dp(8);
                list.addView(across, at++, under);
            }
            boolean mine = s[0].equals(manual) || (manual == null && s[0].equals(using));
            TextView v = choice("", new Runnable() {
                @Override public void run() {
                    Sonos.saveManual(SoundActivity.this, s[0]);
                    finish();
                }
            }, 0);
            list.removeView(v);
            v.setText(tileName(s[1]));
            v.setActivated(mine);
            v.setGravity(Gravity.CENTER);
            v.setPadding(dp(6), dp(6), dp(6), dp(4));
            v.setMaxLines(2); // a long one wraps to a second line, and never runs off the tile
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            v.setLineSpacing(0, 0.95f);
            android.graphics.Bitmap picture = pictures.get(s[0]);
            if (picture != null) { // as the Sonos app shows it
                android.graphics.drawable.BitmapDrawable shot = new android.graphics.drawable.BitmapDrawable(getResources(), picture);
                android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[] {box(0xFFFFFFFF), shot}); // the pictures are dark, so on a light tile
                d.setLayerInset(1, dp(3), dp(3), dp(3), dp(3));
                d.setBounds(0, 0, dp(34), dp(34));
                v.setCompoundDrawables(null, d, null, null);
                v.setCompoundDrawablePadding(dp(4));
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(84), 1);
            if (across.getChildCount() > 0) p.leftMargin = dp(10);
            across.addView(v, p);
            centered(v);
        }
        return at;
    }

    private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile("^(?:Sonos )?(.+) \\((.+)\\)$");

    /** "Kitchen" of "Sonos Amp (Kitchen)". */
    private static String room(String name) {
        java.util.regex.Matcher m = NAME.matcher(name);
        return m.matches() ? m.group(2) : name;
    }

    /** "Sonos Amp (Kitchen)" as "Kitchen (Amp)", the room first. */
    private static CharSequence tileName(String name) {
        java.util.regex.Matcher m = NAME.matcher(name);
        String top = m.matches() ? m.group(2) : name;
        android.text.SpannableString t = new android.text.SpannableString(m.matches() ? top + " (" + m.group(1) + ")" : top);
        t.setSpan(new android.text.style.AbsoluteSizeSpan(13, true), 0, t.length(), 0);
        if (m.matches()) t.setSpan(new android.text.style.ForegroundColorSpan(DIM), top.length(), t.length(), 0);
        return t;
    }

    /** The picture and the name together in the middle of the tile, not the picture up at the top. */
    private void centered(final TextView v) {
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (v.getLayout() == null) return;
                android.graphics.drawable.Drawable top = v.getCompoundDrawables()[1];
                int content = v.getLayout().getHeight() + (top == null ? 0 : top.getBounds().height() + v.getCompoundDrawablePadding());
                int space = Math.max(0, (v.getHeight() - content) / 2);
                if (v.getPaddingTop() == space) return;
                v.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
                v.setPadding(v.getPaddingLeft(), space, v.getPaddingRight(), 0);
            }
        });
    }

    private TextView choice(String text, final Runnable click, int above) {
        TextView v = label(text, 17, TEXT);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(16), 0, dp(16), 0);
        StateListDrawable back = new StateListDrawable();
        back.addState(new int[] {android.R.attr.state_focused, android.R.attr.state_activated}, ring(TEXT));
        back.addState(new int[] {android.R.attr.state_focused}, box(TEXT));
        back.addState(new int[] {android.R.attr.state_activated}, ring(ON));
        back.addState(new int[] {}, box(0xFF3C4043));
        v.setBackground(back);
        v.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {DARK, TEXT}));
        v.setFocusable(true);
        v.setDefaultFocusHighlightEnabled(false);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { click.run(); }
        });
        list.addView(v, row(above));
        return v;
    }

    private LinearLayout.LayoutParams row(int above) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(42));
        p.topMargin = dp(above);
        return p;
    }

    private GradientDrawable box(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(9));
        return d;
    }

    private GradientDrawable ring(int fill) {
        GradientDrawable d = box(fill);
        d.setStroke(dp(2), ON_RING);
        return d;
    }

    private TextView label(String text, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
