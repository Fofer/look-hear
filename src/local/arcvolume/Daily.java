package local.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Surprise me daily: a theme, a color and sometimes an animation, new every day. The user's own look stays saved underneath. */
final class Daily {
    private static final int NEW_DAY_HOUR = 4; // while nobody's watching
    private static final int CLOCK_SET = 20000; // days since 1970. Before this, the TV doesn't know the time yet
    private static final long DAY_MS = 24 * 60 * 60 * 1000L;

    final Theme theme;
    final Tint tint;
    final Pour pour;

    Daily(Theme theme, Tint tint, Pour pour) {
        this.theme = theme;
        this.tint = tint;
        this.pour = pour;
    }

    static boolean on(Context c) { return Style.prefs(c).getBoolean("daily", false) && !(c instanceof Look); } // an input's own look stays

    /** Off brings back the user's own look, which was never changed. */
    static void turn(Context c, boolean on) {
        Style.prefs(c).edit().putBoolean("daily", on).apply();
        if (on) today(c);
    }

    /** Today's look, or null if this is off. */
    static Daily now(Context c) { return on(c) ? today(c) : null; }

    private static Daily today(Context c) {
        SharedPreferences p = Style.prefs(c);
        Daily last = parse(p.getString("daily_look", ""));
        int today = day(System.currentTimeMillis());
        if (last != null && (today == p.getInt("daily_day", 0) || today < CLOCK_SET)) return last;
        return start(c, last, today, holiday(System.currentTimeMillis(), Locale.getDefault().getCountry(), new Random()));
    }

    /** Swaps today's look for another. */
    static void another(Context c) {
        start(c, parse(Style.prefs(c).getString("daily_look", "")), day(System.currentTimeMillis()), null);
    }

    private static Daily start(Context c, Daily last, int day, Pour special) {
        Style style = Style.load(c);
        Set<Pour> leftOut = Rotation.hidden(c);
        boolean fits = special != null && !leftOut.contains(special) && (special.scene() || style.fill) && (last == null || last.pour != special);
        Daily next = fits ? new Daily(Theme.FILL, Tint.GRAY, special) : pick(last, style, leftOut, new Random());
        Style.prefs(c).edit().putInt("daily_day", day)
                .putString("daily_look", next.theme + " " + next.tint + " " + next.pour).apply();
        return next;
    }

    /** Makes today's look the user's own, and turns this off. */
    static void keep(Context c) {
        Daily now = now(c);
        if (now == null) return;
        now.theme.save(c);
        now.tint.save(c, now.theme);
        Theme.saveLightByDay(c, false);
        (now.pour == Pour.NONE ? Rotation.OFF : Rotation.SINGLE).save(c);
        if (now.pour != Pour.NONE) now.pour.save(c);
        turn(c, false);
    }

    /** Which day it is, counting from 4 in the morning. */
    static int day(long time) {
        Calendar at = Calendar.getInstance();
        at.setTimeInMillis(time);
        long local = time + at.get(Calendar.ZONE_OFFSET) + at.get(Calendar.DST_OFFSET) - NEW_DAY_HOUR * 60 * 60 * 1000L;
        return (int) Math.floorDiv(local, DAY_MS);
    }

    /** How long until the next one, in ms. */
    static long untilNext(long time) {
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(time);
        if (next.get(Calendar.HOUR_OF_DAY) >= NEW_DAY_HOUR) next.add(Calendar.DAY_OF_MONTH, 1);
        next.set(Calendar.HOUR_OF_DAY, NEW_DAY_HOUR);
        next.set(Calendar.MINUTE, 0);
        next.set(Calendar.SECOND, 1);
        return next.getTimeInMillis() - time;
    }

    private static final List<String> SOUTH = java.util.Arrays.asList("AU", "NZ", "ZA", "AR", "CL", "UY", "BR"); // no snow at the end of the year

    /** Something for the time of year, or null: fireworks for New Year and July 4th, holiday lights in December, and snow in winter. */
    static Pour holiday(long time, String country, Random random) {
        Calendar at = Calendar.getInstance();
        at.setTimeInMillis(time - NEW_DAY_HOUR * 60 * 60 * 1000L); // the same day that day() counts
        int month = at.get(Calendar.MONTH) + 1, day = at.get(Calendar.DAY_OF_MONTH);
        if ((month == 12 && day == 31) || (month == 1 && day == 1) || (month == 7 && day == 4 && country.equals("US"))) return Pour.FIREWORKS;
        if (month == 12 && day == 24) return Pour.LIGHTS;
        if (month == 12 && day == 25 && !SOUTH.contains(country)) return Pour.SNOW;
        int chance = random.nextInt(100);
        if (month == 12 && day <= 26 && chance < 35) return Pour.LIGHTS;
        if ((month == 12 || month <= 2) && !SOUTH.contains(country) && chance >= 85) return Pour.SNOW;
        return null;
    }

    /** Something clearly different from the last one, that goes together and shows up with this style. */
    static Daily pick(Daily last, Style style, Set<Pour> leftOut, Random random) {
        List<Daily> moving = new ArrayList<>(), still = new ArrayList<>();
        for (Pour[] row : new Pour[][] {Pour.SCENES, Pour.POURS}) {
            for (Pour p : row) {
                if (leftOut.contains(p) || (last != null && p == last.pour)) continue;
                if (!p.scene() && !style.fill) continue; // these are what the level is made of
                // Fill is the one they all suit. The 8-bit themes would be covered, and a pale one has dark writing.
                List<Tint> colors = new ArrayList<>();
                if (p == Pour.LAVA || p == Pour.COLOR) Collections.addAll(colors, Tint.choices(Theme.FILL));
                else colors.add(Tint.GRAY);
                if (colors.size() > 1) colors.remove(Tint.GRAY);
                moving.add(new Daily(Theme.FILL, colors.get(random.nextInt(colors.size())), p));
            }
        }
        for (Theme t : Theme.values()) {
            if (t == Theme.CONTRAST || (last != null && last.pour == Pour.NONE && t == last.theme)) continue; // that one is for reading, not for fun
            List<Tint> colors = new ArrayList<>();
            Collections.addAll(colors, Tint.choices(t));
            if (!style.fill && t != Theme.LIGHT && t != Theme.POCKET) { // with no level, their colors don't show
                if (t != Theme.BLOCKS && t != Theme.OUTLINE) continue; // and these look plain
                colors = colors.subList(0, 1);
            }
            if (t == Theme.FILL) colors.remove(Tint.GRAY); // no surprise, as it's how the app starts
            still.add(new Daily(t, colors.get(random.nextInt(colors.size())), Pour.NONE));
        }
        List<Daily> from = !moving.isEmpty() && random.nextInt(100) < (style.fill ? 50 : 70) ? moving : still;
        return from.get(random.nextInt(from.size()));
    }

    /** Null if it isn't one, such as from a version that had other looks. */
    private static Daily parse(String saved) {
        String[] parts = saved.split(" ");
        if (parts.length != 3) return null;
        try {
            return new Daily(Theme.valueOf(parts[0]), Tint.valueOf(parts[1]), Pour.valueOf(parts[2]));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Such as "Aquarium" or "Outline, teal". */
    String title() {
        boolean colored = pour == Pour.NONE || pour == Pour.LAVA || pour == Pour.COLOR;
        return (pour == Pour.NONE ? theme.title : pour.title) + (colored ? ", " + tint.name().toLowerCase(Locale.ROOT) : "");
    }
}
