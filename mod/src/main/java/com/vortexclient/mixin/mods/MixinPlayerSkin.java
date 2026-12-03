package com.vortexclient.mixin.mods;

import com.vortexclient.config.ClientSettings;
import com.vortexclient.gui.lobby.Capes;
import com.vortexclient.util.SkinManager;
import com.vortexclient.util.Skins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sun Client looks in game. Your own player wears your Sun Client skin and cape (offline accounts would be Steve).
 * Players you added by Sun code (party or friends) wear the skin and cape their code describes. Only Sun Client
 * players who know each other's codes see this; nothing is sent anywhere.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class MixinPlayerSkin {
    @Inject(method = "getLocationSkin()Lnet/minecraft/util/ResourceLocation;", at = @At("HEAD"), cancellable = true, require = 0)
    private void vortex$skin(CallbackInfoReturnable<ResourceLocation> cir) {
        if (mine()) { if (SkinManager.hasCustom()) cir.setReturnValue(SkinManager.skin()); return; }
        ClientSettings.Member m = known();
        if (m != null) { Skins.Entry e = Skins.get(m.skin.isEmpty() ? m.name : m.skin); if (e.real) cir.setReturnValue(e.texture); }
    }

    @Inject(method = "getSkinType", at = @At("HEAD"), cancellable = true, require = 0)
    private void vortex$model(CallbackInfoReturnable<String> cir) {
        if (mine()) { if (SkinManager.hasCustom()) cir.setReturnValue(SkinManager.slim() ? "slim" : "default"); return; }
        ClientSettings.Member m = known();
        if (m != null) { Skins.Entry e = Skins.get(m.skin.isEmpty() ? m.name : m.skin); if (e.real) cir.setReturnValue(e.slim ? "slim" : "default"); }
    }

    @Inject(method = "getLocationCape", at = @At("HEAD"), cancellable = true, require = 0)
    private void vortex$cape(CallbackInfoReturnable<ResourceLocation> cir) {
        ResourceLocation r = null;
        if (mine()) r = Capes.texture(ClientSettings.get().cape);
        else {
            ClientSettings.Member m = known();
            if (m != null) r = Capes.texture(m.cape);
            // any other Sun Client player (looked up through SunNet)
            if (r == null) {
                String c = com.vortexclient.util.Cosmetics.capeOf(((AbstractClientPlayer) (Object) this).getName());
                if (c != null) r = Capes.texture(c);
            }
        }
        if (r != null) cir.setReturnValue(r);
    }

    private boolean mine() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.thePlayer != null && (Object) this == mc.thePlayer;
    }

    private ClientSettings.Member known() {
        // your SunNet party and friends, by the Minecraft name they play with
        return com.vortexclient.util.SunPeople.find(((AbstractClientPlayer) (Object) this).getName());
    }
}
