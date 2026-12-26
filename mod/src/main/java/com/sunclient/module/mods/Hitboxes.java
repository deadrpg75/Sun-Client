package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import com.sunclient.event.RenderWorldLastEvent;
import com.sunclient.event.SubscribeEvent;
import org.lwjgl.opengl.GL11;

/**
 * Hitboxes like vanilla F3+B, per kind of entity: players, mobs, projectiles (arrows, pearls, fireballs...),
 * armour stands, dropped items / XP, everything else. Each kind has its own switch, colour and line width;
 * the red eye-height line and blue look arrow can be on or off. Invisible players are never shown.
 */
public class Hitboxes extends Module {
    public static Hitboxes INSTANCE;

    private static final String[] KINDS = {"Players", "Mobs", "Projectiles", "Armour stands", "Dropped items", "Other"};
    private static final boolean[] DEFAULT_ON = {true, true, true, false, false, false};
    private final BoolSetting[] show = new BoolSetting[KINDS.length];
    private final ColorSetting[] color = new ColorSetting[KINDS.length];
    private final NumberSetting[] width = new NumberSetting[KINDS.length];
    public final BoolSetting eyeLine = add(new BoolSetting("Eye-height line", true));
    public final ColorSetting eyeColor = add(new ColorSetting("Eye line colour", 0xFFFF453A));
    public final BoolSetting lookArrow = add(new BoolSetting("Look direction", true));
    public final ColorSetting lookColor = add(new ColorSetting("Look direction colour", 0xFF5AC8FA));
    public final BoolSetting self = add(new BoolSetting("Your own (third person)", false));

    public Hitboxes() {
        super("Halo", "Hitboxes by entity kind", Category.MODS, false);
        withId("hitboxes");
        for (int i = 0; i < KINDS.length; i++) {
            show[i] = add(new BoolSetting(KINDS[i], DEFAULT_ON[i]));
            color[i] = add(new ColorSetting(KINDS[i] + " colour", 0xFFFFFFFF));
            width[i] = add(new NumberSetting(KINDS[i] + " line width", 2, 1, 6, 0.5, "px"));
        }
        INSTANCE = this;
        com.sunclient.event.EventBus.register(this);
    }

    private static int kind(Entity e) {
        if (e instanceof EntityPlayer) return 0;
        if (e instanceof EntityArmorStand) return 3;
        if (e instanceof EntityLivingBase) return 1;
        if (e instanceof IProjectile || e instanceof EntityFireball) return 2;
        if (e instanceof EntityItem || e instanceof EntityXPOrb) return 4;
        return 5;
    }

    @SubscribeEvent
    public void onWorldLast(RenderWorldLastEvent event) {
        if (com.sunclient.rewind.ReplayScreen.hiding()) return;
        if (!isEnabled() || mc.theWorld == null || mc.getRenderViewEntity() == null) return;
        Entity view = mc.getRenderViewEntity();
        float pt = event.partialTicks;
        RenderManager rm = mc.getRenderManager();
        double cx = rm.viewerPosX, cy = rm.viewerPosY, cz = rm.viewerPosZ;
        Frustum frustum = new Frustum();
        frustum.setPosition(cx, cy, cz);

        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.depthMask(false);
        try {
            // one GL_LINES batch per kind (each kind has its own line width): a box, eye line and arrow used to be 7 draws per entity
            for (int k = 0; k < KINDS.length; k++) {
                if (!show[k].on()) continue;
                boolean open = false;
                int c = color[k].argb(), r = eyeColor.argb(), b = lookColor.argb();
                for (Entity e : mc.theWorld.loadedEntityList) {
                    if (kind(e) != k) continue;
                    if (e == view && (!self.on() || mc.gameSettings.thirdPersonView == 0)) continue;
                    if (e.isInvisible() && e instanceof EntityPlayer) continue;          // never reveal invisible players
                    AxisAlignedBB bb = e.getEntityBoundingBox();
                    if (bb == null || !frustum.isBoundingBoxInFrustum(bb)) continue;
                    if (!open) {
                        open = true;
                        GL11.glLineWidth(width[k].getFloat());
                        n = 0;
                    }
                    double ix = e.lastTickPosX + (e.posX - e.lastTickPosX) * pt;
                    double iy = e.lastTickPosY + (e.posY - e.lastTickPosY) * pt;
                    double iz = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * pt;
                    double ox = ix - e.posX - cx, oy = iy - e.posY - cy, oz = iz - e.posZ - cz;
                    double x0 = bb.minX + ox, y0 = bb.minY + oy, z0 = bb.minZ + oz, x1 = bb.maxX + ox, y1 = bb.maxY + oy, z1 = bb.maxZ + oz;
                    box(x0, y0, z0, x1, y1, z1, c);
                    if (e instanceof EntityLivingBase) {
                        double ey = iy - cy + e.getEyeHeight();
                        if (eyeLine.on()) box(x0, ey - 0.01, z0, x1, ey + 0.01, z1, r);
                        if (lookArrow.on()) {
                            Vec3 look = e.getLook(pt);
                            double sx = ix - cx, sz = iz - cz;
                            line(sx, ey, sz, sx + look.xCoord * 2, ey + look.yCoord * 2, sz + look.zCoord * 2, b);
                        }
                    }
                }
                if (open) drawLines();
            }
        } finally {
            GL11.glLineWidth(1f);
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }

    // line vertices x y z r g b a, drawn straight from a float buffer (WorldRenderer's per-vertex calls were most of Halo's time)
    private static float[] v = new float[7 * 2 * 1024];
    private static int n;
    private static java.nio.FloatBuffer buf = org.lwjgl.BufferUtils.createFloatBuffer(v.length);

    private static void box(double x0, double y0, double z0, double x1, double y1, double z1, int c) {
        line(x0, y0, z0, x1, y0, z0, c); line(x1, y0, z0, x1, y0, z1, c); line(x1, y0, z1, x0, y0, z1, c); line(x0, y0, z1, x0, y0, z0, c);
        line(x0, y1, z0, x1, y1, z0, c); line(x1, y1, z0, x1, y1, z1, c); line(x1, y1, z1, x0, y1, z1, c); line(x0, y1, z1, x0, y1, z0, c);
        line(x0, y0, z0, x0, y1, z0, c); line(x1, y0, z0, x1, y1, z0, c); line(x1, y0, z1, x1, y1, z1, c); line(x0, y0, z1, x0, y1, z1, c);
    }

    private static void line(double ax, double ay, double az, double bx, double by, double bz, int c) {
        if ((n + 2) * 7 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
        float r = (c >> 16 & 0xFF) / 255f, g = (c >> 8 & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        int o = n * 7;
        v[o] = (float) ax; v[o + 1] = (float) ay; v[o + 2] = (float) az; v[o + 3] = r; v[o + 4] = g; v[o + 5] = b; v[o + 6] = 1f;
        v[o + 7] = (float) bx; v[o + 8] = (float) by; v[o + 9] = (float) bz; v[o + 10] = r; v[o + 11] = g; v[o + 12] = b; v[o + 13] = 1f;
        n += 2;
    }

    private static void drawLines() {
        if (n == 0) return;
        if (buf.capacity() < n * 7) buf = org.lwjgl.BufferUtils.createFloatBuffer(v.length);
        buf.clear();
        buf.put(v, 0, n * 7);
        if (net.minecraft.client.renderer.OpenGlHelper.useVbo()) net.minecraft.client.renderer.OpenGlHelper.glBindBuffer(net.minecraft.client.renderer.OpenGlHelper.GL_ARRAY_BUFFER, 0);
        java.nio.FloatBuffer p = buf.duplicate(), c = buf.duplicate();
        p.position(0).limit(n * 7);
        c.position(3).limit(n * 7);
        GL11.glVertexPointer(3, 28, p);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glColorPointer(4, 28, c);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDrawArrays(GL11.GL_LINES, 0, n);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GlStateManager.resetColor();
        n = 0;
    }
}
