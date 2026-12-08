package com.sunclient.hud;

import com.sunclient.ui.HudEditorScreen;
import com.sunclient.module.HudModule;
import com.sunclient.module.Modules;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** Draws every enabled HUD element once per frame (after the vanilla HUD, under screens). */
public final class HudRenderer {
    private HudRenderer() {}

    private static List<HudModule> huds;

    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() == null) com.sunclient.ui.InvitePopup.INSTANCE.draw(g, g.guiWidth(), g.guiHeight(), -1, -1);
        if (mc.gui.hud.isHidden() || mc.player == null) return;
        if (mc.gui.screen() instanceof HudEditorScreen || mc.gui.screen() instanceof com.sunclient.ui.OrbitScreen || (mc.gui.screen() instanceof com.sunclient.ui.VortexScreen && ((com.sunclient.ui.VortexScreen) mc.gui.screen()).inMenu())) return;           // the editor draws them itself
        if (mc.getDebugOverlay().showDebugScreen()) return;
        if (huds == null) huds = Modules.huds();
        com.sunclient.ui.RenderUtil.G = g;
        int sw = g.guiWidth(), sh = g.guiHeight();
        for (int i = 0, n = huds.size(); i < n; i++) {
            HudModule m = huds.get(i);
            if (m.on()) m.draw(g, sw, sh, false);
        }
    }

    public static boolean crosshairVisible() {
        Minecraft mc = Minecraft.getInstance();
        return !mc.gui.hud.isHidden() && !mc.getDebugOverlay().showDebugScreen();
    }
}
