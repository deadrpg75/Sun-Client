package com.vortexclient.module;

import com.google.gson.JsonObject;
import com.vortexclient.module.setting.NumberSetting;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/** A draggable, scalable HUD element. Position is a fraction of the screen so it survives resizes. */
public abstract class HudModule extends Module {
    public float x, y;
    private final float defaultX, defaultY;
    public final NumberSetting scale = add(new NumberSetting("Scale", 1, 0.5, 3, 0.1, "x"));

    protected HudModule(String name, String description, boolean enabledByDefault, float x, float y) {
        this(name, description, Category.HUD, enabledByDefault, x, y);
    }

    protected HudModule(String name, String description, Category category, boolean enabledByDefault, float x, float y) {
        super(name, description, category, enabledByDefault);
        this.x = this.defaultX = x;
        this.y = this.defaultY = y;
    }

    /** Unscaled size. {@code editing} is true in the HUD editor, where placeholders are shown. */
    public abstract int getWidth(boolean editing);

    public abstract int getHeight(boolean editing);

    /** Draw at (0,0); the matrix is already translated and scaled. */
    public abstract void render(boolean editing);

    public float getScale() { return scale.getFloat(); }

    public int scaledWidth(boolean editing) {
        boolean prev = com.vortexclient.gui.Theme.hdHud;
        com.vortexclient.gui.Theme.hdHud = com.vortexclient.module.mods.VortexFont.forHud();
        try { return Math.round(getWidth(editing) * getScale()); } finally { com.vortexclient.gui.Theme.hdHud = prev; }
    }

    public int scaledHeight(boolean editing) {
        boolean prev = com.vortexclient.gui.Theme.hdHud;
        com.vortexclient.gui.Theme.hdHud = com.vortexclient.module.mods.VortexFont.forHud();
        try { return Math.round(getHeight(editing) * getScale()); } finally { com.vortexclient.gui.Theme.hdHud = prev; }
    }

    public int screenX(ScaledResolution sr, boolean editing) {
        int max = Math.max(0, sr.getScaledWidth() - scaledWidth(editing));
        return clamp(Math.round(x * sr.getScaledWidth()), 0, max);
    }

    public int screenY(ScaledResolution sr, boolean editing) {
        int max = Math.max(0, sr.getScaledHeight() - scaledHeight(editing));
        return clamp(Math.round(y * sr.getScaledHeight()), 0, max);
    }

    /** Called after the HUD editor moved or resized it. */
    public void moved() {}

    public void resetPosition() {
        x = defaultX;
        y = defaultY;
        scale.reset();
    }

    public void draw(ScaledResolution sr, boolean editing) {
        boolean prevFont = com.vortexclient.gui.Theme.hdHud;
        com.vortexclient.gui.Theme.hdHud = com.vortexclient.module.mods.VortexFont.forHud();
        try { drawInner(sr, editing); } finally { com.vortexclient.gui.Theme.hdHud = prevFont; }
    }

    private void drawInner(ScaledResolution sr, boolean editing) {
        if (getWidth(editing) <= 0) return;
        com.vortexclient.util.HudState.clean();
        GlStateManager.pushMatrix();
        GlStateManager.translate(screenX(sr, editing), screenY(sr, editing), 0);
        GlStateManager.scale(getScale(), getScale(), 1f);
        render(editing);
        GlStateManager.popMatrix();
    }

    @Override
    public void save(JsonObject o) {
        super.save(o);
        o.addProperty("x", x);
        o.addProperty("y", y);
    }

    @Override
    public void load(JsonObject o) {
        super.load(o);
        if (o.has("x")) x = o.get("x").getAsFloat();
        if (o.has("y")) y = o.get("y").getAsFloat();
    }

    protected static int clamp(int v, int min, int max) { return v < min ? min : (v > max ? max : v); }
}
