package com.sunclient.mixin;

import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Collection;
import java.util.Set;

@Mixin(Holder.Reference.class)
public interface HolderReferenceAccess<T> {
    @Invoker("bindValue") void sun$bindValue(T value);
    @Invoker("bindTags") void sun$bindTags(Collection<TagKey<T>> tags);
    @Accessor("tags") Set<TagKey<T>> sun$tags();
}
