package com.sunclient.server;

import com.google.gson.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * SunNet itself. What must last is in the database; who is online, parties, chat and games are in memory, guarded by
 * one lock that is only held for memory work, never while waiting for the database or the network.
 */
final class Hub {
    final Config cfg;
    final Db db;
    private final Mojang mojang;
    private final ReentrantLock lock = new ReentrantLock();
    private final Map<UUID, Player> players = new HashMap<>();
    private final Map<String, Party> parties = new HashMap<>();
    private final LinkedHashSet<Conn> queue = new LinkedHashSet<>();
    private final Set<Conn> admitted = new HashSet<>();
    private final Map<String, Integer> perAddress = new HashMap<>();
    /** Friendship changes of a player and loading their lists happen one after another. */
    private final ReentrantLock[] stripes = new ReentrantLock[256];
    private final ScheduledExecutorService clock = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "clock"); t.setDaemon(true); return t; });
    final AtomicLong relayed = new AtomicLong(), skipped = new AtomicLong();

    private static final Set<String> STATUSES = Set.of("online", "idle", "dnd", "offline"), GAMES = Set.of("glide", "prism");

    Hub(Config cfg, Db db) {
        this.cfg = cfg;
        this.db = db;
        mojang = new Mojang(cfg.mojang);
        for (int i = 0; i < stripes.length; i++) stripes[i] = new ReentrantLock();
        clock.scheduleWithFixedDelay(this::sweep, 1, 1, TimeUnit.SECONDS);
    }

    void stop() { clock.shutdownNow(); }

    static void log(String s) { System.out.println(java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS) + " " + s); }

    // ------------------------------------------------------------------ connections, capacity and the queue

    /** False when this address already has too many connections. */
    boolean opened(Conn c) {
        lock.lock();
        try {
            int n = perAddress.merge(c.address, 1, Integer::sum);
            if (n <= cfg.maxPerAddress) return true;
            release(c.address);
            return false;
        } finally { lock.unlock(); }
    }

    private void release(String address) { perAddress.computeIfPresent(address, (k, v) -> v <= 1 ? null : v - 1); }

    void closed(Conn c) {
        lock.lock();
        try {
            if (c.stage == Conn.Stage.CLOSED) return;
            c.stage = Conn.Stage.CLOSED;
            release(c.address);
            queue.remove(c);
            if (admitted.remove(c)) admitNext();
            Player p = c.player;
            if (p == null || !p.conns.remove(c)) return;
            if (!p.online()) {
                p.offlineSince = System.currentTimeMillis();
                if (p.party == null) players.remove(p.id, p);
            }
            tellFriends(p);
        } finally { lock.unlock(); }
    }

    private int room() { return Math.max(1, (int) (cfg.maxOnline * 0.95)); }

    private void hello(Conn c) {
        lock.lock();
        try {
            if (c.stage != Conn.Stage.NEW) throw new Refused("Already connected.");
            if (admitted.size() < room() && queue.isEmpty()) { admit(c); return; }
            if (queue.size() >= cfg.maxQueue) { c.close("full"); return; }
            c.stage = Conn.Stage.QUEUED;
            queue.add(c);
            c.send(event("queue", "place", queue.size()));
        } finally { lock.unlock(); }
    }

    private void admit(Conn c) {
        c.stage = Conn.Stage.ADMITTED;
        admitted.add(c);
        c.serverId = "sunnet" + Ids.token(17);           // 40 characters, like the ones Minecraft servers use
        c.send(event("challenge", "serverId", c.serverId));
        clock.schedule(() -> { if (c.stage == Conn.Stage.ADMITTED) c.close("sign-in took too long"); }, cfg.authMs, TimeUnit.MILLISECONDS);
    }

    private void admitNext() {
        while (admitted.size() < room() && !queue.isEmpty()) {
            Conn c = queue.iterator().next();
            queue.remove(c);
            admit(c);
        }
    }

    boolean gamesOpen() { lock.lock(); try { return admitted.size() < cfg.maxOnline * 0.8; } finally { lock.unlock(); } }

    private long tick;

    private void sweep() {
        try {
            lock.lock();
            try {
                long now = System.currentTimeMillis();
                if (++tick % 5 == 0) { int i = 0; for (Conn c : queue) c.send(event("queue", "place", ++i)); }
                for (Party y : new ArrayList<>(parties.values())) {
                    for (Map.Entry<UUID, Party.Invite> e : new ArrayList<>(y.invited.entrySet()))
                        if (now - e.getValue().at() > cfg.inviteMs) { y.invited.remove(e.getKey()); Player t = players.get(e.getKey()); if (t != null) t.send(event("invite.gone", "party", y.id)); }
                    for (Player p : y.members) if (!p.online() && now - p.offlineSince > cfg.partyGraceMs) leave(p);
                    dissolveIfAlone(y);
                }
            } finally { lock.unlock(); }
        } catch (RuntimeException e) { log("sweep: " + e); }
    }

    // ------------------------------------------------------------------ messages

    JsonObject handle(Conn c, JsonObject m) {
        String t = str(m, "t");
        if (t.equals("hello")) { hello(c); return null; }
        if (t.equals("auth")) return signIn(c, m);
        Player me = c.player;
        if (me == null || c.stage != Conn.Stage.SIGNED_IN) throw new Refused("Sign in first.");
        switch (t) {
            case "presence" -> presence(c, me, m);
            case "status" -> status(me, m);
            case "look.set" -> setLook(me, m);
            case "look.get" -> { return looks(me, m); }
            case "friend.add" -> { return addFriend(me, str(m, "who")); }
            case "friend.accept" -> accept(me, who(m));
            case "friend.decline" -> { UUID o = who(m); pair(me.id, o, () -> db.tx(k -> Db.run(k, "DELETE FROM requests WHERE sender = ? AND target = ?", o, me.id))); me.send(event("request.gone", "player", Ids.hex(o))); }
            case "friend.remove" -> unfriend(me, who(m));
            case "block" -> block(me, m);
            case "unblock" -> { UUID o = who(m); pair(me.id, o, () -> { db.tx(k -> Db.run(k, "DELETE FROM blocks WHERE player = ? AND blocked = ?", me.id, o)); me.blocked.remove(o); }); me.send(event("unblocked", "player", Ids.hex(o))); }
            case "snooze" -> locked(() -> me.snoozed.put(who(m), System.currentTimeMillis() + cfg.snoozeMs));
            case "party.invite" -> { return invite(me, str(m, "who")); }
            case "party.accept" -> acceptInvite(me, str(m, "party"));
            case "party.decline" -> locked(() -> {
                Party y = parties.get(str(m, "party"));
                if (y == null || y.invited.remove(me.id) == null) return;
                me.send(event("invite.gone", "party", y.id));
                dissolveIfAlone(y);
            });
            case "party.leave" -> locked(() -> { if (me.party != null) leave(me); });
            case "party.kick" -> locked(() -> { Player o = memberOf(me, who(m)); if (o == me) throw new Refused("You can leave the party instead."); leave(o); });
            case "party.promote" -> locked(() -> { Player o = memberOf(me, who(m)); me.party.leader = o.id; tellParty(me.party); });
            case "party.chat" -> chat(me, str(m, "text"));
            case "game.start" -> startGame(me, m);
            case "signout" -> { db.endSession(c.sessionToken); c.close("signed out"); }
            case "account.delete" -> delete(me, m);
            default -> throw new Refused("This SunNet doesn't know \"" + (t.length() > 40 ? "that" : t) + "\". Update Sun Client.");
        }
        return null;
    }

    // ------------------------------------------------------------------ signing in

    private JsonObject signIn(Conn c, JsonObject m) {
        if (c.stage != Conn.Stage.ADMITTED) throw new Refused(c.stage == Conn.Stage.SIGNED_IN ? "Already signed in." : "Wait for your turn.");
        String token = str(m, "session");
        Db.Row row;
        if (!token.isEmpty()) {
            row = db.bySession(token);
            if (row == null) throw new Refused("session expired");         // the client then proves the account to Mojang again
        } else {
            String id = c.serverId;
            c.serverId = null;
            if (id == null) { c.close("sign in again"); return null; }
            Mojang.Profile p = mojang.joined(str(m, "name"), id);
            row = db.signedIn(p.id(), p.name());
            token = db.newSession(p.id(), cfg.sessionDays);
        }
        if (db.banned(row.id())) { db.endSession(token); c.close("This account can't use SunNet."); return null; }
        c.sessionToken = token;
        ReentrantLock own = stripe(row.id());
        own.lock();
        try {
            List<Db.Row> friends = db.friends(row.id()), requests = db.requestsTo(row.id()), blocked = db.blocked(row.id());
            lock.lock();
            try {
                if (c.stage == Conn.Stage.CLOSED) return null;
                Player p = players.get(row.id());
                if (p == null) players.put(row.id(), p = new Player(row)); else p.update(row);
                if (p.conns.size() >= cfg.maxPerPlayer) p.conns.iterator().next().close("signed in somewhere else");
                p.friends.clear();
                for (Db.Row f : friends) p.friends.put(f.id(), f);
                p.blocked.clear();
                for (Db.Row b : blocked) p.blocked.add(b.id());
                c.player = p;
                c.stage = Conn.Stage.SIGNED_IN;
                p.conns.add(c);
                c.send(everything(p, requests, blocked, token));
                tellFriends(p);
            } finally { lock.unlock(); }
        } finally { own.unlock(); }
        return null;
    }

    /** What a client gets when it connects; after that, only changes. */
    private JsonObject everything(Player p, List<Db.Row> requests, List<Db.Row> blocked, String token) {
        JsonObject o = event("state", "session", token);
        JsonObject me = p.card();
        me.addProperty("status", p.status);
        me.addProperty("idleInvites", p.idleInvites);
        o.add("me", me);
        JsonArray f = new JsonArray(), r = new JsonArray(), b = new JsonArray(), i = new JsonArray(), lines = new JsonArray();
        for (Db.Row x : p.friends.values()) f.add(cardOf(x));
        for (Db.Row x : requests) r.add(Player.card(x, "offline"));
        for (Db.Row x : blocked) b.add(Player.card(x, "offline"));
        for (Party y : parties.values()) { Party.Invite v = y.invited.get(p.id); if (v != null) i.add(inviteJson(y, v, true)); }
        o.add("friends", f);
        o.add("requests", r);
        o.add("blocked", b);
        o.add("invites", i);
        o.add("party", partyJson(p.party));
        if (p.party != null) for (Party.Line l : p.party.chat) if (!p.blocked.contains(l.from())) lines.add(l.json());
        o.add("chat", lines);
        return o;
    }

    private void delete(Player me, JsonObject m) {
        if (!me.name.equalsIgnoreCase(str(m, "name"))) throw new Refused("Type your Minecraft name to delete your SunNet account.");
        List<UUID> friends = new ArrayList<>();
        ReentrantLock own = stripe(me.id);
        own.lock();
        try {
            db.tx(k -> Db.run(k, "DELETE FROM players WHERE id = ?", me.id));
            locked(() -> {
                friends.addAll(me.friends.keySet());
                me.friends.clear();
                if (me.party != null) leave(me);
                for (Party y : parties.values()) y.invited.remove(me.id);
                for (UUID f : friends) { Player o = players.get(f); if (o != null) { o.friends.remove(me.id); o.send(event("friend.gone", "player", Ids.hex(me.id))); } }
                for (Conn c : me.conns) c.close("account deleted");
            });
        } finally { own.unlock(); }
    }

    // ------------------------------------------------------------------ status and looks

    private void presence(Conn c, Player me, JsonObject m) {
        limit(me.changes);
        locked(() -> {
            c.inGame = bool(m, "inGame");
            c.away = bool(m, "away");
            c.playing = clean(str(m, "server"), 64);
            tellFriends(me);
        });
    }

    private void status(Player me, JsonObject m) {
        limit(me.changes);
        String s = str(m, "status");
        if (!STATUSES.contains(s)) throw new Refused("Unknown status.");
        boolean idle = !m.has("idleInvites") || bool(m, "idleInvites");
        db.tx(k -> Db.run(k, "UPDATE players SET status = ?, idle_invites = ? WHERE id = ?", s, idle, me.id));
        locked(() -> { me.status = s; me.idleInvites = idle; tellFriends(me); });
    }

    private void setLook(Player me, JsonObject m) {
        limit(me.changes);
        JsonObject in = m.has("look") && m.get("look").isJsonObject() ? m.getAsJsonObject("look") : new JsonObject(), o = new JsonObject();
        for (String k : new String[]{"skin", "cape", "pose"}) o.addProperty(k, clean(str(in, k), 64));
        o.addProperty("fit", clean(str(in, "fit"), 400));
        o.addProperty("color", clean(str(in, "color"), 8));
        o.addProperty("icon", !in.has("icon") || bool(in, "icon"));
        String s = o.toString();
        if (s.equals(me.look)) return;
        db.tx(k -> Db.run(k, "UPDATE players SET look = ? WHERE id = ?", s, me.id));
        locked(() -> { me.look = s; tellFriends(me); });
    }

    /** The looks of players you see in game, by Minecraft name. Says nothing about who is online. */
    private JsonObject looks(Player me, JsonObject m) {
        limit(me.looks);
        Set<String> names = new HashSet<>();
        if (m.has("names") && m.get("names").isJsonArray()) for (JsonElement e : m.getAsJsonArray("names")) {
            String n = e.isJsonPrimitive() ? e.getAsString() : "";
            if (n.matches("[A-Za-z0-9_]{1,16}") && names.size() < 100) names.add(n.toLowerCase(Locale.ROOT));
        }
        JsonObject out = new JsonObject(), l = new JsonObject();
        if (!names.isEmpty()) for (Db.Row r : db.byNames(names)) l.add(r.name().toLowerCase(Locale.ROOT), JsonParser.parseString(r.look()));
        out.add("looks", l);
        return out;
    }

    // ------------------------------------------------------------------ friends and blocks

    private Db.Row someone(String who) {
        Db.Row r = db.find(who);
        if (r == null) throw new Refused("Nobody on SunNet is called " + clean(who, 20) + ".");
        return r;
    }

    private JsonObject addFriend(Player me, String who) {
        if (!me.requests.take()) throw new Refused("That's a lot of friend requests. Try again later.");
        Db.Row o = someone(who);
        if (o.id().equals(me.id)) throw new Refused("That's you.");
        boolean[] accepted = {false};
        pair(me.id, o.id(), () -> {
            db.tx(k -> {
                if (Db.exists(k, "SELECT 1 FROM friends WHERE a = ? AND b = ?", me.id, o.id())) throw new Refused("You're already friends with " + o.name() + ".");
                if (Db.blockedEither(k, me.id, o.id())) throw new Refused("You can't add " + o.name() + ".");
                if (Db.exists(k, "SELECT 1 FROM requests WHERE sender = ? AND target = ?", o.id(), me.id)) { befriend(k, me, o); accepted[0] = true; return 0; }
                if (Db.count(k, "SELECT count(*) FROM requests WHERE target = ?", o.id()) >= 200) throw new Refused(o.name() + " has too many open requests.");
                return Db.run(k, "INSERT INTO requests (sender, target) VALUES (?, ?) ON CONFLICT DO NOTHING", me.id, o.id());
            });
            locked(() -> {
                if (accepted[0]) { nowFriends(me, o); return; }
                Player t = players.get(o.id());
                if (t != null) t.send(event("request", "player", Player.card(me.row(), "offline")));
            });
        });
        JsonObject r = new JsonObject();
        r.addProperty("name", o.name());
        r.addProperty("friends", accepted[0]);
        return r;
    }

    private void accept(Player me, UUID from) {
        pair(me.id, from, () -> {
            Db.Row o = db.tx(k -> {
                Db.Row r = Db.player(k, from);
                if (r == null || !Db.exists(k, "SELECT 1 FROM requests WHERE sender = ? AND target = ?", from, me.id)) throw new Refused("That request is gone.");
                befriend(k, me, r);
                return r;
            });
            locked(() -> nowFriends(me, o));
        });
    }

    private void befriend(java.sql.Connection k, Player me, Db.Row o) throws java.sql.SQLException {
        if (Db.count(k, "SELECT count(*) FROM friends WHERE a = ?", me.id) >= cfg.maxFriends) throw new Refused("Your friends list is full (" + cfg.maxFriends + ").");
        if (Db.count(k, "SELECT count(*) FROM friends WHERE a = ?", o.id()) >= cfg.maxFriends) throw new Refused(o.name() + "'s friends list is full.");
        Db.run(k, "DELETE FROM requests WHERE (sender = ? AND target = ?) OR (sender = ? AND target = ?)", me.id, o.id(), o.id(), me.id);
        Db.run(k, "INSERT INTO friends (a, b) VALUES (?, ?), (?, ?) ON CONFLICT DO NOTHING", me.id, o.id(), o.id(), me.id);
    }

    private void nowFriends(Player me, Db.Row o) {
        me.friends.put(o.id(), o);
        me.send(event("request.gone", "player", Ids.hex(o.id())));
        me.send(event("friend", "player", cardOf(o)));
        Player t = players.get(o.id());
        if (t == null) return;
        t.friends.put(me.id, me.row());
        t.send(event("request.gone", "player", Ids.hex(me.id)));
        t.send(event("friend", "player", me.card()));
    }

    private void unfriend(Player me, UUID other) {
        pair(me.id, other, () -> {
            db.tx(k -> Db.run(k, "DELETE FROM friends WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", me.id, other, other, me.id));
            locked(() -> noLongerFriends(me, other));
        });
    }

    private void noLongerFriends(Player me, UUID other) {
        if (me.friends.remove(other) != null) me.send(event("friend.gone", "player", Ids.hex(other)));
        Player t = players.get(other);
        if (t != null && t.friends.remove(me.id) != null) t.send(event("friend.gone", "player", Ids.hex(me.id)));
    }

    /** By ID, or by name for someone you only met in a party. */
    private void block(Player me, JsonObject m) {
        limit(me.changes);
        UUID other = m.has("player") ? who(m) : someone(str(m, "who")).id();
        if (other.equals(me.id)) throw new Refused("That's you.");
        pair(me.id, other, () -> {
            Db.Row o = db.tx(k -> {
                Db.Row r = Db.player(k, other);
                if (r == null) throw new Refused("That player is gone.");
                if (Db.count(k, "SELECT count(*) FROM blocks WHERE player = ?", me.id) >= 500) throw new Refused("Your block list is full.");
                Db.run(k, "INSERT INTO blocks VALUES (?, ?) ON CONFLICT DO NOTHING", me.id, other);
                Db.run(k, "DELETE FROM friends WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", me.id, other, other, me.id);
                Db.run(k, "DELETE FROM requests WHERE (sender = ? AND target = ?) OR (sender = ? AND target = ?)", me.id, other, other, me.id);
                return r;
            });
            locked(() -> {
                me.blocked.add(other);
                noLongerFriends(me, other);
                me.send(event("request.gone", "player", Ids.hex(other)));
                me.send(event("blocked", "player", Player.card(o, "offline")));
                Player t = players.get(other);
                if (t != null) t.send(event("request.gone", "player", Ids.hex(me.id)));
                for (Party y : new ArrayList<>(parties.values())) {        // their open invites to you, and yours to them
                    dropInvite(y, me.id, other);
                    dropInvite(y, other, me.id);
                }
            });
        });
    }

    private void dropInvite(Party y, UUID to, UUID from) {
        Party.Invite v = y.invited.get(to);
        if (v == null || !v.from().equals(from)) return;
        y.invited.remove(to);
        Player t = players.get(to);
        if (t != null) t.send(event("invite.gone", "party", y.id));
        dissolveIfAlone(y);
    }

    // ------------------------------------------------------------------ parties

    private JsonObject invite(Player me, String who) {
        if (!me.invites.take()) throw new Refused("That's a lot of invites. Wait a moment.");
        Db.Row o = someone(who);
        if (o.id().equals(me.id)) throw new Refused("That's you.");
        boolean blocked = db.tx(k -> Db.blockedEither(k, me.id, o.id()));
        locked(() -> {
            Player t = players.get(o.id());
            if (blocked || t == null || "offline".equals(t.shown())) throw new Refused(o.name() + " isn't online.");
            Party y = me.party;
            if (y != null && y == t.party) throw new Refused(o.name() + " is already in your party.");
            if (y != null && y.members.size() >= cfg.partySize) throw new Refused("Your party is full (" + cfg.partySize + ").");
            if (y == null) { y = new Party(me); parties.put(y.id, y); tellParty(y); }
            if (y.invited.size() >= 20 && !y.invited.containsKey(t.id)) throw new Refused("Too many open invites.");
            Party.Invite v = new Party.Invite(me.id, me.name, System.currentTimeMillis());
            y.invited.put(t.id, v);
            boolean quiet = "dnd".equals(t.status) || "idle".equals(t.shown()) && !t.idleInvites || t.snoozed.getOrDefault(me.id, 0L) > System.currentTimeMillis();
            t.send(inviteJson(y, v, quiet));
        });
        JsonObject r = new JsonObject();
        r.addProperty("name", o.name());
        return r;
    }

    private static JsonObject inviteJson(Party y, Party.Invite v, boolean quiet) {
        JsonObject o = event("invite", "party", y.id);
        o.addProperty("from", Ids.hex(v.from()));
        o.addProperty("name", v.fromName());
        o.addProperty("at", v.at());
        o.addProperty("quiet", quiet);
        return o;
    }

    private void acceptInvite(Player me, String party) {
        locked(() -> {
            Party y = parties.get(party);
            if (y == null || !y.invited.containsKey(me.id)) throw new Refused("That invite is gone.");
            if (y.members.size() >= cfg.partySize) throw new Refused("That party is full.");
            y.invited.remove(me.id);
            me.send(event("invite.gone", "party", y.id));
            if (me.party != null) leave(me);
            y.members.add(me);
            me.party = y;
            tellParty(y);
        });
    }

    private Player memberOf(Player me, UUID other) {
        Party y = me.party;
        if (y == null) throw new Refused("You're not in a party.");
        if (!me.id.equals(y.leader)) throw new Refused("Only the party leader can do that.");
        for (Player p : y.members) if (p.id.equals(other)) return p;
        throw new Refused("They're not in your party.");
    }

    private void leave(Player p) {
        Party y = p.party;
        y.members.remove(p);
        p.party = null;
        JsonObject none = event("party", "party", JsonNull.INSTANCE);
        p.send(none);
        if (!p.online()) players.remove(p.id, p);
        if (y.members.isEmpty()) { end(y); return; }
        if (p.id.equals(y.leader)) {
            y.leader = y.members.iterator().next().id;
            for (Player m : y.members) if (m.online()) { y.leader = m.id; break; }
        }
        tellParty(y);
        dissolveIfAlone(y);
    }

    private void dissolveIfAlone(Party y) {
        if (y.members.size() != 1 || !y.invited.isEmpty() || !parties.containsKey(y.id)) return;
        Player last = y.members.iterator().next();
        y.members.clear();
        last.party = null;
        last.send(event("party", "party", JsonNull.INSTANCE));
        if (!last.online()) players.remove(last.id, last);
        end(y);
    }

    private void end(Party y) {
        parties.remove(y.id);
        for (UUID t : y.invited.keySet()) { Player p = players.get(t); if (p != null) p.send(event("invite.gone", "party", y.id)); }
        y.invited.clear();
        y.chat.clear();
        y.game = null;
    }

    private JsonElement partyJson(Party y) {
        if (y == null) return JsonNull.INSTANCE;
        JsonObject o = new JsonObject();
        o.addProperty("id", y.id);
        o.addProperty("leader", Ids.hex(y.leader));
        JsonArray a = new JsonArray();
        // in a party you see each other as online, whatever your status says to others
        for (Player p : y.members) { JsonObject c = p.card(); c.addProperty("state", !p.online() ? "offline" : "offline".equals(p.status) ? "online" : p.shown()); a.add(c); }
        o.add("members", a);
        if (y.game != null) o.add("game", y.game);
        return o;
    }

    private void tellParty(Party y) {
        JsonObject o = event("party", "party", partyJson(y));
        for (Player p : y.members) p.send(o);
    }

    private void chat(Player me, String text) {
        String s = clean(text, cfg.chatLength + 1);
        if (s.isEmpty()) return;
        if (s.length() > cfg.chatLength) throw new Refused("Messages can have up to " + cfg.chatLength + " characters.");
        if (!me.chat.take()) throw new Refused("You're typing too fast.");
        locked(() -> {
            Party y = me.party;
            if (y == null) throw new Refused("You're not in a party.");
            JsonObject o = event("chat", "from", Ids.hex(me.id));
            o.addProperty("name", me.name);
            o.addProperty("text", s);
            o.addProperty("at", System.currentTimeMillis());
            y.chat.add(new Party.Line(me.id, o));
            if (y.chat.size() > cfg.chatHistory) y.chat.poll();
            for (Player p : y.members) if (!p.blocked.contains(me.id)) p.send(o);
        });
    }

    // ------------------------------------------------------------------ party games

    private void startGame(Player me, JsonObject m) {
        String game = str(m, "game");
        if (!GAMES.contains(game)) throw new Refused("Unknown game.");
        long seed;
        try { seed = m.get("seed").getAsLong(); } catch (RuntimeException e) { throw new Refused("The game has no seed."); }
        limit(me.changes);
        // a round that's already going may go on; only new games wait
        boolean open = gamesOpen();
        locked(() -> {
            Party y = me.party;
            if (y == null) throw new Refused("You're not in a party.");
            if (!me.id.equals(y.leader)) throw new Refused("Only the party leader can start a game.");
            if (!open && y.game == null) throw new Refused("SunNet is busy, try again soon.");
            JsonObject g = new JsonObject();
            g.addProperty("game", game);
            g.addProperty("seed", seed);
            g.addProperty("round", ++y.rounds);
            g.addProperty("at", System.currentTimeMillis());
            y.game = g;
            JsonObject o = event("game", "game", g);
            for (Player p : y.members) p.send(o);
        });
    }

    /** Positions, about 12 a second each: passed on without the lock, the database or a copy kept. */
    void gameState(Conn c, JsonObject m) {
        Player me = c.player;
        if (me == null || c.stage != Conn.Stage.SIGNED_IN) return;
        Party y = me.party;
        if (y == null || y.game == null || !m.has("s") || !me.states.take()) { skipped.incrementAndGet(); return; }
        String s = m.get("s").toString();
        if (s.length() > 1024) { skipped.incrementAndGet(); return; }
        String out = "{\"t\":\"game.state\",\"from\":\"" + Ids.hex(me.id) + "\",\"s\":" + s + "}";
        for (Player p : y.members) if (p != me) for (Conn k : p.conns) if (k.inGame) { k.sendIfFast(out); relayed.incrementAndGet(); }
    }

    // ------------------------------------------------------------------ helpers

    /** Your card changed: friends and your party hear about it. */
    private void tellFriends(Player p) {
        JsonObject o = event("friend", "player", p.card());
        for (UUID f : p.friends.keySet()) { Player t = players.get(f); if (t != null) { t.friends.put(p.id, p.row()); t.send(o); } }
        JsonObject me = p.card();
        me.addProperty("status", p.status);
        me.addProperty("idleInvites", p.idleInvites);
        p.send(event("me", "player", me));
        if (p.party != null) tellParty(p.party);
    }

    private JsonObject cardOf(Db.Row r) { Player p = players.get(r.id()); return p != null ? p.card() : Player.card(r, "offline"); }

    private ReentrantLock stripe(UUID id) { return stripes[Math.floorMod(id.hashCode(), stripes.length)]; }

    private void pair(UUID a, UUID b, Runnable r) {
        ReentrantLock x = stripe(a), y = stripe(b);
        if (Math.floorMod(a.hashCode(), stripes.length) > Math.floorMod(b.hashCode(), stripes.length)) { ReentrantLock t = x; x = y; y = t; }
        x.lock();
        try { y.lock(); try { r.run(); } finally { y.unlock(); } } finally { x.unlock(); }
    }

    private void locked(Runnable r) { lock.lock(); try { r.run(); } finally { lock.unlock(); } }

    private static void limit(Bucket b) { if (!b.take()) throw new Refused("Slow down a little."); }

    private static UUID who(JsonObject m) { return Ids.uuid(str(m, "player")); }

    static String str(JsonObject m, String k) { JsonElement e = m.get(k); return e != null && e.isJsonPrimitive() ? e.getAsString() : ""; }

    private static boolean bool(JsonObject m, String k) { JsonElement e = m.get(k); return e != null && e.isJsonPrimitive() && e.getAsBoolean(); }

    /** No control characters, invisible direction marks or Minecraft colour codes. */
    static String clean(String s, int max) {
        String c = s.replaceAll("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}§]", "").trim();
        return c.length() <= max ? c : c.substring(0, max);
    }

    static JsonObject event(String t, String k, Object v) {
        JsonObject o = new JsonObject();
        o.addProperty("t", t);
        if (v instanceof JsonElement e) o.add(k, e); else if (v instanceof Number n) o.addProperty(k, n); else o.addProperty(k, String.valueOf(v));
        return o;
    }

    JsonObject metrics() {
        lock.lock();
        try {
            JsonObject o = new JsonObject();
            Runtime r = Runtime.getRuntime();
            o.addProperty("connections", admitted.size());
            o.addProperty("max", cfg.maxOnline);
            o.addProperty("queue", queue.size());
            o.addProperty("players", players.size());
            o.addProperty("parties", parties.size());
            o.addProperty("relayed", relayed.get());
            o.addProperty("skipped", skipped.get());
            o.addProperty("heapMb", (r.totalMemory() - r.freeMemory()) >> 20);
            o.addProperty("heapMaxMb", r.maxMemory() >> 20);
            return o;
        } finally { lock.unlock(); }
    }
}
