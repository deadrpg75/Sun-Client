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
        if (hasLayer(s.chestEquipment, EquipmentClientInfo.LayerType.HUMANOID)) pose.translate(0.0F, -0.053125F, 0.06875F);
        model.setupAnim(s);
        model.root().translateAndRotate(pose);
        model.body.translateAndRotate(pose);
        model.body.getChild("cape").translateAndRotate(pose);
        Modules.WAVY_CAPES.draw(pose, out, RenderTypes.entitySolid(s.skin.cape().texturePath()), light, s.ageInTicks, s.capeFlap, s.capeLean);
        pose.popPose();
    }
}
