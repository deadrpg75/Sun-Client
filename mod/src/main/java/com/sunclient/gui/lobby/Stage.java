package com.sunclient.gui.lobby;

import com.sunclient.emote.Emote;
import com.sunclient.gui.Theme;
import com.sunclient.util.Skins;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.Project;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The lobby world: a real 3D stage drawn in perspective over the Cherry Grove photo. Grass blocks (with petals,
 * flowers and tall grass) form the ground in front, fogged into the photo's colours so they meet it naturally;
 * characters stand on it as real player models lit by the scene, with props (a log, a bed) and the spawn-in
 * entrances (water bucket clutch, fall and respawn, UFO). {@link #project} maps a world point to GUI coordinates.
 */
public final class Stage {
    // camera: a little above the ground, looking slightly down at the main character at the origin
    static final float FOV = 34f, CAM_Y = 1.15f, CAM_Z = 11.6f, PITCH = 2f, BED_YAW = -25f;

    /** One character on the stage. */
    public static final class Actor {
        public String skin;           // account name for the skin; null = yours (SkinManager)
        public float x, z, yaw;
        public Looks.Pose pose = Looks.Pose.STAND;
        public String cape = "none";
        /** Everything else worn (wings, halo, headphones...), null = nothing; and the pet at their side. */
        public com.sunclient.cosmetic.Fit fit;
        public com.sunclient.cosmetic.Cosmetic pet;
        /** The pet's emote (style 0..4, -1 none), its time, and whether it repeats (previews). */
        public int petEmote = -1;
        public float petEmoteT;
        public boolean petEmoteLoop;
        public Emote emote;
        public float emoteT;
        public float headYaw, headPitch;
        // set while a spawn-in plays
        float dy, roll, alpha = 1, red, spin;
        boolean armsUp, hidden;
        /** Held in the right hand: 0 nothing, 1 water bucket, 2 empty bucket. */
        int item;
        /** Right arm reaching down to place / pick up water. */
        float reach;
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private float camX;
    private int groundList = -1;
    private String groundKey = "";
    private final List<float[]> particles = new ArrayList<float[]>();   // x, y, z, vx, vy, vz, age, life, kind
    private final Random rnd = new Random(7);
    private ModelPlayer wide, slim;
    private Wings wingModel;

    public void setCameraX(float x) { camX = x; }

    private float camY = CAM_Y, camZ = CAM_Z, fov = FOV, pitch = PITCH;
    private int[] view;

    /**
     * Draw into a part of the window (display pixels, origin bottom left) with its own camera, e.g. the preview
     * panel of the Solarium and the Sunmarket. Null = the whole window with the lobby camera.
     */
    public void setView(int[] viewport, float camY, float camZ, float fov, float pitch) {
        view = viewport;
        this.camY = camY; this.camZ = camZ; this.fov = fov; this.pitch = pitch;
    }

    // ------------------------------------------------------------------ scene light

    /** Light colour of the current scene: warm daylight, golden hour, dusk or blue hour. */
    static float[] light() {
        int v = com.sunclient.gui.Scenery.index();
        if (Theme.LIGHT) return v == 2 ? new float[]{0.97f, 0.95f, 0.98f} : new float[]{1f, 0.97f, 0.92f};
        switch (v) {
            case 0: return new float[]{1f, 0.86f, 0.74f};      // golden hour
            case 1: return new float[]{0.95f, 0.82f, 0.82f};   // dusk
            default: return new float[]{0.84f, 0.86f, 0.98f};  // blue hour: tinted, but you can still see the character
        }
    }

    /** For the lobby's mist band. */
    public static float[] hazeColor() { return haze(); }

    /** Haze the ground fades into (close to the photo's far colours). */
    static float[] haze() {
        int v = com.sunclient.gui.Scenery.index();
        if (Theme.LIGHT) return v == 2 ? new float[]{0.92f, 0.89f, 0.92f} : v == 1 ? new float[]{0.78f, 0.86f, 0.9f} : new float[]{0.9f, 0.84f, 0.86f};
        switch (v) {
            case 0: return new float[]{0.62f, 0.4f, 0.4f};
            case 1: return new float[]{0.42f, 0.3f, 0.4f};
            default: return new float[]{0.2f, 0.2f, 0.34f};
        }
    }

    // ------------------------------------------------------------------ frame

    /** Draws the stage over the whole screen. {@code spawn} plays at {@code spawnT} seconds on actors.get(0). */
    public void render(List<Actor> actors, Looks.Spawn spawn, float spawnT, float dt) {
        int dw = view != null ? view[2] : mc.displayWidth, dh = view != null ? view[3] : mc.displayHeight;
        if (view != null) GL11.glViewport(view[0], view[1], view[2], view[3]);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        Project.gluPerspective(fov, dw / (float) Math.max(1, dh), 0.05f, 120f);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.rotate(pitch, 1, 0, 0);
        GlStateManager.translate(-camX, -camY, -camZ);

        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.depthFunc(515);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager.disableLighting();
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(516, 0.1f);
        float[] h = haze();
        GlStateManager.disableFog();                      // everything crisp: no haze anywhere

        ground();
        Actor main = actors.isEmpty() ? null : actors.get(0);
        if (main != null) applySpawn(main, spawn, spawnT);
        for (Actor a : actors) props(a, a == main ? spawn : Looks.Spawn.NONE, spawnT, a == main);
        for (Actor a : actors) {
            if (a.petEmote < 0) continue;
            a.petEmoteT += dt;
            float len = com.sunclient.cosmetic.PetModel.emoteLength(a.petEmote);
            if (a.petEmoteT > len + (a.petEmoteLoop ? 0.8f : 0)) { if (a.petEmoteLoop) a.petEmoteT = 0; else a.petEmote = -1; }
        }
        for (Actor a : actors) player(a);
        if (main != null) spawnEffects(main, spawn, spawnT);
        tickParticles(dt);
        drawParticles();

        GlStateManager.disableFog();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        if (view != null) GL11.glViewport(0, 0, mc.displayWidth, mc.displayHeight);
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableTexture2D();
    }

    private static final FloatBuffer FOG = BufferUtils.createFloatBuffer(4);

    private void fog(boolean on, float[] c) { fog(on, c, 4.5f, 15f); }

    private void fog(boolean on, float[] c, float start, float end) {
        if (!on) { GlStateManager.disableFog(); return; }
        GlStateManager.enableFog();
        GlStateManager.setFog(GL11.GL_LINEAR);
        GlStateManager.setFogStart(start);
        GlStateManager.setFogEnd(end);
        FOG.clear();
        FOG.put(c[0]).put(c[1]).put(c[2]).put(1f).flip();
        GL11.glFog(GL11.GL_FOG_COLOR, FOG);
    }

    // ------------------------------------------------------------------ ground

    /** Grass blocks from the far edge to below the screen, with petals, flowers and tall grass; one display list. */
    private void ground() {
        float b = brightness();
        String key = Theme.name + com.sunclient.gui.Scenery.index() + b;
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GlStateManager.color(1, 1, 1, 1);
        if (groundList < 0 || !key.equals(groundKey)) {
            if (groundList < 0) groundList = GL11.glGenLists(1);
            GL11.glNewList(groundList, GL11.GL_COMPILE);
            buildGround(b);
            GL11.glEndList();
            groundKey = key;
        }
        GL11.glCallList(groundList);
        // the list changed GL state behind GlStateManager's back: make the next calls really happen
        GlStateManager.color(0.5f, 0.5f, 0.5f, 0.5f);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.disableTexture2D();
        GlStateManager.enableTexture2D();
    }

    private float brightness() {
        float[] l = light();
        return Math.max(0.45f, (l[0] + l[1] + l[2]) / 3f);
    }

    private void buildGround(float b) {
        BlockRendererDispatcher br = mc.getBlockRendererDispatcher();
        Random r = new Random(1201);
        IBlockState grass = Blocks.grass.getDefaultState();
        for (int z = -3; z <= 9; z++) {
            for (int x = -13; x <= 12; x++) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(x, -1, z);
                br.renderBlockBrightness(grass, b);
                GlStateManager.popMatrix();
                if (z == 9) {          // the front row: the dirt under it too, so the edge never shows a gap
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(x, -2, z);
                    br.renderBlockBrightness(Blocks.dirt.getDefaultState(), b * 0.8f);
                    GlStateManager.popMatrix();
                }
                // plants, away from where people stand (x -4..4 in the front three rows)
                boolean stage = x >= -4 && x <= 4 && z >= -2 && z <= 1;
                if (stage || z > 1) continue;                      // nothing tall in front of the camera
                float roll = r.nextFloat();
                IBlockState plant = null;
                if (roll < 0.22f) plant = Blocks.tallgrass.getDefaultState().withProperty(BlockTallGrass.TYPE, BlockTallGrass.EnumType.GRASS);
                else if (roll < 0.27f) plant = Blocks.red_flower.getDefaultState().withProperty(Blocks.red_flower.getTypeProperty(),
                        r.nextBoolean() ? BlockFlower.EnumFlowerType.PINK_TULIP : BlockFlower.EnumFlowerType.OXEYE_DAISY);
                else if (roll < 0.30f) plant = Blocks.red_flower.getDefaultState().withProperty(Blocks.red_flower.getTypeProperty(), BlockFlower.EnumFlowerType.ALLIUM);
                if (plant != null) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(x + (r.nextFloat() - 0.5f) * 0.3f, 0, z + (r.nextFloat() - 0.5f) * 0.3f);
                    br.renderBlockBrightness(plant, b);
                    GlStateManager.popMatrix();
                }
            }
        }
        // fallen cherry petals: tiny pink squares on the grass
        GlStateManager.disableTexture2D();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 2200; i++) {
            float px = -13 + r.nextFloat() * 26, pz = -3 + r.nextFloat() * 13, s = 0.035f + r.nextFloat() * 0.04f;
            int red = 240 + r.nextInt(15), g = 150 + r.nextInt(50), bl = 190 + r.nextInt(40);
            red = (int) (red * b); g = (int) (g * b); bl = (int) (bl * b);
            wr.pos(px, 0.004, pz).color(red, g, bl, 255).endVertex();
            wr.pos(px, 0.004, pz + s).color(red, g, bl, 255).endVertex();
            wr.pos(px + s * 1.3, 0.004, pz + s).color(red, g, bl, 255).endVertex();
            wr.pos(px + s * 1.3, 0.004, pz).color(red, g, bl, 255).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    // ------------------------------------------------------------------ props

    private void props(Actor main, Looks.Spawn spawn, float t, boolean isMain) {
        BlockRendererDispatcher br = mc.getBlockRendererDispatcher();
        float b = brightness();
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GlStateManager.color(1, 1, 1, 1);
        if (main.pose == Looks.Pose.LOG && !spawn.block) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(main.x - 0.5f, 0, main.z - 0.62f);
            br.renderBlockBrightness(Blocks.log.getDefaultState().withProperty(BlockLog.LOG_AXIS, BlockLog.EnumAxis.X), b);
            GlStateManager.translate(1, 0, 0);
            br.renderBlockBrightness(Blocks.log.getDefaultState().withProperty(BlockLog.LOG_AXIS, BlockLog.EnumAxis.X), b * 0.96f);
            GlStateManager.popMatrix();
        }
        if (main.pose == Looks.Pose.BED && !spawn.block) bed(main.x, main.z, BED_YAW, b);
        if (isMain && spawn == Looks.Spawn.RESPAWN && t >= 2.2f) bed(main.x + 1.9f, main.z - 1.2f, BED_YAW, b);
    }

    /**
     * A bed drawn from its own textures: two blocks in a straight line (foot at local x -1..0, head with the pillow
     * at 0..1), 9/16 high, centred on (cx, cz) and turned by yaw so its top and pillow face the camera.
     */
    private void bed(float cx, float cz, float yaw, float b) {
        TextureMap atlas = mc.getTextureMapBlocks();
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        TextureAtlasSprite feetTop = atlas.getAtlasSprite("minecraft:blocks/bed_feet_top"), headTop = atlas.getAtlasSprite("minecraft:blocks/bed_head_top"),
                feetSide = atlas.getAtlasSprite("minecraft:blocks/bed_feet_side"), headSide = atlas.getAtlasSprite("minecraft:blocks/bed_head_side"),
                feetEnd = atlas.getAtlasSprite("minecraft:blocks/bed_feet_end"), headEnd = atlas.getAtlasSprite("minecraft:blocks/bed_head_end"),
                planks = atlas.getAtlasSprite("minecraft:blocks/planks_oak");
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, 0, cz);
        GlStateManager.rotate(yaw, 0, 1, 0);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        float h = 0.5625f, v0 = 7 / 16f;
        int top = (int) (255 * b), sideZ = (int) (204 * b), sideX = (int) (153 * b), bot = (int) (128 * b);
        // tops: the pillow end of bed_head_top (texture top) at the head end, the blanket running on into the foot
        face(wr, headTop, 0, 1, -0.5f, 0.5f, h, top, true);
        face(wr, feetTop, -1, 0, -0.5f, 0.5f, h, top, false);
        // long sides (z = +0.5 toward the camera, z = -0.5 at the back): the lower 9/16 of the side textures
        sideZ(wr, headSide, 0, 1, 0.5f, h, v0, sideZ, false);
        sideZ(wr, feetSide, -1, 0, 0.5f, h, v0, sideZ, true);
        sideZ(wr, headSide, 0, 1, -0.5f, h, v0, sideZ, true);
        sideZ(wr, feetSide, -1, 0, -0.5f, h, v0, sideZ, false);
        // ends
        endX(wr, headEnd, 1, h, v0, sideX, true);
        endX(wr, feetEnd, -1, h, v0, sideX, false);
        // underside
        quad(wr, planks, -1, 0.002f, 0.5f, 1, 0.002f, 0.5f, 1, 0.002f, -0.5f, -1, 0.002f, -0.5f, 0, 0, 1, 1, bot);
        tess.draw();
        GlStateManager.popMatrix();
    }

    private static float u(TextureAtlasSprite s, float f) { return s.getMinU() + (s.getMaxU() - s.getMinU()) * f; }

    private static float v(TextureAtlasSprite s, float f) { return s.getMinV() + (s.getMaxV() - s.getMinV()) * f; }

    /** Top face over x0..x1; texture v runs along x (v = 0 at the head end when {@code head}). */
    private static void face(WorldRenderer wr, TextureAtlasSprite s, float x0, float x1, float z0, float z1, float y, int c, boolean head) {
        float vx1 = head ? 0 : 0, vx0 = 1;          // texture top (v 0) at x1 for both halves: pillow at +x, blanket continues toward -x
        wr.pos(x0, y, z1).tex(u(s, 0), v(s, vx0)).color(c, c, c, 255).endVertex();
        wr.pos(x1, y, z1).tex(u(s, 0), v(s, vx1)).color(c, c, c, 255).endVertex();
        wr.pos(x1, y, z0).tex(u(s, 1), v(s, vx1)).color(c, c, c, 255).endVertex();
        wr.pos(x0, y, z0).tex(u(s, 1), v(s, vx0)).color(c, c, c, 255).endVertex();
    }

    /** A long side at z (facing +z when z > 0), the bed part of the texture (v0..1) from y h down to 0. */
    private static void sideZ(WorldRenderer wr, TextureAtlasSprite s, float x0, float x1, float z, float h, float v0, int c, boolean flip) {
        float ua = flip ? 1 : 0, ub = flip ? 0 : 1;
        if (z > 0) {
            wr.pos(x0, 0, z).tex(u(s, ua), v(s, 1)).color(c, c, c, 255).endVertex();
            wr.pos(x1, 0, z).tex(u(s, ub), v(s, 1)).color(c, c, c, 255).endVertex();
            wr.pos(x1, h, z).tex(u(s, ub), v(s, v0)).color(c, c, c, 255).endVertex();
            wr.pos(x0, h, z).tex(u(s, ua), v(s, v0)).color(c, c, c, 255).endVertex();
        } else {
            wr.pos(x1, 0, z).tex(u(s, ub), v(s, 1)).color(c, c, c, 255).endVertex();
            wr.pos(x0, 0, z).tex(u(s, ua), v(s, 1)).color(c, c, c, 255).endVertex();
            wr.pos(x0, h, z).tex(u(s, ua), v(s, v0)).color(c, c, c, 255).endVertex();
            wr.pos(x1, h, z).tex(u(s, ub), v(s, v0)).color(c, c, c, 255).endVertex();
        }
    }

    /** An end at x (facing +x when {@code plus}). */
    private static void endX(WorldRenderer wr, TextureAtlasSprite s, float x, float h, float v0, int c, boolean plus) {
        float za = plus ? 0.5f : -0.5f, zb = plus ? -0.5f : 0.5f;
        wr.pos(x, 0, za).tex(u(s, 0), v(s, 1)).color(c, c, c, 255).endVertex();
        wr.pos(x, 0, zb).tex(u(s, 1), v(s, 1)).color(c, c, c, 255).endVertex();
        wr.pos(x, h, zb).tex(u(s, 1), v(s, v0)).color(c, c, c, 255).endVertex();
        wr.pos(x, h, za).tex(u(s, 0), v(s, v0)).color(c, c, c, 255).endVertex();
    }

    private static void quad(WorldRenderer wr, TextureAtlasSprite s, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float u0, float v0, float u1, float v1, int c) {
        wr.pos(ax, ay, az).tex(u(s, u0), v(s, v1)).color(c, c, c, 255).endVertex();
        wr.pos(bx, by, bz).tex(u(s, u1), v(s, v1)).color(c, c, c, 255).endVertex();
        wr.pos(cx, cy, cz).tex(u(s, u1), v(s, v0)).color(c, c, c, 255).endVertex();
        wr.pos(dx, dy, dz).tex(u(s, u0), v(s, v0)).color(c, c, c, 255).endVertex();
    }

    // ------------------------------------------------------------------ spawn-ins

    private void applySpawn(Actor a, Looks.Spawn s, float t) {
        a.dy = 0; a.roll = 0; a.alpha = 1; a.red = 0; a.spin = 0; a.armsUp = false; a.hidden = false; a.item = 0; a.reach = 0;
        if (s == Looks.Spawn.NONE || t >= s.length) return;
        switch (s) {
            case WATER: {
                // fall holding a water bucket, place it just before landing (bucket now empty), land in the water,
                // scoop it back up (water bucket again), then put the bucket away
                if (t < 0.95f) { float k = t / 0.95f; a.dy = 7.5f * (1 - k * k); }
                else if (t < 1.25f) { a.dy = -0.18f * (float) Math.sin((t - 0.95f) / 0.3f * Math.PI); }
                a.item = t < WATER_PLACE ? 1 : t < WATER_TAKE ? 2 : t < 1.95f ? 1 : 0;
                a.reach = bump(t, 0.55f, WATER_PLACE, 0.95f) + bump(t, 1.3f, WATER_TAKE, 1.65f);
                if (t < 0.95f) a.armsUp = true;
                break;
            }
            case RESPAWN: {
                if (t < 1.0f) { float k = t; a.dy = 8f * (1 - k * k); a.armsUp = true; }
                else if (t < 1.15f) { a.red = 1; }
                else if (t < 1.7f) { a.red = 1; a.roll = 90 * Math.min(1, (t - 1.15f) / 0.35f); }
                else if (t < 2.1f) { a.red = 1; a.roll = 90; a.alpha = 1 - (t - 1.7f) / 0.4f; }
                else if (t < 2.5f) { a.hidden = true; }
                else if (t < 2.9f) { a.alpha = (t - 2.5f) / 0.4f; }
                break;
            }
            case UFO: {
                if (t < 1.1f) a.hidden = true;
                else if (t < 2.4f) { float k = (t - 1.1f) / 1.3f; a.dy = 2.4f * (1 - k); a.alpha = Math.min(1, k * 2.5f); a.spin = 360 * (1 - k); a.armsUp = true; }
                break;
            }
            default: break;
        }
    }

    private void spawnEffects(Actor a, Looks.Spawn s, float t) {
        if (s == Looks.Spawn.NONE || t >= s.length) return;
        if (s == Looks.Spawn.WATER) {
            if (t >= WATER_PLACE && t < WATER_TAKE + 0.18f) water(a.x, a.z, t);
            if (t > 0.95f && t < 1.05f && particles.size() < 120) for (int i = 0; i < 40; i++) burst(a.x, 0.3f, a.z, 0);
        } else if (s == Looks.Spawn.RESPAWN) {
            if (t > 1.0f && t < 1.06f && particles.size() < 120) for (int i = 0; i < 14; i++) burst(a.x, 0.1f, a.z, 2);
            if (t > 1.75f && t < 1.85f && particles.size() < 160) for (int i = 0; i < 30; i++) burst(a.x + 0.6f, 0.4f, a.z, 1);
            if (t > 2.5f && t < 2.56f && particles.size() < 160) for (int i = 0; i < 22; i++) burst(a.x, 0.9f, a.z, 3);
        } else if (s == Looks.Spawn.UFO) {
            float y, x = a.x, beam;
            if (t < 1.1f) { float k = t / 1.1f; k = 1 - (1 - k) * (1 - k); y = 8 - 5.1f * k; beam = 0; }
            else if (t < 2.6f) { y = 2.9f; beam = Math.min(1, (t - 1.1f) / 0.2f) * Math.min(1, (2.6f - t) / 0.2f); }
            else { float k = (t - 2.6f) / 0.8f; y = 2.9f + 9 * k * k; x += 5 * k * k; beam = 0; }
            if (beam > 0) beam(a.x, y, a.z, beam);
            ufo(x, y, a.z, t);
        }
    }

    static final float WATER_PLACE = 0.78f, WATER_TAKE = 1.48f;

    /** 0 → 1 → 0 around {@code peak} (from a to b), for arm movements. */
    private static float bump(float t, float a, float peak, float b) {
        if (t <= a || t >= b) return 0;
        return t < peak ? (t - a) / (peak - a) : 1 - (t - peak) / (b - peak);
    }

    /**
     * Placed water like in the game: a source block in the middle and flowing water spreading out two blocks
     * (Manhattan distance), each step lower, the surface sloping smoothly between them. Animated still / flow
     * textures, the vanilla water colour, translucent. It spreads after placing and drains back when scooped up.
     */
    private void water(float x, float z, float t) {
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        TextureAtlasSprite still = mc.getTextureMapBlocks().getAtlasSprite("minecraft:blocks/water_still");
        TextureAtlasSprite flow = mc.getTextureMapBlocks().getAtlasSprite("minecraft:blocks/water_flow");
        float reach = t < WATER_TAKE ? Math.min(2f, (t - WATER_PLACE) / 0.22f * 2f) : Math.max(0, 2f * (1 - (t - WATER_TAKE) / 0.18f));
        if (reach <= 0.01f) return;
        int R = 2;
        float[][] hgt = new float[R * 2 + 1][R * 2 + 1];
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            int lvl = Math.abs(dx) + Math.abs(dz);
            float h = lvl == 0 ? 0.89f : lvl > R ? 0 : 1f - (lvl + 1) / 9f;
            float grow = Math.max(0, Math.min(1, reach - lvl + 1));          // further cells fill in as it spreads
            if (lvl == 0) grow = Math.min(1, reach * 2);
            hgt[dx + R][dz + R] = h * grow;
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        float[] l = light();
        int cr = (int) (0x3F * l[0]), cg = (int) (0x76 * l[1]), cb = (int) (0xE4 * l[2]), al = 190;
        // vanilla multiplies the grey water texture by the biome colour; a little lighter so it reads in the lobby
        cr = Math.min(255, cr + 40); cg = Math.min(255, cg + 40); cb = Math.min(255, cb + 20);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        float ox = (float) Math.floor(x) , oz = (float) Math.floor(z);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            if (hgt[dx + R][dz + R] <= 0.001f) continue;
            float x0 = ox + dx, z0 = oz + dz;
            // corner heights: the average of the (up to) four cells sharing that corner
            float h00 = corner(hgt, dx, dz, R), h10 = corner(hgt, dx + 1, dz, R), h11 = corner(hgt, dx + 1, dz + 1, R), h01 = corner(hgt, dx, dz + 1, R);
            boolean source = dx == 0 && dz == 0;
            TextureAtlasSprite sp = source ? still : flow;
            float us = source ? 1 : 0.5f;                     // flow uses half of its (32 x 32) frame, like vanilla
            wr.pos(x0, h01, z0 + 1).tex(u(sp, 0), v(sp, us)).color(cr, cg, cb, al).endVertex();
            wr.pos(x0 + 1, h11, z0 + 1).tex(u(sp, us), v(sp, us)).color(cr, cg, cb, al).endVertex();
            wr.pos(x0 + 1, h10, z0).tex(u(sp, us), v(sp, 0)).color(cr, cg, cb, al).endVertex();
            wr.pos(x0, h00, z0).tex(u(sp, 0), v(sp, 0)).color(cr, cg, cb, al).endVertex();
            // sides where the water ends (darker, like vanilla's side shading)
            int sr = cr * 8 / 10, sg = cg * 8 / 10, sb = cb * 8 / 10;
            if (cell(hgt, dx, dz + 1, R) <= 0.001f) side(wr, flow, x0, z0 + 1, x0 + 1, z0 + 1, h01, h11, sr, sg, sb, al);
            if (cell(hgt, dx, dz - 1, R) <= 0.001f) side(wr, flow, x0 + 1, z0, x0, z0, h10, h00, sr, sg, sb, al);
            if (cell(hgt, dx + 1, dz, R) <= 0.001f) side(wr, flow, x0 + 1, z0 + 1, x0 + 1, z0, h11, h10, sr * 9 / 10, sg * 9 / 10, sb * 9 / 10, al);
            if (cell(hgt, dx - 1, dz, R) <= 0.001f) side(wr, flow, x0, z0, x0, z0 + 1, h00, h01, sr * 9 / 10, sg * 9 / 10, sb * 9 / 10, al);
        }
        tess.draw();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.color(1, 1, 1, 1);
    }

    private static float cell(float[][] h, int dx, int dz, int R) {
        if (Math.abs(dx) > R || Math.abs(dz) > R) return 0;
        return h[dx + R][dz + R];
    }

    /** Height at the corner (cx, cz) of the cell grid: average of the wet cells around it, 0 at a dry edge. */
    private static float corner(float[][] h, int cx, int cz, int R) {
        float sum = 0; int n = 0; boolean dry = false;
        for (int i = -1; i <= 0; i++) for (int k = -1; k <= 0; k++) {
            float c = cell(h, cx + i, cz + k, R);
            if (c > 0.001f) { sum += c; n++; } else dry = true;
        }
        if (n == 0) return 0;
        float avg = sum / n;
        return dry ? avg * 0.75f : avg;
    }

    private static void side(WorldRenderer wr, TextureAtlasSprite s, float ax, float az, float bx, float bz, float ha, float hb, int r, int g, int b, int a) {
        wr.pos(ax, 0.01, az).tex(u(s, 0), v(s, 0.5f)).color(r, g, b, a).endVertex();
        wr.pos(bx, 0.01, bz).tex(u(s, 0.5f), v(s, 0.5f)).color(r, g, b, a).endVertex();
        wr.pos(bx, hb, bz).tex(u(s, 0.5f), v(s, 0.5f - hb * 0.5f)).color(r, g, b, a).endVertex();
        wr.pos(ax, ha, az).tex(u(s, 0), v(s, 0.5f - ha * 0.5f)).color(r, g, b, a).endVertex();
    }

    private static void quad(WorldRenderer wr, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float u0, float v0, float u1, float v1) {
        wr.pos(ax, ay, az).tex(u0, v1).endVertex();
        wr.pos(bx, by, bz).tex(u1, v1).endVertex();
        wr.pos(cx, cy, cz).tex(u1, v0).endVertex();
        wr.pos(dx, dy, dz).tex(u0, v0).endVertex();
    }

    /** A flying saucer: silver body, glass dome, blinking rim lights. */
    private void ufo(float x, float y, float z, float t) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.disableCull();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        float[] l = light();
        int seg = 28;
        float R = 1.35f, r = 0.55f, h = 0.32f;
        // underside and top of the disc
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            int top = (int) (205 * l[1]), bot = (int) (110 * l[1]);
            wr.pos(x, y + h, z).color((int) (230 * l[0]), (int) (232 * l[1]), (int) (240 * l[2]), 255).endVertex();
            wr.pos(x + c0 * R, y, z + s0 * R).color(top, top, (int) (top * 1.05f), 255).endVertex();
            wr.pos(x + c1 * R, y, z + s1 * R).color(top, top, (int) (top * 1.05f), 255).endVertex();
            wr.pos(x, y - h * 0.8f, z).color(bot, bot, (int) (bot * 1.1f), 255).endVertex();
            wr.pos(x + c0 * R, y, z + s0 * R).color(bot + 40, bot + 40, bot + 50, 255).endVertex();
            wr.pos(x + c1 * R, y, z + s1 * R).color(bot + 40, bot + 40, bot + 50, 255).endVertex();
        }
        tess.draw();
        // dome
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            for (int k = 0; k < 4; k++) {
                double e0 = k * Math.PI / 8, e1 = (k + 1) * Math.PI / 8;
                float[] p00 = dome(a0, e0, r), p10 = dome(a1, e0, r), p01 = dome(a0, e1, r), p11 = dome(a1, e1, r);
                int al = 170;
                wr.pos(x + p00[0], y + h * 0.7f + p00[1], z + p00[2]).color(140, 230, 255, al).endVertex();
                wr.pos(x + p10[0], y + h * 0.7f + p10[1], z + p10[2]).color(140, 230, 255, al).endVertex();
                wr.pos(x + p11[0], y + h * 0.7f + p11[1], z + p11[2]).color(200, 245, 255, al).endVertex();
                wr.pos(x + p00[0], y + h * 0.7f + p00[1], z + p00[2]).color(140, 230, 255, al).endVertex();
                wr.pos(x + p11[0], y + h * 0.7f + p11[1], z + p11[2]).color(200, 245, 255, al).endVertex();
                wr.pos(x + p01[0], y + h * 0.7f + p01[1], z + p01[2]).color(200, 245, 255, al).endVertex();
            }
        }
        tess.draw();
        // rim lights
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2 / 10 + t;
            boolean on = ((int) (t * 8) + i) % 3 == 0;
            float lx = x + (float) Math.cos(a) * R * 0.92f, lz = z + (float) Math.sin(a) * R * 0.92f, s = 0.07f;
            int c = on ? 255 : 150;
            wr.pos(lx - s, y + 0.02f, lz).color(c, c * 210 / 255, 80, 255).endVertex();
            wr.pos(lx + s, y + 0.02f, lz).color(c, c * 210 / 255, 80, 255).endVertex();
            wr.pos(lx + s, y + 0.02f + s * 2, lz).color(c, c * 210 / 255, 80, 255).endVertex();
            wr.pos(lx - s, y + 0.02f + s * 2, lz).color(c, c * 210 / 255, 80, 255).endVertex();
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
    }

    private static float[] dome(double a, double e, float r) {
        return new float[]{(float) (Math.cos(a) * Math.cos(e) * r), (float) (Math.sin(e) * r * 0.8f), (float) (Math.sin(a) * Math.cos(e) * r)};
    }

    /** The tractor beam: a soft cone of light from the saucer to the ground. */
    private void beam(float x, float y, float z, float k) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(770, 1);           // additive glow
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        int seg = 24;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            float r0 = 0.45f, r1 = 1.1f;
            int top = (int) (110 * k), bot = (int) (40 * k);
            wr.pos(x + Math.cos(a0) * r0, y - 0.1, z + Math.sin(a0) * r0).color(255, 236, 160, top).endVertex();
            wr.pos(x + Math.cos(a1) * r0, y - 0.1, z + Math.sin(a1) * r0).color(255, 236, 160, top).endVertex();
            wr.pos(x + Math.cos(a1) * r1, 0.01, z + Math.sin(a1) * r1).color(255, 210, 120, bot).endVertex();
            wr.pos(x + Math.cos(a0) * r1, 0.01, z + Math.sin(a0) * r1).color(255, 210, 120, bot).endVertex();
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.enableTexture2D();
    }

    // ------------------------------------------------------------------ particles

    /** kind: 0 water splash, 1 death poof, 2 dust, 3 respawn sparkle. */
    private void burst(float x, float y, float z, int kind) {
        float a = (float) (rnd.nextFloat() * Math.PI * 2), sp = kind == 0 ? 1.6f + rnd.nextFloat() * 1.8f : 0.4f + rnd.nextFloat() * 0.9f;
        particles.add(new float[]{x, y, z, (float) Math.cos(a) * sp * 0.6f, kind == 0 ? 2.5f + rnd.nextFloat() * 2.5f : 0.6f + rnd.nextFloat(),
                (float) Math.sin(a) * sp * 0.6f, 0, 0.6f + rnd.nextFloat() * 0.5f, kind});
    }

    private void tickParticles(float dt) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            float[] p = particles.get(i);
            p[6] += dt;
            if (p[6] > p[7]) { particles.remove(i); continue; }
            p[0] += p[3] * dt; p[1] += p[4] * dt; p[2] += p[5] * dt;
            p[4] -= (p[8] == 0 ? 12f : p[8] == 1 ? -0.6f : 1.5f) * dt;
            if (p[1] < 0.02f) { p[1] = 0.02f; p[4] = 0; p[3] *= 0.5f; p[5] *= 0.5f; }
        }
    }

    private void drawParticles() {
        if (particles.isEmpty()) return;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.depthMask(false);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (float[] p : particles) {
            float life = 1 - p[6] / p[7], s = p[8] == 1 ? 0.12f + (1 - life) * 0.15f : 0.06f;
            int r, g, b, a = (int) (230 * life);
            if (p[8] == 0) { r = 190; g = 220; b = 255; }
            else if (p[8] == 1) { r = 235; g = 235; b = 240; }
            else if (p[8] == 2) { r = 120; g = 100; b = 80; }
            else { r = 255; g = 220; b = 120; }
            wr.pos(p[0] - s, p[1] - s, p[2]).color(r, g, b, a).endVertex();
            wr.pos(p[0] + s, p[1] - s, p[2]).color(r, g, b, a).endVertex();
            wr.pos(p[0] + s, p[1] + s, p[2]).color(r, g, b, a).endVertex();
            wr.pos(p[0] - s, p[1] + s, p[2]).color(r, g, b, a).endVertex();
        }
        tess.draw();
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
    }

    // ------------------------------------------------------------------ players

    private void player(Actor a) {
        if (a.hidden) return;
        Skins.Entry e = a.skin == null ? null : Skins.get(a.skin);
        ResourceLocation tex = e == null ? com.sunclient.util.SkinManager.skin() : e.texture;
        boolean thin = e == null ? com.sunclient.util.SkinManager.slim() : e.slim;
        if (wide == null) { wide = new ModelPlayer(0f, false); slim = new ModelPlayer(0f, true); }
        ModelPlayer m = thin ? slim : wide;
        float t = (System.currentTimeMillis() % 3600000L) / 1000f;
        pose(m, a, t);

        float[] l = light();
        float lift = 0;
        com.sunclient.gui.PlayerPreview.lightsOn();          // lights fixed in the world, not turning with the actor
        GlStateManager.pushMatrix();
        if (a.pose == Looks.Pose.BED) {
            // lying on the bed: head toward +x on the pillow, face up
            // vanilla's sleeping transform (RenderPlayer.rotateCorpse): on the back, face up, head toward +x
            GlStateManager.translate(a.x, 0, a.z);
            GlStateManager.rotate(BED_YAW, 0, 1, 0);
            GlStateManager.translate(-1.08f, 0.69f, 0);
            GlStateManager.rotate(180, 0, 1, 0);
            GlStateManager.rotate(90, 0, 0, 1);
            GlStateManager.rotate(270, 0, 1, 0);
        } else {
            if (a.pose == Looks.Pose.SIT) lift = -0.58f;
            if (a.pose == Looks.Pose.LOG) lift = 0.36f;
            GlStateManager.translate(a.x, a.dy + lift, a.z);
            GlStateManager.rotate(180 - a.yaw + a.spin, 0, 1, 0);      // yaw 0 faces the camera (+z)
            if (a.roll != 0) {                     // death: fall over sideways, like vanilla
                GlStateManager.translate(0, 0.1f, 0);
                GlStateManager.rotate(a.roll, 0, 0, 1);
            }
        }
        GlStateManager.enableRescaleNormal();
        GlStateManager.scale(-1, -1, 1);
        GlStateManager.scale(0.9375f, 0.9375f, 0.9375f);
        GlStateManager.translate(0, -1.501f, 0);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.enableAlpha();
        float red = a.red;
        GlStateManager.color(l[0], l[1] * (1 - red * 0.55f), l[2] * (1 - red * 0.55f), a.alpha);
        GlStateManager.disableCull();
        mc.getTextureManager().bindTexture(tex);
        float s = 0.0625f;
        for (ModelRenderer part : new ModelRenderer[]{m.bipedHead, m.bipedBody, m.bipedRightArm, m.bipedLeftArm,
                m.bipedRightLeg, m.bipedLeftLeg, m.bipedHeadwear, m.bipedBodyWear, m.bipedRightArmwear,
                m.bipedLeftArmwear, m.bipedRightLegwear, m.bipedLeftLegwear}) {
            part.render(s);
        }
        if (a.item != 0) {                       // the bucket in the right hand, placed like vanilla's LayerHeldItem
            GlStateManager.pushMatrix();
            m.postRenderArm(0.0625f);
            GlStateManager.translate(-0.0625f, 0.4375f, 0.0625f);
            GlStateManager.color(1, 1, 1, 1);
            mc.getRenderItem().renderItemModelForEntity(new net.minecraft.item.ItemStack(a.item == 1 ? net.minecraft.init.Items.water_bucket
                    : net.minecraft.init.Items.bucket), null, net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.THIRD_PERSON);
            GlStateManager.popMatrix();
            GlStateManager.color(l[0], l[1], l[2], a.alpha);
        }
        if ("wings".equals(a.cape) && a.pose != Looks.Pose.BED) {
            if (wingModel == null) wingModel = new Wings();
            wingModel.render(s, a.dy > 0.2f ? 0.9f : 0.1f, 0);
            mc.getTextureManager().bindTexture(tex);
        }
        ResourceLocation cape = Capes.texture(a.cape);
        if (cape != null && a.pose != Looks.Pose.BED) {
            mc.getTextureManager().bindTexture(cape);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, 0, 0.125f + (a.fit != null && a.fit.get(com.sunclient.cosmetic.Slot.WINGS) != null ? com.sunclient.cosmetic.Wardrobe.CAPE_OUT : 0));
            boolean seated = a.pose == Looks.Pose.SIT || a.pose == Looks.Pose.LOG;
            GlStateManager.rotate(seated ? 40 : 6 + (float) Math.sin(t * 1.3f) * 2.5f, 1, 0, 0);
            GlStateManager.rotate(180, 0, 1, 0);
            m.renderCape(s);
            GlStateManager.popMatrix();
        }
        if (a.fit != null && !a.fit.isEmpty() && a.alpha > 0.5f) {
            com.sunclient.cosmetic.Wardrobe.Motion mo = new com.sunclient.cosmetic.Wardrobe.Motion();
            mo.onGround = a.dy < 0.2f;
            mo.cape = cape != null;
            mo.vy = a.dy > 0.2f ? -0.3f : 0;
            mo.time = t;
            mo.seed = a.skin == null ? 0 : a.skin.hashCode();
            com.sunclient.cosmetic.Wardrobe.render(m, a.fit, mo, thin);
            GlStateManager.color(l[0], l[1], l[2], a.alpha);
        }
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
        if (a.pet != null && a.pose != Looks.Pose.BED && a.alpha > 0.5f) {
            // the pet sits at the front right of its owner, turned a little toward them
            double yr = Math.toRadians(-a.yaw);
            float ox = 0.62f, oz = 0.42f;
            float px = a.x + (float) (ox * Math.cos(yr) - oz * Math.sin(yr)), pz = a.z + (float) (ox * Math.sin(yr) + oz * Math.cos(yr));
            com.sunclient.cosmetic.PetModel.Anim pa = new com.sunclient.cosmetic.PetModel.Anim();
            pa.time = t + 0.7f;
            pa.emote = a.petEmote;
            pa.emoteT = a.petEmoteT;
            pa.fly = a.pet.style == com.sunclient.cosmetic.Catalog.PET_DRAGON ? 0.6f : 0;
            pa.headPitch = -10;
            GlStateManager.color(l[0], l[1], l[2], 1);
            com.sunclient.cosmetic.Pets.draw(a.pet, pa, px, 0, pz, a.yaw + 25);
            GlStateManager.color(1, 1, 1, 1);
            if (pa.fly == 0) shadowAt(px, pz, 0.28f, 0.6f);
            com.sunclient.gui.PlayerPreview.lightsOn();
        }
        com.sunclient.gui.PlayerPreview.lightsOff();
        GlStateManager.disableRescaleNormal();
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.color(1, 1, 1, 1);
        // a soft contact shadow under standing characters
        if (a.pose != Looks.Pose.BED && a.pose != Looks.Pose.LOG && a.roll == 0) shadow(a.x, a.z, Math.max(0, 1 - a.dy / 4f) * a.alpha);
    }

    private void shadowAt(float x, float z, float r, float k) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, 0, z);
        GlStateManager.scale(r / 0.45f, 1, r / 0.45f);
        shadow(0, 0, k);
        GlStateManager.popMatrix();
    }

    private void shadow(float x, float z, float k) {
        if (k <= 0.01f) return;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.depthMask(false);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        wr.pos(x, 0.01, z).color(0, 0, 0, (int) (110 * k)).endVertex();
        for (int i = 0; i <= 24; i++) {
            double a = -i * Math.PI * 2 / 24;
            wr.pos(x + Math.cos(a) * 0.45, 0.01, z + Math.sin(a) * 0.32).color(0, 0, 0, 0).endVertex();
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
    }

    /** Model angles for a pose (and an emote on top), reset every frame. */
    public static void pose(ModelPlayer p, Actor a, float t) {
        boolean thin = p.bipedRightArm.rotationPointY == 2.5f || p.bipedRightArmwear.rotationPointY == 2.5f;
        for (ModelRenderer r : new ModelRenderer[]{p.bipedHead, p.bipedBody, p.bipedRightArm, p.bipedLeftArm, p.bipedRightLeg, p.bipedLeftLeg}) {
            r.rotateAngleX = r.rotateAngleY = r.rotateAngleZ = 0;
        }
        p.bipedHead.setRotationPoint(0, 0, 0);
        p.bipedBody.setRotationPoint(0, 0, 0);
        p.bipedRightArm.setRotationPoint(-5, thin ? 2.5f : 2, 0);
        p.bipedLeftArm.setRotationPoint(5, thin ? 2.5f : 2, 0);
        p.bipedRightLeg.setRotationPoint(-1.9f, 12, 0);
        p.bipedLeftLeg.setRotationPoint(1.9f, 12, 0);
        float breathe = (float) Math.sin(t * 1.1f) * 0.03f;
        p.bipedRightArm.rotateAngleZ = 0.08f + breathe;
        p.bipedLeftArm.rotateAngleZ = -0.08f - breathe;
        p.bipedHead.rotateAngleY = (float) Math.toRadians(-a.headYaw);   // the model faces the camera: mouse right = head turns to the viewer's right
        p.bipedHead.rotateAngleX = (float) Math.toRadians(a.headPitch);
        switch (a.pose) {
            case THINK:
                p.bipedRightArm.rotateAngleX = -2.05f; p.bipedRightArm.rotateAngleY = -0.55f; p.bipedRightArm.rotateAngleZ = 0.15f;
                p.bipedLeftArm.rotateAngleX = -0.9f; p.bipedLeftArm.rotateAngleY = 0.75f;
                p.bipedHead.rotateAngleX += 0.18f; p.bipedHead.rotateAngleZ = 0.08f;
                break;
            case HELLO: {
                float c = t % 3.6f;                  // waves, rests a moment, waves again
                float w = c < 2.4f ? (float) Math.min(1, Math.sin(c / 2.4f * Math.PI) * 1.6f) : 0;
                p.bipedRightArm.rotateAngleZ = 0.08f + w * (2.4f + 0.35f * (float) Math.sin(t * 11));
                break;
            }
            case SIT: case LOG:
                p.bipedRightLeg.rotateAngleX = -1.41f; p.bipedLeftLeg.rotateAngleX = -1.41f;
                p.bipedRightLeg.rotateAngleY = 0.28f; p.bipedLeftLeg.rotateAngleY = -0.28f;
                p.bipedRightArm.rotateAngleX = -0.45f; p.bipedLeftArm.rotateAngleX = -0.45f;
                if (a.pose == Looks.Pose.SIT) { p.bipedRightArm.rotateAngleX = 0.35f; p.bipedLeftArm.rotateAngleX = 0.35f;
                    p.bipedRightArm.rotateAngleZ = 0.35f; p.bipedLeftArm.rotateAngleZ = -0.35f; }
                break;
            case BED:
                p.bipedRightArm.rotateAngleZ = 0.05f; p.bipedLeftArm.rotateAngleZ = -0.05f;
                p.bipedHead.rotateAngleY = 0; p.bipedHead.rotateAngleX = 0;
                break;
            default: break;
        }
        if (a.armsUp) {
            float f = (float) Math.sin(t * 18) * 0.25f;
            p.bipedLeftArm.rotateAngleX = 0;
            p.bipedLeftArm.rotateAngleZ = -2.6f + f;
            if (a.item == 0) { p.bipedRightArm.rotateAngleX = 0; p.bipedRightArm.rotateAngleZ = 2.6f + f; }
        }
        if (a.item != 0) {                        // holding the bucket out in front, reaching down to use it
            p.bipedRightArm.rotateAngleX = -0.55f - 0.6f * a.reach;
            p.bipedRightArm.rotateAngleZ = 0.05f;
            p.bipedRightArm.rotateAngleY = -0.1f;
            if (a.reach > 0) p.bipedHead.rotateAngleX = 0.5f * a.reach;
        }
        if (a.emote != null && a.pose != Looks.Pose.BED) a.emote.apply(p, a.emoteT, true);
        ModelBase.copyModelAngles(p.bipedRightArm, p.bipedRightArmwear);
        ModelBase.copyModelAngles(p.bipedLeftArm, p.bipedLeftArmwear);
        ModelBase.copyModelAngles(p.bipedRightLeg, p.bipedRightLegwear);
        ModelBase.copyModelAngles(p.bipedLeftLeg, p.bipedLeftLegwear);
        ModelBase.copyModelAngles(p.bipedBody, p.bipedBodyWear);
        ModelBase.copyModelAngles(p.bipedHead, p.bipedHeadwear);
    }

    // ------------------------------------------------------------------ projection (for name tags and clicks)

    /** World point to GUI coordinates (w x h), or null when behind the camera. */
    public float[] project(float x, float y, float z, float w, float h) {
        float px = x - camX, py = y - camY, pz = z - camZ;
        double th = Math.toRadians(pitch);
        float yv = (float) (py * Math.cos(th) - pz * Math.sin(th));
        float zv = (float) (py * Math.sin(th) + pz * Math.cos(th));
        if (zv > -0.05f) return null;
        float f = (float) (1 / Math.tan(Math.toRadians(fov / 2)));
        float aspect = view != null ? view[2] / (float) Math.max(1, view[3]) : mc.displayWidth / (float) Math.max(1, mc.displayHeight);
        float nx = f / aspect * px / -zv, ny = f * yv / -zv;
        return new float[]{(nx + 1) / 2 * w, (1 - ny) / 2 * h};
    }

    /** Height of a character's head top for its pose (world units). */
    public static float headTop(Actor a) {
        switch (a.pose) {
            case BED: return 1.25f;
            case SIT: return 1.32f;
            case LOG: return 2.3f;
            default: return 2.02f + a.dy;
        }
    }
}
