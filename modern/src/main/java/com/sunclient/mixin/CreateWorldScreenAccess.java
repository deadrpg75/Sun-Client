package com.sunclient.mixin;

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** AutoTest presses "Create New World" for the bench world. */
@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenAccess {
    @Invoker("onCreate") void sun$create();
}
