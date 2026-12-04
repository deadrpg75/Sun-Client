package com.sunclient.mixin.render;

import net.minecraft.client.model.player.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerModel.class)
public interface PlayerModelAccess {
    @Accessor("slim")
    boolean sunclient$slim();
}
