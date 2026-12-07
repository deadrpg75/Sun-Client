package com.vortexclient.coach;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Sun Coach: answers "how do I …" questions from the technique library (assets/vortex/coach/techniques-1.8.json).
 * Finds the technique a message is about, allowing spelling variants ("w tap", "wtap", "w-tapping") and typos
 * ("wtpa", "blok hitting"). A message about more than one thing gets a question back first: which one?
 * No Minecraft classes here, so it can be tested on its own.
 */
public final class Coach {

    /** One technique, or a group of them (Bridging, Clicking…), which answers with a list to pick from. */
    public static final class Entry {
        public String id, name, category, summary, clip;
        public List<String> aliases = new ArrayList<String>(), steps = new ArrayList<String>(),
                mistakes = new ArrayList<String>(), videos = new ArrayList<String>(), members = new ArrayList<String>();
        public boolean group;
        final List<String> compact = new ArrayList<String>();

        @Override public String toString() { return name; }
    }

    /** A line of the answer; {@code url} makes it a link. Colour hints: title, text, step, label, link, muted. */
    public static final class Line {
        public final String kind, text, url;
        /** kind "cmd": the chat command clicking it runs (e.g. "/coach w tap"). */
        public String command;
        public Line(String kind, String text, String url) { this.kind = kind; this.text = text; this.url = url; }
        public static Line command(String text, String command) { Line l = new Line("cmd", text, null); l.command = command; return l; }
        @Override public String toString() { return url == null ? (command == null ? text : text + " [" + command + "]") : text + " <" + url + ">"; }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<String, Entry>();
    /** Waiting for "which one?": the choices offered, in order. */
    private List<Entry> pending;

    private static final Set<String> STOP = new HashSet<String>(Arrays.asList(
            "how", "to", "do", "i", "you", "a", "an", "the", "what", "whats", "is", "are", "can", "could", "me", "my", "teach",
            "explain", "about", "and", "or", "with", "better", "get", "in", "on", "of", "for", "please", "pls", "plz", "tell",
            "show", "should", "when", "why", "use", "using", "does", "work", "works", "way", "ways", "best", "it", "at", "be",
            "bro", "guys", "guide", "tutorial", "learn", "also", "then", "good", "im", "am", "just", "doing", "like", "this",
            "that", "some", "any", "more", "properly", "correctly", "help", "want", "know", "need", "pvp", "minecraft",
            "mc", "1", "8", "9", "hypixel", "u", "ur", "your", "yo", "hey", "hi", "hello", "coach", "too", "very", "really",
            "as", "well", "plus", "tip", "tips", "trick", "tricks", "advice", "better", "faster", "improve", "practice", "practise", "get", "getting", "&", "vs", "versus", "be", "while", "during", "into", "from", "so", "if", "there"));

    // ------------------------------------------------------------------ loading

    public static Coach load(InputStream in) throws Exception {
        Coach c = new Coach();
        JsonObject root = new JsonParser().parse(new InputStreamReader(in, "UTF-8")).getAsJsonObject();
        for (JsonElement e : root.getAsJsonArray("techniques")) c.add(read(e.getAsJsonObject(), false));
        for (JsonElement e : root.getAsJsonArray("groups")) c.add(read(e.getAsJsonObject(), true));
        return c;
    }

    private static Entry read(JsonObject o, boolean group) {
        Entry e = new Entry();
        e.group = group;
        e.id = o.get("id").getAsString();
        e.name = o.get("name").getAsString();
        e.category = o.has("category") ? o.get("category").getAsString() : "";
        e.summary = o.has("summary") ? o.get("summary").getAsString() : "";
        e.clip = o.has("clip") ? o.get("clip").getAsString() : null;
        list(o, "aliases", e.aliases);
        list(o, "steps", e.steps);
        list(o, "mistakes", e.mistakes);
        list(o, "videos", e.videos);
        list(o, "members", e.members);
        e.aliases.add(e.name);
        for (String a : e.aliases) e.compact.add(compact(normalize(a)));
        return e;
    }

    private static void list(JsonObject o, String key, List<String> into) {
        if (!o.has(key)) return;
        JsonArray a = o.getAsJsonArray(key);
        for (JsonElement e : a) into.add(e.getAsString());
    }

    private void add(Entry e) { entries.put(e.id, e); }

    public Entry get(String id) { return entries.get(id); }

    public List<Entry> techniques() {
        List<Entry> out = new ArrayList<Entry>();
        for (Entry e : entries.values()) if (!e.group) out.add(e);
        return out;
    }

    // ------------------------------------------------------------------ text

    static String normalize(String s) {
        s = s.toLowerCase(Locale.ROOT).replace('-', ' ').replace('_', ' ').replace('/', ' ').replace('.', ' ');
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(Character.isLetterOrDigit(c) ? c : ' ');
        return b.toString().trim().replaceAll("\\s+", " ");
    }

    static String compact(String normalized) { return normalized.replace(" ", ""); }

    /** Edit distance where swapping two neighbouring letters ("wtpa") counts as one typo. */
    static int distance(String a, String b) {
        int n = a.length(), m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) d[i][0] = i;
        for (int j = 0; j <= m; j++) d[0][j] = j;
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1))
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
        return d[n][m];
    }

    /** How many typos a phrase of this length may have and still count. Very short words must be exact. */
    static int allowed(int length) {
        if (length <= 3) return 0;
        if (length <= 7) return 1;
        return 2;
    }

    // ------------------------------------------------------------------ matching

    private static final class Hit {
        final int from, to;            // token range [from, to)
        final Entry entry;
        final double score;
        Hit(int from, int to, Entry entry, double score) { this.from = from; this.to = to; this.entry = entry; this.score = score; }
    }

    /** The techniques and groups a message is about, in the order they appear. */
    public List<Entry> find(String message) {
        String[] tokens = normalize(message).isEmpty() ? new String[0] : normalize(message).split(" ");
        List<Hit> hits = new ArrayList<Hit>();
        for (int from = 0; from < tokens.length; from++) {
            for (int to = from + 1; to <= Math.min(tokens.length, from + 4); to++) {
                StringBuilder sb = new StringBuilder();
                for (int k = from; k < to; k++) sb.append(tokens[k]);
                String span = sb.toString();
                boolean edgeStop = STOP.contains(tokens[from]) || STOP.contains(tokens[to - 1]);
                for (Entry e : entries.values()) {
                    for (String alias : e.compact) {
                        int d = distance(span, alias);
                        if (d > allowed(Math.max(span.length(), alias.length()))) continue;
                        if (d > 0 && (edgeStop || e.group)) continue;   // groups ("tapping", "bridging") only by their real names        // "how", "and"… only count inside an exact phrase
                        if (to - from == 1 && STOP.contains(tokens[from])) continue;
                        // longer phrases and exact spellings win
                        hits.add(new Hit(from, to, e, alias.length() - 2.5 * d + (to - from) * 0.1));
                    }
                }
            }
        }
        Collections.sort(hits, new Comparator<Hit>() {
            public int compare(Hit a, Hit b) { return Double.compare(b.score, a.score); }
        });
        boolean[] used = new boolean[tokens.length];
        List<Hit> chosen = new ArrayList<Hit>();
        for (Hit h : hits) {
            boolean free = true;
            for (int k = h.from; k < h.to; k++) if (used[k]) free = false;
            if (!free) continue;
            for (int k = h.from; k < h.to; k++) used[k] = true;
            chosen.add(h);
        }
        Collections.sort(chosen, new Comparator<Hit>() {
            public int compare(Hit a, Hit b) { return a.from - b.from; }
        });
        List<Entry> out = new ArrayList<Entry>();
        for (Hit h : chosen) if (!out.contains(h.entry)) out.add(h.entry);
        // "tapping like a w tap": the group is covered by the technique named with it
        List<Entry> groups = new ArrayList<Entry>();
        for (Entry e : out) if (e.group) for (Entry t : out) if (!t.group && e.members.contains(t.id)) groups.add(e);
        out.removeAll(groups);
        return out;
    }

    /** Up to three entries whose names are closest to the message, for "did you mean". */
    private List<Entry> closest(String message) {
        final String[] tokens = normalize(message).isEmpty() ? new String[0] : normalize(message).split(" ");
        final Map<Entry, Double> best = new LinkedHashMap<Entry, Double>();
        for (Entry e : entries.values()) {
            double b = 99;
            for (String alias : e.compact) {
                for (int from = 0; from < tokens.length; from++) {
                    if (STOP.contains(tokens[from])) continue;
                    String span = "";
                    for (int to = from; to < Math.min(tokens.length, from + 3); to++) {
                        span += tokens[to];
                        b = Math.min(b, distance(span, alias) / (double) Math.max(span.length(), alias.length()));
                    }
                }
            }
            if (b <= 0.5) best.put(e, b);
        }
        List<Entry> out = new ArrayList<Entry>(best.keySet());
        Collections.sort(out, new Comparator<Entry>() {
            public int compare(Entry a, Entry b) { return Double.compare(best.get(a), best.get(b)); }
        });
        return out.subList(0, Math.min(3, out.size()));
    }

    // ------------------------------------------------------------------ answering

    /** The reply to one chat message. */
    public List<Line> ask(String message) {
        String m = message.trim();
        if (m.isEmpty() || normalize(m).equals("help")) return help();
        if (normalize(m).equals("list") || normalize(m).equals("all")) return list();

        // answering "which one?": a number or a name from the choices
        if (pending != null) {
            List<Entry> choices = pending;
            String n = normalize(m);
            if (n.matches("\\d+")) {
                int i = Integer.parseInt(n) - 1;
                if (i >= 0 && i < choices.size()) { pending = null; return answer(choices.get(i)); }
                return which(choices, "Pick a number from 1 to " + choices.size() + ".");
            }
            List<Entry> found = find(m);
            List<Entry> inChoices = new ArrayList<Entry>();
            for (Entry e : found) if (choices.contains(e)) inChoices.add(e);
            if (inChoices.size() == 1 && found.size() == 1) { pending = null; return answer(inChoices.get(0)); }
            pending = null;      // a new question
        }

        List<Entry> found = find(m);
        if (found.size() == 1) return answer(found.get(0));
        if (found.size() > 1) return which(found, "You asked about " + found.size() + " things. Which one first?");

        List<Line> out = new ArrayList<Line>();
        List<Entry> near = closest(m);
        out.add(new Line("title", "☀ Sun Coach", null));
        if (!near.isEmpty()) {
            pending = near;
            out.add(new Line("text", "I'm not sure what you mean. Did you mean one of these?", null));
            for (int i = 0; i < near.size(); i++) out.add(new Line("step", (i + 1) + ". " + near.get(i).name, null));
            out.add(new Line("muted", "Reply with /coach and the number.", null));
        } else {
            out.add(new Line("text", "I don't know that one yet. Try /coach list to see everything I can explain.", null));
        }
        return out;
    }

    private List<Line> which(List<Entry> choices, String question) {
        pending = new ArrayList<Entry>(choices);
        List<Line> out = new ArrayList<Line>();
        out.add(new Line("title", "☀ Sun Coach", null));
        out.add(new Line("text", question, null));
        for (int i = 0; i < choices.size(); i++) out.add(new Line("step", (i + 1) + ". " + choices.get(i).name, null));
        out.add(new Line("muted", "Reply with /coach and the number or the name, e.g. /coach 1", null));
        return out;
    }

    private List<Line> answer(Entry e) {
        if (e.group) {
            List<Entry> members = new ArrayList<Entry>();
            for (String id : e.members) if (entries.containsKey(id)) members.add(entries.get(id));
            return which(members, e.name + ": there are a few kinds. Which one do you want to learn?");
        }
        List<Line> out = new ArrayList<Line>();
        out.add(new Line("title", "☀ " + e.name, null));
        out.add(new Line("text", e.summary, null));
        if (!e.steps.isEmpty()) {
            out.add(new Line("label", "How to do it", null));
            for (int i = 0; i < e.steps.size(); i++) out.add(new Line("step", (i + 1) + ". " + e.steps.get(i), null));
        }
        if (!e.mistakes.isEmpty()) {
            out.add(new Line("label", "Common mistakes", null));
            for (String s : e.mistakes) out.add(new Line("step", "• " + s, null));
        }
        if (e.clip != null) out.add(new Line("link", "▶ Watch our clip", e.clip));
        for (String q : e.videos) out.add(new Line("link", "▶ Videos on YouTube", youtube(q)));
        return out;
    }

    private List<Line> help() {
        List<Line> out = new ArrayList<Line>();
        out.add(new Line("title", "☀ Sun Coach", null));
        out.add(new Line("text", "Ask me how to do a PvP technique, for example:", null));
        out.add(new Line("step", "/coach how do i w tap", null));
        out.add(new Line("step", "/coach block hitting", null));
        out.add(new Line("step", "/coach how to escape combos", null));
        out.add(new Line("muted", "/coach list shows everything I can explain.", null));
        return out;
    }

    private List<Line> list() {
        Map<String, List<String>> byCategory = new LinkedHashMap<String, List<String>>();
        for (Entry e : techniques()) {
            if (!byCategory.containsKey(e.category)) byCategory.put(e.category, new ArrayList<String>());
            byCategory.get(e.category).add(e.name);
        }
        List<Line> out = new ArrayList<Line>();
        out.add(new Line("title", "☀ Sun Coach: 1.8 techniques", null));
        for (Map.Entry<String, List<String>> c : byCategory.entrySet()) {
            out.add(new Line("label", c.getKey(), null));
            StringBuilder sb = new StringBuilder();
            for (String n : c.getValue()) sb.append(sb.length() > 0 ? ", " : "").append(n);
            out.add(new Line("step", sb.toString(), null));
        }
        return out;
    }

    static String youtube(String query) {
        try { return "https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8"); }
        catch (Exception e) { return "https://www.youtube.com"; }
    }

    /** True while the coach is waiting for "which one?". */
    public boolean waiting() { return pending != null; }
}
