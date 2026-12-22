package com.sunclient.hud;

import com.sunclient.ui.HudEditorScreen;
import com.sunclient.module.HudModule;
import com.sunclient.module.Modules;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Draws every enabled HUD element once per frame (after the vanilla HUD, under screens). */
public final class HudRenderer {
    private HudRenderer() {}

    private static List<HudModule> huds;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) com.sunclient.ui.InvitePopup.INSTANCE.draw(g, g.guiWidth(), g.guiHeight(), -1, -1);
        if (mc.options.hideGui || mc.player == null) return;
        if (mc.screen instanceof HudEditorScreen || mc.screen instanceof com.sunclient.ui.OrbitScreen || (mc.screen instanceof com.sunclient.ui.SunScreen && ((com.sunclient.ui.SunScreen) mc.screen).inMenu())) return;           // the editor draws them itself
        // only while F3 is open: showDebugScreen() is also true when any debug line is set to "always", which hid the whole HUD
        if (mc.debugEntries.isOverlayVisible()) return;
        if (huds == null) huds = Modules.huds();
        com.sunclient.ui.RenderUtil.G = g;
        Modules.DAMAGE_TINT.draw(g, delta.getGameTimeDeltaPartialTick(true));
        int sw = g.guiWidth(), sh = g.guiHeight();
        for (int i = 0, n = huds.size(); i < n; i++) {
            HudModule m = huds.get(i);
            if (m.on()) { try { m.draw(g, sw, sh, false); } catch (RuntimeException | LinkageError x) { Modules.failed(m, x); } }
        }
    }

    public static boolean crosshairVisible() {
        Minecraft mc = Minecraft.getInstance();
        return !mc.options.hideGui && !mc.debugEntries.isOverlayVisible();
    }
}
