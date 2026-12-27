package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/** An old arcade game: he eats his way down a column of dots, and a ghost chases him back up when it gets louder. Muting it is the end of him. */
final class ChaseScene extends Sketch {
    private static final int BLUE = 0xFF2121FF, YELLOW = 0xFFFFFF00, RED = 0xFFFF0000, DOT = 0xFFFFB897;
    private static final float APART = 6, BEHIND = 18, HALF = 7; // the dots, the ghost, and half of him or it
    private static final String[] GHOST = {".....####.....", "...########...", "..##########..", ".############.", ".############.",
            ".############.", "##############", "##############", "##############", "##############", "##############", "##############"};
    private static final String[][] HEM = {{"##.###..###.##", "#...##..##...#"}, {"####.####.####", ".##...##...##."}};
    private static final String[] EYE = {".##.", "####", "####", "####", ".##."};
    private static final String[] SCARED = {"..##..##..##..", ".#..##..##..#."};
    private static final String[][] DIGITS = {
            {"..###..", ".#..##.", "##...##", "##...##", "##...##", ".##..#.", "..###.."},
            {"...##..", "..###..", "...##..", "...##..", "...##..", "...##..", ".######"},
            {".#####.", "##...##", "....###", "..####.", ".####..", "###....", "#######"},
            {".######", "....##.", "...##..", "..####.", ".....##", "##...##", ".#####."},
            {"...###.", "..####.", ".##.##.", "##..##.", "#######", "....##.", "....##."},
            {"######.", "##.....", "######.", ".....##", ".....##", "##...##", ".#####."},
            {"..####.", ".##....", "##.....", "######.", "##...##", "##...##", ".#####."},
            {"#######", "##...##", "....##.", "...##..", "..##...", "..##...", "..##..."},
            {".####..", "##...#.", "###..#.", ".####..", "#..####", "#....##", ".#####."},
            {".#####.", "##...##", "##...##", ".######", ".....##", "....##.", ".####.."}};

    private static final int MOUTHS = 6, ENDS = 14, FINE = 4; // how far it opens, and the pixels in each of theirs

    private final Bitmap[][] him = new Bitmap[2][MOUTHS]; // facing down and up
    private final Bitmap[][] ghosts = new Bitmap[3][2]; // scared, leaving and chasing, each with two hems
    private final Bitmap[][] end = new Bitmap[1][ENDS]; // folding away, then a pop
    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
    private float over = -1, spot; // how long ago it was muted, if it is, and the level he was at then
    private boolean rising; // the way he faces
    private float run; // how much longer he bites fast
    private float bite, ghost = 1000; // where it is
    private float turned, swept; // where he turned to go up, and how far up the ghost has been since

    ChaseScene(float dp, int high) {
        super(dp, high, 28, 1);
        every = 0; // as smooth as the TV can, which is quick with pictures made here
        for (int i = 0; i < MOUTHS; i++) for (int up = 0; up < 2; up++) drawHim(sprite(him, up, i), up == 1, i / (MOUTHS - 1f));
        for (int i = 0; i < ENDS; i++) drawEnd(sprite(end, 0, i), i);
        for (int i = 0; i < 3; i++) for (int hem = 0; hem < 2; hem++) drawGhost(sprite(ghosts, i, hem), i, hem);
    }

    private static Canvas sprite(Bitmap[][] into, int i, int j) {
        int size = Math.round(2 * HALF * FINE);
        into[i][j] = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(into[i][j]);
        c.scale(FINE, FINE);
        return c;
    }

    private void put(Canvas c, Bitmap b, float y) {
        box.set(W / 2 - HALF, y - HALF, W / 2 + HALF, y + HALF);
        c.drawBitmap(b, null, box, smooth);
    }

    /** For the settings: the chase from the side. */
    static void picture(Canvas c, int w, int h) {
        ChaseScene s = new ChaseScene(1, PillView.HEIGHT_DP);
        float unit = h / 22f, wide = w / unit;
        c.save();
        c.scale(unit, unit);
        c.drawRect(0, 0, wide, 22, s.fill(0xFF000000));
        for (int side = 0; side < 2; side++) c.drawRect(0, side == 0 ? 1.5f : 19.5f, wide, side == 0 ? 2.5f : 20.5f, s.fill(BLUE));
        s.box.set(1, 4, 15, 18);
        c.drawBitmap(s.ghosts[1][0], null, s.box, s.smooth);
        for (float x = 26; x < wide; x += APART) c.drawRect(x, 10, x + 2, 12, s.fill(DOT));
        c.rotate(90, 23, 11); // he faces up otherwise
        s.box.set(16, 4, 30, 18);
        c.drawBitmap(s.him[1][MOUTHS - 2], null, s.box, s.smooth);
        c.restore();
    }

    /** At a steady pace, but faster when there's a long way to go. */
    @Override float step(float shown, float target, float time) {
        if (muted) return shown; // he stays where he was
        float left = target - shown, by = (0.5f + 14 * Math.abs(left)) * time;
        return Math.abs(left) <= by ? target : shown + Math.signum(left) * by;
    }

    @Override void start(float level) { spot = muted ? 0.45f : level; } // there's no telling where he was

    @Override void sketch(Canvas c, float level, float dt) {
        c.drawRect(0, 0, W, H, fill(0xFF000000));
        for (float in = 1; in < 4; in += 2) c.drawRoundRect(in, in, W - in, H - in, W / 2 - in, W / 2 - in, line(BLUE, 0.8f));

        if (!muted) {
            over = -1;
            spot = level;
        } else {
            over = over < 0 ? 0 : over + dt;
            ghost = 1000;
        }
        float left = muted ? 0 : goal - level;
        boolean moving = Math.abs(left) > 0.002f;
        run = muted ? 0 : moving ? 0.7f : run - dt;
        float bottom = H - 12, top = clear / PillView.WIDTH_DP * W + HALF + 3, y = mix(bottom, top, spot);
        if (moving && left > 0 != rising) {
            rising = left > 0;
            turned = y;
            swept = H + HALF;
        }
        // It stays behind him until he turns on it.
        if (muted) ghost = 1000;
        else if (rising) ghost = Math.max(y + BEHIND, Math.min(ghost, H + HALF) - 300 * dt);
        else ghost = Math.min(1000, Math.max(ghost + 130 * dt, y + BEHIND)); // it keeps out of his way
        swept = rising && ghost <= y + BEHIND ? 0 : Math.min(swept, ghost); // none are left once it's caught up

        // What he's eaten doesn't come back while he runs up, and the ghost clears the rest.
        float first = (rising ? turned : y) + 3, last = rising ? swept - HALF : H - 5;
        for (float at = H - 7; at > first; at -= APART) {
            if (at > last || Math.abs(at - ghost) < HALF + 1) continue;
            c.drawRect(W / 2 - 1, at - 1, W / 2 + 1, at + 1, fill(DOT));
        }
        if (ghost < H + HALF) put(c, ghosts[rising ? 2 : 0][(int) (clock * 12) % 2], ghost);
        if (muted) { // a moment's shock first
            int i = over < 0.25f ? 0 : (int) ((over - 0.25f) / 0.09f);
            if (i < ENDS) put(c, end[0][i], y);
            return;
        }
        bite = (bite + dt * (run > 0 ? 12 : 4)) % 1; // this many a second
        put(c, him[rising ? 1 : 0][Math.round((1 - Math.abs(2 * bite - 1)) * (MOUTHS - 1))], y);
    }

    private void drawHim(Canvas c, boolean up, float open) {
        Paint p = fill(YELLOW);
        for (float j = 0.5f; j < 14; j++) {
            for (float i = 0.5f; i < 14; i++) {
                float x = i - HALF, y = j - HALF, ahead = up ? -y : y;
                if (x * x + y * y > 46 || ahead > -1 && Math.abs(x) < (ahead + 1.5f) * open) continue;
                c.drawRect(i - 0.5f, j - 0.5f, i + 0.5f, j + 0.5f, p);
            }
        }
    }

    private void drawEnd(Canvas c, int step) {
        Paint p = fill(YELLOW);
        if (step == ENDS - 1) {
            for (int i = 0; i < 8; i++) {
                double turn = Math.PI * i / 4;
                for (float r = 3; r < 6; r++) {
                    float x = (float) Math.floor(HALF + r * Math.sin(turn)), y = (float) Math.floor(HALF + r * Math.cos(turn));
                    c.drawRect(x, y, x + 1, y + 1, p);
                }
            }
            return;
        }
        double open = Math.PI * (step + 1) / (ENDS - 0.5f); // to each side, from the top
        for (float j = 0.5f; j < 14; j++) {
            for (float i = 0.5f; i < 14; i++) {
                float x = i - HALF, y = j - HALF;
                if (x * x + y * y > 46 || Math.atan2(Math.abs(x), -y) < open) continue;
                c.drawRect(i - 0.5f, j - 0.5f, i + 0.5f, j + 0.5f, p);
            }
        }
    }

    private void drawGhost(Canvas c, int mood, int hem) {
        Paint p = fill(mood == 0 ? BLUE : RED);
        p.setAntiAlias(false);
        cells(c, GHOST, 0, 0, 1, p);
        cells(c, HEM[hem], 0, GHOST.length, 1, p);
        if (mood == 0) {
            p.setColor(DOT);
            c.drawRect(4, 5, 6, 7, p);
            c.drawRect(8, 5, 10, 7, p);
            cells(c, SCARED, 0, 9, 1, p);
        } else {
            float look = mood == 2 ? 1 : 4, pupil = mood == 2 ? 1 : 7;
            for (float eye = 2; eye < 12; eye += 6) {
                p.setColor(0xFFFFFFFF);
                cells(c, EYE, eye, look, 1, p);
                p.setColor(BLUE);
                c.drawRect(eye + 1, pupil, eye + 3, pupil + 2, p);
            }
        }
        p.setAntiAlias(true);
    }

    private static void cells(Canvas c, String[] rows, float x, float y, float size, Paint p) {
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                if (rows[j].charAt(i) == '#') c.drawRect(x + i * size, y + j * size, x + (i + 1) * size, y + (j + 1) * size, p);
            }
        }
    }

    /** A number in the game's own style, around this point, no taller or wider than this. */
    static void number(Canvas c, String s, float x, float y, float tall, float wide, Paint p) {
        p.setAntiAlias(false); // or there are seams
        int across = -1;
        for (int i = 0; i < s.length(); i++) across += s.charAt(i) == '1' ? 7 : 8; // it's narrower
        float size = Math.max(1, (float) Math.floor(Math.min(tall / 7, wide / across))); // whole pixels stay sharp
        float left = Math.round(x - across * size / 2), top = Math.round(y - 3.5f * size);
        for (int i = 0; i < s.length(); i++) {
            boolean one = s.charAt(i) == '1';
            cells(c, DIGITS[s.charAt(i) - '0'], one ? left - size : left, top, size, p);
            left += (one ? 7 : 8) * size;
        }
        p.setAntiAlias(true);
    }
}
