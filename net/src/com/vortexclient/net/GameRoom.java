package com.vortexclient.net;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A party minigame room at games/{partyId}: the leader starts rounds (meta = {game, seed, round}), every player
 * keeps its own state in players/{uid}. Each game simulates itself; the room only shares where everyone is, so a
 * little lag never changes your own run. States are sent from a background thread, at most ~12 a second (the newest
 * one wins). Solo (no party) the room works locally and nothing is sent.
 */
public final class GameRoom {
    private final Db db;
    private final String party, uid, leader;
    private final Db.Stream stream;
    private volatile Map<String, Object> outgoing;
    private volatile boolean open = true;
    private final Object lock = new Object();
    private Map<String, Object> localMeta = new HashMap<String, Object>();

    GameRoom(Db db, String party, String uid, String leader) {
        this.db = db;
        this.party = party;
        this.uid = uid;
        this.leader = leader;
        if (party.isEmpty()) { stream = null; return; }
        stream = db.stream("games/" + party, null);
        Thread t = new Thread(new Runnable() { public void run() { sendLoop(); } }, "sunnet-game");
        t.setDaemon(true);
        t.start();
    }

    /** True when you're in a party (the room is shared). */
    public boolean shared() { return stream != null; }

    public boolean leader() { return stream == null || uid.equals(leader); }

    public String uid() { return uid; }

    public boolean live() { return stream == null || stream.live(); }

    private Map<String, Object> tree() {
        Map<String, Object> m = stream == null ? null : NetJson.obj(stream.value());
        return m == null ? new HashMap<String, Object>() : m;
    }

    private Map<String, Object> meta() {
        if (stream == null) return localMeta;
        Map<String, Object> m = NetJson.obj(tree().get("meta"));
        return m == null ? new HashMap<String, Object>() : m;
    }

    public String game() { return NetJson.str(meta().get("game")); }

    public long seed() { return NetJson.num(meta().get("seed")); }

    /** The round number the leader started last (0 = none yet). */
    public long round() { return NetJson.num(meta().get("round")); }

    /** Leader only: starts a new round of {@code game} for everyone. */
    public void start(final String game, final long seed) {
        final long round = round() + 1;
        final Map<String, Object> m = NetJson.map("game", game, "seed", seed, "round", round, "at", System.currentTimeMillis());
        if (stream == null) { localMeta = m; return; }
        new Thread(new Runnable() { public void run() {
            try { db.put("games/" + party + "/meta", m); } catch (Exception ignored) {}
        } }, "sunnet-game-start").start();
    }

    /** Your newest state (sent in the background). Add whatever the game needs; "t" is filled in. */
    public void post(Map<String, Object> state) {
        if (stream == null) return;
        state.put("t", System.currentTimeMillis());
        synchronized (lock) { outgoing = state; lock.notifyAll(); }
    }

    /** Everyone else's latest state, by uid (yours left out). */
    public Map<String, Map<String, Object>> others() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<String, Map<String, Object>>();
        Map<String, Object> p = NetJson.obj(tree().get("players"));
        if (p == null) return out;
        for (Map.Entry<String, Object> e : p.entrySet()) {
            if (e.getKey().equals(uid)) continue;
            Map<String, Object> st = NetJson.obj(e.getValue());
            if (st != null) out.put(e.getKey(), st);
        }
        return out;
    }

    /** Leaves the room: your state is removed so the others count you out. */
    public void close() {
        open = false;
        synchronized (lock) { lock.notifyAll(); }
        if (stream == null) return;
        stream.close();
        new Thread(new Runnable() { public void run() {
            try { db.delete("games/" + party + "/players/" + uid); } catch (Exception ignored) {}
        } }, "sunnet-game-leave").start();
    }

    private void sendLoop() {
        while (open) {
            Map<String, Object> st;
            synchronized (lock) {
                while (open && outgoing == null) { try { lock.wait(1000); } catch (InterruptedException e) { return; } }
                st = outgoing;
                outgoing = null;
            }
            if (!open || st == null) return;
            try { db.put("games/" + party + "/players/" + uid, st); } catch (Exception ignored) {}
            try { Thread.sleep(80); } catch (InterruptedException e) { return; }
        }
    }

    // ------------------------------------------------------------------ helpers for games

    public static float f(Map<String, Object> m, String k) { Object o = m.get(k); return o instanceof Number ? ((Number) o).floatValue() : 0; }

    public static long l(Map<String, Object> m, String k) { return NetJson.num(m.get(k)); }

    public static boolean b(Map<String, Object> m, String k) { return NetJson.bool(m.get(k)); }

    public static String s(Map<String, Object> m, String k) { Object o = m.get(k); return o == null ? "" : o.toString(); }
}
