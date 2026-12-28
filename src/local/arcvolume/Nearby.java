package local.arcvolume;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Soundbars and receivers on the home network, by what they say about themselves. The search is
 * slow, so it runs on its own and never holds up a sound system that's already known.
 */
final class Nearby {
    static final class Device {
        final String address, maker, model;
        final String api; // where a Sony takes questions, or null

        Device(String address, String maker, String model) { this(address, maker, model, null); }

        Device(String address, String maker, String model, String api) {
            this.api = api;
            this.address = address;
            this.maker = maker;
            this.model = model;
        }

        @Override public String toString() { return maker + " " + model; }
    }

    private static final String[] KINDS = {
        "urn:schemas-upnp-org:device:MediaRenderer:1",
        "urn:samsung.com:device:IPControlServer:1",
        "urn:schemas-denon-com:device:ACT-Denon:1",
        "urn:schemas-sony-com:service:ScalarWebAPI:1",
    };
    private static final Pattern LOCATION = Pattern.compile("(?im)^LOCATION:\\s*(http://(\\d+\\.\\d+\\.\\d+\\.\\d+)[:/]\\S*)");
    private static final Pattern MAKER = Pattern.compile("<manufacturer>\\s*([^<]{1,60}?)\\s*</manufacturer>");
    private static final Pattern MODEL = Pattern.compile("<modelName>\\s*\\*?([^<]{1,40}?)\\s*</modelName>");
    private static final Pattern API = Pattern.compile("X_ScalarWebAPI_BaseURL>\\s*(http://(\\d+\\.\\d+\\.\\d+\\.\\d+)[:/][^<\\s]*?)/?\\s*<");
    /** Sony's newer soundbars only answer this kind of search, which AirPlay and Chromecast use too. */
    private static final String THEATRE = "_sonysmarthome";
    private static final long AGAIN_MS = 5 * 60_000;
    private static final int MOST = 40; // pages to read, in a home full of devices

    private static volatile List<Device> found = Collections.emptyList();
    private static long next;
    private static boolean busy;

    private Nearby() { }

    /** The ones found so far. Looks again now and then, for the next time this is asked. */
    static List<Device> devices() {
        synchronized (Nearby.class) {
            long now = System.nanoTime() / 1_000_000;
            if (!busy && (next == 0 || now >= next)) {
                busy = true;
                Thread search = new Thread("Nearby") {
                    @Override public void run() {
                        try {
                            List<Device> all = search();
                            if (!all.isEmpty()) found = all;
                        } finally {
                            synchronized (Nearby.class) {
                                busy = false;
                                next = System.nanoTime() / 1_000_000 + AGAIN_MS;
                            }
                        }
                    }
                };
                search.setDaemon(true);
                search.start();
            }
        }
        return found;
    }

    static List<Device> search() {
        Map<String, String> pages = new LinkedHashMap<>(); // and whose they are
        Map<String, Device> all = new LinkedHashMap<>();
        try (DatagramSocket socket = new DatagramSocket()) {
            InetAddress group = InetAddress.getByName("239.255.255.250");
            for (int i = 0; i < 2; i++) {
                for (String kind : KINDS) {
                    byte[] ask = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\n"
                            + "MX: 1\r\nST: " + kind + "\r\n\r\n").getBytes();
                    socket.send(new DatagramPacket(ask, ask.length, group, 1900));
                }
                byte[] ask = question(THEATRE);
                socket.send(new DatagramPacket(ask, ask.length, InetAddress.getByName("224.0.0.251"), 5353));
            }
            byte[] buffer = new byte[2048];
            long end = System.nanoTime() + 2_500_000_000L;
            for (long left; (left = (end - System.nanoTime()) / 1_000_000) > 0; ) {
                socket.setSoTimeout((int) left);
                DatagramPacket reply = new DatagramPacket(buffer, buffer.length);
                socket.receive(reply);
                String address = reply.getAddress().getHostAddress(), text = new String(buffer, 0, reply.getLength(), "ISO-8859-1");
                if (reply.getPort() == 5353) {
                    String model = value(text, "imName");
                    if (text.contains(THEATRE) && !model.isEmpty() && reply.getAddress().isSiteLocalAddress()) {
                        all.put(address, new Device(address, "Sony", model));
                    }
                    continue;
                }
                Matcher m = LOCATION.matcher(text);
                // Only a page of its own, on the home network.
                if (text.contains("Sonos") || !reply.getAddress().isSiteLocalAddress()
                        || !m.find() || !m.group(2).equals(address)) continue;
                if (pages.size() < MOST) pages.put(m.group(1), address);
            }
        } catch (SocketTimeoutException done) {
            // Everyone who is going to answer has.
        } catch (IOException offline) {
            // No network: there's nothing to find.
        }
        for (Map.Entry<String, String> page : pages.entrySet()) {
            Device d = describe(page.getValue(), get(page.getKey()));
            if (d != null && (d.api != null || !all.containsKey(d.address))) all.put(d.api != null ? d.address : d.address + d, d);
        }
        return new ArrayList<>(all.values());
    }

    static Device describe(String address, String page) {
        Matcher maker = MAKER.matcher(page), model = MODEL.matcher(page);
        Matcher api = API.matcher(page);
        String ask = api.find() && api.group(2).equals(address) ? api.group(1) : null;
        return model.find() ? new Device(address, maker.find() ? maker.group(1) : "", model.group(1), ask) : null;
    }

    /** Asks who offers a service. Sent from an ordinary port, so the answer comes straight back. */
    static byte[] question(String service) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] head = {0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0}, tail = {0, 0, 12, 0, 1};
        out.write(head, 0, head.length);
        for (String part : new String[] {service, "_tcp", "local"}) {
            out.write(part.length());
            out.write(part.getBytes(), 0, part.length());
        }
        out.write(tail, 0, tail.length);
        return out.toByteArray();
    }

    /** A detail such as "imName=HT-A9000" in an answer to that. The character before it is its length. */
    static String value(String answer, String key) {
        int at = answer.indexOf(key + "=");
        if (at < 1) return "";
        int from = at + key.length() + 1, to = at + answer.charAt(at - 1);
        return from < to && to <= answer.length() ? answer.substring(from, Math.min(to, from + 40)).trim() : "";
    }

    private static String get(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(700);
            c.setReadTimeout(700);
            c.setInstanceFollowRedirects(false);
            return text(c.getInputStream());
        } catch (IOException e) {
            return "";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Reads up to 64 KB of text, and closes it. */
    static String text(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream from = in) {
            byte[] b = new byte[2048];
            for (int n; out.size() < 65536 && (n = from.read(b)) > 0; ) out.write(b, 0, n);
        }
        return out.toString("UTF-8");
    }
}
