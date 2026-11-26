package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** TNT Countdown: seconds left above every lit TNT, green when there's time, red when it's about to blow. */
public class TntCountdown extends Module {
    private final BoolSetting background = add(new BoolSetting("Background", true));
    private final BoolSetting throughWalls = add(new BoolSetting("Show through blocks", false));

    public TntCountdown() {
        super("TNT Countdown", "Time left above lit TNT", Category.MODS, true);
        withId("tnt_countdown");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onWorldLast(RenderWorldLastEvent event) {
        if (!isEnabled() || mc.theWorld == null) return;
        RenderManager rm = mc.getRenderManager();
        FontRenderer fr = mc.fontRendererObj;
        float pt = event.partialTicks;
        for (Entity o : mc.theWorld.loadedEntityList) {
            if (!(o instanceof EntityTNTPrimed)) continue;
            EntityTNTPrimed t = (EntityTNTPrimed) o;
            float secs = Math.max(0, (t.fuse - pt) / 20f);
            double x = t.lastTickPosX + (t.posX - t.lastTickPosX) * pt - rm.viewerPosX;
            double y = t.lastTickPosY + (t.posY - t.lastTickPosY) * pt - rm.viewerPosY + 1.35;
            double z = t.lastTickPosZ + (t.posZ - t.lastTickPosZ) * pt - rm.viewerPosZ;
            float k = Math.min(1, secs / 4f);
            int r = (int) (255 * Math.min(1, 2 * (1 - k))), g = (int) (255 * Math.min(1, 2 * k));
            int color = (r << 16) | (g << 8) | 0x30;
            String s = String.format("%.1fs", secs);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.rotate(-rm.playerViewY, 0, 1, 0);
            GlStateManager.rotate(rm.playerViewX * (mc.gameSettings.thirdPersonView == 2 ? -1 : 1), 1, 0, 0);
            float sc = 0.035f;
            GlStateManager.scale(-sc, -sc, sc);
            GlStateManager.disableLighting();
            if (throughWalls.on()) GlStateManager.disableDepth();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            int w = fr.getStringWidth(s) / 2;
            if (background.on()) net.minecraft.client.gui.Gui.drawRect(-w - 2, -2, w + 2, 9, 0x60000000);
            GlStateManager.enableTexture2D();
            fr.drawString(s, -w, 0, color, true);
            GlStateManager.enableDepth();
            GlStateManager.popMatrix();
        }
        GlStateManager.color(1, 1, 1, 1);
    }
}
