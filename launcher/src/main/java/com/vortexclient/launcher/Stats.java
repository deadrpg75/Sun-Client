package com.vortexclient.launcher;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * Play time, kept by the launcher in stats.json in the data folder: per instance (time played, sessions, the last
 * server and time on each server) and per server (time, joins, last joined). Fed by GameLauncher: a session runs from
 * the game starting to its exit, and a server visit from the game's "Connecting to host, port" log line to the next
 * one, a singleplayer world, or the exit.
 */
final class Stats {
    static final class Server {
        long ms, last;
        int joins;
    }

    static final class Inst {
        long ms, last;
        int sessions;
        String lastServer = "";
        final Map<String, Server> servers = new LinkedHashMap<String, Server>();

        /** The server this instance spent the most time on ("" if none). */
        String topServer() {
            String best = "";
            long most = -1;
            for (Map.Entry<String, Server> e : servers.entrySet())
                if (e.getValue().ms > most) { most = e.getValue().ms; best = e.getKey(); }
            return best;
        }
    }

    private static Stats instance;
    private final File file;
    private final Map<String, Inst> instances = new HashMap<String, Inst>();
    private final Map<String, Server> servers = new HashMap<String, Server>();
    /** Running sessions: instance id → start, and the server visit going on. */
    private final Map<String, Long> liveStart = new HashMap<String, Long>();
    private final Map<String, String> liveServer = new HashMap<String, String>();
    private final Map<String, Long> liveServerStart = new HashMap<String, Long>();

    private Stats(File file) { this.file = file; }

    static synchronized Stats get(Paths paths) {
        if (instance == null) { instance = new Stats(new File(paths.base, "stats.json")); instance.load(); }
        return instance;
    }

    /** A server address as one key: lower case, the default port left off. */
    static String key(String address) {
        if (address == null) return "";
        String a = address.trim().toLowerCase(Locale.ROOT);
        if (a.endsWith(":25565")) a = a.substring(0, a.length() - 6);
        return a.endsWith(".") ? a.substring(0, a.length() - 1) : a;
    }

    synchronized Inst inst(String id) {
        Inst i = instances.get(id);
        return i == null ? new Inst() : i;
    }

    synchronized Server server(String address) {
        Server s = servers.get(key(address));
        return s == null ? new Server() : s;
    }

    /** Time played including a session that is running now. */
    synchronized long playMs(String instanceId) {
        Long st = liveStart.get(instanceId);
        return inst(instanceId).ms + (st == null ? 0 : System.currentTimeMillis() - st);
    }

    synchronized long serverMs(String address) {
        String k = key(address);
        long live = 0;
        for (Map.Entry<String, String> e : liveServer.entrySet())
            if (k.equals(e.getValue())) live += System.currentTimeMillis() - liveServerStart.get(e.getKey());
        return server(k).ms + live;
    }

    /** Every server ever joined, most recent first. */
    synchronized List<String> recentServers() {
        List<String> out = new ArrayList<String>(servers.keySet());
        Collections.sort(out, (a, b) -> Long.compare(servers.get(b).last, servers.get(a).last));
        return out;
    }

    // ------------------------------------------------------------------ a game session

    synchronized void begin(Instance in) {
        liveStart.put(in.id, System.currentTimeMillis());
        Inst i = instances.get(in.id);
        if (i == null) instances.put(in.id, i = new Inst());
        i.sessions++;
        i.last = System.currentTimeMillis();
        save();
    }

    /** Called for every line the game prints. */
    void line(Instance in, String line) {
        int c = line.indexOf("Connecting to ");
        if (c >= 0) {
            String rest = line.substring(c + 14).trim();
            int comma = rest.indexOf(',');
            if (comma <= 0) return;
            String host = rest.substring(0, comma).trim(), port = rest.substring(comma + 1).trim().replaceAll("[^0-9].*$", "");
            if (host.isEmpty() || host.contains(" ")) return;
            joined(in, host + (port.isEmpty() || "25565".equals(port) ? "" : ":" + port));
        } else if (line.contains("Starting integrated minecraft server") || line.contains("Starting integrated server")) {
            leave(in);
        }
    }

    synchronized void joined(Instance in, String address) {
        leave(in);
        String k = key(address);
        long now = System.currentTimeMillis();
        liveServer.put(in.id, k);
        liveServerStart.put(in.id, now);
        Server s = servers.get(k);
        if (s == null) servers.put(k, s = new Server());
        s.joins++;
        s.last = now;
        Inst i = instances.get(in.id);
        if (i == null) instances.put(in.id, i = new Inst());
        i.lastServer = k;
        Server is = i.servers.get(k);
        if (is == null) i.servers.put(k, is = new Server());
        is.joins++;
        is.last = now;
        save();
    }

    private void leave(Instance in) {
        String k = liveServer.remove(in.id);
        Long st = liveServerStart.remove(in.id);
        if (k == null || st == null) return;
        long d = System.currentTimeMillis() - st;
        Server s = servers.get(k);
        if (s != null) s.ms += d;
        Inst i = instances.get(in.id);
        if (i != null) { Server is = i.servers.get(k); if (is != null) is.ms += d; }
    }

    synchronized void end(Instance in) {
        leave(in);
        Long st = liveStart.remove(in.id);
        if (st != null) {
            Inst i = instances.get(in.id);
            if (i == null) instances.put(in.id, i = new Inst());
            i.ms += System.currentTimeMillis() - st;
        }
        save();
    }

    // ------------------------------------------------------------------ the file

    private void load() {
        if (!file.isFile()) return;
        try {
            Map<String, Object> root = Json.obj(Json.parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)));
            Map<String, Object> is = Json.obj(root.get("instances"));
            if (is != null) for (Map.Entry<String, Object> e : is.entrySet()) {
                Map<String, Object> m = Json.obj(e.getValue());
                Inst i = new Inst();
                i.ms = Json.num(m.get("ms"));
                i.last = Json.num(m.get("last"));
                i.sessions = (int) Json.num(m.get("sessions"));
                if (m.get("lastServer") != null) i.lastServer = Json.str(m.get("lastServer"));
                Map<String, Object> sv = Json.obj(m.get("servers"));
                if (sv != null) for (Map.Entry<String, Object> s : sv.entrySet()) i.servers.put(s.getKey(), server(Json.obj(s.getValue())));
                instances.put(e.getKey(), i);
            }
            Map<String, Object> sv = Json.obj(root.get("servers"));
            if (sv != null) for (Map.Entry<String, Object> s : sv.entrySet()) servers.put(s.getKey(), server(Json.obj(s.getValue())));
        } catch (Exception ignored) {}
    }

    private static Server server(Map<String, Object> m) {
        Server s = new Server();
        if (m == null) return s;
        s.ms = Json.num(m.get("ms"));
        s.last = Json.num(m.get("last"));
        s.joins = (int) Json.num(m.get("joins"));
        return s;
    }

    private static Map<String, Object> write(Server s) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("ms", s.ms);
        m.put("last", s.last);
        m.put("joins", s.joins);
        return m;
    }

    private void save() {
        Map<String, Object> root = new LinkedHashMap<String, Object>(), is = new LinkedHashMap<String, Object>(), sv = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Inst> e : instances.entrySet()) {
            Inst i = e.getValue();
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("ms", i.ms);
            m.put("last", i.last);
            m.put("sessions", i.sessions);
            m.put("lastServer", i.lastServer);
            Map<String, Object> s = new LinkedHashMap<String, Object>();
            for (Map.Entry<String, Server> x : i.servers.entrySet()) s.put(x.getKey(), write(x.getValue()));
            m.put("servers", s);
            is.put(e.getKey(), m);
        }
        for (Map.Entry<String, Server> e : servers.entrySet()) sv.put(e.getKey(), write(e.getValue()));
        root.put("instances", is);
        root.put("servers", sv);
        try {
            File tmp = new File(file.getPath() + ".tmp");
            Files.write(tmp.toPath(), Json.write(root).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {}
    }

    /** "3 h 20 min", "45 min", "under a minute", "—" for nothing yet. */
    static String duration(long ms) {
        if (ms <= 0) return "—";
        long min = ms / 60000;
        if (min < 1) return "< 1 min";
        if (min < 60) return min + " min";
        long h = min / 60, m = min % 60;
        if (h < 100) return h + " h" + (m > 0 ? " " + m + " min" : "");
        return h + " h";
    }
}
