package com.sunclient.mixin.mods;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.TexturedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Model batching reads a box's quads to build its geometry once. */
@Mixin(ModelBox.class)
public interface AccessorModelBox {
    @Accessor("quadList")
    TexturedQuad[] sun$quads();
}
