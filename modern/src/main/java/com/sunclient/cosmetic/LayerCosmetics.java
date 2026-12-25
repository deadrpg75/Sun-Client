package com.sunclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.util.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;

/** Puts Sun Client outfits (everything but the cape, which the vanilla cape layer draws) on players in the world. */
public final class LayerCosmetics extends RenderLayer<AvatarRenderState, PlayerModel> {
    private final java.util.Map<PlayerModel, ModelPlayer> parts = new java.util.IdentityHashMap<>();

    public LayerCosmetics(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yRot, float xRot) {
        if (s.isInvisible) return;
        Fit fit = fitFor(s.id);
        if (fit == null || fit.isEmpty()) return;
        PlayerModel model = getParentModel();
        model.setupAnim(s);
        ModelPlayer m = parts.computeIfAbsent(model, k -> new ModelPlayer(k.root()));
        Wardrobe.Motion mo = new Wardrobe.Motion();
        mo.helmet = !s.headEquipment.isEmpty();
        mo.chestplate = !s.chestEquipment.isEmpty();
        mo.boots = !s.feetEquipment.isEmpty();
        mo.speed = Math.min(1, s.walkAnimationSpeed);
        mo.dead = Math.min(1, s.deathTime / 6);
        mo.seed = s.id;
        mo.cape = s.showCape && s.skin.cape() != null && !s.chestEquipment.is(net.minecraft.world.item.Items.ELYTRA);
        GL.begin(pose, GL.sinkOf(out), light, Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        try {
            Wardrobe.render(m, fit, mo, s.skin.model() == PlayerModelType.SLIM);
        } finally {
            GL.end();
        }
    }

    /** Wears this player Sun Client wings? Then their cape hangs a little further out. */
    public static boolean wings(int id) {
        Fit f = fitFor(id);
        return f != null && f.get(Slot.WINGS) != null;
    }

    /** The outfit of the player with this entity id: yours from your settings, others' from SunNet. */
    static Fit fitFor(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Entity e = mc.level.getEntity(id);
        if (!(e instanceof Player p)) return null;
        Fit f = p == mc.player ? Catalog.mine() : Cosmetics.fitOf(p.getGameProfile().name());
        if (f == null) return null;
        f = Fit.parse(f.toString());
        f.set(Slot.CAPE, null);
        f.set(Slot.PET, null);
        f.set(Slot.PET_EMOTE, null);
        return f;
    }
}
