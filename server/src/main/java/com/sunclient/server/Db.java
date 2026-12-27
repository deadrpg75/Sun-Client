package com.sunclient.server;

import com.zaxxer.hikari.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

/** Everything that is kept: players, sessions, friends, requests, blocks. Chat, parties and games never get here. */
final class Db implements AutoCloseable {
    record Row(UUID id, String name, String sunId, String status, boolean idleInvites, String look) {}

    private final HikariDataSource pool;

    Db(Config c) throws Exception {
        HikariConfig h = new HikariConfig();
        h.setJdbcUrl(c.dbUrl);
        h.setUsername(c.dbUser);
        h.setPassword(c.dbPassword);
        h.setMaximumPoolSize(c.dbPool);
        h.setConnectionTimeout(5000);
        pool = new HikariDataSource(h);
        try (var in = Db.class.getResourceAsStream("/schema.sql"); Connection k = pool.getConnection(); Statement s = k.createStatement()) {
            s.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Override public void close() { pool.close(); }

    interface Work<T> { T run(Connection c) throws SQLException; }

    /** One transaction. */
    <T> T tx(Work<T> w) {
        try (Connection c = pool.getConnection()) {
            c.setAutoCommit(false);
            try {
                T r = w.run(c);
                c.commit();
                return r;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    static int run(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) { set(p, args); return p.executeUpdate(); }
    }

    private static void set(PreparedStatement p, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
    }

    private static final String COLS = " p.id, p.name, p.sun_id, p.status, p.idle_invites, p.look ";

    private static List<Row> rows(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            set(p, args);
            List<Row> out = new ArrayList<>();
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) out.add(new Row(r.getObject(1, UUID.class), r.getString(2), r.getString(3), r.getString(4), r.getBoolean(5), r.getString(6)));
            }
            return out;
        }
    }

    private static Row one(List<Row> l) { return l.isEmpty() ? null : l.get(0); }

    static boolean exists(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) { set(p, args); try (ResultSet r = p.executeQuery()) { return r.next(); } }
    }

    static int count(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) { set(p, args); try (ResultSet r = p.executeQuery()) { r.next(); return r.getInt(1); } }
    }

    // ------------------------------------------------------------------ signing in

    /** Creates or updates the player Mojang confirmed. A name that belonged to another account moves over. */
    Row signedIn(UUID id, String name) {
        return tx(c -> {
            String lower = name.toLowerCase(Locale.ROOT);
            for (int i = 0; i < 20; i++) {           // again if a second sign-in got in between, or the Sun ID was taken
                run(c, "UPDATE players SET name_lower = NULL WHERE name_lower = ? AND id <> ?", lower, id);
                if (run(c, "UPDATE players SET name = ?, name_lower = ?, last_seen = now() WHERE id = ?", name, lower, id) == 1
                        || run(c, "INSERT INTO players (id, name, name_lower, sun_id) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING", id, name, lower, Ids.sunId()) == 1) break;
            }
            return player(c, id);
        });
    }

    String newSession(UUID id, long days) {
        String token = Ids.token(32);
        tx(c -> {
            run(c, "DELETE FROM sessions WHERE expires < now()");
            // the newest 10 stay: a few computers, with a launcher and a game each
            run(c, "DELETE FROM sessions WHERE player = ? AND hash NOT IN (SELECT hash FROM sessions WHERE player = ? ORDER BY expires DESC LIMIT 9)", id, id);
            return run(c, "INSERT INTO sessions VALUES (?, ?, now() + make_interval(days => ?))", Ids.sha256(token), id, (int) days);
        });
        return token;
    }

    /** The player of a session, or null when it's unknown or expired. */
    Row bySession(String token) {
        return tx(c -> {
            Row r = one(rows(c, "SELECT" + COLS + "FROM players p JOIN sessions s ON s.player = p.id WHERE s.hash = ? AND s.expires > now()", Ids.sha256(token)));
            if (r != null) run(c, "UPDATE players SET last_seen = now() WHERE id = ?", r.id);
            return r;
        });
    }

    void endSession(String token) { tx(c -> run(c, "DELETE FROM sessions WHERE hash = ?", Ids.sha256(token))); }

    boolean banned(UUID id) { return tx(c -> exists(c, "SELECT 1 FROM players WHERE id = ? AND banned_until > now()", id)); }

    // ------------------------------------------------------------------ players

    static Row player(Connection c, UUID id) throws SQLException { return one(rows(c, "SELECT" + COLS + "FROM players p WHERE p.id = ?", id)); }

    /** By Minecraft name or Sun ID, in any case (a leading # is fine). Null when there's nobody. */
    Row find(String who) {
        String w = who == null ? "" : who.trim().replaceFirst("^#", "");
        if (!w.matches("[A-Za-z0-9_]{1,16}")) return null;
        return tx(c -> {
            Row r = one(rows(c, "SELECT" + COLS + "FROM players p WHERE p.name_lower = ?", w.toLowerCase(Locale.ROOT)));
            return r != null ? r : one(rows(c, "SELECT" + COLS + "FROM players p WHERE p.sun_id = ?", w.toUpperCase(Locale.ROOT)));
        });
    }

    List<Row> byNames(Collection<String> lower) {
        return tx(c -> rows(c, "SELECT" + COLS + "FROM players p WHERE p.name_lower = ANY (?)", (Object) c.createArrayOf("text", lower.toArray())));
    }

    List<Row> friends(UUID id) { return tx(c -> rows(c, "SELECT" + COLS + "FROM players p JOIN friends f ON f.b = p.id WHERE f.a = ?", id)); }

    List<Row> requestsTo(UUID id) { return tx(c -> rows(c, "SELECT" + COLS + "FROM players p JOIN requests r ON r.sender = p.id WHERE r.target = ? ORDER BY r.sent DESC LIMIT 200", id)); }

    List<Row> blocked(UUID id) { return tx(c -> rows(c, "SELECT" + COLS + "FROM players p JOIN blocks b ON b.blocked = p.id WHERE b.player = ?", id)); }

    static boolean blockedEither(Connection c, UUID a, UUID b) throws SQLException {
        return exists(c, "SELECT 1 FROM blocks WHERE (player = ? AND blocked = ?) OR (player = ? AND blocked = ?)", a, b, b, a);
    }
}
