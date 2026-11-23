package com.vortexclient.mixin;

import net.minecraft.client.gui.GuiOptionSlider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiOptionSlider.class)
public interface GuiOptionSliderAccessor {
    @Accessor("sliderValue")
    float vortex$getSliderValue();
}
