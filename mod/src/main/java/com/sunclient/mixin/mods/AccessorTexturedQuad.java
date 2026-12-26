package com.sunclient.mixin.mods;

import net.minecraft.client.model.TexturedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Model batching needs a quad's normal direction (mirrored boxes flip it). */
@Mixin(TexturedQuad.class)
public interface AccessorTexturedQuad {
    @Accessor("invertNormal")
    boolean sun$inverted();
}
