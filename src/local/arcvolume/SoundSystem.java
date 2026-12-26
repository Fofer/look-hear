package local.arcvolume;

import android.content.Context;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A brand of soundbar or receiver that can say what it's playing. The volume itself
 * comes from the TV, so it works without any of these.
 *
 * To support another brand, extend this and add it to Finder.
 */
abstract class SoundSystem {
    /** What a sound system reported. */
    static final class Sound {
        static final Sound UNKNOWN = new Sound(null, Format.NONE, Modes.NONE);

        final String name; // such as "Sonos Arc Ultra", or null if no sound system was recognized
        final Format format;
        final Modes modes;

        Sound(String name, Format format, Modes modes) {
            this.name = name;
            this.format = format;
            this.modes = modes;
        }
    }

    interface Callback { void onSound(Sound sound); }

    /**
     * Asks for the current sound, or returns null if this brand isn't playing the TV.
     * Runs in the background, about once a second while the pill is open, so any slow
     * search should be remembered. Modes outside wanted needn't be asked for.
     */
    abstract Sound read(Modes wanted);

    /** Asks each supported brand in turn, away from the main thread. */
    static final class Finder {
        private final SoundSystem[] brands;
        private final ExecutorService worker = Executors.newSingleThreadExecutor();
        private volatile boolean busy;

        Finder(Context context) { brands = new SoundSystem[] {new Sonos(context)}; }

        void close() { worker.shutdownNow(); }

        void read(final Modes wanted, final Callback callback) {
            if (busy) return;
            busy = true;
            worker.execute(new Runnable() {
                @Override public void run() {
                    try {
                        Sound sound = null;
                        for (int i = 0; sound == null && i < brands.length; i++) sound = brands[i].read(wanted);
                        callback.onSound(sound == null ? Sound.UNKNOWN : sound);
                    } finally {
                        busy = false;
                    }
                }
            });
        }
    }
}
