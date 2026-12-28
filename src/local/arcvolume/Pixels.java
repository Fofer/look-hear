package local.arcvolume;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** What the 8-bit looks have in common: blocky writing, and a pill with stepped ends. */
final class Pixels {
    private static final String[][] SIGNS = {
            {"###", "#.#", "#.#", "#.#", "###"}, {"#", "#", "#", "#", "#"}, {"###", "..#", "###", "#..", "###"},
            {"###", "..#", "###", "..#", "###"}, {"#.#", "#.#", "###", "..#", "..#"}, {"###", "#..", "###", "..#", "###"},
            {"###", "#..", "###", "#.#", "###"}, {"###", "..#", "..#", "..#", "..#"}, {"###", "#.#", "###", "#.#", "###"},
            {"###", "#.#", "###", "..#", "###"},
            {"#...#", "##.##", "#.#.#", "#...#", "#...#"}, {"#.#", "#.#", "#.#", "#.#", "###"}, {"###", ".#.", ".#.", ".#.", ".#."},
            {"###", "#..", "##.", "#..", "###"},
            {".#.", "#.#", "###", "#.#", "#.#"},
            {"##.", "#.#", "##.", "#.#", "##."},
            {"###", "#..", "#..", "#..", "###"},
            {"##.", "#.#", "#.#", "#.#", "##."},
            {"#.#", "#.#", "###", "#.#", "#.#"},
            {"#..", "#..", "#..", "#..", "###"},
            {"#..#", "##.#", "#.##", "#..#", "#..#"},
            {"###", "#.#", "#.#", "#.#", "###"},
            {"###", "#.#", "###", "#..", "#.."},
            {"##.", "#.#", "##.", "#.#", "#.#"},
            {"###", "#..", "###", "..#", "###"},
            {"#.#", "#.#", ".#.", "#.#", "#.#"},
            {"#.#", "#.#", "###", ".#.", ".#."},
            {"...", ".#.", "###", ".#.", "..."},
            {".", ".", ".", ".", "#"},
            {".", "#", ".", "#", "."},
            {".", ".", ".", ".", "."},
            {"###", "#..", "##.", "#..", "#.."},
            {"###", "#..", "#.#", "#.#", "###"},
            {"###", ".#.", ".#.", ".#.", "###"},
            {"..#", "..#", "..#", "#.#", "###"},
            {"#.#", "#.#", "##.", "#.#", "#.#"},
            {"###", "#.#", "#.#", "###", "..#"},
            {"#.#", "#.#", "#.#", "#.#", ".#."},
            {"#...#", "#...#", "#.#.#", "##.##", "#...#"},
            {"###", "..#", ".#.", "#..", "###"},
            {"..", "..", "##", "..", ".."},
            {"#", "#", ".", ".", "."},
            {"#", "#", "#", ".", "#"},
            {"###", "..#", ".##", "...", ".#."},
            {".#..", "#.#.", ".##.", "#.#.", ".#.#"}};
    private static final String ORDER = "0123456789MUTEABCDHLNOPRSXY+.: FGIJKQVWZ-'!?&";
    static final int ROWS = 5;
    private static final int RED = 0xFFC62828;

    private Pixels() { }

    /** Whether it can write this: a volume, Mute, or the name of a sound format. */
    static boolean knows(String s) {
        for (char c : s.toUpperCase().toCharArray()) if (ORDER.indexOf(c) < 0) return false;
        return !s.isEmpty();
    }

    private static int across(String s) {
        int across = -1;
        for (char c : s.toCharArray()) across += SIGNS[ORDER.indexOf(c)][0].length() + 1;
        return across;
    }

    /** Writes it around this point, no taller or wider than this, and returns how wide it is. */
    static float write(Canvas c, String s, float x, float y, float tall, float wide, Paint p) {
        s = s.toUpperCase();
        int across = across(s);
        float size = Math.max(1, (float) Math.floor(Math.min(tall / ROWS, wide / across) + 0.01f)); // whole pixels stay sharp
        float left = Math.round(x - across * size / 2), top = Math.round(y - ROWS * size / 2);
        p.setAntiAlias(false); // or there are seams
        Path all = new Path(); // so that any shadow is behind all of it
        for (char sign : s.toCharArray()) {
            String[] rows = SIGNS[ORDER.indexOf(sign)];
            for (int j = 0; j < rows.length; j++) {
                for (int i = 0; i < rows[j].length(); i++) {
                    if (rows[j].charAt(i) == '#') all.addRect(left + i * size, top + j * size, left + (i + 1) * size, top + (j + 1) * size, Path.Direction.CW);
                }
            }
            left += (rows[0].length() + 1) * size;
        }
        c.drawPath(all, p);
        p.setAntiAlias(true);
        return across * size;
    }

    private static final int SIGN = 18; // cells across

    /** A round road sign that forbids sound, around this point and this wide. Only its edge is blocky, so the speaker is clear. */
    static void noSound(Canvas c, float x, float y, float wide, Paint p) {
        float cell = Math.round(wide / SIGN), left = Math.round(x - SIGN * cell / 2), top = Math.round(y - SIGN * cell / 2);
        p.setAntiAlias(false);
        for (int in = 0; in <= 2; in += 2) {
            p.setColor(in == 0 ? RED : 0xFFFFFFFF);
            float r = SIGN / 2f - in;
            for (int j = in; j < SIGN - in; j++) {
                float up = j + 0.5f - SIGN / 2f, half = Math.round(Math.sqrt(r * r - up * up));
                c.drawRect(left + (SIGN / 2f - half) * cell, top + j * cell, left + (SIGN / 2f + half) * cell, top + (j + 1) * cell, p);
            }
        }
        p.setAntiAlias(true);
        x = left + SIGN * cell / 2;
        y = top + SIGN * cell / 2;
        float u = (SIGN - 4) * cell / 24;
        Path speaker = new Path();
        speaker.moveTo(x - 9 * u, y - 3.2f * u);
        speaker.lineTo(x - 5 * u, y - 3.2f * u);
        speaker.lineTo(x + 0.2f * u, y - 8 * u);
        speaker.lineTo(x + 0.2f * u, y + 8 * u);
        speaker.lineTo(x - 5 * u, y + 3.2f * u);
        speaker.lineTo(x - 9 * u, y + 3.2f * u);
        speaker.close();
        p.setColor(0xFF14161F);
        c.drawPath(speaker, p);
        Paint.Cap cap = p.getStrokeCap();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStrokeWidth(2.1f * u);
        for (float r = 3.6f; r < 8; r += 4) c.drawArc(x + (0.6f - r) * u, y - r * u, x + (0.6f + r) * u, y + r * u, -48, 96, false, p);
        p.setColor(RED);
        p.setStrokeWidth(1.9f * cell);
        float r = (SIGN / 2f - 1) * cell * 0.7071f;
        c.drawLine(x - r, y - r, x + r, y + r, p);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(cap);
    }

    static void cells(Canvas c, String[] rows, float x, float y, float size, Paint p) {
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                if (rows[j].charAt(i) == '#') c.drawRect(x + i * size, y + j * size, x + (i + 1) * size, y + (j + 1) * size, p);
            }
        }
    }

    /** A pill this far in from the edges, made of cells this big. It reaches just past a round one, so it hides that. */
    static void pill(Path to, float w, float h, float in, float cell) {
        float r = w / 2 - in;
        int steps = (int) Math.ceil(r / cell - 0.01f);
        float[] cut = new float[steps];
        for (int i = 0; i < steps; i++) {
            float up = Math.max(0, r - (i + 1) * cell);
            cut[i] = in + r - Math.min(r, cell * (float) Math.ceil(Math.sqrt(r * r - up * up) / cell - 0.01f));
        }
        trace(to, w, h, in, cell, cut);
    }

    /** A box with only its corners cut, this many rows deep. The last of them is as wide as it gets. */
    static void box(Path to, float w, float h, float in, float cell, int corner) {
        float[] cut = new float[corner];
        for (int i = 0; i < corner; i++) cut[i] = in + (corner - 1 - i) * cell;
        trace(to, w, h, in, cell, cut);
    }

    /** Down the left side and up the right one, with where each row starts. */
    private static void trace(Path to, float w, float h, float in, float cell, float[] cut) {
        int n = cut.length;
        to.rewind();
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 2 * n; i++) {
                int row = i < n ? i : 2 * n - 1 - i;
                float from = i < n ? in + i * cell : h - in - (2 * n - i) * cell, till = from + cell;
                if (i == n - 1) till = h - in - n * cell; // the straight part
                if (side == 1) {
                    from = h - from;
                    till = h - till;
                }
                float x = side == 0 ? cut[row] : w - cut[row];
                if (side == 0 && i == 0) to.moveTo(x, from);
                else to.lineTo(x, from);
                to.lineTo(x, till);
            }
        }
        to.close();
    }
}
