package com.sunclient.mixin;

import it.unimi.dsi.fastutil.objects.ReferenceSet;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Collection;

@Mixin(Holder.Reference.class)
public interface HolderReferenceAccess<T> {
    @Invoker("bindValue") void sun$bindValue(T value);
    @Invoker("bindTags") void sun$bindTags(Collection<TagKey<T>> tags);
    @Accessor("tags") ReferenceSet<TagKey<T>> sun$tags();
}
