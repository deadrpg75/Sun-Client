package com.sunclient.mixin;

import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** Lets a mod added while playing join the game's client-side lists, and leave them again. */
@Mixin(MappedRegistry.class)
public interface MappedRegistryAccess<T> {
    @Accessor("byId") ObjectList<Holder.Reference<T>> sun$byId();
    @Accessor("toId") Reference2IntMap<T> sun$toId();
    @Accessor("byLocation") Map<ResourceLocation, Holder.Reference<T>> sun$byLocation();
    @Accessor("byKey") Map<ResourceKey<T>, Holder.Reference<T>> sun$byKey();
    @Accessor("byValue") Map<T, Holder.Reference<T>> sun$byValue();
    @Accessor("registrationInfos") Map<ResourceKey<T>, RegistrationInfo> sun$infos();
    @Accessor("frozen") boolean sun$frozen();
    @Accessor("frozen") void sun$setFrozen(boolean frozen);
}
