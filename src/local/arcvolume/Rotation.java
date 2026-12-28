package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Whether there are no animations, one stays, or they all take turns. */
enum Rotation {
    OFF("Off"),
    SINGLE("Single"),
    ORDER("All, in order"),
    RANDOM("All, random");

    /** How long each one stays, and how long the volume has to be left alone, so it never changes halfway through a mix. */
    static final long STAYS_MS = 15 * 60 * 1000, ALONE_MS = 60 * 1000;

    final String title;

    Rotation(String title) { this.title = title; }

    Rotation next() { return values()[(ordinal() + 1) % values().length]; }

    /** Whether they take turns. */
    boolean turns() { return this == ORDER || this == RANDOM; }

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
        Daily daily = Daily.now(c);
        if (daily != null) return new Pour[] {daily.pour};
        Rotation r = load(c);
        Pour now = r.current(c);
        if (!r.turns()) return new Pour[] {now};
        Set<Pour> hidden = hidden(c);
        if (r != RANDOM) upcoming = following(now, hidden);
        else if (upcoming == Pour.NONE || upcoming == now || hidden.contains(upcoming)) upcoming = r.turn(now, hidden, STAYS_MS, ALONE_MS, new Random());
        return new Pour[] {now, upcoming};
    }

    /** The pill is opening, which is the only time the look may change. */
    static void opening(Context c, long alone) {
        if (Daily.on(c)) return; // it keeps one for the whole day
        Rotation r = load(c);
        if (!r.turns()) return;
        SharedPreferences p = Style.prefs(c);
        Pour now = saved(c), next = r.turn(now, hidden(c), System.currentTimeMillis() - p.getLong(Look.key(c, "turnAt"), 0), alone, new Random());
        if (next == now) return;
        if (r == RANDOM && upcoming != Pour.NONE && upcoming != now && !hidden(c).contains(upcoming)) next = upcoming;
        start(c, next);
    }

    /** Gives this look its turn now. */
    static void start(Context c, Pour look) {
        Style.prefs(c).edit().putString(Look.key(c, "turn"), look.name()).putLong(Look.key(c, "turnAt"), System.currentTimeMillis()).apply();
    }

    /** The look to draw now. */
    Pour current(Context c) {
        if (this == OFF) return Pour.NONE;
        if (this == SINGLE) return Pour.load(c);
        Pour now = saved(c);
        Set<Pour> hidden = hidden(c);
        return now != Pour.NONE && !hidden.contains(now) ? now : following(now, hidden);
    }

    private static Pour saved(Context c) {
        try {
            return Pour.valueOf(Style.prefs(c).getString(Look.key(c, "turn"), Pour.NONE.name()));
        } catch (IllegalArgumentException e) {
            return Pour.NONE;
        }
    }

    /** Which rows take turns. */
    enum Rows {
        BOTH("Scenes and pours"),
        SCENES("Only scenes"),
        POURS("Only pours");

        final String title;

        Rows(String title) { this.title = title; }

        boolean has(Pour look) { return this == BOTH || look.in(this == SCENES ? Pour.SCENES : Pour.POURS); }

        static Rows load(Context c) {
            try {
                return valueOf(Style.prefs(c).getString("rows", BOTH.name()));
            } catch (IllegalArgumentException e) {
                return BOTH;
            }
        }

        void save(Context c) { Style.prefs(c).edit().putString("rows", name()).apply(); }

        /** The next one with anything left to show. */
        Rows next(Context c) {
            Rows next = this;
            do next = values()[(next.ordinal() + 1) % values().length]; while (next.empty(c));
            return next;
        }

        private boolean empty(Context c) {
            Set<Pour> out = leftOut(c);
            for (Pour p : all()) if (has(p) && !out.contains(p)) return false;
            return true;
        }
    }

    /** The looks that don't get a turn, on their own or with their whole row. */
    static Set<Pour> hidden(Context c) {
        Set<Pour> hidden = leftOut(c);
        Rows rows = Rows.load(c);
        for (Pour p : all()) if (!rows.has(p)) hidden.add(p);
        return hidden;
    }

    /** The ones left out one by one. */
    private static Set<Pour> leftOut(Context c) {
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
        Set<Pour> hidden = leftOut(c);
        Rows rows = Rows.load(c);
        if (!rows.has(look)) { // its whole row is left out, so this brings that back
            Rows.BOTH.save(c);
            hidden.remove(look);
        } else {
            if (!hidden.remove(look)) hidden.add(look);
            boolean any = false;
            for (Pour p : all()) any |= rows.has(p) && !hidden.contains(p);
            if (!any) return;
        }
        Set<String> names = new HashSet<>();
        for (Pour p : hidden) names.add(p.name());
        Style.prefs(c).edit().putStringSet("hidden", names).apply();
    }

    static Rotation load(Context c) {
        Rotation r;
        try {
            r = valueOf(Style.prefs(c).getString(Look.key(c, "rotation"), SINGLE.name()));
        } catch (IllegalArgumentException e) {
            r = SINGLE;
        }
        return r == SINGLE && Pour.load(c) == Pour.NONE ? OFF : r; // before 2.48 that was the only way to turn them off
    }

    void save(Context c) { Style.prefs(c).edit().putString(Look.key(c, "rotation"), name()).apply(); }
}
