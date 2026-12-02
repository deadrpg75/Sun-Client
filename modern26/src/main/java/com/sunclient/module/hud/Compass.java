package com.sunclient.module.hud;

import com.sunclient.gui.Draw;
import com.sunclient.module.HudModule;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** A compass strip: N / E / S / W and degrees slide past a centre marker as you turn. */
public final class Compass extends HudModule {
    final Setting.Bool degrees = add(new Setting.Bool("Show degrees", true));
    final Setting.Color background = add(new Setting.Color("Background", 0x50000000));
    final Setting.Color marker = add(new Setting.Color("Marker", 0xFFFFB347));
    private static final String[] NAMES = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    public Compass() { super("direction", "Compass", "Which way you're facing, as a sliding compass.", false, 0.5, 0.005, 0.5, 0); }

    @Override public int width() { return 160; }
    @Override public int height() { return degrees.on() ? 24 : 15; }

    @Override public void render(GuiGraphicsExtractor g, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        float yaw = mc.player == null ? 30 : Mth.wrapDegrees(mc.player.getYRot());
        int w = width();
        box(g, w, 15, background.argb());
        g.enableScissor(0, 0, w, 15);
        float pxPerDeg = 1.6f;
        for (int a = -180; a <= 540; a += 15) {
            float x = w / 2f + (Mth.wrapDegrees(a - yaw)) * pxPerDeg;
            if (x < -8 || x > w + 8) continue;
            int ix = Math.round(x);
            if (a % 45 == 0) {
                String n = NAMES[Math.floorMod(a / 45, 8)];
                boolean main = n.length() == 1;
                drawText(g, n, ix - textWidth(n) / 2, 4, main ? 0xFFFFFFFF : 0xFFB8C0D0, true);
            } else g.fill(ix, 6, ix + 1, 10, 0x90FFFFFF);
        }
        g.disableScissor();
        g.fill(w / 2, 0, w / 2 + 1, 15, marker.argb());
        if (degrees.on()) {
            String d = Math.round(Mth.wrapDegrees(yaw + 180) + 180) % 360 + "°";
            int tw = textWidth(d) + 8;
            g.pose().pushMatrix();
            g.pose().translate((w - tw) / 2f, 16);
            box(g, tw, 9, Draw.alpha(background.argb(), 1));
            g.pose().popMatrix();
            drawText(g, d, (w - textWidth(d)) / 2, 17, 0xFFFFFFFF, false);
        }
    }
}
