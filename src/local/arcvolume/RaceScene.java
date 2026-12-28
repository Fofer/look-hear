package local.arcvolume;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** An 8-bit race car, seen from above: the louder, the further up the road and the faster. Muting it ends in one of ten crashes, each with something to cause it. */
final class RaceScene extends Sketch {
    private static final int BLACK = 0xFF0B0C14, CREAM = 0xFFE9E4D4, GRASS = 0xFF2F7D4F, BLADE = 0xFF4C9A6B, TAR = 0xFF3B3F4C,
            ORANGE = 0xFFFF8A3D, PAINT = 0xFFC9CCD6, YELLOW = 0xFFFFD23F;
    private static final String[] CAR = {"...bbb...", "kk.bwb.kk", "kkbbwbbkk", "kk.bwb.kk", "...bwb...", "..blwlb..",
            "..bkkkb..", "..bkkkb..", "kkbbwbbkk", "kkbbwbbkk", "kk.bwb.kk", ".bbbbbbb."};
    // A wheel is gone, its nose is crumpled, and it's scorched.
    private static final String[] WRECK = {".........", "...db....", "...dwb.kk", "kkbdwbbkk", "kkbbdb.kk", "...dwd...",
            "..ddkbb..", "..bkkkd..", "..bdwdbkk", "..bddbbkk", "...dwd.kk", ".bbbd.bb."};
    private static final String[] BELLY = {"...ddd...", "kk.ddd.kk", "kkgdddgkk", "kk.dgd.kk", "...dgd...", "..ddgdd..",
            "..ddgdd..", "..ddgdd..", "kkgggggkk", "kkgdddgkk", "kk.dgd.kk", ".ddddddd."}; // from below
    private static final String[] BARE = {"...bbb...", "...bwb...", "..gbwbg..", "...bwb...", "...bwb...", "..blwlb..",
            "..bkkkb..", "..bkkkb..", "..gbwbg..", "..gbwbg..", "...bwb...", ".bbbdbb.."}; // without its wheels
    private static final int SPIN = 0, ROLL = 1, FLIP = 2, PINBALL = 3, BLOWOUT = 4, TIRES = 5, APART = 6,
            OIL = 7, SPLIT = 8, BIRD = 9, CRASHES = 10;
    private static final float[] LASTS = {0.85f, 0.95f, 0.95f, 1.1f, 1.05f, 0.85f, 1, 0.9f, 1, 0.95f}; // seconds from the hit until it stops
    private static final float HALF = 6, LEAD = 0.55f, NEARS = 50; // units, how long what causes it is in sight, and how fast that nears
    private static final String[] ROCK = {".sss.", "sssst", "ssstt", ".ttt."},
            BRANCH = {"....n.......n.", "..n..n...n.n..", "oooooooooooooo", "nnnnnnnnnnnnnn", "...n....n.....", "..n......n...."},
            POST = {".rr.", ".ww.", ".rr.", ".ww.", ".rr.", "kkkk"},
            TREE = {"...eee...", ".eefeeee.", "eeffeeeee", "eefeeefee", "eeeeeffeE", "eeeefeeEE", ".eeeeeEE.", "..EeeEE.."},
            WINGS_UP = {"gw.......wg", ".www...www.", "..wwwwwww..", "....www....", ".....a....."},
            WINGS_DOWN = {"....www....", "..wwwwwww..", ".www.w.www.", "gw...a...wg"},
            HOLE = {"...cccc...", ".ccKKKKcc.", "ccKKKKKKc.", "cKKKKKKKcc", ".cKKKKKKKc", ".ccKKKKKcc", "..cccKKcc.", "....ccc..."},
            OILY = {"...KKKK.....", ".KKvvKKKKK..", "KKvKKKKuuKK.", "KKKKKhhKKuKK", ".KKuhKKKvKKK", "..KKKKKvvKK.", "....KKKKK..."};
    private static final int[] BITS = {YELLOW, ORANGE, BLACK, 0xFFFFF3D6, 0xFF8A5A34, 0xFF5FB37C};
    private static final int TIRE = 2, WOOD = 4, LEAF = 5;
    private static final List<Integer> deck = new ArrayList<>(); // every crash has its turn before any comes again
    private static int before = -1;
    private final Path outline = new Path(), rim = new Path(), inside = new Path();
    private final Bitmap car = picture(CAR), wreck = picture(WRECK), belly = picture(BELLY), bare = picture(BARE),
            loose = picture(without(CAR)), rival = picture(repainted(CAR));
    private final Paint hard = new Paint(); // no smoothing, even when it's turned
    private final float[][] smoke = new float[10][5]; // x, y, age, how long it lasts, and its shade
    private float road, speed; // how far and how fast it goes by
    private float over = -1, spot, back = 1; // seconds since it was muted, where it was then, and driving up again after
    private float wait;
    private float lane, aim, drift, steer; // how far it is from the middle, where it's headed, how fast, and when it changes its mind
    private float propX, propY; // where the cause of it is
    private boolean struck;
    private int crash, side = 1, hits; // which one, which way it goes, and how much of it has happened
    private float rest, turned; // where it ends up, and at what angle
    private final float[][] bits = new float[36][8]; // x, y, their speeds, age, how long they last, color and size

    RaceScene(float dp, int high) {
        super(dp, high, 24, 1);
        every = 0; // as smooth as the TV can
        Pixels.pill(outline, W, H, 0, 1);
        Pixels.pill(rim, W, H, 1, 1);
        Pixels.pill(inside, W, H, 2, 1);
        for (float[] s : smoke) s[2] = 9;
        for (float[] b : bits) b[4] = 9;
        lane = aim = between(-0.8f, 0.8f);
    }

    /** The next crash, never the same one twice in a row. */
    private int deal() {
        if (deck.isEmpty()) {
            for (int i = 0; i < CRASHES; i++) deck.add(i);
            Collections.shuffle(deck, random);
            if (deck.get(CRASHES - 1) == before) Collections.swap(deck, 0, CRASHES - 1);
        }
        return before = deck.remove(deck.size() - 1);
    }

    private static int color(char c) {
        switch (c) {
            case 'b': return 0xFF19B5C9;
            case 'd': return 0xFF14525E;
            case 'l': return 0xFF8FF0F5;
            case 'k': return 0xFF11131C;
            case 'g': return 0xFF6D7280;
            case 'w': return 0xFFFFF3D6;
            case 'r': return 0xFFE0463C;
            case 'p': return 0xFFFFB4A2;
            case 's': return 0xFFA9ADB8;
            case 't': return 0xFF6F7482;
            case 'o': return 0xFF8A5A34;
            case 'n': return 0xFF5C3A20;
            case 'a': return ORANGE;
            case 'c': return 0xFF8B7A66;
            case 'K': return 0xFF08090E;
            case 'v': return 0xFF8A5BD0;
            case 'u': return 0xFF2FA3C4;
            case 'h': return 0xFF3FBF7F;
            case 'e': return 0xFF1C5935;
            case 'E': return 0xFF123D25;
            case 'f': return 0xFF5FB37C;
            default: return 0;
        }
    }

    /** The same car without its front left wheel. */
    private static String[] without(String[] rows) {
        rows = rows.clone();
        for (int j = 1; j < 4; j++) rows[j] = ".." + rows[j].substring(2);
        return rows;
    }

    /** Another driver's car. */
    private static String[] repainted(String[] rows) {
        rows = rows.clone();
        for (int j = 0; j < rows.length; j++) rows[j] = rows[j].replace('b', 'r').replace('l', 'p');
        return rows;
    }

    private static Bitmap picture(String[] rows) {
        Bitmap b = Bitmap.createBitmap(9, 12, Bitmap.Config.ARGB_8888);
        for (int j = 0; j < 12; j++) {
            for (int i = 0; i < 9; i++) {
                int color = color(rows[j].charAt(i));
                if (color != 0) b.setPixel(i, j, color);
            }
        }
        return b;
    }

    /** For the settings: the car from the side of the road, driving right. */
    static void picture(Canvas c, int w, int h) {
        Paint p = new Paint();
        float unit = h / 17f, wide = w / unit;
        c.save();
        c.scale(unit, unit);
        p.setColor(GRASS);
        c.drawRect(0, 0, wide, 17, p);
        p.setColor(TAR);
        c.drawRect(0, 2, wide, 15, p);
        for (float x = 0; x < wide; x += 4) {
            p.setColor(x % 8 == 0 ? ORANGE : 0xFFF6F1E2);
            c.drawRect(x, 1, x + 4, 2, p);
            c.drawRect(x, 15, x + 4, 16, p);
        }
        p.setColor(PAINT);
        for (float x = 1; x < wide; x += 10) c.drawRect(x, 8, x + 5, 9, p);
        float x = Math.round(wide / 2);
        p.setColor(YELLOW);
        c.drawRect(x - 9, 7, x - 6, 8, p);
        c.drawRect(x - 9, 9, x - 6, 10, p);
        c.rotate(90, x, 8.5f);
        c.drawBitmap(picture(CAR), x - 4.5f, 2.5f, null);
        c.restore();
    }

    @Override float step(float shown, float target, float time) {
        if (muted) return shown; // it crashes from where it was
        float left = target - shown, by = (0.4f + 14 * Math.abs(left)) * time;
        return Math.abs(left) <= by ? target : shown + Math.signum(left) * by;
    }

    @Override void start(float level) { spot = muted ? 0.45f : level; } // there's no telling where it was

    @Override void sketch(Canvas c, float level, float dt) {
        float bottom = H - foot / PillView.WIDTH_DP * W - HALF - 1;
        float top = Math.min(bottom, clear / PillView.WIDTH_DP * W + HALF + 1);
        if (!muted) {
            if (over >= 0) { // it's towed away, and a new one drives up
                over = -1;
                back = 0;
                for (float[] s : smoke) s[2] = 9;
                for (float[] b : bits) b[4] = 9;
                lane = aim = between(-0.8f, 0.8f);
                drift = 0;
            }
            steer(Math.min(dt, 0.05f));
            back = Math.min(1, back + dt / 0.35f);
            spot = level;
        } else {
            if (over < 0) {
                crash = deal();
                side = random.nextBoolean() ? 1 : -1;
                hits = 0;
                struck = false;
                rest = between(-1, 1);
                turned = 90 + 15 * random.nextInt(4);
            }
            over = over < 0 ? 0 : over + dt;
        }
        float fast = muted ? over < LEAD ? NEARS : 0 : 12 + 38 * level + 30 * up;
        speed += (fast - speed) * (1 - fade(muted && over >= LEAD ? 3.5f : 9, dt));
        road = (road + speed * dt) % 1200; // every stripe fits into that

        c.drawPath(outline, fill(BLACK));
        c.drawPath(rim, fill(CREAM));
        c.save();
        c.clipPath(inside);
        road(c);
        if (muted) crash(c, mix(bottom, top, spot), bottom, dt);
        else drive(c, mix(bottom, top, level) + (bottom + 14 - mix(bottom, top, level)) * (1 - back) * (1 - back));
        c.restore();
    }

    private void road(Canvas c) {
        float off = (float) Math.floor(road);
        c.drawRect(0, 0, W, H, fill(GRASS));
        c.drawRect(5, 0, 19, H, fill(TAR));
        c.drawRect(5, 0, 6, H, fill(0xFFCFCABD));
        c.drawRect(18, 0, 19, H, fill(0xFFCFCABD));
        for (float y = off % 24 - 24; y < H; y += 24) {
            c.drawRect(5, y, 6, y + 12, fill(0xFFC98B62));
            c.drawRect(18, y, 19, y + 12, fill(0xFFC98B62));
        }
        for (float y = off % 24 - 24; y < H; y += 24) {
            c.drawRect(3, y, 4, y + 2, fill(BLADE));
            c.drawRect(20, y + 11, 21, y + 13, fill(BLADE));
        }
        float from = clear / PillView.WIDTH_DP * W; // not under the number
        for (float y = off % 24 - 24; y < H; y += 24) if (y >= from) c.drawRect(11.5f, y, 12.5f, y + 5, fill(0xFF595E6D));
    }

    /** Nobody drives in a straight line: it shifts a little now and then, and eases over to it. */
    private void steer(float dt) {
        if ((steer -= dt) <= 0) {
            float to = between(-1.2f, 1.2f);
            aim = Math.abs(to - aim) < 0.6f ? to > 0 ? to - 1.2f : to + 1.2f : to; // far enough to see
            steer = between(0.9f, 2.4f);
        }
        drift += ((aim - lane) * 14 - 7 * drift) * dt;
        lane += drift * dt;
    }

    private void drive(Canvas c, float y) {
        if ((int) (clock * 18) % 2 == 0) { // the exhaust
            float long_ = up > 0.35f ? 4 : 1;
            float x = Math.round((W / 2 + lane) * 4) / 4f;
            c.drawRect(x - 2, y + HALF, x - 1, y + HALF + long_, fill(up > 0.35f ? ORANGE : YELLOW));
            c.drawRect(x + 1, y + HALF, x + 2, y + HALF + long_, fill(up > 0.35f ? ORANGE : YELLOW));
        }
        put(c, car, W / 2 + lane, y, Math.max(-5, Math.min(5, 2.2f * drift))); // it points where it's going
    }

    /** Something happens on the road, it comes to grief, and it stays at the bottom as a smoking wreck. */
    private void crash(Canvas c, float from, float bottom, float dt) {
        if (over < LEAD) {
            cause(c, from, over / LEAD, dt);
            bits(c, dt);
            return;
        }
        if (!struck) {
            struck = true;
            hit(from);
        }
        propY += speed * dt;
        float after = over - LEAD, part = Math.min(1, after / LASTS[crash]), end = W / 2 + rest;
        if (part >= 1) {
            wreck(c, end, bottom, after - LASTS[crash], dt);
            return;
        }
        float x = mix(W / 2 + lane, end, part), y = mix(from, bottom, part * part);
        float slows = part * (2 - part);
        prop(c, 1);
        switch (crash) {
            case SPIN: // all the way down the road
                puffs(x, y, 0.05f, 0.4f, dt);
                smoke(c, dt);
                put(c, car, x + 4 * side * sin(part * Math.PI * 3) * (1 - part), y, side * steps(slows * (360 + turned)));
                break;
            case ROLL: { // over its side, again and again
                float way = (float) Math.cos(slows * Math.PI * 5);
                puffs(x, y + 3, 0.07f, 0.4f, dt);
                smoke(c, dt);
                if (hits < (int) (slows * 5)) {
                    hits++;
                    sparks(x, y, 4, 24);
                }
                put(c, way > 0 ? car : belly, x + 2.5f * side * sin(part * Math.PI), y, side * steps(75 * slows), Math.max(0.2f, Math.abs(way)), 1);
                break;
            }
            case FLIP: { // up in the air, tail over nose
                float up = sin(part * Math.PI), way = (float) Math.cos(part * Math.PI * 4), size = 1 + 0.55f * up;
                y = mix(from, bottom, part) - 5 * up;
                c.drawRect(x - 4 + 3 * up, y - 4 + 9 * up, x + 4 + 3 * up, y + 4 + 9 * up, fill(alpha(0.45f - 0.2f * up, BLACK))); // its shadow
                put(c, way > 0 ? car : belly, x, y, side * 20 * part, size, size * Math.max(0.2f, Math.abs(way)));
                break;
            }
            case PINBALL: { // from curb to curb
                float[] when = {0, 0.16f, 0.4f, 0.68f, 1}, where = {lane, 3.6f * side, -3.6f * side, 3 * side, rest};
                int leg = 0;
                while (leg < 3 && part >= when[leg + 1]) leg++;
                if (hits < leg) {
                    hits = leg;
                    sparks(W / 2 + where[leg] + 4.5f * Math.signum(where[leg]), y, 9, 40);
                }
                float along = (part - when[leg]) / (when[leg + 1] - when[leg]);
                x = W / 2 + mix(where[leg], where[leg + 1], along);
                puffs(x, y, 0.08f, 0.4f, dt);
                smoke(c, dt);
                put(c, car, x, y, leg == 3 ? side * steps(mix(-30, turned, along)) : 30 * Math.signum(where[leg + 1] - where[leg]));
                put(c, rival, W / 2 - 7 * side, from - 6 - 95 * after, 0); // and it's gone
                break;
            }
            case BLOWOUT: { // what's left rolls back in flames
                y = mix(from, bottom, part * part * (3 - 2 * part)) - 4 * sin(Math.min(1, part * 3) * Math.PI);
                puffs(x, y - 3, 0.04f, 0.7f, dt);
                smoke(c, dt);
                put(c, wreck, x, y, side * 25 * sin(part * Math.PI * 2.5));
                flames(c, x, y, 5);
                float blast = after / 0.3f;
                if (blast < 1) {
                    ball(c, W / 2 + lane, from, 4 + 7 * blast, alpha(1.4f - blast, ORANGE));
                    ball(c, W / 2 + lane, from, 3 + 4 * blast, alpha(1.4f - blast, YELLOW));
                    ball(c, W / 2 + lane, from, 4 * (1 - blast), 0xFFFFF3D6);
                }
                break;
            }
            case TIRES: case BIRD: // it's thrown back from the side of the road
                puffs(x, y, 0.06f, 0.4f, dt);
                smoke(c, dt);
                put(c, car, x, y, steps(mix(24 * side, -side * turned, slows)), 1, 0.85f);
                break;
            case OIL: { // it slides, and ends up sideways
                float ease = part * part * (3 - 2 * part);
                if (part > 0.2f) puffs(x, y, 0.06f, 0.4f, dt);
                smoke(c, dt);
                put(c, car, x + 3 * side * sin(part * Math.PI * 2) * (1 - part * 0.5f), y, side * (90 * ease + 40 * sin(part * Math.PI * 2) * (1 - part)));
                break;
            }
            case SPLIT: // in two
                puffs(x, y, 0.07f, 0.4f, dt);
                smoke(c, dt);
                halves(c, from, bottom, part);
                break;
            default: // the other wheels go too, and it scrapes along without them
                if ((wait -= dt) <= 0) {
                    wait = 0.05f;
                    sparks(x + between(-3, 3), y + HALF, 2, 26);
                }
                put(c, bare, x + 0.8f * sin(part * 40) * (1 - part), y, side * steps(slows * (turned - 90)));
                wheels(c, from, bottom, part);
        }
        bits(c, dt);
    }

    /** What makes it crash comes into sight, with the car still driving. Near goes from 0 to 1, when it hits. */
    private void cause(Canvas c, float from, float near, float dt) {
        float x = W / 2 + lane, turn = 0, soon = Math.min(1, near / 0.6f), ease = soon * (2 - soon), late = Math.max(0, (near - 0.35f) / 0.65f);
        Bitmap as = car;
        float to = from - HALF; // where they meet
        propX = x;
        switch (crash) {
            case SPIN: propX = mix(W / 2 + 15 * side, x + 3.5f * side, ease); to -= 1; break; // it rolls onto the road
            case ROLL: propX = mix(W / 2 + 20 * side, W / 2, ease); to -= 2; break;
            case FLIP: to += 1; break;
            case OIL: propX = W / 2 + 0.5f; to += 4; break;
            case SPLIT: to -= 1; break;
            case TIRES: // it goes off the road by itself
                propX = W / 2 + 8.5f * side;
                to -= 3;
                x = mix(x, W / 2 + 6 * side, near * near);
                turn = 24 * side * sin(near * Math.PI / 2);
                break;
            case BIRD: // it gets out of its way
                propX = W / 2 + 9.5f * side;
                to -= 3;
                x = mix(x, W / 2 + 6 * side, late * late);
                turn = 24 * side * late;
                break;
            case BLOWOUT: // it's running hot
                puffs(x, from + 4, 0.03f, 0.8f, dt);
                x += (int) (clock * 30) % 2 == 0 ? 0.3f : -0.3f;
                break;
            case APART:
                if (near > 0.2f) {
                    as = loose;
                    turn = -side * 6 + 4 * sin(near * 40);
                    if ((wait -= dt) <= 0) {
                        wait = 0.05f;
                        sparks(x - 4 * side, from - 3, 2, 24);
                    }
                }
                break;
            default:
        }
        propY = to - NEARS * LEAD * (1 - near);
        prop(c, ease);
        put(c, as, x, from, turn, side, 1);
        smoke(c, dt);
        if (crash == APART && near > 0.2f) tire(c, x - side * (4 + 5 * near), from - 3 - 22 * (near - 0.2f)); // one gets away
        if (crash == BLOWOUT && near > 0.4f) flames(c, x, from + 4, 3);
        if (crash == PINBALL) put(c, rival, W / 2 - side * mix(8.5f, 7, near), from + 34 * (1 - near) * (1 - near) - 6 * near, 0); // from behind
        if (crash == BIRD) {
            String[] wings = (int) (clock * 9) % 2 == 0 ? WINGS_UP : WINGS_DOWN;
            art(c, wings, W / 2 + side * (15 - 34 * near), from - 13 + 2 * sin(near * 9));
        }
        if (crash == TIRES || crash == BIRD) if (near > 0.9f) lane = x - W / 2;
    }

    /** The moment it hits, or breaks. */
    private void hit(float from) {
        float x = W / 2 + lane;
        switch (crash) {
            case SPIN: sparks(propX, propY, 7, 34); break;
            case ROLL:
                sparks(x, from - HALF, 4, 30);
                for (int i = 0; i < 10; i++) toss(W / 2 + between(-6, 6), propY, between(-26, 26), between(-34, 14), between(0.4f, 0.8f), WOOD, i % 2 + 1);
                break;
            case FLIP: sparks(x, from - HALF, 5, 30); break;
            case PINBALL: sparks(x - 4.5f * side, from - 2, 9, 36); break;
            case BLOWOUT: sparks(x, from, 16, 55); break;
            case TIRES:
                sparks(propX, propY, 5, 36);
                for (int i = 0; i < 6; i++) toss(propX, propY, -side * between(-8, 30), between(-45, 5), between(0.7f, 1.3f), TIRE, 3);
                break;
            case BIRD: for (int i = 0; i < 12; i++) toss(propX, propY + 3, -side * between(-12, 26), between(-24, 24), between(0.4f, 0.9f), LEAF, i % 2 + 1); break;
            case APART: sparks(x, from, 9, 36); break;
            case SPLIT: sparks(x, from - HALF, 10, 40); break;
            default:
        }
    }

    /** What caused it, as far as it lies on the road or beside it. */
    private void prop(Canvas c, float size) {
        switch (crash) {
            case SPIN: art(c, ROCK, propX, propY); break;
            case ROLL: if (!struck) art(c, BRANCH, propX, propY); break;
            case FLIP: if (size > 0.4f) art(c, HOLE, propX, propY); break;
            case TIRES:
                if (struck) break;
                for (int i = 0; i < 6; i++) tire(c, propX + 3 * (i % 2) - 1.5f, propY - 3 * (i / 2) + 3);
                break;
            case OIL: if (size > 0.4f) art(c, OILY, propX, propY); break;
            case SPLIT: art(c, POST, propX, propY); break;
            case BIRD: art(c, TREE, propX, propY); break;
            default:
        }
    }

    /** A small picture around this point. */
    private void art(Canvas c, String[] rows, float x, float y) {
        x = (float) Math.floor(x - rows[0].length() / 2f + 0.5f);
        y = (float) Math.floor(y - rows.length / 2f + 0.5f);
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                int color = color(rows[j].charAt(i));
                if (color != 0) c.drawRect(x + i, y + j, x + i + 1, y + j + 1, fill(color));
            }
        }
    }

    /** What's left of it, this long after it stopped. */
    private void wreck(Canvas c, float x, float bottom, float since, float dt) {
        if (hits >= 0) {
            hits = -1;
            speed = 0;
            sparks(x, bottom, 14, crash == BLOWOUT ? 30 : 48);
        }
        float at = x + (since < 0.3f ? (int) (since * 30) % 2 == 0 ? 1 : -1 : 0);
        prop(c, 1);
        if (crash == APART) wheels(c, bottom, bottom, 1);
        switch (crash) {
            case ROLL: put(c, belly, at, bottom, side * 75); break; // upside down
            case FLIP: put(c, wreck, at, bottom, side * 20); break;
            case BLOWOUT: put(c, wreck, at, bottom, side * 25); break;
            case TIRES:
                put(c, wreck, at, bottom, -side * steps(turned));
                tire(c, W / 2 - 6 * side, bottom - 7);
                tire(c, W / 2 + 7 * side, bottom + 4);
                break;
            case OIL: put(c, wreck, at, bottom, side * 90); break;
            case SPLIT: halves(c, bottom, bottom, 1); break;
            case BIRD: put(c, wreck, at, bottom, -side * steps(turned)); break;
            case APART: put(c, bare, at, bottom, side * steps(turned - 90)); break;
            default: put(c, wreck, at, bottom, side * steps(turned));
        }
        flames(c, x, bottom, crash == BLOWOUT ? 6 : crash == APART ? 2 : 3);
        puffs(x, bottom - 3, crash == BLOWOUT ? 0.12f : 0.2f, 1.5f, dt);
        smoke(c, dt);
        bits(c, dt);
    }

    /** Turns in steps, as games did it then. */
    private static float steps(float angle) { return 15 * Math.round(angle / 15); }

    /** One more rolls away, and two stop beside it. */
    private void wheels(Canvas c, float from, float bottom, float part) {
        float ease = part * (2 - part);
        if (part < 1) {
            tire(c, W / 2 + 4 + 2 * part, mix(from + 4, bottom + 40, part));
        }
        tire(c, mix(W / 2 - 4 * side, W / 2 - 7.5f * side, ease), mix(from + 4, bottom - 6, ease) - 5 * sin(part * Math.PI));
        tire(c, mix(W / 2 + 4 * side, W / 2 + 7.5f * side, ease), mix(from - 3, bottom + 3, part * part));
    }

    /** The front goes one way, and the back the other. */
    private void halves(Canvas c, float from, float bottom, float part) {
        float ease = part * (2 - part), x = W / 2 + lane * (1 - part);
        half(c, true, x - 3 * side * ease, mix(from - 3, bottom - 4, part * part), -side * steps(ease * 420));
        half(c, false, x + 3 * side * ease, mix(from + 3, bottom + 3, part), side * steps(ease * 210));
    }

    private void half(Canvas c, boolean front, float x, float y, float turned) {
        c.save();
        c.translate(Math.round(x * 4) / 4f, Math.round(y * 4) / 4f);
        c.rotate(turned);
        c.clipRect(-4.5f, -3, 4.5f, 3);
        box.set(-4.5f, front ? -3 : -9, 4.5f, front ? 9 : 3);
        c.drawBitmap(car, null, box, hard);
        c.restore();
    }

    private void tire(Canvas c, float x, float y) {
        x = (float) Math.floor(x);
        y = (float) Math.floor(y);
        c.drawRect(x - 1, y - 1, x + 2, y + 2, fill(BLACK));
        c.drawRect(x, y, x + 1, y + 1, fill(PAINT));
    }

    /** A round blast, in squares. */
    private void ball(Canvas c, float x, float y, float r, int color) {
        x = (float) Math.floor(x);
        y = (float) Math.floor(y);
        for (int j = (int) -r; j <= r; j++) {
            float half = (float) Math.floor(Math.sqrt(r * r - j * j));
            c.drawRect(x - half, y + j, x + half + 1, y + j + 1, fill(color));
        }
    }

    private void flames(Canvas c, float x, float y, int tall) {
        x = (float) Math.floor(x);
        for (int i = 0; i < 3; i++) {
            float high = 1 + (int) (tall * noise(clock * 2.5f + i * 0.31f, 0.4f));
            c.drawRect(x - 2 + 2 * i, y - 1 - high, x - 1 + 2 * i, y, fill(i == 1 ? YELLOW : ORANGE));
        }
    }

    private void sparks(float x, float y, int many, float fast) {
        for (int i = 0; i < many; i++) {
            double way = between(0, (float) (2 * Math.PI));
            float v = fast * between(0.4f, 1);
            toss(x, y, v * (float) Math.cos(way), v * (float) Math.sin(way), between(0.2f, 0.45f), i % 3 == 0 ? 3 : i % 3 - 1, many > 9 ? 2 : 1);
        }
    }

    private void toss(float x, float y, float right, float down, float last, int kind, float size) {
        for (float[] b : bits) {
            if (b[4] < b[5]) continue;
            b[0] = x;
            b[1] = y;
            b[2] = right;
            b[3] = down;
            b[4] = 0;
            b[5] = last;
            b[6] = kind;
            b[7] = size;
            return;
        }
    }

    private void bits(Canvas c, float dt) {
        for (float[] b : bits) {
            if (b[4] >= b[5]) continue;
            b[4] += dt;
            b[0] += b[2] * dt;
            b[1] += b[3] * dt;
            if (b[6] == TIRE) {
                b[3] += 60 * dt; // tires fall back down
                tire(c, b[0], b[1]);
                continue;
            }
            float x = (float) Math.floor(b[0]), y = (float) Math.floor(b[1]);
            c.drawRect(x, y, x + b[7], y + b[7], fill(BITS[(int) b[6]]));
        }
    }

    private void puffs(float x, float y, float often, float last, float dt) {
        if ((wait -= dt) > 0) return;
        wait = often;
        for (float[] s : smoke) {
            if (s[2] < s[3]) continue;
            s[0] = x + between(-2, 1);
            s[1] = y;
            s[2] = 0;
            s[3] = last;
            s[4] = random.nextInt(3);
            return;
        }
    }

    private void smoke(Canvas c, float dt) {
        for (float[] s : smoke) {
            if (s[2] >= s[3]) continue;
            s[2] += dt;
            s[1] -= 13 * dt;
            float size = 1 + (int) (3 * Math.min(0.99f, s[2] / s[3])), x = (float) Math.floor(s[0]), y = (float) Math.floor(s[1]);
            c.drawRect(x, y, x + size, y + size, fill(alpha(0.85f - 0.6f * s[2] / s[3], s[4] == 0 ? 0xFF8A8F9C : s[4] == 1 ? 0xFFB4B8C2 : 0xFF6D7280)));
        }
    }

    private void put(Canvas c, Bitmap b, float x, float y, float turned) { put(c, b, x, y, turned, 1, 1); }

    private void put(Canvas c, Bitmap b, float x, float y, float turned, float wide, float tall) {
        c.save();
        c.translate(Math.round(x * 4) / 4f, Math.round(y * 4) / 4f); // on the TV's pixels
        c.rotate(turned);
        c.scale(wide, tall);
        box.set(-4.5f, -HALF, 4.5f, HALF);
        c.drawBitmap(b, null, box, hard);
        c.restore();
    }
}
