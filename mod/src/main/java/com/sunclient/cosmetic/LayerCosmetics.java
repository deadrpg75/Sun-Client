package com.sunclient.cosmetic;

import com.sunclient.util.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;

/** Outfits on players in game: you, and Sun Client players whose SunNet look says what they wear. */
public class LayerCosmetics implements LayerRenderer<AbstractClientPlayer> {
    private final RenderPlayer renderer;
    private final boolean slim;

    public LayerCosmetics(RenderPlayer renderer, boolean slim) { this.renderer = renderer; this.slim = slim; }

    @Override
    public void doRenderLayer(AbstractClientPlayer p, float swing, float swingAmt, float pt, float age, float yaw, float pitch, float scale) {
        if (p.isInvisible()) return;
        Fit fit = Cosmetics.fitOf(p.getName());
        if (fit == null || fit.isEmpty()) return;
        Wardrobe.Motion mo = new Wardrobe.Motion();
        mo.onGround = p.onGround || p.isInWater();
        mo.sneaking = p.isSneaking();
        mo.helmet = p.getCurrentArmor(3) != null;
        mo.chestplate = p.getCurrentArmor(2) != null;
        mo.boots = p.getCurrentArmor(0) != null;
        mo.dead = p.deathTime > 0 ? Math.min(1, (p.deathTime + pt - 1) / 6) : 0;
        mo.speed = Math.min(1, swingAmt);
        mo.vy = (float) (p.posY - p.prevPosY);
        mo.time = (p.ticksExisted + pt) / 20f;
        mo.seed = p.getEntityId();
        mo.cape = p.getLocationCape() != null && p.isWearing(net.minecraft.entity.player.EnumPlayerModelParts.CAPE);
        // flying creative / elytra-like falls spread the wings
        if (p.capabilities.isFlying) mo.onGround = false;
        GlStateManager.pushMatrix();
        GlStateManager.color(1, 1, 1, 1);
        Wardrobe.render((ModelPlayer) renderer.getMainModel(), fit, mo, slim);
        GlStateManager.popMatrix();
        GlStateManager.color(1, 1, 1, 1);
        Minecraft.getMinecraft().getTextureManager().bindTexture(p.getLocationSkin());
    }

    /** How much further out this player's cape hangs: clear of Sun Client wings when they wear them. */
    public static float capeOut(net.minecraft.entity.player.EntityPlayer p) {
        Fit f = Cosmetics.fitOf(p.getName());
        return f != null && f.get(Slot.WINGS) != null ? Wardrobe.CAPE_OUT + (p.getCurrentArmor(2) != null ? 1.1f / 16 : 0) : 0;
    }

    @Override
    public boolean shouldCombineTextures() { return false; }
}
