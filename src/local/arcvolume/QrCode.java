package local.arcvolume;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Makes a QR code of some text, with the lowest error correction, as a screen has no dirt or creases. */
final class QrCode {
    // For each version, which sets the size: error correction bytes in a block, and blocks.
    private static final int[] CHECKS = {7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28,
            28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30};
    private static final int[] BLOCKS = {1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8,
            8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25};

    final int size;
    private final int version;
    private final boolean[][] dark; // by row, then column
    private final boolean[][] fixed; // patterns that aren't data

    static QrCode of(String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        for (int v = 1; v <= 40; v++) {
            if (12 + (v < 10 ? 0 : 8) + data.length * 8 <= room(v) * 8) return new QrCode(v, data);
        }
        throw new IllegalArgumentException("too long: " + data.length);
    }

    boolean dark(int row, int column) { return dark[row][column]; }

    private QrCode(int version, byte[] data) {
        this.version = version;
        size = version * 4 + 17;
        dark = new boolean[size][size];
        fixed = new boolean[size][size];
        patterns();
        fill(blocks(pack(data)));
        int best = 0, least = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            mask(mask);
            format(mask);
            int penalty = penalty();
            if (penalty < least) {
                least = penalty;
                best = mask;
            }
            mask(mask); // again takes it off
        }
        mask(best);
        format(best);
    }

    /** Data and error correction bits that fit. */
    private static int bits(int v) {
        int n = (16 * v + 128) * v + 64;
        if (v >= 2) {
            int marks = v / 7 + 2;
            n -= (25 * marks - 10) * marks - 55;
            if (v >= 7) n -= 36;
        }
        return n;
    }

    /** Bytes of data that fit. */
    private static int room(int v) { return bits(v) / 8 - CHECKS[v - 1] * BLOCKS[v - 1]; }

    private byte[] pack(byte[] data) {
        byte[] out = new byte[room(version)];
        int at = put(out, 0, 4, 4); // plain bytes
        at = put(out, at, data.length, version < 10 ? 8 : 16);
        for (byte b : data) at = put(out, at, b & 0xFF, 8);
        at = (Math.min(at + 4, out.length * 8) + 7) / 8;
        for (int pad = 0xEC; at < out.length; pad ^= 0xEC ^ 0x11) out[at++] = (byte) pad;
        return out;
    }

    private static int put(byte[] out, int at, int value, int length) {
        for (int i = length - 1; i >= 0; i--, at++) {
            if ((value >> i & 1) != 0) out[at / 8] |= 0x80 >> at % 8;
        }
        return at;
    }

    /** Splits the data into blocks, adds error correction to each, and weaves them together. */
    private byte[] blocks(byte[] data) {
        int count = BLOCKS[version - 1], checks = CHECKS[version - 1], all = bits(version) / 8;
        int shortOnes = count - all % count, shortLength = all / count - checks;
        byte[] divisor = divisor(checks);
        byte[] out = new byte[all];
        for (int b = 0, start = 0; b < count; b++) {
            int length = shortLength + (b < shortOnes ? 0 : 1);
            byte[] block = Arrays.copyOfRange(data, start, start + length);
            start += length;
            for (int i = 0; i < length; i++) out[i < shortLength ? i * count + b : shortLength * count + b - shortOnes] = block[i];
            byte[] check = remainder(block, divisor);
            for (int i = 0; i < checks; i++) out[data.length + i * count + b] = check[i];
        }
        return out;
    }

    private static byte[] divisor(int degree) {
        byte[] out = new byte[degree];
        out[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                out[j] = (byte) times(out[j] & 0xFF, root);
                if (j + 1 < degree) out[j] ^= out[j + 1];
            }
            root = times(root, 2);
        }
        return out;
    }

    private static byte[] remainder(byte[] data, byte[] divisor) {
        byte[] out = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ out[0]) & 0xFF;
            System.arraycopy(out, 1, out, 0, out.length - 1);
            out[out.length - 1] = 0;
            for (int i = 0; i < out.length; i++) out[i] ^= times(divisor[i] & 0xFF, factor);
        }
        return out;
    }

    /** Multiplies in the field that QR codes use. */
    private static int times(int a, int b) {
        int out = 0;
        for (int i = 7; i >= 0; i--) {
            out = out << 1 ^ (out >>> 7) * 0x11D;
            out ^= (b >>> i & 1) * a;
        }
        return out;
    }

    private void set(int row, int column, boolean on) {
        dark[row][column] = on;
        fixed[row][column] = true;
    }

    private void patterns() {
        for (int i = 0; i < size; i++) {
            set(6, i, i % 2 == 0);
            set(i, 6, i % 2 == 0);
        }
        corner(3, 3);
        corner(3, size - 4);
        corner(size - 4, 3);
        int[] marks = marks();
        int end = marks.length - 1;
        for (int i = 0; i <= end; i++) {
            for (int j = 0; j <= end; j++) {
                if (i == 0 && j == 0 || i == 0 && j == end || i == end && j == 0) continue; // the corners are there
                for (int y = -2; y <= 2; y++) {
                    for (int x = -2; x <= 2; x++) set(marks[i] + y, marks[j] + x, Math.max(Math.abs(x), Math.abs(y)) != 1);
                }
            }
        }
        format(0); // keeps its place
        if (version < 7) return;
        int rest = version;
        for (int i = 0; i < 12; i++) rest = rest << 1 ^ (rest >>> 11) * 0x1F25;
        int code = version << 12 | rest;
        for (int i = 0; i < 18; i++) {
            boolean on = (code >>> i & 1) != 0;
            set(i / 3, size - 11 + i % 3, on);
            set(size - 11 + i % 3, i / 3, on);
        }
    }

    private void corner(int row, int column) {
        for (int y = -4; y <= 4; y++) {
            for (int x = -4; x <= 4; x++) {
                int r = row + y, c = column + x, far = Math.max(Math.abs(x), Math.abs(y));
                if (r >= 0 && r < size && c >= 0 && c < size) set(r, c, far != 2 && far != 4);
            }
        }
    }

    /** Where the small squares go, in both directions. */
    private int[] marks() {
        if (version == 1) return new int[0];
        int count = version / 7 + 2;
        int step = version == 32 ? 26 : (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        int[] out = new int[count];
        out[0] = 6;
        for (int i = count - 1, at = size - 7; i > 0; i--, at -= step) out[i] = at;
        return out;
    }

    private void format(int mask) {
        int data = 1 << 3 | mask, rest = data; // 1 is the lowest error correction
        for (int i = 0; i < 10; i++) rest = rest << 1 ^ (rest >>> 9) * 0x537;
        int code = (data << 10 | rest) ^ 0x5412;
        for (int i = 0; i < 15; i++) {
            boolean on = (code >>> i & 1) != 0;
            if (i < 6) set(i, 8, on); else if (i < 8) set(i + 1, 8, on); else if (i == 8) set(8, 7, on); else set(8, 14 - i, on);
            if (i < 8) set(8, size - 1 - i, on); else set(size - 15 + i, 8, on);
        }
        set(size - 8, 8, true);
    }

    /** Lays the bits in a zigzag from the bottom right. */
    private void fill(byte[] all) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int n = 0; n < size; n++) {
                int row = (right + 1 & 2) == 0 ? size - 1 - n : n;
                for (int column = right; column > right - 2; column--) {
                    if (fixed[row][column] || i >= all.length * 8) continue;
                    dark[row][column] = (all[i / 8] >>> 7 - i % 8 & 1) != 0;
                    i++;
                }
            }
        }
    }

    private void mask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!fixed[y][x] && masks(mask, x, y)) dark[y][x] ^= true;
            }
        }
    }

    private static boolean masks(int mask, int x, int y) {
        switch (mask) {
            case 0: return (x + y) % 2 == 0;
            case 1: return y % 2 == 0;
            case 2: return x % 3 == 0;
            case 3: return (x + y) % 3 == 0;
            case 4: return (x / 3 + y / 2) % 2 == 0;
            case 5: return x * y % 2 + x * y % 3 == 0;
            case 6: return (x * y % 2 + x * y % 3) % 2 == 0;
            default: return ((x + y) % 2 + x * y % 3) % 2 == 0;
        }
    }

    /** Scores how hard it would be to scan. Any mask works, so this only looks for long runs, blots and balance. */
    private int penalty() {
        int out = 0, on = 0;
        for (int y = 0; y < size; y++) {
            int across = 0, down = 0;
            for (int x = 0; x < size; x++) {
                across = x > 0 && dark[y][x] == dark[y][x - 1] ? across + 1 : 1;
                down = x > 0 && dark[x][y] == dark[x - 1][y] ? down + 1 : 1;
                out += (across == 5 ? 3 : across > 5 ? 1 : 0) + (down == 5 ? 3 : down > 5 ? 1 : 0);
                if (dark[y][x]) on++;
                if (x > 0 && y > 0 && dark[y][x] == dark[y][x - 1] && dark[y][x] == dark[y - 1][x]
                        && dark[y][x] == dark[y - 1][x - 1]) out += 3;
            }
        }
        return out + Math.abs(on * 20 - size * size * 10) / (size * size) * 10;
    }
}
