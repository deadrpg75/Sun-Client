package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.ItemPhysics;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderEntityItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gravity (item physics). func_177077_a positions one dropped item (vanilla: translate + bob, spin around Y,
 * centre a flat stack) and returns how many copies doRender draws. Replaced with: no bob, fixed random yaw,
 * flat items rotated to lie face up (doRender's per-copy z offset then stacks them upward), tumbling in the air.
 */
@Mixin(RenderEntityItem.class)
public abstract class MixinItemPhysics {
    @Shadow protected abstract int func_177078_a(ItemStack stack);

    @Inject(method = "func_177077_a", at = @At("HEAD"), cancellable = true, require = 0)
    private void vortex$physics(EntityItem item, double x, double y, double z, float pt, IBakedModel model, CallbackInfoReturnable<Integer> cir) {
        if (!ItemPhysics.on()) return;
        ItemStack stack = item.getEntityItem();
        if (stack == null || stack.getItem() == null) { cir.setReturnValue(0); return; }
        ItemPhysics mod = ItemPhysics.INSTANCE;
        boolean block = model.isGui3d();
        int copies = func_177078_a(stack);
        float yaw = mod.randomTurn.on() ? (item.hoverStart * 57.295776f) % 360f : 0f;
        boolean resting = item.onGround || item.isInWater() && Math.abs(item.motionY) < 0.05;
        float groundScale = model.getItemCameraTransforms().getTransform(ItemCameraTransforms.TransformType.GROUND).scale.y;

        if (resting || !mod.tumble.on()) {
            if (block) {
                // doRender halves a block and centres it on this point: vanilla lifts it by 0.25 x the GROUND scale
                // (plus its bob), which puts the bottom exactly on the ground. Same lift, no bob.
                GlStateManager.translate((float) x, (float) y + 0.25f * groundScale + 0.002f, (float) z);
                GlStateManager.rotate(yaw, 0f, 1f, 0f);
            } else {
                GlStateManager.translate((float) x, (float) y + 0.02f, (float) z);
                GlStateManager.rotate(yaw, 0f, 1f, 0f);
                GlStateManager.rotate(-90f, 1f, 0f, 0f);                 // lie flat, front facing up
            }
        } else {
            float spin = (item.getAge() + pt) * 14f * mod.tumbleSpeed.getFloat() / 100f;
            GlStateManager.translate((float) x, (float) y + (block ? 0.25f * groundScale : 0.15f) + 0.05f, (float) z);
            GlStateManager.rotate(yaw, 0f, 1f, 0f);
            GlStateManager.rotate(spin % 360f, 1f, 0f, 0.35f);
        }
        GlStateManager.color(1f, 1f, 1f, 1f);
        cir.setReturnValue(copies);
    }
}
