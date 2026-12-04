package com.vortexclient.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * The Quick Play bar along the bottom of Home: pinned tiles that start the game in one click. A tile is a game version
 * (plays that version's current instance), one instance, or a server (plays and joins it straight away: --server on
 * 1.8.9, --quickPlayMultiplayer on 1.21+). Kept in Settings.quickPlay; the tiles are added from the bar's + tile (QuickPlayDialog) and
 * edited or removed from the tile itself (hover).
 */
final class QuickPlay {
    private QuickPlay() {}

    static final String DEFAULTS = "v:1.8.9;v:1.21.11;v:26.3;s:mc.hypixel.net|1.8.9|Hypixel";

    static final class Tile {
        final char kind;            // 'v' version, 'i' instance, 's' server
        final String ref;           // version id, instance id, or server address
        final String version;       // servers: the version to join with
        final String name;          // servers: the shown name
        Tile(char kind, String ref, String version, String name) { this.kind = kind; this.ref = ref; this.version = version; this.name = name; }

        static Tile version(GameVersion v) { return new Tile('v', v.id, v.id, null); }
        static Tile instance(Instance in) { return new Tile('i', in.id, in.version, null); }
        static Tile server(String address, GameVersion v, String name) { return new Tile('s', address.trim(), v.id, name); }

        String encode() {
            return kind == 's' ? "s:" + clean(ref) + "|" + version + "|" + clean(name) : kind + ":" + ref;
        }

        boolean same(Tile o) { return kind == o.kind && ref.equalsIgnoreCase(o.ref) && (kind != 's' || version.equals(o.version)); }

        Tile withVersion(GameVersion v) { return new Tile(kind, ref, v.id, name); }
    }

    /** The Play card's server ("address|version|name" in Settings.playServer), or null. */
    static Tile playServer(Settings s) {
        if (s.playServer == null || s.playServer.trim().isEmpty()) return null;
        String[] f = s.playServer.split("\\|", -1);
        if (address(f[0]) == null) return null;
        return new Tile('s', f[0].trim(), GameVersion.of(f.length > 1 && !f[1].isEmpty() ? f[1] : GameVersion.LEGACY.id).id,
                f.length > 2 && !f[2].trim().isEmpty() ? f[2].trim() : nameFor(f[0]));
    }

    static void setPlayServer(Settings s, Tile t) {
        s.playServer = t == null ? "" : clean(t.ref) + "|" + t.version + "|" + clean(t.name);
        s.save();
    }

    /** Servers to choose from on the Play card: the card's own, Quick Play's, then every server joined before. */
    static List<Tile> servers(Settings s, Stats stats) {
        List<Tile> out = new ArrayList<Tile>();
        Tile cur = playServer(s);
        if (cur != null) out.add(cur);
        for (Tile t : load(s)) if (t.kind == 's' && !contains(out, t.ref)) out.add(t);
        if (stats != null) for (String a : stats.recentServers()) {
            if (contains(out, a) || address(a) == null) continue;
            out.add(new Tile('s', a, GameVersion.of(s.gameVersion == null || s.gameVersion.isEmpty() ? GameVersion.LEGACY.id : s.gameVersion).id, nameFor(a)));
        }
        return out;
    }

    private static boolean contains(List<Tile> l, String address) {
        for (Tile t : l) if (Stats.key(t.ref).equals(Stats.key(address))) return true;
        return false;
    }

    private static String clean(String s) { return s == null ? "" : s.replace(";", " ").replace("|", " ").trim(); }

    static List<Tile> load(Settings s) {
        List<Tile> out = new ArrayList<Tile>();
        String raw = s.quickPlay == null || s.quickPlay.trim().isEmpty() ? DEFAULTS : s.quickPlay;
        if (raw.trim().equals("-")) return out;                                  // the user removed every tile
        for (String part : raw.split(";")) {
            part = part.trim();
            if (part.length() < 3 || part.charAt(1) != ':') continue;
            char k = part.charAt(0);
            String rest = part.substring(2);
            if (k == 's') {
                String[] f = rest.split("\\|", -1);
                if (f[0].trim().isEmpty()) continue;
                String ver = f.length > 1 && !f[1].isEmpty() ? f[1] : GameVersion.LEGACY.id;
                String name = f.length > 2 && !f[2].trim().isEmpty() ? f[2].trim() : nameFor(f[0]);
                out.add(new Tile('s', f[0].trim(), GameVersion.of(ver).id, name));
            } else if (k == 'v' || k == 'i') {
                out.add(new Tile(k, rest, k == 'v' ? GameVersion.of(rest).id : null, null));
            }
        }
        return out;
    }

    static void save(Settings s, List<Tile> tiles) {
        StringBuilder b = new StringBuilder();
        for (Tile t : tiles) { if (b.length() > 0) b.append(';'); b.append(t.encode()); }
        s.quickPlay = b.length() == 0 ? "-" : b.toString();
        s.save();
    }

    /** "mc.hypixel.net" → "Hypixel", "play.example.org:25566" → "Example". */
    static String nameFor(String address) {
        String a = address.trim().toLowerCase();
        int c = a.indexOf(':');
        if (c > 0) a = a.substring(0, c);
        String[] parts = a.split("\\.");
        String pick = parts[0];
        if (parts.length >= 2) {
            pick = parts[parts.length - 2];
            if (parts.length == 4 && a.matches("[0-9.]+")) return address.trim();      // an IP address
        }
        return pick.isEmpty() ? address.trim() : Character.toUpperCase(pick.charAt(0)) + pick.substring(1);
    }

    /** A server address as typed: host or host:port, no spaces, no scheme. Null if it isn't one. */
    static String address(String typed) {
        if (typed == null) return null;
        String a = typed.trim().replaceFirst("^(?i)minecraft://", "");
        if (a.isEmpty() || a.contains(" ") || a.contains("/")) return null;
        return a.matches("[A-Za-z0-9.\\-_]+(:\\d{1,5})?") ? a : null;
    }
}
