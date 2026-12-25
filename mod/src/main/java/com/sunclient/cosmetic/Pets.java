package com.sunclient.cosmetic;

import com.sunclient.util.Cosmetics;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pets in the world: every Sun Client player who wears one gets a small sidekick that trots after them, steps and
 * hops up blocks, falls, swims, teleports back when left far behind, looks at its owner when it sits still, and plays
 * pet emotes. Purely client side and visual: pets have no hitbox and don't touch the world.
 */
public final class Pets {
    private Pets() {}

    private static final float W = 0.25f, H = 0.55f;   // half width, height of the pet's box
    private static final ResourceLocation SHADOW = new ResourceLocation("textures/misc/shadow.png");

    static final class State {
        Cosmetic pet;
        double x, y, z, px, py, pz, vx, vy, vz;
        float yaw, prevYaw, walk, prevWalk, walkAmt, prevWalkAmt, headYaw, hop, prevHop;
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

    private static final Map<Integer, State> STATES = new HashMap<Integer, State>();

    /** Your pet, or the pet another player shows (needs their SunNet look), or null. */
    public static Cosmetic petOf(EntityPlayer p) {
        Minecraft mc = Minecraft.getMinecraft();
        if (p == mc.thePlayer) return Catalog.worn(Slot.PET);
        Fit f = Cosmetics.fitOf(p.getName());
        return f == null ? null : f.get(Slot.PET);
    }

    /** Plays a pet emote (its style 0..4) on your pet, and tells nearby Sun Client players. */
    public static boolean emote(int style) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return false;
        State s = STATES.get(mc.thePlayer.getEntityId());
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
        Minecraft mc = Minecraft.getMinecraft();
        return mc.thePlayer != null ? STATES.containsKey(mc.thePlayer.getEntityId()) : Catalog.worn(Slot.PET) != null;
    }

    // ------------------------------------------------------------------ simulation (client tick)

    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) { STATES.clear(); return; }
        Set<Integer> seen = new HashSet<Integer>();
        for (EntityPlayer p : mc.theWorld.playerEntities) {
            if (p.isInvisible() || p.isPlayerSleeping() || p.isSpectator()) continue;
            if (p != mc.thePlayer && p.getDistanceSqToEntity(mc.thePlayer) > 64 * 64) continue;
            Cosmetic pet = petOf(p);
            if (pet == null) continue;
            seen.add(p.getEntityId());
            State s = STATES.get(p.getEntityId());
            if (s == null || s.pet != pet) {
                State n = new State();
                n.pet = pet;
                n.seed = p.getEntityId() * 7919;
                if (s != null) { n.x = s.x; n.y = s.y; n.z = s.z; n.yaw = s.yaw; }
                else place(n, p);
                n.px = n.x; n.py = n.y; n.pz = n.z; n.prevYaw = n.yaw;
                s = n;
                STATES.put(p.getEntityId(), s);
            }
            step(s, p);
        }
        STATES.keySet().retainAll(seen);
    }

    /** Where the pet stands relative to its owner: behind and to the right. */
    /** Does this player wear wings? Flying pets then hover further out, clear of the feathers. */
    private static boolean winged(EntityPlayer p) {
        if (p == Minecraft.getMinecraft().thePlayer) return Catalog.worn(Slot.WINGS) != null;
        Fit f = Cosmetics.fitOf(p.getName());
        return f != null && f.get(Slot.WINGS) != null;
    }

    private static double[] spot(EntityPlayer p, int seed, boolean wide) {
        float yaw = (float) Math.toRadians(p.renderYawOffset);
        double side = (seed & 1) == 0 ? 0.9 : -0.9, back = 1.1;
        if (wide) { side *= 2.1; back = 0.7; }
        double dx = -MathHelper.sin(yaw) * -back + MathHelper.cos(yaw) * side;
        double dz = MathHelper.cos(yaw) * -back + MathHelper.sin(yaw) * side;
        return new double[]{p.posX + dx, p.posY, p.posZ + dz};
    }

    private static void place(State s, EntityPlayer p) {
        double[] t = spot(p, s.seed, flies(s) && winged(p));
        s.x = t[0]; s.y = t[1]; s.z = t[2];
        // drop onto the ground near the spot (or stay at the owner's feet if that is inside a wall)
        if (!free(s.x, s.y, s.z)) { s.x = p.posX; s.y = p.posY; s.z = p.posZ; }
        s.yaw = p.renderYawOffset;
        s.vx = s.vy = s.vz = 0;
    }

    private static boolean flies(State s) { return s.pet.style == Catalog.PET_DRAGON; }

    private static AxisAlignedBB box(double x, double y, double z) {
        return new AxisAlignedBB(x - W, y, z - W, x + W, y + H, z + W);
    }

    private static boolean free(double x, double y, double z) {
        return Minecraft.getMinecraft().theWorld.getCollisionBoxes(box(x, y, z)).isEmpty();
    }

    private static final PetPath.World WORLD = new PetPath.World() {
        public boolean floor(double x, double y, double z) {
            return !Minecraft.getMinecraft().theWorld.getCollisionBoxes(new AxisAlignedBB(x - 0.15, y - 0.2, z - 0.15, x + 0.15, y - 0.01, z + 0.15)).isEmpty();
        }
        public boolean free(double x, double y, double z) { return Pets.free(x, y, z); }
    };

    /** Emotes: stand still while one plays (the owner walking off ends it). */
    private static void playEmote(State s, double toOwner) {
        Minecraft mc = Minecraft.getMinecraft();
        if (s.emote >= 0) {
            s.emoteT += 0.05f;
            if (s.emoteT > PetModel.emoteLength(s.emote) || toOwner > 6) s.emote = -1;
            else if (s.emote == 4 && ((int) (s.emoteT * 20)) % 6 == 0)
                mc.theWorld.spawnParticle(EnumParticleTypes.HEART, s.x + (Math.random() - 0.5) * 0.6, s.y + 0.6, s.z + (Math.random() - 0.5) * 0.6, 0, 0.05, 0);
            else if (s.emote == 3 && ((int) (s.emoteT * 20)) % 30 == 0)
                mc.theWorld.spawnParticle(EnumParticleTypes.NOTE, s.x, s.y + 0.5, s.z, 0.6, 0, 0);
        }
    }

    /** Every pet but the dragon: walks the blocks its owner walked (PetPath), one behind. */
    private static void follow(State s, EntityPlayer owner) {
        PetPath p = s.path;
        p.x = s.x; p.y = s.y; p.z = s.z;
        p.ownerYaw = owner.renderYawOffset;
        double toOwner = Math.sqrt(sq(owner.posX - s.x) + sq(owner.posY - s.y) + sq(owner.posZ - s.z));
        playEmote(s, toOwner);
        p.tick(WORLD, owner.posX, owner.posY, owner.posZ, owner.onGround, owner.isInWater(), s.emote >= 0 || s.deadFor > 0);
        s.x = p.x; s.y = p.y; s.z = p.z;
        s.inWater = false; s.onGround = !p.hopping; s.stuck = 0;
        s.hop = p.hopping ? Math.max(0.01f, p.hopT) : 0;
        if (p.snapped) { s.px = s.x; s.py = s.y; s.pz = s.z; s.size = s.prevSize = 0; if (toOwner > 14) s.emote = -1; }
        if (p.moving) { s.idle = 0; s.yaw = approach(s.yaw, (float) (Math.toDegrees(Math.atan2(p.dirZ, p.dirX)) - 90), 0.4f, 32); }
        else if (++s.idle > 10 && s.emote < 0 && sq(owner.posX - s.x) + sq(owner.posZ - s.z) > 0.2)
            s.yaw = approach(s.yaw, (float) (Math.toDegrees(Math.atan2(owner.posZ - s.z, owner.posX - s.x)) - 90), 0.16f, 9);
        gait(s);
    }

    /** Walk-cycle phase and strength from how far the pet moved this tick. */
    private static void gait(State s) {
        double moved = Math.sqrt(sq(s.x - s.px) + sq(s.z - s.pz));
        s.walk += (float) moved * (s.pet.style == Catalog.PET_PENGUIN ? 14 : 11);
        s.walkAmt += (Math.min(1, (float) moved * 6) - s.walkAmt) * 0.35f;
    }

    private static void step(State s, EntityPlayer owner) {
        Minecraft mc = Minecraft.getMinecraft();
        s.px = s.x; s.py = s.y; s.pz = s.z; s.prevYaw = s.yaw; s.prevWalk = s.walk; s.prevWalkAmt = s.walkAmt; s.prevHop = s.hop; s.prevLook = s.look; s.prevSize = s.size;
        s.deadFor = owner.getHealth() <= 0 || owner.deathTime > 0 ? s.deadFor + 1 : 0;
        s.size += ((s.deadFor > 9 ? 0 : 1) - s.size) * (s.deadFor > 9 ? 0.45f : 0.3f);
        s.look += ((s.idle > 10 && s.emote < 0 ? 1 : 0) - s.look) * 0.2f;
        if (!flies(s)) { follow(s, owner); return; }

        boolean wide = winged(owner);
        double[] t = spot(owner, s.seed, wide);
        double dx = t[0] - s.x, dz = t[2] - s.z, dy = t[1] - s.y;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double toOwner = Math.sqrt(sq(owner.posX - s.x) + sq(owner.posY - s.y) + sq(owner.posZ - s.z));

        // too far, a different height for long, or stuck behind something: hop back next to the owner
        if (toOwner > 14 || Math.abs(dy) > 6 || s.stuck > 60) { place(s, owner); s.px = s.x; s.py = s.y; s.pz = s.z; s.stuck = 0; s.emote = -1; s.size = s.prevSize = 0; return; }

        playEmote(s, toOwner);

        boolean moving = s.emote < 0 && s.deadFor == 0 && flat > 0.3;
        double speed = 0;
        if (moving) {
            speed = Math.min(0.9, (flat - 0.3) * 0.2);
            if (s.inWater) speed *= 0.6;
            double ax = dx / flat * speed, az = dz / flat * speed;
            s.vx += (ax - s.vx) * 0.35;
            s.vz += (az - s.vz) * 0.35;
            float want = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
            if (flat > 0.6) s.yaw = approach(s.yaw, want, 0.3f, 24);
            s.idle = 0;
        } else {
            s.vx *= 0.65; s.vz *= 0.65;
            s.idle++;
            // look at the owner when sitting still
            if (s.emote < 0 && s.idle > 10) {
                float want = (float) (Math.toDegrees(Math.atan2(owner.posZ - s.z, owner.posX - s.x)) - 90);
                s.yaw = approach(s.yaw, want, 0.16f, 9);
            }
        }

        // vertical: gravity, swimming, or flying for the dragon
        s.inWater = mc.theWorld.isMaterialInBB(box(s.x, s.y, s.z).contract(0.05, 0.1, 0.05), Material.water);
        if (flies(s)) {
            double goal = t[1] + (wide ? 1.35 : 1.0) + Math.sin(System.currentTimeMillis() / 600.0 + s.seed) * 0.15;
            s.vy += (goal - s.y) * 0.06 - s.vy * 0.25;
        } else if (s.inWater) {
            s.vy = s.vy * 0.8 + 0.035;
        } else {
            s.vy = (s.vy - 0.08) * 0.98;
        }

        // move with collisions, Y first, then X and Z; blocked sideways on the ground = jump (climbs one block)
        double mx = s.vx, my = s.vy, mz = s.vz;
        double oy = s.y;
        my = clip(s, 0, my, 0);
        s.y += my;
        boolean landed = s.vy < 0 && my > s.vy + 1e-6;
        if (my != s.vy) s.vy = 0;
        s.onGround = landed || (s.vy == 0 && !free(s.x, s.y - 0.05, s.z));
        double cx = clip(s, mx, 0, 0);
        s.x += cx;
        double cz = clip(s, 0, 0, mz);
        s.z += cz;
        boolean blocked = Math.abs(cx - mx) > 1e-4 || Math.abs(cz - mz) > 1e-4;
        if (blocked && moving) {
            // a step up to half a block is walked straight up, a full block gets a hop
            if (free(s.x + mx, s.y + 0.6, s.z + mz) && s.onGround && stepHeight(s, mx, mz) <= 0.6) {
                s.y += stepHeight(s, mx, mz);
            } else if ((s.onGround || s.inWater) && free(s.x, s.y + 1.2, s.z)) {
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

    /** How far up the ground is in front of the pet (up to 0.6), for stairs and slabs. */
    private static double stepHeight(State s, double mx, double mz) {
        for (double h = 0.125; h <= 0.6; h += 0.125) if (free(s.x + mx, s.y + h, s.z + mz)) return h;
        return 1;
    }

    /** Clips a move against the blocks around the pet (one axis at a time). */
    private static double clip(State s, double mx, double my, double mz) {
        AxisAlignedBB b = box(s.x, s.y, s.z);
        List<AxisAlignedBB> hits = Minecraft.getMinecraft().theWorld.getCollisionBoxes(b.addCoord(mx, my, mz));
        if (my != 0) { for (AxisAlignedBB h : hits) my = h.calculateYOffset(b, my); return my; }
        if (mx != 0) { for (AxisAlignedBB h : hits) mx = h.calculateXOffset(b, mx); return mx; }
        for (AxisAlignedBB h : hits) mz = h.calculateZOffset(b, mz);
        return mz;
    }

    /** Turns a towards b: quickly when far off, softly at the end. */
    private static float approach(float a, float b, float ease, float max) {
        float d = MathHelper.wrapAngleTo180_float(b - a);
        return a + Math.max(-max, Math.min(max, d * ease));
    }

    private static double sq(double v) { return v * v; }

    // ------------------------------------------------------------------ drawing (RenderWorldLastEvent)

    public static void render(float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        if (STATES.isEmpty() || mc.theWorld == null || com.sunclient.rewind.ReplayScreen.hiding()) return;
        Entity view = mc.getRenderViewEntity();
        if (view == null) return;
        double vx = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double vy = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
        double vz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        boolean firstPerson = mc.gameSettings.thirdPersonView == 0;

        GlStateManager.pushMatrix();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        RenderHelper.enableStandardItemLighting();
        mc.entityRenderer.enableLightmap();
        for (State s : STATES.values()) {
            double x = s.px + (s.x - s.px) * partial - vx, y = s.py + (s.y - s.py) * partial - vy, z = s.pz + (s.z - s.pz) * partial - vz;
            if (x * x + y * y + z * z > 48 * 48) continue;
            if (firstPerson && x * x + z * z < 0.09 && Math.abs(y + view.getEyeHeight()) < 0.6) continue;   // inside your head
            int light = mc.theWorld.getCombinedLight(new BlockPos(s.x, s.y + 0.3, s.z), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
            GlStateManager.color(1, 1, 1, 1);
            float yaw = s.prevYaw + MathHelper.wrapAngleTo180_float(s.yaw - s.prevYaw) * partial;
            PetModel.Anim a = new PetModel.Anim();
            a.walk = s.prevWalk + (s.walk - s.prevWalk) * partial;
            a.walkAmt = s.prevWalkAmt + (s.walkAmt - s.prevWalkAmt) * partial;
            a.time = (mc.theWorld.getTotalWorldTime() + partial) / 20f + (s.seed % 100) * 0.13f;
            a.emote = s.emote;
            a.emoteT = s.emoteT + (s.emote >= 0 ? partial * 0.05f : 0);
            a.hop = s.hop > 0 ? s.prevHop < s.hop ? s.prevHop + (s.hop - s.prevHop) * partial : s.hop : s.prevHop > 0 ? s.prevHop + (1 - s.prevHop) * partial : 0;
            a.size = s.prevSize + (s.size - s.prevSize) * partial;
            a.fly = flies(s) ? 1 : 0;
            a.headPitch = -12 * (s.prevLook + (s.look - s.prevLook) * partial);
            if (a.size < 0.02f) continue;
            draw(s.pet, a, x, y, z, yaw);
            if ((!flies(s) || s.onGround) && a.size > 0.7f) shadow(x, y, z);
        }
        mc.entityRenderer.disableLightmap();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
    }

    /** Draws a pet with its feet at (x, y, z) relative to the camera, facing {@code yaw}. Also used by the lobby. */
    public static void draw(Cosmetic pet, PetModel.Anim a, double x, double y, double z, float yaw) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(180 - yaw, 0, 1, 0);
        GlStateManager.scale(-a.size, -a.size, a.size);
        GlStateManager.translate(0, -1.501f, 0);
        GlStateManager.disableCull();
        PetModel.of(pet.style).render(pet, a);
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }

    private static void shadow(double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.getTextureManager().bindTexture(SHADOW);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(770, 771);
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        float r = 0.32f;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        double gy = y + 0.015;
        w.pos(x - r, gy, z - r).tex(0, 0).color(1f, 1f, 1f, 0.55f).endVertex();
        w.pos(x - r, gy, z + r).tex(0, 1).color(1f, 1f, 1f, 0.55f).endVertex();
        w.pos(x + r, gy, z + r).tex(1, 1).color(1f, 1f, 1f, 0.55f).endVertex();
        w.pos(x + r, gy, z - r).tex(1, 0).color(1f, 1f, 1f, 0.55f).endVertex();
        t.draw();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
    }
}
