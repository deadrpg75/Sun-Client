package com.sunclient.mixin.mods;

import com.sunclient.module.mods.SkinLayers3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D Skins: hides the flat outer layer while ModelPlayer draws, then draws the voxel version in its place. */
@Mixin(ModelPlayer.class)
public abstract class MixinSkinLayers3D {
    @Shadow private boolean smallArms;
    @Unique private int sun$mask;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void sun$hide(Entity e, float a, float b, float c, float d, float f, float scale, CallbackInfo ci) {
        sun$mask = SkinLayers3D.before((ModelPlayer) (Object) this, e, smallArms, 0x3F);
    }

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void sun$draw(Entity e, float a, float b, float c, float d, float f, float scale, CallbackInfo ci) {
        int m = sun$mask;
        sun$mask = 0;
        SkinLayers3D.after((ModelPlayer) (Object) this, e, m, scale);
    }

    // first person: the arm you see
    @Inject(method = "renderRightArm", at = @At("HEAD"), require = 0)
    private void sun$hideRight(CallbackInfo ci) { sun$mask = arm(1 << SkinLayers3D.RIGHT_SLEEVE); }

    @Inject(method = "renderRightArm", at = @At("TAIL"), require = 0)
    private void sun$drawRight(CallbackInfo ci) {
        int m = sun$mask; sun$mask = 0; SkinLayers3D.after((ModelPlayer) (Object) this, null, m, 0.0625f);
        com.sunclient.cosmetic.Wardrobe.firstPersonGlove(((ModelPlayer) (Object) this).bipedRightArm, com.sunclient.cosmetic.Catalog.worn(com.sunclient.cosmetic.Slot.GLOVES), true, smallArms);
    }

    @Inject(method = "renderLeftArm", at = @At("HEAD"), require = 0)
    private void sun$hideLeft(CallbackInfo ci) { sun$mask = arm(1 << SkinLayers3D.LEFT_SLEEVE); }

    @Inject(method = "renderLeftArm", at = @At("TAIL"), require = 0)
    private void sun$drawLeft(CallbackInfo ci) {
        int m = sun$mask; sun$mask = 0; SkinLayers3D.after((ModelPlayer) (Object) this, null, m, 0.0625f);
        com.sunclient.cosmetic.Wardrobe.firstPersonGlove(((ModelPlayer) (Object) this).bipedLeftArm, com.sunclient.cosmetic.Catalog.worn(com.sunclient.cosmetic.Slot.GLOVES), false, smallArms);
    }

    @Unique
    private int arm(int part) {
        SkinLayers3D m = SkinLayers3D.INSTANCE;
        if (m == null || !m.firstPerson.on()) return 0;
        return SkinLayers3D.before((ModelPlayer) (Object) this, null, smallArms, part);
    }
}
