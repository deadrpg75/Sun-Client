package com.sunclient.server;

import com.google.gson.*;
import java.util.*;
import java.util.concurrent.*;

/** Someone who is connected (or was a moment ago and is still in a party). Fields are guarded by Hub.lock. */
final class Player {
    final UUID id;
    String name, sunId, status, look;
    boolean idleInvites;
    final Set<Conn> conns = new CopyOnWriteArraySet<>();
    final Map<UUID, Db.Row> friends = new HashMap<>();
    /** Read by the game relay without the lock. */
    final Set<UUID> blocked = ConcurrentHashMap.newKeySet();
    final Map<UUID, Long> snoozed = new HashMap<>();
    volatile Party party;
    long offlineSince;
    final Bucket chat = new Bucket(5, 5_000), requests = new Bucket(20, 3_600_000), invites = new Bucket(10, 60_000),
            looks = new Bucket(20, 10_000), changes = new Bucket(20, 10_000), states = new Bucket(15, 1_250);

    Player(Db.Row r) { id = r.id(); update(r); }

    void update(Db.Row r) { name = r.name(); sunId = r.sunId(); status = r.status(); idleInvites = r.idleInvites(); look = r.look(); }

    Db.Row row() { return new Db.Row(id, name, sunId, status, idleInvites, look); }

    boolean online() { return !conns.isEmpty(); }

    /** What others see: "Appear offline" is kept here, on the server. */
    String shown() {
        if (!online() || "offline".equals(status)) return "offline";
        if (!"online".equals(status)) return status;
        boolean game = false, active = false;
        for (Conn c : conns) if (c.inGame) { game = true; if (!c.away) active = true; }
        return game && !active ? "idle" : "online";
    }

    JsonObject card() {
        JsonObject o = card(row(), shown());
        if (!"offline".equals(shown())) for (Conn c : conns) if (c.inGame) { o.addProperty("inGame", true); o.addProperty("server", c.playing); }
        return o;
    }

    static JsonObject card(Db.Row r, String state) {
        JsonObject o = new JsonObject();
        o.addProperty("id", Ids.hex(r.id()));
        o.addProperty("name", r.name());
        o.addProperty("sunId", r.sunId());
        o.addProperty("state", state);
        o.add("look", JsonParser.parseString(r.look()));
        return o;
    }

    void send(JsonObject o) { String s = o.toString(); for (Conn c : conns) c.send(s); }
}
