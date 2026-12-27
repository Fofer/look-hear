package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import java.util.ArrayList;
import java.util.List;

/** Falling shapes of four blocks that stack up to the volume. Rows disappear from the bottom when it gets quieter. */
final class BlocksScene extends Sketch {
    private static final int ACROSS = 7;
    private static final int[][] SHAPES = { // x and y of each block, from the bottom left
            {0, 1, 1, 1, 2, 1, 3, 1}, {0, 0, 1, 0, 0, 1, 1, 1}, {1, 0, 0, 1, 1, 1, 2, 1}, {1, 0, 2, 0, 0, 1, 1, 1},
            {0, 0, 1, 0, 1, 1, 2, 1}, {0, 0, 0, 1, 1, 1, 2, 1}, {2, 0, 0, 1, 1, 1, 2, 1}};
    private static final int[] COLORS = {0xFF22C4E2, 0xFFF0C41C, 0xFFA454DC, 0xFF46BE50, 0xFFE23E3A, 0xFF3864E0, 0xFFEE8422};
    private static final int[][][] TURNED = new int[7][4][];
    private final float side = W / ACROSS;
    private final int high = (int) (H / side) + 1;
    private int[][] grid = new int[high + 9][ACROSS]; // 0, or which shape it's part of, times 8, plus its kind
    private final int[] tops = new int[ACROSS];
    private final Bitmap[] tiles = new Bitmap[7];
    private final List<Integer> bag = new ArrayList<>();
    private Piece now;
    private int made;
    private float cutting = -1; // the bottom row's disappearing, from 0 to 1
    private long none = -1; // what it looked like when nothing more fit

    private static final class Piece {
        int kind, turn, x, y, fromX;
        int[] at;
        float score = Float.MAX_VALUE, fallen, takes;
    }

    BlocksScene(float dp, int high) {
        super(dp, high, 110);
        for (int k = 0; k < 7; k++) {
            for (int turn = 0; turn < 4; turn++) TURNED[k][turn] = turned(SHAPES[k], turn);
            int size = Math.max(8, Math.round(side * across / W)), c = COLORS[k];
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(b);
            float u = size / side;
            fill(0xFF000000).setShader(new LinearGradient(0, 0, size, size, Tint.mix(c, 0xFFFFFFFF, 0.28f), Tint.mix(c, 0xFF000000, 0.36f), Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, size, size, paint);
            canvas.drawRect(3 * u, 3 * u, size - 3 * u, size - 3 * u, fill(c));
            canvas.drawRect(3 * u, 3 * u, size - 3 * u, 4.6f * u, fill(0x42FFFFFF));
            tiles[k] = b;
        }
    }

    private static int[] turned(int[] shape, int times) {
        int[] s = shape.clone();
        for (int t = 0; t < times; t++) {
            for (int i = 0; i < 8; i += 2) {
                int x = s[i];
                s[i] = -s[i + 1];
                s[i + 1] = x;
            }
        }
        int left = 9, bottom = 9;
        for (int i = 0; i < 8; i += 2) {
            left = Math.min(left, s[i]);
            bottom = Math.min(bottom, s[i + 1]);
        }
        for (int i = 0; i < 8; i += 2) {
            s[i] -= left;
            s[i + 1] -= bottom;
        }
        return s;
    }

    private static int most(int[] at, int part) {
        int most = 0;
        for (int i = part; i < 8; i += 2) most = Math.max(most, at[i]);
        return most;
    }

    private void put(int[] at, int x, int y, int what) {
        for (int i = 0; i < 8; i += 2) grid[y + at[i + 1]][x + at[i]] = what;
    }

    private boolean fits(int[] at, int x, int y) {
        for (int i = 0; i < 8; i += 2) if (grid[y + at[i + 1]][x + at[i]] != 0) return false;
        return true;
    }

    /** The best place for one of the shapes left in the bag, not above this many rows, or null if none fits. */
    private Piece choose(float rows) {
        if (bag.isEmpty()) for (int i = 0; i < 7; i++) bag.add(random.nextInt(i + 1), i);
        Piece best = null;
        for (int kind : bag) {
            for (int turn = 0; turn < 4; turn++) {
                int[] at = TURNED[kind][turn];
                int wide = most(at, 0), tallest = most(at, 1);
                for (int x = 0; x + wide < ACROSS; x++) {
                    int y = high + 3;
                    while (y > 0 && fits(at, x, y - 1)) y--;
                    if (y + tallest + 1 > rows + 0.6f) continue;
                    put(at, x, y, 1);
                    float score = 0.3f * random.nextFloat();
                    for (int i = 0; i < ACROSS; i++) {
                        int h = high + 7;
                        while (h > 0 && grid[h - 1][i] == 0) h--;
                        for (int j = 0; j < h; j++) if (grid[j][i] == 0) score += 9; // holes
                        tops[i] = h;
                        score += h * h * 0.6f + (i > 0 ? Math.abs(h - tops[i - 1]) * 0.5f : 0);
                    }
                    put(at, x, y, 0);
                    if (best != null && score >= best.score) continue;
                    if (best == null) best = new Piece();
                    best.score = score;
                    best.kind = kind;
                    best.turn = turn;
                    best.at = at;
                    best.x = x;
                    best.y = y;
                }
            }
        }
        if (best != null) bag.remove((Integer) best.kind);
        return best;
    }

    private void lock(Piece p) { put(p.at, p.x, p.y, ++made * 8 + p.kind); }

    @Override void start(float level) {
        for (Piece p; (p = choose(level * H / side)) != null; ) lock(p);
    }

    private int count() {
        int n = 0;
        for (int[] row : grid) for (int cell : row) if (cell != 0) n++;
        return n;
    }

    private int stacked() {
        for (int j = grid.length; j > 0; j--) for (int cell : grid[j - 1]) if (cell != 0) return j;
        return 0;
    }

    @Override void sketch(Canvas c, float level, float dt) {
        c.drawRect(0, 0, W, H, downward(0, H, new int[] {0xFF0A0C18, 0xFF141830}, null));
        Paint p = line(0x0DFFFFFF, 1);
        for (int i = 1; i < ACROSS; i++) c.drawLine(i * side, 0, i * side, H, p);
        for (int j = 1; j < high; j++) c.drawLine(0, H - j * side, W, H - j * side, p);
        float rows = (muted ? 0 : goal) * H / side;
        int have = count();
        if (cutting >= 0) {
            cutting += dt * (muted ? 11 : 5.5f);
            if (cutting >= 1) {
                int[] gone = grid[0];
                System.arraycopy(grid, 1, grid, 0, grid.length - 1);
                java.util.Arrays.fill(gone, 0);
                grid[grid.length - 1] = gone;
                cutting = -1;
            }
        } else if (now == null && stacked() > rows + (muted || rows < 0.6f ? 0 : 1)) cutting = 0;
        long looks = have * 1000L + Math.round(rows * 10);
        if (now == null && cutting < 0 && !muted && none != looks) {
            now = choose(rows);
            if (now == null) none = looks;
            else {
                now.fromX = Math.max(0, Math.min(ACROSS - 1 - most(now.at, 0), now.x + random.nextInt(5) - 2));
                now.takes = limit(2.6f / Math.max(1, (rows * ACROSS - have) / 4), 0.17f, 0.85f) * (0.35f + 0.65f * (1 - now.y / (float) high));
            }
        }
        float flash = cutting >= 0 ? (0.5f + 0.5f * (float) Math.cos(cutting * Math.PI * 4)) * 0.9f + 0.1f : 0;
        for (int j = 0; j < high + 2; j++) {
            for (int i = 0; i < ACROSS; i++) {
                int cell = grid[j][i];
                if (cell == 0) continue;
                cell(c, i, j, cell % 8, j + 1 < grid.length && grid[j + 1][i] == cell, j > 0 && grid[j - 1][i] == cell,
                        i > 0 && grid[j][i - 1] == cell, i < ACROSS - 1 && grid[j][i + 1] == cell);
                if (j == 0 && flash > 0) c.drawRect(i * side, H - side, (i + 1) * side, H, fill(alpha(flash, 0xFFFFFF)));
            }
        }
        if (now != null) falls(c, dt);
        c.drawRect(0, 0, W, H, sideways(0, W, new int[] {0x4D000000, 0, 0, 0x4D000000}, new float[] {0, 0.2f, 0.8f, 1}));
    }

    private void falls(Canvas c, float dt) {
        Piece p = now;
        p.fallen += dt / p.takes;
        if (p.fallen >= 1) {
            lock(p);
            now = null;
        }
        float t = Math.min(1, p.fallen);
        int[] at = t < 0.3f && p.turn > 0 && p.takes > 0.3f ? TURNED[p.kind][p.turn - 1] : p.at; // it turns on the way
        int y = (int) Math.ceil(mix(high, p.y, t)), x = Math.min(Math.round(mix(p.fromX, p.x, smooth(0.15f, 0.55f, t))), ACROSS - 1 - most(at, 0));
        for (int i = 0; i < 8; i += 2) {
            boolean above = false, under = false, left = false, right = false;
            for (int k = 0; k < 8; k += 2) {
                int dx = at[k] - at[i], dy = at[k + 1] - at[i + 1];
                above |= dx == 0 && dy == 1;
                under |= dx == 0 && dy == -1;
                left |= dy == 0 && dx == -1;
                right |= dy == 0 && dx == 1;
            }
            cell(c, x + at[i], y + at[i + 1], p.kind, above, under, left, right);
        }
    }

    /** One block, outlined where its shape ends. */
    private void cell(Canvas c, int x, int y, int kind, boolean above, boolean under, boolean left, boolean right) {
        float l = x * side, t = H - (y + 1) * side, r = l + side, b = t + side;
        box.set(l, t, r + 0.4f, b + 0.4f);
        c.drawBitmap(tiles[kind], null, box, fill(0xFFFFFFFF));
        Paint p = fill(0xF204050E);
        if (!above) c.drawRect(l, t, r, t + 1, p);
        if (!under) c.drawRect(l, b - 1, r, b, p);
        if (!left) c.drawRect(l, t, l + 1, b, p);
        if (!right) c.drawRect(r - 1, t, r, b, p);
    }
}
