package com.sunclient.mixin.mods;

import com.sunclient.module.mods.BossBar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.boss.BossStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Boss Bar: hidden while the module is off, otherwise drawn here with its options (same timer as vanilla). */
@Mixin(GuiIngame.class)
public abstract class MixinBossBar {
    @Inject(method = "renderBossHealth", at = @At("HEAD"), cancellable = true)
    private void sun$bossBar(CallbackInfo ci) {
        BossBar m = BossBar.INSTANCE;
        if (m == null) return;
        ci.cancel();
        if (BossStatus.bossName == null || BossStatus.statusBarTime <= 0) return;
        --BossStatus.statusBarTime;
        if (!m.isEnabled()) return;
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer fr = mc.fontRendererObj;
        ScaledResolution sr = new ScaledResolution(mc);
        float s = m.scale.getFloat() / 100f;
        GlStateManager.pushMatrix();
        GlStateManager.translate(sr.getScaledWidth() / 2f, 12 + m.yOffset.getFloat(), 0);
        GlStateManager.scale(s, s, 1);
        if (m.showBar.on()) {
            int c = m.barColor.argb();
            GlStateManager.color((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, 1f);
            mc.getTextureManager().bindTexture(Gui.icons);
            Gui g = (Gui) (Object) this;
            int fill = (int) (BossStatus.healthScale * 183);
            g.drawTexturedModalRect(-91, 0, 0, 74, 182, 5);
            g.drawTexturedModalRect(-91, 0, 0, 74, 182, 5);
            if (fill > 0) g.drawTexturedModalRect(-91, 0, 0, 79, fill, 5);
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
        String name = m.showName.on() ? BossStatus.bossName : "";
        if (m.showPercent.on()) name += (name.isEmpty() ? "" : " ") + Math.round(BossStatus.healthScale * 100) + "%";
        if (!name.isEmpty()) fr.drawString(name, -fr.getStringWidth(name) / 2f, -10, m.nameColor.argb(), m.shadow.on());
        GlStateManager.popMatrix();
        GlStateManager.color(1f, 1f, 1f, 1f);
        mc.getTextureManager().bindTexture(Gui.icons);
    }
}
