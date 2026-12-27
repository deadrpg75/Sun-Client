package com.sunclient.server;

import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** A server with a real PostgreSQL and a stand-in for Mojang, and clients to talk to it. */
final class Kit implements AutoCloseable {
    static final HttpClient HTTP = HttpClient.newHttpClient();
    final EmbeddedPostgres pg;
    final HttpServer mojang;
    /** serverId → "uuid name", what the real client tells Mojang. */
    final Map<String, String> joined = new ConcurrentHashMap<>();
    final Config cfg = new Config();
    Main main;
    /** Another server's port (the load test), or 0 for ours. */
    int port;

    Kit(Consumer<Config> change) throws Exception {
        pg = EmbeddedPostgres.start();
        mojang = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mojang.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        mojang.createContext("/", x -> {
            Map<String, String> q = new HashMap<>();
            for (String kv : x.getRequestURI().getQuery().split("&")) q.put(kv.split("=")[0], kv.split("=")[1]);
            String j = joined.remove(q.get("serverId"));
            if (j == null || !j.split(" ")[1].equalsIgnoreCase(q.get("username"))) { x.sendResponseHeaders(204, -1); x.close(); return; }
            byte[] b = ("{\"id\":\"" + j.split(" ")[0] + "\",\"name\":\"" + j.split(" ")[1] + "\",\"properties\":[]}").getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        mojang.start();
        cfg.host = "127.0.0.1";
        cfg.port = 0;
        cfg.dbUrl = pg.getJdbcUrl("postgres", "postgres");
        cfg.dbUser = "postgres";
        cfg.mojang = "http://127.0.0.1:" + mojang.getAddress().getPort();
        cfg.maxPerAddress = 1_000_000;
        change.accept(cfg);
        main = new Main(cfg);
    }

    void restart() throws Exception { main.close(); main = new Main(cfg); }

    @Override public void close() throws Exception { main.close(); mojang.stop(0); pg.close(); }

    static UUID id(String name) { return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)); }

    Client connect() throws Exception { return new Client(this); }

    Client join(String name) throws Exception { return join(name, id(name)); }

    Client join(String name, UUID id) throws Exception {
        Client c = connect();
        c.send("hello");
        c.prove(name, id);
        c.state = c.next("state");
        return c;
    }

    static final class Client implements WebSocket.Listener {
        final Kit kit;
        final WebSocket ws;
        final BlockingQueue<JsonObject> in = new LinkedBlockingQueue<>();
        final CountDownLatch gone = new CountDownLatch(1);
        final StringBuilder part = new StringBuilder();
        volatile Consumer<String> tap;
        JsonObject state;
        int ids;

        Client(Kit kit) throws Exception {
            this.kit = kit;
            ws = HTTP.newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + (kit.port != 0 ? kit.port : kit.main.port) + "/v1/ws"), this).get(20, TimeUnit.SECONDS);
        }

        @Override public CompletionStage<?> onText(WebSocket w, CharSequence d, boolean last) {
            part.append(d);
            if (last) {
                String s = part.toString();
                part.setLength(0);
                if (tap != null) tap.accept(s); else in.add(JsonParser.parseString(s).getAsJsonObject());
            }
            w.request(1);
            return null;
        }
        @Override public CompletionStage<?> onClose(WebSocket w, int code, String why) { gone.countDown(); return null; }
        @Override public void onError(WebSocket w, Throwable t) { gone.countDown(); }

        static JsonObject msg(String t, Object... kv) {
            JsonObject o = new JsonObject();
            o.addProperty("t", t);
            for (int i = 0; i < kv.length; i += 2) o.add((String) kv[i], new Gson().toJsonTree(kv[i + 1]));
            return o;
        }

        synchronized void send(String t, Object... kv) { ws.sendText(msg(t, kv).toString(), true).join(); }

        void prove(String name, UUID id) throws Exception {
            String sid = next("challenge").get("serverId").getAsString();
            kit.joined.put(sid, Ids.hex(id) + " " + name);
            send("auth", "name", name);
        }

        /** The next message of this kind (others are skipped). */
        JsonObject next(String t) throws Exception { return next(t, o -> true); }

        JsonObject next(String t, Predicate<JsonObject> ok) throws Exception {
            long end = System.currentTimeMillis() + 8000;
            while (true) {
                JsonObject o = in.poll(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                if (o == null) throw new AssertionError("no \"" + t + "\" arrived");
                if (t.equals(Hub.str(o, "t")) && ok.test(o)) return o;
            }
        }

        /** Sends a request and gives its answer; events that came first stay for next(). */
        JsonObject ask(String t, Object... kv) throws Exception {
            int id = ++ids;
            JsonObject m = msg(t, kv);
            m.addProperty("id", id);
            ws.sendText(m.toString(), true).join();
            List<JsonObject> keep = new ArrayList<>();
            long end = System.currentTimeMillis() + 8000;
            try {
                while (true) {
                    JsonObject o = in.poll(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                    if (o == null) throw new AssertionError("no answer to " + t);
                    if (o.has("re") && o.get("re").getAsInt() == id) return o;
                    keep.add(o);
                }
            } finally { List<JsonObject> later = new ArrayList<>(); in.drainTo(later); in.addAll(keep); in.addAll(later); }
        }

        void ok(String t, Object... kv) throws Exception { JsonObject o = ask(t, kv); if (!o.get("ok").getAsBoolean()) throw new AssertionError(t + ": " + o); }

        String refused(String t, Object... kv) throws Exception { JsonObject o = ask(t, kv); if (o.get("ok").getAsBoolean()) throw new AssertionError(t + " should be refused"); return o.get("error").getAsString(); }

        /** Nothing of this kind comes within a moment. */
        void quiet(String t) throws Exception {
            Thread.sleep(250);
            for (JsonObject o : in) if (t.equals(Hub.str(o, "t"))) throw new AssertionError("unexpected " + o);
        }

        void leave() throws Exception { ws.sendClose(1000, ""); gone.await(5, TimeUnit.SECONDS); }
    }
}
