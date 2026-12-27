package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Whether one look stays, or they all take turns. */
enum Rotation {
    SINGLE("Single"),
    ORDER("All, in order"),
    RANDOM("All, random");

    /** How long each one stays, and how long the volume has to be left alone, so it never changes halfway through a mix. */
    static final long STAYS_MS = 15 * 60 * 1000, ALONE_MS = 60 * 1000;

    final String title;

    Rotation(String title) { this.title = title; }

    Rotation next() { return values()[(ordinal() + 1) % values().length]; }

    /** Every look, in the order they take turns. */
    private static List<Pour> all() {
        List<Pour> all = new ArrayList<>();
        for (Pour p : Pour.SCENES) all.add(p);
        for (Pour p : Pour.POURS) all.add(p);
        return all;
    }

    /** The one after this that isn't hidden, or NONE if they all are. */
    static Pour following(Pour now, Set<Pour> hidden) {
        List<Pour> all = all();
        int from = all.indexOf(now); // -1 starts with the first
        for (int i = 1; i <= all.size(); i++) {
            Pour p = all.get((from + i) % all.size());
            if (!hidden.contains(p)) return p;
        }
        return Pour.NONE;
    }

    /** What to show when the pill opens, given how long this one has had and how long the volume has been left alone. */
    Pour turn(Pour now, Set<Pour> hidden, long had, long alone, Random random) {
        boolean usable = all().contains(now) && !hidden.contains(now);
        // The clock can go back, such as when the TV first gets the time.
        if (usable && had >= 0 && (had < STAYS_MS || alone < ALONE_MS)) return now;
        if (this != RANDOM) return following(now, hidden);
        List<Pour> others = all();
        others.removeAll(hidden);
        if (others.size() > 1) others.remove(now); // never the same one twice in a row
        return others.isEmpty() ? Pour.NONE : others.get(random.nextInt(others.size()));
    }

    private static Pour upcoming = Pour.NONE; // picked early, so it can be ready

    /** The look to draw now, and the one after it if they take turns. */
    static Pour[] comingUp(Context c) {
        Rotation r = load(c);
        Pour now = r.current(c);
        if (r == SINGLE) return new Pour[] {now};
        Set<Pour> hidden = hidden(c);
        if (r != RANDOM) upcoming = following(now, hidden);
        else if (upcoming == Pour.NONE || upcoming == now || hidden.contains(upcoming)) upcoming = r.turn(now, hidden, STAYS_MS, ALONE_MS, new Random());
        return new Pour[] {now, upcoming};
    }

    /** The pill is opening, which is the only time the look may change. */
    static void opening(Context c, long alone) {
        Rotation r = load(c);
        if (r == SINGLE) return;
        SharedPreferences p = Style.prefs(c);
        Pour now = saved(c), next = r.turn(now, hidden(c), System.currentTimeMillis() - p.getLong("turnAt", 0), alone, new Random());
        if (next == now) return;
        if (r == RANDOM && upcoming != Pour.NONE && upcoming != now && !hidden(c).contains(upcoming)) next = upcoming;
        start(c, next);
    }

    /** Gives this look its turn now. */
    static void start(Context c, Pour look) {
        Style.prefs(c).edit().putString("turn", look.name()).putLong("turnAt", System.currentTimeMillis()).apply();
    }

    /** The look to draw now. */
    Pour current(Context c) {
        if (this == SINGLE) return Pour.load(c);
        Pour now = saved(c);
        Set<Pour> hidden = hidden(c);
        return now != Pour.NONE && !hidden.contains(now) ? now : following(now, hidden);
    }

    private static Pour saved(Context c) {
        try {
            return Pour.valueOf(Style.prefs(c).getString("turn", Pour.NONE.name()));
        } catch (IllegalArgumentException e) {
            return Pour.NONE;
        }
    }

    /** The looks that don't get a turn. */
    static Set<Pour> hidden(Context c) {
        Set<Pour> hidden = EnumSet.noneOf(Pour.class);
        for (String name : Style.prefs(c).getStringSet("hidden", new HashSet<String>())) {
            try {
                hidden.add(Pour.valueOf(name));
            } catch (IllegalArgumentException e) {
                // from a version that had more of them
            }
        }
        return hidden;
    }

    /** Hides a look or brings it back. The last one can't be hidden. */
    static void toggleHidden(Context c, Pour look) {
        Set<Pour> hidden = hidden(c);
        if (!hidden.remove(look)) hidden.add(look);
        if (hidden.size() >= all().size()) return;
        Set<String> names = new HashSet<>();
        for (Pour p : hidden) names.add(p.name());
        Style.prefs(c).edit().putStringSet("hidden", names).apply();
    }

    static Rotation load(Context c) {
        try {
            return valueOf(Style.prefs(c).getString("rotation", SINGLE.name()));
        } catch (IllegalArgumentException e) {
            return SINGLE;
        }
    }

    void save(Context c) { Style.prefs(c).edit().putString("rotation", name()).apply(); }

    /** One pill, an arrow, or crossing arrows. */
    static class Thumbnail extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private Rotation rotation = SINGLE;

        Thumbnail(Context context) { super(context); }

        void set(Rotation rotation) {
            this.rotation = rotation;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density;
            paint.setColor(Theme.FILL.ink);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.save();
            canvas.translate(getWidth() / 2f, getHeight() / 2f);
            canvas.scale(dp, dp);
            paint.setStrokeWidth(1.6f);
            path.reset();
            if (rotation == SINGLE) {
                path.addRoundRect(-4, -8, 4, 8, 4, 4, Path.Direction.CW);
            } else if (rotation == ORDER) {
                path.moveTo(-12, 0);
                path.lineTo(12, 0);
                head(12, 0);
            } else {
                for (int side = -1; side <= 1; side += 2) {
                    path.moveTo(-12, 5 * side);
                    path.lineTo(-7, 5 * side);
                    path.lineTo(5, -5 * side);
                    path.lineTo(12, -5 * side);
                    head(12, -5 * side);
                }
            }
            canvas.drawPath(path, paint);
            canvas.restore(); // the rim is drawn after this
        }

        private void head(float x, float y) {
            path.moveTo(x - 3.5f, y - 3.5f);
            path.lineTo(x, y);
            path.lineTo(x - 3.5f, y + 3.5f);
        }
    }
}
