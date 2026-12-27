package com.sunclient.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.sunclient.hooks.Chords;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bindings with two keys (hooks/Chords): a press that completes a pair goes to that binding only. */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void sun$click(InputConstants.Key key, CallbackInfo ci) {
        if (Chords.pressed(key)) { ci.cancel(); return; }
        if (!com.sunclient.emote.Emotes.takes(key)) return;
        KeyMappingAccess k = (KeyMappingAccess) com.sunclient.SunClient.EMOTES;
        k.sun$clicks(k.sun$clicks() + 1);
        ci.cancel();
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void sun$set(InputConstants.Key key, boolean down, CallbackInfo ci) {
        if (Chords.state(key, down)) { ci.cancel(); return; }
        if (down && com.sunclient.emote.Emotes.takes(key)) { com.sunclient.SunClient.EMOTES.setDown(true); ci.cancel(); }
    }

    @Inject(method = "matches(Lnet/minecraft/client/input/KeyEvent;)Z", at = @At("HEAD"), cancellable = true)
    private void sun$matches(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
        Boolean b = Chords.matches((KeyMapping) (Object) this, InputConstants.getKey(e));
        if (b != null) cir.setReturnValue(b);
    }

    @Inject(method = "matchesMouse", at = @At("HEAD"), cancellable = true)
    private void sun$matchesMouse(MouseButtonEvent e, CallbackInfoReturnable<Boolean> cir) {
        Boolean b = Chords.matches((KeyMapping) (Object) this, InputConstants.Type.MOUSE.getOrCreate(e.button()));
        if (b != null) cir.setReturnValue(b);
    }

    @Inject(method = "getTranslatedKeyMessage", at = @At("HEAD"), cancellable = true)
    private void sun$name(CallbackInfoReturnable<Component> cir) {
        InputConstants.Key[] c = Chords.of((KeyMapping) (Object) this);
        if (c != null) cir.setReturnValue(Component.literal(Chords.name(c)));
    }

    @Inject(method = "isDefault", at = @At("HEAD"), cancellable = true)
    private void sun$isDefault(CallbackInfoReturnable<Boolean> cir) { if (Chords.of((KeyMapping) (Object) this) != null) cir.setReturnValue(false); }

    /** The Reset buttons of Controls. */
    @Inject(method = "setKey", at = @At("HEAD"))
    private void sun$setKey(InputConstants.Key key, CallbackInfo ci) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.options == null) return;            // options.txt is being read
        if (mc.gui.screen() instanceof Chords.Controls) Chords.drop((KeyMapping) (Object) this);
    }
}
