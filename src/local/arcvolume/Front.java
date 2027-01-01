package local.arcvolume;

/** Whether one of Look Hear's own screens is in front, where the remote's OK is for the screen and the pill keeps quiet. */
final class Front {
    private Front() { }

    private static int open;

    static synchronized void enter() { open++; }

    static synchronized void leave() { open = Math.max(0, open - 1); }

    static synchronized boolean ours() { return open > 0; }
}
