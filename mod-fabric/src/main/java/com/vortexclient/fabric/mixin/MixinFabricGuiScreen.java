package com.vortexclient.fabric.mixin;

import com.vortexclient.event.EventBus;
import com.vortexclient.event.GuiScreenEvent;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.util.List;

/** Screen input, init, button actions and background (Forge: GuiScreenEvent). */
@Mixin(GuiScreen.class)
public abstract class MixinFabricGuiScreen {
    @Shadow protected List<GuiButton> buttonList;

    private GuiScreen sun$self() { return (GuiScreen) (Object) this; }

    @Redirect(method = "handleInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;handleMouseInput()V"))
    private void sun$mouse(GuiScreen gui) throws IOException {
        if (EventBus.post(new GuiScreenEvent.MouseInputEvent.Pre(gui))) return;
        gui.handleMouseInput();
        if (gui == gui.mc.currentScreen) EventBus.post(new GuiScreenEvent.MouseInputEvent.Post(gui));
    }

    @Redirect(method = "handleInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;handleKeyboardInput()V"))
    private void sun$keyboard(GuiScreen gui) throws IOException {
        if (EventBus.post(new GuiScreenEvent.KeyboardInputEvent.Pre(gui))) return;
        gui.handleKeyboardInput();
        if (gui == gui.mc.currentScreen) EventBus.post(new GuiScreenEvent.KeyboardInputEvent.Post(gui));
    }

    @Redirect(method = "setWorldAndResolution", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;initGui()V"))
    private void sun$init(GuiScreen gui) {
        EventBus.post(new GuiScreenEvent.InitGuiEvent.Pre(gui, buttonList));
        gui.initGui();
        GuiScreenEvent.InitGuiEvent.Post post = new GuiScreenEvent.InitGuiEvent.Post(gui, buttonList);
        EventBus.post(post);
        buttonList = post.buttonList;
    }

    @Redirect(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;actionPerformed(Lnet/minecraft/client/gui/GuiButton;)V"))
    private void sun$action(GuiScreen gui, GuiButton button) throws IOException {
        GuiScreenEvent.ActionPerformedEvent.Pre e = new GuiScreenEvent.ActionPerformedEvent.Pre(gui, button, buttonList);
        if (!EventBus.post(e)) ((com.vortexclient.fabric.mixin.AccessorFabricGuiScreen) gui).sun$actionPerformed(e.button);
    }

    @Inject(method = "drawWorldBackground", at = @At("RETURN"))
    private void sun$background(int tint, CallbackInfo ci) {
        EventBus.post(new GuiScreenEvent.BackgroundDrawnEvent(sun$self()));
    }
}
