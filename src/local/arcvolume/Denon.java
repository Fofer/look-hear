package local.arcvolume;

import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Denon and Marantz receivers, over their text commands. Read-only. Not tried on a real one yet:
 * it follows what other projects recorded. Many accept only one connection at a time, so this
 * one is closed right after asking, and a receiver that's busy with another app is left alone.
 */
class Denon extends Neighbor {
    private static final String[] QUESTIONS = {"PW?", "SI?", "MV?", "SYSDA ?", "SSINFAISSIG ?", "SSINFAISFOR ?"};
    /** Inputs without a picture, which can't be the TV. */
    private static final Set<String> MUSIC = new HashSet<>(Arrays.asList("NET", "TUNER", "PHONO", "CD", "HDRADIO", "BT",
            "USB", "USB/IPOD", "IPOD", "SERVER", "IRADIO", "FAVORITES", "PANDORA", "SPOTIFY", "SIRIUSXM"));
    private static final String[] SIGNALS = {"", "Analog", "PCM", "Dolby Digital", "Dolby TrueHD", "Dolby Atmos", "DTS",
            "", "DTS-HD", "DTS-HD", "", "", "", "", "", "", "", "AAC"};
    private static final Pattern LAYOUT = Pattern.compile("(\\d)/(\\d)/\\.(\\d)|(\\d)(\\d)(\\d)");

    int port = 23;

    Denon(Context context) { super(context); }

    @Override boolean makes(Nearby.Device d) {
        String maker = d.maker.toUpperCase(Locale.ROOT), model = d.model.toUpperCase(Locale.ROOT);
        return (maker.contains("DENON") || maker.contains("MARANTZ")) && !model.startsWith("HEOS") && !model.contains("DENON HOME");
    }

    @Override Answer ask(Nearby.Device d) throws IOException {
        return answer(d, talk(d.address));
    }

    private String talk(String address) throws IOException {
        StringBuilder heard = new StringBuilder();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(address, port), 700);
            OutputStream out = s.getOutputStream();
            InputStream in = s.getInputStream();
            byte[] b = new byte[1024];
            for (String question : QUESTIONS) {
                out.write((question + "\r").getBytes("US-ASCII"));
                out.flush();
                String start = question.replace("?", "").trim();
                // It answers within 200 ms, and may say other things in between.
                long end = System.nanoTime() + 300_000_000L;
                for (long left; line(heard, start) == null && (left = (end - System.nanoTime()) / 1_000_000) > 0; ) {
                    s.setSoTimeout((int) left);
                    try {
                        int n = in.read(b);
                        if (n < 0) throw new IOException("closed"); // it's talking to something else
                        heard.append(new String(b, 0, n, "ISO-8859-1"));
                    } catch (SocketTimeoutException silent) {
                        break; // it doesn't know this one
                    }
                }
                if (heard.length() == 0) throw new IOException("silent");
                if (start.equals("PW") && "STANDBY".equals(line(heard, "PW"))) break;
                try {
                    Thread.sleep(50); // it can miss what comes sooner
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
            }
        }
        return heard.toString();
    }

    /** What followed start in the newest whole line that has it, or null. */
    static String line(CharSequence heard, String start) {
        String all = heard.toString(), found = null;
        for (String line : all.substring(0, all.lastIndexOf('\r') + 1).split("[\r\n]+")) {
            if (!line.startsWith(start) || line.startsWith("MVMAX")) continue;
            found = line.substring(start.length()).replaceAll("\\p{Cntrl}", "").trim();
        }
        return found;
    }

    static Answer answer(Nearby.Device d, String heard) {
        String input = line(heard, "SI");
        if (!"ON".equals(line(heard, "PW")) || input == null || MUSIC.contains(input)) return null;
        String said = clean(line(heard, "SYSDA")), code = clean(line(heard, "SSINFAISSIG")), layout = clean(line(heard, "SSINFAISFOR"));
        Matcher m = LAYOUT.matcher(layout);
        String channels = "";
        if (m.matches()) {
            int i = m.group(1) != null ? 1 : 4;
            int main = Integer.parseInt(m.group(i)) + Integer.parseInt(m.group(i + 1));
            if (main > 0) channels = main + "." + m.group(i + 2);
        }
        String signal = "";
        if (code.matches("\\d\\d") && Integer.parseInt(code) < SIGNALS.length) signal = SIGNALS[Integer.parseInt(code)];
        Format format = Format.NONE;
        // Newer firmware can give a name where others give the channels. The more exact one counts.
        for (String name : new String[] {said, layout, signal}) {
            Format f = Format.named(name, channels);
            if (format.equals(Format.NONE) || f.toString().contains("Atmos") || f.toString().contains("DTS:X")) format = f.equals(Format.NONE) ? format : f;
        }
        String maker = d.maker.toUpperCase(Locale.ROOT).contains("MARANTZ") ? "Marantz" : "Denon";
        String name = d.model.toUpperCase(Locale.ROOT).startsWith(maker.toUpperCase(Locale.ROOT)) ? d.model : maker + " " + d.model;
        return new Answer(new Sound(name, format, Modes.NONE, join(said, code, layout)), volume(line(heard, "MV")));
    }

    private static String clean(String s) { return s == null ? "" : s; }

    private static String join(String... parts) {
        StringBuilder all = new StringBuilder();
        for (String p : parts) if (!p.isEmpty()) all.append(all.length() > 0 ? ", " : "").append(p);
        return all.toString();
    }

    /** "35" and "355" are 35 and 35.5. */
    private static int volume(String said) {
        if (said == null || !said.matches("\\d{2,3}")) return -1;
        return Integer.parseInt(said.substring(0, 2));
    }
}
