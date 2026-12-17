package com.sunclient.mixin;

import com.sunclient.module.Modules;
import com.sunclient.util.Stats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reads hits, totem pops and crit animations the server sends (combo, reach, totem tracker, particles). */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Shadow private ClientLevel level;

    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void sun$damage(ClientboundDamageEventPacket p, CallbackInfo ci) {
        Stats.damage(p.entityId(), p.sourceCauseId());
        com.sunclient.module.mods.SunCoach.onDamage(p.entityId(), p.sourceCauseId(), p.sourceDirectId());
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && p.sourceCauseId() == mc.player.getId() && p.entityId() != mc.player.getId() && level != null) {
            Entity target = level.getEntity(p.entityId());
            if (target != null && Modules.PARTICLES.on()) {
                if (Modules.PARTICLES.alwaysCrit.on()) mc.particleEngine.createTrackingEmitter(target, ParticleTypes.CRIT);
                if (Modules.PARTICLES.alwaysSharp.on()) mc.particleEngine.createTrackingEmitter(target, ParticleTypes.ENCHANTED_HIT);
            }
        }
    }

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void sun$entityEvent(ClientboundEntityEventPacket p, CallbackInfo ci) {
        if (level == null) return;
        Entity e = p.getEntity(level);
        if (e == null) return;
        com.sunclient.hooks.ShieldTint.entityEvent(e, p.getEventId());
        if (p.getEventId() == 35) { Modules.TOTEMS.popped(e, Stats.totemPop(e)); com.sunclient.module.mods.SunCoach.onTotem(e); }
        else if (p.getEventId() == 3) Stats.died(e);
    }

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void sun$crits(ClientboundAnimatePacket p, CallbackInfo ci) {
        if (!Modules.PARTICLES.on() || level == null) return;
        int action = p.getAction();
        if (action != 4 && action != 5) return;
        Entity e = level.getEntity(p.getId());
        if (e == null) return;
        int extra = Modules.PARTICLES.crit.i() - 1;
        for (int i = 0; i < extra; i++)
            Minecraft.getInstance().particleEngine.createTrackingEmitter(e, action == 4 ? ParticleTypes.CRIT : ParticleTypes.ENCHANTED_HIT);
    }
}
