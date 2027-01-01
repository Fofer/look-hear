package local.arcvolume;

import android.content.Context;
import android.text.Html;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the sound format and sound modes from the Sonos soundbar over the home network. Read-only. */
class Sonos extends SoundSystem {
    private static final String DEVICE = "urn:schemas-upnp-org:service:DeviceProperties:1";
    private static final String RENDERING = "urn:schemas-upnp-org:service:RenderingControl:1";
    private static final Pattern INPUT = Pattern.compile("<HTAudioIn>(\\d+)</HTAudioIn>");
    private static final Pattern VALUE = Pattern.compile("<CurrentValue>(\\d+)</CurrentValue>");
    private static final Pattern VOLUME = Pattern.compile("<CurrentVolume>(\\d+)</CurrentVolume>");
    private static final Pattern ROOM = Pattern.compile("<roomName>([^<]{1,40})</roomName>");
    private static final Pattern MODEL = Pattern.compile("<modelName>([^<]{1,40})</modelName>");
    private static final int NO_INPUT = 21; // 0 and 21: nothing plugged in
    private static final long SEARCH_AGAIN_MS = 60_000;

    /** At how many different volumes another player has to match, while the saved one doesn't, to replace it. */
    private static final int WINS = 3;

    private final Context context;
    private Set<String> players = new LinkedHashSet<>(); // the ones a TV can be plugged into
    private long nextSearch;
    private String rival;
    private final Set<Integer> wins = new LinkedHashSet<>();
    private int lastVolume = -1;

    Sonos(Context context) { this.context = context; }

    @Override Sound read(Modes wanted) {
        String bar = find();
        int code = bar == null ? 0 : input(bar);
        if (!hasInput(code)) return null;
        // The name is saved with the address it belongs to, and asked for again until it's known.
        String saved = Style.prefs(context).getString("model", ""), name = null;
        if (saved.startsWith(bar + "|")) name = saved.substring(bar.length() + 1);
        if (name == null) name = name(bar);
        if (name != null) Style.prefs(context).edit().putString("model", bar + "|" + name).apply();
        return new Sound(name != null ? name : "Sonos", Format.decode(code), wanted.any() ? modes(bar, wanted) : Modes.NONE);
    }

    /**
     * This TV's own player, or null if it isn't known yet. A home can have several with a
     * TV, but over HDMI a TV and its player share a volume, so that tells them apart. The TV
     * can miss the last of several quick steps, so one mismatch doesn't mean it's the wrong one.
     */
    String find() {
        if (manual(context) != null) return manual(context); // no searching, as it may be out of reach of a search
        String saved = saved();
        int volume = tvVolume();
        boolean settled = lastVolume == -1 || volume == lastVolume; // while it's changing, one can be behind
        lastVolume = volume;
        if (saved == null) {
            String found = settled ? match(volume, true) : null;
            if (found != null) save(found);
            return found;
        }
        if (volume <= 0 || !settled) return saved; // nothing to compare
        int own = volume(saved);
        if (same(own, volume)) {
            rival = null;
            return saved;
        }
        String found = match(volume, own < 0);
        if (found == null || found.equals(saved)) return saved;
        if (!found.equals(rival)) {
            rival = found;
            wins.clear();
        }
        wins.add(volume);
        // One that no longer answers has probably got a new address.
        if (own >= 0 && wins.size() < WINS) return saved;
        rival = null;
        save(found);
        return found;
    }

    /** The only player that has a TV's sound and this volume, or null if there are none or several. */
    private String match(int volume, boolean first) {
        long now = System.nanoTime() / 1_000_000;
        if (nextSearch == 0 || now >= nextSearch) {
            nextSearch = now + SEARCH_AGAIN_MS;
            Set<String> found = new LinkedHashSet<>();
            for (String address : search()) if (input(address) > 0) found.add(address);
            if (!found.isEmpty()) players = found;
        }
        String match = null;
        for (String address : players) {
            if (!hasInput(input(address))) continue;
            // With only one in the home there's nothing to mix up.
            if (first && players.size() == 1) return address;
            if (volume <= 0 || !same(volume(address), volume)) continue;
            if (match != null) return null; // the next volume change will tell
            match = address;
        }
        return match;
    }

    private static boolean same(int a, int b) { return a >= 0 && Math.abs(a - b) <= 1; }

    /** The one typed in the settings, or else the one found. */
    String saved() {
        String manual = manual(context);
        return manual != null ? manual : Style.prefs(context).getString("soundbar", null);
    }

    /** The address typed in the settings, or null to find it by itself. */
    static String manual(android.content.Context c) {
        String a = Style.prefs(c).getString("soundbar_manual", "");
        return a.isEmpty() ? null : a;
    }

    static void saveManual(android.content.Context c, String address) {
        Style.prefs(c).edit().putString("soundbar_manual", address == null ? "" : address).apply();
    }

    /** Four numbers with dots, on a home network. */
    static boolean homeAddress(String s) {
        if (!s.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        for (String part : s.split("\\.")) if (Integer.parseInt(part) > 255) return false;
        try {
            return InetAddress.getByName(s).isSiteLocalAddress();
        } catch (java.net.UnknownHostException e) {
            return false;
        }
    }

    void save(String address) { Style.prefs(context).edit().putString("soundbar", address).apply(); }

    int tvVolume() { return tvVolume(context); }

    /** One player's volume in percent, or -1 if it can't be read. */
    int volume(String address) {
        return ask(address, "/MediaRenderer/RenderingControl/Control", RENDERING, "GetVolume",
                "<InstanceID>0</InstanceID><Channel>Master</Channel>", VOLUME);
    }

    private static boolean hasInput(int code) { return code != 0 && code != NO_INPUT; }

    /** Addresses of the Sonos players on the home network. */
    Set<String> search() {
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
    int input(String address) {
        return Math.max(0, ask(address, "/DeviceProperties/Control", DEVICE, "GetZoneInfo", "", INPUT));
    }

    static Modes modes(String address, Modes wanted) {
        boolean speech = wanted.speech && setting(address, "DialogLevel") > 0;
        // Ultra soundbars keep the level when it's switched off, and have a separate switch.
        // Others don't know this setting and give an error, which is -1 here.
        if (speech) speech = setting(address, "SpeechEnhanceEnabled") != 0;
        return new Modes(wanted.night && setting(address, "NightMode") > 0, speech);
    }

    /** Turns Night Sound on or off. Whether the player said it did. */
    static boolean setNight(String address, boolean on) { return change(address, "NightMode", on ? 1 : 0); }

    /** Turns Speech Enhancement on or off. Ultra soundbars have a switch of its own and keep their level. */
    static boolean setSpeech(String address, boolean on) {
        if (setting(address, "SpeechEnhanceEnabled") >= 0) {
            if (on && setting(address, "DialogLevel") <= 0) change(address, "DialogLevel", 1);
            return change(address, "SpeechEnhanceEnabled", on ? 1 : 0);
        }
        return change(address, "DialogLevel", on ? 1 : 0);
    }

    /**
     * The volume limit: how loud the Sonos's 100 is, as a share of the most it can do. 100 without one, or -1 if it has
     * none to set. The volume still goes from 0 to 100, over a smaller range.
     */
    static int limit(String address) {
        int now = setting(address, "VolumeScalingFactor");
        return now < 1 || now > 100 ? -1 : now;
    }

    /**
     * Sets the limit, and moves the volume with it so it sounds the same: turned down before a higher limit, and after a
     * lower one, so it's never louder on the way. Whether it took.
     */
    static boolean setLimit(String address, int next) {
        int now = limit(address), volume = ask(address, "/MediaRenderer/RenderingControl/Control", RENDERING, "GetVolume",
                "<InstanceID>0</InstanceID><Channel>Master</Channel>", VOLUME);
        if (now < 0 || volume < 0) return false;
        int same = volume == 0 ? 0 : Math.max(1, Math.min(100, Math.round(volume * now / (float) next)));
        if (next > now) setVolume(address, same);
        if (!change(address, "VolumeScalingFactor", next)) {
            if (next > now) setVolume(address, volume);
            return false;
        }
        if (next < now) setVolume(address, same);
        return true;
    }

    private static void setVolume(String address, int volume) {
        String body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>"
                + "<u:SetVolume xmlns:u=\"" + RENDERING + "\"><InstanceID>0</InstanceID><Channel>Master</Channel>"
                + "<DesiredVolume>" + volume + "</DesiredVolume></u:SetVolume></s:Body></s:Envelope>";
        fetch(address, "/MediaRenderer/RenderingControl/Control", RENDERING + "#SetVolume", body);
    }

    private static boolean change(String address, String name, int value) {
        String body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>"
                + "<u:SetEQ xmlns:u=\"" + RENDERING + "\"><InstanceID>0</InstanceID><EQType>" + name + "</EQType>"
                + "<DesiredValue>" + value + "</DesiredValue></u:SetEQ></s:Body></s:Envelope>";
        return fetch(address, "/MediaRenderer/RenderingControl/Control", RENDERING + "#SetEQ", body).contains("SetEQResponse");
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

    private static final Pattern MEMBER = Pattern.compile("<ZoneGroupMember ([^>]*)>");
    private static final Pattern LOCATION = Pattern.compile("Location=\"http://([0-9.]{7,15}):1400/");

    /**
     * The rooms in the home, one address each, as the Sonos app lists them: not the surrounds, subs or the second of a
     * pair, which are hidden. Empty if the player can't say.
     */
    static List<String> rooms(String address) {
        String body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>"
                + "<u:GetZoneGroupState xmlns:u=\"" + TOPOLOGY + "\"></u:GetZoneGroupState></s:Body></s:Envelope>";
        String page = fetch(address, "/ZoneGroupTopology/Control", TOPOLOGY + "#GetZoneGroupState", body)
                .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&"); // the list comes escaped
        List<String> rooms = new ArrayList<>();
        Matcher m = MEMBER.matcher(page);
        while (m.find()) {
            if (m.group(1).contains("Invisible=\"1\"")) continue;
            Matcher at = LOCATION.matcher(m.group(1));
            if (at.find() && !rooms.contains(at.group(1))) rooms.add(at.group(1));
        }
        return rooms;
    }

    private static final String TOPOLOGY = "urn:schemas-upnp-org:service:ZoneGroupTopology:1";

    private static final Pattern PICTURE = Pattern.compile("<url>(/img/[A-Za-z0-9_-]{1,40}\\.png)</url>");

    /** The small picture of itself that a player has, as in the Sonos app, or null. It comes from the player, not the internet. */
    static android.graphics.Bitmap picture(String address) {
        Matcher m = PICTURE.matcher(fetch(address, "/xml/device_description.xml", null, null));
        if (!m.find()) return null;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("http://" + address + ":1400" + m.group(1)).openConnection();
            c.setConnectTimeout(700);
            c.setReadTimeout(700);
            c.setInstanceFollowRedirects(false);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[4096];
                for (int n; (n = in.read(b)) > 0 && out.size() < 262144; ) out.write(b, 0, n);
            }
            byte[] png = out.toByteArray();
            return android.graphics.BitmapFactory.decodeByteArray(png, 0, png.length);
        } catch (IOException e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** The model and room, such as "Sonos Amp (Bedroom)", or null if it doesn't answer. */
    static String name(String address) {
        String page = fetch(address, "/xml/device_description.xml", null, null);
        Matcher model = MODEL.matcher(page), room = ROOM.matcher(page);
        if (!model.find()) return null;
        return room.find() ? model.group(1) + " (" + Html.fromHtml(room.group(1), 0) + ")" : model.group(1);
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
