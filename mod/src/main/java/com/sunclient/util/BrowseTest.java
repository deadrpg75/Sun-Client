package com.sunclient.util;

import com.sunclient.net.Browse;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;

/** Test only (-Dsun.browsetest=true): opens Browse, installs the first mod, then the first modpack, with a screenshot of each step. */
public final class BrowseTest {
    public static final boolean ON = Boolean.getBoolean("sun.browsetest");
    private static int t;

    private static int wait;

    @com.sunclient.event.SubscribeEvent
    public void onTick(com.sunclient.event.TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (e.phase != com.sunclient.event.TickEvent.Phase.END || (t == 0 && (!(mc.currentScreen instanceof com.sunclient.gui.SunMainMenu) || wait++ < 60))) return;
        tick(mc);
    }

    private static void tick(Minecraft mc) {
        switch (t++) {
            case 0: mc.displayGuiScreen(new com.sunclient.gui.BrowseScreen(new com.sunclient.gui.SunMainMenu())); break;
            case 80: shot(mc, "list"); install(0); break;
            case 160: shot(mc, "installed"); Browse.kind = 1; Browse.search(); break;
            case 220: install(0); break;
            case 300: shot(mc, "modpack"); Browse.kind = 3; Browse.search(); break;
            case 350: shot(mc, "empty"); mc.displayGuiScreen(new com.sunclient.minigame.FlappyBlocks(mc.currentScreen, 0)); break;
            case 362: flap(mc); break;
            case 364: shot(mc, "fly_up"); break;
            case 372: shot(mc, "fly_down"); break;
            case 380: mc.shutdown(); break;
            default:
        }
    }

    private static void install(int i) {
        com.sunclient.SunClient.LOG.info("[browsetest] {} results, error {}", Browse.results.size(), Browse.error);
        if (i < Browse.results.size()) Browse.install(Browse.results.get(i));
    }

    private static void flap(Minecraft mc) {
        try {
            java.lang.reflect.Method m = com.sunclient.minigame.FlappyBlocks.class.getDeclaredMethod("flap");
            m.setAccessible(true);
            m.invoke(mc.currentScreen);
        } catch (Exception e) { com.sunclient.SunClient.LOG.warn("[browsetest] flap: {}", e.toString()); }
    }

    private static void shot(Minecraft mc, String name) {
        com.sunclient.SunClient.LOG.info("[browsetest] {}: {}", name, Browse.status);
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, "sunclient-browse_" + name + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }
}
