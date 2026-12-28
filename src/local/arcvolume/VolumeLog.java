package local.arcvolume;

import android.os.SystemClock;
import java.util.ArrayDeque;
import java.util.Locale;

/**
 * The last few volume changes, for the page that reports a TV. It's kept in memory only.
 * All of it runs on the main thread.
 */
final class VolumeLog {
    private static final int KEPT = 20;
    private static final int ENOUGH = 3; // times the TV's pill opened, to call a volume stuck

    private static final ArrayDeque<String> lines = new ArrayDeque<>();
    private static long last = -1;
    private static int volume = -1, popups;
    private static boolean muted, varied;
    static Runnable listener; // the page, while it's open

    private VolumeLog() { }

    /** The TV's own volume pill opened. */
    static void popup() {
        popups++;
        add("pill");
    }

    /** What the TV says the volume is, which is asked often, so only changes count. */
    static void read(int now, boolean mute) {
        if (now == volume && mute == muted) return;
        if (volume >= 0 && !mute && !muted) varied = true; // muting isn't proof that it knows the volume
        volume = now;
        muted = mute;
        add(mute ? "mute" : String.valueOf(now));
    }

    /** The TV announced a change. Some makers add flags that say where it came from; -1 is none. */
    static void announced(int from, int to, int flags) {
        add(from + ">" + to + (flags == -1 ? "" : "f" + Integer.toHexString(flags)));
    }

    /** Starts with the seconds since the one before. */
    private static void add(String what) {
        long now = SystemClock.elapsedRealtime();
        float gap = last < 0 ? 0 : Math.min(999, (now - last) / 1000f);
        last = now;
        if (lines.size() == KEPT) lines.removeFirst();
        lines.add(String.format(Locale.ROOT, gap < 10 ? "%.2f" : "%.0f", gap) + " " + what);
        if (listener != null) listener.run();
    }

    static String text() { return String.join("\n", lines); }

    /** Whether the TV knows the volume, in words. */
    static String verdict(int max) {
        if (varied) return "Working";
        if (popups >= ENOUGH && volume == max && !muted) return "Stuck at " + max;
        return "Change it a few times to check";
    }

    static void clear() {
        lines.clear();
        last = -1;
        volume = -1;
        popups = 0;
        muted = varied = false;
    }
}
