package com.sunclient.mixin.mods;

import net.minecraft.client.resources.ResourcePackListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The pack's display name (Pack Organizer search / sort). */
@Mixin(ResourcePackListEntry.class)
public interface AccessorPackEntry {
    @Invoker("func_148312_b") String sun$name();
}
