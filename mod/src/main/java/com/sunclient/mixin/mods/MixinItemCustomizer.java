package com.sunclient.mixin.mods;

import com.sunclient.module.mods.ItemCustomizer;
import com.sunclient.module.mods.OldVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Item Customizer (hand item position / size / turn, no switch animation, hide empty hand) and 1.7 swing-while-using. */
@Mixin(ItemRenderer.class)
public abstract class MixinItemCustomizer {
    @Shadow private float equippedProgress;
    @Shadow private float prevEquippedProgress;
    @Shadow private ItemStack itemToRender;
    @Shadow protected abstract void transformFirstPersonItem(float equip, float swing);
    private float sun$pt;

    @Inject(method = "renderItemInFirstPerson", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$head(float pt, CallbackInfo ci) {
        sun$pt = pt;
        if (!ItemCustomizer.on()) return;
        if (ItemCustomizer.INSTANCE.noEquip.get()) { equippedProgress = prevEquippedProgress = 1f; }
        if (itemToRender == null && ItemCustomizer.INSTANCE.hideEmptyHand.get()) ci.cancel();
    }

    @Inject(method = "renderItemInFirstPerson", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemRenderer;renderItem(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V"), require = 0)
    private void sun$place(float pt, CallbackInfo ci) {
        if (!ItemCustomizer.on()) return;
        ItemCustomizer m = ItemCustomizer.INSTANCE;
        GlStateManager.translate(m.x.getFloat() / 100f, m.y.getFloat() / 100f, -m.z.getFloat() / 100f);
        GlStateManager.rotate(m.rotX.getFloat(), 1, 0, 0);
        GlStateManager.rotate(m.rotY.getFloat(), 0, 1, 0);
        GlStateManager.rotate(m.rotZ.getFloat(), 0, 0, 1);
        float s = m.scale.getFloat() / 100f;
        GlStateManager.scale(s, s, s);
    }

    @Inject(method = "updateEquippedItem", at = @At("RETURN"), require = 0)
    private void sun$noEquip(CallbackInfo ci) {
        if (ItemCustomizer.on() && ItemCustomizer.INSTANCE.noEquip.get()) { equippedProgress = prevEquippedProgress = 1f; }
    }

    /** 1.7: while using an item the hand still swings (vanilla passes 0 as the swing progress there). */
    @Redirect(method = "renderItemInFirstPerson", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemRenderer;transformFirstPersonItem(FF)V"), require = 0)
    private void sun$swing(ItemRenderer self, float equip, float swing) {
        AbstractClientPlayer p = Minecraft.getMinecraft().thePlayer;
        if (swing == 0f && OldVisuals.on() && p != null && p.getItemInUseCount() > 0 && p.getHeldItem() != null) {
            boolean block = p.getHeldItem().getItemUseAction() == net.minecraft.item.EnumAction.BLOCK;
            if (block ? OldVisuals.INSTANCE.blockHit.get() : OldVisuals.INSTANCE.useSwing.get()) swing = p.getSwingProgress(sun$pt);
        }
        transformFirstPersonItem(equip, swing);
    }
}
