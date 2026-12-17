package com.sunclient.mixin.mods;

import com.sunclient.module.mods.TabEditor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tab Editor: size, background opacity, ping as a number, header / footer, heads, your own name. */
@Mixin(GuiPlayerTabOverlay.class)
public abstract class MixinTabEditor {
    @Shadow private IChatComponent header;
    @Shadow private IChatComponent footer;
    private IChatComponent sun$header, sun$footer;

    @Inject(method = "renderPlayerlist", at = @At("HEAD"), require = 0)
    private void sun$begin(int width, Scoreboard sb, ScoreObjective obj, CallbackInfo ci) {
        sun$logos.clear();
        GlStateManager.pushMatrix();
        sun$header = header; sun$footer = footer;
        if (!TabEditor.on()) return;
        TabEditor t = TabEditor.INSTANCE;
        if (!t.header.get()) header = null;
        if (!t.footer.get()) footer = null;
        float s = t.scale.getFloat() / 100f;
        if (s != 1f) {                                  // scaled around the top centre, where the list hangs
            GlStateManager.translate(width / 2f, 10, 0);
            GlStateManager.scale(s, s, 1);
            GlStateManager.translate(-width / 2f, -10, 0);
        }
    }

    @Inject(method = "renderPlayerlist", at = @At("RETURN"), require = 0)
    private void sun$end(int width, Scoreboard sb, ScoreObjective obj, CallbackInfo ci) {
        header = sun$header; footer = sun$footer;
        GlStateManager.popMatrix();
    }

    @Redirect(method = "renderPlayerlist", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiPlayerTabOverlay;drawRect(IIIII)V"), require = 0)
    private void sun$rect(int l, int t, int r, int b, int color) {
        Gui.drawRect(l, t, r, b, TabEditor.on() ? TabEditor.INSTANCE.bg(color) : color);
    }

    @Redirect(method = "renderPlayerlist", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isIntegratedServerRunning()Z"), require = 0)
    private boolean sun$heads(Minecraft mc) {
        // vanilla draws heads only when (integrated server || encrypted connection); this answers the first part
        if (TabEditor.on() && !TabEditor.INSTANCE.heads.get()) return false;
        return mc.isIntegratedServerRunning();
    }

    @Redirect(method = "renderPlayerlist", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/NetworkManager;getIsencrypted()Z"), require = 0)
    private boolean sun$heads2(net.minecraft.network.NetworkManager nm) {
        if (TabEditor.on() && !TabEditor.INSTANCE.heads.get()) return false;
        return nm.getIsencrypted();
    }

    @Inject(method = "drawPing", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$ping(int width, int x, int y, NetworkPlayerInfo info, CallbackInfo ci) {
        if (!TabEditor.on() || TabEditor.INSTANCE.ping.is("Bars")) return;
        ci.cancel();
        if (TabEditor.INSTANCE.ping.is("Hidden")) return;
        int ms = info.getResponseTime();
        String s = ms + "";
        int c = 0xFFFFFF;
        if (TabEditor.INSTANCE.ping.is("Coloured number")) c = ms < 80 ? 0x55FF55 : ms < 150 ? 0xFFFF55 : ms < 300 ? 0xFFAA00 : 0xFF5555;
        Minecraft mc = Minecraft.getMinecraft();
        GlStateManager.pushMatrix();
        GlStateManager.translate(width + x - 1, y + 2, 0);
        GlStateManager.scale(0.5f, 0.5f, 1);
        mc.fontRendererObj.drawStringWithShadow(s, -mc.fontRendererObj.getStringWidth(s), 0, c);
        GlStateManager.popMatrix();
    }

    @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$you(NetworkPlayerInfo info, CallbackInfoReturnable<String> cir) {
        if (!TabEditor.on() || !TabEditor.INSTANCE.highlight.get()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null && info.getGameProfile() != null && mc.thePlayer.getUniqueID().equals(info.getGameProfile().getId()))
            cir.setReturnValue(TabEditor.INSTANCE.highlightCode() + "§l" + cir.getReturnValue().replaceAll("§.", ""));
    }

    /** Tier Tagger: the player's PvP tier after their name. */
    @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$tier(NetworkPlayerInfo info, CallbackInfoReturnable<String> cir) {
        if (info.getGameProfile() == null) return;
        String t = com.sunclient.module.mods.TierTagger.tabSuffix(info.getGameProfile().getId());
        if (!t.isEmpty()) cir.setReturnValue(cir.getReturnValue() + t);
    }

    /** Names that start with the Sun logo's space, and the logo colour (filled in getPlayerName, drawn below). */
    private static final java.util.Map<String, Integer> sun$logos = new java.util.HashMap<String, Integer>();
    /** Two spaces: room for the 8px logo, so every name lines up whether or not it has one. */
    private static final String SUN$INDENT = "  ";

    @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$logo(NetworkPlayerInfo info, CallbackInfoReturnable<String> cir) {
        if (!com.sunclient.config.ClientSettings.get().tabLogos || info.getGameProfile() == null) return;
        String n = SUN$INDENT + cir.getReturnValue();
        int c = com.sunclient.util.Cosmetics.tabIcon(info.getGameProfile().getName());
        if (c != 0) sun$logos.put(n, c);
        cir.setReturnValue(n);
    }

    @Redirect(method = "renderPlayerlist", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;drawStringWithShadow(Ljava/lang/String;FFI)I"), require = 0)
    private int sun$drawName(net.minecraft.client.gui.FontRenderer fr, String text, float x, float y, int color) {
        int r = fr.drawStringWithShadow(text, x, y, color);
        Integer c = text == null ? null : sun$logos.get(text);
        if (c != null) {
            com.sunclient.gui.RenderUtil.icon("solar", x, y - 0.5f, 8, c);
            net.minecraft.client.renderer.GlStateManager.color(1f, 1f, 1f, 1f);
            net.minecraft.client.renderer.GlStateManager.enableBlend();
        }
        return r;
    }
}
