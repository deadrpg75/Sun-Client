package com.vortexclient.gui;

import com.vortexclient.util.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** The sun to the left of every Sun Client player's name tag (yours too, when your name tag shows). */
public final class NameTagIcons {
    public static final NameTagIcons INSTANCE = new NameTagIcons();

    private NameTagIcons() {}

    @SubscribeEvent
    public void specials(RenderLivingEvent.Specials.Post<EntityLivingBase> e) {
        if (!(e.entity instanceof EntityPlayer)) return;
        EntityPlayer p = (EntityPlayer) e.entity;
        Minecraft mc = Minecraft.getMinecraft();
        if (p == mc.getRenderViewEntity() || p.isInvisible() || p.riddenByEntity != null || !Minecraft.isGuiEnabled()) return;
        if (p.getDistanceSqToEntity(mc.getRenderViewEntity()) > 64 * 64) return;
        int color = Cosmetics.nameIcon(p.getName());
        if (color == 0) return;
        String name = p.getDisplayName().getFormattedText();
        name = com.vortexclient.module.mods.NickHider.apply(name);
        int w = mc.fontRendererObj.getStringWidth(name) / 2;
        float y = (float) e.y + p.height + 0.5f - (p.isSneaking() ? 0.25f : 0f);
        float s = 0.016666668f * 1.6f;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) e.x, y, (float) e.z);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0, 1, 0);
        GlStateManager.rotate((mc.gameSettings.thirdPersonView == 2 ? -1 : 1) * mc.getRenderManager().playerViewX, 1, 0, 0);
        GlStateManager.scale(-s, -s, s);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.disableDepth();
        int bg = name.endsWith("deadmau5") ? -10 : 0;
        RenderUtil.rect(-w - 11, bg - 1, 10, 9, 0x40000000);
        RenderUtil.icon("solar", -w - 10, bg - 0.5f, 8, color);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        RenderUtil.icon("solar", -w - 10, bg - 0.5f, 8, color);
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }
}
