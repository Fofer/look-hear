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

    @Override public boolean equals(Object o) {
        return o instanceof Format && ((Format) o).dolby == dolby && ((Format) o).full == full
                && ((Format) o).text.equals(text);
    }

    @Override public int hashCode() { return text.hashCode(); }

    @Override public String toString() {
        return ((dolby ? "Dolby " : "") + text.replace('\n', ' ')).trim();
    }
}
