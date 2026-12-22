package com.sunclient.module.mods;

import com.sunclient.event.EventBus;
import com.sunclient.event.RenderGameOverlayEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/**
 * Damage Tint: the screen edges turn red (or any colour) as your health drops, so you notice low health without
 * looking at the hearts. Optional pulse when critical and a short flash when you take a hit. Drawn under the HUD.
 */
public class DamageTint extends Module {
    public static DamageTint INSTANCE;

    public final NumberSetting startBelow = add(new NumberSetting("Start below", 6, 1, 10, 0.5, " hearts"));
    public final ColorSetting color = add(new ColorSetting("Tint color", 0xFFE0242B));
    public final NumberSetting maxOpacity = add(new NumberSetting("Max opacity", 60, 5, 100, 5, "%"));
    public final ModeSetting style = add(new ModeSetting("Style", "Vignette", "Edges", "Full screen"));
    public final NumberSetting size = add(new NumberSetting("Vignette size", 35, 10, 60, 5, "%"));
    public final BoolSetting pulse = add(new BoolSetting("Pulse when critical", true));
    public final NumberSetting critical = add(new NumberSetting("Critical below", 3, 0.5, 10, 0.5, " hearts"));
    public final BoolSetting hitFlash = add(new BoolSetting("Flash when hit", true));
    public final NumberSetting flashOpacity = add(new NumberSetting("Flash opacity", 35, 5, 100, 5, "%"));

    public DamageTint() {
        super("Damage Tint", "Red edges at low health", Category.MODS, false);
        withId("damage_tint");
        INSTANCE = this;
        EventBus.register(this);
    }

    /** 0..1: how strong the tint is right now. */
    public float amount(float partialTicks) {
        if (mc.thePlayer == null) return 0;
        float hp = mc.thePlayer.getHealth() / 2f;                       // hearts
        float a = 0;
        float start = startBelow.getFloat();
        if (hp < start && hp > 0) a = Math.min(1f, (start - hp) / Math.max(0.5f, start));
        if (pulse.on() && hp > 0 && hp <= critical.getFloat()) {
            float t = (mc.thePlayer.ticksExisted + partialTicks) / 20f;
            a = Math.max(a, 0.55f + 0.45f * (float) Math.sin(t * Math.PI * 2 * 1.2));
        }
        a *= maxOpacity.getFloat() / 100f;
        if (hitFlash.on() && mc.thePlayer.hurtTime > 0 && mc.thePlayer.maxHurtTime > 0) {
            float f = (mc.thePlayer.hurtTime - partialTicks) / mc.thePlayer.maxHurtTime;
            a = Math.max(a, Math.max(0, f) * flashOpacity.getFloat() / 100f);
        }
        return Math.max(0, Math.min(1, a));
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Pre e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL || !isEnabled() || mc.thePlayer == null) return;
        if (mc.thePlayer.capabilities.isCreativeMode || mc.thePlayer.isSpectator()) return;
        float a = amount(e.partialTicks);
        if (a <= 0.003f) return;
        draw(e.resolution, a);
    }

    private void draw(ScaledResolution res, float a) {
        float w = res.getScaledWidth(), h = res.getScaledHeight();
        int rgb = color.argb() & 0xFFFFFF;
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);               // or the hotbar, drawn further back, is hidden
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        if (style.is("Full screen")) {
            quad(wr, 0, 0, w, 0, w, h, 0, h, r, g, b, a * 0.6f, a * 0.6f, a * 0.6f, a * 0.6f);
        } else {
            float d = Math.min(w, h) * (style.is("Edges") ? size.getFloat() / 300f : size.getFloat() / 100f);
            float inner = style.is("Edges") ? a * 0.0f : 0f;
            // four bands, solid at the edge, clear inside
            quad(wr, 0, 0, w, 0, w - d, d, d, d, r, g, b, a, a, inner, inner);           // top
            quad(wr, d, h - d, w - d, h - d, w, h, 0, h, r, g, b, inner, inner, a, a);   // bottom
            quad(wr, 0, 0, d, d, d, h - d, 0, h, r, g, b, a, inner, inner, a);           // left
            quad(wr, w - d, d, w, 0, w, h, w - d, h - d, r, g, b, inner, a, a, inner);   // right
        }
        t.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    /** One quad, corners clockwise from top left, with a per-corner alpha. */
    private static void quad(WorldRenderer wr, float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4,
                             float r, float g, float b, float a1, float a2, float a3, float a4) {
        wr.pos(x1, y1, 0).color(r, g, b, a1).endVertex();
        wr.pos(x4, y4, 0).color(r, g, b, a4).endVertex();
        wr.pos(x3, y3, 0).color(r, g, b, a3).endVertex();
        wr.pos(x2, y2, 0).color(r, g, b, a2).endVertex();
    }
}
