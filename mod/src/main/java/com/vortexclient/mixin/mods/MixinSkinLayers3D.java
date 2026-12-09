package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.SkinLayers3D;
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
    @Unique private int vortex$mask;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void vortex$hide(Entity e, float a, float b, float c, float d, float f, float scale, CallbackInfo ci) {
        vortex$mask = SkinLayers3D.before((ModelPlayer) (Object) this, e, smallArms, 0x3F);
    }

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void vortex$draw(Entity e, float a, float b, float c, float d, float f, float scale, CallbackInfo ci) {
        int m = vortex$mask;
        vortex$mask = 0;
        SkinLayers3D.after((ModelPlayer) (Object) this, e, m, scale);
    }

    // first person: the arm you see
    @Inject(method = "renderRightArm", at = @At("HEAD"), require = 0)
    private void vortex$hideRight(CallbackInfo ci) { vortex$mask = arm(1 << SkinLayers3D.RIGHT_SLEEVE); }

    @Inject(method = "renderRightArm", at = @At("TAIL"), require = 0)
    private void vortex$drawRight(CallbackInfo ci) {
        int m = vortex$mask; vortex$mask = 0; SkinLayers3D.after((ModelPlayer) (Object) this, null, m, 0.0625f);
        com.vortexclient.cosmetic.Wardrobe.firstPersonGlove(((ModelPlayer) (Object) this).bipedRightArm, com.vortexclient.cosmetic.Catalog.worn(com.vortexclient.cosmetic.Slot.GLOVES), true, smallArms);
    }

    @Inject(method = "renderLeftArm", at = @At("HEAD"), require = 0)
    private void vortex$hideLeft(CallbackInfo ci) { vortex$mask = arm(1 << SkinLayers3D.LEFT_SLEEVE); }

    @Inject(method = "renderLeftArm", at = @At("TAIL"), require = 0)
    private void vortex$drawLeft(CallbackInfo ci) {
        int m = vortex$mask; vortex$mask = 0; SkinLayers3D.after((ModelPlayer) (Object) this, null, m, 0.0625f);
        com.vortexclient.cosmetic.Wardrobe.firstPersonGlove(((ModelPlayer) (Object) this).bipedLeftArm, com.vortexclient.cosmetic.Catalog.worn(com.vortexclient.cosmetic.Slot.GLOVES), false, smallArms);
    }

    @Unique
    private int arm(int part) {
        SkinLayers3D m = SkinLayers3D.INSTANCE;
        if (m == null || !m.firstPerson.on()) return 0;
        return SkinLayers3D.before((ModelPlayer) (Object) this, null, smallArms, part);
    }
}
