package local.arcvolume;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Two codes to scan, to send the developer thanks. */
public class ThanksActivity extends Activity {
    private static final int TEXT = 0xFFE8EAED, DIM = 0xFF9AA0A6, DARK = 0xFF202124, CODE_DP = 190;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(DARK);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.addView(label("Send thanks", 24, TEXT));
        TextView about = label("Look Hear is free, and made in spare time. If it's made your TV experience better,\n"
                + "you can send thanks by scanning either code with your phone.", 14, DIM);
        about.setLineSpacing(0, 1.15f);
        about.setPadding(0, dp(8), 0, dp(24));
        page.addView(about);
        LinearLayout both = new LinearLayout(this);
        both.addView(one("https://ko-fi.com/fofer", "Ko-fi", "ko-fi.com/fofer"));
        both.addView(new View(this), new LinearLayout.LayoutParams(dp(48), 1));
        both.addView(one("https://buymeacoffee.com/fofer", "Buy Me a Coffee", "buymeacoffee.com/fofer"));
        page.addView(both);
        TextView back = label("Thank you for trying it.", 15, TEXT);
        back.setPadding(0, dp(28), 0, 0);
        page.addView(back);
        screen.addView(page, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        setContentView(screen);
    }

    private LinearLayout one(String link, String name, String says) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        ReportActivity.Code code = new ReportActivity.Code(this);
        code.set(QrCode.of(link));
        v.addView(code, new LinearLayout.LayoutParams(dp(CODE_DP), dp(CODE_DP)));
        TextView title = label(name, 16, TEXT);
        title.setPadding(0, dp(10), 0, 0);
        v.addView(title);
        v.addView(label(says, 13, DIM));
        return v;
    }

    private TextView label(String text, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        return v;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
