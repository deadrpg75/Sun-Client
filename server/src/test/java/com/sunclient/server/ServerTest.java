package com.sunclient.server;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;

class ServerTest {
    static Kit kit;

    @BeforeAll static void start() throws Exception { kit = new Kit(c -> { c.partyGraceMs = 1500; }); }
    @AfterAll static void stop() throws Exception { kit.close(); }

    static String hex(String name) { return Ids.hex(Kit.id(name)); }

    static void friends(Kit.Client a, String an, Kit.Client b, String bn) throws Exception {
        a.ok("friend.add", "who", bn);
        b.next("request");
        b.ok("friend.accept", "player", hex(an));
        a.next("friend", o -> o.toString().contains(bn));
        b.next("friend", o -> o.toString().contains(an));
    }

    static String party(Kit.Client lead, Kit.Client... rest) throws Exception {
        String id = null;
        for (Kit.Client c : rest) {
            lead.ok("party.invite", "who", c.state.getAsJsonObject("me").get("name").getAsString());
            id = c.next("invite").get("party").getAsString();
            c.ok("party.accept", "party", id);
        }
        return id;
    }

    @Test void signsInWithMojangAndThenWithTheSession() throws Exception {
        Kit.Client a = kit.join("SignA");
        JsonObject me = a.state.getAsJsonObject("me");
        assertEquals("SignA", me.get("name").getAsString());
        assertTrue(me.get("sunId").getAsString().matches("[A-HJKMNP-Z2-9]{10}"));
        String token = a.state.get("session").getAsString();
        a.leave();
        Kit.Client b = kit.connect();
        b.send("hello");
        b.next("challenge");
        b.send("auth", "session", token);
        assertEquals(me.get("sunId"), b.next("state").getAsJsonObject("me").get("sunId"));
        b.send("signout");
        b.next("bye");
        Kit.Client c = kit.connect();
        c.send("hello");
        c.next("challenge");
        assertEquals("session expired", c.refused("auth", "session", token));
    }

    @Test void refusesWhatMojangDoesNotConfirm() throws Exception {
        Kit.Client a = kit.connect();
        a.send("hello");
        a.next("challenge");
        assertTrue(a.refused("auth", "name", "SomeoneElse").contains("confirm"));
        assertEquals("Sign in first.", a.refused("friend.add", "who", "x"));
        a.send("auth", "name", "SomeoneElse");              // the same challenge never works twice
        a.next("bye");
    }

    @Test void aRenameKeepsFriendsAndANameCanMoveToAnotherAccount() throws Exception {
        Kit.Client a = kit.join("OldName", Kit.id("ren")), b = kit.join("RenFriend");
        a.ok("friend.add", "who", "RenFriend");
        b.next("request");
        b.ok("friend.accept", "player", hex("ren"));
        String sun = a.state.getAsJsonObject("me").get("sunId").getAsString();
        a.leave();
        a = kit.join("NewName", Kit.id("ren"));
        assertEquals(sun, a.state.getAsJsonObject("me").get("sunId").getAsString());
        assertEquals(1, a.state.getAsJsonArray("friends").size());
        b.next("friend", o -> o.toString().contains("NewName"));
        kit.join("NewName", Kit.id("other"));               // Mojang gave the name to someone else
        assertEquals("other", b.ask("look.get", "names", List.of("newname")).get("ok").getAsBoolean() ? "other" : "");
        Kit.Client c = kit.join("Seeker");
        c.ok("friend.add", "who", sun.toLowerCase());       // still found by Sun ID
        a.next("request");
    }

    @Test void friendsSeeEachOther() throws Exception {
        Kit.Client a = kit.join("FrA"), b = kit.join("FrB");
        assertTrue(a.refused("friend.add", "who", "NobodyHere").contains("Nobody"));
        assertEquals("That's you.", a.refused("friend.add", "who", "fra"));
        friends(a, "FrA", b, "FrB");
        assertTrue(a.refused("friend.add", "who", "FrB").contains("already"));
        b.ok("presence", "inGame", true, "server", "mc.hypixel.net");
        assertEquals("mc.hypixel.net", a.next("friend", o -> o.toString().contains("hypixel")).getAsJsonObject("player").get("server").getAsString());
        b.ok("presence", "inGame", true, "away", true);
        a.next("friend", o -> o.toString().contains("\"idle\""));
        b.ok("status", "status", "offline");
        JsonObject hidden = a.next("friend", o -> o.toString().contains("\"offline\"")).getAsJsonObject("player");
        assertFalse(hidden.has("server"));
        assertTrue(a.refused("party.invite", "who", "FrB").contains("isn't online"));
        a.ok("friend.remove", "player", hex("FrB"));
        b.next("friend.gone");
    }

    @Test void bothAskingMakesFriends() throws Exception {
        Kit.Client a = kit.join("BothA"), b = kit.join("BothB");
        a.ok("friend.add", "who", "BothB");
        assertTrue(b.ask("friend.add", "who", "BothA").get("friends").getAsBoolean());
        a.next("friend", o -> o.toString().contains("BothB"));
    }

    @Test void blocking() throws Exception {
        Kit.Client a = kit.join("BlA"), b = kit.join("BlB"), c = kit.join("BlC");
        friends(a, "BlA", b, "BlB");
        a.ok("block", "player", hex("BlB"));
        b.next("friend.gone");
        assertTrue(b.refused("friend.add", "who", "BlA").contains("can't add"));
        assertTrue(b.refused("party.invite", "who", "BlA").contains("isn't online"));
        party(c, a, b);                                      // a third player can still put both in one party
        b.ok("party.chat", "text", "hello");
        c.next("chat");
        a.quiet("chat");
        a.ok("unblock", "player", hex("BlB"));
        b.ok("friend.add", "who", "BlA");
    }

    @Test void partiesChatAndLimits() throws Exception {
        Kit.Client a = kit.join("PaA"), b = kit.join("PaB"), c = kit.join("PaC"), d = kit.join("PaD"), e = kit.join("PaE");
        party(a, b, c, d);
        assertTrue(a.refused("party.invite", "who", "PaE").contains("full"));
        assertTrue(b.refused("party.kick", "player", hex("PaC")).contains("leader"));
        b.ok("party.chat", "text", "  hi §cred\u202E  ");
        assertEquals("hi cred", a.next("chat").get("text").getAsString());
        e.quiet("chat");
        assertTrue(a.refused("party.chat", "text", "x".repeat(257)).contains("256"));
        a.ok("party.kick", "player", hex("PaD"));
        d.next("party", o -> o.get("party").isJsonNull());
        a.ok("party.promote", "player", hex("PaB"));
        c.next("party", o -> o.toString().contains("\"leader\":\"" + hex("PaB")));
        // a dropped connection has a moment to come back, and gets the chat again
        a.leave();
        a = kit.join("PaA");
        assertEquals(1, a.state.getAsJsonArray("chat").size());
        assertFalse(a.state.get("party").isJsonNull());
        b.leave();                                           // the leader is gone for good: someone else leads
        c.next("party", o -> !o.toString().contains(hex("PaB")));
        a.ok("party.leave");
        c.next("party", o -> o.get("party").isJsonNull());   // alone: the party ends
        int refused = 0;
        Kit.Client f = kit.join("PaF");
        party(c, f);
        for (int i = 0; i < 8; i++) if (!f.ask("party.chat", "text", "spam " + i).get("ok").getAsBoolean()) refused++;
        assertTrue(refused >= 2 && refused <= 3, "refused " + refused);
    }

    @Test void invitesRespectQuietAndDecline() throws Exception {
        Kit.Client a = kit.join("InA"), b = kit.join("InB");
        b.ok("status", "status", "dnd");
        a.ok("party.invite", "who", "InB");
        JsonObject i = b.next("invite");
        assertTrue(i.get("quiet").getAsBoolean());
        b.ok("party.decline", "party", i.get("party").getAsString());
        a.next("party", o -> o.get("party").isJsonNull());
        assertTrue(b.refused("party.accept", "party", i.get("party").getAsString()).contains("gone"));
    }

    @Test void partyGames() throws Exception {
        Kit.Client a = kit.join("GaA"), b = kit.join("GaB"), out = kit.join("GaC");
        party(a, b);
        for (Kit.Client c : List.of(a, b, out)) c.ok("presence", "inGame", true);
        assertTrue(b.refused("game.start", "game", "glide", "seed", 7).contains("leader"));
        a.ok("game.start", "game", "glide", "seed", 7);
        assertEquals(7, b.next("game").getAsJsonObject("game").get("seed").getAsLong());
        a.send("game.state", "s", Map.of("x", 1.5));
        JsonObject s = b.next("game.state");
        assertEquals(hex("GaA"), s.get("from").getAsString());
        assertEquals(1.5, s.getAsJsonObject("s").get("x").getAsDouble());
        for (int i = 0; i < 200; i++) a.send("game.state", "s", Map.of("x", i));
        Thread.sleep(400);
        long n = b.in.stream().filter(o -> "game.state".equals(Hub.str(o, "t"))).count();
        assertTrue(n >= 10 && n < 60, "a flood is thinned out: " + n);
        out.quiet("game.state");
    }

    @Test void looksAreVisibleByName() throws Exception {
        Kit.Client a = kit.join("LoA"), b = kit.join("LoB");
        a.ok("look.set", "look", Map.of("cape", "eclipse", "fit", "wings:luna", "junk", "x".repeat(50)));
        JsonObject l = b.ask("look.get", "names", List.of("LoA", "bad name", "Missing")).getAsJsonObject("looks");
        assertEquals("eclipse", l.getAsJsonObject("loa").get("cape").getAsString());
        assertFalse(l.toString().contains("junk"));
        assertEquals(1, l.size());
    }

    @Test void deletingAnAccountRemovesEverything() throws Exception {
        Kit.Client a = kit.join("DeA"), b = kit.join("DeB");
        friends(a, "DeA", b, "DeB");
        String token = a.state.get("session").getAsString();
        assertTrue(a.refused("account.delete", "name", "wrong").contains("Type"));
        a.send("account.delete", "name", "DeA");
        a.next("bye");
        b.next("friend.gone");
        assertTrue(b.refused("friend.add", "who", "DeA").contains("Nobody"));
        Kit.Client c = kit.connect();
        c.send("hello");
        c.next("challenge");
        assertEquals("session expired", c.refused("auth", "session", token));
    }

    @Test void garbageDoesNotHurt() throws Exception {
        Kit.Client a = kit.join("JunkA");
        for (Object o : new Object[]{List.of(1), Map.of("a", 1), 5, ""}) assertFalse(a.ask("friend.accept", "player", o).get("ok").getAsBoolean());
        assertFalse(a.ask("nonsense").get("ok").getAsBoolean());
        a.ws.sendText("not json", true).join();
        a.next("bye");
        Kit.Client b = kit.connect();
        b.ws.sendText("x".repeat(40_000), true).join();
        assertTrue(b.gone.await(5, TimeUnit.SECONDS));
        kit.join("JunkB");
    }

    @Test void metricsStayPrivate() throws Exception {
        URI m = URI.create("http://127.0.0.1:" + kit.main.port + "/metrics");
        assertEquals(200, Kit.HTTP.send(HttpRequest.newBuilder(m).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(404, Kit.HTTP.send(HttpRequest.newBuilder(m).header("X-Forwarded-For", "1.2.3.4").build(), HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test void aFullServerQueuesAndRefusesGames() throws Exception {
        try (Kit k = new Kit(c -> { c.maxOnline = 5; c.maxPerPlayer = 1; })) {       // 4 fit, games close at 4
            Kit.Client a = k.join("QuA"), b = k.join("QuB");
            party(a, b);
            k.join("QuC");
            Kit.Client d = k.join("QuD");
            assertTrue(a.refused("game.start", "game", "prism", "seed", 1).contains("busy"));
            Kit.Client e = k.connect(), f = k.connect();
            e.send("hello");
            assertEquals(1, e.next("queue").get("place").getAsInt());
            f.send("hello");
            assertEquals(2, f.next("queue").get("place").getAsInt());
            a.ok("party.chat", "text", "still works");
            d.leave();
            e.prove("QuE", Kit.id("QuE"));
            e.next("state");
            f.next("queue", o -> o.get("place").getAsInt() == 1);
        }
    }

    @Test void aRestartKeepsFriendsAndSessions() throws Exception {
        try (Kit k = new Kit(c -> { })) {
            Kit.Client a = k.join("ReA"), b = k.join("ReB");
            friends(a, "ReA", b, "ReB");
            k.restart();
            assertTrue(a.gone.await(8, TimeUnit.SECONDS));
            Kit.Client c = k.connect();
            c.send("hello");
            c.next("challenge");
            c.send("auth", "session", a.state.get("session").getAsString());
            assertEquals(1, c.next("state").getAsJsonArray("friends").size());
        }
    }
}
