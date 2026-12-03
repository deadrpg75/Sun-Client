package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Method;

/**
 * Motion Blur: a phosphor post shader (each frame blended with the ones before it, kept in a "previous" target).
 * Needs framebuffers (Video settings → Use VBOs / FBOs on; OptiFine Fast Render off).
 */
public class MotionBlur extends Module {
    public static MotionBlur INSTANCE;
    public final NumberSetting strength = add(new NumberSetting("Strength", 3, 1, 5, 1, ""));
    private static Method load;
    private int loaded = -1;

    public MotionBlur() {
        super("Motion Blur", "Smooth trails when you turn (needs framebuffers: OptiFine Fast Render off)", Category.MODS, false);
        INSTANCE = this;
    }

    private static ResourceLocation id(int s) { return new ResourceLocation("vortex", "shaders/post/motion_blur_" + s + ".json"); }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || !OpenGlHelper.shadersSupported) return;
        int s = Math.max(1, Math.min(5, strength.getInt()));
        ShaderGroup g = mc.entityRenderer.getShaderGroup();
        boolean ours = g != null && g.getShaderGroupName().startsWith("vortex:shaders/post/motion_blur_");
        if (ours && loaded == s) return;
        if (g != null && !ours) return;            // another effect (spectator view) has the slot
        try {
            if (load == null) load = ReflectionHelper.findMethod(EntityRenderer.class, mc.entityRenderer, new String[]{"loadShader", "func_175069_a"}, ResourceLocation.class);
            load.invoke(mc.entityRenderer, id(s));
            loaded = s;
        } catch (Exception ignored) {}
    }

    @Override
    protected void onDisable() {
        Minecraft mc = Minecraft.getMinecraft();
        ShaderGroup g = mc.entityRenderer == null ? null : mc.entityRenderer.getShaderGroup();
        if (g != null && g.getShaderGroupName().startsWith("vortex:shaders/post/motion_blur_")) mc.entityRenderer.stopUseShader();
        loaded = -1;
    }
}
