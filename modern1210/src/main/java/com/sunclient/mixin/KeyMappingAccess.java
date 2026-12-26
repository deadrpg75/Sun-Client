package com.sunclient.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(KeyMapping.class)
public interface KeyMappingAccess {
    @Accessor("ALL") static Map<String, KeyMapping> sun$all() { throw new AssertionError(); }
    @Accessor("key") InputConstants.Key sun$key();
    @Accessor("clickCount") int sun$clicks();
    @Accessor("clickCount") void sun$clicks(int n);
}
