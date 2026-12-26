package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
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
            Tessellator t = Tessellator.getInstance();
            WorldRenderer wr = t.getWorldRenderer();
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
                        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
                    }
                    double ix = e.lastTickPosX + (e.posX - e.lastTickPosX) * pt;
                    double iy = e.lastTickPosY + (e.posY - e.lastTickPosY) * pt;
                    double iz = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * pt;
                    double ox = ix - e.posX - cx, oy = iy - e.posY - cy, oz = iz - e.posZ - cz;
                    double x0 = bb.minX + ox, y0 = bb.minY + oy, z0 = bb.minZ + oz, x1 = bb.maxX + ox, y1 = bb.maxY + oy, z1 = bb.maxZ + oz;
                    box(wr, x0, y0, z0, x1, y1, z1, c);
                    if (e instanceof EntityLivingBase) {
                        double ey = iy - cy + e.getEyeHeight();
                        if (eyeLine.on()) box(wr, x0, ey - 0.01, z0, x1, ey + 0.01, z1, r);
                        if (lookArrow.on()) {
                            Vec3 look = e.getLook(pt);
                            double sx = ix - cx, sz = iz - cz;
                            line(wr, sx, ey, sz, sx + look.xCoord * 2, ey + look.yCoord * 2, sz + look.zCoord * 2, b);
                        }
                    }
                }
                if (open) t.draw();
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

    private static void box(WorldRenderer wr, double x0, double y0, double z0, double x1, double y1, double z1, int c) {
        line(wr, x0, y0, z0, x1, y0, z0, c); line(wr, x1, y0, z0, x1, y0, z1, c); line(wr, x1, y0, z1, x0, y0, z1, c); line(wr, x0, y0, z1, x0, y0, z0, c);
        line(wr, x0, y1, z0, x1, y1, z0, c); line(wr, x1, y1, z0, x1, y1, z1, c); line(wr, x1, y1, z1, x0, y1, z1, c); line(wr, x0, y1, z1, x0, y1, z0, c);
        line(wr, x0, y0, z0, x0, y1, z0, c); line(wr, x1, y0, z0, x1, y1, z0, c); line(wr, x1, y0, z1, x1, y1, z1, c); line(wr, x0, y0, z1, x0, y1, z1, c);
    }

    private static void line(WorldRenderer wr, double ax, double ay, double az, double bx, double by, double bz, int c) {
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        wr.pos(ax, ay, az).color(r, g, b, 255).endVertex();
        wr.pos(bx, by, bz).color(r, g, b, 255).endVertex();
    }
}
