package com.sunclient.fabric.mixin.perf;

import com.sunclient.fabric.perf.Perf;
import com.sunclient.module.mods.SolarCore;
import net.minecraft.client.gui.FontRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Locale;

/**
 * Text drawing lowercases the whole string again for every colour code in it, to read one character. The lowercased
 * copy is kept for the string being drawn, so a line with five colour codes makes one copy instead of five (none if
 * it has no capitals).
 */
@Mixin(FontRenderer.class)
public abstract class MixinPerfFont {
    @Redirect(method = "renderStringAtPos", require = 0,
            at = @At(value = "INVOKE", target = "Ljava/lang/String;toLowerCase(Ljava/util/Locale;)Ljava/lang/String;"))
    private String sun$lower(String s, Locale locale) {
        return SolarCore.fontCodes() && locale == Locale.ENGLISH ? Perf.lower(s) : s.toLowerCase(locale);
    }
}
