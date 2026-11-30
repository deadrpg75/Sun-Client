package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.module.Modules;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Shield and Hand View: move / shrink what's in your hands (first person only, purely visual). */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER, ordinal = 0))
    private void sun$hands(AbstractClientPlayer player, float f, float g, InteractionHand hand, float h, ItemStack stack, float i,
                           PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (stack.isEmpty()) return;
        if (Modules.HAND.on()) {
            boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            pose.translate((right ? 1 : -1) * Modules.HAND.offsetX.f(), Modules.HAND.offsetY.f(), 0);
        }
        if (Modules.LOW_SHIELD.on() && stack.is(Items.SHIELD)) {
            boolean blocking = player.isUsingItem() && player.getUseItem() == stack;
            if (!blocking || Modules.LOW_SHIELD.whileBlocking.on()) pose.translate(0, -Modules.LOW_SHIELD.height.f(), 0);
        }
    }
}
