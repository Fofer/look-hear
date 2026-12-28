package local.arcvolume;

import android.content.Context;
import java.util.HashMap;
import java.util.Map;

/** A brand that Nearby can find. There's no need for the TV to be told which one is its own. */
abstract class Neighbor extends SoundSystem {
    static final class Answer {
        final Sound sound;
        final int volume; // in percent, or -1 if it isn't known

        Answer(Sound sound, int volume) {
            this.sound = sound;
            this.volume = volume;
        }
    }

    private static final long KEEP_MS = 2000, AFTER_FAILING_MS = 30_000;
    private static final int CLOSE = 4; // some receivers count a little differently from the TV

    protected final Context context;
    private final Map<String, Long> resting = new HashMap<>();
    private Sound last;
    private long next;

    Neighbor(Context context) { this.context = context; }

    abstract boolean makes(Nearby.Device device);

    /**
     * What this one is playing, or null if it isn't playing something from the TV or another HDMI
     * device. Throws if it can't be asked, and is then left alone for a while.
     */
    abstract Answer ask(Nearby.Device device) throws Exception;

    @Override Sound read(Modes wanted) {
        long now = System.nanoTime() / 1_000_000;
        if (next != 0 && now < next) return last;
        Answer best = null;
        int answers = 0, volume = tvVolume(context);
        for (Nearby.Device d : Nearby.devices()) {
            Long until = resting.get(d.address);
            if (!makes(d) || (until != null && now < until)) continue;
            Answer a = null;
            try {
                a = ask(d);
            } catch (Exception e) { // none of these brands has been tried for real, so expect anything
                resting.put(d.address, now + AFTER_FAILING_MS);
            }
            if (a == null) continue;
            answers++;
            if (best == null || off(a, volume) < off(best, volume)) best = a;
        }
        // With only one there's nothing to mix up. Otherwise it's the one as loud as the TV says.
        last = best != null && (answers == 1 || off(best, volume) <= CLOSE) ? best.sound : null;
        next = System.nanoTime() / 1_000_000 + KEEP_MS;
        return last;
    }

    private static int off(Answer a, int volume) { return a.volume < 0 ? 1000 : Math.abs(a.volume - volume); }
}
