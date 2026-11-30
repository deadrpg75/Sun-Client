package com.sunclient.mixin;

import com.sunclient.config.ClientSettings;
import com.sunclient.gui.SunTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The Sun Client title screen replaces the vanilla one (Solar Settings → Title screen). */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen sun$title(Screen screen) {
        if (screen instanceof TitleScreen && !(screen instanceof SunTitleScreen) && ClientSettings.get().titleScreen) return new SunTitleScreen();
        return screen;
    }
}
