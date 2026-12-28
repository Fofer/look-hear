package local.arcvolume;

import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Numbers drawn by hand, for the fonts a TV doesn't have. They can also write Mute, and the names of sound formats. */
final class Digits {
    private static final String ORDER = "0123456789MUTEABCDHLNOPRSXY+.: FGIJKQVWZ-'!?&";
    // Which bars are lit: a to f clockwise from the top, g in the middle and q and p its right and left half,
    // h and i down the center, j to m the diagonals, and v and w a whole side.
    private static final String[] BARS = {"abcdef", "bc", "abged", "abgcd", "fgbc", "afgcd", "afgedc", "abc", "abcdefg", "abcdfg",
            "bcefjk", "bcdef", "ahi", "adefg",
            "abcefg", "abcdhiq", "adef", "abcdhi", "vwg", "def", "bcefjm", "abcdef", "abefg", "abefgm", "afgcd", "jklm", "jki", "ghi", ".", ":", "",
            "aefg", "acdefq", "adhi", "bcde", "vpkm", "abcdefm", "efkl", "bcefml", "adkl", "g", "'", "!.", "abqi", "adepjkm"};
    private static final String[] DOTS = { // five across and seven down, or three across
            "01110 10001 10001 10001 10001 10001 01110", "010 110 010 010 010 010 111", "01110 10001 00001 00110 01000 10000 11111",
            "01110 10001 00001 00110 00001 10001 01110", "00010 00110 01010 10010 11111 00010 00010", "11111 10000 11110 00001 00001 10001 01110",
            "01110 10000 10000 11110 10001 10001 01110", "11111 00001 00010 00100 00100 01000 01000", "01110 10001 10001 01110 10001 10001 01110",
            "01110 10001 10001 01111 00001 00001 01110", "10001 11011 10101 10101 10001 10001 10001", "10001 10001 10001 10001 10001 10001 01110",
            "11111 00100 00100 00100 00100 00100 00100", "11111 10000 10000 11110 10000 10000 11111",
            "01110 10001 10001 11111 10001 10001 10001",
            "11110 10001 10001 11110 10001 10001 11110",
            "01110 10001 10000 10000 10000 10001 01110",
            "11110 10001 10001 10001 10001 10001 11110",
            "10001 10001 10001 11111 10001 10001 10001",
            "10000 10000 10000 10000 10000 10000 11111",
            "10001 11001 11001 10101 10011 10011 10001",
            "01110 10001 10001 10001 10001 10001 01110",
            "11110 10001 10001 11110 10000 10000 10000",
            "11110 10001 10001 11110 10100 10010 10001",
            "01111 10000 10000 01110 00001 00001 11110",
            "10001 10001 01010 00100 01010 10001 10001",
            "10001 10001 01010 00100 00100 00100 00100",
            "00000 00100 00100 11111 00100 00100 00000",
            "0 0 0 0 0 0 1",
            "0 0 1 0 1 0 0", "0",
            "11111 10000 10000 11110 10000 10000 10000",
            "01110 10001 10000 10111 10001 10001 01110",
            "111 010 010 010 010 010 111",
            "00111 00010 00010 00010 00010 10010 01100",
            "10001 10010 10100 11000 10100 10010 10001",
            "01110 10001 10001 10001 10101 10010 01101",
            "10001 10001 10001 10001 10001 01010 00100",
            "10001 10001 10001 10101 10101 11011 10001",
            "11111 00001 00010 00100 01000 10000 11111",
            "000 000 000 111 000 000 000",
            "1 1 0 0 0 0 0",
            "1 1 1 1 1 0 1",
            "01110 10001 00001 00110 00100 00000 00100",
            "01100 10010 10100 01000 10101 10010 01101"};

    private Digits() { }

    static boolean knows(String s) {
        for (char c : s.toUpperCase().toCharArray()) if (ORDER.indexOf(c) < 0) return false;
        return !s.isEmpty();
    }

    /** The outline of this around a point, no wider than this. With squeeze it gets narrower instead of smaller. */
    static Path write(NumberFont font, String s, float x, float y, float tall, float wide, boolean squeeze) {
        Path all = new Path();
        float at = 0;
        RectF box = new RectF();
        for (char c : s.toUpperCase().toCharArray()) {
            if (c == ' ') {
                at += 0.22f;
                continue;
            }
            int i = ORDER.indexOf(c);
            Path p = font == NumberFont.DOTS ? dots(DOTS[i].split(" ")) : font == NumberFont.DIGITAL ? bars(BARS[i], tall < SMALL ? 0 : GAP) : round(c);
            p.computeBounds(box, true);
            all.addPath(p, at - box.left, 0);
            at += box.width() + (font == NumberFont.DOTS ? 0.16f : font == NumberFont.DIGITAL ? 0.12f : 0.11f);
        }
        all.computeBounds(box, true);
        float up = tall / Math.max(0.7f, box.height()), across = Math.min(up, wide / box.width());
        if (!squeeze || font == NumberFont.DOTS) up = across; // the dots stay round
        Matrix m = new Matrix();
        m.setTranslate(-box.centerX(), -box.centerY());
        m.postScale(across, up);
        m.postTranslate(x, y);
        all.transform(m);
        return all;
    }

    private static Path dots(String[] rows) {
        Path p = new Path();
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                if (rows[j].charAt(i) == '1') p.addCircle((i + 0.5f) / 7, (j + 0.5f) / 7, 0.073f, Path.Direction.CW);
            }
        }
        return p;
    }

    private static final float W = 0.58f, T = 0.086f, GAP = 0.014f; // of the height: how wide, half a bar, and what's between them

    private static final float SMALL = 24; // pixels, where gaps would only blur it

    private static Path bars(String lit, float gap) {
        Path p = new Path();
        float l = T, r = W - T, m = W / 2;
        for (char c : lit.toCharArray()) {
            switch (c) {
                case 'a': bar(p, l, T, r, T, gap); break;
                case 'b': bar(p, r, T, r, 0.5f, gap); break;
                case 'c': bar(p, r, 0.5f, r, 1 - T, gap); break;
                case 'd': bar(p, l, 1 - T, r, 1 - T, gap); break;
                case 'e': bar(p, l, 0.5f, l, 1 - T, gap); break;
                case 'f': bar(p, l, T, l, 0.5f, gap); break;
                case 'g': bar(p, l, 0.5f, r, 0.5f, gap); break;
                case 'q': bar(p, m, 0.5f, r, 0.5f, gap); break;
                case 'v': p.addRect(0, 0, 2 * T, 1, Path.Direction.CW); break; // in one piece, or a small H looks like an X
                case 'w': p.addRect(W - 2 * T, 0, W, 1, Path.Direction.CW); break;
                case 'p': bar(p, l, 0.5f, m, 0.5f, gap); break;
                case '\'': p.addRect(0, 0, 2 * T, 0.25f, Path.Direction.CW); break;
                case '!': p.addRect(0, 0, 2 * T, 0.68f, Path.Direction.CW); break;
                case 'j': slant(p, 2 * T, 2 * T, m, 0.5f); break;
                case 'k': slant(p, W - 2 * T, 2 * T, m, 0.5f); break;
                case 'l': slant(p, 2 * T, 1 - 2 * T, m, 0.5f); break;
                case 'm': slant(p, W - 2 * T, 1 - 2 * T, m, 0.5f); break;
                case '.': p.addRect(0, 1 - 2 * T, 2 * T, 1, Path.Direction.CW); break;
                case ':':
                    p.addRect(0, 0.24f, 2 * T, 0.24f + 2 * T, Path.Direction.CW);
                    p.addRect(0, 0.62f, 2 * T, 0.62f + 2 * T, Path.Direction.CW);
                    break;
                case 'h': bar(p, m, T, m, 0.5f, gap); break;
                default: bar(p, m, 0.5f, m, 1 - T, gap);
            }
        }
        return p;
    }

    /** A bar with pointed ends. */
    private static void bar(Path p, float x, float y, float x2, float y2, float gap) {
        boolean down = x == x2;
        float t = T;
        if (down) {
            p.moveTo(x, y + gap);
            p.lineTo(x + t, y + t + gap);
            p.lineTo(x + t, y2 - t - gap);
            p.lineTo(x, y2 - gap);
            p.lineTo(x - t, y2 - t - gap);
            p.lineTo(x - t, y + t + gap);
        } else {
            p.moveTo(x + gap, y);
            p.lineTo(x + t + gap, y - t);
            p.lineTo(x2 - t - gap, y - t);
            p.lineTo(x2 - gap, y);
            p.lineTo(x2 - t - gap, y + t);
            p.lineTo(x + t + gap, y + t);
        }
        p.close();
    }

    /** A diagonal bar from a corner to the middle. */
    private static void slant(Path p, float x, float y, float x2, float y2) {
        float a = x < x2 ? 0.075f : -0.075f, d = y < y2 ? 0.16f : -0.16f;
        p.moveTo(x - a, y - d / 2);
        p.lineTo(x + a, y - d / 2);
        p.lineTo(x2 + a / 2, y2);
        p.lineTo(x2 - a, y2);
        p.lineTo(x - a, y + d / 2);
        p.close();
    }

    /** One thick line with round ends. */
    private static Path round(char c) {
        Path p = new Path();
        switch (c) {
            case '0': p.addRoundRect(0, 0, 0.46f, 0.82f, 0.23f, 0.23f, Path.Direction.CW); break;
            case '1': p.moveTo(0, 0.14f); p.lineTo(0.17f, 0); p.lineTo(0.17f, 0.82f); break;
            case '2': p.arcTo(0, 0, 0.44f, 0.44f, 190, 205, true); p.lineTo(0, 0.82f); p.lineTo(0.46f, 0.82f); break;
            case '3': p.arcTo(0.02f, 0, 0.42f, 0.4f, 200, 250, true); p.arcTo(0, 0.38f, 0.44f, 0.82f, 270, 250, true); break;
            case '4': p.moveTo(0.34f, 0.82f); p.lineTo(0.34f, 0); p.lineTo(0, 0.58f); p.lineTo(0.48f, 0.58f); break;
            case '5': p.moveTo(0.41f, 0); p.lineTo(0.07f, 0); p.lineTo(0.04f, 0.36f); p.arcTo(-0.04f, 0.3f, 0.45f, 0.82f, 235, 270, false); break;
            case '6': p.addCircle(0.23f, 0.58f, 0.24f, Path.Direction.CW); p.moveTo(0.34f, 0); p.quadTo(0.02f, 0.3f, -0.01f, 0.56f); break;
            case '7': p.moveTo(0, 0); p.lineTo(0.45f, 0); p.lineTo(0.14f, 0.82f); break;
            case '8': p.addOval(0.03f, 0, 0.43f, 0.38f, Path.Direction.CW); p.addOval(0, 0.38f, 0.46f, 0.82f, Path.Direction.CW); break;
            case '9': p.addCircle(0.23f, 0.24f, 0.24f, Path.Direction.CW); p.moveTo(0.47f, 0.26f); p.quadTo(0.44f, 0.52f, 0.12f, 0.82f); break;
            case 'A': p.moveTo(0, 0.82f); p.lineTo(0.25f, 0); p.lineTo(0.5f, 0.82f); p.moveTo(0.1f, 0.56f); p.lineTo(0.4f, 0.56f); break;
            case 'B':
                p.moveTo(0, 0.38f);
                p.lineTo(0, 0);
                p.lineTo(0.2f, 0);
                p.arcTo(0.01f, 0, 0.39f, 0.38f, 270, 180, false);
                p.lineTo(0, 0.38f);
                p.lineTo(0, 0.82f);
                p.lineTo(0.22f, 0.82f);
                p.arcTo(0, 0.38f, 0.44f, 0.82f, 90, -180, false);
                break;
            case 'C': p.arcTo(0, 0, 0.56f, 0.82f, 310, -260, true); break;
            case 'D': p.moveTo(0, 0); p.lineTo(0.1f, 0); p.arcTo(-0.28f, 0, 0.5f, 0.82f, 270, 180, false); p.lineTo(0, 0.82f); p.close(); break;
            case 'H': p.moveTo(0, 0); p.lineTo(0, 0.82f); p.moveTo(0.46f, 0); p.lineTo(0.46f, 0.82f); p.moveTo(0, 0.41f); p.lineTo(0.46f, 0.41f); break;
            case 'L': p.moveTo(0, 0); p.lineTo(0, 0.82f); p.lineTo(0.4f, 0.82f); break;
            case 'N': p.moveTo(0, 0.82f); p.lineTo(0, 0); p.lineTo(0.47f, 0.82f); p.lineTo(0.47f, 0); break;
            case 'O': p.addOval(0, 0, 0.6f, 0.82f, Path.Direction.CW); break;
            case 'P':
            case 'R':
                p.moveTo(0, 0.82f);
                p.lineTo(0, 0);
                p.lineTo(0.2f, 0);
                p.arcTo(-0.02f, 0, 0.42f, 0.44f, 270, 180, false);
                p.lineTo(0, 0.44f);
                if (c == 'P') break;
                p.moveTo(0.22f, 0.44f);
                p.lineTo(0.44f, 0.82f);
                break;
            case 'S': p.arcTo(0.02f, 0, 0.42f, 0.4f, 330, -240, true); p.arcTo(0, 0.4f, 0.44f, 0.82f, 270, 240, false); break;
            case 'X': p.moveTo(0, 0); p.lineTo(0.48f, 0.82f); p.moveTo(0.48f, 0); p.lineTo(0, 0.82f); break;
            case 'Y': p.moveTo(0, 0); p.lineTo(0.25f, 0.42f); p.lineTo(0.5f, 0); p.moveTo(0.25f, 0.42f); p.lineTo(0.25f, 0.82f); break;
            case '+': p.moveTo(0, 0.43f); p.lineTo(0.4f, 0.43f); p.moveTo(0.2f, 0.23f); p.lineTo(0.2f, 0.63f); break;
            case '.': p.moveTo(0, 0.82f); p.lineTo(0.002f, 0.82f); break;
            case ':': p.moveTo(0, 0.24f); p.lineTo(0.002f, 0.24f); p.moveTo(0, 0.62f); p.lineTo(0.002f, 0.62f); break;
            case 'F': p.moveTo(0.4f, 0); p.lineTo(0, 0); p.lineTo(0, 0.82f); p.moveTo(0, 0.4f); p.lineTo(0.32f, 0.4f); break;
            case 'G': p.arcTo(0, 0, 0.56f, 0.82f, 310, -260, true); p.lineTo(0.5f, 0.46f); p.lineTo(0.32f, 0.46f); break;
            case 'I': p.moveTo(0, 0); p.lineTo(0, 0.82f); break;
            case 'J': p.moveTo(0.36f, 0); p.lineTo(0.36f, 0.6f); p.arcTo(-0.04f, 0.42f, 0.36f, 0.82f, 0, 150, false); break;
            case 'K': p.moveTo(0, 0); p.lineTo(0, 0.82f); p.moveTo(0.42f, 0); p.lineTo(0, 0.5f); p.moveTo(0.15f, 0.33f); p.lineTo(0.45f, 0.82f); break;
            case 'Q': p.addOval(0, 0, 0.6f, 0.82f, Path.Direction.CW); p.moveTo(0.37f, 0.57f); p.lineTo(0.6f, 0.84f); break;
            case 'V': p.moveTo(0, 0); p.lineTo(0.25f, 0.82f); p.lineTo(0.5f, 0); break;
            case 'W': p.moveTo(0, 0); p.lineTo(0.17f, 0.82f); p.lineTo(0.35f, 0.25f); p.lineTo(0.53f, 0.82f); p.lineTo(0.7f, 0); break;
            case 'Z': p.moveTo(0, 0); p.lineTo(0.46f, 0); p.lineTo(0, 0.82f); p.lineTo(0.46f, 0.82f); break;
            case '-': p.moveTo(0, 0.43f); p.lineTo(0.26f, 0.43f); break;
            case '\'': p.moveTo(0, 0); p.lineTo(0, 0.16f); break;
            case '!': p.moveTo(0, 0); p.lineTo(0, 0.54f); p.moveTo(0, 0.82f); p.lineTo(0.002f, 0.82f); break;
            case '?': p.arcTo(0, 0, 0.42f, 0.42f, 190, 215, true); p.lineTo(0.21f, 0.55f); p.moveTo(0.21f, 0.82f); p.lineTo(0.212f, 0.82f); break;
            case '&':
                p.moveTo(0.5f, 0.82f);
                p.lineTo(0.1f, 0.25f);
                p.cubicTo(0, 0.08f, 0.14f, -0.02f, 0.22f, 0);
                p.cubicTo(0.4f, 0.03f, 0.36f, 0.26f, 0.2f, 0.36f);
                p.cubicTo(-0.06f, 0.5f, -0.04f, 0.82f, 0.2f, 0.82f);
                p.cubicTo(0.36f, 0.82f, 0.48f, 0.66f, 0.5f, 0.5f);
                break;
            case 'M': p.moveTo(0, 0.82f); p.lineTo(0, 0); p.lineTo(0.27f, 0.44f); p.lineTo(0.54f, 0); p.lineTo(0.54f, 0.82f); break;
            case 'U': p.moveTo(0, 0); p.lineTo(0, 0.59f); p.arcTo(0, 0.36f, 0.46f, 0.82f, 180, -180, false); p.lineTo(0.46f, 0); break;
            case 'T': p.moveTo(0, 0); p.lineTo(0.46f, 0); p.moveTo(0.23f, 0); p.lineTo(0.23f, 0.82f); break;
            default: p.moveTo(0.4f, 0); p.lineTo(0, 0); p.lineTo(0, 0.82f); p.lineTo(0.4f, 0.82f); p.moveTo(0, 0.4f); p.lineTo(0.34f, 0.4f);
        }
        Paint pen = new Paint();
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        // It's worked out large, as curves this small would come out rough.
        Matrix m = new Matrix();
        m.setScale(100, 100);
        p.transform(m);
        pen.setStrokeWidth(18);
        Path line = new Path();
        pen.getFillPath(p, line);
        m.setScale(0.01f, 0.01f);
        line.transform(m);
        return line;
    }
}
