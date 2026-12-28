package local.arcvolume;

import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Sony soundbars and receivers. Read-only. Not tried on a real one yet: it follows what other
 * projects recorded. Older ones have a web interface with a place for the sound format, but may
 * leave it out for the TV. The Bravia Theatre ones only tell apps signed in to a Sony account.
 */
class SonyAudio extends Neighbor {
    private static final Pattern MODEL = Pattern.compile("(HT|STR|TA)-.+|.*THEATRE (BAR|QUAD|TRIO|SYSTEM).*");
    private static final Pattern REPLY = Pattern.compile("\\{[^{}]*\\}");

    int port = 33336;

    SonyAudio(Context context) { super(context); }

    @Override boolean makes(Nearby.Device d) { // the brand's TVs and speakers answer too
        return d.maker.toUpperCase(Locale.ROOT).startsWith("SONY") && MODEL.matcher(d.model.toUpperCase(Locale.ROOT)).matches();
    }

    @Override Answer ask(Nearby.Device d) throws IOException, JSONException {
        return d.api != null ? older(d) : theatre(d);
    }

    private Answer older(Nearby.Device d) throws IOException, JSONException {
        JSONObject power = (JSONObject) call(d, "system", "getPowerStatus", "1.1", null);
        if (!"active".equals(power.optString("status"))) return null;
        JSONObject playing = first(call(d, "avContent", "getPlayingContentInfo", "1.2", new JSONObject().put("output", "")));
        String from = playing.optString("source", playing.optString("uri"));
        if (!from.startsWith("extInput:") || from.startsWith("extInput:btAudio") || from.startsWith("extInput:line")) return null;
        JSONObject sound = playing.optJSONObject("audioInfo");
        if (sound == null) sound = first(playing.optJSONArray("audioInfo"));
        String codec = sound.optString("codec").trim(), channels = sound.optString("channel").trim();

        JSONObject level = first(call(d, "audio", "getVolumeInformation", "1.1", new JSONObject().put("output", "")));
        int volume = level.optInt("volume", -1), max = level.optInt("maxVolume", 100);
        if (volume >= 0 && max > 0) volume = "on".equals(level.optString("mute")) ? 0 : Math.round(volume * 100f / max);
        boolean night = false, voice = false;
        try {
            JSONArray settings = (JSONArray) call(d, "audio", "getSoundSettings", "1.1", new JSONObject().put("target", ""));
            for (int i = 0; i < settings.length(); i++) {
                JSONObject s = settings.getJSONObject(i);
                String target = s.optString("target"), value = s.optString("currentValue");
                if (target.equals("nightMode")) night = value.equals("on");
                if (target.equals("voice")) voice = !value.isEmpty() && !value.equals("off"); // or type1 to type3
            }
        } catch (IOException unknown) {
            // Receivers may not have any.
        }
        return new Answer(new Sound("Sony " + d.model, Format.named(codec, channels.matches("\\d\\.\\d.*") ? channels.substring(0, 3) : ""),
                new Modes(night, voice), (codec + " " + channels).trim()), volume);
    }

    /** Calls a method that only reads, and returns the first part of its result. */
    private static Object call(Nearby.Device d, String service, String method, String version, JSONObject about) throws IOException, JSONException {
        JSONArray params = new JSONArray();
        if (about != null) params.put(about);
        byte[] ask = new JSONObject().put("method", method).put("id", 1).put("params", params).put("version", version)
                .toString().getBytes("UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(d.api + "/" + service).openConnection();
        try {
            c.setConnectTimeout(700);
            c.setReadTimeout(1500);
            c.setInstanceFollowRedirects(false);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.getOutputStream().write(ask);
            JSONObject answer = new JSONObject(Nearby.text(c.getInputStream()));
            JSONArray result = answer.optJSONArray("result");
            if (result == null || result.length() == 0) throw new IOException(method + ": " + answer);
            return result.get(0);
        } finally {
            c.disconnect();
        }
    }

    /** A receiver answers for each of its zones, and the main one comes first. */
    private static JSONObject first(Object list) {
        JSONObject one = list instanceof JSONArray ? ((JSONArray) list).optJSONObject(0) : null;
        return one == null ? new JSONObject() : one;
    }

    private Answer theatre(Nearby.Device d) throws IOException, JSONException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(d.address, port), 700);
            String name = "Sony " + d.model, power = get(s, 1, "main.power");
            // It only says this until its owner allows more, which isn't for this app to change.
            if (power.equals("ERR")) return new Answer(new Sound(name, Format.NONE, Modes.NONE, "External control is off"), -1);
            if (!power.equals("on")) return null;
            String input = get(s, 2, "main.input");
            if (!input.equals("tv") && !input.startsWith("hdmi")) return null;
            String volume = get(s, 3, "main.volumestep");
            Modes modes = new Modes(get(s, 4, "audio.nightmode").equals("on"), get(s, 5, "audio.voiceenhancer").equals("upon"));
            return new Answer(new Sound(name, Format.NONE, modes, ""), volume.matches("\\d{1,3}") ? Integer.parseInt(volume) : -1);
        }
    }

    /** Asks for one value. Answers aren't on lines of their own, and news can come in between. */
    private static String get(Socket s, int id, String feature) throws IOException, JSONException {
        JSONObject ask = new JSONObject().put("id", id).put("type", "get").put("feature", feature);
        OutputStream out = s.getOutputStream();
        out.write((ask + "\n").getBytes("UTF-8"));
        out.flush();
        InputStream in = s.getInputStream();
        StringBuilder heard = new StringBuilder();
        byte[] b = new byte[2048];
        long end = System.nanoTime() + 1_000_000_000L;
        for (long left; heard.length() < 65536 && (left = (end - System.nanoTime()) / 1_000_000) > 0; ) {
            s.setSoTimeout((int) left);
            int n;
            try {
                n = in.read(b);
            } catch (SocketTimeoutException silent) {
                break;
            }
            if (n < 0) throw new IOException("closed");
            heard.append(new String(b, 0, n, "ISO-8859-1"));
            Matcher m = REPLY.matcher(heard);
            while (m.find()) {
                JSONObject reply = new JSONObject(m.group());
                if (reply.optInt("id") == id && reply.optString("type").equals("result")) return reply.optString("value");
            }
        }
        if (id == 1) throw new IOException("silent");
        return ""; // it doesn't know this one
    }
}
