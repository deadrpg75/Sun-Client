package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.module.Modules;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wavy Capes: vanilla's cape pose, then bending strips instead of the single box. */
@Mixin(CapeLayer.class)
public abstract class WavyCapeMixin {
    @Shadow @Final private HumanoidModel<AvatarRenderState> model;
    @Shadow private boolean hasLayer(ItemStack stack, EquipmentClientInfo.LayerType type) { return false; }

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$wavy(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yRot, float xRot, CallbackInfo ci) {
        if (!Modules.WAVY_CAPES.on()) return;
        ci.cancel();
        if (s.isInvisible || !s.showCape || s.skin.cape() == null || hasLayer(s.chestEquipment, EquipmentClientInfo.LayerType.WINGS)) return;
        pose.pushPose();
        sun$out(pose, s);
        if (hasLayer(s.chestEquipment, EquipmentClientInfo.LayerType.HUMANOID)) pose.translate(0.0F, -0.053125F, 0.06875F);
        model.setupAnim(s);
        model.root().translateAndRotate(pose);
        model.body.translateAndRotate(pose);
        model.body.getChild("cape").translateAndRotate(pose);
        Modules.WAVY_CAPES.draw(pose, out, RenderTypes.entitySolid(s.skin.cape().texturePath()), light, s.ageInTicks, s.capeFlap, s.capeLean);
        pose.popPose();
    }

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER), require = 0)
    private void sun$plain(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yRot, float xRot, CallbackInfo ci) { sun$out(pose, s); }

    /** With wings on, the cape hangs clear of them. */
    @org.spongepowered.asm.mixin.Unique
    private static void sun$out(PoseStack pose, AvatarRenderState s) {
        if (com.sunclient.cosmetic.LayerCosmetics.wings(s.id)) pose.translate(0, 0, com.sunclient.cosmetic.Wardrobe.CAPE_OUT);
    }
}
