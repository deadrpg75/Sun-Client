package com.vortexclient.fabric.mixin;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.io.IOException;

@Mixin(GuiScreen.class)
public interface AccessorFabricGuiScreen {
    @Invoker("actionPerformed") void sun$actionPerformed(GuiButton button) throws IOException;
}
