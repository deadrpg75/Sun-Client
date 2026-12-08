package com.sunclient.coach.match;

import com.sunclient.SunClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Records PvP matches for Sol AI. It only watches what the game already shows you: your swings, hits (the server's
 * damage events say who hit whom), your sprint and attack cooldown, how you move, totem pops, deaths and healing.
 * Nothing is shown while you play; when the match ends the log goes to {@link Analyzer}.
 *
 * A match starts with the first hit between you and another player, and ends when the server announces the
 * winner, when you leave the world, or after 30 seconds without fighting.
 */
public final class Recorder {
    public interface Listener { void finished(Match match); }

    private static final int QUIET_END = 600, MIN_HITS = 4;
    /** Tests in singleplayer: count hostile mobs as opponents. */
    private static final boolean MOBS = Boolean.getBoolean("sunclient.coach.mobs");

    private final Minecraft mc = Minecraft.getInstance();
    private final Listener listener;

    private Match match;
    private Level world;
    private int now, base, t, lastCombat, endIn = -1;
    private float yawAtTick;
    private int prevGap = -1, prevPot = -1;
    private boolean prevGround = true, prevBlocking, deadShown;
    private double lastGroundY, prevX, prevY, prevZ;
    /** Your last attack on each entity, to fill in the hit when the server confirms it. */
    private final Map<Integer, Match.Event> attackOn = new HashMap<>();

    public Recorder(Listener listener) { this.listener = listener; }

    public boolean recording() { return match != null; }

    // ------------------------------------------------------------------ hooks

    /** You attacked something (before the hit is sent). */
    public void onAttack(Entity target) {
        LocalPlayer me = mc.player;
        if (me == null || !opponent(target)) return;
        if (match == null) start();
        LivingEntity e = (LivingEntity) target;
        Match.Event a = new Match.Event("attack", t);
        a.who = name(e);
        a.sprint = me.isSprinting();
        a.charge = me.getAttackStrengthScale(0.5f);
        a.flick = Math.abs(Mth.wrapDegrees(me.getYRot() - yawAtTick));
        a.dist = me.distanceTo(e);
        a.dy = e.getY() - me.getY();
        a.item = item(e);
        match.add(a);
        attackOn.put(e.getId(), a);
        lastCombat = t;
    }

    /** A left click while playing. */
    public void onClick() {
        if (match == null || mc.gui.screen() != null || nearest(6) == null) return;
        match.add(new Match.Event("swing", t));
    }

    /** The server's damage event: {@code target} was hurt by {@code cause} (directly, or with {@code direct}, an arrow…). */
    public void onDamage(int target, int cause, int direct) {
        LocalPlayer me = mc.player;
        if (me == null || mc.level == null) return;
        if (target == me.getId()) {
            Entity by = cause < 0 ? null : mc.level.getEntity(cause);
            if (by == null || !opponent(by)) { if (match != null) hitTaken(me, null, "other"); return; }
            if (match == null) start();
            hitTaken(me, (LivingEntity) by, direct >= 0 && direct != cause ? "bow" : "melee");
            return;
        }
        if (cause != me.getId() || match == null) return;
        Entity e = mc.level.getEntity(target);
        if (e == null || !opponent(e)) return;
        Match.Event a = attackOn.remove(target);
        Match.Event h = match.add(new Match.Event("hit_dealt", a != null && t - a.t <= 20 ? a.t : t));
        h.who = name(e);
        if (a != null) { h.sprint = a.sprint; h.charge = a.charge; h.flick = a.flick; h.dist = a.dist; h.dy = a.dy; h.item = a.item; }
        else { h.dist = me.distanceTo(e); h.dy = e.getY() - me.getY(); h.charge = 1; }
        h.edge = nearEdge(e);
        lastCombat = t;
    }

    /** A totem popped: yours ends nothing, but it's in the log. */
    public void onTotem(Entity e) {
        if (match == null || mc.player == null) return;
        Match.Event p = match.add(new Match.Event("totem", t));
        p.who = e == mc.player ? "" : name(e);
        p.cause = e == mc.player ? "you" : "them";
        lastCombat = t;
    }

    /** A chat line: the end-of-game message ends the match a moment later. */
    public void onChat(String line) {
        if (match == null || endIn >= 0) return;
        for (String s : com.sunclient.module.Modules.AUTO_GG.triggers.get().split(",")) {
            s = s.trim();
            if (!s.isEmpty() && line.contains(s)) { endIn = 40; return; }
        }
    }

    /** Ends the match now. Returns false if nothing was being recorded. */
    public boolean stop() {
        if (match == null) return false;
        finish("stopped");
        return true;
    }

    // ------------------------------------------------------------------ every tick

    public void tick() {
        LocalPlayer me = mc.player;
        if (me == null || mc.level == null) { if (match != null) finish("left"); return; }
        if (match != null && mc.level != world) finish("left");
        now++;
        if (match == null) { remember(me); return; }

        t = now - base;
        match.ticks = t;
        if (endIn >= 0 && --endIn == 0) { finish("game over"); return; }
        if (t - lastCombat > QUIET_END && nearest(12) == null) { finish("quiet"); return; }

        LivingEntity near = nearest(12);
        if (prevGround && !me.onGround() && me.getDeltaMovement().y > 0.3 && near != null) {
            Match.Event j = match.add(new Match.Event("jump", t));
            j.dist = me.distanceTo(near);
            j.who = name(near);
        }
        boolean blocking = me.isBlocking();
        if (blocking && !prevBlocking && near != null && me.distanceTo(near) <= 4) match.add(new Match.Event("block", t)).who = name(near);
        prevBlocking = blocking;

        int gap = count(me, "gapple"), pot = count(me, "pot");
        if (prevGap >= 0 && gap < prevGap) match.add(new Match.Event("heal", t)).cause = "gapple";
        if (prevPot >= 0 && pot < prevPot) match.add(new Match.Event("heal", t)).cause = "pot";

        boolean dead = mc.gui.screen() instanceof DeathScreen || me.getHealth() <= 0;
        if (dead && !deadShown) death("killed");
        deadShown = dead;
        if (me.onGround()) lastGroundY = me.getY();
        double moved = Math.sqrt(sq(me.getX() - prevX) + sq(me.getY() - prevY) + sq(me.getZ() - prevZ));
        if (moved > 10 && prevY < lastGroundY - 6) death("void");
        else if (moved > 10) lastGroundY = me.getY();

        if (near != null) {
            Match.Sample s = new Match.Sample();
            s.t = t;
            s.who = name(near);
            s.dist = me.distanceTo(near);
            double dx = near.getX() - me.getX(), dz = near.getZ() - me.getZ(), len = Math.sqrt(dx * dx + dz * dz);
            double mx = me.getX() - prevX, mz = me.getZ() - prevZ;
            if (len > 0.01) {
                s.toward = (mx * dx + mz * dz) / len;
                s.side = (mx * dz - mz * dx) / len;
            }
            s.sprint = me.isSprinting();
            s.ground = me.onGround();
            s.health = me.getHealth();
            s.gapples = gap;
            s.pots = pot;
            if (s.dist <= 6) s.edge = nearEdge(me);
            match.samples.add(s);
        }
        prevGap = gap;
        prevPot = pot;
        remember(me);
    }

    private void remember(LocalPlayer me) {
        yawAtTick = me.getYRot();
        prevX = me.getX();
        prevY = me.getY();
        prevZ = me.getZ();
        prevGround = me.onGround();
    }

    private void start() {
        match = new Match();
        match.game = net.minecraft.SharedConstants.getCurrentVersion().name();
        match.startedAt = System.currentTimeMillis();
        match.you = mc.player.getName().getString();
        match.server = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "singleplayer";
        match.ping = ping();
        world = mc.level;
        base = now;
        t = 0;
        lastCombat = 0;
        endIn = -1;
        attackOn.clear();
        prevGap = prevPot = -1;
        lastGroundY = mc.player.getY();
        SunClient.LOG.info("Sol AI: match started");
    }

    private void finish(String why) {
        Match m = match;
        match = null;
        if (m == null) return;
        m.endReason = why;
        if (why.equals("quiet")) m.ticks = Math.min(m.ticks, lastCombat + 60);
        int hits = 0;
        for (Match.Event e : m.events) if (e.type.startsWith("hit_")) hits++;
        SunClient.LOG.info("Sol AI: match ended ({}), {} hits, {} events", why, hits, m.events.size());
        if (hits < MIN_HITS) return;
        try { listener.finished(m); } catch (Throwable e) { SunClient.LOG.warn("Sol AI: match report failed", e); }
    }

    private void hitTaken(LocalPlayer me, LivingEntity by, String cause) {
        Match.Event h = new Match.Event("hit_taken", t);
        h.health = me.getHealth();
        h.edge = nearEdge(me);
        h.cause = cause;
        if (by != null) {
            h.who = name(by);
            h.dist = me.distanceTo(by);
            h.dy = by.getY() - me.getY();
            h.item = item(by);
            lastCombat = t;
        }
        match.add(h);
    }

    private void death(String cause) {
        Match.Event d = new Match.Event("death", t);
        d.cause = cause;
        for (int i = match.events.size() - 1; i >= 0; i--) {
            Match.Event e = match.events.get(i);
            if (t - e.t > 200) break;
            if (e.type.equals("hit_taken") && !e.who.isEmpty()) { d.who = e.who; d.edge = e.edge; break; }
        }
        match.add(d);
        lastCombat = t;
    }

    // ------------------------------------------------------------------ world helpers

    private boolean opponent(Entity e) {
        LocalPlayer me = mc.player;
        if (!(e instanceof LivingEntity) || e == me || e.isRemoved()) return false;
        if (e instanceof RemotePlayer) return !e.isAlliedTo(me);
        return MOBS && e instanceof Enemy;
    }

    private LivingEntity nearest(double range) {
        LocalPlayer me = mc.player;
        if (me == null || mc.level == null) return null;
        LivingEntity best = null;
        double bd = range;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!opponent(e)) continue;
            double d = me.distanceTo(e);
            if (d <= bd) { bd = d; best = (LivingEntity) e; }
        }
        return best;
    }

    /** A drop of 6+ blocks within 2 blocks of where they stand. */
    private boolean nearEdge(Entity e) {
        Level w = mc.level;
        int fy = Mth.floor(e.getY());
        for (int dir = 0; dir < 8; dir++) {
            double a = Math.PI / 4 * dir;
            for (double r = 1; r <= 2; r += 1) {
                int bx = Mth.floor(e.getX() + Math.cos(a) * r), bz = Mth.floor(e.getZ() + Math.sin(a) * r);
                boolean floor = false;
                for (int dy = 1; dy <= 6 && !floor; dy++) {
                    BlockState s = w.getBlockState(new BlockPos(bx, fy - dy, bz));
                    if (s.isSolid() || !s.getFluidState().isEmpty()) floor = true;
                }
                if (!floor) return true;
            }
        }
        return false;
    }

    private static String name(Entity e) { return e.getName().getString(); }

    private static String item(LivingEntity e) {
        ItemStack s = e.getMainHandItem();
        if (s.isEmpty()) return "";
        return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
    }

    private int ping() {
        try {
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            return info == null ? 0 : info.getLatency();
        } catch (Throwable e) { return 0; }
    }

    private static int count(LocalPlayer me, String kind) {
        int n = 0;
        var inv = me.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            if (kind.equals("gapple") && (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE))) n += s.getCount();
            else if (kind.equals("pot") && (s.is(Items.SPLASH_POTION) || s.is(Items.POTION))) {
                PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
                if (pc != null) for (MobEffectInstance m : pc.getAllEffects()) if (m.is(MobEffects.INSTANT_HEALTH)) { n += s.getCount(); break; }
            }
        }
        return n;
    }

    private static double sq(double v) { return v * v; }
}
