package local.arcvolume;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the sound format and sound modes from the Sonos soundbar over the home network. Read-only. */
final class Sonos extends SoundSystem {
    private static final String DEVICE = "urn:schemas-upnp-org:service:DeviceProperties:1";
    private static final String RENDERING = "urn:schemas-upnp-org:service:RenderingControl:1";
    private static final Pattern INPUT = Pattern.compile("<HTAudioIn>(\\d+)</HTAudioIn>");
    private static final Pattern VALUE = Pattern.compile("<CurrentValue>(\\d+)</CurrentValue>");
    private static final Pattern MODEL = Pattern.compile("<modelName>([^<]{1,40})</modelName>");
    private static final int NO_INPUT = 21; // 0 and 21: nothing plugged in
    private static final long SEARCH_AGAIN_MS = 60_000;

    private final Context context;
    private long nextSearch;

    Sonos(Context context) { this.context = context; }

    @Override Sound read(Modes wanted) {
        int code = current();
        String bar = Style.prefs(context).getString("soundbar", null);
        if (code == 0 || bar == null) return null;
        // The model's name is saved with the address it belongs to, and asked for again until it's known.
        String saved = Style.prefs(context).getString("model", ""), name = null;
        if (saved.startsWith(bar + " ")) name = saved.substring(bar.length() + 1);
        if (name == null) name = model(bar);
        if (name != null) Style.prefs(context).edit().putString("model", bar + " " + name).apply();
        return new Sound(name != null ? name : "Sonos", Format.decode(code), wanted.any() ? modes(bar, wanted) : Modes.NONE);
    }

    /** The soundbar's input code, or 0 if there is none. */
    private int current() {
        String saved = Style.prefs(context).getString("soundbar", null);
        int code = saved == null ? 0 : input(saved);
        if (hasInput(code)) return code;
        long now = System.nanoTime() / 1_000_000;
        if (nextSearch != 0 && now < nextSearch) return 0;
        nextSearch = now + SEARCH_AGAIN_MS;
        for (String address : search()) {
            code = input(address);
            if (hasInput(code)) {
                Style.prefs(context).edit().putString("soundbar", address).apply();
                return code;
            }
        }
        return 0;
    }

    private static boolean hasInput(int code) { return code != 0 && code != NO_INPUT; }

    /** Addresses of the Sonos players on the home network. */
    static Set<String> search() {
        Set<String> found = new LinkedHashSet<>();
        byte[] ask = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\n"
                + "MX: 1\r\nST: urn:schemas-upnp-org:device:ZonePlayer:1\r\n\r\n").getBytes();
        try (DatagramSocket socket = new DatagramSocket()) {
            InetAddress group = InetAddress.getByName("239.255.255.250");
            for (int i = 0; i < 3; i++) socket.send(new DatagramPacket(ask, ask.length, group, 1900));
            byte[] buffer = new byte[2048];
            long end = System.nanoTime() + 2_000_000_000L;
            for (long left; (left = (end - System.nanoTime()) / 1_000_000) > 0; ) {
                socket.setSoTimeout((int) left);
                DatagramPacket reply = new DatagramPacket(buffer, buffer.length);
                socket.receive(reply);
                if (reply.getAddress().isSiteLocalAddress()
                        && new String(buffer, 0, reply.getLength()).contains("Sonos")) {
                    found.add(reply.getAddress().getHostAddress());
                }
            }
        } catch (SocketTimeoutException done) {
            // Everyone who is going to answer has.
        } catch (IOException offline) {
            // No network: show no format.
        }
        return found;
    }

    /** One player's HTAudioIn value, or 0 if it can't be read. */
    static int input(String address) {
        return Math.max(0, ask(address, "/DeviceProperties/Control", DEVICE, "GetZoneInfo", "", INPUT));
    }

    static Modes modes(String address, Modes wanted) {
        boolean speech = wanted.speech && setting(address, "DialogLevel") > 0;
        // Ultra soundbars keep the level when it's switched off, and have a separate switch.
        // Others don't know this setting and give an error, which is -1 here.
        if (speech) speech = setting(address, "SpeechEnhanceEnabled") != 0;
        return new Modes(wanted.night && setting(address, "NightMode") > 0, speech);
    }

    private static int setting(String address, String name) {
        return ask(address, "/MediaRenderer/RenderingControl/Control", RENDERING, "GetEQ",
                "<InstanceID>0</InstanceID><EQType>" + name + "</EQType>", VALUE);
    }

    /** Calls one of the player's read-only actions and returns the number in its answer, or -1. */
    private static int ask(String address, String path, String service, String action, String arguments,
            Pattern answer) {
        String body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>"
                + "<u:" + action + " xmlns:u=\"" + service + "\">" + arguments + "</u:" + action + ">"
                + "</s:Body></s:Envelope>";
        Matcher m = answer.matcher(fetch(address, path, service + "#" + action, body));
        try {
            return m.find() ? Integer.parseInt(m.group(1)) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** The model's name, or null if it doesn't answer. */
    static String model(String address) {
        Matcher m = MODEL.matcher(fetch(address, "/xml/device_description.xml", null, null));
        return m.find() ? m.group(1) : null;
    }

    /** Gets a page from a player, or posts body to it if there is one. Empty if that fails. */
    private static String fetch(String address, String path, String action, String body) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("http://" + address + ":1400" + path).openConnection();
            c.setConnectTimeout(700);
            c.setReadTimeout(700);
            c.setInstanceFollowRedirects(false);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
                c.setRequestProperty("SOAPACTION", "\"" + action + "\"");
                c.getOutputStream().write(body.getBytes("UTF-8"));
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[2048];
                for (int n; (n = in.read(b)) > 0 && out.size() < 65536; ) out.write(b, 0, n);
            }
            return out.toString("UTF-8");
        } catch (IOException e) {
            return "";
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
