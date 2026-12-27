package com.sunclient.server;

import com.google.gson.*;
import io.netty.channel.*;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import java.util.ArrayDeque;

/** One WebSocket: a launcher or a running game. Its messages are handled one after another on a virtual thread. */
final class Conn {
    enum Stage { NEW, QUEUED, ADMITTED, SIGNED_IN, CLOSED }

    final Channel ch;
    final String address;
    final Hub hub;
    volatile Stage stage = Stage.NEW;
    volatile Player player;
    volatile boolean inGame, away;
    volatile String playing = "";
    /** For the Mojang check, used once. */
    String serverId;
    String sessionToken;

    private final Bucket messages = new Bucket(40, 4_000);
    private final ArrayDeque<JsonObject> inbox = new ArrayDeque<>();
    private boolean working;

    Conn(Channel ch, String address, Hub hub) { this.ch = ch; this.address = address; this.hub = hub; }

    /** On the network thread: never blocks. */
    void received(String text) {
        JsonObject m;
        try { m = JsonParser.parseString(text).getAsJsonObject(); }
        catch (RuntimeException e) { close("bad message"); return; }
        if ("game.state".equals(Hub.str(m, "t"))) { hub.gameState(this, m); return; }
        if (!messages.take()) { error(m, "Slow down a little."); return; }
        synchronized (inbox) {
            if (inbox.size() >= 64) { error(m, "Slow down a little."); return; }
            inbox.add(m);
            if (working) return;
            working = true;
        }
        Thread.startVirtualThread(this::work);
    }

    private void work() {
        while (true) {
            JsonObject m;
            synchronized (inbox) {
                m = inbox.poll();
                if (m == null || stage == Stage.CLOSED) { working = false; inbox.clear(); return; }
            }
            try {
                JsonObject answer = hub.handle(this, m);
                if (m.has("id")) { JsonObject o = answer == null ? new JsonObject() : answer; o.add("re", m.get("id")); o.addProperty("ok", true); send(o); }
            } catch (Refused e) {
                error(m, e.getMessage());
            } catch (RuntimeException e) {
                Hub.log("error in " + Hub.str(m, "t") + ": " + e);
                error(m, "SunNet had a problem. Try again in a moment.");
            }
        }
    }

    private void error(JsonObject m, String text) {
        JsonObject o = new JsonObject();
        if (m.has("id")) o.add("re", m.get("id")); else o.addProperty("t", "error");
        o.addProperty("ok", false);
        o.addProperty("error", text);
        send(o);
    }

    void send(JsonObject o) { send(o.toString()); }

    void send(String s) {
        if (!ch.isActive()) return;
        // someone who doesn't read fills our memory: let them reconnect
        if (ch.unsafe().outboundBuffer() != null && ch.unsafe().outboundBuffer().totalPendingWriteBytes() > 1 << 20) { ch.close(); return; }
        ch.writeAndFlush(new TextWebSocketFrame(s));
    }

    /** Positions are only worth sending now: skipped while this player's line is slow. */
    void sendIfFast(String s) { if (ch.isWritable()) ch.writeAndFlush(new TextWebSocketFrame(s)); }

    void close(String why) {
        JsonObject o = new JsonObject();
        o.addProperty("t", "bye");
        o.addProperty("why", why);
        if (ch.isActive()) ch.writeAndFlush(new TextWebSocketFrame(o.toString())).addListener(ChannelFutureListener.CLOSE);
    }
}
