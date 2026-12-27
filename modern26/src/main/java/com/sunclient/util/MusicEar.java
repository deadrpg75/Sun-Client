package com.sunclient.util;

/**
 * Hears the music for Skybeat's "Move to the beat". macOS: only Spotify's or Apple Music's own sound, after you allowed
 * it. Windows: what the computer plays, without this game. Never the microphone; nothing is kept (see Beats).
 */
public final class MusicEar implements com.sunclient.sky.Beats.Source {
    public static final MusicEar EAR = new MusicEar();
    private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac"), WIN = System.getProperty("os.name", "").startsWith("Windows");

    private MusicEar() {}

    public String open(String app) {
        if (Boolean.getBoolean("sun.noAutomation")) return "Off in tests";
        if (MAC) {
            // macOS only asks for permission when the app says what it is for: started by an older launcher, it can't
            if (!Boolean.getBoolean("sun.audioOk")) return "Start the game from the newest Sun Client app";
            if (!MacNative.ok()) return "Not available on this Mac";
            int r = MacNative.earOpen("Music".equals(app) ? "com.apple.Music" : "com.spotify.client");
            return r == 1 ? null : r == 0 ? "" : r == -1 ? "Needs macOS 14.2 or newer" : "macOS didn't let Sun Client hear the music (" + r + ")";
        }
        if (WIN) {
            if (!WinNative.ok()) return "Not available on this PC";
            int r = WinNative.earOpen();
            return r == 1 ? null : r == -1 || r == -2 ? "Needs Windows 10 2004 or newer" : "Windows didn't let Sun Client hear the music (" + r + ")";
        }
        return "Only on macOS and Windows";
    }

    public int rate() { return MAC ? MacNative.earRate() : WinNative.earRate(); }
    public int read(float[] into) { return MAC ? MacNative.earRead(into) : WinNative.earRead(into); }
    public void close() { if (MAC) MacNative.earClose(); else WinNative.earClose(); }
}
