package com.sunclient.net;

import java.io.File;
import java.util.*;

/**
 * SunNet: Sun Client accounts, status, friends and parties, shared by the launcher and the game.
 *
 * Data (Firebase Realtime Database, rules in docs/sunnet.rules.json):
 *   names/{lowercase name}  = uid                                   who owns a Sun Client username
 *   ids/{lowercase Sun ID}  = uid                                   permanent 10-character ID, never changes
 *   profiles/{uid}          = {sunName, sunId, nameChanged, mcName, cosmetics{skin, cape, pose}}   public card
 *   presence/{uid}          = {state, inGame, server, lastSeen}      heartbeat every 25 s; stale = offline
 *   users/{uid}             = {status, idleInvites, party, friends{uid}, requests{uid:{name,time}}, invites{party:{from,fromName,time}},
 *                              snoozed{uid: until}}             party invites from that player stay quiet until then
 *   parties/{id}            = {leader, members{uid: time}}          one leader; promoting someone demotes you
 */
public final class SunNet {
    public static final int PARTY_MAX = 4;
    public static final String[] STATUSES = {"online", "idle", "dnd", "offline"};
    /** A Sun Client username can change once every two weeks (the first pick and case-only changes are free). */
    public static final long NAME_COOLDOWN = 14L * 24 * 3600 * 1000;
    public static final long SNOOZE = 5 * 60 * 1000;
    /** Sun IDs: 10 characters without look-alikes (no 0/O, 1/I/L), shown in capitals, matched in any case. */
    private static final String ID_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    /** Someone you know (or yourself), with their public card and live status. */
    public static final class Person {
        public String uid = "", sunName = "", sunId = "", mcName = "", skin = "", cape = "none", pose = "stand";
        public long nameChanged;
        public String state = "offline", server = "";
        public boolean inGame;

        public String statusText() {
            if ("offline".equals(state)) return "Offline";
            String s = "dnd".equals(state) ? "Do not disturb" : "idle".equals(state) ? "Idle" : "Online";
            return inGame ? s + (server.isEmpty() ? "  ·  in game" : "  ·  playing " + server) : s + "  ·  in Sun Client";
        }
    }

    public static final class Request { public String uid, name; public long time; }

    public static final class Invite { public String party, from, fromName; public long time; }

    public static final class Party {
        public String id = "", leader = "";
        public final List<Person> members = new ArrayList<Person>();
    }

    /** How the app shows SunNet news (launcher: macOS Notification Center; game: a corner popup). */
    public interface Notifier {
        void notify(String title, String body);

        /** A new party invite (not from a snoozed player, and not while you're Do not disturb or Appear offline). */
        default void invite(Invite i) { notify("Party invite", (i.fromName.isEmpty() ? "Someone" : i.fromName) + " invited you to their party"); }
    }

    /**
     * Friends, parties, invites, status and seeing each other's cosmetics are "Coming soon": nothing talks to the
     * server and everyone counts as signed out (a saved sign-in stays on disk). -Dsun.net.on=true for development.
     */
    public static final boolean SOON = !Boolean.getBoolean("sun.net.on");

    private static SunNet instance;

    public static synchronized SunNet get(File dataDir) {
        NoLeftovers.guard();
        if (instance == null) instance = new SunNet(dataDir);
        return instance;
    }

    public static SunNet current() { return instance; }

    public final NetConfig config;
    private final Session session;
    private final Db db;
    private final List<Runnable> listeners = new ArrayList<Runnable>();
    private Db.Stream me, profiles, presence, partyStream;
    private String partyId = "";
    private final Set<String> seenInvites = new HashSet<String>();
    private boolean invitesPrimed;
    private Notifier notifier;
    private Thread heartbeat;
    private volatile boolean inGame, quietHeartbeat, autoIdle, idPending;
    private volatile String server = "";
    private volatile String lastError = "";

    private SunNet(File dataDir) {
        config = NetConfig.load(dataDir);
        session = new Session(dataDir);
        session.load();
        db = new Db(config, session);
        if (configured() && signedIn()) startStreams();
    }

    public boolean configured() { return !SOON && config.configured(); }

    public boolean signedIn() { return !SOON && session.signedIn(); }

    public String uid() { return session.uid; }

    public String email() { return session.email; }

    public String lastError() { return lastError; }

    public void setNotifier(Notifier n) { notifier = n; }

    public void addListener(Runnable r) { synchronized (listeners) { listeners.add(r); } }

    private void changed() {
        List<Runnable> copy;
        synchronized (listeners) { copy = new ArrayList<Runnable>(listeners); }
        for (Runnable r : copy) { try { r.run(); } catch (Exception ignored) {} }
    }

    // ------------------------------------------------------------------ sign in / out

    /**
     * Signs in to SunNet with the Microsoft account you play with (its OpenID ID token from the launcher's sign-in).
     * Your Minecraft name becomes findable (add people to parties by it) and is your Sun Client username if you
     * don't have one yet and it's free.
     */
    public void signInMicrosoft(String idToken, String mcName) throws Exception {
        Auth.microsoft(config, session, idToken);
        startStreams();
        linkMinecraft(mcName);
    }

    /** Records your Minecraft name on your SunNet account (mc/{name}), and takes it as your username if you have none. */
    public void linkMinecraft(String mcName) {
        if (!signedIn() || mcName == null || !mcName.matches("[A-Za-z0-9_]{1,16}")) return;
        try {
            String key = mcName.toLowerCase(Locale.ROOT);
            Object owner = db.get("mc/" + key + "/uid");
            if (owner == null || session.uid.equals(owner)) db.patch("mc/" + key, NetJson.map("uid", session.uid));
            db.patch("profiles/" + session.uid, NetJson.map("mcName", mcName));
            Object name = db.get("profiles/" + session.uid + "/sunName");
            if ((name == null || name.toString().isEmpty()) && mcName.length() >= 3) {
                try { claimName(mcName); } catch (Exception taken) { /* they pick one on the Friends page */ }
            }
        } catch (Exception e) { lastError = e.getMessage(); }
    }

    public void signInDeveloper(String email) throws Exception { Auth.developer(config, session, email); startStreams(); }

    public void signOut() {
        try { if (signedIn()) db.put("presence/" + session.uid, presenceValue("offline")); } catch (Exception ignored) {}
        stopStreams();
        session.clear();
        changed();
    }

    private synchronized void startStreams() {
        stopStreams();
        Db.Listener l = new Db.Listener() { public void changed() { onChange(); } };
        me = db.stream("users/" + session.uid, l);
        profiles = db.stream("profiles", l);
        presence = db.stream("presence", l);
        if (heartbeat == null) {
            heartbeat = new Thread(new Runnable() {
                public void run() {
                    while (true) {
                        try { if (signedIn() && !quietHeartbeat) beat(); } catch (Exception e) { lastError = e.getMessage(); }
                        try { Thread.sleep(25000); } catch (InterruptedException e) { return; }
                    }
                }
            }, "sunnet-heartbeat");
            heartbeat.setDaemon(true);
            heartbeat.start();
        }
    }

    private synchronized void stopStreams() {
        for (Db.Stream s : new Db.Stream[]{me, profiles, presence, partyStream}) if (s != null) s.close();
        me = profiles = presence = partyStream = null;
        partyId = "";
        invitesPrimed = false;
        seenInvites.clear();
    }

    private void onChange() {
        // follow the party we're in
        String p = NetJson.str(myNode().get("party"));
        if (p == null) p = "";
        synchronized (this) {
            if (!p.equals(partyId)) {
                if (partyStream != null) partyStream.close();
                partyStream = null;
                partyId = p;
                if (!p.isEmpty()) partyStream = db.stream("parties/" + p, new Db.Listener() { public void changed() { onChange(); } });
            }
        }
        checkKicked();
        checkInvites();
        ensureId();
        changed();
    }

    // ------------------------------------------------------------------ reading the mirrors

    private Map<String, Object> myNode() {
        Map<String, Object> m = me == null ? null : NetJson.obj(me.value());
        return m == null ? new HashMap<String, Object>() : m;
    }

    private Map<String, Object> node(Db.Stream s) {
        Map<String, Object> m = s == null ? null : NetJson.obj(s.value());
        return m == null ? new HashMap<String, Object>() : m;
    }

    /** True once the streams are connected. */
    public boolean live() { return me != null && me.live(); }

    public Person person(String uid) {
        Person p = new Person();
        p.uid = uid;
        Map<String, Object> pr = NetJson.obj(node(profiles).get(uid));
        if (pr != null) {
            p.sunName = s(pr.get("sunName"));
            p.sunId = s(pr.get("sunId"));
            p.nameChanged = NetJson.num(pr.get("nameChanged"));
            p.mcName = s(pr.get("mcName"));
            Map<String, Object> c = NetJson.obj(pr.get("cosmetics"));
            if (c != null) { p.skin = s(c.get("skin")); p.cape = s(c.get("cape"), "none"); p.pose = s(c.get("pose"), "stand"); }
        }
        Map<String, Object> st = NetJson.obj(node(presence).get(uid));
        if (st != null) {
            long seen = NetJson.num(st.get("lastSeen"));
            boolean fresh = seen == 0 || Math.abs(System.currentTimeMillis() - seen) < 90000;
            p.state = fresh ? s(st.get("state"), "offline") : "offline";
            p.inGame = fresh && NetJson.bool(st.get("inGame"));
            p.server = s(st.get("server"));
        }
        return p;
    }

    public Person me() { return person(session.uid); }

    /** Your chosen Sun Client username, or "" before you picked one. */
    public String sunName() { return me().sunName; }

    public String status() { return s(myNode().get("status"), "online"); }

    /** Your permanent Sun ID ("" for a moment after your first sign-in, until it's made). */
    public String sunId() { return me().sunId; }

    /** What others see: your chosen status, but Idle while you're Online and away from the game window. */
    public String shownStatus() { String st = status(); return autoIdle && "online".equals(st) ? "idle" : st; }

    /** The game reports whether its window has focus: away = shown as Idle (Online only). */
    public void setAutoIdle(boolean away) {
        if (autoIdle == away) return;
        autoIdle = away;
        if (signedIn() && !quietHeartbeat) beatNow();
    }

    public boolean autoIdle() { return autoIdle; }

    /** True when the game is running and shows you as Idle (its window isn't focused, or you chose Idle). */
    public boolean gameIdle() { Person m = me(); return m.inGame && "idle".equals(m.state); }

    /** When your username can change next (0 = now). */
    public long nextNameChange() {
        Person m = me();
        if (m.sunName.isEmpty() || m.nameChanged == 0) return 0;
        long t = m.nameChanged + NAME_COOLDOWN;
        return t > System.currentTimeMillis() ? t : 0;
    }

    /** Party invites from this player are quiet until this time (0 = not snoozed). */
    public long snoozedUntil(String uid) {
        Map<String, Object> m = NetJson.obj(myNode().get("snoozed"));
        long t = m == null ? 0 : NetJson.num(m.get(uid));
        return t > System.currentTimeMillis() ? t : 0;
    }

    public boolean idleInvites() { Object v = myNode().get("idleInvites"); return v == null || NetJson.bool(v); }

    public List<Person> friends() {
        List<Person> out = new ArrayList<Person>();
        Map<String, Object> f = NetJson.obj(myNode().get("friends"));
        if (f != null) for (String uid : f.keySet()) out.add(person(uid));
        Collections.sort(out, new Comparator<Person>() {
            public int compare(Person a, Person b) {
                int r = rank(a.state) - rank(b.state);
                return r != 0 ? r : a.sunName.compareToIgnoreCase(b.sunName);
            }
        });
        return out;
    }

    private static int rank(String state) { return "online".equals(state) ? 0 : "idle".equals(state) ? 1 : "dnd".equals(state) ? 2 : 3; }

    public List<Request> requests() {
        List<Request> out = new ArrayList<Request>();
        Map<String, Object> r = NetJson.obj(myNode().get("requests"));
        if (r != null) for (Map.Entry<String, Object> e : r.entrySet()) {
            Map<String, Object> v = NetJson.obj(e.getValue());
            Request q = new Request();
            q.uid = e.getKey();
            q.name = v == null ? "" : s(v.get("name"));
            q.time = v == null ? 0 : NetJson.num(v.get("time"));
            out.add(q);
        }
        return out;
    }

    public List<Invite> invites() {
        List<Invite> out = new ArrayList<Invite>();
        Map<String, Object> r = NetJson.obj(myNode().get("invites"));
        if (r != null) for (Map.Entry<String, Object> e : r.entrySet()) {
            Map<String, Object> v = NetJson.obj(e.getValue());
            if (v == null) continue;
            Invite i = new Invite();
            i.party = e.getKey(); i.from = s(v.get("from")); i.fromName = s(v.get("fromName")); i.time = NetJson.num(v.get("time"));
            out.add(i);
        }
        return out;
    }

    /** Your party (you alone when you're in none). */
    public Party party() {
        Party p = new Party();
        Map<String, Object> n = node(partyStream);
        Map<String, Object> m = NetJson.obj(n.get("members"));
        if (partyId.isEmpty() || m == null) { p.leader = session.uid; p.members.add(me()); return p; }
        p.id = partyId;
        p.leader = s(n.get("leader"));
        List<String> ids = new ArrayList<String>(m.keySet());
        Collections.sort(ids, new Comparator<String>() {
            final Map<String, Object> mm = NetJson.obj(node(partyStream).get("members"));
            public int compare(String a, String b) { return Long.compare(NetJson.num(mm.get(a)), NetJson.num(mm.get(b))); }
        });
        for (String uid : ids) p.members.add(person(uid));
        return p;
    }

    /** A minigame room for your party (solo when you're not in one or not signed in). Close it when you leave. */
    public GameRoom room() {
        if (!signedIn()) return new GameRoom(db, "", "me", "me");
        Party p = party();
        return new GameRoom(db, p.id, session.uid, p.leader);
    }

    /** A solo room for when SunNet isn't available at all. */
    public static GameRoom soloRoom() { return new GameRoom(null, "", "me", "me"); }

    public boolean isLeader() { Party p = party(); return p.id.isEmpty() || session.uid.equals(p.leader); }

    // ------------------------------------------------------------------ actions (blocking: call off the UI thread)

    /**
     * Claims a Sun Client username: 3-16 letters, numbers or _; unique, case-insensitive. Changing it is allowed once
     * every two weeks (the first pick and changing only upper/lower case don't count).
     */
    public void claimName(String name) throws Exception {
        if (!name.matches("[A-Za-z0-9_]{3,16}")) throw new Exception("Use 3-16 letters, numbers or _");
        String old = sunName();
        boolean change = !old.isEmpty() && !old.equalsIgnoreCase(name);
        if (change && nextNameChange() > 0)
            throw new Exception("You can change your username again on " + new java.text.SimpleDateFormat("d MMMM").format(new Date(nextNameChange())));
        String key = name.toLowerCase(Locale.ROOT);
        Object owner = db.get("names/" + key);
        if (owner != null && !session.uid.equals(owner)) throw new Exception(name + " is taken");
        if (owner == null && !db.putIfAbsent("names/" + key, session.uid)) throw new Exception(name + " was just taken");
        db.patch("profiles/" + session.uid, change ? NetJson.map("sunName", name, "nameChanged", NetJson.map(".sv", "timestamp"))
                : NetJson.map("sunName", name));
        if (change) db.delete("names/" + old.toLowerCase(Locale.ROOT));
    }

    /** Gives this account its permanent Sun ID once (first sign-in): random, checked unique, never changed. */
    private void ensureId() {
        if (idPending || profiles == null || !profiles.live() || !me().sunId.isEmpty()) return;
        idPending = true;
        new Thread(new Runnable() { public void run() {
            try {
                java.security.SecureRandom r = new java.security.SecureRandom();
                for (int tries = 0; tries < 8; tries++) {
                    StringBuilder id = new StringBuilder();
                    for (int i = 0; i < 10; i++) id.append(ID_CHARS.charAt(r.nextInt(ID_CHARS.length())));
                    if (!db.putIfAbsent("ids/" + id.toString().toLowerCase(Locale.ROOT), session.uid)) continue;
                    db.patch("profiles/" + session.uid, NetJson.map("sunId", id.toString()));
                    break;
                }
            } catch (Exception e) { lastError = e.getMessage(); }
            finally { idPending = false; }
        } }, "sunnet-id").start();
    }

    /** Your Minecraft name and lobby look, so friends see who you are in game and what you wear. */
    public void publish(String mcName, String skin, String cape, String pose) throws Exception {
        db.patch("profiles/" + session.uid, NetJson.map("mcName", mcName, "cosmetics", NetJson.map("skin", skin, "cape", cape, "pose", pose)));
    }

    // ------------------------------------------------------------------ cosmetics other Sun Client players see

    /** What a Sun Client player shows in game: the cape, the ☀ next to their name tag and its colour. */
    public static final class Look {
        public String uid = "", cape = "none";
        /** Worn cosmetics besides the cape, "slot:id,slot:id" (wings, halo, pet...). */
        public String fit = "";
        public boolean icon = true;
        public int color = 0xFFFFC44D;
        public long fetched;
    }

    private final Map<String, Look> looks = new HashMap<String, Look>();
    private final Set<String> lookPending = new HashSet<String>();
    private static final long LOOK_TTL = 10 * 60 * 1000, MISS_TTL = 5 * 60 * 1000;

    /**
     * Publishes your Minecraft name and cosmetics: the profile (friends) and mc/{name} (anyone signed in who sees you
     * in game). The first Sun Client account to use a Minecraft name keeps it.
     */
    public void publishLook(String mcName, String skin, String cape, String pose, boolean icon, int color) throws Exception {
        publishLook(mcName, skin, cape, pose, icon, color, "");
    }

    public void publishLook(String mcName, String skin, String cape, String pose, boolean icon, int color, String fit) throws Exception {
        publish(mcName, skin, cape, pose);
        if (mcName == null || !mcName.matches("[A-Za-z0-9_]{1,16}")) return;
        db.put("mc/" + mcName.toLowerCase(Locale.ROOT), NetJson.map("uid", session.uid, "cape", cape, "icon", icon,
                "color", String.format("%08X", color), "fit", fit == null ? "" : fit, "t", NetJson.map(".sv", "timestamp")));
        synchronized (looks) { looks.remove(mcName.toLowerCase(Locale.ROOT)); }
    }

    /**
     * The look of a player by Minecraft name, or null if they aren't a Sun Client player (or it isn't known yet: the
     * first call starts a lookup in the background and later calls return the answer, refreshed every 10 minutes).
     */
    public Look look(String mcName) {
        if (mcName == null || mcName.isEmpty() || !signedIn()) return null;
        final String key = mcName.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        Look l;
        synchronized (looks) {
            l = looks.get(key);
            boolean stale = l == null || now - l.fetched > (l.uid.isEmpty() ? MISS_TTL : LOOK_TTL);
            if (stale && key.matches("[a-z0-9_]{1,16}") && lookPending.size() < 8 && lookPending.add(key)) {
                Thread t = new Thread(new Runnable() { public void run() { fetchLook(key); } }, "sunnet-look");
                t.setDaemon(true);
                t.start();
            }
        }
        return l == null || l.uid.isEmpty() ? null : l;
    }

    private void fetchLook(String key) {
        Look l = new Look();
        try {
            Map<String, Object> m = NetJson.obj(db.get("mc/" + key));
            if (m != null) {
                l.uid = s(m.get("uid"));
                l.cape = s(m.get("cape"), "none");
                l.fit = s(m.get("fit"), "");
                l.icon = m.get("icon") == null || NetJson.bool(m.get("icon"));
                try { l.color = (int) Long.parseLong(s(m.get("color"), "FFFFC44D"), 16); } catch (NumberFormatException ignored) {}
            }
        } catch (Exception ignored) {}
        l.fetched = System.currentTimeMillis();
        synchronized (looks) { looks.put(key, l); lookPending.remove(key); }
    }

    public void setStatus(String status) throws Exception {
        db.patch("users/" + session.uid, NetJson.map("status", status));
        db.put("presence/" + session.uid, presenceValue(autoIdle && "online".equals(status) ? "idle" : status));
    }

    public void setIdleInvites(boolean on) throws Exception { db.patch("users/" + session.uid, NetJson.map("idleInvites", on)); }

    /** While the game runs, it keeps your presence (in game, which server); the launcher stays quiet. */
    public void setInGame(boolean inGame, String server) { this.inGame = inGame; this.server = server == null ? "" : server; }

    public void quietHeartbeat(boolean quiet) { quietHeartbeat = quiet; }

    public void beatNow() { new Thread(new Runnable() { public void run() { try { beat(); } catch (Exception ignored) {} } }).start(); }

    private void beat() throws Exception { if (signedIn()) db.put("presence/" + session.uid, presenceValue(shownStatus())); }

    private Map<String, Object> presenceValue(String state) {
        return NetJson.map("state", state, "inGame", inGame, "server", server, "lastSeen", NetJson.map(".sv", "timestamp"));
    }

    /** Finds a player by Sun Client username, Sun ID or Minecraft name (any case; a leading # is ignored). */
    public String uidOf(String who) throws Exception {
        String w = who.trim();
        if (w.startsWith("#")) w = w.substring(1).trim();
        if (w.isEmpty()) throw new Exception("Type a Sun Client username or ID");
        if (w.matches("[A-Za-z0-9]{10}")) {
            Object u = db.get("ids/" + w.toLowerCase(Locale.ROOT));
            if (u != null) return u.toString();
        }
        if (w.matches("[A-Za-z0-9_]{3,16}")) {
            Object u = db.get("names/" + w.toLowerCase(Locale.ROOT));
            if (u != null) return u.toString();
        }
        if (w.matches("[A-Za-z0-9_]{1,16}")) {          // a Minecraft name someone signed in with
            Object u = db.get("mc/" + w.toLowerCase(Locale.ROOT) + "/uid");
            if (u != null) return u.toString();
        }
        throw new Exception("No Sun Client player called " + w + " (Minecraft name, Sun Client username or Sun ID)");
    }

    /** A player's current username (their profile), or what you typed if it isn't loaded yet. */
    private String nameOf(String uid, String typed) {
        String n = person(uid).sunName;
        return n.isEmpty() ? typed.trim() : n;
    }

    /** Sends a friend request by Sun Client username or Sun ID (or accepts theirs if they already asked you). */
    public String addFriend(String who) throws Exception {
        String uid = uidOf(who);
        if (uid.equals(session.uid)) throw new Exception("That's you!");
        String name = nameOf(uid, who);
        Map<String, Object> fr = NetJson.obj(myNode().get("friends"));
        if (fr != null && fr.containsKey(uid)) return "You're already friends with " + name;
        Map<String, Object> req = NetJson.obj(myNode().get("requests"));
        if (req != null && req.containsKey(uid)) { acceptRequest(uid); return "You're now friends with " + name; }
        db.put("users/" + uid + "/requests/" + session.uid, NetJson.map("name", sunName(), "time", NetJson.map(".sv", "timestamp")));
        return "Friend request sent to " + name;
    }

    public void acceptRequest(String uid) throws Exception {
        db.put("users/" + session.uid + "/friends/" + uid, true);
        db.put("users/" + uid + "/friends/" + session.uid, true);
        db.delete("users/" + session.uid + "/requests/" + uid);
    }

    public void declineRequest(String uid) throws Exception { db.delete("users/" + session.uid + "/requests/" + uid); }

    public void removeFriend(String uid) throws Exception {
        db.delete("users/" + session.uid + "/friends/" + uid);
        db.delete("users/" + uid + "/friends/" + session.uid);
    }

    /** Invites someone to your party (making one if you're in none). */
    public void invite(String uid) throws Exception {
        if (uid.equals(session.uid)) throw new Exception("That's you!");
        Party p = party();
        for (Person m : p.members) if (m.uid.equals(uid)) throw new Exception(m.sunName + " is already in your party");
        if (p.members.size() >= PARTY_MAX) throw new Exception("Your party is full (" + PARTY_MAX + " players)");
        String id = p.id;
        if (id.isEmpty()) {
            id = db.post("parties", NetJson.map("leader", session.uid, "members", NetJson.map(session.uid, NetJson.map(".sv", "timestamp"))));
            db.patch("users/" + session.uid, NetJson.map("party", id));
        }
        db.put("users/" + uid + "/invites/" + id, NetJson.map("from", session.uid, "fromName", sunName(), "time", NetJson.map(".sv", "timestamp")));
    }

    /** Invites by Sun Client username or Sun ID; returns their current username. */
    public String inviteByName(String who) throws Exception {
        String uid = uidOf(who);
        invite(uid);
        return nameOf(uid, who);
    }

    /** Party invites from this player stay quiet for 5 minutes (their invite stays in your list). */
    public void snooze(String fromUid) throws Exception {
        db.put("users/" + session.uid + "/snoozed/" + fromUid, System.currentTimeMillis() + SNOOZE);
    }

    /** The invite to this party, if you still have it. */
    public Invite inviteFor(String party) {
        for (Invite i : invites()) if (i.party.equals(party)) return i;
        return null;
    }

    public void acceptInvite(String party) throws Exception {
        Map<String, Object> n = NetJson.obj(db.get("parties/" + party));
        db.delete("users/" + session.uid + "/invites/" + party);
        if (n == null || NetJson.obj(n.get("members")) == null) throw new Exception("That party has ended");
        if (NetJson.obj(n.get("members")).size() >= PARTY_MAX) throw new Exception("That party is full");
        if (!partyId.isEmpty() && !partyId.equals(party)) leaveParty();
        db.put("parties/" + party + "/members/" + session.uid, NetJson.map(".sv", "timestamp"));
        db.patch("users/" + session.uid, NetJson.map("party", party));
    }

    public void declineInvite(String party) throws Exception { db.delete("users/" + session.uid + "/invites/" + party); }

    public void leaveParty() throws Exception {
        Party p = party();
        if (p.id.isEmpty()) return;
        if (session.uid.equals(p.leader)) {           // hand the party to the next member
            for (Person m : p.members) if (!m.uid.equals(session.uid)) { db.patch("parties/" + p.id, NetJson.map("leader", m.uid)); break; }
        }
        db.delete("parties/" + p.id + "/members/" + session.uid);
        db.patch("users/" + session.uid, NetJson.map("party", null));
    }

    /** Makes someone the party leader; you become a member. */
    public void promote(String uid) throws Exception {
        Party p = party();
        if (!session.uid.equals(p.leader)) throw new Exception("Only the party leader can promote");
        db.patch("parties/" + p.id, NetJson.map("leader", uid));
    }

    public void kick(String uid) throws Exception {
        Party p = party();
        if (!session.uid.equals(p.leader)) throw new Exception("Only the party leader can remove people");
        db.delete("parties/" + p.id + "/members/" + uid);
    }

    // ------------------------------------------------------------------ watching

    /** Someone removed us (or the party ended): forget it. */
    private void checkKicked() {
        if (!partyId.isEmpty() && partyStream != null && partyStream.cancelled) { clearParty(); return; }
        if (partyId.isEmpty() || partyStream == null || !partyStream.live()) return;
        Map<String, Object> m = NetJson.obj(node(partyStream).get("members"));
        if (partyStream.value() != null && (m == null || !m.containsKey(session.uid))) {
            final String gone = partyId;
            new Thread(new Runnable() { public void run() {
                try { if (gone.equals(partyId)) db.patch("users/" + session.uid, NetJson.map("party", null)); } catch (Exception ignored) {}
            } }).start();
        }
    }

    private void clearParty() {
        final String gone = partyId;
        new Thread(new Runnable() { public void run() {
            try { if (gone.equals(partyId)) db.patch("users/" + session.uid, NetJson.map("party", null)); } catch (Exception ignored) {}
        } }).start();
    }

    /** New party invites become notifications, unless you're Do not disturb, offline, or idle with that turned off. */
    private void checkInvites() {
        if (me == null || !me.live()) return;
        List<Invite> list = invites();
        if (!invitesPrimed) { for (Invite i : list) seenInvites.add(i.party + i.time); invitesPrimed = true; }
        String st = status();
        boolean quiet = "dnd".equals(st) || "offline".equals(st) || "idle".equals(shownStatus()) && !idleInvites();
        for (Invite i : list) {
            if (!seenInvites.add(i.party + i.time)) continue;
            if (!quiet && snoozedUntil(i.from) == 0 && notifier != null) notifier.invite(i);
        }
    }

    private static String s(Object o) { return o == null ? "" : o.toString(); }

    private static String s(Object o, String def) { return o == null || o.toString().isEmpty() ? def : o.toString(); }
}
