package com.vortexclient.net;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;

/**
 * Firebase Realtime Database over its REST API: get / put / patch / post / delete, a conditional put (only if the
 * value hasn't changed, used to claim usernames), and live streams (server-sent events) mirrored into a local tree.
 */
final class Db {
    private final NetConfig cfg;
    private final Session s;

    Db(NetConfig cfg, Session s) { this.cfg = cfg; this.s = s; }

    private String url(String path, String extra) throws Exception {
        Auth.refresh(cfg, s);
        return cfg.databaseUrl + "/" + path + ".json?auth=" + Http.enc(s.idToken) + (extra == null ? "" : "&" + extra);
    }

    Object get(String path) throws Exception {
        Http.Response r = Http.send("GET", url(path, null), null, null, null);
        check(r, path);
        return NetJson.parse(r.body);
    }

    void put(String path, Object value) throws Exception { check(Http.send("PUT", url(path, "print=silent"), NetJson.write(value), null, null), path); }

    void patch(String path, Map<String, Object> value) throws Exception { check(Http.send("PATCH", url(path, "print=silent"), NetJson.write(value), null, null), path); }

    String post(String path, Object value) throws Exception {
        Http.Response r = Http.send("POST", url(path, null), NetJson.write(value), null, null);
        check(r, path);
        return NetJson.str(NetJson.obj(NetJson.parse(r.body)).get("name"));
    }

    void delete(String path) throws Exception { check(Http.send("DELETE", url(path, "print=silent"), null, null, null), path); }

    /** Writes only if nobody wrote there first (ETag). False when it was taken. */
    boolean putIfAbsent(String path, Object value) throws Exception {
        Map<String, String> h = new HashMap<String, String>();
        h.put("X-Firebase-ETag", "true");
        Http.Response cur = Http.send("GET", url(path, null), null, null, h);
        check(cur, path);
        if (NetJson.parse(cur.body) != null) return false;
        h.clear();
        h.put("if-match", cur.etag == null ? "null_etag" : cur.etag);
        Http.Response r = Http.send("PUT", url(path, null), NetJson.write(value), null, h);
        if (r.code == 412) return false;
        check(r, path);
        return true;
    }

    private static void check(Http.Response r, String path) throws IOException {
        if (r.code >= 300) throw new IOException("SunNet " + path + ": " + r.code + " " + r.body);
    }

    // ------------------------------------------------------------------ live streams

    interface Listener { void changed(); }

    /** A path kept in sync: {@link #value()} is the current tree, {@code listener} hears every change. */
    final class Stream {
        final String path;
        private volatile Object tree;
        private volatile boolean running = true, live;
        /** The database stopped letting us read this path (e.g. removed from a party). */
        volatile boolean cancelled;
        private final Listener listener;

        Stream(String path, Listener listener) {
            this.path = path;
            this.listener = listener;
            Thread t = new Thread(new Runnable() { public void run() { loop(); } }, "sunnet-" + path);
            t.setDaemon(true);
            t.start();
        }

        Object value() { return tree; }

        boolean live() { return live; }

        void close() { running = false; }

        private void loop() {
            int backoff = 1000;
            while (running) {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url(path, null)).openConnection();
                    c.setRequestProperty("Accept", "text/event-stream");
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(70000);                     // Firebase sends a keep-alive every 30 s
                    c.setInstanceFollowRedirects(true);
                    if (c.getResponseCode() == 401 || c.getResponseCode() == 403) {            // no permission (anymore)
                        if (s.expiresAt != 0 && System.currentTimeMillis() < s.expiresAt) { cancelled = true; if (listener != null) listener.changed(); return; }
                        s.expiresAt = 0;
                        throw new IOException("auth");
                    }
                    BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), Http.UTF8));
                    live = true;
                    backoff = 1000;
                    String event = null, line;
                    while (running && (line = r.readLine()) != null) {
                        if (line.startsWith("event:")) event = line.substring(6).trim();
                        else if (line.startsWith("data:")) {
                            String data = line.substring(5).trim();
                            if ("put".equals(event) || "patch".equals(event)) apply(event, NetJson.obj(NetJson.parse(data)));
                            else if ("cancel".equals(event)) { cancelled = true; if (listener != null) listener.changed(); running = false; break; }
                            else if ("auth_revoked".equals(event)) { s.expiresAt = 0; break; }
                        }
                    }
                    r.close();
                } catch (Exception e) {
                    // offline or token expired: try again
                }
                live = false;
                if (!running) return;
                try { Thread.sleep(backoff); } catch (InterruptedException e) { return; }
                backoff = Math.min(30000, backoff * 2);
            }
        }

        @SuppressWarnings("unchecked")
        private void apply(String event, Map<String, Object> msg) {
            if (msg == null) return;
            String p = NetJson.str(msg.get("path"));
            Object data = msg.get("data");
            synchronized (this) {
                if (p == null || p.equals("/")) {
                    if ("put".equals(event)) tree = data;
                    else if (data instanceof Map) tree = merge(tree, (Map<String, Object>) data);
                } else tree = set(tree, p.substring(1).split("/"), 0, event, data);
            }
            if (listener != null) listener.changed();
        }
    }

    Stream stream(String path, Listener l) { return new Stream(path, l); }

    @SuppressWarnings("unchecked")
    private static Object merge(Object tree, Map<String, Object> patch) {
        Map<String, Object> m = tree instanceof Map ? new LinkedHashMap<String, Object>((Map<String, Object>) tree) : new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : patch.entrySet()) { if (e.getValue() == null) m.remove(e.getKey()); else m.put(e.getKey(), e.getValue()); }
        return m;
    }

    @SuppressWarnings("unchecked")
    private static Object set(Object tree, String[] keys, int i, String event, Object data) {
        Map<String, Object> m = tree instanceof Map ? new LinkedHashMap<String, Object>((Map<String, Object>) tree) : new LinkedHashMap<String, Object>();
        if (i == keys.length - 1) {
            Object v = "patch".equals(event) && data instanceof Map ? merge(m.get(keys[i]), (Map<String, Object>) data) : data;
            if (v == null) m.remove(keys[i]); else m.put(keys[i], v);
        } else {
            Object child = set(m.get(keys[i]), keys, i + 1, event, data);
            if (child instanceof Map && ((Map<?, ?>) child).isEmpty()) m.remove(keys[i]); else m.put(keys[i], child);
        }
        return m;
    }
}
