package com.sunclient.util;

import com.sunclient.ui.Radial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** -Dsunclient.autotest.menu=Options,Video,hub: clicks through the Esc menu in the test world, with a picture of each stop. */
public final class MenuTest {
    private MenuTest() {}

    private static final String[] PATH = System.getProperty("sunclient.autotest.menu", "").split(",");
    public static final boolean ON = !PATH[0].isEmpty();
    private static int at = -1, wait;
    private static long last;
    private static float worst, sum;
    private static int frames;

    /** Each frame, for the frame times while a menu turns into the next. */
    public static void frame() {
        if (!ON || at < 1) return;
        long now = System.nanoTime();
        float ms = last == 0 ? 0 : (now - last) / 1e6f;
        last = now;
        if (wait >= 1 && wait < 9 && ms > 0) { frames++; sum += ms; worst = Math.max(worst, ms); }
    }

    /** True once finished. */
    public static boolean tick(Minecraft mc) {
        if (at < 0) { mc.gui.setScreen(new PauseScreen(true)); at = 0; wait = 0; return false; }
        if (++wait < 30) return false;
        com.sunclient.SunClient.LOG.info("MENUTEST at {} {}", mc.gui.screen() == null ? "the game" : mc.gui.screen().getClass().getSimpleName(), Radial.describe());
        if (frames > 0) com.sunclient.SunClient.LOG.info("MENUTEST {} {} frames, average {} ms, longest {} ms", PATH[at - 1], frames, sum / frames, worst);
        AutoTest.shot(mc, String.format("menu_%02d", at));
        if (at >= PATH.length || mc.gui.screen() == null) return true;
        if (PATH[at].startsWith("?")) { Radial.type(PATH[at].substring(1)); at++; wait = 0; return false; }      // ?text = typed into the search
        int[] p = Radial.find(PATH[at]);
        if (p == null) com.sunclient.SunClient.LOG.info("MENUTEST no button {}", PATH[at]);
        else Radial.press(mc.gui.screen(), new MouseButtonEvent(p[0], p[1], new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)));
        Radial.letGo();
        at++; wait = 0; frames = 0; worst = sum = 0; last = 0;
        return false;
    }
}
