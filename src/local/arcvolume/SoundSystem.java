package local.arcvolume;

import android.content.Context;
import android.media.AudioManager;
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
        final String raw; // a brand nobody has tried yet: what it said, to check the format against. Otherwise null

        Sound(String name, Format format, Modes modes) { this(name, format, modes, null); }

        Sound(String name, Format format, Modes modes, String raw) {
            this.raw = raw;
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

    /** The TV's volume in percent; 0 if it's muted. */
    static int tvVolume(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) return 0;
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        return Math.round(audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max);
    }

    /** With everything about the sound hidden, the app stays off the network. */
    static boolean wanted(Context c) {
        return FormatStyle.load(c) != FormatStyle.HIDE || FormatStyle.labelsStereo(c) || Modes.allowed(c).any();
    }

    /** Asks each supported brand in turn, away from the main thread. */
    static final class Finder {
        private final SoundSystem[] brands;
        private final ExecutorService worker = Executors.newSingleThreadExecutor();
        private volatile boolean busy;

        Finder(Context context) {
            brands = new SoundSystem[] {new Sonos(context), new Denon(context), new Samsung(context), new Jbl(context),
                new SonyAudio(context)};
        }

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
