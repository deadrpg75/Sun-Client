package com.sunclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.util.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Pets in the world (same as 1.8.9's): every Sun Client player who wears one gets a small sidekick that trots after
 * them, steps and hops up blocks, falls, swims, teleports back when left far behind, looks at its owner when it sits
 * still, and plays pet emotes. Client side and visual only: no hitbox, never touches the world. Drawn with its owner
 * (LivingEntityRendererMixin), so it uses the owner's light.
 */
public final class Pets {
    private Pets() {}

    private static final float W = 0.25f, H = 0.55f;
    private static final ResourceLocation SHADOW = ResourceLocation.withDefaultNamespace("textures/misc/shadow.png");

    static final class State {
        Cosmetic pet;
        double x, y, z, px, py, pz, vx, vy, vz;
        float yaw, prevYaw, walk, prevWalk, walkAmt, prevWalkAmt, hop, prevHop;
        /** Looking up at the owner (0..1) and how big it is drawn (it grows in, and shrinks away with a dead owner). */
        float look, prevLook, size, prevSize;
        int deadFor;
        boolean onGround, inWater;
        int stuck, idle;
        int emote = -1;
        float emoteT;
        int seed;
        final PetPath path = new PetPath();
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /** Your pet, or the pet another player shows (needs their SunNet look), or null. */
    public static Cosmetic petOf(Player p) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player) return Catalog.worn(Slot.PET);
        Fit f = Cosmetics.fitOf(p.getGameProfile().name());
        return f == null ? null : f.get(Slot.PET);
    }

    /** Plays a pet emote (its style 0..4) on your pet. */
    public static boolean emote(int style) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        State s = STATES.get(mc.player.getId());
        if (s == null) return false;
        s.emote = style;
        s.emoteT = 0;
        com.sunclient.emote.EmoteSync.sendPet(style);
        return true;
    }

    /** Another player's pet started an emote (from EmoteSync). */
    public static void remoteEmote(int entityId, int style) {
        State s = STATES.get(entityId);
        if (s != null) { s.emote = style; s.emoteT = 0; }
    }

    public static boolean hasPet() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? STATES.containsKey(mc.player.getId()) : Catalog.worn(Slot.PET) != null;
    }

    // ------------------------------------------------------------------ simulation (client tick)

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { STATES.clear(); return; }
        Set<Integer> seen = new HashSet<>();
        for (Player p : mc.level.players()) {
            if (p.isInvisible() || p.isSleeping() || p.isSpectator()) continue;
            if (p != mc.player && p.distanceToSqr(mc.player) > 64 * 64) continue;
            Cosmetic pet = petOf(p);
            if (pet == null) continue;
            seen.add(p.getId());
            State s = STATES.get(p.getId());
            if (s == null || s.pet != pet) {
                State n = new State();
                n.pet = pet;
                n.seed = p.getId() * 7919;
                if (s != null) { n.x = s.x; n.y = s.y; n.z = s.z; n.yaw = s.yaw; }
                else place(mc.level, n, p);
                n.px = n.x; n.py = n.y; n.pz = n.z; n.prevYaw = n.yaw;
                s = n;
                STATES.put(p.getId(), s);
            }
            step(mc.level, s, p);
        }
        STATES.keySet().retainAll(seen);
    }

    /** Does this player wear wings? Flying pets then hover further out, clear of the feathers. */
    private static boolean winged(Player p) {
        if (p == Minecraft.getInstance().player) return Catalog.worn(Slot.WINGS) != null;
        Fit f = Cosmetics.fitOf(p.getGameProfile().name());
        return f != null && f.get(Slot.WINGS) != null;
    }

    private static double[] spot(Player p, int seed, boolean wide) {
        float yaw = (float) Math.toRadians(p.yBodyRot);
        double side = (seed & 1) == 0 ? 0.9 : -0.9, back = 1.1;
        if (wide) { side *= 2.1; back = 0.7; }
        double dx = -Mth.sin(yaw) * -back + Mth.cos(yaw) * side;
        double dz = Mth.cos(yaw) * -back + Mth.sin(yaw) * side;
        return new double[]{p.getX() + dx, p.getY(), p.getZ() + dz};
    }

    private static void place(Level w, State s, Player p) {
        double[] t = spot(p, s.seed, flies(s) && winged(p));
        s.x = t[0]; s.y = t[1]; s.z = t[2];
        if (!free(w, s.x, s.y, s.z)) { s.x = p.getX(); s.y = p.getY(); s.z = p.getZ(); }
        s.yaw = p.yBodyRot;
        s.vx = s.vy = s.vz = 0;
    }

    private static boolean flies(State s) { return s.pet.style == Catalog.PET_DRAGON; }

    private static AABB box(double x, double y, double z) { return new AABB(x - W, y, z - W, x + W, y + H, z + W); }

    private static boolean free(Level w, double x, double y, double z) { return w.noCollision(box(x, y, z)); }

    private static boolean water(Level w, AABB b) {
        for (BlockPos p : BlockPos.betweenClosed(Mth.floor(b.minX), Mth.floor(b.minY), Mth.floor(b.minZ), Mth.floor(b.maxX), Mth.floor(b.maxY), Mth.floor(b.maxZ)))
            if (w.getFluidState(p).is(FluidTags.WATER)) return true;
        return false;
    }

    private static PetPath.World world(Level w) {
        return new PetPath.World() {
            public boolean floor(double x, double y, double z) {
                return w.getBlockCollisions(null, new AABB(x - 0.15, y - 0.2, z - 0.15, x + 0.15, y - 0.01, z + 0.15)).iterator().hasNext();
            }
            public boolean free(double x, double y, double z) { return Pets.free(w, x, y, z); }
        };
    }

    /** Emotes: stand still while one plays (the owner walking off ends it). */
    private static void playEmote(Level w, State s, double toOwner) {
        if (s.emote >= 0) {
            s.emoteT += 0.05f;
            if (s.emoteT > PetModel.emoteLength(s.emote) || toOwner > 6) s.emote = -1;
            else if (s.emote == 4 && ((int) (s.emoteT * 20)) % 6 == 0)
                w.addParticle(ParticleTypes.HEART, s.x + (Math.random() - 0.5) * 0.6, s.y + 0.6, s.z + (Math.random() - 0.5) * 0.6, 0, 0.05, 0);
            else if (s.emote == 3 && ((int) (s.emoteT * 20)) % 30 == 0)
                w.addParticle(ParticleTypes.NOTE, s.x, s.y + 0.5, s.z, 0.6, 0, 0);
        }
    }

    /** Every pet but the dragon: walks the blocks its owner walked (PetPath), one behind. */
    private static void follow(Level w, State s, Player owner) {
        PetPath p = s.path;
        p.x = s.x; p.y = s.y; p.z = s.z;
        p.ownerYaw = owner.yBodyRot;
        double toOwner = Math.sqrt(sq(owner.getX() - s.x) + sq(owner.getY() - s.y) + sq(owner.getZ() - s.z));
        playEmote(w, s, toOwner);
        p.tick(world(w), owner.getX(), owner.getY(), owner.getZ(), owner.onGround(), owner.isInWater(), s.emote >= 0 || s.deadFor > 0);
        s.x = p.x; s.y = p.y; s.z = p.z;
        s.inWater = false; s.onGround = !p.hopping; s.stuck = 0;
        s.hop = p.hopping ? Math.max(0.01f, p.hopT) : 0;
        if (p.snapped) { s.px = s.x; s.py = s.y; s.pz = s.z; s.size = s.prevSize = 0; if (toOwner > 14) s.emote = -1; }
        if (p.moving) { s.idle = 0; s.yaw = approach(s.yaw, (float) (Math.toDegrees(Math.atan2(p.dirZ, p.dirX)) - 90), 0.4f, 32); }
        else if (++s.idle > 10 && s.emote < 0 && sq(owner.getX() - s.x) + sq(owner.getZ() - s.z) > 0.2)
            s.yaw = approach(s.yaw, (float) (Math.toDegrees(Math.atan2(owner.getZ() - s.z, owner.getX() - s.x)) - 90), 0.16f, 9);
        gait(s);
    }

    /** Walk-cycle phase and strength from how far the pet moved this tick. */
    private static void gait(State s) {
        double moved = Math.sqrt(sq(s.x - s.px) + sq(s.z - s.pz));
        s.walk += (float) moved * (s.pet.style == Catalog.PET_PENGUIN ? 14 : 11);
        s.walkAmt += (Math.min(1, (float) moved * 6) - s.walkAmt) * 0.35f;
    }

    private static void step(Level w, State s, Player owner) {
        s.px = s.x; s.py = s.y; s.pz = s.z; s.prevYaw = s.yaw; s.prevWalk = s.walk; s.prevWalkAmt = s.walkAmt; s.prevHop = s.hop; s.prevLook = s.look; s.prevSize = s.size;
        s.deadFor = owner.getHealth() <= 0 || owner.deathTime > 0 ? s.deadFor + 1 : 0;
        s.size += ((s.deadFor > 9 ? 0 : 1) - s.size) * (s.deadFor > 9 ? 0.45f : 0.3f);
        s.look += ((s.idle > 10 && s.emote < 0 ? 1 : 0) - s.look) * 0.2f;
        if (!flies(s)) { follow(w, s, owner); return; }

        boolean wide = winged(owner);
        double[] t = spot(owner, s.seed, wide);
        double dx = t[0] - s.x, dz = t[2] - s.z, dy = t[1] - s.y;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double toOwner = Math.sqrt(sq(owner.getX() - s.x) + sq(owner.getY() - s.y) + sq(owner.getZ() - s.z));

        if (toOwner > 14 || Math.abs(dy) > 6 || s.stuck > 60) { place(w, s, owner); s.px = s.x; s.py = s.y; s.pz = s.z; s.stuck = 0; s.emote = -1; s.size = s.prevSize = 0; return; }

        playEmote(w, s, toOwner);

        boolean moving = s.emote < 0 && s.deadFor == 0 && flat > 0.3;
        if (moving) {
            double speed = Math.min(0.9, (flat - 0.3) * 0.2);
            if (s.inWater) speed *= 0.6;
            double ax = dx / flat * speed, az = dz / flat * speed;
            s.vx += (ax - s.vx) * 0.35;
            s.vz += (az - s.vz) * 0.35;
            if (flat > 0.6) s.yaw = approach(s.yaw, (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90), 0.3f, 24);
            s.idle = 0;
        } else {
            s.vx *= 0.65; s.vz *= 0.65;
            s.idle++;
            if (s.emote < 0 && s.idle > 10)
                s.yaw = approach(s.yaw, (float) (Math.toDegrees(Math.atan2(owner.getZ() - s.z, owner.getX() - s.x)) - 90), 0.16f, 9);
        }

        s.inWater = water(w, box(s.x, s.y, s.z).deflate(0.05, 0.1, 0.05));
        if (flies(s)) {
            double goal = t[1] + (wide ? 1.35 : 1.0) + Math.sin(System.currentTimeMillis() / 600.0 + s.seed) * 0.15;
            s.vy += (goal - s.y) * 0.06 - s.vy * 0.25;
        } else if (s.inWater) {
            s.vy = s.vy * 0.8 + 0.035;
        } else {
            s.vy = (s.vy - 0.08) * 0.98;
        }

        double mx = s.vx, my = s.vy, mz = s.vz;
        double oy = s.y;
        my = clip(w, s, Direction.Axis.Y, my);
        s.y += my;
        boolean landed = s.vy < 0 && my > s.vy + 1e-6;
        if (my != s.vy) s.vy = 0;
        s.onGround = landed || (s.vy == 0 && !free(w, s.x, s.y - 0.05, s.z));
        double cx = clip(w, s, Direction.Axis.X, mx);
        s.x += cx;
        double cz = clip(w, s, Direction.Axis.Z, mz);
        s.z += cz;
        boolean blocked = Math.abs(cx - mx) > 1e-4 || Math.abs(cz - mz) > 1e-4;
        if (blocked && moving) {
            double h = stepHeight(w, s, mx, mz);
            if (s.onGround && h <= 0.6) {
                s.y += h;
            } else if ((s.onGround || s.inWater) && free(w, s.x, s.y + 1.2, s.z)) {
                s.vy = s.inWater ? 0.3 : 0.44;
                s.hop = 0.01f;
            }
            s.stuck++;
        } else if (moving && flat > 1.2 && Math.abs(s.x - s.px) + Math.abs(s.z - s.pz) < 0.01) {
            s.stuck++;
        } else {
            s.stuck = Math.max(0, s.stuck - 2);
        }
        if (s.hop > 0) { s.hop += 0.12f; if (s.hop >= 1 || (s.onGround && s.hop > 0.3f)) s.hop = 0; }

        gait(s);
        if (oy != s.y && flies(s)) s.walkAmt *= 0.9f;
    }

    private static double stepHeight(Level w, State s, double mx, double mz) {
        for (double h = 0.125; h <= 0.6; h += 0.125) if (free(w, s.x + mx, s.y + h, s.z + mz)) return h;
        return 1;
    }

    private static double clip(Level w, State s, Direction.Axis axis, double d) {
        if (d == 0) return 0;
        AABB b = box(s.x, s.y, s.z);
        Iterable<VoxelShape> shapes = w.getBlockCollisions(null, b.expandTowards(
                axis == Direction.Axis.X ? d : 0, axis == Direction.Axis.Y ? d : 0, axis == Direction.Axis.Z ? d : 0));
        return Shapes.collide(axis, b, shapes, d);
    }

    /** Turns a towards b: quickly when far off, softly at the end. */
    private static float approach(float a, float b, float ease, float max) {
        float d = Mth.wrapDegrees(b - a);
        return a + Math.max(-max, Math.min(max, d * ease));
    }

    private static double sq(double v) { return v * v; }

    // ------------------------------------------------------------------ drawing

    /**
     * Draws the pet of the player with entity id {@code ownerId}; {@code pose} sits at the owner's render position
     * (ox, oy, oz) in world coordinates. Called while the owner is drawn.
     */
    public static void renderFor(int ownerId, double ox, double oy, double oz, PoseStack pose, GL.Sink sink, int light, float partial) {
        State s = STATES.get(ownerId);
        Minecraft mc = Minecraft.getInstance();
        if (s == null || mc.level == null) return;
        double x = s.px + (s.x - s.px) * partial - ox, y = s.py + (s.y - s.py) * partial - oy, z = s.pz + (s.z - s.pz) * partial - oz;
        var cam = mc.gameRenderer.getMainCamera();
        if (mc.options.getCameraType().isFirstPerson() && mc.player != null && ownerId == mc.player.getId()) {
            var cp = cam.position();
            double wx = x + ox - cp.x, wy = y + oy - cp.y, wz = z + oz - cp.z;
            if (wx * wx + wz * wz < 0.09 && Math.abs(wy) < 2) return;      // inside your head
        }
        float yaw = s.prevYaw + Mth.wrapDegrees(s.yaw - s.prevYaw) * partial;
        PetModel.Anim a = new PetModel.Anim();
        a.walk = s.prevWalk + (s.walk - s.prevWalk) * partial;
        a.walkAmt = s.prevWalkAmt + (s.walkAmt - s.prevWalkAmt) * partial;
        a.time = (mc.level.getGameTime() + partial) / 20f + (s.seed % 100) * 0.13f;
        a.emote = s.emote;
        a.emoteT = s.emoteT + (s.emote >= 0 ? partial * 0.05f : 0);
        a.hop = s.hop > 0 ? s.prevHop < s.hop ? s.prevHop + (s.hop - s.prevHop) * partial : s.hop : s.prevHop > 0 ? s.prevHop + (1 - s.prevHop) * partial : 0;
        a.size = s.prevSize + (s.size - s.prevSize) * partial;
        a.fly = flies(s) ? 1 : 0;
        a.headPitch = -12 * (s.prevLook + (s.look - s.prevLook) * partial);
        GL.begin(pose, sink, light, cam.rotation());
        try {
            GL.color(1, 1, 1, 1);
            if (a.size < 0.02f) return;
            draw(s.pet, a, x, y, z, yaw);
            if ((!flies(s) || s.onGround) && a.size > 0.7f) shadow(x, y, z);
        } finally {
            GL.end();
        }
    }

    /** Draws a pet with its feet at (x, y, z) in the current space, facing {@code yaw}. Also used by the previews. */
    public static void draw(Cosmetic pet, PetModel.Anim a, double x, double y, double z, float yaw) {
        GL.pushMatrix();
        GL.translate(x, y, z);
        GL.rotate(180 - yaw, 0, 1, 0);
        GL.scale(-a.size, -a.size, a.size);
        GL.translate(0, -1.501f, 0);
        PetModel.of(pet.style).render(pet, a);
        GL.popMatrix();
    }

    private static void shadow(final double x, final double y, final double z) {
        GL.bind(SHADOW);
        GL.disableLighting();
        GL.color(1, 1, 1, 0.55f);
        Mesh.now(new Mesh.Build() { public void build() {
            float r = 0.32f, gy = (float) y + 0.015f, fx = (float) x, fz = (float) z;
            Mesh.tile(0, 0, 1, 1);
            Mesh.quadUV(new float[]{fx - r, gy, fz - r}, new float[]{fx - r, gy, fz + r}, new float[]{fx + r, gy, fz + r}, new float[]{fx + r, gy, fz - r},
                    0, 0, 1, 1, 0xFFFFFFFF);
        } });
        GL.color(1, 1, 1, 1);
        GL.enableLighting();
    }
}
