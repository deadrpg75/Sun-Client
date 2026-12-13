package com.sunclient.fabric.mixin;

import com.sunclient.event.*;
import com.sunclient.fabric.FabricEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.Timer;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Startup, client / render ticks, raw mouse and key events and screen changes (Forge: FML hooks in Minecraft). */
@Mixin(Minecraft.class)
public abstract class MixinFabricMinecraft {
    @Shadow private Timer timer;
    @Shadow @org.spongepowered.asm.mixin.Final private java.util.List<net.minecraft.client.resources.IResourcePack> defaultResourcePacks;
    @Shadow public abstract void displayGuiScreen(GuiScreen screen);

    @Unique private boolean sun$keyPending, sun$reopening;

    @Unique private net.minecraft.client.resources.IResourcePack sun$pack;

    /** Sun Client's own assets, as the last built-in pack (above vanilla's, below the player's resource packs). */
    @Inject(method = "refreshResources", at = @At("HEAD"))
    private void sun$assets(CallbackInfo ci) {
        if (sun$pack == null) sun$pack = new com.sunclient.fabric.ModResourcePack("sunclient");
        defaultResourcePacks.remove(sun$pack);
        defaultResourcePacks.add(sun$pack);
    }

    /** Start right before the first screen opens (where Forge has finished loading mods), so our lobby replaces it. */
    @Inject(method = "startGame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;displayGuiScreen(Lnet/minecraft/client/gui/GuiScreen;)V"))
    private void sun$start(CallbackInfo ci) { FabricEntry.start(); }

    @Inject(method = "startGame", at = @At("RETURN"))
    private void sun$startLate(CallbackInfo ci) { FabricEntry.start(); }        // no-op once started

    /** OptiFine (OptiFabric) on macOS: keep it from changing the window off the main thread (fabric/OptiFineGuard). */
    @Inject(method = "createDisplay", at = @At("RETURN"), require = 0)
    private void sun$optifineAfterDisplay(CallbackInfo ci) { com.sunclient.fabric.OptiFineGuard.guard(); }

    @Inject(method = "runGameLoop", at = @At("HEAD"), require = 0)
    private void sun$optifineEachFrame(CallbackInfo ci) { com.sunclient.fabric.OptiFineGuard.guard(); }

    @Inject(method = "runTick", at = @At("HEAD"))
    private void sun$tickStart(CallbackInfo ci) { EventBus.post(new TickEvent.ClientTickEvent(TickEvent.Phase.START)); }

    @Inject(method = "runTick", at = @At("RETURN"))
    private void sun$tickEnd(CallbackInfo ci) { EventBus.post(new TickEvent.ClientTickEvent(TickEvent.Phase.END)); }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V"))
    private void sun$renderStart(CallbackInfo ci) { EventBus.post(new TickEvent.RenderTickEvent(TickEvent.Phase.START, timer.renderPartialTicks)); }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V", shift = At.Shift.AFTER))
    private void sun$renderEnd(CallbackInfo ci) { EventBus.post(new TickEvent.RenderTickEvent(TickEvent.Phase.END, timer.renderPartialTicks)); }

    /** Each mouse event in play goes past MouseEvent first; cancelled ones are skipped like Forge does. */
    @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;next()Z", remap = false))
    private boolean sun$mouseNext() {
        while (Mouse.next()) {
            if (!EventBus.post(new MouseEvent())) return true;
        }
        return false;
    }

    /** KeyInputEvent after Minecraft handled each key (Forge fires it at the end of every loop pass). */
    @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;next()Z", remap = false))
    private boolean sun$keyNext() {
        if (sun$keyPending) EventBus.post(new InputEvent.KeyInputEvent());
        sun$keyPending = Keyboard.next();
        return sun$keyPending;
    }

    @Inject(method = "displayGuiScreen", at = @At("HEAD"), cancellable = true)
    private void sun$open(GuiScreen screen, CallbackInfo ci) {
        if (sun$reopening) return;
        GuiOpenEvent e = new GuiOpenEvent(screen);
        if (EventBus.post(e)) { ci.cancel(); return; }
        if (e.gui != screen) {
            ci.cancel();
            sun$reopening = true;
            try { displayGuiScreen(e.gui); } finally { sun$reopening = false; }
        }
    }
}
