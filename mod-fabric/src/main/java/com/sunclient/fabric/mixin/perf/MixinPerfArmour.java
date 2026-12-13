package com.sunclient.fabric.mixin.perf;

import com.sunclient.module.mods.SolarCore;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.item.ItemArmor;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Armour textures: every worn piece formats its texture path with String.format twice per frame and looks it up in a
 * map. Material x layer x overlay is a tiny set, so the locations are kept in an array.
 */
@Mixin(LayerArmorBase.class)
public abstract class MixinPerfArmour {
    @Unique private static final ResourceLocation[] sun$cache = new ResourceLocation[64];

    @Inject(method = "getArmorResource(Lnet/minecraft/item/ItemArmor;ZLjava/lang/String;)Lnet/minecraft/util/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$armour(ItemArmor armour, boolean legs, String overlay, CallbackInfoReturnable<ResourceLocation> cir) {
        if (!SolarCore.armour()) return;
        if (overlay != null && !"overlay".equals(overlay)) return;
        ItemArmor.ArmorMaterial m = armour.getArmorMaterial();
        int i = (m.ordinal() * 4) + (legs ? 2 : 0) + (overlay != null ? 1 : 0);
        if (i < 0 || i >= sun$cache.length) return;
        ResourceLocation r = sun$cache[i];
        if (r == null) {
            r = new ResourceLocation("textures/models/armor/" + m.getName() + "_layer_" + (legs ? 2 : 1) + (overlay != null ? "_overlay" : "") + ".png");
            sun$cache[i] = r;
        }
        cir.setReturnValue(r);
    }
}
