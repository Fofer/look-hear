package local.arcvolume;

import android.graphics.Path;
import android.graphics.RectF;
import java.util.EnumMap;
import java.util.Map;

/** Icons in the style of the original speaker, in dp around their middle. Their holes are real, for what's behind to show through. */
final class Shapes {
    private static final Map<Icon, Path> made = new EnumMap<>(Icon.class);

    /** Null for icons that are drawn another way. */
    static synchronized Path of(Icon icon) {
        Path p = made.get(icon);
        if (p == null && (p = make(icon)) != null) made.put(icon, p);
        return p;
    }

    private static Path make(Icon icon) {
        Path p = new Path();
        switch (icon) {
            case PAIR:
                for (float x = -6.6f; x < 7; x += 13.2f) {
                    p.op(box(x - 5.4f, -9, x + 5.4f, 9, 1.7f), Path.Op.UNION);
                    p.op(circle(x, -4.8f, 1.25f), Path.Op.DIFFERENCE);
                    cone(p, x, 2.6f, 3.2f);
                }
                return p;
            case TV:
                p.op(box(-13, -10, 13, 4.5f, 2), Path.Op.UNION);
                p.op(box(-11.2f, -8.2f, 11.2f, 2.7f, 0.8f), Path.Op.DIFFERENCE);
                p.op(box(-9, 6.6f, 9, 10, 1.7f), Path.Op.UNION);
                for (int i = -2; i <= 2; i++) p.op(circle(2.6f * i, 8.3f, 0.5f), Path.Op.DIFFERENCE);
                return p;
            case SUB:
                p.op(box(-14.5f, 3.5f, 2.5f, 8, 2.2f), Path.Op.UNION);
                for (int i = -2; i <= 2; i++) p.op(circle(-6 + 2.7f * i, 5.75f, 0.5f), Path.Op.DIFFERENCE);
                p.op(box(4.5f, -7, 14.5f, 8, 1.8f), Path.Op.UNION);
                cone(p, 9.5f, 0.5f, 3.7f);
                return p;
            case HEADPHONES:
                p.op(circle(0, -0.5f, 10), Path.Op.UNION);
                p.op(circle(0, -0.5f, 8), Path.Op.DIFFERENCE);
                p.op(box(-11, -0.5f, 11, 12, 0), Path.Op.DIFFERENCE);
                for (int side = -1; side <= 1; side += 2) {
                    p.op(box(side * 9 - 1, -0.6f, side * 9 + 1, 4, 0), Path.Op.UNION);
                    p.op(box(side * 8.4f - 2.6f, 0, side * 8.4f + 2.6f, 10, 2.2f), Path.Op.UNION);
                }
                return p;
            case NOTES:
                Path beam = new Path();
                beam.moveTo(-4.3f, -7.8f);
                beam.lineTo(9.5f, -10.4f);
                beam.lineTo(9.5f, -5.6f);
                beam.lineTo(-4.3f, -3);
                beam.close();
                p.op(beam, Path.Op.UNION);
                p.op(box(-4.3f, -6, -2.3f, 7, 0), Path.Op.UNION);
                p.op(box(7.5f, -8, 9.5f, 5, 0), Path.Op.UNION);
                p.op(oval(-9.5f, 4, -2.3f, 10), Path.Op.UNION);
                p.op(oval(2.3f, 2, 9.5f, 8), Path.Op.UNION);
                return p;
            case KNOB:
                p.op(circle(0, 1.5f, 7.2f), Path.Op.UNION);
                p.op(box(-0.85f, -4.5f, 0.85f, 0.3f, 0.85f), Path.Op.DIFFERENCE);
                for (int i = 0; i < 9; i++) {
                    double turn = Math.toRadians(-225 + i * 33.75);
                    p.op(circle(10.4f * (float) Math.cos(turn), 1.5f + 10.4f * (float) Math.sin(turn), 0.95f), Path.Op.UNION);
                }
                return p;
            default:
                return null;
        }
    }

    private static void cone(Path p, float x, float y, float r) {
        p.op(circle(x, y, r), Path.Op.DIFFERENCE);
        p.op(circle(x, y, r - 1.3f), Path.Op.UNION);
    }

    private static Path box(float left, float top, float right, float bottom, float r) {
        Path p = new Path();
        p.addRoundRect(left, top, right, bottom, r, r, Path.Direction.CW);
        return p;
    }

    private static Path circle(float x, float y, float r) { return oval(x - r, y - r, x + r, y + r); }

    private static Path oval(float left, float top, float right, float bottom) {
        Path p = new Path();
        p.addOval(new RectF(left, top, right, bottom), Path.Direction.CW);
        return p;
    }

    private Shapes() { }
}
