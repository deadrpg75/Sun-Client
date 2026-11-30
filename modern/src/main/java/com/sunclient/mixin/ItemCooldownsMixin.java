package com.sunclient.mixin;

import com.sunclient.hooks.ItemCooldownsAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;

/** Lets the Cooldowns HUD read how many ticks are left (vanilla only exposes a fraction). */
@Mixin(ItemCooldowns.class)
public abstract class ItemCooldownsMixin implements ItemCooldownsAccess.Duck {
    @Shadow @Final private Map<Identifier, ?> cooldowns;
    @Shadow private int tickCount;

    @Override public Object sun$instance(Identifier group) { return cooldowns.get(group); }
    @Override public int sun$tick() { return tickCount; }
}
