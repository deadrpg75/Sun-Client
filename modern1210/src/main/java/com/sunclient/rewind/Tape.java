package com.sunclient.rewind;

import com.mojang.authlib.GameProfile;
import com.sunclient.rewind.RewindAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rewind's tape: 20 snapshots a second of every entity near you (position, look, limbs, swings, hurt flash, pose,
 * held item and armour), kept for the last N seconds. Only what the game already shows you. Blocks aren't recorded.
 */
public final class Tape {
    /** How far each stand-in has fallen over right now, in ticks (see RewindDeathMixin). */
    public static final Map<Integer, Float> DEATH = new HashMap<>();

    static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET,
            EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    public static final class Snap {
        double x, y, z;
        float yaw, pitch, headYaw, bodyYaw, walkPos, walkSpeed, attack;
        int hurt, death;
        boolean using, offhand, swingStart;
        Pose pose;
        ItemStack[] gear;
    }

    public static final class Actor {
        public final int id;
        public final String name;
        public final boolean player, you;
        final GameProfile profile;
        final net.minecraft.world.entity.EntityType<?> type;
        final List<SynchedEntityData.DataValue<?>> data;
        ItemStack[] lastGear;
        float lastAttack;
        Entity ghost;

        Actor(Entity e, boolean you) {
            id = e.getId();
            name = e.getName().getString();
            player = e instanceof Player;
            this.you = you;
            profile = player ? ((Player) e).getGameProfile() : null;
            type = e.getType();
            List<SynchedEntityData.DataValue<?>> d = null;
            try { d = e.getEntityData().getNonDefaultValues(); } catch (Throwable ignored) {}
            data = d;
        }

        Entity ghost(ClientLevel level) {
            if (ghost != null && ghost.level() == level) return ghost;
            Entity g = player ? new RemotePlayer(level, profile) : type.create(level, EntitySpawnReason.LOAD);
            if (g == null) return null;
            if (data != null && !player) try { g.getEntityData().assignValues(data); } catch (Throwable ignored) {}
            // the client drops a second entity with a UUID it already has, so stand-ins of real entities need their own;
            // asking for the skin first keeps the real player's (it is looked up by UUID once, then remembered)
            if (g instanceof RemotePlayer rp) rp.getSkin();
            g.setUUID(java.util.UUID.randomUUID());
            g.setId(-100000 - id);
            g.noPhysics = true;
            ghost = g;
            return g;
        }
    }

    public static final class Frame { final Map<Integer, Snap> snaps = new HashMap<>(); Hud hud; }

    /** What your HUD showed in one tick. The hotbar array is shared between ticks while unchanged. */
    public static final class Hud {
        public float health, maxHealth, absorption, xp;
        public int food, armor, level, slot;
        public ItemStack[] hotbar;
        public ItemStack offhand;
    }

    private ItemStack[] lastHotbar;

    private final ArrayDeque<Frame> frames = new ArrayDeque<>();
    private final Map<Integer, Actor> actors = new HashMap<>();
    private ClientLevel level;

    public synchronized void clear() { frames.clear(); actors.clear(); level = null; lastHotbar = null; }
    public synchronized int size() { return frames.size(); }

    public synchronized void record(int maxFrames, double range) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { clear(); return; }
        if (level != mc.level) { clear(); level = mc.level; }
        Frame f = new Frame();
        double r2 = range * range;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.getId() <= -100000 || e instanceof HangingEntity) continue;
            boolean you = e == mc.player;
            if (!you && e.distanceToSqr(mc.player) > r2) continue;
            Actor a = actors.get(e.getId());
            if (a == null || a.type != e.getType()) { a = new Actor(e, you); actors.put(a.id, a); }
            Snap s = new Snap();
            s.x = e.getX(); s.y = e.getY(); s.z = e.getZ();
            s.yaw = e.getYRot(); s.pitch = e.getXRot();
            s.pose = e.getPose();
            if (e instanceof LivingEntity l) {
                s.headYaw = l.yHeadRot; s.bodyYaw = l.yBodyRot;
                RewindAccess.Walk w = (RewindAccess.Walk) l.walkAnimation;
                s.walkPos = w.sun$position(); s.walkSpeed = w.sun$speed();
                s.attack = RewindSwing.attack(l);
                s.swingStart = s.attack > 0 && (a.lastAttack == 0 || s.attack < a.lastAttack);
                a.lastAttack = s.attack;
                s.hurt = l.hurtTime; s.death = l.deathTime;
                s.using = l.isUsingItem();
                s.offhand = s.using && l.getUsedItemHand() == InteractionHand.OFF_HAND;
                ItemStack[] now = new ItemStack[SLOTS.length];
                for (int i = 0; i < SLOTS.length; i++) now[i] = l.getItemBySlot(SLOTS[i]);
                if (a.lastGear == null || !same(a.lastGear, now)) {
                    ItemStack[] copy = new ItemStack[SLOTS.length];
                    for (int i = 0; i < SLOTS.length; i++) copy[i] = now[i].copy();
                    a.lastGear = copy;
                }
                s.gear = a.lastGear;
            }
            f.snaps.put(a.id, s);
        }
        f.hud = hud(mc.player);
        frames.addLast(f);
        while (frames.size() > maxFrames) frames.removeFirst();
    }

    private Hud hud(net.minecraft.world.entity.player.Player p) {
        Hud h = new Hud();
        h.health = p.getHealth(); h.maxHealth = p.getMaxHealth(); h.absorption = p.getAbsorptionAmount();
        h.food = p.getFoodData().getFoodLevel(); h.armor = p.getArmorValue();
        h.level = p.experienceLevel; h.xp = p.experienceProgress; h.slot = p.getInventory().getSelectedSlot();
        ItemStack[] now = new ItemStack[9];
        for (int i = 0; i < 9; i++) now[i] = p.getInventory().getItem(i);
        if (lastHotbar == null || !same(lastHotbar, now)) {
            ItemStack[] c = new ItemStack[9];
            for (int i = 0; i < 9; i++) c[i] = now[i].copy();
            lastHotbar = c;
        }
        h.hotbar = lastHotbar;
        h.offhand = p.getOffhandItem().copy();
        return h;
    }

    private static boolean same(ItemStack[] a, ItemStack[] b) {
        for (int i = 0; i < a.length; i++) if (!ItemStack.matches(a[i], b[i])) return false;
        return true;
    }

    public synchronized Reel freeze() { return new Reel(new ArrayList<>(frames), new HashMap<>(actors), level); }

    public static final class Reel {
        public final List<Frame> frames;
        public final Map<Integer, Actor> actors;
        public final ClientLevel level;

        Reel(List<Frame> f, Map<Integer, Actor> a, ClientLevel l) { frames = f; actors = a; level = l; }

        public int length() { return frames.size(); }

        public Hud hud(int frame) { return frame >= 0 && frame < frames.size() ? frames.get(frame).hud : null; }

        public Snap snap(int frame, int actor) {
            if (frame < 0 || frame >= frames.size()) return null;
            return frames.get(frame).snaps.get(actor);
        }

        public List<Actor> players(int frame) {
            List<Actor> out = new ArrayList<>();
            if (frame < 0 || frame >= frames.size()) return out;
            for (Integer id : frames.get(frame).snaps.keySet()) {
                Actor a = actors.get(id);
                if (a != null && a.player) { if (a.you) out.add(0, a); else out.add(a); }
            }
            return out;
        }

        /** Puts an actor's stand-in where it was at frame i + f (no in-between interpolation by the renderer). */
        public void pose(Actor a, int i, float f, Entity g, boolean crossed) {
            Snap s0 = snap(i, a.id), s1 = snap(i + 1, a.id);
            if (s0 == null) return;
            if (s1 == null) s1 = s0;
            double x = Mth.lerp(f, s0.x, s1.x), y = Mth.lerp(f, s0.y, s1.y), z = Mth.lerp(f, s0.z, s1.z);
            g.setPos(x, y, z);
            g.xo = g.xOld = x; g.yo = g.yOld = y; g.zo = g.zOld = z;
            float yaw = Mth.rotLerp(f, s0.yaw, s1.yaw), pitch = Mth.lerp(f, s0.pitch, s1.pitch);
            g.setYRot(yaw); g.yRotO = yaw; g.setXRot(pitch); g.xRotO = pitch;
            if (s0.pose != null && g.getPose() != s0.pose) g.setPose(s0.pose);
            if (g instanceof LivingEntity l) {
                l.yHeadRot = l.yHeadRotO = Mth.rotLerp(f, s0.headYaw, s1.headYaw);
                l.yBodyRot = l.yBodyRotO = Mth.rotLerp(f, s0.bodyYaw, s1.bodyYaw);
                RewindAccess.Walk w = (RewindAccess.Walk) l.walkAnimation;
                float pos = Mth.lerp(f, s0.walkPos, s1.walkPos), sp = Mth.lerp(f, s0.walkSpeed, s1.walkSpeed);
                w.sun$set(pos, sp);
                l.hurtTime = s0.hurt; l.deathTime = s0.death;
                if (s0.death > 0) DEATH.put(l.getId(), s0.death + (s1.death > s0.death ? f : 0)); else DEATH.remove(l.getId());
                if (s0.gear != null) for (int k = 0; k < SLOTS.length; k++) {
                    if (!ItemStack.matches(l.getItemBySlot(SLOTS[k]), s0.gear[k])) l.setItemSlot(SLOTS[k], s0.gear[k].copy());
                }
                RewindAccess.Living acc = (RewindAccess.Living) l;
                if (l.isUsingItem() != s0.using) {
                    acc.sun$flag(2, s0.offhand);
                    acc.sun$flag(1, s0.using);
                }
                if (crossed && s1.swingStart) RewindSwing.swing(l);
            }
        }
    }
}
