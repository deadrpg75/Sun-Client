package com.sunclient.hooks;

import com.sunclient.mixin.CooldownInstanceMixin;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

public final class ItemCooldownsAccess {
    private ItemCooldownsAccess() {}

    public interface Duck {
        Object sun$instance(ResourceLocation group);
        int sun$tick();
    }

    public static int remaining(ItemCooldowns c, ItemStack stack, float partial) {
        Duck d = (Duck) c;
        Object inst = d.sun$instance(c.getCooldownGroup(stack));
        if (!(inst instanceof CooldownInstanceMixin)) return 0;
        return Math.max(0, Math.round(((CooldownInstanceMixin) inst).sun$endTime() - (d.sun$tick() + partial)));
    }
}
