package com.sunclient.module.mods;

import com.sunclient.gui.Draw;
import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Custom crosshair, drawn in real pixels so lines stay crisp at any GUI scale. Focal Point: another colour while
 * the crosshair is on an entity in reach (what the vanilla attack indicator already knows).
 */
public final class Crosshair extends Module {
    public final Setting.Choice style = add(new Setting.Choice("Style", "Cross", "Cross", "Dot", "Circle", "Plus", "T", "Chevron"));
    public final Setting.Color color = add(new Setting.Color("Colour", 0xFFFFFFFF));
    public final Setting.Num size = add(new Setting.Num("Size", 7, 2, 24, 1).suffix(" px"));
    public final Setting.Num gap = add(new Setting.Num("Gap", 3, 0, 12, 1).suffix(" px"));
    public final Setting.Num thickness = add(new Setting.Num("Thickness", 2, 1, 6, 1).suffix(" px"));
    public final Setting.Bool dot = add(new Setting.Bool("Centre dot", false));
    public final Setting.Bool outline = add(new Setting.Bool("Outline", true));
    public final Setting.Color outlineColor = add(new Setting.Color("Outline colour", 0xA0000000));
    public final Setting.Bool focal = add(new Setting.Bool("Focal Point", true).help("Another colour while aiming at an entity in reach"));
    public final Setting.Color focalColor = add(new Setting.Color("Focal colour", 0xFFFF5A3C));
    public final Setting.Bool thirdPerson = add(new Setting.Bool("Show in third person", false));
    public final Setting.Bool scaleWithGui = add(new Setting.Bool("Scale with GUI", false));

    public Crosshair() {
        super("crosshair", "Crosshair", "Your own crosshair: styles, colour, gap, outline, a target colour.", Category.VISUAL, false);
        focalColor.when(focal::on);
        outlineColor.when(outline::on);
    }

    public boolean onTarget() {
        Minecraft mc = Minecraft.getInstance();
        HitResult h = mc.hitResult;
        return h != null && h.getType() == HitResult.Type.ENTITY && h instanceof EntityHitResult;
    }

    /** Draws the crosshair centred on (gx, gy) in GUI units (the Solar Mods preview). */
    public void preview(GuiGraphicsExtractor g, float gx, float gy) {
        int gs = Draw.scale();
        float unit = scaleWithGui.on() ? 1f : 1f / gs;
        int cx = Math.round(gx / unit), cy = Math.round(gy / unit);
        g.pose().pushMatrix();
        g.pose().scale(unit, unit);
        if (outline.on()) shape(g, cx, cy, size.i(), gap.i(), thickness.i(), outlineColor.argb(), 1);
        shape(g, cx, cy, size.i(), gap.i(), thickness.i(), color.argb(), 0);
        g.pose().popMatrix();
    }

    /** Draws at the screen centre; returns false to let the vanilla crosshair draw instead (e.g. in F5). */
    public boolean draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.getCameraType().isFirstPerson() && !thirdPerson.on()) return true;
        int gs = Draw.scale();
        float unit = scaleWithGui.on() ? 1f : 1f / gs;               // 1 crosshair px = 1 real pixel
        int cx = Math.round(g.guiWidth() / 2f / unit), cy = Math.round(g.guiHeight() / 2f / unit);
        int col = focal.on() && onTarget() ? focalColor.argb() : color.argb();
        int s = size.i(), gp = gap.i(), t = thickness.i();
        g.pose().pushMatrix();
        g.pose().scale(unit, unit);
        if (outline.on()) shape(g, cx, cy, s, gp, t, outlineColor.argb(), 1);
        shape(g, cx, cy, s, gp, t, col, 0);
        g.pose().popMatrix();
        return true;
    }

    private void shape(GuiGraphicsExtractor g, int cx, int cy, int s, int gp, int t, int c, int o) {
        int h0 = t / 2, h1 = t - h0;
        switch (style.get()) {
            case "Dot":
                rect(g, cx - h0 - 1, cy - h0 - 1, cx + h1 + 1, cy + h1 + 1, c, o);
                break;
            case "Circle": {
                int r = Math.max(2, s);
                for (int a = 0; a < 48; a++) {
                    double ang = a * Math.PI * 2 / 48;
                    int x = cx + (int) Math.round(Math.cos(ang) * r), y = cy + (int) Math.round(Math.sin(ang) * r);
                    rect(g, x - h0, y - h0, x + h1, y + h1, c, o);
                }
                break;
            }
            case "Plus":
                rect(g, cx - s, cy - h0, cx + s, cy + h1, c, o);
                rect(g, cx - h0, cy - s, cx + h1, cy + s, c, o);
                break;
            case "T":
                rect(g, cx - gp - s, cy - h0, cx - gp, cy + h1, c, o);
                rect(g, cx + gp, cy - h0, cx + gp + s, cy + h1, c, o);
                rect(g, cx - h0, cy + gp, cx + h1, cy + gp + s, c, o);
                break;
            case "Chevron":
                for (int i = 0; i < s; i++) {
                    rect(g, cx - i - h0, cy + gp + i - h0, cx - i + h1, cy + gp + i + h1, c, o);
                    rect(g, cx + i - h0, cy + gp + i - h0, cx + i + h1, cy + gp + i + h1, c, o);
                }
                break;
            default:
                rect(g, cx - gp - s, cy - h0, cx - gp, cy + h1, c, o);
                rect(g, cx + gp, cy - h0, cx + gp + s, cy + h1, c, o);
                rect(g, cx - h0, cy - gp - s, cx + h1, cy - gp, c, o);
                rect(g, cx - h0, cy + gp, cx + h1, cy + gp + s, c, o);
        }
        if (dot.on() && !style.is("Dot")) rect(g, cx - h0, cy - h0, cx + h1, cy + h1, c, o);
    }

    private static void rect(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int c, int grow) {
        g.fill(x0 - grow, y0 - grow, x1 + grow, y1 + grow, c);
    }
}
