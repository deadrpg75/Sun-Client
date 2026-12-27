package com.sunclient.server;

import com.google.gson.JsonObject;
import java.util.*;
import java.util.concurrent.*;

/** A party lives in memory only: its chat and game are gone when it ends. */
final class Party {
    record Line(UUID from, JsonObject json) {}
    record Invite(UUID from, String fromName, long at) {}

    final String id = Ids.token(8);
    UUID leader;
    /** Copy-on-write: the game relay reads it without the lock. */
    final Set<Player> members = new CopyOnWriteArraySet<>();
    final Map<UUID, Invite> invited = new HashMap<>();
    final ArrayDeque<Line> chat = new ArrayDeque<>();
    volatile JsonObject game;
    long rounds;

    Party(Player p) { leader = p.id; members.add(p); p.party = this; }
}
