import com.sun.net.httpserver.*;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/**
 * A local stand-in for the Firebase pieces SunNet uses, for testing without a real project:
 *   java tools/sunnet-test/SunNetTestServer.java 9123
 * then put this in the data folder's sunnet.properties:
 *   apiKey=test
 *   databaseUrl=http://127.0.0.1:9123/db
 *   authUrl=http://127.0.0.1:9123/auth
 *   tokenUrl=http://127.0.0.1:9123/token
 * Sign-in accepts any email ("developer sign-in"). No security rules: test data only.
 */
public class SunNetTestServer {
    static Object root = new LinkedHashMap<String, Object>();
    static final List<Watcher> watchers = new CopyOnWriteArrayList<>();
    static final Random rnd = new Random();

    static final class Watcher { String path; BlockingQueue<String> q = new LinkedBlockingQueue<>(); }

    public static void main(String[] a) throws Exception {
        int port = a.length > 0 ? Integer.parseInt(a[0]) : 9123;
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        s.setExecutor(Executors.newCachedThreadPool());
        s.createContext("/auth", ex -> {
            String body = read(ex.getRequestBody());
            String post = str(field(body, "postBody"));
            String email = "";
            for (String kv : post.split("&")) if (kv.startsWith("dev_email=")) email = URLDecoder.decode(kv.substring(10), "UTF-8");
            if (email.isEmpty()) { send(ex, 400, "{\"error\":\"dev_email missing\"}"); return; }
            String uid = "u" + Integer.toHexString(email.toLowerCase().hashCode() & 0x7fffffff);
            send(ex, 200, "{\"localId\":\"" + uid + "\",\"email\":\"" + email + "\",\"idToken\":\"tok-" + uid + "\",\"refreshToken\":\"ref-" + uid + "\",\"expiresIn\":\"3600\"}");
        });
        s.createContext("/token", ex -> {
            String body = read(ex.getRequestBody());
            String ref = body.replaceAll(".*refresh_token=([^&]*).*", "$1");
            send(ex, 200, "{\"id_token\":\"tok-" + ref.replace("ref-", "") + "\",\"refresh_token\":\"" + ref + "\",\"expires_in\":\"3600\"}");
        });
        s.createContext("/db", SunNetTestServer::db);
        s.start();
        System.out.println("SunNet test server on http://127.0.0.1:" + port);
    }

    static void db(HttpExchange ex) throws IOException {
        String p = ex.getRequestURI().getPath().substring(3);           // after /db
        if (p.endsWith(".json")) p = p.substring(0, p.length() - 5);
        String path = p.replaceAll("^/+|/+$", "");
        String method = ex.getRequestMethod();
        String override = ex.getRequestHeaders().getFirst("X-HTTP-Method-Override");
        if (override != null) method = override;
        String accept = ex.getRequestHeaders().getFirst("Accept");
        if ("GET".equals(method) && accept != null && accept.contains("text/event-stream")) { stream(ex, path); return; }
        String body = "GET".equals(method) || "DELETE".equals(method) ? null : read(ex.getRequestBody());
        synchronized (SunNetTestServer.class) {
            Object cur = get(path);
            String etag = Integer.toHexString(Objects.hashCode(json(cur)));
            if ("GET".equals(method)) {
                if (ex.getRequestHeaders().getFirst("X-Firebase-ETag") != null) ex.getResponseHeaders().add("ETag", cur == null ? "null_etag" : etag);
                send(ex, 200, json(cur));
                return;
            }
            String ifMatch = ex.getRequestHeaders().getFirst("if-match");
            if (ifMatch != null && !ifMatch.equals(cur == null ? "null_etag" : etag)) { send(ex, 412, "{\"error\":\"etag\"}"); return; }
            Object v = body == null ? null : stamp(parse(body));
            String result = "null";
            switch (method) {
                case "PUT": set(path, v); result = json(v); break;
                case "PATCH": {
                    Map<String, Object> m = cur instanceof Map ? new LinkedHashMap<>(cast(cur)) : new LinkedHashMap<>();
                    for (Map.Entry<String, Object> e : cast(v).entrySet()) {
                        if (e.getKey().contains("/")) set(path + "/" + e.getKey(), e.getValue());
                        else if (e.getValue() == null) m.remove(e.getKey()); else m.put(e.getKey(), e.getValue());
                    }
                    if (!cast(v).keySet().stream().anyMatch(k -> k.contains("/"))) set(path, m);
                    result = json(v);
                    break;
                }
                case "POST": {
                    String id = "-P" + Long.toString(System.currentTimeMillis(), 36) + Integer.toString(rnd.nextInt(1 << 20), 36);
                    set(path + "/" + id, v);
                    result = "{\"name\":\"" + id + "\"}";
                    break;
                }
                case "DELETE": set(path, null); break;
                default: send(ex, 405, "{}"); return;
            }
            String q = ex.getRequestURI().getQuery();
            send(ex, 200, q != null && q.contains("print=silent") ? "" : result);
            notifyWatchers(path);
        }
    }

    static void notifyWatchers(String changed) {
        for (Watcher w : watchers) {
            if (changed.startsWith(w.path) || w.path.startsWith(changed) || w.path.isEmpty()) {
                w.q.offer("event: put\ndata: {\"path\":\"/\",\"data\":" + json(get(w.path)) + "}\n\n");
            }
        }
    }

    static void stream(HttpExchange ex, String path) throws IOException {
        ex.getResponseHeaders().add("Content-Type", "text/event-stream");
        ex.sendResponseHeaders(200, 0);
        Watcher w = new Watcher();
        w.path = path;
        OutputStream o = ex.getResponseBody();
        try {
            synchronized (SunNetTestServer.class) {
                watchers.add(w);
                w.q.offer("event: put\ndata: {\"path\":\"/\",\"data\":" + json(get(path)) + "}\n\n");
            }
            while (true) {
                String m = w.q.poll(20, TimeUnit.SECONDS);
                if (m == null) m = "event: keep-alive\ndata: null\n\n";
                o.write(m.getBytes(StandardCharsets.UTF_8));
                o.flush();
            }
        } catch (Exception e) {
            // client went away
        } finally {
            watchers.remove(w);
            try { o.close(); } catch (Exception ignored) {}
        }
    }

    // ---- tree

    static Object get(String path) {
        Object n = root;
        if (path.isEmpty()) return n;
        for (String k : path.split("/")) { if (!(n instanceof Map)) return null; n = cast(n).get(k); }
        return n;
    }

    static void set(String path, Object v) {
        if (path.isEmpty()) { root = v == null ? new LinkedHashMap<String, Object>() : v; return; }
        String[] ks = path.split("/");
        Map<String, Object> n = cast(root);
        List<Map<String, Object>> chain = new ArrayList<>();
        for (int i = 0; i < ks.length - 1; i++) {
            chain.add(n);
            Object c = n.get(ks[i]);
            if (!(c instanceof Map)) { c = new LinkedHashMap<String, Object>(); n.put(ks[i], c); }
            n = cast(c);
        }
        if (v == null) n.remove(ks[ks.length - 1]); else n.put(ks[ks.length - 1], v);
    }

    static Object stamp(Object v) {
        if (v instanceof Map) {
            Map<String, Object> m = cast(v);
            if (m.size() == 1 && "timestamp".equals(m.get(".sv"))) return System.currentTimeMillis();
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : m.entrySet()) { out.put(e.getKey(), stamp(e.getValue())); }
            return out;
        }
        return v;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> cast(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>(); }

    // ---- tiny JSON (same rules as net/NetJson)

    static Object field(String body, String k) { Object o = parse(body); return o instanceof Map ? cast(o).get(k) : null; }

    static String str(Object o) { return o == null ? "" : o.toString(); }

    static Object parse(String s) {
        try {
            Class<?> c = Class.forName("SunNetTestServer$P");
            return new P(s).value();
        } catch (ClassNotFoundException e) { return new P(s).value(); }
    }

    static final class P {
        final String s; int i;
        P(String s) { this.s = s; }
        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        Object value() {
            ws();
            if (i >= s.length()) return null;
            char c = s.charAt(i);
            if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<>(); ws(); if (s.charAt(i) == '}') { i++; return m; }
                while (true) { ws(); String k = (String) value(); ws(); i++; m.put(k, value()); ws(); if (s.charAt(i++) == '}') return m; } }
            if (c == '[') { i++; List<Object> l = new ArrayList<>(); ws(); if (s.charAt(i) == ']') { i++; return l; }
                while (true) { l.add(value()); ws(); if (s.charAt(i++) == ']') return l; } }
            if (c == '"') { StringBuilder sb = new StringBuilder(); i++;
                while (true) { char d = s.charAt(i++); if (d == '"') return sb.toString();
                    if (d == '\\') { char e = s.charAt(i++); if (e == 'u') { sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                        else sb.append(e == 'n' ? '\n' : e == 't' ? '\t' : e == 'r' ? '\r' : e); } else sb.append(d); } }
            if (s.startsWith("true", i)) { i += 4; return true; }
            if (s.startsWith("false", i)) { i += 5; return false; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i; while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            String n = s.substring(st, i);
            try { return Long.parseLong(n); } catch (NumberFormatException e) { return Double.parseDouble(n); }
        }
    }

    static String json(Object o) {
        if (o == null) return "null";
        if (o instanceof String) return "\"" + ((String) o).replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
        if (o instanceof Number || o instanceof Boolean) return o.toString();
        if (o instanceof Map) { StringBuilder sb = new StringBuilder("{"); boolean f = true;
            for (Map.Entry<String, Object> e : cast(o).entrySet()) { if (!f) sb.append(','); f = false; sb.append(json(e.getKey())).append(':').append(json(e.getValue())); }
            return sb.append('}').toString(); }
        if (o instanceof List) { StringBuilder sb = new StringBuilder("["); boolean f = true;
            for (Object v : (List<?>) o) { if (!f) sb.append(','); f = false; sb.append(json(v)); } return sb.append(']').toString(); }
        return json(o.toString());
    }

    static String read(InputStream in) throws IOException { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }

    static void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, b.length == 0 ? -1 : b.length);
        if (b.length > 0) { OutputStream o = ex.getResponseBody(); o.write(b); o.close(); } else ex.close();
    }
}
