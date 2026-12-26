package com.sunclient.mixin.mods;

import net.minecraft.entity.Entity;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge's armour texture lookup formats the texture path with String.format (twice) and makes a map lookup for every
 * worn piece, every frame. Plain vanilla armour always ends up with the same texture per material, layer and overlay,
 * so those are kept in an array; other armour items (which can pick their own texture) go the usual way.
 */
@Mixin(net.minecraft.client.renderer.entity.layers.LayerArmorBase.class)
public abstract class MixinArmourTexture {
    @Unique private static final ResourceLocation[] sun$cache = new ResourceLocation[128];

    @Inject(method = "getArmorResource(Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;ILjava/lang/String;)Lnet/minecraft/util/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void sun$armour(Entity entity, ItemStack stack, int slot, String type, CallbackInfoReturnable<ResourceLocation> cir) {
        if (stack == null || stack.getItem() == null || stack.getItem().getClass() != ItemArmor.class) return;
        if (type != null && !"overlay".equals(type)) return;
        ItemArmor.ArmorMaterial m = ((ItemArmor) stack.getItem()).getArmorMaterial();
        if (m.getClass() != ItemArmor.ArmorMaterial.class || m.getName().indexOf(':') >= 0) return;   // added materials: usual way
        int i = m.ordinal() * 4 + (slot == 2 ? 2 : 0) + (type != null ? 1 : 0);
        if (i < 0 || i >= sun$cache.length) return;
        ResourceLocation r = sun$cache[i];
        if (r == null) {
            r = new ResourceLocation("minecraft", "textures/models/armor/" + m.getName() + "_layer_" + (slot == 2 ? 2 : 1) + (type != null ? "_overlay" : "") + ".png");
            sun$cache[i] = r;
        }
        cir.setReturnValue(r);
    }
}
