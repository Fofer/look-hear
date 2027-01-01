package local.arcvolume;

import android.content.Context;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Locale;

/**
 * Hears a Denon or Marantz receiver's volume as it changes, whatever changed it. The receiver says MV45 or MV455 (45.5)
 * and MUON or MUOFF on its text connection by itself. Many take only one such connection at a time, so this is a
 * setting, off to begin with: while it's on, another app that uses that connection may not get in.
 */
final class DenonWatch extends Thread {
    interface Listener {
        /** On this thread. The volume is the receiver's own number, out of max. */
        void changed(int volume, boolean muted, int max);
    }

    private static final String TAG = "ArcVolume";
    private static final int RETRY_MS = 60_000, QUIET_MS = 120_000;

    static boolean on(Context c) { return Style.prefs(c).getBoolean("denon_live", false); }

    static void save(Context c, boolean on) { Style.prefs(c).edit().putBoolean("denon_live", on).apply(); }

    private final Listener listener;
    private final Denon denon;
    private volatile boolean stopped;
    private volatile Socket socket;
    private int volume = -1, max = 98;
    private boolean muted;
    private long connectedAt;

    DenonWatch(Context context, Listener listener) {
        super("denon-watch");
        setDaemon(true);
        this.listener = listener;
        denon = new Denon(context);
    }

    void end() {
        stopped = true;
        interrupt();
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
            // It's going anyway.
        }
    }

    @Override public void run() {
        while (!stopped) {
            String address = find();
            if (address == null) {
                rest(RETRY_MS);
                continue;
            }
            try (Socket s = new Socket()) {
                socket = s;
                s.connect(new InetSocketAddress(address, denon.port), 1500);
                s.setSoTimeout(QUIET_MS);
                OutputStream out = s.getOutputStream();
                InputStream in = s.getInputStream();
                out.write("MV?\rMU?\r".getBytes("US-ASCII")); // how things are now, which isn't a change
                out.flush();
                Log.i(TAG, "denon watch: listening to " + address);
                volume = -1;
                connectedAt = System.currentTimeMillis();
                StringBuilder line = new StringBuilder();
                byte[] b = new byte[512];
                while (!stopped) {
                    int n;
                    try {
                        n = in.read(b);
                    } catch (SocketTimeoutException quiet) {
                        out.write("PW?\r".getBytes("US-ASCII")); // is it still there?
                        out.flush();
                        continue;
                    }
                    if (n < 0) throw new IOException("closed");
                    for (int i = 0; i < n; i++) {
                        char c = (char) (b[i] & 255);
                        if (c != '\r' && c != '\n') {
                            if (line.length() < 80) line.append(c);
                            continue;
                        }
                        if (line.length() > 0) heard(line.toString().trim());
                        line.setLength(0);
                    }
                }
            } catch (IOException e) {
                if (stopped) return;
                Log.i(TAG, "denon watch: " + address + ", " + e.getMessage());
                rest(RETRY_MS);
            } finally {
                socket = null;
            }
        }
    }

    /** Reports a change, but not in the first moments, when it's answering how things already are. */
    private void heard(String said) {
        String up = said.toUpperCase(Locale.ROOT);
        int before = volume;
        boolean wasMuted = muted;
        if (up.startsWith("MVMAX")) {
            String n = up.substring(5).trim();
            if (n.matches("\\d{2,3}")) max = Math.max(1, Integer.parseInt(n.substring(0, 2)));
            return;
        } else if (up.matches("MV\\d{2,3}")) {
            volume = Integer.parseInt(up.substring(2, 4));
        } else if (up.equals("MUON") || up.equals("MUOFF")) {
            muted = up.equals("MUON");
        } else {
            return;
        }
        if (System.currentTimeMillis() - connectedAt < 2000) return;
        if (volume >= 0 && (volume != before || muted != wasMuted)) listener.changed(volume, muted, max);
    }

    private String find() {
        for (Nearby.Device d : Nearby.search()) if (denon.makes(d)) return d.address;
        return null;
    }

    private void rest(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            // Ending.
        }
    }
}
