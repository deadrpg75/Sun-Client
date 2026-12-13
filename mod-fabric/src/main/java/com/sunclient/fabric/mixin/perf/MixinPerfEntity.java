package com.sunclient.fabric.mixin.perf;

import com.sunclient.fabric.perf.Perf;
import net.minecraft.entity.Entity;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Per-entity slots for the name tag cache. */
@Mixin(Entity.class)
public abstract class MixinPerfEntity implements Perf.EntityCache {
    @Unique private int sun$nameTick = -1;
    @Unique private IChatComponent sun$name;
    @Unique private String sun$nameText;

    @Override public int sun$nameTick() { return sun$nameTick; }
    @Override public IChatComponent sun$name() { return sun$name; }
    @Override public String sun$nameText() { return sun$nameText; }
    @Override public void sun$setName(int tick, IChatComponent name, String text) { sun$nameTick = tick; sun$name = name; sun$nameText = text; }
}
