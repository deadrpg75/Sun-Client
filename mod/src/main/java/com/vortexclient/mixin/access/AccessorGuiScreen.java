package com.vortexclient.mixin.access;

import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** GuiScreen's protected tooltip drawing. */
@Mixin(GuiScreen.class)
public interface AccessorGuiScreen {
    @Invoker("drawHoveringText") void sun$drawHoveringText(List<String> lines, int x, int y);
}
