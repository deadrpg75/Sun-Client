package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ColorSetting;
import com.vortexclient.module.setting.NumberSetting;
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
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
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
        super("Halo", "Hitboxes per kind of entity, with eye line and look direction", Category.MODS, false);
        withId("hitboxes");
        for (int i = 0; i < KINDS.length; i++) {
            show[i] = add(new BoolSetting(KINDS[i], DEFAULT_ON[i]));
            color[i] = add(new ColorSetting(KINDS[i] + " colour", 0xFFFFFFFF));
            width[i] = add(new NumberSetting(KINDS[i] + " line width", 2, 1, 6, 0.5, "px"));
        }
        INSTANCE = this;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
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
            for (Entity e : mc.theWorld.loadedEntityList) {
                if (e == view && (!self.on() || mc.gameSettings.thirdPersonView == 0)) continue;
                if (e.isInvisible() && e instanceof EntityPlayer) continue;          // never reveal invisible players
                int k = kind(e);
                if (!show[k].on()) continue;
                AxisAlignedBB bb = e.getEntityBoundingBox();
                if (bb == null || !frustum.isBoundingBoxInFrustum(bb)) continue;
                double ix = e.lastTickPosX + (e.posX - e.lastTickPosX) * pt;
                double iy = e.lastTickPosY + (e.posY - e.lastTickPosY) * pt;
                double iz = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * pt;
                double ox = ix - e.posX - cx, oy = iy - e.posY - cy, oz = iz - e.posZ - cz;
                AxisAlignedBB box = bb.offset(ox, oy, oz);
                GL11.glLineWidth(width[k].getFloat());
                int c = color[k].argb();
                RenderGlobal.drawOutlinedBoundingBox(box, c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, 255);
                if (e instanceof EntityLivingBase) {
                    float eye = e.getEyeHeight();
                    double ey = iy - cy + eye;
                    if (eyeLine.on()) {
                        int r = eyeColor.argb();
                        RenderGlobal.drawOutlinedBoundingBox(new AxisAlignedBB(box.minX, ey - 0.01, box.minZ, box.maxX, ey + 0.01, box.maxZ),
                                r >> 16 & 0xFF, r >> 8 & 0xFF, r & 0xFF, 255);
                    }
                    if (lookArrow.on()) {
                        Vec3 look = e.getLook(pt);
                        int b = lookColor.argb();
                        double sx = ix - cx, sz = iz - cz;
                        Tessellator t = Tessellator.getInstance();
                        WorldRenderer wr = t.getWorldRenderer();
                        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
                        wr.pos(sx, ey, sz).color(b >> 16 & 0xFF, b >> 8 & 0xFF, b & 0xFF, 255).endVertex();
                        wr.pos(sx + look.xCoord * 2, ey + look.yCoord * 2, sz + look.zCoord * 2).color(b >> 16 & 0xFF, b >> 8 & 0xFF, b & 0xFF, 255).endVertex();
                        t.draw();
                    }
                }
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
}
