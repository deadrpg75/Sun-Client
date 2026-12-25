package com.sunclient.mixin.access;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** GuiScreen's protected tooltip drawing, buttons and click. */
@Mixin(GuiScreen.class)
public interface AccessorGuiScreen {
    @Invoker("drawHoveringText") void sun$drawHoveringText(List<String> lines, int x, int y);
    @Accessor("buttonList") List<GuiButton> sun$buttons();
    @Invoker("mouseClicked") void sun$mouseClicked(int x, int y, int button);
}
