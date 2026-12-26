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
        final Minecraft mc = Minecraft.getMinecraft();
        if (com.sunclient.net.BrowseFlow.on()) { if (e.phase == com.sunclient.event.TickEvent.Phase.END) com.sunclient.net.BrowseFlow.tick(new Flow(mc)); return; }
        if (e.phase != com.sunclient.event.TickEvent.Phase.END || (t == 0 && (!(mc.currentScreen instanceof com.sunclient.gui.SunMainMenu) || wait++ < 60))) return;
        tick(mc);
    }

    private static void tick(Minecraft mc) {
        if (Boolean.getBoolean("sun.gametest")) { games(mc); return; }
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

    private static com.sunclient.minigame.SolarSprint sprint;
    /** -Dsun.gametest=true: Solar Sprint (the start, a run, a blast), then Flappy Blocks lost and started again. */
    private static void games(Minecraft mc) {
        int n = t++;
        if (n == 0) mc.displayGuiScreen(sprint = new com.sunclient.minigame.SolarSprint(null));
        if (n == 20) { shot(mc, "sprint_ready"); sprint.testStart(); }
        if (n == 26) { shot(mc, "sprint_run"); sprint.testBlast(); }
        if (n >= 27 && n <= 47 && (n - 27) % 4 == 0) shot(mc, "blast_" + (n - 26));
        if (n == 60) { shot(mc, "sprint_after"); mc.displayGuiScreen(new com.sunclient.minigame.FlappyBlocks(null, 0)); }
        if (n == 62) flap(mc);
        if (n == 125) shot(mc, "flappy_lost");
        if (n == 126) flap(mc);
        if (n == 135) { shot(mc, "flappy_again"); mc.gameSettings.saveOptions(); }
        if (n == 137) mc.shutdown();
    }

    private static final class Flow implements com.sunclient.net.BrowseFlow.Host {
        private final Minecraft mc;
        Flow(Minecraft mc) { this.mc = mc; }
        public boolean inWorld() { return mc.theWorld != null && mc.thePlayer != null; }
        public void open() { mc.displayGuiScreen(new com.sunclient.gui.BrowseScreen(null)); }
        public void shot(String name) { BrowseTest.shot(mc, name); }
        public void quit() { mc.shutdown(); }
        public void log(String line) { com.sunclient.SunClient.LOG.info("[browsetest] {}", line); }
        public String report() {
            String shader = "OptiFine not loaded";
            try {
                Class<?> s = Class.forName("net.optifine.shaders.Shaders");
                shader = s.getMethod("getShaderPackName").invoke(null) + (s.getField("shaderPackLoaded").getBoolean(null) ? " loaded" : " not loaded");
            } catch (ReflectiveOperationException ignored) {}
            java.util.List<String> mods = new java.util.ArrayList<String>();
            java.io.File[] fs = new java.io.File(mc.mcDataDir, "mods").listFiles();
            if (fs != null) for (java.io.File f : fs) mods.add(f.getName());
            return "world " + new BrowseGame().place()[1] + ", shader " + shader + ", packs " + mc.gameSettings.resourcePacks + ", mod files " + mods;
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
