package com.sunclient.lyrics;

import com.sunclient.net.NetJson;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Timed lyrics for the song that is playing. Music apps don't hand their lyrics to other programs, so they come from
 * LRCLIB (lrclib.net, free and open): only the song's title, artist, album and length are sent there. Your own files win:
 * put "Artist - Title.ttml" (words and syllables) or "Artist - Title.lrc" into the lyrics folder.
 */
public final class Lyrics {
    /** A word, or a syllable of one ({@code joined} = no space before it). */
    public static final class Word {
        public final String text;
        public double start, end;
        public final boolean joined;
        Word(String text, double start, double end, boolean joined) { this.text = text; this.start = start; this.end = end; this.joined = joined; }
    }

    public static final class Line {
        public double start, end;
        public final List<Word> words = new ArrayList<Word>();
    }

    public static final class Song {
        public final List<Line> lines = new ArrayList<Line>();
        /** The words have their own times; otherwise they are spread over the line. */
        public boolean timedWords;
    }

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String API = "https://lrclib.net/api/";
    private static final int MAX = 2 << 20;

    private static volatile String wanted = "";
    private static volatile Song song;
    /** What happened to the last search, for people wondering where the lyrics are. */
    public static volatile String status = "";

    private Lyrics() {}

    /** The lyrics of this song once they are here (null until then, or if there are none). Call it every frame. */
    public static Song of(final String title, final String artist, final String album, final double seconds, final File dir) {
        final String key = title + "\n" + artist + "\n" + album + "\n" + Math.round(seconds);
        if (!key.equals(wanted)) {
            wanted = key;
            song = null;
            if (title == null || title.trim().isEmpty()) return null;
            status = "Looking for lyrics";
            Thread t = new Thread(new Runnable() {
                public void run() {
                    Song s = null;
                    String why = "No timed lyrics for this song";
                    try { s = load(title, artist == null ? "" : artist, album == null ? "" : album, seconds, dir); }
                    catch (IOException e) { why = "Couldn't reach the lyrics database"; }
                    catch (RuntimeException e) { why = "Couldn't read the lyrics"; }
                    if (!key.equals(wanted)) return;                         // another song by now
                    song = s;
                    status = s == null ? why : s.timedWords ? "Word by word" : "Line by line";
                }
            }, "Sun lyrics");
            t.setDaemon(true);
            t.start();
        }
        return song;
    }

    // ------------------------------------------------------------------ finding them

    private static Song load(String title, String artist, String album, double seconds, File dir) throws IOException {
        String name = (artist + " - " + title).replaceAll("[\\\\/:*?\"<>|]", "_");
        for (String ext : new String[]{".ttml", ".lrc"}) {
            File own = new File(dir, name + ext);
            if (!own.isFile() || own.length() > MAX) continue;
            String text = new String(Files.readAllBytes(own.toPath()), UTF8);
            Song s = ext.equals(".lrc") ? lrc(text, seconds) : ttml(text);
            if (s != null) return s;
        }
        File cached = new File(new File(dir, "cache"), Integer.toHexString((title + "|" + artist + "|" + album + "|" + Math.round(seconds)).hashCode()) + "_"
                + Integer.toHexString((artist + title).hashCode()) + ".json");
        if (cached.isFile() && System.currentTimeMillis() - cached.lastModified() < 30L * 86400000) {
            Song s = read(NetJson.obj(NetJson.parse(new String(Files.readAllBytes(cached.toPath()), UTF8))), seconds);
            if (s != null) return s;
        }
        String plain = simple(title), first = artist.split(",|&| feat| ft\\.")[0].trim();
        Map<String, Object> best = NetJson.obj(get(API + "get?track_name=" + enc(title) + "&artist_name=" + enc(artist) + "&album_name=" + enc(album) + "&duration=" + Math.round(seconds)));
        if (score(best, seconds) < 3) for (Object o : NetJson.arr(get(API + "search?track_name=" + enc(plain) + "&artist_name=" + enc(first)))) {
            Map<String, Object> m = NetJson.obj(o);
            if (score(m, seconds) > score(best, seconds)) best = m;
        }
        if (score(best, seconds) <= 0) return null;
        Song s = read(best, seconds);
        if (s != null) try {
            cached.getParentFile().mkdirs();
            Files.write(cached.toPath(), NetJson.write(best).getBytes(UTF8));
        } catch (IOException ignored) {}
        return s;
    }

    /** 3 = every word timed, 2 = every line, 0 = nothing usable or another version of the song. */
    private static int score(Map<String, Object> m, double seconds) {
        if (m == null) return 0;
        Object d = m.get("duration");
        if (seconds > 1 && d instanceof Number && Math.abs(((Number) d).doubleValue() - seconds) > 4) return 0;
        if (NetJson.bool(m.get("hasWordSync")) && m.get("lyricsfile") != null) return 3;
        String synced = NetJson.str(m.get("syncedLyrics"));
        return synced != null && !synced.isEmpty() ? 2 : 0;
    }

    private static Song read(Map<String, Object> m, double seconds) {
        if (m == null) return null;
        String file = NetJson.str(m.get("lyricsfile")), synced = NetJson.str(m.get("syncedLyrics"));
        Song s = file == null || file.isEmpty() ? null : lyricsFile(file, seconds);
        if ((s == null || !s.timedWords) && synced != null && !synced.isEmpty()) {
            Song l = lrc(synced, seconds);
            if (l != null) s = l;
        }
        return s;
    }

    /** "Song (feat. X) - Remastered 2011" and "Song" are the same song. */
    static String simple(String title) {
        String s = title.replaceAll("(?i)\\s*[(\\[][^)\\]]*(feat|ft\\.|with |remaster|version|edit|live|deluxe|bonus)[^)\\]]*[)\\]]", "")
                .replaceAll("(?i)\\s+-\\s+[^-]*(remaster|version|edit|live|mono|stereo)[^-]*$", "").trim();
        return s.isEmpty() ? title : s;
    }

    private static Object get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        c.setRequestProperty("User-Agent", "SunClient");
        int code = c.getResponseCode();
        if (code == 404) return null;
        if (code != 200) throw new IOException("HTTP " + code);
        InputStream in = c.getInputStream();
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > MAX * 4) throw new IOException("too long"); }
            return NetJson.parse(new String(b.toByteArray(), UTF8));
        } finally { in.close(); }
    }

    private static String enc(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }

    // ------------------------------------------------------------------ reading them

    /** LRCLIB's own format: YAML with start_ms / end_ms for every line and, often, every word. */
    static Song lyricsFile(String text, double seconds) {
        Song s = new Song();
        Line line = null;
        String lineText = "";
        List<Object[]> words = new ArrayList<Object[]>();
        Object[] at = null;                                  // {text, start, end} of what is being read
        boolean in = false;
        for (String raw : text.split("\r?\n")) {
            if (raw.startsWith("lines:")) { in = true; continue; }
            if (!in) continue;
            if (!raw.isEmpty() && raw.charAt(0) != ' ' && raw.charAt(0) != '-') break;       // the next section
            String t = raw.trim();
            boolean item = t.startsWith("- ");
            if (item) t = t.substring(2).trim();
            if (item && raw.charAt(0) == '-') {              // a new line of the song
                finish(s, line, lineText, words);
                line = new Line();
                line.start = line.end = -1;
                words.clear();
                at = null;
            } else if (item) words.add(at = new Object[]{"", -1d, -1d});
            if (line == null) continue;
            int c = t.indexOf(':');
            if (c < 0) continue;
            String k = t.substring(0, c), v = t.substring(c + 1);
            if (k.equals("words")) continue;
            if (k.equals("text")) { if (at == null) lineText = scalar(v); else at[0] = scalar(v); }
            else if (k.equals("start_ms") || k.equals("end_ms")) {
                double d;
                try { d = Double.parseDouble(v.trim()) / 1000; } catch (NumberFormatException e) { continue; }
                boolean start = k.equals("start_ms");
                if (at != null) at[start ? 1 : 2] = d; else if (start) line.start = d; else line.end = d;
            }
        }
        finish(s, line, lineText, words);
        return done(s, seconds);
    }

    private static void finish(Song s, Line line, String text, List<Object[]> words) {
        if (line == null || line.start < 0) return;
        int from = 0;
        for (Object[] w : words) {
            String t = ((String) w[0]);
            double a = (Double) w[1], b = (Double) w[2];
            if (t.trim().isEmpty() || a < 0) continue;
            int i = text.indexOf(t.trim(), from);
            // two pieces with no space between them in the line are syllables of one word
            boolean joined = !line.words.isEmpty() && (i >= 0 ? i == from && !Character.isWhitespace(text.charAt(i)) && text.charAt(i - 1) != ' ' : !t.startsWith(" "));
            if (i > 0 && Character.isWhitespace(text.charAt(i - 1))) joined = false;
            if (i >= 0) from = i + t.trim().length();
            line.words.add(new Word(t.trim(), a, b, joined));
        }
        if (!line.words.isEmpty()) s.timedWords = true;
        else spread(line, text);
        s.lines.add(line);
    }

    /** A YAML value: plain, 'single quoted' or "double quoted". */
    static String scalar(String v) {
        String t = v.trim();
        if (t.length() >= 2 && t.charAt(0) == '\'' && t.endsWith("'")) return t.substring(1, t.length() - 1).replace("''", "'");
        if (t.length() >= 2 && t.charAt(0) == '"' && t.endsWith("\"")) {
            try { return String.valueOf(NetJson.parse(t)); } catch (RuntimeException e) { return t.substring(1, t.length() - 1); }
        }
        return t.equals("|-") || t.equals("null") || t.equals("~") ? "" : t;
    }

    private static final Pattern STAMP = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)\\]"), INNER = Pattern.compile("<(\\d+):(\\d+(?:[.:]\\d+)?)>");

    private static double time(Matcher m) { return Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(m.group(2).replace(':', '.')); }

    /** [mm:ss.xx] lines, with optional &lt;mm:ss.xx&gt; times inside them. */
    static Song lrc(String text, double seconds) {
        Song s = new Song();
        for (String raw : text.split("\r?\n")) {
            Matcher m = STAMP.matcher(raw);
            List<Double> starts = new ArrayList<Double>();
            int end = 0;
            while (m.find() && m.start() == end) { starts.add(time(m)); end = m.end(); }
            String words = raw.substring(end).trim();
            for (double start : starts) {
                Line l = new Line();
                l.start = start;
                l.end = -1;
                Matcher w = INNER.matcher(words);
                if (w.find()) {
                    String before = words.substring(0, w.start());
                    if (!before.trim().isEmpty()) l.words.add(new Word(before.trim(), start, time(w), false));
                    boolean space = true;
                    while (true) {
                        double a = time(w);
                        int from = w.end();
                        boolean more = w.find();
                        String piece = words.substring(from, more ? w.start() : words.length());
                        if (!piece.trim().isEmpty()) l.words.add(new Word(piece.trim(), a, more ? time(w) : -1, !space && !Character.isWhitespace(piece.charAt(0))));
                        else if (!l.words.isEmpty() && more) { space = true; continue; }
                        if (!piece.isEmpty()) space = Character.isWhitespace(piece.charAt(piece.length() - 1));
                        if (!more) break;
                    }
                    s.timedWords = true;
                } else spread(l, words);
                s.lines.add(l);
            }
        }
        java.util.Collections.sort(s.lines, new java.util.Comparator<Line>() { public int compare(Line a, Line b) { return Double.compare(a.start, b.start); } });
        return done(s, seconds);
    }

    /** Timed Text (.ttml): p = a line, span = a word or a syllable of one. */
    static Song ttml(String text) {
        Song s = new Song();
        try {
            javax.xml.parsers.DocumentBuilderFactory f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setExpandEntityReferences(false);
            org.w3c.dom.NodeList ps = f.newDocumentBuilder().parse(new ByteArrayInputStream(text.getBytes(UTF8))).getElementsByTagName("p");
            for (int i = 0; i < ps.getLength(); i++) {
                org.w3c.dom.Element p = (org.w3c.dom.Element) ps.item(i);
                Line l = new Line();
                l.start = clock(p.getAttribute("begin"));
                l.end = clock(p.getAttribute("end"));
                boolean[] space = {true};
                spans(p, l, space);
                if (l.words.isEmpty()) spread(l, p.getTextContent().trim()); else s.timedWords = true;
                if (l.start < 0 && !l.words.isEmpty()) l.start = l.words.get(0).start;
                if (l.start >= 0) s.lines.add(l);
            }
        } catch (Exception e) { return null; }
        return done(s, 0);
    }

    private static void spans(org.w3c.dom.Node in, Line l, boolean[] space) {
        for (org.w3c.dom.Node n = in.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeType() == org.w3c.dom.Node.TEXT_NODE) { if (n.getTextContent().matches("(?s).*\\s.*")) space[0] = true; continue; }
            if (!(n instanceof org.w3c.dom.Element)) continue;
            org.w3c.dom.Element e = (org.w3c.dom.Element) n;
            String t = e.getTextContent(), role = e.getAttribute("ttm:role");
            if (role.contains("translation") || role.contains("roman")) continue;
            if (e.getElementsByTagName("span").getLength() > 0) { spans(e, l, space); continue; }
            double a = clock(e.getAttribute("begin")), b = clock(e.getAttribute("end"));
            if (a < 0 || t.trim().isEmpty()) continue;
            l.words.add(new Word(t.trim(), a, b, !space[0] && !Character.isWhitespace(t.charAt(0))));
            space[0] = Character.isWhitespace(t.charAt(t.length() - 1));
        }
    }

    /** "1:02.345", "00:01:02.345", "62.3s" or "62.3". -1 if there is none. */
    private static double clock(String s) {
        s = s.trim().toLowerCase(Locale.ROOT);
        try {
            if (s.endsWith("ms")) return Double.parseDouble(s.substring(0, s.length() - 2)) / 1000;
            if (s.endsWith("s")) s = s.substring(0, s.length() - 1);
            double t = 0;
            for (String p : s.split(":")) t = t * 60 + Double.parseDouble(p);
            return t;
        } catch (NumberFormatException e) { return -1; }
    }

    /** Only the line's time is known: its words are given times by their length once its end is known. */
    private static void spread(Line l, String text) {
        for (String w : text.trim().split("\\s+")) if (!w.isEmpty()) l.words.add(new Word(w, -1, -1, false));
    }

    /** Fills in every missing time and drops empty lines (they only mark breaks). */
    private static Song done(Song s, double seconds) {
        for (int i = 0; i < s.lines.size(); i++) {
            Line l = s.lines.get(i);
            double next = i + 1 < s.lines.size() ? s.lines.get(i + 1).start : seconds > l.start ? seconds : l.start + 6;
            int letters = 0;
            for (Word w : l.words) letters += w.text.length() + 2;
            boolean timed = !l.words.isEmpty() && l.words.get(0).start >= 0;
            if (l.end <= l.start) l.end = timed ? next : Math.min(next, l.start + 0.6 + letters * 0.085);
            double at = l.start, span = Math.max(0.2, (l.end - l.start) * 0.94);
            for (int k = 0; k < l.words.size(); k++) {
                Word w = l.words.get(k);
                if (!timed) { w.start = at; at += span * (w.text.length() + 2) / letters; w.end = at; }
                else if (w.end <= w.start) w.end = k + 1 < l.words.size() && l.words.get(k + 1).start > w.start ? l.words.get(k + 1).start : Math.max(w.start + 0.25, Math.min(l.end, w.start + 1.5));
            }
            if (timed) l.end = Math.max(l.start + 0.1, l.words.get(l.words.size() - 1).end);
        }
        for (int i = s.lines.size() - 1; i >= 0; i--) if (s.lines.get(i).words.isEmpty()) s.lines.remove(i);
        return s.lines.isEmpty() ? null : s;
    }
}
