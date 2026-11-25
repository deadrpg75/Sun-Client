package com.vortexclient.mixin;

import net.minecraft.client.gui.GuiResourcePackSelected;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The selected-packs list widget, for the "+ Crosshair" buttons (ClientEvents.packCrosshairButtons). */
@Mixin(GuiScreenResourcePacks.class)
public interface AccessorResourcePacks {
    @Accessor("selectedResourcePacksList")
    GuiResourcePackSelected vortex$selectedList();
}
