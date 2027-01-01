package local.arcvolume;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * A tiny web server with one page, where a phone on the same home network chooses pictures for the pill.
 * It only runs while the TV shows its code, its address has a secret in it that's new each time,
 * and all it can do is take in a picture of the right size or remove one.
 */
final class PhoneServer implements Closeable {
    interface Listener {
        /** Called on a thread of its own. */
        void changed(Snap snap, boolean added);
        void locked();

        /** Settings from another TV were loaded. */
        default void settingsLoaded() { }
    }

    /** What belongs to this TV and not another: its sound system, where its pill was moved to, and the switch. */
    private static final java.util.Set<String> OWN = new java.util.HashSet<>(java.util.Arrays.asList(
            "soundbar", "soundbar_manual", "model", "sonos_picture_of", "move_left", "move_down", "on"));
    private static final int MOST_SETTINGS = 256 * 1024;

    private static final int PORT = 8642, MOST_HEADER = 16 * 1024, MOST_BODY = 3 * 1024 * 1024, TRIES = 20;
    private static final int TIMEOUT_MS = 8000, WHOLE_MS = 30000;
    private static final String LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"; // none that look alike
    private static final String TAG = "LookHearPhone";

    private final Context context;
    private final Listener listener;
    private final String input, called;
    private final String secret;
    private final ServerSocket socket;
    private final ExecutorService workers = new ThreadPoolExecutor(0, 6, 10, TimeUnit.SECONDS, new SynchronousQueue<Runnable>());
    private int wrong;
    private volatile boolean locked;

    /** With an input, the icon is only for that one. */
    PhoneServer(Context context, String secret, String input, String called, Listener listener) throws IOException {
        this.input = input;
        this.called = input == null || called == null ? "" : called;
        this.context = context.getApplicationContext() == null ? context : context.getApplicationContext();
        this.secret = secret;
        this.listener = listener;
        ServerSocket s;
        try {
            s = new ServerSocket(PORT, 8);
        } catch (IOException e) {
            s = new ServerSocket(0, 8); // something else has it
        }
        socket = s;
        new Thread("phone") {
            @Override public void run() { listen(); }
        }.start();
    }

    static String secret() {
        SecureRandom random = new SecureRandom();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 6; i++) s.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        return s.toString();
    }

    /** Where the phone finds it, without "http://", or null if the TV isn't on a home network. */
    String address() {
        InetAddress a = home();
        return a == null ? null : a.getHostAddress() + ":" + port() + "/" + secret;
    }

    int port() { return socket.getLocalPort(); }

    /** The TV's address on the home network. Not a VPN's, as phones can't reach that. */
    private static InetAddress home() {
        InetAddress found = null;
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String name = n.getName();
                boolean wired = name.startsWith("eth");
                if (!n.isUp() || n.isLoopback() || n.isPointToPoint() || !(wired || name.startsWith("wlan"))) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress() && (found == null || wired)) found = a;
                }
            }
        } catch (IOException e) {
            Log.w(TAG, "no network: " + e);
        }
        return found;
    }

    private void listen() {
        while (!socket.isClosed()) {
            try {
                final Socket s = socket.accept();
                try {
                    workers.execute(new Runnable() {
                        @Override public void run() { serve(s); }
                    });
                } catch (RejectedExecutionException e) {
                    s.close(); // too many at once
                }
            } catch (IOException e) {
                if (!socket.isClosed()) Log.w(TAG, "accept: " + e);
            }
        }
    }

    @Override public void close() {
        try {
            socket.close();
        } catch (IOException ignored) { }
        workers.shutdownNow();
    }

    private void serve(Socket s) {
        try {
            s.setSoTimeout(TIMEOUT_MS);
            InetAddress who = s.getInetAddress();
            if (who.isSiteLocalAddress() || who.isLoopbackAddress() || who.isLinkLocalAddress()) answer(s.getInputStream(), s.getOutputStream());
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "request: " + e);
        } finally {
            try {
                s.close();
            } catch (IOException ignored) { }
        }
    }

    private void answer(InputStream in, OutputStream out) throws IOException {
        long until = System.nanoTime() + WHOLE_MS * 1000000L;
        String[] lines = header(in, until).split("\r\n");
        String[] first = lines[0].split(" ");
        if (first.length < 2 || !first[1].startsWith("/")) {
            send(out, "400 Bad Request", "text/plain", bytes("Bad request"));
            return;
        }
        String path = first[1], query = "";
        int q = path.indexOf('?');
        if (q >= 0) {
            query = path.substring(q + 1);
            path = path.substring(0, q);
        }
        String[] parts = path.substring(1).split("/");
        if (locked || !same(parts[0], secret)) {
            // Phones ask for these on their own.
            if (!path.equals("/favicon.ico") && !path.startsWith("/apple-touch-icon")) miss();
            send(out, "404 Not Found", "text/plain", bytes("Not here. Scan the code on the TV again."));
            return;
        }
        boolean post = first[0].equals("POST");
        if (first[0].equals("GET") && parts.length == 1) {
            send(out, "200 OK", "text/html; charset=utf-8", page());
            return;
        }
        if (parts.length == 2 && parts[1].equals("settings")) { // copying the look to or from another TV
            if (!post) {
                send(out, "200 OK", "application/json; charset=utf-8", bytes(exportSettings()), "Content-Disposition: attachment; filename=\"look-hear-settings.json\"\r\n");
                return;
            }
            int length = length(lines);
            if (length <= 0 || length > MOST_SETTINGS) {
                send(out, "413 Payload Too Large", "text/plain", bytes("Too large"));
                return;
            }
            if (!importSettings(new String(body(in, length, until), StandardCharsets.UTF_8))) {
                send(out, "415 Unsupported Media Type", "text/plain", bytes("Not Look Hear settings"));
                return;
            }
            listener.settingsLoaded();
            send(out, "200 OK", "text/plain", bytes("Loaded"));
            return;
        }
        Snap snap = null;
        if (post && parts.length >= 2) for (Snap each : Snap.values()) if (each.name().toLowerCase(Locale.ROOT).equals(parts[1])) snap = each;
        if (snap == null || parts.length > 3 || (parts.length == 3 && !parts[2].equals("remove"))) {
            send(out, "404 Not Found", "text/plain", bytes("Not here"));
            return;
        }
        if (parts.length == 3) {
            snap.remove(where(snap));
            listener.changed(snap, false);
            send(out, "200 OK", "text/plain", bytes("Removed"));
            return;
        }
        int length = length(lines);
        if (length <= 0 || length > MOST_BODY) {
            send(out, "413 Payload Too Large", "text/plain", bytes("Too large"));
            return;
        }
        Bitmap b = picture(body(in, length, until), snap);
        if (b == null) {
            send(out, "415 Unsupported Media Type", "text/plain", bytes("Not a picture this can use"));
            return;
        }
        if (snap == Snap.ICON) Look.giveIcon(context, input);
        snap.save(where(snap), b, snap != Snap.ICON && query.equals("fill=1"));
        listener.changed(snap, true);
        send(out, "200 OK", "text/plain", bytes("Saved"));
    }

    private void miss() {
        synchronized (this) {
            if (locked || ++wrong < TRIES) return;
            locked = true; // someone's guessing
        }
        listener.locked();
    }

    /** Takes as long however much of it is right. */
    private static boolean same(String a, String b) { return MessageDigest.isEqual(bytes(a), bytes(b)); }

    /** Only a PNG with exactly the size the page makes, or null. The size is checked before it's unpacked. */
    private static Bitmap picture(byte[] data, Snap snap) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (!"image/png".equals(o.outMimeType) || o.outWidth != snap.width || o.outHeight != snap.height) return null;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }

    private static String header(InputStream in, long until) throws IOException {
        ByteArrayOutputStream got = new ByteArrayOutputStream();
        int ended = 0; // how much of the empty line has come
        while (ended < 4) {
            int b = in.read();
            if (b < 0 || got.size() >= MOST_HEADER || System.nanoTime() > until) throw new IOException("no whole header");
            got.write(b);
            ended = b == (ended % 2 == 0 ? '\r' : '\n') ? ended + 1 : b == '\r' ? 1 : 0;
        }
        return new String(got.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static int length(String[] lines) {
        for (String line : lines) {
            if (!line.regionMatches(true, 0, "Content-Length:", 0, 15)) continue;
            try {
                return Integer.parseInt(line.substring(15).trim());
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    private static byte[] body(InputStream in, int length, long until) throws IOException {
        byte[] all = new byte[length];
        for (int at = 0; at < length; ) {
            int n = in.read(all, at, length - at);
            if (n < 0 || System.nanoTime() > until) throw new IOException("only " + at + " of " + length);
            at += n;
        }
        return all;
    }

    private Context where(Snap snap) { return snap == Snap.ICON ? Look.icon(context, input) : context; }

    /** Any name, safe to have inside a script. */
    private static String quoted(String s) {
        StringBuilder all = new StringBuilder("'");
        for (char c : s.toCharArray()) {
            if (c == ' ' || c < 128 && Character.isLetterOrDigit(c)) all.append(c); else all.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
        }
        return all.append("'").toString();
    }

    private byte[] page() throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        try (InputStream in = context.getResources().openRawResource(R.raw.phone)) {
            byte[] some = new byte[8192];
            for (int n; (n = in.read(some)) > 0; ) all.write(some, 0, n);
        }
        return bytes(new String(all.toByteArray(), StandardCharsets.UTF_8).replace("'INPUT'", quoted(called)));
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    /** Every setting but this TV's own, with the kind of each, so it can be put back as it was. */
    private String exportSettings() {
        org.json.JSONObject all = new org.json.JSONObject();
        try {
            all.put("lookHear", 1);
            org.json.JSONObject values = new org.json.JSONObject();
            for (java.util.Map.Entry<String, ?> e : Style.prefs(context).getAll().entrySet()) {
                if (OWN.contains(e.getKey()) || e.getValue() == null) continue;
                Object v = e.getValue();
                String kind = v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof Float ? "f" : v instanceof String ? "s" : null;
                if (kind == null) continue;
                values.put(e.getKey(), new org.json.JSONArray().put(kind).put(v));
            }
            all.put("settings", values);
        } catch (org.json.JSONException e) {
            return "{}";
        }
        return all.toString();
    }

    /** Puts back what exportSettings wrote on another TV. This TV's own settings stay as they are. */
    private boolean importSettings(String text) {
        try {
            org.json.JSONObject all = new org.json.JSONObject(text);
            if (all.optInt("lookHear") != 1) return false;
            org.json.JSONObject values = all.getJSONObject("settings");
            android.content.SharedPreferences.Editor e = Style.prefs(context).edit();
            for (java.util.Iterator<String> keys = values.keys(); keys.hasNext(); ) {
                String key = keys.next();
                if (OWN.contains(key) || key.length() > 200) continue;
                org.json.JSONArray kv = values.getJSONArray(key);
                switch (kv.getString(0)) {
                    case "b": e.putBoolean(key, kv.getBoolean(1)); break;
                    case "i": e.putInt(key, kv.getInt(1)); break;
                    case "l": e.putLong(key, kv.getLong(1)); break;
                    case "f": e.putFloat(key, (float) kv.getDouble(1)); break;
                    case "s": if (kv.getString(1).length() <= 2000) e.putString(key, kv.getString(1)); break;
                    default: break;
                }
            }
            e.apply();
            return true;
        } catch (org.json.JSONException | RuntimeException ex) {
            return false;
        }
    }

    private static void send(OutputStream out, String status, String type, byte[] body) throws IOException { send(out, status, type, body, ""); }

    private static void send(OutputStream out, String status, String type, byte[] body, String more) throws IOException {
        out.write(bytes("HTTP/1.1 " + status + "\r\n" + more + "Content-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY"
                + "\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; img-src blob: data:; "
                + "style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'\r\n\r\n"));
        out.write(body);
        out.flush();
    }
}
