package com.vortexclient.util;

import com.vortexclient.gui.ModMenuScreen;
import com.vortexclient.gui.VortexMainMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Design check, only active with -Dvortex.autoshot=true: opens each themed screen in turn, saves a
 * screenshot of it to screenshots/vortex-*.png, then quits.
 */
public final class AutoShot {
    public static boolean enabled() { return Boolean.getBoolean("vortex.autoshot"); }

    private final Minecraft mc = Minecraft.getMinecraft();
    private int step = -1, frames;

    private GuiScreen screen(int i) {
        GuiScreen menu = new VortexMainMenu();
        switch (i) {
            case 0: return menu;
            case 1: return new GuiOptions(menu, mc.gameSettings);
            case 2: return new GuiVideoSettings(new GuiOptions(menu, mc.gameSettings), mc.gameSettings);
            case 3: return new GuiMultiplayer(menu);
            case 4: return new GuiSelectWorld(menu);
            case 5: return new ModMenuScreen(menu);
            default: return null;
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (step < 0) {
            if (!(mc.currentScreen instanceof VortexMainMenu)) return; // wait for the title screen
            step = 0;
            frames = 0;
            mc.displayGuiScreen(screen(0));
            return;
        }
        if (++frames < 90) return;
        com.vortexclient.VortexClient.LOG.info("AutoShot {}: {}", step, mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName());
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, "vortex-" + step + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        step++;
        frames = 0;
        GuiScreen next = screen(step);
        if (next == null) mc.shutdown();
        else mc.displayGuiScreen(next);
    }
}
