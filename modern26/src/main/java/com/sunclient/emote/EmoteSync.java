package com.sunclient.emote;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.util.HashMap;
import java.util.Map;

/**
 * Emotes between Sun Client players, on any server and with no server of our own. Every server already shares each
 * player's "skin layers" setting (hat, jacket, sleeves...) with everyone nearby, so an emote is sent as a short coded
 * sequence of layer settings: MARK_A, MARK_B, then 0x60 + emote (0x60 = stop), each held for two ticks, then your
 * real layers again. Sun Client players read the sequence and play the emote on you (and keep showing your real
 * layers meanwhile); other clients only see your outer skin layers flicker for about a third of a second.
 */
public final class EmoteSync {
    private EmoteSync() {}

    private static final int MARK_A = 0x2A, MARK_B = 0x55, CODE = 0x60;
    private static final Emote[] ALL = Emote.values();

    // sending
    private static int[] queue;
    private static int queuePos, holdTicks;

    // receiving: per player, the sequence seen so far
    private static final class Track {
        int last = -1, stable = 0x7F, stage;
        long stageAt;
        Emote emote;
        long startedAt;
        double x, z;
    }

    private static final Map<Integer, Track> TRACKS = new HashMap<Integer, Track>();

    private static int realMask() { return Minecraft.getInstance().options.buildPlayerInformation().modelCustomisation(); }

    private static boolean reading;

    /** The layers the server says this player wears, codes included. */
    public static int shown(AbstractClientPlayer p) {
        int m = 0;
        reading = true;
        try { for (PlayerModelPart part : PlayerModelPart.values()) if (p.isModelPartShown(part)) m |= part.getMask(); }
        finally { reading = false; }
        return m & 0x7F;
    }

    /** Tell nearby Sun Client players you started (or, with null, stopped) an emote. */
    public static void send(Emote e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        int code = CODE | (e == null ? 0 : e.ordinal() + 1);
        queue = new int[]{MARK_A, MARK_B, code, realMask()};
        queuePos = 0;
        holdTicks = 0;
    }

    /** Pet emotes use codes 17..21 (style 0..4). */
    private static final int PET_CODE = 17;

    public static void sendPet(int style) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        queue = new int[]{MARK_A, MARK_B, CODE | (PET_CODE + style), realMask()};
        queuePos = 0;
        holdTicks = 0;
    }

    private static void settings(int mask) {
        Minecraft mc = Minecraft.getInstance();
        ClientInformation i = mc.options.buildPlayerInformation();
        mc.getConnection().send(new ServerboundClientInformationPacket(new ClientInformation(i.language(), i.viewDistance(), i.chatVisibility(), i.chatColors(),
                mask, i.mainHand(), i.textFilteringEnabled(), i.allowsListing(), i.particleStatus())));
    }

    /** Client tick: send the next code step, and read everyone else's. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { TRACKS.clear(); queue = null; return; }
        if (queue != null) {
            if (holdTicks-- <= 0) {
                settings(queue[queuePos++]);
                holdTicks = 1;                 // two ticks per step, so the server's metadata update can't skip one
                if (queuePos >= queue.length) queue = null;
            }
        }
        long now = System.currentTimeMillis();
        java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
        for (AbstractClientPlayer p : mc.level.players()) {
            if (!(p instanceof RemotePlayer) || p.getId() < 0) continue;      // below 0: stand-ins of a replay
            seen.add(p.getId());
            Track t = TRACKS.get(p.getId());
            if (t == null) { t = new Track(); TRACKS.put(p.getId(), t); }
            int v = shown(p);
            if (v != t.last) {
                if (v == MARK_A) { t.stage = 1; t.stageAt = now; }
                else if (v == MARK_B && t.stage == 1 && now - t.stageAt < 900) { t.stage = 2; t.stageAt = now; }
                else if ((v & 0x60) == 0x60 && t.stage == 2 && now - t.stageAt < 900) {
                    int id = v & 0x1F;
                    if (id >= PET_CODE && id < PET_CODE + 5) {
                        com.sunclient.cosmetic.Pets.remoteEmote(p.getId(), id - PET_CODE);
                        t.stage = 3;
                        t.last = v;
                        continue;
                    }
                    t.emote = id >= 1 && id <= ALL.length ? ALL[id - 1] : null;
                    t.startedAt = now;
                    t.x = p.getX(); t.z = p.getZ();
                    t.stage = 3;
                } else {
                    if (t.stage == 3 || t.stage == 0) t.stable = v;     // back to their real layers
                    t.stage = 0;
                }
                t.last = v;
            }
            if (t.stage != 0 && t.stage != 3 && now - t.stageAt > 900) t.stage = 0;
            // their emote ends when it's over or when they walk away
            if (t.emote != null && ((now - t.startedAt) / 1000f > t.emote.length || Math.abs(p.getX() - t.x) + Math.abs(p.getZ() - t.z) > 0.15)) t.emote = null;
        }
        TRACKS.keySet().retainAll(seen);
    }

    /** The emote another player is doing right now, and for how long (seconds), or null. */
    public static Emote emoteOf(int id, float[] time) {
        Track t = TRACKS.get(id);
        if (t == null || t.emote == null) return null;
        time[0] = (System.currentTimeMillis() - t.startedAt) / 1000f;
        return t.emote;
    }

    /** While a Sun Client player sends a code, show their real layers instead of the code. Null = not masked. */
    public static Boolean wearing(AbstractClientPlayer p, PlayerModelPart part) {
        Minecraft mc = Minecraft.getInstance();
        if (reading) return null;
        if (p == mc.player) return mc.options.isModelPartEnabled(part);
        Track t = TRACKS.get(p.getId());
        if (t == null || t.stage == 0) {
            int v = shown(p);
            if (v == MARK_A || v == MARK_B || (t != null && (v & 0x60) == 0x60 && t.stage == 3)) return (t == null ? 0x7F : t.stable & part.getMask()) != 0;
            return null;
        }
        return (t.stable & part.getMask()) != 0;
    }
}
