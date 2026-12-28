package local.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.widget.FrameLayout;

/** The rounded frame around every picture in the settings. Whatever the picture draws stays inside it. */
final class Tile extends FrameLayout {
    static final int ROUND_DP = 6;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path inside = new Path();
    private final float dp;

    Tile(Context context, View picture) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        addView(picture, new LayoutParams(-1, -1));
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float half = dp / 2, round = ROUND_DP * dp - half; // to the middle of the rim, which hides the edge
        inside.reset();
        inside.addRoundRect(half, half, w - half, h - half, round, round, Path.Direction.CW);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Theme.TILE);
        canvas.drawPath(inside, paint);
        canvas.save();
        canvas.clipPath(inside);
        super.dispatchDraw(canvas);
        canvas.restore();
        paint.setStyle(Paint.Style.STROKE); // so dark themes stand out from the background
        paint.setStrokeWidth(dp);
        paint.setColor(Theme.FILL.button);
        canvas.drawPath(inside, paint);
    }
}
