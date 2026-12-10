package com.sunclient.mixin.mods;

import com.sunclient.module.mods.Items2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderEntityItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 2D Items: dropped items face the camera as flat pictures (blocks flattened too, if set). */
@Mixin(RenderEntityItem.class)
public abstract class MixinItems2D {
    @Shadow protected abstract int func_177078_a(ItemStack stack);

    @Inject(method = "func_177077_a", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$flat(EntityItem item, double x, double y, double z, float pt, IBakedModel model, CallbackInfoReturnable<Integer> cir) {
        if (!Items2D.on()) return;
        ItemStack stack = item.getEntityItem();
        if (stack == null || stack.getItem() == null) { cir.setReturnValue(0); return; }
        Items2D m = Items2D.INSTANCE;
        if (model.isGui3d() && !m.blocks.get()) return;
        float bob = m.bob.get() ? MathHelper.sin((item.getAge() + pt) / 10f + item.hoverStart) * 0.1f + 0.1f : 0.05f;
        float s = m.size.getFloat() / 100f;
        GlStateManager.translate((float) x, (float) y + bob + 0.15f * s, (float) z);
        GlStateManager.rotate(180f - Minecraft.getMinecraft().getRenderManager().playerViewY, 0, 1, 0);
        GlStateManager.scale(s, s, model.isGui3d() ? 0.04f : s);
        GlStateManager.color(1f, 1f, 1f, 1f);
        cir.setReturnValue(1);
    }
}
