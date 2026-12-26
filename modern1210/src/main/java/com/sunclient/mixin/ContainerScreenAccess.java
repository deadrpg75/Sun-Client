package com.sunclient.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where an inventory sits on screen (for the Sun Client button next to it). */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
    @Accessor("leftPos") int sun$left();
    @Accessor("topPos") int sun$top();
    @Accessor("imageWidth") int sun$width();
    @Accessor("imageHeight") int sun$height();
}
