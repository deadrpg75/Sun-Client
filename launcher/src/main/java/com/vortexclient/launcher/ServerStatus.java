package com.vortexclient.launcher;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/**
 * Asks a Minecraft server how it is doing, the way the game's server list does (Server List Ping): handshake, status
 * request, the JSON answer (version, players, MOTD, the 64x64 icon), then a ping packet for the round trip. Works
 * with every server version since 1.7. Answers are cached for a minute and icons also on disk, so tiles show their
 * icon straight away next time. Everything runs on a small worker pool; {@link #get} never blocks.
 */
final class ServerStatus {
    /** One answer. {@code error} is set (and the rest empty) when the server couldn't be reached. */
    static final class Info {
        final String address;
        final long at;
        String error;
        int online = -1, max = -1;
        long ping = -1;
        String version = "", motd = "";
        BufferedImage icon;
        Info(String address) { this.address = address; this.at = System.currentTimeMillis(); }
        boolean ok() { return error == null; }
    }

    private ServerStatus() {}

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "server-status");
        t.setDaemon(true);
        return t;
    });
    private static final Map<String, Info> CACHE = new ConcurrentHashMap<String, Info>();
    private static final Set<String> PENDING = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Map<String, BufferedImage> ICONS = new ConcurrentHashMap<String, BufferedImage>();
    private static final long FRESH_MS = 60000, FAILED_MS = 15000;
    static File iconDir;

    /** The latest answer for this address (null while the first one is on its way); asks again when it is stale. */
    static Info get(String address, Runnable done) {
        String key = key(address);
        Info i = CACHE.get(key);
        long age = i == null ? Long.MAX_VALUE : System.currentTimeMillis() - i.at;
        if (i == null || age > (i.ok() ? FRESH_MS : FAILED_MS)) refresh(address, done);
        return i;
    }

    /** Asks now (unless a request for it is already running). */
    static void refresh(final String address, final Runnable done) {
        final String key = key(address);
        if (!PENDING.add(key)) return;
        POOL.execute(() -> {
            Info i;
            try { i = query(address); }
            catch (Throwable t) { i = new Info(address); i.error = reason(t); }
            if (i.icon == null) i.icon = icon(address);
            else saveIcon(address, i.icon);
            CACHE.put(key, i);
            PENDING.remove(key);
            if (done != null) javax.swing.SwingUtilities.invokeLater(done);
        });
    }

    /** The icon this server had last time (memory, then disk); null if it never sent one. */
    static BufferedImage icon(String address) {
        String key = key(address);
        BufferedImage b = ICONS.get(key);
        if (b != null) return b;
        Info i = CACHE.get(key);
        if (i != null && i.icon != null) return i.icon;
        File f = iconFile(address);
        if (f != null && f.isFile()) {
            try { b = ImageIO.read(f); } catch (Exception ignored) {}
            if (b != null) { ICONS.put(key, b); return b; }
        }
        return null;
    }

    private static void saveIcon(String address, BufferedImage img) {
        ICONS.put(key(address), img);
        File f = iconFile(address);
        if (f == null) return;
        try { f.getParentFile().mkdirs(); ImageIO.write(img, "png", f); } catch (Exception ignored) {}
    }

    private static File iconFile(String address) {
        return iconDir == null ? null : new File(iconDir, key(address).replaceAll("[^a-z0-9._-]", "_") + ".png");
    }

    private static String key(String address) { return address.trim().toLowerCase(Locale.ROOT); }

    private static String reason(Throwable t) {
        if (t instanceof java.net.UnknownHostException) return "Unknown address";
        if (t instanceof java.net.SocketTimeoutException) return "Timed out";
        if (t instanceof java.net.ConnectException) return "Offline";
        return "Can't reach it";
    }

    // ------------------------------------------------------------------ the protocol

    static Info query(String address) throws IOException {
        String host = address.trim();
        int port = 25565;
        int c = host.lastIndexOf(':');
        boolean explicitPort = c > 0;
        if (explicitPort) {
            try { port = Integer.parseInt(host.substring(c + 1)); } catch (NumberFormatException e) { throw new IOException("bad port"); }
            host = host.substring(0, c);
        }
        String connectHost = host;
        int connectPort = port;
        if (!explicitPort) {                       // _minecraft._tcp SRV records, like the game does
            String[] srv = srv(host);
            if (srv != null) { connectHost = srv[0]; connectPort = Integer.parseInt(srv[1]); }
        }
        Info info = new Info(address);
        try (Socket s = new Socket()) {
            s.setSoTimeout(5000);
            s.setTcpNoDelay(true);
            s.connect(new InetSocketAddress(connectHost, connectPort), 5000);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));

            ByteArrayOutputStream hs = new ByteArrayOutputStream();
            DataOutputStream h = new DataOutputStream(hs);
            varInt(h, 0x00);                       // handshake
            varInt(h, 47);                         // protocol (any works for status)
            string(h, host);
            h.writeShort(port);
            varInt(h, 1);                          // next: status
            varInt(out, hs.size());
            out.write(hs.toByteArray());
            varInt(out, 1);                        // status request
            varInt(out, 0x00);
            out.flush();

            long sent = System.nanoTime();
            readVarInt(in);                        // length
            int id = readVarInt(in);
            if (id != 0x00) throw new IOException("unexpected packet " + id);
            int len = readVarInt(in);
            if (len < 0 || len > 1 << 21) throw new IOException("bad length");
            byte[] json = new byte[len];
            in.readFully(json);
            long firstRtt = (System.nanoTime() - sent) / 1000000L;
            parse(info, new String(json, StandardCharsets.UTF_8));

            try {                                  // ping: a few servers close here, keep the status answer then
                long t0 = System.nanoTime();
                varInt(out, 9);
                varInt(out, 0x01);
                out.writeLong(t0);
                out.flush();
                readVarInt(in);
                readVarInt(in);
                in.readLong();
                info.ping = Math.max(1, (System.nanoTime() - t0) / 1000000L);
            } catch (IOException e) {
                info.ping = Math.max(1, firstRtt);
            }
        }
        return info;
    }

    private static void parse(Info info, String text) {
        Object root = Json.parse(text);
        if (!(root instanceof Map)) return;
        Map<String, Object> m = Json.obj(root);
        Map<String, Object> v = m.get("version") instanceof Map ? Json.obj(m.get("version")) : null;
        if (v != null && v.get("name") != null) info.version = strip(Json.str(v.get("name")));
        Map<String, Object> p = m.get("players") instanceof Map ? Json.obj(m.get("players")) : null;
        if (p != null) { info.online = (int) Json.num(p.get("online")); info.max = (int) Json.num(p.get("max")); }
        StringBuilder sb = new StringBuilder();
        flatten(m.get("description"), sb);
        info.motd = strip(sb.toString()).replaceAll("[ \\t]+", " ").replaceAll(" *\\n *", "\n").trim();
        Object fav = m.get("favicon");
        if (fav instanceof String && ((String) fav).startsWith("data:image/png;base64,")) {
            try {
                byte[] png = Base64.getMimeDecoder().decode(((String) fav).substring(22));
                info.icon = ImageIO.read(new ByteArrayInputStream(png));
            } catch (Exception ignored) {}
        }
    }

    /** Text components: a plain string, or {"text": …, "extra": [...]}, or an array of either. */
    private static void flatten(Object o, StringBuilder sb) {
        if (o == null) return;
        if (o instanceof String) { sb.append((String) o); return; }
        if (o instanceof List) { for (Object e : Json.arr(o)) flatten(e, sb); return; }
        if (o instanceof Map) {
            Map<String, Object> m = Json.obj(o);
            if (m.get("text") != null) sb.append(Json.str(m.get("text")));
            if (m.get("translate") != null && m.get("text") == null) sb.append(Json.str(m.get("translate")));
            if (m.get("extra") != null) flatten(m.get("extra"), sb);
        }
    }

    /** Removes § colour / format codes. */
    static String strip(String s) { return s == null ? "" : s.replaceAll("§.", "").replace("§", ""); }

    private static String[] srv(String host) {
        if (host.matches("[0-9.]+") || "localhost".equalsIgnoreCase(host)) return null;
        try {
            Hashtable<String, String> env = new Hashtable<String, String>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            env.put("java.naming.provider.url", "dns:");
            env.put("com.sun.jndi.dns.timeout.initial", "1500");
            env.put("com.sun.jndi.dns.timeout.retries", "1");
            javax.naming.directory.InitialDirContext ctx = new javax.naming.directory.InitialDirContext(env);
            javax.naming.directory.Attribute a = ctx.getAttributes("_minecraft._tcp." + host, new String[]{"SRV"}).get("SRV");
            ctx.close();
            if (a == null || a.size() == 0) return null;
            String[] f = a.get(0).toString().trim().split("\\s+");   // priority weight port target
            if (f.length < 4) return null;
            String target = f[3].endsWith(".") ? f[3].substring(0, f[3].length() - 1) : f[3];
            return new String[]{target, f[2]};
        } catch (Throwable t) {                    // no record, or no DNS provider in this runtime
            return null;
        }
    }

    private static void varInt(DataOutputStream out, int v) throws IOException {
        while ((v & ~0x7F) != 0) { out.writeByte((v & 0x7F) | 0x80); v >>>= 7; }
        out.writeByte(v);
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int v = 0, n = 0;
        while (true) {
            int b = in.readUnsignedByte();
            v |= (b & 0x7F) << (7 * n++);
            if (n > 5) throw new IOException("varint too long");
            if ((b & 0x80) == 0) return v;
        }
    }

    private static void string(DataOutputStream out, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        varInt(out, b.length);
        out.write(b);
    }
}
