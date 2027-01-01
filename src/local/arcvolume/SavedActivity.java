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
        page.setPadding(dp(48), dp(36), dp(48), dp(28));
        page.addView(label("Saved looks", 24, TEXT));
        TextView about = label("Keep up to five looks on this TV, and go back to any of them. Each has everything but the sound "
                + "system and where the pill was moved to.", 14, DIM);
        about.setLineSpacing(0, 1.15f);
        about.setPadding(0, dp(8), 0, dp(18));
        page.addView(about);
        slots = new LinearLayout(this);
        slots.setBaselineAligned(false);
        page.addView(slots, new LinearLayout.LayoutParams(-1, -2));
        said = label("", 14, 0xFF81C995);
        said.setPadding(0, dp(18), 0, 0);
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
            card.setGravity(Gravity.CENTER);
            card.setPadding(dp(8), dp(8), dp(8), dp(8));
            card.setBackground(box(TILE));
            card.addView(label("Look " + (i + 1), 17, TEXT));
            TextView what = label(look == null ? "Empty" : Backup.describe(look), 13, DIM);
            what.setGravity(Gravity.CENTER);
            what.setMaxLines(2);
            card.addView(what);
            if (look != null) {
                java.util.Date at = new java.util.Date(Backup.savedAt(this, i));
                card.addView(label(DateFormat.getMediumDateFormat(this).format(at), 12, DIM));
            }
            column.addView(card, new LinearLayout.LayoutParams(-1, dp(104)));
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
                column.addView(use, row(8));
            }
            TextView save = button(look == null ? "Save this look here" : "Save over it", new Runnable() {
                @Override public void run() {
                    Backup.save(SavedActivity.this, slot);
                    said.setText("Saved as Look " + (slot + 1) + ".");
                    fill(slot);
                }
            });
            column.addView(save, row(8));
            if (look != null) {
                column.addView(button("Clear", new Runnable() {
                    @Override public void run() {
                        Backup.clear(SavedActivity.this, slot);
                        said.setText("Look " + (slot + 1) + " is cleared.");
                        fill(slot);
                    }
                }), row(8));
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) p.leftMargin = dp(12);
            slots.addView(column, p);
            if (i == focus) first = use != null ? use : save;
        }
        if (first != null) first.requestFocus();
    }

    private TextView button(String text, final Runnable click) {
        TextView v = label(text, 14, TEXT);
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
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(40));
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
