package local.arcvolume;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;

/** Shows a code that opens a page on a phone, to put an emoji or a picture on the pill. The page only works while this is open. */
public class PhoneActivity extends Activity implements PhoneServer.Listener {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124;
    private static final int CODE_DP = 220;
    private static final long AWAKE_MS = 15 * 60 * 1000L; // then the screen saver may come

    private final PillView[] pills = new PillView[Snap.values().length];
    private final TextView[] names = new TextView[pills.length];
    static final String SECRET = "secret", FIRST = "first", INPUT = "input", CALLED = "called", SLOT = "slot";
    private String input, called; // the input the icon is for, or null for all
    private String secret; // stays, so the phone's page still works after the TV has shown something else
    private PhoneServer server;
    private ReportActivity.Code code;
    private TextView address, news;
    private final Runnable rest = new Runnable() {
        @Override public void run() { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        secret = getIntent().getStringExtra(SECRET);
        if (secret == null) secret = PhoneServer.secret();
        input = getIntent().getStringExtra(INPUT);
        called = getIntent().getStringExtra(CALLED);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(DARK);

        boolean copying = "settings".equals(getIntent().getStringExtra(FIRST)); // the same page, at its part for copying the look
        LinearLayout left = column();
        int copied = getIntent().getIntExtra(SLOT, -1);
        left.addView(label(!copying ? "Your own emoji or picture" : copied >= 0 ? "Copy Look " + (copied + 1) + " to another TV" : "Copy the look to another TV", 24, TEXT));
        TextView how = label(copying
                ? "1.  Scan the code with your phone\u2019s camera. The phone has to be on your home Wi-Fi.\n\n"
                        + "2.  Tap \u201CSave to phone\u201D.\n\n3.  On the other TV, open this screen, scan its code, and tap \u201CLoad onto this TV\u201D."
                : "1.  Scan the code with your phone\u2019s camera. The phone has to be on your home Wi-Fi.\n\n"
                        + "2.  On the page that opens, tap an emoji, or use a picture.\n\n3.  Tap \u201CPut it on the TV\u201D.", 16, TEXT);
        how.setLineSpacing(0, 1.15f);
        how.setPadding(0, dp(14), 0, dp(14));
        left.addView(how);
        TextView tip = label("The pill is small. A cut-out PNG or a tight close-up works best, not a full portrait.", 14, DIM);
        tip.setLineSpacing(0, 1.15f);
        if (!copying) left.addView(tip);
        news = label("", 16, 0xFF81C995);
        news.setPadding(0, dp(16), 0, 0);
        left.addView(news);
        screen.addView(left, at(48, 60, 300, -2));

        code = new ReportActivity.Code(this);
        screen.addView(code, at(380, 78, CODE_DP, CODE_DP));
        address = label("", 14, DIM);
        address.setGravity(Gravity.CENTER_HORIZONTAL);
        screen.addView(address, at(365, 306, CODE_DP + 30, -2));

        View behind = new View(this); // or a dark pill wouldn't show
        behind.setBackground(box(0xFF46525C));
        screen.addView(behind, at(622, 78, 228, 246));
        String[] titles = {"Muted", input == null ? "Icon" : "Icon on " + called, "Loud"};
        for (int i = 0; i < pills.length; i++) {
            pills[i] = new PillView(this);
            screen.addView(pills[i], at(640 + i * 72, 102, PillView.WIDTH_DP, PillView.HEIGHT_DP));
            names[i] = label(titles[i], 14, DIM);
            names[i].setGravity(Gravity.CENTER_HORIZONTAL);
            screen.addView(names[i], at(630 + i * 72, 288, 68, -2));
            if (copying) pills[i].setVisibility(View.GONE);
            if (copying) names[i].setVisibility(View.GONE);
        }
        if (copying) { // what will be copied, instead of the pictures, which aren't
            behind.setVisibility(View.GONE);
            int slot = getIntent().getIntExtra(SLOT, -1);
            android.graphics.Bitmap shot = slot >= 0 ? LookShot.of(this, slot) : LookShot.now(this);
            if (shot != null) {
                android.widget.ImageView look = new android.widget.ImageView(this);
                look.setImageBitmap(shot);
                screen.addView(look, at(700, 78, PillView.WIDTH_DP, PillView.HEIGHT_DP));
                TextView named = label(slot >= 0 ? "Look " + (slot + 1) : "The look now", 14, DIM);
                named.setGravity(Gravity.CENTER_HORIZONTAL);
                screen.addView(named, at(664, 262, 120, -2));
            }
        }

        LinearLayout foot = new LinearLayout(this); // where the settings have their buttons
        foot.setGravity(Gravity.CENTER_VERTICAL);
        View back = back();
        foot.addView(back, new LinearLayout.LayoutParams(-2, -1));
        TextView note = label(copying ? "The page works while this is open." : "The page works while this is open. Your pictures stay on this TV.", 14, DIM);
        note.setPadding(dp(16), 0, 0, 0);
        foot.addView(note);
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-2, dp(38), Gravity.BOTTOM | Gravity.LEFT);
        bottom.setMargins(dp(35), 0, 0, dp(28));
        screen.addView(foot, bottom);
        setContentView(screen);
        show();
        back.requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        address.postDelayed(rest, AWAKE_MS);
        String where = null;
        try {
            server = new PhoneServer(this, secret, input, called, this);
            where = server.address();
            int slot = getIntent().getIntExtra(SLOT, -1);
            if (slot >= 0) server.send(Backup.saved(this, slot));
        } catch (IOException e) {
            Log.w("LookHearPhone", "can't start", e);
        }
        code.setVisibility(where == null ? View.INVISIBLE : View.VISIBLE);
        address.setText(where == null ? "Connect this TV to your home network, then open this again." : "Or type\n" + where);
        if (where != null) {
            String first = getIntent().getStringExtra(FIRST); // which one the phone's page starts with
            code.set(QrCode.of("http://" + where + (first == null ? "" : "#" + first.toLowerCase(java.util.Locale.ROOT))));
        }
    }

    @Override protected void onPause() {
        address.removeCallbacks(rest);
        rest.run();
        if (server != null) server.close();
        server = null;
        super.onPause();
    }

    /** The three pills, each with what's on it now, or an example. */
    private void show() {
        Context look = Look.of(this, input), icon = Look.icon(this, input);
        Theme theme = Theme.now(look, Theme.load(look), Theme.lightByDay(look));
        for (Snap s : Snap.values()) {
            PillView pill = pills[s.ordinal()];
            pill.setTheme(theme, Tint.load(look, theme));
            pill.setIconFrom(icon);
            pill.setMuteStyle(MuteStyle.PICTURE, MuteStyle.Crossed.NUMBER, Tint.GRAY);
            pill.setLoudPicture(true);
            pill.setWarnAt(s == Snap.LOUD ? LoudWarning.load(this).volume : 0);
            pill.setCircle(false);
            pill.setLook(Icon.PICTURE, Format.NONE, Modes.NONE);
            pill.set(Style.FILL_NUMBER, s == Snap.LOUD ? 86 : 38, 100, s == Snap.MUTED);
            pill.setAlpha(s.load(s == Snap.ICON ? icon : this) == null ? 0.45f : 1);
            names[s.ordinal()].setTextColor(s.used(s == Snap.ICON ? icon : this) ? TEXT : DIM);
        }
    }

    @Override public void settingsLoaded() {
        runOnUiThread(new Runnable() {
            @Override public void run() { news.setText("Settings from the other TV are loaded."); }
        });
    }

    @Override public void changed(final Snap snap, final boolean added) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                news.setText(names[snap.ordinal()].getText() + (added ? " is on the TV now." : " is back to normal."));
                show();
            }
        });
    }

    @Override public void locked() {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                code.setVisibility(View.INVISIBLE);
                address.setText("Something tried too many wrong addresses. Go back and open this again for a new code.");
            }
        });
    }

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

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private FrameLayout.LayoutParams at(int x, int y, int width, int height) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(width), height < 0 ? height : dp(height));
        p.setMargins(dp(x), dp(y), 0, 0);
        return p;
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
