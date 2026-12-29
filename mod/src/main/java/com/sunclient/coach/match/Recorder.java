package com.sunclient.coach.match;

import com.sunclient.SunClient;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.init.Items;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Records PvP matches for Sun Coach. It only watches what the game already shows you: your swings, hits that land,
 * hits you take and who from (sword, rod or bow), your sprint state, how you move, deaths and healing. Nothing is
 * shown while you play; when the match ends the log goes to {@link Analyzer}.
 *
 * A match is a whole game: it starts with the first hit between you and another player and ends when you have
 * really lost (a death after your bed is gone, a final kill, "eliminated"), when the server announces the end,
 * when you leave the world, or after a long time without fighting (30 seconds in duels, 4 minutes in games with
 * beds or lives, where you go quiet between fights).
 */
public final class Recorder {
    public interface Listener { void finished(Match match); }

    private static final int QUIET_END = 600, QUIET_END_GAME = 4800, MIN_HITS = 4;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final Listener listener;

    private Match match;
    private World world;
    /** Ticks since the game started (keeps going between matches) and since this match started. */
    private int now, base, t, lastCombat, endIn = -1;

    /** What the server thinks your sprint is (sprint knockback needs it). Follows the sprint packets you send. */
    private boolean serverSprint;
    private float yawAtTick, prevHealth = -1;
    private int prevHurt, prevGap = -1, prevPot = -1, prevSoup = -1;
    private boolean prevGround = true, prevBlocking, deadShown;
    private boolean prevInv, prevDead, prevWater;
    private float prevFall;
    private java.util.Set<Integer> prevEffects = new java.util.HashSet<Integer>();
    private double lastGroundY, prevX, prevY, prevZ;
    private final Map<Integer, Integer> hurt = new HashMap<Integer, Integer>(), swingAt = new HashMap<Integer, Integer>();
    private final Map<Integer, Boolean> swinging = new HashMap<Integer, Boolean>();
    private final Map<Integer, Integer> rodAt = new HashMap<Integer, Integer>();
    private final List<Match.Event> pending = new ArrayList<Match.Event>();
    private final Map<Match.Event, Integer> pendingId = new HashMap<Match.Event, Integer>();
    /** Your bed is gone (the next death is your last), and the last death waiting for its respawn. */
    private boolean bedLost, respawnPending;
    private int lastDeath = -9999;
    /** Everyone you fought in this match, to read kill messages. */
    private final java.util.Set<String> foes = new java.util.HashSet<String>();

    /** Tests in singleplayer: count hostile mobs as opponents. */
    private static final boolean MOBS = Boolean.getBoolean("sun.coach.mobs");

    public Recorder(Listener listener) { this.listener = listener; }

    public boolean recording() { return match != null; }

    // ------------------------------------------------------------------ hooks

    /** Every sprint packet you send (see MixinCoachPackets). */
    public void onPacket(Packet<?> p) {
        EntityPlayerSP me = mc.thePlayer;
        if (p instanceof C0BPacketEntityAction) {
            C0BPacketEntityAction.Action a = ((C0BPacketEntityAction) p).getAction();
            if (a == C0BPacketEntityAction.Action.START_SPRINTING) serverSprint = true;
            else if (a == C0BPacketEntityAction.Action.STOP_SPRINTING) serverSprint = false;
            if (match == null || me == null) return;
            if (a == C0BPacketEntityAction.Action.START_SPRINTING) add("sprint_start", nearOpponent());
            else if (a == C0BPacketEntityAction.Action.STOP_SPRINTING) add("sprint_stop", nearOpponent());
            else if (a == C0BPacketEntityAction.Action.START_SNEAKING) add("sneak_start", nearOpponent());
            else if (a == C0BPacketEntityAction.Action.STOP_SNEAKING) add("sneak_stop", nearOpponent());
            return;
        }
        if (match == null || me == null) return;
        if (p instanceof C08PacketPlayerBlockPlacement) {
            C08PacketPlayerBlockPlacement c = (C08PacketPlayerBlockPlacement) p;
            BlockPos pos = c.getPosition();
            ItemStack held = c.getStack();
            if (pos != null && pos.getY() >= 0) {
                Match.Event e = add("place", nearOpponent());
                e.x = pos.getX(); e.y = pos.getY(); e.z = pos.getZ();
                e.block = stackName(held);
                e.item = stackName(held);
                e.dist = dist(pos);
            } else {
                add("use", nearOpponent()).item = stackName(held);
            }
        } else if (p instanceof C07PacketPlayerDigging) {
            C07PacketPlayerDigging c = (C07PacketPlayerDigging) p;
            C07PacketPlayerDigging.Action a = c.getStatus();
            if (a == C07PacketPlayerDigging.Action.START_DESTROY_BLOCK) addBlock("break_start", c.getPosition());
            else if (a == C07PacketPlayerDigging.Action.STOP_DESTROY_BLOCK) addBlock("break", c.getPosition());
            else if (a == C07PacketPlayerDigging.Action.DROP_ITEM || a == C07PacketPlayerDigging.Action.DROP_ALL_ITEMS) add("drop", nearOpponent()).item = stackName(me.getHeldItem());
            else if (a == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) add("release", nearOpponent()).item = stackName(me.getHeldItem());
        } else if (p instanceof C09PacketHeldItemChange) {
            int slot = ((C09PacketHeldItemChange) p).getSlotId();
            Match.Event e = add("slot", nearOpponent());
            e.cause = Integer.toString(slot + 1);
            ItemStack s = me.inventory.getStackInSlot(slot);
            e.item = stackName(s);
        }
    }

    /** Adds an event now, with the nearest opponent's name and distance when there is one. */
    private Match.Event add(String type, EntityLivingBase near) {
        Match.Event e = new Match.Event(type, t);
        if (near != null) { e.who = name(near); e.dist = mc.thePlayer.getDistanceToEntity(near); }
        match.add(e);
        return e;
    }

    private void addBlock(String type, BlockPos pos) {
        Match.Event e = add(type, nearOpponent());
        if (pos != null) {
            e.x = pos.getX(); e.y = pos.getY(); e.z = pos.getZ();
            e.dist = dist(pos);
            e.block = blockName(pos);
        }
    }

    private EntityLivingBase nearOpponent() { return nearest(6); }

    private double dist(BlockPos pos) {
        return mc.thePlayer.getDistance(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    private String blockName(BlockPos pos) {
        Object id = net.minecraft.block.Block.blockRegistry.getNameForObject(mc.theWorld.getBlockState(pos).getBlock());
        return id == null ? "" : id.toString().replace("minecraft:", "");
    }

    private static String stackName(ItemStack s) {
        if (s == null) return "";
        Object id = net.minecraft.item.Item.itemRegistry.getNameForObject(s.getItem());
        return id == null ? s.getDisplayName() : id.toString().replace("minecraft:", "");
    }

    /** You attacked something (before the hit happens). */
    public void onAttack(Entity target) {
        EntityPlayerSP me = mc.thePlayer;
        if (me == null || !opponent(target)) return;
        if (match == null) start();
        EntityLivingBase e = (EntityLivingBase) target;
        Match.Event a = new Match.Event("attack", t);
        a.who = name(e);
        foes.add(a.who);
        a.sprint = serverSprint;
        a.flick = Math.abs(MathHelper.wrapAngleTo180_float(me.rotationYaw - yawAtTick));
        a.dist = me.getDistanceToEntity(e);
        a.dy = e.posY - me.posY;
        a.item = item(e);
        match.add(a);
        pending.add(a);
        pendingId.put(a, e.getEntityId());
        // the server uses up your sprint on a hit that lands (they aren't still flashing red from the last one)
        if (e.hurtTime <= 1) serverSprint = false;
        lastCombat = t;
    }

    /** A left click while playing. */
    public void onClick() {
        if (match == null || mc.currentScreen != null || nearest(6) == null) return;
        match.add(new Match.Event("swing", t));
    }

    /** A chat line (without colours): the end-of-game summary ends the match a moment later. */
    public void onChat(String line) {
        if (match == null || mc.thePlayer == null) return;
        String me = mc.thePlayer.getName(), low = line.toLowerCase(java.util.Locale.ROOT).trim();
        boolean fin = low.contains("final kill");
        if (low.contains("your bed") && (low.contains("destroy") || low.contains("broken") || low.contains("break"))) {
            if (!bedLost) add("bed_lost", null);
            bedLost = true;
        }
        if (startsWithName(line, me) && (low.contains(" by ") || low.contains("died") || low.contains("void") || low.contains("fell") || low.contains("killed") || low.contains("slain"))) {
            // you died: "You was killed by X", "Ahaan was knocked into the void by X. FINAL KILL!"
            String by = "";
            for (String f : foes) if (!f.isEmpty() && line.contains(f)) by = f;
            if (t - lastDeath > 60) { Match.Event d = death(low.contains("void") || low.contains("fell") ? "void" : "killed"); if (!by.isEmpty()) d.who = by; }
            if (fin) lost();
        } else if (line.contains(me)) {
            for (String f : foes) if (!f.isEmpty() && startsWithName(line, f)) {
                Match.Event k = add("kill", null);
                k.who = f;
                if (fin) k.cause = "final";
                lastCombat = t;
                break;
            }
        }
        if (low.contains("you have been eliminated") || low.contains("you are now a spectator") && bedLost) lost();
        if (endIn < 0 && com.sunclient.module.mods.AutoGG.isGameEnd(line)) {
            endIn = 40;
            if (match.result.isEmpty() && (low.contains("victory") || low.contains("you won") || low.contains("winner: " + me.toLowerCase(java.util.Locale.ROOT)))) match.result = "won";
        }
    }

    private static boolean startsWithName(String line, String name) {
        String l = line.trim();
        int i = 0;
        while (i < l.length() && !Character.isLetterOrDigit(l.charAt(i)) && l.charAt(i) != '_') i++;    // [VIP] tags and symbols
        if (l.startsWith("[", i)) { int j = l.indexOf(']', i); if (j > 0) i = j + 1; }
        l = l.substring(Math.min(i, l.length())).trim();
        return l.startsWith(name + " ") || l.startsWith(name + "'") || l.equals(name);
    }

    /** That was your last life: the review comes a moment later. */
    private void lost() {
        match.result = "lost";
        if (endIn < 0 || endIn > 60) endIn = 60;
    }

    /** Ends the match now (/coach stop). Returns false if nothing was being recorded. */
    public boolean stop() {
        if (match == null) return false;
        finish("stopped");
        return true;
    }

    // ------------------------------------------------------------------ every tick

    public void tick() {
        EntityPlayerSP me = mc.thePlayer;
        if (me == null || mc.theWorld == null) { if (match != null) finish("left"); return; }
        if (match != null && mc.theWorld != world) { finish("left"); }
        now++;
        if (match == null) { watchForFight(me); remember(me); return; }

        t = now - base;
        match.ticks = t;
        if (endIn >= 0 && --endIn == 0) { finish("game over"); return; }
        if (t % 100 == 0) mode();
        if (t - lastCombat > (longGame() ? QUIET_END_GAME : QUIET_END) && nearest(12) == null) { finish("quiet"); return; }

        List<EntityLivingBase> around = opponents(16);
        int ping = ping();
        for (EntityLivingBase e : around) {
            int id = e.getEntityId();
            // their swing starts
            boolean sw = e.isSwingInProgress;
            Boolean was = swinging.get(id);
            if (sw && (was == null || !was || e.swingProgressInt <= 1)) swingAt.put(id, now);
            swinging.put(id, sw);
            // they flash red: was it one of your hits?
            Integer before = hurt.get(id);
            if (e.hurtTime > (before == null ? 0 : before)) landed(e, ping);
            hurt.put(id, e.hurtTime);
            if (e instanceof EntityPlayer && rodOut((EntityPlayer) e, me)) rodAt.put(id, now);
        }
        for (Iterator<Match.Event> it = pending.iterator(); it.hasNext(); ) {
            Match.Event a = it.next();
            if (t - a.t > 8 + ping) { it.remove(); pendingId.remove(a); }
        }

        // you flash red: who did it?
        if (me.hurtTime > prevHurt) hitTaken(me, around, ping);
        prevHurt = me.hurtTime;

        EntityLivingBase near = nearest(12);
        // jumps and blocks up close
        if (prevGround && !me.onGround && me.motionY > 0.3 && near != null) {
            Match.Event j = match.add(new Match.Event("jump", t));
            j.dist = me.getDistanceToEntity(near);
            j.who = name(near);
        }
        boolean blocking = me.isBlocking();
        if (blocking && !prevBlocking && near != null && me.getDistanceToEntity(near) <= 4) match.add(new Match.Event("block", t)).who = name(near);
        if (!blocking && prevBlocking) match.add(new Match.Event("block_end", t));
        prevBlocking = blocking;

        // more of what you did: inventory, potions, landings, water, respawns
        boolean inv = mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiInventory;
        if (inv != prevInv) add(inv ? "inventory_open" : "inventory_close", near);
        prevInv = inv;
        boolean dead = me.getHealth() <= 0;
        prevDead = dead;
        // back in the game: alive, no death screen, standing, a second after the death (servers that skip the death screen too)
        if (respawnPending && !dead && !(mc.currentScreen instanceof GuiGameOver) && me.onGround && t - lastDeath > 20 && !me.capabilities.allowFlying) {
            respawnPending = false;
            add("respawn", null);
        }
        if (me.onGround && !prevGround && prevFall > 3) {
            Match.Event l = add("land", near);
            l.dist = prevFall;
        }
        if (me.isInWater() != prevWater) add(me.isInWater() ? "water_in" : "water_out", near);
        prevWater = me.isInWater();
        java.util.Set<Integer> effects = new java.util.HashSet<Integer>();
        for (Object o : me.getActivePotionEffects()) {
            net.minecraft.potion.PotionEffect pe = (net.minecraft.potion.PotionEffect) o;
            effects.add(pe.getPotionID());
            if (!prevEffects.contains(pe.getPotionID())) {
                Match.Event f = add("effect", near);
                f.cause = potionName(pe.getPotionID());
                f.level = pe.getAmplifier() + 1;     // shown as "Speed II"
            }
        }
        for (Integer id : prevEffects) if (!effects.contains(id)) add("effect_end", near).cause = potionName(id);
        prevEffects = effects;

        // healing used
        int gap = count(me, "gapple"), pot = count(me, "pot"), soup = count(me, "soup");
        if (prevGap >= 0 && gap < prevGap) match.add(new Match.Event("heal", t)).cause = "gapple";
        if (prevPot >= 0 && pot < prevPot) match.add(new Match.Event("heal", t)).cause = "pot";
        if (prevSoup >= 0 && soup < prevSoup) match.add(new Match.Event("heal", t)).cause = "soup";

        // deaths: the death screen, or a long fall that ends in a teleport (Bridge, Sumo…)
        boolean deadScreen = mc.currentScreen instanceof GuiGameOver || me.getHealth() <= 0;
        if (deadScreen && !deadShown && t - lastDeath > 60) death("killed");
        deadShown = deadScreen;
        if (me.onGround) lastGroundY = me.posY;
        double jumpDist = Math.sqrt(sq(me.posX - prevX) + sq(me.posY - prevY) + sq(me.posZ - prevZ));
        if (jumpDist > 10 && prevY < lastGroundY - 6 && t - lastDeath > 60) death("void");
        else if (jumpDist > 10) lastGroundY = me.posY;

        // how you moved this tick, relative to the nearest opponent
        if (near != null) {
            Match.Sample s = new Match.Sample();
            s.t = t;
            s.who = name(near);
            s.dist = me.getDistanceToEntity(near);
            double dx = near.posX - me.posX, dz = near.posZ - me.posZ, len = Math.sqrt(dx * dx + dz * dz);
            double mx = me.posX - prevX, mz = me.posZ - prevZ;
            if (len > 0.01) {
                s.toward = (mx * dx + mz * dz) / len;
                s.side = (mx * dz - mz * dx) / len;
            }
            s.sprint = me.isSprinting();
            s.ground = me.onGround;
            s.health = me.getHealth();
            s.gapples = gap;
            s.pots = pot;
            s.soups = soup;
            if (s.dist <= 6) s.edge = nearEdge(me);
            match.samples.add(s);
        }
        prevGap = gap;
        prevPot = pot;
        prevSoup = soup;
        remember(me);
    }

    private static String potionName(int id) {
        Potion p = id >= 0 && id < Potion.potionTypes.length ? Potion.potionTypes[id] : null;
        return p == null ? "effect " + id : p.getName().replace("potion.", "");
    }

    private void remember(EntityPlayerSP me) {
        prevFall = me.fallDistance;
        yawAtTick = me.rotationYaw;
        prevX = me.posX;
        prevY = me.posY;
        prevZ = me.posZ;
        prevGround = me.onGround;
        prevHealth = me.getHealth();
        if (match == null) prevHurt = me.hurtTime;
    }

    /** Not recording yet: start when another player hits you. (Your own attacks start it in onAttack.) */
    private void watchForFight(EntityPlayerSP me) {
        serverSprintFromClient(me);
        List<EntityLivingBase> around = opponents(8);
        for (EntityLivingBase e : around) {
            boolean sw = e.isSwingInProgress;
            Boolean was = swinging.get(e.getEntityId());
            if (sw && (was == null || !was)) swingAt.put(e.getEntityId(), now);
            swinging.put(e.getEntityId(), sw);
        }
        if (me.hurtTime > prevHurt) {
            for (EntityLivingBase e : around) {
                Integer s = swingAt.get(e.getEntityId());
                if (s != null && now - s <= 6 + ping() && me.getDistanceToEntity(e) <= 6.5) {
                    start();
                    hitTaken(me, around, ping());
                    break;
                }
            }
        }
        prevHurt = me.hurtTime;
    }

    private void serverSprintFromClient(EntityPlayerSP me) {
        try { serverSprint = ((com.sunclient.mixin.mods.AccessorEntityPlayerSP) me).sun$serverSprint(); }
        catch (Throwable ignored) { serverSprint = me.isSprinting(); }
    }

    private void start() {
        match = new Match();
        match.startedAt = System.currentTimeMillis();
        match.you = mc.thePlayer.getName();
        match.server = mc.getCurrentServerData() != null ? mc.getCurrentServerData().serverIP : "singleplayer";
        match.ping = ping() * 50;
        world = mc.theWorld;
        base = now;
        t = 0;
        lastCombat = 0;
        endIn = -1;
        pending.clear();
        pendingId.clear();
        hurt.clear();
        prevGap = prevPot = prevSoup = -1;
        prevInv = mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiInventory;
        prevDead = mc.thePlayer.getHealth() <= 0;
        prevWater = mc.thePlayer.isInWater();
        prevEffects = new java.util.HashSet<Integer>();
        for (Object o : mc.thePlayer.getActivePotionEffects()) prevEffects.add(((net.minecraft.potion.PotionEffect) o).getPotionID());
        lastGroundY = mc.thePlayer.posY;
        bedLost = respawnPending = false;
        lastDeath = -9999;
        foes.clear();
        mode();
        SunClient.LOG.info("Sun Coach: match started{}", match.mode.isEmpty() ? "" : " (" + match.mode + ")");
    }

    private void finish(String why) {
        Match m = match;
        match = null;
        if (m == null) return;
        m.endReason = why;
        if (why.equals("quiet")) m.ticks = Math.min(m.ticks, lastCombat + 60);
        int hits = 0;
        for (Match.Event e : m.events) if (e.type.startsWith("hit_")) hits++;
        SunClient.LOG.info("Sun Coach: match ended ({}), {} hits, {} events", why, hits, m.events.size());
        if (hits < MIN_HITS) return;
        try { listener.finished(m); } catch (Throwable e) { SunClient.LOG.warn("Sun Coach: match report failed", e); }
    }

    // ------------------------------------------------------------------ hits

    /** The opponent flashed red: if you attacked them just before, that was your hit landing. */
    private void landed(EntityLivingBase e, int ping) {
        Match.Event best = null;
        for (Match.Event a : pending) {
            Integer id = pendingId.get(a);
            if (id != null && id == e.getEntityId() && t - a.t <= 8 + ping && (best == null || a.t > best.t)) best = a;
        }
        if (best == null) return;
        pending.remove(best);
        pendingId.remove(best);
        Match.Event h = match.add(new Match.Event("hit_dealt", best.t));
        h.who = best.who;
        h.sprint = best.sprint;
        h.flick = best.flick;
        h.dist = best.dist;
        h.dy = best.dy;
        h.item = best.item;
        h.edge = nearEdge(e);
        lastCombat = t;
    }

    private void hitTaken(EntityPlayerSP me, List<EntityLivingBase> around, int ping) {
        Match.Event h = new Match.Event("hit_taken", t);
        h.health = me.getHealth();
        h.kb = (float) Math.sqrt(sq(me.motionX) + sq(me.motionZ));
        h.edge = nearEdge(me);
        EntityLivingBase by = null;
        double bestDist = 99;
        for (EntityLivingBase e : around) {
            Integer s = swingAt.get(e.getEntityId());
            double d = me.getDistanceToEntity(e);
            if (s != null && now - s <= 6 + ping && d <= 6.5 && d < bestDist) { by = e; bestDist = d; }
        }
        if (by != null) h.cause = "melee";
        else {
            for (EntityLivingBase e : around) {
                Integer r = rodAt.get(e.getEntityId());
                if (r != null && now - r <= 4 + ping) { by = e; h.cause = "rod"; break; }
            }
            if (by == null) {
                for (Entity a : mc.theWorld.loadedEntityList) {
                    if (a instanceof EntityArrow && a.getDistanceToEntity(me) < 4 && ((EntityArrow) a).shootingEntity instanceof EntityLivingBase
                            && ((EntityArrow) a).shootingEntity != me) {
                        by = (EntityLivingBase) ((EntityArrow) a).shootingEntity;
                        h.cause = "bow";
                        break;
                    }
                }
            }
            if (by == null) h.cause = "other";
        }
        if (by != null) {
            h.who = name(by);
            foes.add(h.who);
            h.dist = me.getDistanceToEntity(by);
            h.dy = by.posY - me.posY;
            h.item = item(by);
            lastCombat = t;
        }
        match.add(h);
    }

    /** Their fishing hook is on you, or close to you. */
    private boolean rodOut(EntityPlayer p, EntityPlayerSP me) {
        if (p.fishEntity == null) {
            for (Entity e : mc.theWorld.loadedEntityList)
                if (e instanceof EntityFishHook && ((EntityFishHook) e).angler == p && e.getDistanceToEntity(me) < 2.5) return true;
            return false;
        }
        return p.fishEntity.getDistanceToEntity(me) < 2.5 || p.fishEntity.caughtEntity == me;
    }

    /** Games where you go quiet between fights: beds, lives, teams (from the sidebar title). */
    private boolean longGame() {
        String m = match.mode.toLowerCase(java.util.Locale.ROOT);
        return bedLost || m.contains("bed") || m.contains("sky") || m.contains("war") || m.contains("uhc") || m.contains("survival") || m.contains("pit");
    }

    private void mode() {
        try {
            net.minecraft.scoreboard.ScoreObjective o = mc.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
            if (o == null) return;
            String title = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(o.getDisplayName()).trim();
            String low = title.toLowerCase(java.util.Locale.ROOT);
            if (low.contains("bed")) match.mode = "Bed Wars";
            else if (low.contains("sky")) match.mode = "Sky Wars";
            else if (low.contains("duel")) match.mode = "Duels";
            else if (low.contains("bridge")) match.mode = "The Bridge";
            else if (low.contains("uhc")) match.mode = "UHC";
            else if (match.mode.isEmpty() && !title.isEmpty() && title.length() < 24) match.mode = title;
        } catch (Throwable ignored) {}
    }

    private Match.Event death(String cause) {
        lastDeath = t;
        respawnPending = true;
        Match.Event d = new Match.Event("death", t);
        d.cause = cause;
        for (int i = match.events.size() - 1; i >= 0; i--) {
            Match.Event e = match.events.get(i);
            if (t - e.t > 200) break;
            if (e.type.equals("hit_taken") && !e.who.isEmpty()) { d.who = e.who; d.edge = e.edge; break; }
        }
        match.add(d);
        lastCombat = t;
        if (bedLost) lost();
        return d;
    }

    // ------------------------------------------------------------------ world helpers

    /** Players you can fight (not teammates, not invisible lobby NPCs far away); hostile mobs in tests. */
    private boolean opponent(Entity e) {
        EntityPlayerSP me = mc.thePlayer;
        if (!(e instanceof EntityLivingBase) || e == me || e.isDead) return false;
        if (e instanceof EntityOtherPlayerMP) return !((EntityLivingBase) e).isOnSameTeam(me);
        return MOBS && e instanceof IMob;
    }

    private List<EntityLivingBase> opponents(double range) {
        List<EntityLivingBase> out = new ArrayList<EntityLivingBase>();
        EntityPlayerSP me = mc.thePlayer;
        for (Entity e : mc.theWorld.loadedEntityList) if (opponent(e) && e.getDistanceToEntity(me) <= range) out.add((EntityLivingBase) e);
        return out;
    }

    private EntityLivingBase nearest(double range) {
        EntityLivingBase best = null;
        double bd = range;
        EntityPlayerSP me = mc.thePlayer;
        if (me == null || mc.theWorld == null) return null;
        for (EntityLivingBase e : opponents(range)) {
            double d = me.getDistanceToEntity(e);
            if (d <= bd) { bd = d; best = e; }
        }
        return best;
    }

    /** A drop of 6+ blocks within 2 blocks of where they stand. */
    private boolean nearEdge(Entity e) {
        World w = mc.theWorld;
        int fy = MathHelper.floor_double(e.posY);
        for (int dir = 0; dir < 8; dir++) {
            double a = Math.PI / 4 * dir;
            for (double r = 1; r <= 2; r += 1) {
                int bx = MathHelper.floor_double(e.posX + Math.cos(a) * r), bz = MathHelper.floor_double(e.posZ + Math.sin(a) * r);
                boolean floor = false;
                for (int dy = 1; dy <= 6 && !floor; dy++) {
                    Material m = w.getBlockState(new BlockPos(bx, fy - dy, bz)).getBlock().getMaterial();
                    if (m.blocksMovement() || m.isLiquid()) floor = true;
                }
                if (!floor) return true;
            }
        }
        return false;
    }

    private static String name(Entity e) { return e.getName(); }

    private static String item(EntityLivingBase e) {
        ItemStack s = e.getHeldItem();
        if (s == null) return "";
        Object id = net.minecraft.item.Item.itemRegistry.getNameForObject(s.getItem());
        return id == null ? s.getDisplayName() : id.toString().replace("minecraft:", "");
    }

    private int ping() {
        try {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            return info == null ? 0 : Math.min(20, Math.max(0, info.getResponseTime() / 50));
        } catch (Throwable e) { return 0; }
    }

    private static int count(EntityPlayerSP me, String kind) {
        int n = 0;
        for (ItemStack s : me.inventory.mainInventory) {
            if (s == null) continue;
            if (kind.equals("gapple") && s.getItem() == Items.golden_apple) n += s.stackSize;
            else if (kind.equals("soup") && s.getItem() == Items.mushroom_stew) n += s.stackSize;
            else if (kind.equals("pot") && s.getItem() == Items.potionitem) {
                List<PotionEffect> fx = Items.potionitem.getEffects(s);
                if (fx != null) for (PotionEffect p : fx) if (p.getPotionID() == Potion.heal.id) { n += s.stackSize; break; }
            }
        }
        return n;
    }

    private static double sq(double v) { return v * v; }
}
