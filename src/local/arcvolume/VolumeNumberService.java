package local.arcvolume;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Draws the ARC/eARC volume in the empty middle of the Google TV volume pill.
 *
 * An accessibility service is used only because its overlay windows are the one
 * kind an ordinary app can place above the system volume dialog.
 *
 * Android delays volume broadcasts to background apps by about 500 ms, so the
 * pill's window event starts a short poll and the broadcast is only a backup.
 */
public class VolumeNumberService extends AccessibilityService {
    private static final String TAG = "ArcVolume";
    // Not public SDK constants, but long-standing broadcasts sent by AudioService.
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final String EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE";

    // From TvSystemUI: dialog timeout, pill width and right margin.
    private static final long PILL_TIMEOUT_MS = 3000;
    // Extra time to stay up when covering the TV's icon, so it can't show through as the pill fades.
    private static final long COVER_MS = 600;
    private static final long POLL_MS = 50;
    private static final long FORMAT_POLL_MS = 1000;
    private static final int PILL_RIGHT_DP = 24;

    private static final AudioAttributes MEDIA = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).build();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hide = new Runnable() {
        @Override public void run() { hideNumber(); }
    };
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (number == null) return;
            refresh();
            checkFormat();
            handler.postDelayed(this, POLL_MS);
        }
    };
    private AudioManager audio;
    private WindowManager windows;
    private PillHost host;
    private PillView number; // the pill inside host, or null when closed
    private int lastVolume = -1;
    private SoundSystem.Finder sounds;
    private Format format = Format.NONE;
    private Modes modes = Modes.NONE;
    private long nextFormatCheck;
    private String shown;
    private boolean registered;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent.getIntExtra(EXTRA_STREAM, -1) != AudioManager.STREAM_MUSIC) return;
            if (isArcActive()) refresh(); else hideNumber();
        }
    };

    @Override protected void onServiceConnected() {
        if (registered) return;
        audio = getSystemService(AudioManager.class);
        windows = getSystemService(WindowManager.class);
        sounds = new SoundSystem.Finder(this);
        IntentFilter filter = new IntentFilter(VOLUME_CHANGED);
        filter.addAction(MUTE_CHANGED);
        registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        registered = true;
        WakeJob.ensureScheduled(this);
        Log.i(TAG, "ready, arc=" + isArcActive());
    }

    /** The TV already draws its own number for its built-in speakers. */
    private boolean isArcActive() {
        for (AudioDeviceInfo d : audio.getAudioDevicesForAttributes(MEDIA)) {
            int type = d.getType();
            if (type == AudioDeviceInfo.TYPE_HDMI_ARC || type == AudioDeviceInfo.TYPE_HDMI_EARC) return true;
        }
        return false;
    }

    /** Shows the current volume; restarts the timeout only if it changed. */
    private void refresh() {
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        boolean muted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        Style style = Style.load(this);
        String text = style + (muted ? " Mute" : " " + volume);
        if (number != null && text.equals(shown)) return;
        boolean opening = number == null;
        if (opening) {
            format = Format.NONE; // never show anything left over from last time
            modes = Modes.NONE;
            nextFormatCheck = 0;
            addNumber();
            checkFormat();
        }
        updateLook();
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        number.set(style, volume, max, muted);
        host.react(muted ? 0 : volume / (float) max, !muted && volume >= lastVolume);
        lastVolume = volume;
        shown = text;
        handler.removeCallbacks(hide);
        handler.postDelayed(hide, PILL_TIMEOUT_MS + (covers() ? COVER_MS : 0));
        if (opening) handler.postDelayed(poll, POLL_MS);
        Log.i(TAG, "show " + text);
    }

    /** Whether the TV's own pill is being replaced rather than added to. */
    private boolean covers() {
        return Icon.load(this) != Icon.ORIGINAL || Theme.load(this) != Theme.CLASSIC
                || PillHost.growEnabled(this);
    }

    private void updateLook() {
        number.setTheme(Theme.load(this), Tint.load(this));
        number.setLook(Icon.load(this), FormatStyle.load(this).apply(format, FormatStyle.labelsStereo(this)),
                modes.and(Modes.allowed(this)));
    }

    /** Asks the soundbar for its format and modes now and then while the pill is open. */
    private void checkFormat() {
        long now = SystemClock.uptimeMillis();
        Modes wanted = Modes.allowed(this);
        if (now < nextFormatCheck || (FormatStyle.load(this) == FormatStyle.HIDE && !wanted.any())) return;
        nextFormatCheck = now + FORMAT_POLL_MS;
        sounds.read(wanted, new SoundSystem.Callback() {
            @Override public void onSound(final SoundSystem.Sound sound) {
                final Format f = sound.format;
                final Modes m = sound.modes;
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (number == null || (f.equals(format) && m.equals(modes))) return;
                        format = f;
                        modes = m;
                        updateLook();
                        Log.i(TAG, "format " + f + ", " + m);
                    }
                });
            }
        });
    }

    private void addNumber() {
        final PillHost view = new PillHost(this, covers());
        view.setEffects(GlowView.enabled(this), PillHost.growEnabled(this));
        final WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                dp(PillHost.WIDTH_DP), dp(PillHost.HEIGHT_DP),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        p.x = dp(PILL_RIGHT_DP - GlowView.PAD_DP);
        // A short fade, except when opening over the TV's pill: that has to be covered at once.
        p.windowAnimations = covers() ? 0 : android.R.style.Animation_Toast;
        p.setTitle("ArcVolumeNumber");
        windows.addView(view, p);
        host = view;
        number = view.pill;
        if (!covers()) return;
        view.fadeGlowIn();
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (host != view) return;
                p.windowAnimations = android.R.style.Animation_Toast; // for closing
                windows.updateViewLayout(view, p);
            }
        }, 500);
    }

    private void hideNumber() {
        handler.removeCallbacks(hide);
        handler.removeCallbacks(poll);
        if (number == null) return;
        windows.removeView(host);
        host = null;
        number = null;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public void onDestroy() {
        if (registered) unregisterReceiver(receiver);
        registered = false;
        hideNumber();
        if (sounds != null) sounds.close();
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence name = event.getClassName();
        if (name != null && name.toString().contains(".volume.") && isArcActive()) refresh();
    }
    @Override public void onInterrupt() { }
}
