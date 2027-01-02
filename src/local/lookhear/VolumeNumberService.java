package local.lookhear;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import java.util.Arrays;
import java.util.List;

/**
 * Draws the ARC/eARC volume over the Google TV volume pill.
 *
 * An accessibility service is used only because its overlay windows are the one
 * kind an ordinary app can place above the system volume dialog.
 *
 * Android delays volume broadcasts to background apps by about 500 ms, so the
 * pill's window event starts a short poll and the broadcast is only a backup.
 * Where the TV shows no pill, such as a Sony with an Apple TV remote, the
 * broadcast is what opens ours.
 */
public class VolumeNumberService extends AccessibilityService {
    private static final String TAG = "LookHear", SYSTEM = "com.android.systemui";
    // Not public SDK constants, but long-standing broadcasts sent by AudioService.
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final String EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final String EXTRA_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE";
    private static final String EXTRA_BEFORE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE";
    private static final String EXTRA_FLAGS = "android.media.EXTRA_VOLUME_FLAGS"; // only some makers, such as TCL, add it

    // From TvSystemUI: dialog timeout, pill width and right margin.
    private static final long PILL_TIMEOUT_MS = 3000;
    // Extra time to stay up, so the TV's pill can't show through as ours fades.
    private static final long COVER_MS = 600;
    private static final long LEAVES_MS = 3020; // when an onn. box's own pill starts to slide out, after the last change
    private static final long POLL_MS = 50;
    private static final long PREPARE_MS = 400; // once the pill has finished fading, or the settings have settled
    private static final long FORMAT_POLL_MS = 1000;
    private static final int PILL_RIGHT_DP = 24;
    // Sony's volume bar is at the bottom left, so there's no pill of the TV's to cover there.
    // This covers the Apple TV's thin bar instead, which has no number.
    private static final int SONY_RIGHT_DP = 12;

    private static final AudioAttributes MEDIA = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).build();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hide = new Runnable() {
        @Override public void run() {
            if (host != null && slidIn) host.slideOut(gone);
            else hideNumber();
        }
    };
    private final Runnable gone = new Runnable() {
        @Override public void run() { hideNumber(); }
    };
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (number == null) return;
            pollTv();
            checkFormat();
            handler.postDelayed(this, POLL_MS);
        }
    };
    /** Has the next look ready, so it can cover the TV's pill at once. */
    private final Runnable prepare = new Runnable() {
        @Override public void run() {
            if (number != null || !registered) return; // it runs again after closing
            Context c = look();
            if (Daily.on(c)) handler.postDelayed(this, Daily.untilNext(System.currentTimeMillis())); // so tomorrow's is ready too
            boolean arc = isArcActive();
            if (!arc && !always(c)) return;
            for (Snap s : Snap.values()) { // so it's there at once
                Context from = s == Snap.ICON ? Look.icon(VolumeNumberService.this, input()) : c;
                if (s.used(from)) s.load(from);
            }
            // The number on its own has no animation, so there's nothing to keep in memory for one.
            boolean none = Quiet.now(c) || Beside.load(VolumeNumberService.this).bare();
            Backstage.prepare(c, PillHost.high(PillHost.larger(c), !arc), Math.max(0, lastLevel), none ? new Pour[0] : Rotation.comingUp(c));
            Backstage.afterwards(new Runnable() {
                @Override public void run() {
                    handler.removeCallbacks(rehearse);
                    handler.post(rehearse);
                }
            });
        }
    };
    /** Then the pill itself, in a window that can't be seen yet. */
    private final Runnable rehearse = new Runnable() {
        @Override public void run() {
            if (number != null || !registered) return;
            arc = isArcActive();
            format = Format.NONE;
            modes = Modes.NONE;
            dropSpare();
            spare = new PillHost(VolumeNumberService.this);
            dress(spare);
            int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            spare.pill.set(Style.load(VolumeNumberService.this), Math.max(0, lastVolume), max, false);
            spare.rehearse(Math.max(0, lastLevel));
            // Opening a window takes longer than drawing the pill, so this one waits, unseen.
            place = place(0);
            windows.addView(spare, place);
            handler.postDelayed(conceal, 150);
        }
    };
    /** After a few frames, so the graphics chip has its pictures too. */
    private final Runnable conceal = new Runnable() {
        @Override public void run() { if (spare != null) spare.conceal(); }
    };
    // Kept in a field because the settings only hold on to it weakly.
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = new SharedPreferences.OnSharedPreferenceChangeListener() {
        @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
            if ("soundbar_manual".equals(key)) watchSonos(); // a new address to listen to
            if ("denon_live".equals(key)) watchDenon();
            if (REMOTE_MODES.equals(key)) catchKeys();
            if ("on".equals(key) || "mute_badge".equals(key) || "mute_timed".equals(key) || "mute_breathe".equals(key)) {
                hideBadge();
                if (number == null) showBadge();
            }
            prepareSoon();
        }
    };

    private SonosWatch sonosWatch; // hears the Sonos's own volume, if there is one
    private static final long SETTLE_MS = 900;
    private long tvChangedAt = -SETTLE_MS; // when the TV last said its volume changed
    private int waitingVolume, waitingMax = 100;
    private boolean waitingMuted;
    private final Runnable settled = new Runnable() {
        @Override public void run() { fromSpeaker(waitingVolume, waitingMuted, waitingMax); }
    };
    private DenonWatch denonWatch; // a Denon or Marantz receiver's volume, if that's turned on

    private void watchDenon() {
        if (denonWatch != null) denonWatch.end();
        denonWatch = null;
        if (!DenonWatch.on(this)) return;
        denonWatch = new DenonWatch(this, new DenonWatch.Listener() {
            @Override public void changed(final int volume, final boolean muted, final int max) {
                handler.post(new Runnable() {
                    @Override public void run() { fromSpeaker(volume, muted, max); }
                });
            }
        });
        denonWatch.start();
    }

    static final String REMOTE_MODES = "remote_modes";
    private static final long PANEL_IDLE_MS = 6000;

    /** Whether OK, while the pill is showing, opens Night Sound and Speech Enhancement to switch them. */
    static boolean remoteModes(Context c) { return Style.prefs(c).getBoolean(REMOTE_MODES, false); }

    static void saveRemoteModes(Context c, boolean on) { Style.prefs(c).edit().putBoolean(REMOTE_MODES, on).apply(); }

    private ModesPanel panel; // open, or null
    private Modes flashing = Modes.NONE; // just turned on from the panel, shown on the pill for a moment though it isn't kept there
    private final Runnable flashDone = new Runnable() {
        @Override public void run() {
            flashing = Modes.NONE;
            if (number != null) updateLook();
        }
    };
    private String panelAddress;
    private boolean okCaught; // whether the last OK opened the panel, so its letting go is ours too
    private final java.util.concurrent.ExecutorService asker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Runnable closePanel = new Runnable() {
        @Override public void run() { closePanel(); }
    };

    /** Asks to see the remote's buttons only while that's on, so otherwise nothing is in their way. */
    private void catchKeys() {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        if (remoteModes(this)) info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        else info.flags &= ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        setServiceInfo(info);
    }

    private static boolean isOk(int code) {
        return code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER
                || code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    /**
     * OK while the pill is showing opens the panel, and then up, down, OK and Back are its. Anything else closes it and
     * goes on as usual. Without a Sonos, or with the pill gone, every button is the TV's.
     */
    @Override protected boolean onKeyEvent(android.view.KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == android.view.KeyEvent.ACTION_DOWN;
        if (panel != null) {
            boolean mine = isOk(code) || code == android.view.KeyEvent.KEYCODE_DPAD_UP || code == android.view.KeyEvent.KEYCODE_DPAD_DOWN
                    || code == android.view.KeyEvent.KEYCODE_BACK || code == android.view.KeyEvent.KEYCODE_DPAD_LEFT;
            if (!mine) {
                if (down) closePanel();
                return false;
            }
            if (!down || e.getRepeatCount() > 0) return true;
            handler.removeCallbacks(closePanel);
            handler.postDelayed(closePanel, PANEL_IDLE_MS);
            if (code == android.view.KeyEvent.KEYCODE_DPAD_UP) panel.move(-1);
            else if (code == android.view.KeyEvent.KEYCODE_DPAD_DOWN) panel.move(1);
            else if (isOk(code)) toggleMode();
            else closePanel();
            return true;
        }
        if (!isOk(code)) return false;
        if (!down) {
            boolean was = okCaught;
            okCaught = false;
            return was;
        }
        if (e.getRepeatCount() > 0) return okCaught;
        okCaught = false;
        if (!remoteModes(this) || number == null || !arc || sonosWatch == null || sonosWatch.address() == null) return false;
        // Only while the pill is up for a real volume change: not in the settings, where it's the preview and OK chooses.
        if (SettingsActivity.open() || Front.ours() || touched < 0 || SystemClock.elapsedRealtime() - touched > 1000L * Math.max(3, Spot.stay(this)) + 500) return false;
        okCaught = true;
        Log.i(TAG, "remote modes: OK while the pill is showing, opening the panel");
        openPanel(sonosWatch.address());
        return true;
    }

    private void openPanel(final String address) {
        panelAddress = address;
        panel = new ModesPanel(this);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(dp(ModesPanel.WIDTH_DP), dp(ModesPanel.HEIGHT_DP),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        p.x = dp(rightDp() + Spot.left(this) + PillView.WIDTH_DP + 16); // just to the left of the pill
        p.y = dp(Spot.down(this));
        windows.addView(panel, p);
        handler.removeCallbacks(hide); // the pill stays while this is open
        handler.postDelayed(closePanel, PANEL_IDLE_MS);
        panel.setBusy();
        final ModesPanel asking = panel;
        asker.execute(new Runnable() {
            @Override public void run() {
                final Modes now = Sonos.modes(address, new Modes(true, true));
                handler.post(new Runnable() {
                    @Override public void run() { if (panel == asking) panel.set(now); }
                });
            }
        });
    }

    private void toggleMode() {
        final Modes was = panel.modes();
        if (was == null) return; // still asking
        final boolean night = panel.at() == 0, on = !(night ? was.night : was.speech);
        final String address = panelAddress;
        final ModesPanel asking = panel;
        panel.setBusy();
        asker.execute(new Runnable() {
            @Override public void run() {
                if (night) Sonos.setNight(address, on); else Sonos.setSpeech(address, on);
                final Modes now = Sonos.modes(address, new Modes(true, true));
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (panel == asking) panel.set(now);
                        modes = now; // the pill's icons follow
                        Modes kept = Modes.allowed(VolumeNumberService.this);
                        boolean justOn = on && (night ? now.night && !kept.night : now.speech && !kept.speech);
                        if (justOn && number != null) { // shown for a moment, then it fades, though it's still on
                            flashing = night ? new Modes(true, false) : new Modes(false, true);
                            number.setFlash(flashing);
                            handler.removeCallbacks(flashDone);
                            handler.postDelayed(flashDone, PillView.FLASH_MS);
                        }
                        if (number != null) updateLook();
                    }
                });
            }
        });
    }

    private void closePanel() {
        handler.removeCallbacks(closePanel);
        if (panel == null) return;
        try {
            windows.removeView(panel);
        } catch (IllegalArgumentException gone) {
            // Already gone.
        }
        panel = null;
        if (number != null) {
            handler.removeCallbacks(hide);
            handler.postDelayed(hide, flashing.any() ? PillView.FLASH_MS : 1500); // a moment to see the icons change
        }
    }

    /** Starts listening to the Sonos, or starts again, as it may have a new address. */
    private void watchSonos() {
        if (sonosWatch != null) sonosWatch.end();
        sonosWatch = new SonosWatch(this, new SonosWatch.Listener() {
            @Override public void changed(final int volume, final boolean muted) {
                handler.post(new Runnable() {
                    @Override public void run() { fromSpeaker(volume, muted, 100); }
                });
            }
        });
        sonosWatch.start();
    }

    /**
     * The Sonos, or a Denon or Marantz, says its volume changed. It shows whatever changed it, even what Android never
     * hears about, such as the Sonos app or a streaming box that leaves the TV to set the volume. The TV's own change,
     * if there was one, has usually shown first, and this puts the speaker's real number in its place.
     */
    private void fromSpeaker(int volume, boolean muted, int max) {
        if (Front.ours()) return; // on Look Hear's own screens, such as while setting the volume limit
        if (!on(this) || (sonosWatch == null && denonWatch == null)) return;
        // While the TV's volume is changing, the Sonos's announcements lag a step or two behind, and showing them would
        // make the number jump back and forth. So the last one waits until the presses stop, and shows only if it differs.
        // But some TVs, such as a Sony, hear of it from the speaker, and after this does. Then the speaker's is the one to
        // show, at once, and the TV's are old news for a moment.
        long now = SystemClock.uptimeMillis(), since = now - tvChangedAt;
        Long said = tvSaid.get(muted ? -1 : volume);
        boolean news = since < SETTLE_MS ? said == null || now - said > SAID_MS
                : muted != audio.isStreamMute(AudioManager.STREAM_MUSIC) || !muted && volume != audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (news && (since >= SETTLE_MS || max == audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))) {
            speakerLedAt = now;
            tvNews = false;
            handler.removeCallbacks(settled);
        } else if (since < SETTLE_MS) {
            waitingVolume = volume;
            waitingMuted = muted;
            waitingMax = max;
            handler.removeCallbacks(settled);
            handler.postDelayed(settled, SETTLE_MS - since);
            return;
        }
        android.os.PowerManager power = getSystemService(android.os.PowerManager.class);
        if (power != null && !power.isInteractive()) return; // not while the TV is off
        VolumeLog.read(volume, muted);
        show(volume, muted, max);
    }
    private AudioManager audio;
    private WindowManager windows;
    static PillHost host; // null when closed; the settings screen draws on it too
    private PillHost spare; // the next one, ready to open
    private WindowManager.LayoutParams place; // of the spare's window
    private PillView number; // the pill inside host, or null when closed
    static int lastVolume = -1; // from before any muting, or -1 if not known yet
    private float lastLevel = -1; // what the pill last showed, from 0 to 1
    private long pillAt; // when the TV said its own pill opened
    private long touched = -1; // when the volume last changed
    private SoundSystem.Finder sounds;
    private Format format = Format.NONE;
    private Modes modes = Modes.NONE;
    private long nextFormatCheck;
    private String shown;
    private boolean registered;
    private Inputs inputs;
    private static VolumeNumberService running;
    private WindowManager.LayoutParams shownAt; // the open pill's window
    private boolean slidIn; // whether the open pill slid in, so it leaves that way too
    private boolean arc; // whether a sound system was in use when the pill opened

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                if (Daily.on(context)) prepareSoon(); // the day may have changed while the TV slept
                if (number == null) showBadge();
                if (sonosWatch != null) watchSonos(); // it may have stopped telling this TV while it slept
                return;
            }
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                hideBadge();
                return;
            }
            if (intent.getIntExtra(EXTRA_STREAM, -1) != AudioManager.STREAM_MUSIC) return;
            if (VOLUME_CHANGED.equals(intent.getAction())) {
                VolumeLog.announced(intent.getIntExtra(EXTRA_BEFORE, -1), intent.getIntExtra(EXTRA_VALUE, -1), intent.getIntExtra(EXTRA_FLAGS, -1));
            }
            if (speakerLeads()) { // the speaker already said so, and the TV is catching up
                tvNews = true;
                return;
            }
            tvChangedAt = SystemClock.uptimeMillis();
            tvSaid.put(audio.isStreamMute(AudioManager.STREAM_MUSIC) ? -1 : audio.getStreamVolume(AudioManager.STREAM_MUSIC), tvChangedAt);
            if (on(context) && (isArcActive() || always(context))) refresh(); else hideNumber();
        }
    };

    @Override protected void onServiceConnected() {
        if (registered) return;
        Style.settle(this);
        audio = getSystemService(AudioManager.class);
        windows = getSystemService(WindowManager.class);
        sounds = new SoundSystem.Finder(this);
        // So that even the first pour starts from where the level was.
        boolean muted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (!muted) lastVolume = volume;
        lastLevel = muted ? 0 : volume / (float) Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        IntentFilter filter = new IntentFilter(VOLUME_CHANGED);
        filter.addAction(MUTE_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        registered = true;
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY); // there's a race to win, on a busy TV
        Style.prefs(this).registerOnSharedPreferenceChangeListener(changes);
        running = this;
        inputs = new Inputs(this, handler, new Inputs.Listener() {
            @Override public void changed() { prepareSoon(); }
        });
        watch();
        watchSonos();
        watchDenon();
        catchKeys();
        prepareSoon();
        WakeJob.ensureScheduled(this);
        Log.i(TAG, "ready, arc=" + isArcActive());
    }

    /** Besides the TV's volume pill, asks to hear about the windows of the home screen and of the app that shows the inputs. */
    private void watch() {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        java.util.Set<String> from = inputs.packages();
        from.add(SYSTEM);
        info.packageNames = from.toArray(new String[0]);
        setServiceInfo(info);
        Log.i(TAG, "watching " + from);
    }

    private void prepareSoon() {
        handler.removeCallbacks(prepare);
        handler.postDelayed(prepare, PREPARE_MS);
    }

    /** The setting itself, as AccessibilityManager only lists services that have finished starting. */
    static boolean enabled(Context c) {
        String all = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return all != null && all.contains(c.getPackageName() + "/");
    }

    /** Whether to show it on any speakers, and not only on a sound system. */
    static boolean always(Context c) { return Style.prefs(c).getBoolean("always", false); }

    /** The switch in the settings, to turn it off for a while and leave the service on. */
    static boolean on(Context c) { return Style.prefs(c).getBoolean("on", true); }

    static void saveOn(Context c, boolean on) { Style.prefs(c).edit().putBoolean("on", on).apply(); }

    static void saveAlways(Context c, boolean always) { Style.prefs(c).edit().putBoolean("always", always).apply(); }

    /** The TV already draws its own number for its built-in speakers. */
    private boolean isArcActive() { return isArcActive(audio); }

    static boolean isArcActive(AudioManager audio) { return arcType(audio) != 0; }

    /** AudioDeviceInfo's type for ARC or eARC, or 0 if neither is in use. */
    static int arcType(AudioManager audio) {
        // Before Android 13 there's no way to ask what's in use, only what's connected.
        List<AudioDeviceInfo> devices = Build.VERSION.SDK_INT >= 33 ? audio.getAudioDevicesForAttributes(MEDIA)
                : Arrays.asList(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
        for (AudioDeviceInfo d : devices) {
            int type = d.getType();
            if (type == AudioDeviceInfo.TYPE_HDMI_ARC || type == AudioDeviceInfo.TYPE_HDMI_EARC) return type;
        }
        return 0;
    }

    /** Shows the TV's current volume; restarts the timeout only if it changed. */
    // Who knows of a change first differs by TV, and the other one's old number must never replace the new one.
    private static final long LEAD_MS = 1500, SAID_MS = 3000;
    private final java.util.Map<Integer, Long> tvSaid = new java.util.HashMap<>(); // when the TV last said each volume, with -1 for muted
    private long speakerLedAt = -LEAD_MS; // when the speaker last said something the TV hadn't
    private boolean tvNews; // the TV has said something since then
    private int tvVolume = -1; // what the TV said when last asked
    private boolean tvMuted;

    private boolean speakerLeads() { return SystemClock.uptimeMillis() - speakerLedAt < LEAD_MS; }

    /** While the pill is open, in case the TV changed without saying so. */
    private void pollTv() {
        if (speakerLeads()) return;
        boolean changed = audio.getStreamVolume(AudioManager.STREAM_MUSIC) != tvVolume || audio.isStreamMute(AudioManager.STREAM_MUSIC) != tvMuted;
        if (changed || tvNews) refresh();
    }

    private void refresh() {
        if (speakerLeads() && number != null) return;
        tvNews = false;
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        boolean muted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        tvVolume = volume;
        tvMuted = muted;
        VolumeLog.read(volume, muted);
        show(volume, muted, Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)));
    }

    // The sign in the corner that stays while muted, after the pill has gone.
    private MuteBadge badge;
    private boolean mutedNow;
    private long mutedSince;
    private final Runnable tick = new Runnable() { // its minutes
        @Override public void run() {
            if (badge == null) return;
            badge.requestLayout();
            badge.invalidate();
            handler.postDelayed(this, 30_000);
        }
    };

    private void showBadge() {
        if (!mutedNow || !MuteBadge.on(this) || !on(this) || badge != null) return;
        badge = new MuteBadge(this);
        badge.set(mutedSince, MuteBadge.timed(this), MuteBadge.breathes(this) && !Quiet.now(this));
        try {
            windows.addView(badge, badge.place());
        } catch (RuntimeException e) {
            badge = null;
            return;
        }
        handler.postDelayed(tick, 30_000);
    }

    private void hideBadge() {
        handler.removeCallbacks(tick);
        if (badge == null) return;
        badge.stop();
        windows.removeView(badge);
        badge = null;
    }

    /** Shows a volume out of max, from the TV or the Sonos. */
    private void show(int volume, boolean muted, int max) {
        if (muted && !mutedNow) mutedSince = SystemClock.uptimeMillis();
        mutedNow = muted;
        hideBadge(); // the pill says it now
        Style style = Style.load(this);
        String text = style + (muted ? " Mute" : " " + volume);
        if (number != null && text.equals(shown)) return;
        boolean opening = number == null;
        long now = SystemClock.elapsedRealtime();
        if (opening) {
            Rotation.opening(look(), touched < 0 ? Long.MAX_VALUE : now - touched);
            arc = isArcActive();
            format = Format.NONE; // never show anything left over from last time
            modes = Modes.NONE;
            nextFormatCheck = 0;
            slidIn = PillHost.slides(this) && (PillHost.BOX_SLIDES || !Quiet.now(this)); // a box's own moves at night too
            addNumber();
            if (slidIn) host.slideIn();
            checkFormat();
        }
        host.comeBack();
        touched = now;
        updateLook();
        host.setBreathing(muted && MuteBadge.breathes(this) && !Quiet.now(this));
        if (opening && lastLevel >= 0) host.startFrom(lastLevel);
        // The TV reports 0 while muted, so use what it was before.
        number.set(style, muted ? lastVolume : volume, max, muted);
        host.react(muted ? 0 : volume / (float) max, !muted && volume >= lastVolume);
        lastLevel = muted ? 0 : volume / (float) max;
        if (!muted) lastVolume = volume;
        shown = text;
        handler.removeCallbacks(hide);
        // The number on its own covers nothing, so it needn't outlast the TV's pill.
        long cover = Beside.load(this).bare() ? 0 : COVER_MS;
        handler.postDelayed(hide, leavesTogether() ? LEAVES_MS : Math.max(PILL_TIMEOUT_MS, 1000L * Spot.stay(this)) + cover);
        if (opening) handler.postDelayed(poll, POLL_MS);
        Log.i(TAG, "show " + text + (opening ? ", opened in " + (SystemClock.elapsedRealtime() - now) + " ms" : ""));
        if (opening) logFirstFrame();
    }

    /** Not if it's set to stay longer than the box's own. */
    private boolean leavesTogether() { return slidIn && PillHost.BOX_SLIDES && 1000L * Spot.stay(this) <= PILL_TIMEOUT_MS; }

    /** Says how long the TV's own pill could be seen for, about. */
    private void logFirstFrame() {
        final long from = pillAt;
        pillAt = 0;
        host.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (host != null) host.getViewTreeObserver().removeOnPreDrawListener(this);
                if (host == null || Build.VERSION.SDK_INT < 29) return true;
                host.getViewTreeObserver().registerFrameCommitCallback(new Runnable() {
                    @Override public void run() {
                        Log.i(TAG, "first frame done" + (from > 0 ? ", " + (SystemClock.uptimeMillis() - from) + " ms after the TV's pill" : ""));
                    }
                });
                return true;
            }
        });
    }

    private void updateLook() { dress(host); }

    /** The settings of the input that's showing, or in the settings, of the one that's being changed. */
    private Context look() { return Look.of(this, input()); }

    private String input() { return SettingsActivity.open() ? SettingsActivity.editing() : inputs == null ? null : inputs.current(); }

    /** Puts the open pill where the user has just moved it. */
    static void follow() {
        if (running == null || host == null || running.shownAt == null) return;
        running.shownAt.x = running.x();
        running.windows.updateViewLayout(host, running.shownAt);
        host.setDown(Spot.down(running));
    }

    private void dress(PillHost host) {
        PillView number = host.pill;
        Context look = look();
        boolean quiet = Quiet.now(this);
        Daily daily = Daily.now(look);
        Beside beside = Beside.load(this);
        boolean bare = beside.bare(); // only the number, next to the TV's pill, with none of the pill's effects
        Pour own = bare ? Pour.NONE : Rotation.load(look).current(look);
        host.setBeside(beside);
        host.setLeftRoom(beside == Beside.LEFT ? Beside.LEFT_ROOM_DP : 0);
        host.setSize(PillHost.larger(this) && !bare, !arc);
        host.setDown(Spot.down(this));
        host.setDim(quiet);
        host.setMore(PillView.rolls(this) && !quiet, RippleView.enabled(this) && !quiet && !bare, quiet);
        number.setFlips(PillView.flips(this) && !quiet);
        number.setSparkles(PillView.sparkles(this) && !quiet);
        boolean still = quiet || bare;
        host.pill.setWater(Water.load(look));
        host.setEffects(GlowView.enabled(this) && !still, Tint.loadGlow(this), still ? Move.NONE : Move.load(this),
                still ? Resize.NONE : Resize.load(this), PillView.numberGrows(this),
                still ? Pour.NONE : daily != null ? daily.pour : own);
        Theme theme = daily != null ? daily.theme : Theme.now(this, Theme.load(look), Theme.lightByDay(look));
        boolean pale = quiet && theme.pale();
        if (pale) theme = Theme.FILL;
        number.setWarnAt(LoudWarning.enabled(this) ? LoudWarning.load(this).volume : 0);
        number.setLoudPicture(Snap.loud(this));
        number.setMuteStyle(MuteStyle.load(this), MuteStyle.Crossed.load(this), Tint.loadMute(this));
        number.setMuteWordOnly(MuteStyle.wordOnly(this));
        number.setTheme(theme, pale ? Tint.GRAY : daily != null ? daily.tint : Tint.load(look, theme));
        Context fontLook = Look.font(this, input());
        number.setNumberFont(NumberFont.load(fontLook, theme));
        number.setTextMatches(NumberFont.matches(fontLook));
        number.setTextTint(Tint.loadText(fontLook));
        number.setNumberScale(NumberSize.load(fontLook).scale);
        Context iconLook = Look.icon(this, input());
        Icon icon = Icon.load(iconLook);
        number.setIconFrom(iconLook);
        if (!arc) icon = icon.withoutSoundSystem(iconLook);
        number.setCircle(Icon.circled(iconLook, own != Pour.NONE && !quiet));
        number.setIconMatches(Icon.colored(iconLook, own != Pour.NONE && !quiet));
        number.setIconTint(Tint.loadIcon(iconLook));
        number.setIconCut(Tint.iconCut(iconLook));
        number.setLook(icon, FormatStyle.load(this).apply(format, FormatStyle.labelsStereo(this)),
                modes.and(Modes.allowed(this).or(flashing)));
    }

    /** Asks the soundbar for its format and modes now and then while the pill is open. */
    private void checkFormat() {
        if (!arc) return; // the soundbar isn't playing the TV
        long now = SystemClock.uptimeMillis();
        Modes wanted = Modes.allowed(this);
        boolean formats = FormatStyle.load(this) != FormatStyle.HIDE || FormatStyle.labelsStereo(this);
        if (now < nextFormatCheck || (!formats && !wanted.any())) return;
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

    /** The pill's distance from the right edge of the screen. */
    static int rightDp() {
        return "Sony".equalsIgnoreCase(Build.MANUFACTURER) ? SONY_RIGHT_DP : PILL_RIGHT_DP;
    }

    private void addNumber() {
        handler.removeCallbacks(conceal);
        final PillHost view = spare != null ? spare : new PillHost(this);
        final WindowManager.LayoutParams p = spare != null ? place : place(1);
        if (spare != null) {
            p.alpha = 1;
            view.reveal();
            windows.updateViewLayout(view, p);
        } else {
            windows.addView(view, p);
        }
        spare = null;
        shownAt = p;
        host = view;
        number = view.pill;
        view.fadeGlowIn();
        SettingsActivity.pillChanged();
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (host != view) return;
                p.windowAnimations = android.R.style.Animation_Toast; // for closing
                windows.updateViewLayout(view, p);
            }
        }, 500);
    }

    private void dropSpare() {
        handler.removeCallbacks(conceal);
        if (spare != null) windows.removeViewImmediate(spare);
        spare = null;
    }

    /** The pill's window. With an alpha of 0 the TV leaves it out altogether. */
    private WindowManager.LayoutParams place(float alpha) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                dp(PillHost.windowWidthDp(this)), WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, // its spare room can go off the edge
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        p.x = x();
        p.windowAnimations = 0; // the TV's pill has to be covered at once
        p.setTitle("LookHear");
        p.alpha = alpha;
        return p;
    }

    private int x() { return dp(rightDp() + Spot.left(this) + PillView.WIDTH_DP / 2 - PillHost.WINDOW_WIDTH_DP / 2); }

    private void hideNumber() {
        if (panel != null) closePanel();
        handler.removeCallbacks(hide);
        handler.removeCallbacks(poll);
        if (number == null) return;
        windows.removeView(host);
        host = null;
        number = null;
        showBadge(); // if it's still muted
        SettingsActivity.pillChanged();
        prepareSoon();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public void onDestroy() {
        if (registered) {
            unregisterReceiver(receiver);
            Style.prefs(this).unregisterOnSharedPreferenceChangeListener(changes);
        }
        registered = false;
        running = null;
        if (inputs != null) inputs.close();
        if (sonosWatch != null) sonosWatch.end();
        sonosWatch = null;
        if (denonWatch != null) denonWatch.end();
        denonWatch = null;
        hideNumber();
        hideBadge();
        handler.removeCallbacks(prepare);
        handler.removeCallbacks(rehearse);
        if (windows != null) dropSpare();
        Backstage.prepare(this, 0, 0);
        if (sounds != null) sounds.close();
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence name = event.getClassName(), from = event.getPackageName();
        if (from != null && !SYSTEM.contentEquals(from)) {
            if (inputs != null) inputs.window(from.toString(), name, event.getText());
            return;
        }
        if (name == null || !name.toString().contains(".volume.") || !(isArcActive() || always(this))) return;
        VolumeLog.popup();
        if (number == null) pillAt = event.getEventTime();
        refresh();
    }
    @Override public void onInterrupt() { }
}
