package com.sunclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Which entities are completely behind solid blocks (Solar Flare: "Skip entities behind walls"). Runs on the client
 * thread, a slice each frame so no single frame pays for the whole crowd. Built to err on the side of drawing:
 * - a grid of rays covers the entity's outline grown by half a block, and one clear ray is enough to draw it;
 * - rays start from your eye and from where your eye will be in three ticks, so running round a corner shows people
 *   before you could see them;
 * - hidden entities are checked again every tick, visible ones every fifth; a pass the frames didn't finish is
 *   finished by the next tick.
 */
public final class EntityOcclusion {
    private static final Set<Entity> HIDDEN = Collections.newSetFromMap(new IdentityHashMap<Entity, Boolean>());
    private static final double GROW = 0.5, MAX = 96;
    private static WorldClient world;
    private static int tick;
    /** Off = the whole pass at once (the benchmark compares). */
    static boolean spread = true;
    private static final long SLICE = 60000;                                          // ns a frame
    private static final java.util.ArrayList<Entity> PASS = new java.util.ArrayList<Entity>();
    private static int at;
    private static double x, y, z, ax, ay, az;
    private static boolean ahead;
    // the last chunk a ray went through (rays stay in one for many steps)
    private static Chunk chunk;
    private static int chunkX, chunkZ;

    private EntityOcclusion() {}

    public static boolean hidden(Entity e) { return !HIDDEN.isEmpty() && HIDDEN.contains(e); }

    public static int hiddenCount() { return HIDDEN.size(); }

    public static void clear() { if (!HIDDEN.isEmpty()) HIDDEN.clear(); chunk = null; PASS.clear(); at = 0; }

    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        WorldClient w = mc.theWorld;
        Entity me = mc.thePlayer;
        if (w != world) { clear(); world = w; }
        // only from your own eyes: third person and spectating look from somewhere else
        if (w == null || me == null || mc.getRenderViewEntity() != me || mc.gameSettings.thirdPersonView != 0 || mc.thePlayer.isSpectator()) { clear(); return; }
        run(Long.MAX_VALUE);                                                         // whatever the frames left of the last pass
        tick++;
        x = me.posX; y = me.posY + me.getEyeHeight(); z = me.posZ;
        if (opaque(floor(x), floor(y), floor(z))) { clear(); return; }              // inside a block
        double mx = me.posX - me.prevPosX, my = me.posY - me.prevPosY, mz = me.posZ - me.prevPosZ;
        double m2 = mx * mx + my * my + mz * mz;
        ahead = m2 > 0.0025 && m2 < 16;
        ax = x + mx * 3; ay = y + my * 3; az = z + mz * 3;
        if (ahead && opaque(floor(ax), floor(ay), floor(az))) { ax = x + mx; ay = y; az = z + mz; }

        if (tick % 100 == 0) for (Iterator<Entity> i = HIDDEN.iterator(); i.hasNext(); ) if (i.next().isDead) i.remove();
        List<Entity> all = w.loadedEntityList;
        PASS.clear();
        at = 0;
        for (int i = 0, n = all.size(); i < n; i++) {
            Entity e = all.get(i);
            if (e != me && ((tick + e.getEntityId()) % 5 == 0 || HIDDEN.contains(e))) PASS.add(e);
        }
        if (!spread) run(Long.MAX_VALUE);
    }

    /** Once a frame: a little more of the pass. */
    public static void frame() {
        if (at < PASS.size() && Minecraft.getMinecraft().theWorld == world) run(SLICE);
    }

    private static void run(long budget) {
        int n = PASS.size();
        if (at >= n) return;
        chunk = null;                                                                 // may have been unloaded since the last slice
        long start = System.nanoTime();
        while (at < n) {
            Entity e = PASS.get(at++);
            boolean was = HIDDEN.contains(e), now = canHide(e) && covered(e, x, y, z) && (!ahead || covered(e, ax, ay, az));
            if (now != was) { if (now) HIDDEN.add(e); else HIDDEN.remove(e); }
            if (System.nanoTime() - start > budget) return;
        }
    }

    private static boolean canHide(Entity e) {
        return !e.isDead && !e.ignoreFrustumCheck && e.ridingEntity == null && e.riddenByEntity == null && !(e instanceof EntityDragon);
    }

    /** True when no ray from the eye reaches the entity's (grown) outline. */
    private static boolean covered(Entity e, double ex, double ey, double ez) {
        AxisAlignedBB b = e.getEntityBoundingBox();
        double w = Math.max(b.maxX - b.minX, b.maxZ - b.minZ) + 2 * GROW, cx = e.posX, cz = e.posZ;
        double y0 = b.minY - 0.25, h = b.maxY - b.minY + 0.5;
        if (e instanceof EntityArmorStand) h = Math.max(h, 2.6);                      // markers have no box; the model and its text do
        double dx = cx - ex, dz = cz - ez, d = Math.sqrt(dx * dx + dz * dz);
        if (d > MAX || d < 1.5 + w / 2) return false;                                // right next to you: always draw
        double sx = -dz / d, sz = dx / d;                                             // sideways, as seen from the eye
        int cols = e instanceof EntityPlayer || w > 2 ? 5 : 3, rows = Math.max(3, Math.min(9, (int) Math.ceil(h / 0.5) + 1));
        for (int r = 0; r < rows; r++) {
            double ty = y0 + h * r / (rows - 1);
            for (int c = 0; c < cols; c++) {
                double s = w * (c / (double) (cols - 1) - 0.5);
                if (clear(ex, ey, ez, cx + sx * s, ty, cz + sz * s)) return false;
            }
        }
        return true;
    }

    /** Walks the blocks from the eye to the point; false at the first solid one. */
    private static boolean clear(double x, double y, double z, double tx, double ty, double tz) {
        int bx = floor(x), by = floor(y), bz = floor(z), ex = floor(tx), ey = floor(ty), ez = floor(tz);
        double dx = tx - x, dy = ty - y, dz = tz - z;
        int stepX = dx > 0 ? 1 : -1, stepY = dy > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        double lx = dx == 0 ? 1e9 : Math.abs(1 / dx), ly = dy == 0 ? 1e9 : Math.abs(1 / dy), lz = dz == 0 ? 1e9 : Math.abs(1 / dz);
        double nx = dx == 0 ? 1e9 : (dx > 0 ? bx + 1 - x : x - bx) * lx, ny = dy == 0 ? 1e9 : (dy > 0 ? by + 1 - y : y - by) * ly,
                nz = dz == 0 ? 1e9 : (dz > 0 ? bz + 1 - z : z - bz) * lz;
        for (int left = Math.abs(ex - bx) + Math.abs(ey - by) + Math.abs(ez - bz); left > 0; left--) {
            if (nx < ny && nx < nz) { bx += stepX; nx += lx; }
            else if (ny < nz) { by += stepY; ny += ly; }
            else { bz += stepZ; nz += lz; }
            if (opaque(bx, by, bz)) return false;
        }
        return true;
    }

    private static boolean opaque(int x, int y, int z) {
        if (y < 0 || y > 255) return false;
        int cx = x >> 4, cz = z >> 4;
        if (chunk == null || cx != chunkX || cz != chunkZ) { chunk = world.getChunkFromChunkCoords(cx, cz); chunkX = cx; chunkZ = cz; }
        ExtendedBlockStorage s = chunk.getBlockStorageArray()[y >> 4];
        return s != null && s.getBlockByExtId(x & 15, y & 15, z & 15).isOpaqueCube();
    }

    private static int floor(double d) { int i = (int) d; return d < i ? i - 1 : i; }
}
