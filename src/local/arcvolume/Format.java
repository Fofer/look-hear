package local.arcvolume;

/** A sound format as shown in the pill: Dolby's mark, if any, and up to two short lines. */
final class Format {
    static final Format NONE = new Format(false, "");
    static final Format STEREO = new Format(false, "Stereo");
    static final Format MONO = new Format(false, "Mono");

    final boolean dolby;
    final boolean full; // the whole Dolby logo instead of just its symbol
    final String text; // lines are separated by \n

    private Format(boolean dolby, String text) { this(dolby, false, text); }

    private Format(boolean dolby, boolean full, String text) {
        this.dolby = dolby;
        this.full = full;
        this.text = text;
    }

    /**
     * Decodes Sonos's HTAudioIn value, which Sonos does not document. Meanings are
     * from the SoCo project: the low 16 bits are the codec, and the top byte and
     * the next four bits are the main and subwoofer channels. Unknown values show nothing.
     */
    static Format decode(int code) {
        if (code == 2) return STEREO;
        if (code == 7) return new Format(true, "2.0");
        if (code == 18) return new Format(true, "DD 5.1");
        int main = code >>> 24, sub = (code >> 20) & 0xF;
        String channels = main == 0 ? "" : main + "." + sub;
        switch (code & 0xFFFF) {
            case 2: return main == 1 && sub == 0 ? MONO : main <= 2 ? STEREO : new Format(false, "PCM\n" + channels);
            // Uncompressed sound in a Dolby wrapper, which the Apple TV can use even for plain stereo.
            case 62: return main == 1 && sub == 0 ? MONO : main == 2 && sub == 0 ? STEREO
                    : new Format(true, ("PCM " + channels).trim());
            case 56: case 57: return new Format(true, main <= 2 ? channels : "DD " + channels);
            case 58: return new Format(true, ("DD+ " + channels).trim());
            case 59: case 61: case 63: return new Format(true, "Atmos");
            case 60: return new Format(true, ("HD " + channels).trim());
            case 64: return new Format(false, ("AAC\n" + channels).trim());
            case 65: case 66: case 67: return new Format(false, ("DTS\n" + channels).trim());
            default: return NONE;
        }
    }

    /**
     * Makes sense of a name such as "Dolby Audio - DD+", "DDP" or "MAT_PCM", with channels such as
     * "5.1" if they're known. Unknown names show nothing.
     */
    static Format named(String name, String channels) {
        String n = " " + name.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9+:]+", " ").trim() + " ";
        boolean small = channels.startsWith("1.") || channels.startsWith("2.");
        if (n.contains("ATMOS")) return new Format(true, "Atmos");
        if (n.contains("DTS:X") || n.contains(" DTSX ") || n.contains(" DTS X ")) return new Format(false, "DTS:X");
        if (n.contains("TRUEHD") || n.contains("TRUE HD") || n.contains("MLP") || n.contains("DOLBY HD")) return new Format(true, ("HD " + channels).trim());
        if (n.contains(" DD+") || n.contains(" DDP") || n.contains("DIGITAL PLUS") || n.contains("DIGITAL+") || n.contains("EAC3") || n.contains("E AC 3")
                || n.contains("E AC3")) return new Format(true, ("DD+ " + channels).trim());
        if (n.contains(" DD ") || n.contains("DOLBY DIGITAL") || n.contains(" AC3") || n.contains(" AC 3")) return new Format(true, small ? channels : ("DD " + channels).trim());
        // A Dolby wrapper that holds Atmos or uncompressed sound, and it doesn't say which.
        if (n.contains(" MAT ")) return new Format(true, "MAT");
        if (n.contains(" DTS")) return new Format(false, ("DTS\n" + channels).trim());
        if (n.contains(" AAC ")) return new Format(false, ("AAC\n" + channels).trim());
        if (n.contains(" ZERO ")) return NONE; // silence
        if (n.contains("PCM ") || n.contains(" ANALOG ")) {
            return channels.startsWith("1.") ? MONO : small ? STEREO : n.contains("PCM ") ? new Format(false, ("PCM\n" + channels).trim()) : NONE;
        }
        return NONE;
    }

    /**
     * Mono or stereo, whatever the codec, which can be left unlabelled so surround stands out.
     * Atmos never counts: its label has no channel numbers.
     */
    boolean ordinary() {
        return equals(STEREO) || equals(MONO) || text.endsWith("2.0") || text.endsWith("1.0");
    }

    /** The same format with the whole Dolby logo and the codec's name spelled out. */
    Format full() {
        return dolby ? new Format(true, true, text.replace("DD", "DIGITAL").replace("HD", "TRUEHD")) : this;
    }

    /** The same format with the word Dolby in place of the symbol. */
    Format plain() {
        return dolby ? new Format(false, "Dolby\n" + text) : this;
    }

    /** The same format in as few words as will do, on one line. */
    Format brief() {
        String s = text.replace('\n', ' ');
        return new Format(false, dolby && !s.isEmpty() && Character.isDigit(s.charAt(0)) ? "DD " + s : s);
    }

    @Override public boolean equals(Object o) {
        return o instanceof Format && ((Format) o).dolby == dolby && ((Format) o).full == full
                && ((Format) o).text.equals(text);
    }

    @Override public int hashCode() { return text.hashCode(); }

    @Override public String toString() {
        return ((dolby ? "Dolby " : "") + text.replace('\n', ' ')).trim();
    }
}
