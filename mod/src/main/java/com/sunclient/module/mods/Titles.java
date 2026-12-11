package com.sunclient.module.mods;

import com.sunclient.event.EventBus;
import com.sunclient.event.RenderGameOverlayEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.mixin.access.AccessorGuiIngame;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Titles: the big title / subtitle servers show ("Victory!", countdowns). Size, height, opacity, fades, shadow and a
 * background, or hide them. While the HUD is drawn the game's own title is blanked (Pre) and put back after (Post),
 * where this module draws it instead, so it works the same on Forge and Legacy Fabric.
 */
public class Titles extends Module {
    public static Titles INSTANCE;

    public final BoolSetting showTitle = add(new BoolSetting("Show titles", true));
    public final BoolSetting showSubtitle = add(new BoolSetting("Show subtitles", true));
    public final NumberSetting titleSize = add(new NumberSetting("Title size", 100, 25, 200, 5, "%"));
    public final NumberSetting subtitleSize = add(new NumberSetting("Subtitle size", 100, 25, 200, 5, "%"));
    public final NumberSetting height = add(new NumberSetting("Height on screen", 50, 10, 90, 1, "%"));
    public final NumberSetting opacity = add(new NumberSetting("Opacity", 100, 10, 100, 5, "%"));
    public final BoolSetting fades = add(new BoolSetting("Fade in and out", true));
    public final BoolSetting shadow = add(new BoolSetting("Text shadow", true));
    public final BoolSetting background = add(new BoolSetting("Background", false));
    public final ColorSetting backgroundColor = add(new ColorSetting("Background color", 0x66000000));

    private String title, subtitle;

    public Titles() {
        super("Titles", "Resize, move, fade or hide the big titles servers show", Category.MODS, false);
        withId("titles");
        INSTANCE = this;
        EventBus.register(this);
    }

    private AccessorGuiIngame gui() {
        return mc.ingameGUI instanceof AccessorGuiIngame ? (AccessorGuiIngame) mc.ingameGUI : null;
    }

    @SubscribeEvent
    public void pre(RenderGameOverlayEvent.Pre e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL || !isEnabled()) return;
        AccessorGuiIngame g = gui();
        if (g == null) return;
        title = g.sun$title();
        subtitle = g.sun$subtitle();
        g.sun$setTitle("");
        g.sun$setSubtitle("");
    }

    @SubscribeEvent
    public void post(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL) return;
        AccessorGuiIngame g = gui();
        if (g == null || title == null) return;
        g.sun$setTitle(title);
        g.sun$setSubtitle(subtitle);
        String t = title, s = subtitle;
        title = subtitle = null;
        if (!isEnabled()) return;
        int timer = g.sun$timer();
        if (timer <= 0) return;
        float age = timer - e.partialTicks;
        float a = 1f;
        if (fades.on()) {
            int in = g.sun$fadeIn(), stay = g.sun$stay(), out = g.sun$fadeOut();
            if (timer > out + stay && in > 0) a = (in + stay + out - age) / in;
            if (timer <= out && out > 0) a = age / out;
        }
        a = Math.max(0, Math.min(1, a)) * opacity.getFloat() / 100f;
        int alpha = (int) (a * 255);
        if (alpha <= 8) return;
        FontRenderer fr = mc.fontRendererObj;
        float cx = e.resolution.getScaledWidth() / 2f;
        float cy = e.resolution.getScaledHeight() * height.getFloat() / 100f;
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, cy, 0);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        if (showTitle.on() && t != null && !t.isEmpty()) draw(fr, t, 4f * titleSize.getFloat() / 100f, -10, alpha);
        if (showSubtitle.on() && s != null && !s.isEmpty()) draw(fr, s, 2f * subtitleSize.getFloat() / 100f, 5, alpha);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private void draw(FontRenderer fr, String s, float scale, float y, int alpha) {
        GlStateManager.pushMatrix();
        GlStateManager.scale(scale, scale, 1);
        int w = fr.getStringWidth(s);
        if (background.on()) {
            int c = backgroundColor.argb();
            int ba = (int) (((c >>> 24) & 255) * alpha / 255f);
            Gui.drawRect(-w / 2 - 3, (int) y - 2, w / 2 + 3, (int) y + 10, ba << 24 | (c & 0xFFFFFF));
            GlStateManager.enableBlend();
        }
        fr.drawString(s, -w / 2f, y, 0xFFFFFF | alpha << 24, shadow.on());
        GlStateManager.popMatrix();
    }
}
