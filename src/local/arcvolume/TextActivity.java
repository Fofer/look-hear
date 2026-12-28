package local.arcvolume;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Chooses the words in place of the icon: Sonos, or the user's own. It's all in the upper half, as the keyboard covers the rest. */
public class TextActivity extends Activity {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124;

    private Context icon; // where it's saved
    private PillView pill;
    private EditText own;
    private TextView sonos;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String input = getIntent().getStringExtra(PhoneActivity.INPUT), called = getIntent().getStringExtra(PhoneActivity.CALLED);
        icon = Look.icon(this, input);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(DARK);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(label(called == null ? "Text on the pill" : "Text on the pill for " + called, 24, TEXT));

        sonos = label("Sonos", 17, TEXT);
        button(sonos);
        sonos.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Icon.saveText(icon, null);
                done();
            }
        });
        left.addView(sonos, row(18));

        own = new EditText(this);
        own.setTextSize(17);
        button(own);
        own.setHint("Type your own");
        own.setHintTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {0xFF5F6368, DIM}));
        own.setSingleLine();
        own.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        own.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        own.setFilters(new InputFilter[] {new InputFilter.LengthFilter(Icon.MOST_TEXT)});
        own.setShowSoftInputOnFocus(false); // or it would come up on the way past
        own.setText(Icon.typed(icon));
        own.setSelection(own.length());
        own.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { type(); }
        });
        own.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                if (action != EditorInfo.IME_ACTION_DONE) { // OK on the remote
                    if (e != null && e.getAction() == KeyEvent.ACTION_DOWN) type();
                    return true;
                }
                keep();
                return true;
            }
        });
        own.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { show(); }
        });
        View.OnFocusChangeListener moved = new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean on) { show(); }
        };
        own.setOnFocusChangeListener(moved);
        sonos.setOnFocusChangeListener(moved);
        left.addView(own, row(8));

        TextView tip = label("OK to choose. Your own can be a name, a room or anything up to " + Icon.MOST_TEXT
                + " letters. It has the number\u2019s font.", 14, DIM);
        tip.setLineSpacing(0, 1.15f);
        tip.setPadding(0, dp(14), 0, 0);
        left.addView(tip);
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(dp(400), -2);
        at.setMargins(dp(48), dp(40), 0, 0);
        screen.addView(left, at);

        pill = new PillView(this);
        Context look = Look.of(this, input), font = Look.font(this, input);
        Theme theme = Theme.now(look, Theme.load(look), Theme.lightByDay(look));
        pill.setTheme(theme, Tint.load(look, theme));
        pill.setNumberFont(NumberFont.load(font, theme));
        pill.setTextMatches(NumberFont.matches(font));
        pill.setNumberScale(NumberSize.load(font).scale);
        pill.setIconFrom(icon);
        pill.setLook(Icon.SONOS_TEXT, Format.NONE, Modes.NONE);
        pill.set(Style.FILL_NUMBER, 38, 100, false);
        at = new FrameLayout.LayoutParams(dp(PillView.WIDTH_DP), dp(PillView.HEIGHT_DP));
        at.setMargins(dp(560), dp(44), 0, 0);
        screen.addView(pill, at);
        setContentView(screen);
        (Icon.ownText(icon) ? own : sonos).requestFocus();
        show();
    }

    /** The highlighted one, on the pill. */
    private void show() {
        if (pill == null) return;
        String typed = own.getText().toString().trim();
        pill.setSampleText(own.isFocused() && !typed.isEmpty() ? typed : "Sonos");
    }

    private void type() {
        InputMethodManager keys = getSystemService(InputMethodManager.class);
        if (keys != null) keys.showSoftInput(own, 0);
    }

    /** Nothing typed leaves it as it was. */
    private void keep() {
        String typed = own.getText().toString().trim();
        if (typed.isEmpty()) return;
        Icon.saveText(icon, typed);
        done();
    }

    private void done() {
        Icon.SONOS_TEXT.save(icon);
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
