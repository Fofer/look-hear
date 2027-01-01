package local.arcvolume;

import android.content.Context;

/** Night Sound and Speech Enhancement: which are on, or which may show an icon. */
final class Modes {
    static final Modes NONE = new Modes(false, false);

    final boolean night, speech;

    Modes(boolean night, boolean speech) {
        this.night = night;
        this.speech = speech;
    }

    /** The icons the user wants to see. */
    static Modes allowed(Context c) {
        return new Modes(Style.prefs(c).getBoolean("night", false), Style.prefs(c).getBoolean("speech", false));
    }

    void saveAllowed(Context c) {
        Style.prefs(c).edit().putBoolean("night", night).putBoolean("speech", speech).apply();
    }

    Modes and(Modes o) { return new Modes(night && o.night, speech && o.speech); }

    Modes or(Modes o) { return new Modes(night || o.night, speech || o.speech); }

    boolean any() { return night || speech; }

    @Override public boolean equals(Object o) {
        return o instanceof Modes && ((Modes) o).night == night && ((Modes) o).speech == speech;
    }

    @Override public int hashCode() { return (night ? 1 : 0) + (speech ? 2 : 0); }

    @Override public String toString() { return "night=" + night + " speech=" + speech; }
}
