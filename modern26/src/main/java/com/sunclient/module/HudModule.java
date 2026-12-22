package com.sunclient.module;

import com.google.gson.JsonObject;
import com.sunclient.config.ClientSettings;
import com.sunclient.gui.Draw;
import com.sunclient.gui.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * A movable HUD element. Its place is x / y as a fraction of the screen and ax / ay, the point of the element
 * that sits there (0 = left / top, 1 = right / bottom), so it stays put in its corner on any window size.
 */
public abstract class HudModule extends Module {
    public double x, y, ax, ay;
    /** Extra offset in GUI units (kits stack elements with it so they never overlap on short windows). */
    public int ox, oy;
    private final double x0, y0, ax0, ay0;

    public void resetPosition() { x = x0; y = y0; ax = ax0; ay = ay0; ox = oy = 0; scale.set(1.0); com.sunclient.config.Config.dirty(); }
    public float getScale() { return scale.f(); }
    public final Setting.Num scale;
    /** How solid the whole element is. */
    public final Setting.Num opacity;
    /** HUD editor: locked = can't be moved or resized; hidden = not shown in game, faint in the editor. Both keep its place. */
    public boolean locked, hidden;

    protected HudModule(String id, String name, String description, boolean defaultOn, double x, double y, double ax, double ay) {
        super(id, name, description, Category.HUD, defaultOn);
        this.x = x; this.y = y; this.ax = ax; this.ay = ay;
        this.x0 = x; this.y0 = y; this.ax0 = ax; this.ay0 = ay;
        scale = add(new Setting.Num("Scale", 1.0, 0.5, 2.5, 0.05));
        opacity = add(new Setting.Num("Opacity", 100, 10, 100, 1).suffix("%"));
    }

    /** Size in GUI units before scaling. */
    public abstract int width();
    public abstract int height();
    /** Draws at (0, 0); {@code preview} = in the HUD editor (show sample values when there's nothing to show). */
    public abstract void render(GuiGraphicsExtractor g, boolean preview);
    /** Hidden in game right now (e.g. no potions); the editor still shows it. */
    public boolean empty() { return false; }

    public int[] rect(int sw, int sh) {
        float s = scale.f();
        int w = Math.round(width() * s), h = Math.round(height() * s);
        int px = (int) Math.round(x * sw - ax * w) + ox, py = (int) Math.round(y * sh - ay * h) + oy;
        px = Math.max(0, Math.min(sw - w, px));
        py = Math.max(0, Math.min(sh - h, py));
        return new int[]{px, py, w, h};
    }

    // 1.8.9 names for the HUD editor (com.sunclient.ui.HudEditorScreen); positions in the current GUI size
    private static int sw() { return Minecraft.getInstance().getWindow().getGuiScaledWidth(); }
    private static int sh() { return Minecraft.getInstance().getWindow().getGuiScaledHeight(); }
    public int getWidth(boolean editing) { return width(); }
    public int screenX(Object sr, boolean editing) { return rect(sw(), sh())[0]; }
    public int screenY(Object sr, boolean editing) { return rect(sw(), sh())[1]; }
    public int scaledWidth(boolean editing) { return rect(sw(), sh())[2]; }
    public int scaledHeight(boolean editing) { return rect(sw(), sh())[3]; }
    public void draw(Object sr, boolean editing) {
        GuiGraphicsExtractor g = com.sunclient.ui.RenderUtil.G;
        if (g != null) draw(g, sw(), sh(), editing);
    }

    public final void draw(GuiGraphicsExtractor g, int sw, int sh, boolean preview) {
        if (!preview && (hidden || empty())) return;
        int[] r = rect(sw, sh);
        float s = scale.f();
        g.pose().pushMatrix();
        g.pose().translate(r[0], r[1]);
        if (s != 1f) g.pose().scale(s, s);
        float before = com.sunclient.hooks.HudAlpha.value;
        com.sunclient.hooks.HudAlpha.value = before * opacity.f() / 100f * (hidden ? 0.45f : 1f);
        try { render(g, preview); } finally { com.sunclient.hooks.HudAlpha.value = before; }
        g.pose().popMatrix();
    }

    /** Moves the element so its top-left is at (px, py), picking the anchor from the third of the screen it is in. */
    public void moveTo(int px, int py, int sw, int sh) {
        float s = scale.f();
        int w = Math.round(width() * s), h = Math.round(height() * s);
        double cx = (px + w / 2.0) / sw, cy = (py + h / 2.0) / sh;
        ax = cx < 1 / 3.0 ? 0 : cx > 2 / 3.0 ? 1 : 0.5;
        ay = cy < 1 / 3.0 ? 0 : cy > 2 / 3.0 ? 1 : 0.5;
        x = (px + ax * w) / sw;
        y = (py + ay * h) / sh;
        ox = oy = 0;
        com.sunclient.config.Config.dirty();
        ProfileTracker.changed();
    }

    @Override public JsonObject save() {
        JsonObject o = super.save();
        o.addProperty("x", round(x)); o.addProperty("y", round(y));
        o.addProperty("ax", ax); o.addProperty("ay", ay);
        o.addProperty("locked", locked); o.addProperty("hidden", hidden);
        o.addProperty("ox", ox); o.addProperty("oy", oy);
        return o;
    }

    @Override public void load(JsonObject o) {
        super.load(o);
        if (o == null) return;
        if (o.has("x")) x = o.get("x").getAsDouble();
        if (o.has("y")) y = o.get("y").getAsDouble();
        if (o.has("ax")) ax = o.get("ax").getAsDouble();
        if (o.has("ay")) ay = o.get("ay").getAsDouble();
        if (o.has("locked")) locked = o.get("locked").getAsBoolean();
        if (o.has("hidden")) hidden = o.get("hidden").getAsBoolean();
        ox = o.has("ox") ? o.get("ox").getAsInt() : 0;
        oy = o.has("oy") ? o.get("oy").getAsInt() : 0;
    }

    private static double round(double v) { return Math.round(v * 10000) / 10000.0; }

    // ------------------------------------------------------------------ shared drawing

    protected static Minecraft mc() { return Minecraft.getInstance(); }

    /** HUD text in the chosen HUD font (Minecraft's or Inter). */
    public static Component text(String s) {
        return ClientSettings.get().hudInter() ? Text.ui(s) : Component.literal(s);
    }

    public static int textWidth(String s) { return Text.font().width(text(s)); }

    public static void drawText(GuiGraphicsExtractor g, String s, int x, int y, int color, boolean shadow) {
        g.text(Text.font(), text(s), x, y, color, shadow && !ClientSettings.get().hudInter());
    }

    /** The background box every boxed HUD element uses. */
    public static void box(GuiGraphicsExtractor g, int w, int h, int color) {
        int r = ClientSettings.get().hudRound();
        if (r <= 0) g.fill(0, 0, w, h, color); else Draw.round(g, 0, 0, w, h, r, color);
    }
}
