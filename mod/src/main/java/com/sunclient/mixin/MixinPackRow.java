package com.sunclient.mixin;

import net.minecraft.client.resources.ResourcePackListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** An available resource pack is added by a click anywhere on its row, not only on its picture. */
@Mixin(ResourcePackListEntry.class)
public abstract class MixinPackRow {
    /** Not selected yet (it would show the arrow that adds it). */
    @Shadow protected abstract boolean func_148309_e();

    @ModifyVariable(method = "mousePressed", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int sun$wholeRow(int x) { return x > 32 && func_148309_e() ? 16 : x; }
}
