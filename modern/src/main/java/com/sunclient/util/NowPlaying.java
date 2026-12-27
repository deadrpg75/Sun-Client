package com.sunclient.util;



import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;

/**
 * What's playing in Spotify or Apple Music, read once a second through AppleScript (both apps support
 * it), or else in any other player the Mac shows in Now Playing (YouTube Music, Amazon Music and others),
 * plus play/pause, next, previous and seek. The first time, macOS asks whether the game may control
 * the app. Polling only happens while the Music mod is on.
 */
public final class NowPlaying {
    public static final class Track {
        public String app = "", state = "", title = "", artist = "", album = "", artUrl = "", id = "";
        public double duration, position;
        public boolean playing() { return "playing".equals(state); }
    }

    private static volatile Track track;              // null = nothing playing
    private static volatile long polledAt;
    private static volatile BufferedImage art;
    private static volatile int artVersion;
    private static volatile String artFor = "";
    private static volatile String error;
    private static Thread poller;
    private static volatile boolean running;
    private static String lastApp = "";
    private static int users;                         // modules that want polling (Music HUD, Skybeat)

    private NowPlaying() {}

    private static final String SCRIPT =
            "set out to \"\"\n" +
            "if application \"Spotify\" is running then\n" +
            "  tell application \"Spotify\"\n" +
            "    try\n" +
            "      set pstate to player state as string\n" +
            "      if pstate is not \"stopped\" then\n" +
            "        set trk to current track\n" +
            "        set out to out & \"Spotify\" & tab & pstate & tab & (name of trk) & tab & (artist of trk) & tab & (album of trk) & tab & ((duration of trk) / 1000) & tab & (player position) & tab & (artwork url of trk) & tab & (id of trk) & linefeed\n" +
            "      end if\n" +
            "    end try\n" +
            "  end tell\n" +
            "end if\n" +
            "if application \"Music\" is running then\n" +
            "  tell application \"Music\"\n" +
            "    try\n" +
            "      set pstate to player state as string\n" +
            "      if pstate is not \"stopped\" then\n" +
            "        set trk to current track\n" +
            "        set out to out & \"Music\" & tab & pstate & tab & (name of trk) & tab & (artist of trk) & tab & (album of trk) & tab & (duration of trk) & tab & (player position) & tab & \"\" & tab & (persistent ID of trk) & linefeed\n" +
            "      end if\n" +
            "    end try\n" +
            "  end tell\n" +
            "end if\n" +
            "return out";

    /**
     * Any other player that shows in the Mac's Now Playing (YouTube Music or Amazon Music in a browser or their apps, and
     * the rest): read through macOS's own media framework inside osascript, one line like {@link #SCRIPT}'s.
     */
    private static final String NOW_SCRIPT =
            "ObjC.import('Foundation');\n" +
            "$.NSBundle.bundleWithPath('/System/Library/PrivateFrameworks/MediaRemote.framework/').load;\n" +
            "var R = $.NSClassFromString('MRNowPlayingRequest'), out = '';\n" +
            "function c(x) { return String(x == null ? '' : x).replace(/[\\t\\r\\n]/g, ' '); }\n" +
            "if (R) { var it = R.localNowPlayingItem; if (it && !it.isNil()) {\n" +
            "  var d = ObjC.deepUnwrap(it.nowPlayingInfo) || {}, bid = '', name = '';\n" +
            "  try { bid = ObjC.unwrap(R.localNowPlayingPlayerPath.client.bundleIdentifier) || ''; } catch (e) {}\n" +
            "  try { name = ObjC.unwrap(R.localNowPlayingPlayerPath.client.displayName) || ''; } catch (e) {}\n" +
            "  var title = d.kMRMediaRemoteNowPlayingInfoTitle;\n" +
            "  if (title && bid != 'com.spotify.client' && bid != 'com.apple.Music') {\n" +
            "    var playing = R.localIsPlaying, el = d.kMRMediaRemoteNowPlayingInfoElapsedTime || 0, ts = d.kMRMediaRemoteNowPlayingInfoTimestamp;\n" +
            "    if (playing && ts && ts.getTime) el += (Date.now() - ts.getTime()) / 1000 * (d.kMRMediaRemoteNowPlayingInfoPlaybackRate || 1);\n" +
            "    out = ['NowPlaying', playing ? 'playing' : 'paused', c(title), c(d.kMRMediaRemoteNowPlayingInfoArtist), c(d.kMRMediaRemoteNowPlayingInfoAlbum),\n" +
            "      c(d.kMRMediaRemoteNowPlayingInfoDuration || 0), c(el), c(name || bid), c(title) + '|' + c(d.kMRMediaRemoteNowPlayingInfoArtist)].join('\\t');\n" +
            "  } } }\n" +
            "out";

    /** Play/pause (2), next (4), previous (5) or a jump, sent to whatever is in Now Playing. */
    private static String nowCommand(String command) {
        String base = "ObjC.import('Foundation');\n$.NSBundle.bundleWithPath('/System/Library/PrivateFrameworks/MediaRemote.framework/').load;\n";
        if (command.startsWith("set player position to ")) {
            return base + "ObjC.bindFunction('MRMediaRemoteSetElapsedTime', ['void', ['double']]);\n$.MRMediaRemoteSetElapsedTime(" + command.substring(23) + ");\n'ok'";
        }
        int code = command.startsWith("next") ? 4 : command.startsWith("previous") ? 5 : 2;
        return base + "ObjC.bindFunction('MRMediaRemoteSendCommand', ['bool', ['int', 'id']]);\n$.MRMediaRemoteSendCommand(" + code + ", $());\n'ok'";
    }

    /** Starts polling; every call needs a matching {@link #stop()}. */
    public static synchronized void start() {
        users++;
        if (running || !(System.getProperty("os.name", "").startsWith("Mac") || windows)) return;
        if (Boolean.getBoolean("sun.noAutomation")) return;
        running = true;
        poller = new Thread(new Runnable() {
            public void run() {
                if (windows) { windows(); return; }
                while (running) {
                    poll();
                    try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
                }
            }
        }, "Sun now playing");
        poller.setDaemon(true);
        poller.start();
    }

    public static synchronized void stop() {
        if (users > 0) users--;
        if (users > 0) return;
        running = false;
        if (windows) WinMedia.stop();
        if (poller != null) poller.interrupt();
        poller = null;
        track = null;
    }

    /** Current track, or null. */
    public static Track track() { return fake != null ? fake : track; }

    private static volatile Track fake;
    private static volatile long fakeSince;
    /** Test hook: pretend this is playing. */
    public static void testTrack(Track t) { fake = t; fakeSince = System.currentTimeMillis(); }

    /** Test only: -Dsun.testart=<picture> and -Dsun.testtrack="title|artist|album|seconds|position" pretends that song is playing. */
    static {
        String[] p = System.getProperty("sun.testtrack", "").split("\\|");
        if (p.length == 5) {
            Track t = new Track();
            t.app = "Music"; t.state = "playing"; t.title = p[0]; t.artist = p[1]; t.album = p[2];
            t.duration = Double.parseDouble(p[3]); t.position = Double.parseDouble(p[4]);
            fakeSince = System.currentTimeMillis();
            fake = t;
        }
        String cover = System.getProperty("sun.testart");             // and its cover, a picture file
        if (cover != null) try { art = javax.imageio.ImageIO.read(new java.io.File(cover)); artVersion = 1; } catch (Exception ignored) {}
    }

    /** Playback position now, counting forward from the last poll while playing. */
    public static double position() {
        Track t = track();
        if (t == null) return 0;
        double p = t.position + (t.playing() ? (System.currentTimeMillis() - (t == fake ? fakeSince : polledAt)) / 1000.0 : 0);
        return Math.max(0, Math.min(t.duration, p));
    }

    public static BufferedImage art() { return art; }
    public static int artVersion() { return artVersion; }
    public static String error() { return error; }

    private static void poll() {
        String out = osascript(SCRIPT);
        if (out == null) out = "";
        if (!out.contains("\tplaying\t")) {                    // nothing playing there: whatever else the Mac shows as playing
            String now = javascript(NOW_SCRIPT);
            if (now != null && !now.isEmpty()) out = out + "\n" + now;
        }
        Track best = null;
        for (String line : out.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 9) continue;
            Track t = new Track();
            t.app = f[0]; t.state = f[1]; t.title = f[2]; t.artist = f[3]; t.album = f[4];
            t.duration = num(f[5]); t.position = num(f[6]); t.artUrl = f[7]; t.id = f[8];
            // prefer whatever is playing, then the app used last
            if (best == null || (t.playing() && !best.playing()) || (t.playing() == best.playing() && t.app.equals(lastApp))) best = t;
        }
        polledAt = System.currentTimeMillis();
        track = fake != null ? fake : best;
        if (best != null) {
            if (best.playing()) lastApp = best.app;
            String key = best.app + ":" + best.id;
            if (!key.equals(artFor)) {
                artFor = key;
                loadArt(best);
            }
        }
    }

    private static final boolean windows = System.getProperty("os.name", "").startsWith("Windows");

    /** Windows: the system media session (any player: browsers, Spotify, Amazon Music…), restarted if PowerShell ever exits. */
    private static void windows() {
        File dir = new File(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().toFile(), "sunclient-music-art");
        while (running) {
            WinMedia.run(dir, new WinMedia.Sink() {
                public void track(Track t, BufferedImage img, boolean newArt) {
                    polledAt = System.currentTimeMillis();
                    track = fake != null ? fake : t;
                    if (t != null && t.playing()) lastApp = t.app;
                    if (newArt) { art = img; artVersion++; }
                }
            });
            if (!running) return;
            try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
        }
    }

    private static void loadArt(Track t) {
        BufferedImage img = null;
        try {
            if ("Spotify".equals(t.app) && t.artUrl.startsWith("http")) {
                HttpURLConnection c = (HttpURLConnection) new URL(t.artUrl).openConnection();
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                img = ImageIO.read(c.getInputStream());
            } else if ("NowPlaying".equals(t.app)) {
                img = coverSearch(t.artist, t.title);
            } else if ("Music".equals(t.app)) {
                File f = new File(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().toFile(), "sunclient-music-art.dat");
                String path = f.getAbsolutePath().replace("\"", "\\\"");
                String r = osascript("tell application \"Music\"\n  set d to raw data of artwork 1 of current track\nend tell\n" +
                        "set f to open for access (POSIX file \"" + path + "\") with write permission\nset eof f to 0\nwrite d to f\nclose access f\nreturn \"ok\"");
                if ("ok".equals(r)) img = ImageIO.read(f);
            }
        } catch (Exception e) {
            img = null;
        }
        art = img;
        artVersion++;
    }

    /** Players that don't hand out their cover: Apple's free iTunes search by artist and title. */
    private static BufferedImage coverSearch(String artist, String title) throws Exception {
        String term = (artist + " " + title).replaceAll("\\(.*?\\)|\\[.*?\\]", " ").trim();
        if (term.isEmpty()) return null;
        HttpURLConnection c = (HttpURLConnection) new URL("https://itunes.apple.com/search?entity=song&limit=1&term="
                + java.net.URLEncoder.encode(term, "UTF-8")).openConnection();
        c.setConnectTimeout(4000);
        c.setReadTimeout(4000);
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        java.io.InputStream in = c.getInputStream();
        try { byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n); } finally { in.close(); }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"artworkUrl100\"\\s*:\\s*\"([^\"]+)\"").matcher(new String(b.toByteArray(), "UTF-8"));
        if (!m.find()) return null;
        HttpURLConnection a = (HttpURLConnection) new URL(m.group(1).replace("100x100bb", "600x600bb")).openConnection();
        a.setConnectTimeout(4000);
        a.setReadTimeout(4000);
        return ImageIO.read(a.getInputStream());
    }

    private static double num(String s) {
        try { return Double.parseDouble(s.trim().replace(',', '.')); } catch (Exception e) { return 0; }
    }

    // ------------------------------------------------------------------ controls

    public static void togglePlay() { control("playpause"); }
    public static void next() { control("next track"); }
    public static void previous() { control("previous track"); }

    /** Jumps to {@code seconds} in the current track. */
    public static void seek(double seconds) {
        Track t = track;
        if (t == null) return;
        t.position = seconds;
        polledAt = System.currentTimeMillis();
        control("set player position to " + String.format(java.util.Locale.ROOT, "%.2f", seconds));
    }

    private static void control(final String command) {
        final Track t = track;
        final String app = t != null ? t.app : (lastApp.isEmpty() ? "Spotify" : lastApp);
        if ("playpause".equals(command) && t != null) {      // update the button right away
            t.position = position();
            polledAt = System.currentTimeMillis();
            t.state = t.playing() ? "paused" : "playing";
        }
        Thread th = new Thread(new Runnable() {
            public void run() {
                if (windows) {
                    String c = command.startsWith("set player position") ? "seek" : command.startsWith("next") ? "next"
                            : command.startsWith("previous") ? "previous" : "playpause";
                    WinMedia.control(c, t != null ? t.position : 0);
                    return;
                }
                if ("NowPlaying".equals(app)) javascript(nowCommand(command));
                else osascript("tell application \"" + app + "\" to " + command);
                poll();
            }
        }, "Sun music control");
        th.setDaemon(true);
        th.start();
    }

    private static String osascript(String script) { return osascript(script, false); }

    private static String javascript(String script) { return osascript(script, true); }

    private static String osascript(String script, boolean js) {
        if (Boolean.getBoolean("sun.noAutomation")) return "";   // test runs: never ask macOS to control other apps
        try {
            Process p = com.sunclient.net.NoLeftovers.helper(new ProcessBuilder(js ? new String[]{"osascript", "-l", "JavaScript", "-e", script} : new String[]{"osascript", "-e", script}).redirectErrorStream(true).start());
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
            StringBuilder b = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) b.append(line).append('\n');
            int code = p.waitFor();
            String out = b.toString().trim();
            if (code != 0) {
                error = out.contains("-1743") ? "Allow Sun Client to control your music app: System Settings → Privacy & Security → Automation" : out;
                return null;
            }
            error = null;
            return out;
        } catch (Exception e) {
            com.sunclient.SunClient.LOG.debug("osascript failed", e);
            return null;
        }
    }
}
