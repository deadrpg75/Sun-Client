package com.sunclient.module.mods;

import com.sunclient.event.EventBus;
import com.sunclient.event.RenderWorldLastEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import org.lwjgl.opengl.GL11;

/** Outlines every chunk around you so you can see where the 16x16 chunk grid is. */
public class ChunkBorders extends Module {
    private final NumberSetting radius = add(new NumberSetting("Radius", 3, 1, 8, 1, " chunks"));
    private final NumberSetting width = add(new NumberSetting("Line width", 1, 1, 4, 1, "px"));
    private final ColorSetting color = add(new ColorSetting("Line color", 0xFF4FC3F7));

    public ChunkBorders() {
        super("Chunk Borders", "Outlines the chunks around you", Category.MODS, false);
        withId("chunk_borders");
        EventBus.register(this);
    }

    @SubscribeEvent
    public void onWorldLast(RenderWorldLastEvent event) {
        if (!isEnabled() || mc.theWorld == null || mc.getRenderViewEntity() == null) return;
        Entity view = mc.getRenderViewEntity();
        RenderManager rm = mc.getRenderManager();
        double cx = rm.viewerPosX, cy = rm.viewerPosY, cz = rm.viewerPosZ;
        int chunkX = MathHelper.floor_double(view.posX) >> 4;
        int chunkZ = MathHelper.floor_double(view.posZ) >> 4;
        int r = radius.getInt();
        int c = color.argb();

        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.disableTexture2D();
        net.minecraft.client.renderer.GlStateManager.disableLighting();
        net.minecraft.client.renderer.GlStateManager.enableBlend();
        net.minecraft.client.renderer.GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        net.minecraft.client.renderer.GlStateManager.depthMask(false);
        GL11.glLineWidth(width.getFloat());
        try {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double x0 = (chunkX + dx) * 16, z0 = (chunkZ + dz) * 16;
                    AxisAlignedBB box = new AxisAlignedBB(x0, 0, z0, x0 + 16, 256, z0 + 16).offset(-cx, -cy, -cz);
                    RenderGlobal.drawOutlinedBoundingBox(box, c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, 255);
                }
            }
        } finally {
            GL11.glLineWidth(1f);
            net.minecraft.client.renderer.GlStateManager.depthMask(true);
            net.minecraft.client.renderer.GlStateManager.enableTexture2D();
            net.minecraft.client.renderer.GlStateManager.popMatrix();
        }
    }
}
