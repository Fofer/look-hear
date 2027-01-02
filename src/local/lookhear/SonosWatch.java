package local.lookhear;

import android.content.Context;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hears from the Sonos itself whenever its volume or mute changes, whatever changed it: the TV's remote, the Sonos app,
 * its own buttons, or a streaming box that never tells Android. It signs up for the Sonos's UPnP announcements, and the
 * Sonos then calls a tiny server here. Without a Sonos, nothing happens, and the TV's own volume is all there is.
 * Now and then a Sonos goes quiet for several seconds, above all after many changes, so while the TV is on this asks it too.
 * The idea comes from Molette, https://github.com/tcsevens/Molette (MIT), which does this on streaming boxes.
 */
final class SonosWatch extends Thread {
    interface Listener {
        /** On this thread, not the main one. */
        void changed(int volume, boolean muted);
    }

    private static final String TAG = "LookHear";
    private static final String EVENTS = "/MediaRenderer/RenderingControl/Event";
    private static final int LEASE_S = 300, RENEW_MS = 240_000, SOON_MS = 2000, RETRY_MS = 30_000, TIMEOUT_MS = 2000, MOST = 65536;
    private static final Pattern VOLUME = Pattern.compile("<Volume channel=\"Master\" val=\"(\\d{1,3})\"");
    private static final Pattern MUTE = Pattern.compile("<Mute channel=\"Master\" val=\"([01])\"");

    private final Sonos sonos;
    private final Context context;
    private final Listener listener;
    private volatile boolean stopped;
    private ServerSocket server;
    private int volume = -1, muted = -1;
    private static final int ASK_MS = 500, ASK_SOON_MS = 200, BUSY_MS = 5000, LATE_MS = 10_000;
    private static final int SOON_TRIES = 15;
    private int tries; // since it last heard from one
    private long changedAt = -BUSY_MS, lateAt = -LATE_MS; // when it last changed, and when asking last told more than listening
    private boolean askMute;
    private volatile String listening; // the Sonos it hears, or null while it has none

    /** The Sonos it's listening to now, or null. */
    String address() { return listening; }

    SonosWatch(Context context, Listener listener) {
        super("sonos-watch");
        setDaemon(true);
        sonos = new Sonos(context);
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    void end() {
        stopped = true;
        interrupt();
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
            // It's going anyway.
        }
    }

    @Override public void run() {
        try {
            server = new ServerSocket(0);
        } catch (IOException e) {
            Log.i(TAG, "sonos watch: no server, " + e.getMessage());
            return;
        }
        android.os.PowerManager power = context.getSystemService(android.os.PowerManager.class);
        while (!stopped) {
            String address = null, id = null;
            try {
                address = sonos.find();
                if (address == null) {
                    rest(tries++ < SOON_TRIES ? SOON_MS : RETRY_MS);
                    continue;
                }
                SonosPicture.keep(context, address);
                id = subscribe(address, null);
                Log.i(TAG, "sonos watch: listening to " + address);
                listening = address;
                tries = 0;
                volume = muted = -1; // its first announcement says how things are, and isn't a change
                long renewAt = System.currentTimeMillis() + RENEW_MS;
                while (!stopped) {
                    long left = renewAt - System.currentTimeMillis();
                    if (left <= 0) {
                        id = subscribe(address, id);
                        renewAt = System.currentTimeMillis() + RENEW_MS;
                        continue;
                    }
                    boolean on = power == null || power.isInteractive();
                    long wait = !on ? 60_000 : now() - changedAt < BUSY_MS ? ASK_SOON_MS : ASK_MS;
                    server.setSoTimeout((int) Math.min(left, wait));
                    try (Socket s = server.accept()) {
                        if (!s.getInetAddress().getHostAddress().equals(address)) continue;
                        s.setSoTimeout(TIMEOUT_MS);
                        String said = read(s.getInputStream());
                        s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes("UTF-8"));
                        heard(said, address);
                    } catch (SocketTimeoutException quiet) {
                        if (on) ask(address);
                    }
                }
            } catch (IOException e) {
                listening = null;
                if (stopped) return;
                Log.i(TAG, "sonos watch: " + (address == null ? "" : address + ", ") + e.getMessage());
                rest(tries++ < SOON_TRIES ? SOON_MS : RETRY_MS);
            }
        }
    }

    /** Signs up for its announcements, or renews, and returns the subscription's id. */
    private String subscribe(String address, String id) throws IOException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(address, 1400), TIMEOUT_MS);
            s.setSoTimeout(TIMEOUT_MS);
            String back = "http://" + s.getLocalAddress().getHostAddress() + ":" + server.getLocalPort() + "/";
            String ask = "SUBSCRIBE " + EVENTS + " HTTP/1.1\r\nHOST: " + address + ":1400\r\n"
                    + (id != null ? "SID: " + id + "\r\n" : "CALLBACK: <" + back + ">\r\nNT: upnp:event\r\n")
                    + "TIMEOUT: Second-" + LEASE_S + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
            OutputStream out = s.getOutputStream();
            out.write(ask.getBytes("UTF-8"));
            out.flush();
            String head = head(s.getInputStream());
            if (!head.matches("(?s)HTTP/1\\.\\d 200.*")) {
                if (id != null) return subscribe(address, null); // the old one ran out: start again
                throw new IOException("refused: " + head.split("\r\n")[0]);
            }
            Matcher sid = Pattern.compile("(?im)^SID:\\s*(\\S+)").matcher(head);
            if (sid.find()) return sid.group(1);
            if (id != null) return id;
            throw new IOException("no SID");
        }
    }

    private static long now() { return android.os.SystemClock.uptimeMillis(); }

    /** Asks it, in case it changed without saying so. */
    private void ask(String address) {
        int newVolume = sonos.volume(address);
        if (newVolume < 0) return; // listening goes on, and says if it's gone
        askMute = !askMute;
        int newMuted = askMute || newVolume != volume ? sonos.muted(address) : muted;
        if (take(newVolume, newMuted < 0 ? muted : newMuted)) lateAt = now();
    }

    /** What a Sonos announcement says, with its escaped XML made plain. */
    private void heard(String said, String address) {
        if (now() - lateAt < LATE_MS && volume >= 0) { // it's behind, so what this says may be old
            ask(address);
            return;
        }
        String plain = said.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&");
        Matcher v = VOLUME.matcher(plain), m = MUTE.matcher(plain);
        take(v.find() ? Math.min(100, Integer.parseInt(v.group(1))) : volume, m.find() ? Integer.parseInt(m.group(1)) : muted);
    }

    /** Passes on how things are now. Whether that's a change. */
    private boolean take(int newVolume, int newMuted) {
        boolean first = volume < 0 && muted < 0;
        boolean changed = newVolume != volume || newMuted != muted;
        volume = newVolume;
        muted = newMuted;
        if (first || !changed || volume < 0) return false;
        changedAt = now();
        listener.changed(volume, muted == 1);
        return true;
    }

    private void rest(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            // Ending.
        }
    }

    private static String head(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c, count = 0; (c = in.read()) >= 0 && b.size() < MOST; ) {
            b.write(c);
            count = c == '\n' ? count + 1 : c == '\r' ? count : 0;
            if (count == 2) break;
        }
        return b.toString("UTF-8");
    }

    /** A request's body, as long as its Content-Length says. */
    private static String read(InputStream in) throws IOException {
        String head = head(in);
        Matcher length = Pattern.compile("(?im)^Content-Length:\\s*(\\d{1,6})").matcher(head);
        int left = length.find() ? Math.min(MOST, Integer.parseInt(length.group(1))) : 0;
        byte[] body = new byte[left];
        for (int at = 0, n; at < left; at += n) {
            n = in.read(body, at, left - at);
            if (n < 0) break;
        }
        return new String(body, "UTF-8");
    }
}
