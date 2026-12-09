package com.vortexclient.emote;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.network.play.client.C15PacketClientSettings;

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

    private static int realMask() {
        int m = 0;
        for (EnumPlayerModelParts p : Minecraft.getMinecraft().gameSettings.getModelParts()) m |= p.getPartMask();
        return m;
    }

    /** Tell nearby Sun Client players you started (or, with null, stopped) an emote. */
    public static void send(Emote e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.getNetHandler() == null) return;
        int code = CODE | (e == null ? 0 : e.ordinal() + 1);
        queue = new int[]{MARK_A, MARK_B, code, realMask()};
        queuePos = 0;
        holdTicks = 0;
    }

    /** Pet emotes use codes 17..21 (style 0..4). */
    private static final int PET_CODE = 17;

    public static void sendPet(int style) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.getNetHandler() == null) return;
        queue = new int[]{MARK_A, MARK_B, CODE | (PET_CODE + style), realMask()};
        queuePos = 0;
        holdTicks = 0;
    }

    private static void settings(int mask) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.thePlayer.sendQueue.addToSendQueue(new C15PacketClientSettings(mc.gameSettings.language, mc.gameSettings.renderDistanceChunks,
                mc.gameSettings.chatVisibility, mc.gameSettings.chatColours, mask));
    }

    /** Client tick: send the next code step, and read everyone else's. */
    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) { TRACKS.clear(); queue = null; return; }
        if (queue != null) {
            if (holdTicks-- <= 0) {
                settings(queue[queuePos++]);
                holdTicks = 1;                 // two ticks per step, so the server's metadata update can't skip one
                if (queuePos >= queue.length) queue = null;
            }
        }
        long now = System.currentTimeMillis();
        java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
        for (Object o : mc.theWorld.playerEntities) {
            if (!(o instanceof EntityOtherPlayerMP)) continue;
            EntityOtherPlayerMP p = (EntityOtherPlayerMP) o;
            seen.add(p.getEntityId());
            Track t = TRACKS.get(p.getEntityId());
            if (t == null) { t = new Track(); TRACKS.put(p.getEntityId(), t); }
            int v = p.getDataWatcher().getWatchableObjectByte(10) & 0x7F;
            if (v != t.last) {
                if (v == MARK_A) { t.stage = 1; t.stageAt = now; }
                else if (v == MARK_B && t.stage == 1 && now - t.stageAt < 900) { t.stage = 2; t.stageAt = now; }
                else if ((v & 0x60) == 0x60 && t.stage == 2 && now - t.stageAt < 900) {
                    int id = v & 0x1F;
                    if (id >= PET_CODE && id < PET_CODE + 5) {
                        com.vortexclient.cosmetic.Pets.remoteEmote(p.getEntityId(), id - PET_CODE);
                        t.stage = 3;
                        t.last = v;
                        continue;
                    }
                    t.emote = id >= 1 && id <= ALL.length ? ALL[id - 1] : null;
                    t.startedAt = now;
                    t.x = p.posX; t.z = p.posZ;
                    t.stage = 3;
                } else {
                    if (t.stage == 3 || t.stage == 0) t.stable = v;     // back to their real layers
                    t.stage = 0;
                }
                t.last = v;
            }
            if (t.stage != 0 && t.stage != 3 && now - t.stageAt > 900) t.stage = 0;
            // their emote ends when it's over or when they walk away
            if (t.emote != null && ((now - t.startedAt) / 1000f > t.emote.length || Math.abs(p.posX - t.x) + Math.abs(p.posZ - t.z) > 0.15)) t.emote = null;
        }
        TRACKS.keySet().retainAll(seen);
    }

    /** The emote another player is doing right now, and for how long (seconds), or null. */
    public static Emote emoteOf(Entity e, float[] time) {
        Track t = TRACKS.get(e.getEntityId());
        if (t == null || t.emote == null) return null;
        time[0] = (System.currentTimeMillis() - t.startedAt) / 1000f;
        return t.emote;
    }

    /** While a Sun Client player sends a code, show their real layers instead of the code. Null = not masked. */
    public static Boolean wearing(AbstractClientPlayer p, EnumPlayerModelParts part) {
        Minecraft mc = Minecraft.getMinecraft();
        if (p == mc.thePlayer) return mc.gameSettings.getModelParts().contains(part);
        Track t = TRACKS.get(p.getEntityId());
        if (t == null || t.stage == 0) {
            int v = p.getDataWatcher().getWatchableObjectByte(10) & 0x7F;
            if (v == MARK_A || v == MARK_B || (t != null && (v & 0x60) == 0x60 && t.stage == 3)) return (t == null ? 0x7F : t.stable & part.getPartMask()) != 0;
            return null;
        }
        return (t.stable & part.getPartMask()) != 0;
    }
}
