package com.sunclient.server;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;

/** Many players in party games at once, against a server in its own process with 512 MB: ./gradlew loadTest -Pplayers=1000 */
@Tag("load")
class LoadTest {
    @Test void partyGames() throws Exception {
        int players = Integer.getInteger("players", 1000) / 4 * 4, seconds = Integer.getInteger("seconds", 20);
        try (Kit k = new Kit(c -> { })) {
            k.main.close();
            int port;
            try (var s = new java.net.ServerSocket(0)) { port = s.getLocalPort(); }
            ProcessBuilder b = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-Xmx512m", "-cp", System.getProperty("java.class.path"), "com.sunclient.server.Main");
            b.environment().putAll(Map.of("SUNNET_PORT", "" + port, "SUNNET_DB_URL", k.cfg.dbUrl, "SUNNET_DB_USER", "postgres", "SUNNET_MOJANG", k.cfg.mojang,
                    "SUNNET_MAX_ONLINE", "" + players * 2, "SUNNET_MAX_PER_ADDRESS", "1000000"));
            Process p = b.inheritIO().start();
            try {
                for (int i = 0; ; i++) { try (var s = new java.net.Socket("127.0.0.1", port)) { break; } catch (Exception e) { if (i > 100) throw e; Thread.sleep(100); } }
                run(k, p, port, players, seconds);
            } finally { p.destroy(); p.waitFor(); }
        }
    }

    /** CPU time so far, from ps ("[hh:]mm:ss.cc"): ProcessHandle doesn't know it on macOS. */
    private static long cpuMs(Process p) throws Exception {
        assertTrue(p.isAlive(), "the server died");
        String t = new String(new ProcessBuilder("ps", "-o", "time=", "-p", "" + p.pid()).start().getInputStream().readAllBytes()).trim();
        double s = 0;
        for (String x : t.split(":")) s = s * 60 + Double.parseDouble(x);
        return (long) (s * 1000);
    }

    private void run(Kit k, Process p, int port, int players, int seconds) throws Exception {
        k.port = port;
        long t0 = System.nanoTime();
        Kit.Client[] all = new Kit.Client[players];
        try (ExecutorService x = Executors.newFixedThreadPool(32)) {
            List<Future<?>> w = new ArrayList<>();
            for (int i = 0; i < players; i++) { int n = i; w.add(x.submit(() -> { all[n] = k.join("Load" + n); all[n].ok("presence", "inGame", true); return null; })); }
            for (Future<?> z : w) z.get();
            System.out.printf("%d players signed in within %.1f s%n", players, (System.nanoTime() - t0) / 1e9);
            w.clear();
            for (int i = 0; i < players; i += 4) { int n = i; w.add(x.submit(() -> { ServerTest.party(all[n], all[n + 1], all[n + 2], all[n + 3]); all[n].ok("game.start", "game", "glide", "seed", n); return null; })); }
            for (Future<?> z : w) z.get();
        }
        LongAdder got = new LongAdder(), bytes = new LongAdder();
        ConcurrentLinkedQueue<Long> late = new ConcurrentLinkedQueue<>();
        AtomicBoolean measure = new AtomicBoolean();
        for (Kit.Client c : all) {
            c.in.clear();
            c.tap = s -> {
                if (!measure.get() || !s.startsWith("{\"t\":\"game.state\"")) return;
                got.increment();
                bytes.add(s.length() + 4);
                if (ThreadLocalRandom.current().nextInt(20) == 0) late.add(System.nanoTime() - JsonParser.parseString(s).getAsJsonObject().getAsJsonObject("s").get("t").getAsLong());
            };
        }
        ScheduledExecutorService beat = Executors.newScheduledThreadPool(4);
        for (int i = 0; i < players; i++) {
            Kit.Client c = all[i];
            beat.scheduleAtFixedRate(() -> c.ws.sendText("{\"t\":\"game.state\",\"s\":{\"x\":12.345,\"y\":64.5,\"vy\":-0.123,\"alive\":true,\"score\":12,\"t\":" + System.nanoTime() + "}}", true),
                    i * 83_000L / players, 83_333, TimeUnit.MICROSECONDS);
        }
        Thread.sleep(3000);
        long cpu = cpuMs(p), at = System.nanoTime();
        measure.set(true);
        Thread.sleep(seconds * 1000L);
        measure.set(false);
        double took = (System.nanoTime() - at) / 1e9;
        cpu = cpuMs(p) - cpu;
        long rss = Long.parseLong(new String(new ProcessBuilder("ps", "-o", "rss=", "-p", "" + p.pid()).start().getInputStream().readAllBytes()).trim());
        String metrics = Kit.HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/metrics")).build(), HttpResponse.BodyHandlers.ofString()).body();
        beat.shutdownNow();
        long[] l = late.stream().mapToLong(Long::longValue).sorted().toArray();
        double expected = players * 12.0 * 3 * took, share = got.sum() / expected;
        System.out.printf("%.0f messages/s delivered (%.1f%% of expected), late p50 %.1f ms, p99 %.1f ms, max %.1f ms%n", got.sum() / took, share * 100, l[l.length / 2] / 1e6, l[(int) (l.length * 0.99)] / 1e6, l[l.length - 1] / 1e6);
        System.out.printf("server: %.2f CPU cores, %d MB memory, %.1f MB/s out, %.0f MB per player and hour%n", cpu / 1000.0 / took, rss >> 10, bytes.sum() / took / 1e6, bytes.sum() / took / players * 3600 / 1e6);
        System.out.println(metrics);
        assertTrue(share > 0.95, "too much was lost");
    }
}
