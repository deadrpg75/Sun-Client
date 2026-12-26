package com.sunclient.mixin.render;

import com.sunclient.util.Cosmetics;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The ☀ in front of every Sun Client player's name tag; Nick Hider on yours. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getNameTag(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;", at = @At("RETURN"), cancellable = true)
    private void sun$icon(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (!(entity instanceof Player p) || cir.getReturnValue() == null) return;
        Component c = cir.getReturnValue();
        if (p == net.minecraft.client.Minecraft.getInstance().player) c = com.sunclient.module.Modules.NICK_HIDER.tag(c);
        c = Cosmetics.nameTag(p.getGameProfile().name(), c);
        c = com.sunclient.module.Modules.TIER_TAGGER.decorate(p.getUUID(), c, false);
        if (c != cir.getReturnValue()) cir.setReturnValue(c);
    }
}
