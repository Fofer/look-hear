package local.arcvolume;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The Sonos's address, for homes where it can't be found by itself, such as when the TV and the Sonos are on different
 * parts of the network. It's all in the upper half, as the keyboard covers the rest.
 */
public class AddressActivity extends Activity {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124;

    private EditText typed;
    private TextView tip;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(DARK);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(label("Sonos address", 24, TEXT));

        TextView find = label("Find it by itself", 17, TEXT);
        button(find);
        find.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Sonos.saveManual(AddressActivity.this, null);
                finish();
            }
        });
        left.addView(find, row(18));

        typed = new EditText(this);
        typed.setTextSize(17);
        button(typed);
        typed.setHint("Type its IP address");
        typed.setHintTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {0xFF5F6368, DIM}));
        typed.setSingleLine();
        typed.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        typed.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        typed.setShowSoftInputOnFocus(false); // or it would come up on the way past
        String manual = Sonos.manual(this);
        typed.setText(manual != null ? manual : "");
        typed.setSelection(typed.length());
        typed.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { keys(); }
        });
        typed.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                if (action != EditorInfo.IME_ACTION_DONE) { // OK on the remote
                    if (e != null && e.getAction() == KeyEvent.ACTION_DOWN) keys();
                    return true;
                }
                keep();
                return true;
            }
        });
        left.addView(typed, row(8));

        String found = new Sonos(this).saved();
        tip = label((found != null && manual == null ? "Found by itself: " + found + ". " : "")
                + "The Sonos app shows its address under Settings, System, About My System. It's numbers such as 192.168.1.40.", 14, DIM);
        tip.setLineSpacing(0, 1.15f);
        tip.setPadding(0, dp(14), 0, 0);
        left.addView(tip);
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(dp(520), -2);
        at.setMargins(dp(48), dp(40), 0, 0);
        screen.addView(left, at);
        setContentView(screen);
        (manual != null ? typed : find).requestFocus();
    }

    private void keys() {
        InputMethodManager keys = getSystemService(InputMethodManager.class);
        if (keys != null) keys.showSoftInput(typed, 0);
    }

    /** Only an address on the home network is kept. */
    private void keep() {
        String address = typed.getText().toString().trim();
        if (!Sonos.homeAddress(address)) {
            tip.setText("That isn't an address on a home network. It's four numbers with dots between them, such as 192.168.1.40.");
            return;
        }
        Sonos.saveManual(this, address);
        finish();
    }

    private LinearLayout.LayoutParams row(int above) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(42));
        p.topMargin = dp(above);
        return p;
    }

    private void button(TextView v) {
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(16), 0, dp(16), 0);
        StateListDrawable back = new StateListDrawable();
        back.addState(new int[] {android.R.attr.state_focused}, box(TEXT));
        back.addState(new int[] {}, box(0xFF3C4043));
        v.setBackground(back);
        v.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {DARK, TEXT}));
        v.setFocusable(true);
        v.setDefaultFocusHighlightEnabled(false);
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
