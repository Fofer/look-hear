package local.arcvolume;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * JBL Bar soundbars that use the JBL One app. They tell whoever has signed up when the TV's
 * sound format changes, and can't be asked for it, so it isn't known until the first change.
 * Nothing is changed on them. Not tried on a real one yet: it follows what other projects found.
 */
class Jbl extends Neighbor {
    private static final Pattern STREAM = Pattern.compile("\"tv_stream_info\"\\s*:\\s*(\\{[^{}]*\\})");
    private static final Pattern LENGTH = Pattern.compile("(?im)^Content-Length:\\s*(\\d{1,6})\\s*$");
    private static final int LARGEST = 65536;

    int port = 49152;
    /** One for the whole app, as what it has heard would be lost with it. */
    private static Listener listener;

    Jbl(Context context) { super(context); }

    @Override boolean makes(Nearby.Device d) {
        String all = d.toString().toUpperCase(Locale.ROOT);
        return (all.contains("JBL") || all.contains("HARMAN")) && d.model.toUpperCase(Locale.ROOT).contains("BAR");
    }

    @Override Answer ask(Nearby.Device d) throws IOException {
        Listener l;
        synchronized (Jbl.class) {
            if (listener == null || !listener.isAlive() || !listener.address.equals(d.address)) {
                if (listener != null) listener.end();
                listener = null;
                Listener fresh = new Listener(context.getApplicationContext() == null ? context : context.getApplicationContext(), d.address, port);
                fresh.start();
                listener = fresh;
            }
            l = listener;
        }
        JSONObject stream = l.stream;
        String codec = "", kind = "", channels = "";
        if (stream != null) {
            codec = stream.optString("codec_type").trim();
            kind = stream.optString("proc_type").trim();
            channels = channels(stream.optInt("channels"));
            if (codec.isEmpty() && kind.isEmpty()) return null; // nothing from the TV
        }
        String name = d.model.toUpperCase(Locale.ROOT).startsWith("JBL") ? d.model : "JBL " + d.model;
        return new Answer(new Sound(name, Format.named((kind + " " + codec).trim(), channels), Modes.NONE,
                stream == null ? "waiting for a change" : (kind + " " + codec + " " + channels).trim()), -1);
    }

    private static String channels(int count) {
        return count <= 0 ? "" : count <= 2 ? count + ".0" : count - 1 + ".1";
    }

    /** The TV's stream in what a soundbar sent, or null. It's JSON inside XML inside XML. */
    static JSONObject stream(String text) {
        for (int i = 0; i < 4; i++) {
            Matcher m = STREAM.matcher(text);
            if (m.find()) {
                try {
                    return new JSONObject(m.group(1));
                } catch (JSONException e) {
                    return null;
                }
            }
            text = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
        }
        return null;
    }

    /** Signs up with a soundbar and hears from it, until it's gone or the labels are hidden. */
    private static final class Listener extends Thread {
        private static final int SIGNED_UP_S = 300, RENEW_MS = 240_000;

        final String address;
        volatile JSONObject stream;
        private final Context context;
        private final int port;
        private final ServerSocket server;
        private String id;

        Listener(Context context, String address, int port) throws IOException {
            super("Jbl");
            setDaemon(true);
            this.context = context;
            this.address = address;
            this.port = port;
            server = new ServerSocket(0);
            try {
                signUp();
            } catch (IOException e) {
                server.close();
                throw e;
            }
        }

        void end() {
            try {
                server.close();
            } catch (IOException e) {
                // It's as good as closed.
            }
        }

        @Override public void run() {
            long renew = System.nanoTime() / 1_000_000 + RENEW_MS;
            try {
                while (true) {
                    long left = renew - System.nanoTime() / 1_000_000;
                    if (left <= 0) {
                        if (!wanted(context)) break;
                        signUp();
                        renew = System.nanoTime() / 1_000_000 + RENEW_MS;
                        continue;
                    }
                    server.setSoTimeout((int) left);
                    try (Socket s = server.accept()) {
                        if (s.getInetAddress().getHostAddress().equals(address)) hear(s);
                    } catch (SocketTimeoutException time) {
                        // To sign up again.
                    }
                }
                request("UNSUBSCRIBE", "SID: " + id + "\r\n");
            } catch (IOException gone) {
                // The next time the pill opens it starts over.
            } finally {
                end();
            }
        }

        private void hear(Socket s) {
            try {
                s.setSoTimeout(1500);
                String said = message(s.getInputStream());
                s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes("US-ASCII"));
                JSONObject now = stream(said);
                if (now != null) stream = now; // others are about its volume and such
            } catch (IOException e) {
                // It'll say so again when it changes.
            }
        }

        private void signUp() throws IOException {
            String answer = request("SUBSCRIBE", id != null ? "SID: " + id + "\r\nTIMEOUT: Second-" + SIGNED_UP_S + "\r\n" : null);
            Matcher m = Pattern.compile("(?im)^SID:\\s*(\\S+)").matcher(answer);
            if (!answer.matches("(?s)HTTP/1\\.\\d 20[02].*") || (id == null && !m.find())) throw new IOException("refused");
            if (id == null) id = m.group(1);
        }

        private String request(String method, String headers) throws IOException {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(address, port), 700);
                s.setSoTimeout(1500);
                if (headers == null) {
                    headers = "CALLBACK: <http://" + s.getLocalAddress().getHostAddress() + ":" + server.getLocalPort() + "/>\r\n"
                            + "NT: upnp:event\r\nTIMEOUT: Second-" + SIGNED_UP_S + "\r\n";
                }
                s.getOutputStream().write((method + " /upnp/event/rendercontrol1 HTTP/1.1\r\nHOST: " + address + ":" + port + "\r\n"
                        + headers + "Connection: close\r\n\r\n").getBytes("US-ASCII"));
                return message(s.getInputStream());
            }
        }

        /** One HTTP message: its headers, and as much of a body as they promise. */
        private static String message(InputStream in) throws IOException {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] b = new byte[2048];
            while (all.size() < LARGEST) {
                String text = all.toString("UTF-8");
                int body = text.indexOf("\r\n\r\n");
                if (body >= 0) {
                    Matcher m = LENGTH.matcher(text.substring(0, body));
                    boolean chunked = text.substring(0, body).toLowerCase(Locale.ROOT).contains("chunked");
                    if (m.find() ? all.size() >= text.substring(0, body).getBytes("UTF-8").length + 4 + Integer.parseInt(m.group(1))
                            : !chunked || text.endsWith("\r\n0\r\n\r\n")) break;
                }
                int n = in.read(b);
                if (n < 0) break;
                all.write(b, 0, n);
            }
            return all.toString("UTF-8");
        }
    }
}
