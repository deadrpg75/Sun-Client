package com.sunclient.mixin;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Options.class)
public interface OptionsAccess {
    @Mutable @Accessor("keyMappings") void sun$keys(KeyMapping[] keys);
}
