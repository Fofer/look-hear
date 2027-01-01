package local.arcvolume;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Says what this TV and its sound system told the app, and puts it in a QR code that opens a
 * filled-in GitHub form on a phone. The app itself sends nothing.
 */
public class ReportActivity extends Activity {
    private static final String FORM = "https://github.com/Fofer/look-hear/issues/new";
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124;
    private static final int REPORT_DP = 150, SUPPORT_DP = 104;
    private static final String EMAIL = "lookhear@fofer.com";
    private static final long SETTLE_MS = 1200; // so the code holds still while the volume changes

    private SoundSystem.Finder sounds;
    private SoundSystem.Sound sound; // null until it has been asked
    private LinearLayout table;
    private Code code, mail;
    private static final int TRIES = 6;
    private int tries;
    private final Runnable ask = new Runnable() {
        @Override public void run() { ask(); }
    };
    private final Runnable update = new Runnable() {
        @Override public void run() { show(); }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        sounds = new SoundSystem.Finder(this);
        LinearLayout root = new LinearLayout(this);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(dp(48), 0, dp(128), dp(56)); // the volume pill opens on the right, and the way back is at the bottom

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(label("Report your TV", 24, TEXT));
        TextView how = label("Tell us how Look Hear works on your TV. Change the volume a few times, then scan a code with your phone.", 14, DIM);
        how.setPadding(0, dp(4), 0, dp(12));
        left.addView(how);
        table = new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        left.addView(table);
        TextView privacy = label("Nothing is sent until you send it from your phone. It has only what's listed here and your last few volume changes.", 12, DIM);
        privacy.setPadding(0, dp(12), 0, 0);
        left.addView(privacy);
        root.addView(left, new LinearLayout.LayoutParams(0, -2, 1));

        // On the right: two ways to send it, then two ways to support the developer, each a code with its name.
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER_HORIZONTAL);
        right.addView(label("Send the report", 14, TEXT));
        code = new Code(this);
        mail = new Code(this);
        right.addView(pair(code, "With GitHub", mail, "By email, without GitHub", REPORT_DP));
        TextView thanks = label("Send thanks", 14, TEXT);
        thanks.setPadding(0, dp(16), 0, 0);
        right.addView(thanks);
        Code kofi = new Code(this), coffee = new Code(this);
        kofi.set(QrCode.of("https://ko-fi.com/fofer"));
        coffee.set(QrCode.of("https://buymeacoffee.com/fofer"));
        right.addView(pair(kofi, "ko-fi.com/fofer", coffee, "buymeacoffee.com/fofer", SUPPORT_DP));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = dp(36);
        root.addView(right, p);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(DARK);
        screen.addView(root, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout foot = new LinearLayout(this); // where the settings have their buttons
        foot.setGravity(Gravity.CENTER_VERTICAL);
        View back = back();
        foot.addView(back, new LinearLayout.LayoutParams(-2, -1));
        TextView note = label("Press OK, or Back on your remote, to return to the settings", 14, DIM);
        note.setPadding(dp(16), 0, 0, 0);
        foot.addView(note);
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-2, dp(38), Gravity.BOTTOM | Gravity.LEFT);
        bottom.setMargins(dp(35), 0, 0, dp(28));
        screen.addView(foot, bottom);
        setContentView(screen);
        show();
        back.requestFocus();
    }

    /** The way out, for anyone who doesn't think of the remote's own Back button. */
    private View back() {
        TextView v = label("\u2039  Back", 15, TEXT);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(18), 0, dp(20), 0);
        StateListDrawable look = new StateListDrawable();
        look.addState(new int[] {android.R.attr.state_focused}, box(TEXT));
        look.addState(new int[] {}, box(0xFF3C4043));
        v.setBackground(look);
        v.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {DARK, TEXT}));
        v.setFocusable(true);
        v.setDefaultFocusHighlightEnabled(false);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) { finish(); }
        });
        return v;
    }

    private GradientDrawable box(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(9));
        return d;
    }

    @Override protected void onResume() {
        super.onResume();
        VolumeLog.listener = new Runnable() {
            @Override public void run() {
                table.removeCallbacks(update);
                table.postDelayed(update, SETTLE_MS);
            }
        };
        show();
        tries = 0;
        if (SoundSystem.wanted(this)) ask.run();
    }

    private void ask() {
        sounds.read(Modes.NONE, new SoundSystem.Callback() {
            @Override public void onSound(final SoundSystem.Sound s) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        // Finding one that isn't known yet takes a few seconds.
                        boolean again = s.name == null && ++tries < TRIES;
                        if (again) table.postDelayed(ask, 1500);
                        else sound = s;
                        show();
                    }
                });
            }
        });
    }

    @Override protected void onPause() {
        VolumeLog.listener = null;
        table.removeCallbacks(update);
        table.removeCallbacks(ask);
        super.onPause();
    }

    @Override protected void onDestroy() {
        sounds.close();
        super.onDestroy();
    }

    private void show() {
        Map<String, String> facts = facts(this, sound);
        table.removeAllViews();
        for (Map.Entry<String, String> e : facts.entrySet()) {
            LinearLayout row = new LinearLayout(this);
            row.setPadding(0, dp(5), 0, dp(5));
            row.addView(label(e.getKey(), 14, DIM), new LinearLayout.LayoutParams(dp(140), -2));
            row.addView(label(e.getValue(), 14, TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            table.addView(row);
        }
        code.set(QrCode.of(link(facts, VolumeLog.text())));
        mail.set(QrCode.of(mail(facts, VolumeLog.text())));
    }

    static Map<String, String> facts(Context c, SoundSystem.Sound sound) {
        AudioManager audio = c.getSystemService(AudioManager.class);
        int output = VolumeNumberService.arcType(audio);
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        Map<String, String> out = new LinkedHashMap<>();
        out.put("TV", Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE);
        String none = SoundSystem.wanted(c) ? "Looking\u2026" : "Not checked";
        out.put("Sound system", sound == null ? none : sound.name == null ? "Not recognized" : model(sound.name));
        out.put("Connection", output == AudioDeviceInfo.TYPE_HDMI_ARC ? "HDMI ARC"
                : output == 0 ? "Not HDMI ARC or eARC" : "HDMI eARC");
        out.put("Volume from the TV", !VolumeNumberService.enabled(c) ? "Turn on Look Hear in Accessibility first"
                : VolumeLog.verdict(max));
        out.put("Pill position", Spot.moved(c) ? "Moved " + Spot.words(c) : "Not moved");
        String format = sound == null ? none : sound.format.toString();
        if (format.isEmpty()) format = "None found";
        if (sound != null && sound.raw != null && !sound.raw.isEmpty()) {
            format += " (" + sound.raw.substring(0, Math.min(60, sound.raw.length())) + ")"; // to see if it's been understood
        }
        out.put("Sound format", format);
        out.put("Look Hear", version(c));
        return out;
    }

    /** Leaves out the room's name, which is private: "Sonos Arc Ultra (Den)". */
    static String model(String name) {
        int room = name.indexOf(" (");
        return room < 0 ? name : name.substring(0, room);
    }

    static String link(Map<String, String> facts, String log) {
        return FORM + "?title=" + encode("TV report: " + facts.get("TV")) + "&body=" + encode(body(facts, log));
    }

    private static String body(Map<String, String> facts, String log) {
        StringBuilder body = new StringBuilder();
        body.append("TV model, from its settings or the label on the back:\n\n");
        body.append("Soundbar or receiver model:\n\n");
        body.append("What do you see when you change the volume?\n\n\n---\n");
        for (Map.Entry<String, String> e : facts.entrySet()) {
            body.append(e.getKey()).append(": ").append(e.getValue().replace("\u2026", "")).append('\n');
        }
        if (!log.isEmpty()) body.append("\nVolume log, with the seconds between:\n").append(log);
        return body.toString();
    }

    /** The same report as an email, for anyone without a GitHub account. */
    static String mail(Map<String, String> facts, String log) {
        return "mailto:" + EMAIL + "?subject=" + encode("TV report: " + facts.get("TV")).replace("+", "%20")
                + "&body=" + encode(body(facts, log)).replace("+", "%20");
    }

    /** Two codes side by side, each with what it's for beneath it. */
    private LinearLayout pair(Code a, String aSays, Code b, String bSays, int sizeDp) {
        LinearLayout both = new LinearLayout(this);
        both.setPadding(0, dp(8), 0, 0);
        both.addView(captioned(a, aSays, sizeDp));
        View gap = new View(this);
        both.addView(gap, new LinearLayout.LayoutParams(dp(18), 1));
        both.addView(captioned(b, bSays, sizeDp));
        return both;
    }

    private LinearLayout captioned(Code code, String says, int sizeDp) {
        LinearLayout one = new LinearLayout(this);
        one.setOrientation(LinearLayout.VERTICAL);
        one.setGravity(Gravity.CENTER_HORIZONTAL);
        one.addView(code, new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        TextView v = label(says, 12, DIM);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(0, dp(4), 0, 0);
        one.addView(v, new LinearLayout.LayoutParams(dp(Math.max(sizeDp, 150)), -2));
        return one;
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e); // every Android has it
        }
    }

    private static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private TextView label(String text, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    /** The code on white, with every square the same whole number of pixels, or phones have trouble with it. */
    static final class Code extends View {
        private static final int EDGE = 4; // squares of white around it, which the standard asks for
        private final Paint paint = new Paint();
        private QrCode code;

        Code(Context c) { super(c); }

        void set(QrCode code) {
            this.code = code;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (code == null) return;
            int all = code.size + 2 * EDGE, each = Math.max(1, Math.min(getWidth(), getHeight()) / all);
            int x = (getWidth() - each * all) / 2, y = (getHeight() - each * all) / 2;
            int side = Math.min(getWidth(), getHeight()), left = (getWidth() - side) / 2, top = (getHeight() - side) / 2;
            paint.setColor(0xFFFFFFFF);
            canvas.drawRect(left, top, left + side, top + side, paint); // the whole square, so codes side by side match
            paint.setColor(0xFF000000);
            x += EDGE * each;
            y += EDGE * each;
            for (int r = 0; r < code.size; r++) {
                for (int c = 0; c < code.size; c++) {
                    if (code.dark(r, c)) canvas.drawRect(x + c * each, y + r * each, x + (c + 1) * each, y + (r + 1) * each, paint);
                }
            }
        }
    }
}
