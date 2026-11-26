package com.vortexclient.gui.lobby;

import com.vortexclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;

/** Elytra Wings on players in game: you when you wear them, and Sun code friends whose code says so. */
public class LayerWings implements LayerRenderer<AbstractClientPlayer> {
    private final Wings wings = new Wings();
    private final RenderPlayer renderer;

    public LayerWings(RenderPlayer renderer) { this.renderer = renderer; }

    public static String capeOf(AbstractClientPlayer p) {
        Minecraft mc = Minecraft.getMinecraft();
        ClientSettings s = ClientSettings.get();
        if (p == mc.thePlayer) return s.cape;
        for (ClientSettings.Member m : s.party) if (m.name.equalsIgnoreCase(p.getName())) return m.cape;
        for (ClientSettings.Member m : s.friends) if (m.name.equalsIgnoreCase(p.getName())) return m.cape;
        return null;
    }

    @Override
    public void doRenderLayer(AbstractClientPlayer p, float swing, float swingAmt, float pt, float age, float yaw, float pitch, float scale) {
        if (p.isInvisible() || !"wings".equals(capeOf(p))) return;
        GlStateManager.pushMatrix();
        if (p.isSneaking()) GlStateManager.translate(0, 0.2f, 0);
        GlStateManager.color(1, 1, 1, 1);
        float spread = p.onGround ? 0 : Math.min(1, (float) Math.abs(p.motionY) * 3);
        wings.render(scale, spread, 0);
        GlStateManager.popMatrix();
    }

    @Override
    public boolean shouldCombineTextures() { return false; }
}
