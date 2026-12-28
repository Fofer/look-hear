package local.arcvolume;

import java.util.Calendar;

/** Part of the day, in whole hours from 0 to 23. It can go past midnight. */
final class Hours {
    final int from, until;

    Hours(int from, int until) {
        this.from = from;
        this.until = until;
    }

    boolean now() { return has(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)); }

    boolean has(int hour) { return from < until ? hour >= from && hour < until : hour >= from || hour < until; }

    /** With the start or the end this many hours later. They're never the same, as that would say nothing. */
    Hours move(boolean start, int by) {
        int f = start ? Math.floorMod(from + by, 24) : from, u = start ? until : Math.floorMod(until + by, 24);
        return f == u ? new Hours(f, u).move(start, by) : new Hours(f, u);
    }

    static String name(int hour) {
        return hour == 0 ? "midnight" : hour == 12 ? "noon" : (hour % 12) + (hour < 12 ? " am" : " pm");
    }

    @Override public String toString() { return name(from) + " \u2013 " + name(until); }
}
