package com.sunclient.rewind;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rewind's tape: 20 snapshots a second of every entity near you (position, look, limbs, swing, hurt flash, flags,
 * held item and armour), kept for the last N seconds. Only what the game already shows you is recorded.
 * Blocks aren't recorded: a replay shows today's blocks.
 */
public final class Tape {
    /** One entity as it looked in one tick. */
    public static final class Snap {
        double x, y, z;
        float yaw, pitch, headYaw, bodyYaw, limb, limbAmt, swing;
        int hurt, death;
        byte flags;
        boolean using;
        ItemStack[] gear;                     // shared between frames while unchanged
    }

    /** Someone who appears on the tape. */
    public static final class Actor {
        public final int id;
        public final String name;
        final GameProfile profile;             // players
        final int type;                        // other entities: EntityList id
        final List<DataWatcher.WatchableObject> watched;
        final boolean living;
        public final boolean player, you;
        ItemStack[] lastGear;
        Entity ghost;

        Actor(Entity e, boolean you) {
            id = e.getEntityId();
            name = e.getName();
            player = e instanceof EntityPlayer;
            this.you = you;
            living = e instanceof EntityLivingBase;
            profile = player ? ((EntityPlayer) e).getGameProfile() : null;
            type = player ? 0 : EntityList.getEntityID(e);
            watched = new ArrayList<DataWatcher.WatchableObject>();
            List<DataWatcher.WatchableObject> all = e.getDataWatcher().getAllWatched();
            if (all != null) for (DataWatcher.WatchableObject w : all) {
                Object v = w.getObject();
                if (v instanceof ItemStack) v = ((ItemStack) v).copy();
                watched.add(new DataWatcher.WatchableObject(w.getObjectType(), w.getDataValueId(), v));
            }
        }

        /** The stand-in drawn during a replay (made on first use; never added to the world). */
        Entity ghost(World world) {
            if (ghost != null && ghost.worldObj == world) return ghost;
            Entity g;
            if (player) g = new EntityOtherPlayerMP(world, profile);
            else {
                g = EntityList.createEntityByID(type, world);
                if (g == null) return null;
            }
            try { g.getDataWatcher().updateWatchedObjectsFromList(watched); } catch (Throwable ignored) {}
            g.setEntityId(-100000 - id);
            ghost = g;
            return g;
        }
    }

    public static final class Frame {
        final Map<Integer, Snap> snaps = new HashMap<Integer, Snap>();
        /** Your HUD at this tick (hotbar, health, food, armour, XP). */
        Hud hud;
    }

    /** What your HUD showed in one tick. Hotbar arrays are shared between ticks while unchanged. */
    public static final class Hud {
        public float health, maxHealth, absorption, xp;
        public int food, armor, level, slot;
        public ItemStack[] hotbar;
    }

    private ItemStack[] lastHotbar;

    private final ArrayDeque<Frame> frames = new ArrayDeque<Frame>();
    private final Map<Integer, Actor> actors = new HashMap<Integer, Actor>();
    private World world;

    public synchronized void clear() { frames.clear(); actors.clear(); world = null; lastHotbar = null; }

    public synchronized int size() { return frames.size(); }

    /** Records one tick. */
    public synchronized void record(int maxFrames, double range) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) { clear(); return; }
        if (world != mc.theWorld) { clear(); world = mc.theWorld; }
        Frame f = new Frame();
        double r2 = range * range;
        for (Entity e : mc.theWorld.loadedEntityList) {
            boolean you = e == mc.thePlayer;
            if (!you && e.getDistanceSqToEntity(mc.thePlayer) > r2) continue;
            if (!(e instanceof EntityPlayer) && (EntityList.getEntityID(e) <= 0 || e instanceof net.minecraft.entity.EntityHanging)) continue;
            Actor a = actors.get(e.getEntityId());
            if (a == null || (a.player && !(e instanceof EntityPlayer))) { a = new Actor(e, you); actors.put(a.id, a); }
            Snap s = new Snap();
            s.x = e.posX; s.y = e.posY; s.z = e.posZ;
            s.yaw = e.rotationYaw; s.pitch = e.rotationPitch;
            s.flags = e.getDataWatcher().getWatchableObjectByte(0);
            if (e instanceof EntityLivingBase) {
                EntityLivingBase l = (EntityLivingBase) e;
                s.headYaw = l.rotationYawHead; s.bodyYaw = l.renderYawOffset;
                s.limb = l.limbSwing; s.limbAmt = l.limbSwingAmount;
                s.swing = l.swingProgress; s.hurt = l.hurtTime; s.death = l.deathTime;
                s.using = e instanceof EntityPlayer && ((EntityPlayer) e).isUsingItem();
                ItemStack[] now = new ItemStack[5];
                for (int i = 0; i < 5; i++) now[i] = l.getEquipmentInSlot(i);
                if (a.lastGear == null || !same(a.lastGear, now)) {
                    ItemStack[] copy = new ItemStack[5];
                    for (int i = 0; i < 5; i++) copy[i] = now[i] == null ? null : now[i].copy();
                    a.lastGear = copy;
                }
                s.gear = a.lastGear;
            }
            f.snaps.put(a.id, s);
        }
        f.hud = hud(mc.thePlayer);
        frames.addLast(f);
        while (frames.size() > maxFrames) frames.removeFirst();
    }

    private Hud hud(net.minecraft.client.entity.EntityPlayerSP p) {
        Hud h = new Hud();
        h.health = p.getHealth(); h.maxHealth = p.getMaxHealth(); h.absorption = p.getAbsorptionAmount();
        h.food = p.getFoodStats().getFoodLevel(); h.armor = p.getTotalArmorValue();
        h.level = p.experienceLevel; h.xp = p.experience; h.slot = p.inventory.currentItem;
        ItemStack[] now = new ItemStack[9];
        for (int i = 0; i < 9; i++) now[i] = p.inventory.mainInventory[i];
        boolean same = lastHotbar != null;
        if (same) for (int i = 0; i < 9; i++) if (!ItemStack.areItemStacksEqual(lastHotbar[i], now[i])) { same = false; break; }
        if (!same) {
            ItemStack[] c = new ItemStack[9];
            for (int i = 0; i < 9; i++) c[i] = now[i] == null ? null : now[i].copy();
            lastHotbar = c;
        }
        h.hotbar = lastHotbar;
        return h;
    }

    private static boolean same(ItemStack[] a, ItemStack[] b) {
        for (int i = 0; i < 5; i++) if (!ItemStack.areItemStacksEqual(a[i], b[i])) return false;
        return true;
    }

    /** A frozen copy for the replay screen (recording carries on into the live tape). */
    public synchronized Reel freeze() {
        return new Reel(new ArrayList<Frame>(frames), new HashMap<Integer, Actor>(actors), world);
    }

    /** What a replay plays: frames oldest first. */
    public static final class Reel {
        public final List<Frame> frames;
        public final Map<Integer, Actor> actors;
        public final World world;

        Reel(List<Frame> f, Map<Integer, Actor> a, World w) { frames = f; actors = a; world = w; }

        public int length() { return frames.size(); }

        public Hud hud(int frame) { return frame >= 0 && frame < frames.size() ? frames.get(frame).hud : null; }

        public Snap snap(int frame, int actor) {
            if (frame < 0 || frame >= frames.size()) return null;
            return frames.get(frame).snaps.get(actor);
        }

        /** Players on the tape at this frame (you first). */
        public List<Actor> players(int frame) {
            List<Actor> out = new ArrayList<Actor>();
            if (frame < 0 || frame >= frames.size()) return out;
            for (Integer id : frames.get(frame).snaps.keySet()) {
                Actor a = actors.get(id);
                if (a != null && a.player) { if (a.you) out.add(0, a); else out.add(a); }
            }
            return out;
        }

        /** Moves an actor's ghost to frame i (fraction t towards i + 1). Returns null if it isn't there. */
        public Entity pose(Actor a, int i, World world) {
            Snap s0 = snap(i, a.id);
            if (s0 == null) return null;
            Snap s1 = snap(i + 1, a.id);
            if (s1 == null) s1 = s0;
            Entity g = a.ghost(world);
            if (g == null) return null;
            g.lastTickPosX = g.prevPosX = s0.x; g.lastTickPosY = g.prevPosY = s0.y; g.lastTickPosZ = g.prevPosZ = s0.z;
            g.posX = s1.x; g.posY = s1.y; g.posZ = s1.z;
            g.prevRotationYaw = s0.yaw; g.rotationYaw = s1.yaw;
            g.prevRotationPitch = s0.pitch; g.rotationPitch = s1.pitch;
            g.ticksExisted = i;
            try { g.getDataWatcher().updateObject(0, Byte.valueOf(s1.flags)); } catch (Throwable ignored) {}
            if (g instanceof EntityLivingBase) {
                EntityLivingBase l = (EntityLivingBase) g;
                l.prevRotationYawHead = s0.headYaw; l.rotationYawHead = s1.headYaw;
                l.prevRenderYawOffset = s0.bodyYaw; l.renderYawOffset = s1.bodyYaw;
                l.prevLimbSwingAmount = s0.limbAmt; l.limbSwingAmount = s1.limbAmt; l.limbSwing = s1.limb;
                l.prevSwingProgress = s0.swing; l.swingProgress = s1.swing < s0.swing ? 0 : s1.swing;
                l.hurtTime = s0.hurt; l.deathTime = s0.death;
                if (s0.gear != null) for (int k = 0; k < 5; k++) l.setCurrentItemOrArmor(k, s0.gear[k]);
                if (g instanceof EntityOtherPlayerMP) {
                    EntityOtherPlayerMP p = (EntityOtherPlayerMP) g;
                    ItemStack held = p.getHeldItem();
                    if (s0.using && held != null) { if (p.getItemInUse() != held) p.setItemInUse(held, 72000); }
                    else if (p.getItemInUse() != null) p.clearItemInUse();
                }
            }
            return g;
        }
    }
}
