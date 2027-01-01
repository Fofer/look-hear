package local.arcvolume;

/**
 * The icons for Blocks, drawn by hand on its 8-bit grid: one character for each of the frame's cells, # for lit. Made
 * smaller, the smooth ones lose their thin parts, so each has its own.
 */
final class Sprites {
    private Sprites() { }

    private static final String[] ORIGINAL = {
        ".######.",
        "########",
        "###..###",
        "########",
        "##....##",
        "#.####.#",
        "#.####.#",
        "##....##",
        "########",
        ".######.",
    };

    private static final String[] WAVES = {
        ".....#......",
        "....##...#..",
        "...###....#.",
        "######.#...#",
        "######..#..#",
        "######..#..#",
        "######..#..#",
        "######.#...#",
        "...###....#.",
        "....##...#..",
        ".....#......",
    };

    private static final String[] MUTED = {
        ".....#......",
        "....##......",
        "...###......",
        "######.#...#",
        "######..#.#.",
        "######...#..",
        "######..#.#.",
        "######.#...#",
        "...###......",
        "....##......",
        ".....#......",
    };

    private static final String[] SOUNDBAR = {
        ".#############.",
        "##.#.#.#.#.#.##",
        "###############",
        ".#############.",
    };

    private static final String[] PAIR = {
        ".###...###.",
        "##.##.##.##",
        "#####.#####",
        "#...#.#...#",
        "#.#.#.#.#.#",
        "#...#.#...#",
        "#####.#####",
        "#####.#####",
        ".###...###.",
    };

    private static final String[] TV = {
        "#############",
        "#...........#",
        "#...........#",
        "#...........#",
        "#...........#",
        "#...........#",
        "#############",
        ".............",
        "..#########..",
        "..#.#.#.#.#..",
        "..#########..",
    };

    private static final String[] SUB = {
        "..........#####",
        "..........#####",
        "..........#...#",
        "..........#.#.#",
        "..........#...#",
        "..........#####",
        "########..#####",
        "#.#.#.##..#####",
        "########..#####",
    };

    private static final String[] HEADPHONES = {
        "...#######...",
        "..#.......#..",
        ".#.........#.",
        "#...........#",
        "#...........#",
        "#...........#",
        "###.......###",
        "###.......###",
        "###.......###",
        "###.......###",
        ".##.......##.",
    };

    private static final String[] NOTES = {
        "...########",
        "...########",
        "...#......#",
        "...#......#",
        "...#......#",
        "...#......#",
        "...#......#",
        "...#....###",
        ".###...####",
        "####....##.",
        ".##........",
    };

    /** Null for an icon that has none and keeps its smooth look. */
    static String[] of(Icon icon, boolean muted) {
        switch (icon) {
            case ORIGINAL: return ORIGINAL;
            case WAVES: return muted ? MUTED : WAVES;
            case SOUNDBAR: return SOUNDBAR;
            case PAIR: return PAIR;
            case TV: return TV;
            case SUB: return SUB;
            case HEADPHONES: return HEADPHONES;
            case NOTES: return NOTES;
            default: return null;
        }
    }
}
