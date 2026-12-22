package com.sunclient.module.mods;

import com.sunclient.event.EventBus;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.shader.Shader;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.client.shader.ShaderUniform;
import net.minecraft.util.ResourceLocation;

/**
 * Blurs the world behind menus you open in game (Minecraft's own blur post shader, strength and fade adjustable).
 * Needs framebuffers (Video Settings → Use VBOs / Fast Render off in OptiFine); otherwise nothing happens.
 */
public class MenuBlur extends Module {
    public static MenuBlur INSTANCE;
    private static final ResourceLocation BLUR = new ResourceLocation("shaders/post/blur.json");
    public final NumberSetting strength = add(new NumberSetting("Strength", 8, 1, 20, 1, ""));
    public final NumberSetting fade = add(new NumberSetting("Fade in", 200, 0, 1000, 50, " ms"));
    public final BoolSetting chat = add(new BoolSetting("Blur behind chat", false));
    public final BoolSetting inventories = add(new BoolSetting("Blur behind inventories", true));
    private long openedAt;
    private boolean active;

    @Override public String problem() { return needsFramebuffer(); }

    public MenuBlur() {
        super("Menu Blur", "Blur the world behind menus", Category.MODS, false);
        withId("menu_blur");
        INSTANCE = this;
        EventBus.register(this);
    }

    private boolean wanted() {
        if (!isEnabled() || mc.theWorld == null || mc.currentScreen == null) return false;
        if (mc.currentScreen instanceof GuiChat) return chat.get();
        if (mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiContainer) return inventories.get();
        return !(MotionBlur.INSTANCE != null && MotionBlur.INSTANCE.isEnabled());
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START || mc.entityRenderer == null) return;
        boolean want = wanted();
        ShaderGroup g = mc.entityRenderer.getShaderGroup();
        boolean ours = g != null && g.getShaderGroupName().equals(BLUR.toString());
        if (want && !active) {
            if (g == null) {
                ((com.sunclient.mixin.access.AccessorEntityRenderer) mc.entityRenderer).sun$loadShader(BLUR);
                openedAt = System.currentTimeMillis();
                active = true;
            }
        } else if (!want && active) {
            if (ours) mc.entityRenderer.stopUseShader();
            active = false;
        }
        if (active && ours) {
            float t = fade.getFloat() <= 0 ? 1 : Math.min(1, (System.currentTimeMillis() - openedAt) / fade.getFloat());
            float r = strength.getFloat() * t;
            for (Shader s : ((com.sunclient.mixin.access.AccessorShaderGroup) g).sun$shaders()) {
                ShaderUniform u = s.getShaderManager().getShaderUniform("Radius");
                if (u != null) u.set(r);
            }
        }
    }

    @Override
    protected void onDisable() {
        ShaderGroup g = mc.entityRenderer == null ? null : mc.entityRenderer.getShaderGroup();
        if (active && g != null && g.getShaderGroupName().equals(BLUR.toString())) mc.entityRenderer.stopUseShader();
        active = false;
    }
}
