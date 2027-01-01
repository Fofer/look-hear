package local.arcvolume;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Five places to keep a look, such as one for each HDMI input, and go back to it later. */
public class SavedActivity extends Activity {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124, TILE = 0xFF2A2B2E;

    private LinearLayout slots;
    private TextView said;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(DARK);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(48), dp(24), dp(48), dp(16));
        page.addView(label("Saved looks", 24, TEXT));
        TextView about = label("Keep up to five looks on this TV, and go back to any of them.", 14, DIM);
        about.setLineSpacing(0, 1.15f);
        about.setPadding(0, dp(4), 0, dp(12));
        page.addView(about);
        slots = new LinearLayout(this);
        slots.setBaselineAligned(false);
        page.addView(slots, new LinearLayout.LayoutParams(-1, -2));
        said = label("", 14, 0xFF81C995);
        said.setPadding(0, dp(10), 0, 0);
        page.addView(said);
        screen.addView(page, new FrameLayout.LayoutParams(-1, -1));
        setContentView(screen);
        fill(0);
    }

    /** Draws the five, with focus on this one's first button. */
    private void fill(int focus) {
        slots.removeAllViews();
        View first = null;
        for (int i = 0; i < Backup.SLOTS; i++) {
            final int slot = i;
            final String look = Backup.saved(this, i);
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(dp(6), dp(8), dp(6), dp(8));
            card.setBackground(box(TILE));
            card.addView(label("Look " + (i + 1), 16, TEXT));
            android.graphics.Bitmap shot = look == null ? null : LookShot.of(this, i);
            if (shot != null) { // the whole pill, a little smaller than it really is, and its animation beside it
                LinearLayout pictures = new LinearLayout(this);
                pictures.setGravity(Gravity.BOTTOM);
                android.widget.ImageView pill = new android.widget.ImageView(this);
                pill.setImageBitmap(shot);
                pill.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                pictures.addView(pill, new LinearLayout.LayoutParams(dp(PillView.WIDTH_DP * 3 / 4), dp(PillView.HEIGHT_DP * 3 / 4)));
                android.graphics.Bitmap moving = LookShot.pourOf(this, i);
                if (moving != null) {
                    android.widget.ImageView pour = new android.widget.ImageView(this);
                    pour.setImageBitmap(moving);
                    pour.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                    LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(dp(PourPicture.WIDTH_DP * 3 / 2), dp(PourPicture.HEIGHT_DP * 3 / 2));
                    beside.leftMargin = dp(8);
                    pictures.addView(pour, beside);
                }
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, -2);
                at.topMargin = dp(6);
                card.addView(pictures, at);
            } else {
                TextView what = label(look == null ? "Empty" : "Save it again for a picture", 13, DIM);
                what.setGravity(Gravity.CENTER);
                card.addView(what, new LinearLayout.LayoutParams(-1, dp(PillView.HEIGHT_DP * 3 / 4) + dp(6)));
            }
            if (look != null) {
                String words = Backup.words(this, i);
                TextView what = label(words != null ? words : Backup.describe(look), 11, DIM);
                what.setGravity(Gravity.CENTER);
                what.setMaxLines(5);
                what.setPadding(0, dp(4), 0, 0);
                card.addView(what);
            }
            column.addView(card, new LinearLayout.LayoutParams(-1, dp(236)));
            TextView use = null;
            if (look != null) {
                use = button("Use this look", new Runnable() {
                    @Override public void run() {
                        if (Backup.load(SavedActivity.this, look, true)) {
                            said.setText("Look " + (slot + 1) + " is in use.");
                            finish();
                        } else {
                            said.setText("Look " + (slot + 1) + " couldn't be read.");
                        }
                    }
                });
                column.addView(use, row(6));
            }
            TextView save = button(look == null ? "Save this look here" : "Save over it", new Runnable() {
                @Override public void run() {
                    Backup.save(SavedActivity.this, slot);
                    said.setText("Saved as Look " + (slot + 1) + ".");
                    fill(slot);
                }
            });
            column.addView(save, row(6));
            if (look != null) {
                column.addView(button("Copy to another TV", new Runnable() {
                    @Override public void run() {
                        startActivity(new android.content.Intent(SavedActivity.this, PhoneActivity.class)
                                .putExtra(PhoneActivity.FIRST, "settings").putExtra(PhoneActivity.SLOT, slot));
                    }
                }), row(6));
                column.addView(button("Clear", new Runnable() {
                    @Override public void run() {
                        Backup.clear(SavedActivity.this, slot);
                        said.setText("Look " + (slot + 1) + " is cleared.");
                        fill(slot);
                    }
                }), row(6));
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) p.leftMargin = dp(12);
            slots.addView(column, p);
            if (i == focus) first = use != null ? use : save;
        }
        if (first != null) first.requestFocus();
    }

    private TextView button(String text, final Runnable click) {
        TextView v = label(text, 13, TEXT);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(6), 0, dp(6), 0);
        StateListDrawable back = new StateListDrawable();
        back.addState(new int[] {android.R.attr.state_focused}, box(TEXT));
        back.addState(new int[] {}, box(0xFF3C4043));
        v.setBackground(back);
        v.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {DARK, TEXT}));
        v.setFocusable(true);
        v.setDefaultFocusHighlightEnabled(false);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { click.run(); }
        });
        return v;
    }

    private LinearLayout.LayoutParams row(int above) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(32));
        p.topMargin = dp(above);
        return p;
    }

    private GradientDrawable box(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(9));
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
