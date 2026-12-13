package com.sunclient.fabric.mixin.perf;

import com.sunclient.fabric.perf.Perf;
import com.sunclient.module.mods.SolarCore;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Name tags: a player's display name is rebuilt for every frame it is drawn (team colours, a chat click event, a hover
 * event with an NBT compound turned into text, then the formatted string). The result only changes when the team or
 * name changes, so it is built once per client tick per entity.
 */
@Mixin(RendererLivingEntity.class)
public abstract class MixinPerfNameTag {
    @Redirect(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getDisplayName()Lnet/minecraft/util/IChatComponent;"))
    private IChatComponent sun$name(EntityLivingBase e) {
        if (!SolarCore.nameTags()) return e.getDisplayName();
        Perf.EntityCache c = (Perf.EntityCache) e;
        IChatComponent n = c.sun$name();
        if (n == null || c.sun$nameTick() != Perf.tick) {
            n = e.getDisplayName();
            c.sun$setName(Perf.tick, n, n.getFormattedText());
        }
        return n;
    }

    @Redirect(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IChatComponent;getFormattedText()Ljava/lang/String;"))
    private String sun$text(IChatComponent n, EntityLivingBase e) {
        Perf.EntityCache c = (Perf.EntityCache) e;
        return n == c.sun$name() && c.sun$nameText() != null ? c.sun$nameText() : n.getFormattedText();
    }
}
