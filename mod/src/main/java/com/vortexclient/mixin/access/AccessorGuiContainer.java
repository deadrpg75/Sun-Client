package com.vortexclient.mixin.access;

import net.minecraft.client.gui.inventory.GuiContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** GuiContainer's protected layout fields (named correctly on Forge and Legacy Fabric). */
@Mixin(GuiContainer.class)
public interface AccessorGuiContainer {
    @Accessor("guiLeft") int sun$guiLeft();
    @Accessor("guiTop") int sun$guiTop();
    @Accessor("xSize") int sun$xSize();
    @Accessor("ySize") int sun$ySize();
}
