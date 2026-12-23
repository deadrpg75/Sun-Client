package com.sunclient.util;

import com.sunclient.net.Browse;
import net.minecraft.client.Minecraft;

/** Test only (-Dsun.browsetest=true): opens Browse, installs the first mod, then the first modpack, with a screenshot of each step. */
public final class BrowseTest {
    private BrowseTest() {}

    public static final boolean ON = Boolean.getBoolean("sun.browsetest");
    private static int t;

    public static void tick(Minecraft mc) {
        if (com.sunclient.net.BrowseFlow.on() && mc.level == null && mc.gui.screen() != null && mc.gui.screen() != lastScreen) {
            lastScreen = mc.gui.screen();
            com.sunclient.SunClient.LOG.info("[browsetest] screen {}: {}", lastScreen.getClass().getName(), lastScreen.getTitle().getString());
        }
        if (com.sunclient.net.BrowseFlow.on()) { com.sunclient.net.BrowseFlow.tick(new Flow(mc)); return; }
        switch (t++) {
            case 0: mc.gui.setScreen(new com.sunclient.ui.BrowseScreen(new com.sunclient.ui.SunLobby())); break;
            case 80: shot(mc, "list"); install(0); break;
            case 160: shot(mc, "installed"); Browse.kind = 1; Browse.search(); break;
            case 220: install(0); break;
            case 300: shot(mc, "modpack"); Browse.kind = 3; Browse.search(); break;
            case 330:                                      // editing on top of a preset starts a profile of your own
                com.sunclient.module.Presets.applyHud("PvP");
                String before = com.sunclient.module.ProfileTracker.current();
                com.sunclient.module.Modules.byId("fps").toggle();
                com.sunclient.SunClient.LOG.info("[browsetest] profile after preset '{}', after an edit '{}', preset '{}'", before, com.sunclient.module.ProfileTracker.current(), com.sunclient.config.Config.hudPreset);
                break;
            case 350: shot(mc, "empty"); mc.gui.setScreen(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("Connecting to the server..."))); break;
            case 375: shot(mc, "loading"); break;
            case 395: mc.stop(); break;
            default:
        }
    }

    private static net.minecraft.client.gui.screens.Screen lastScreen;

    private record Flow(Minecraft mc) implements com.sunclient.net.BrowseFlow.Host {
        public boolean inWorld() { return mc.level != null && mc.player != null; }
        public void open() { mc.gui.setScreen(new com.sunclient.ui.BrowseScreen(null)); }
        public void shot(String name) { AutoTest.shot(mc, "browse_" + name); }
        public void quit() { mc.stop(); }
        public void log(String line) { com.sunclient.SunClient.LOG.info("[browsetest] {}", line); }
        public String report() {
            String shader = "Iris not loaded";
            try {
                Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
                shader = iris.getMethod("getCurrentPackName").invoke(null) + (((java.util.Optional<?>) iris.getMethod("getCurrentPack").invoke(null)).isPresent() ? " loaded" : " not loaded");
            } catch (ReflectiveOperationException ignored) {}
            return "world " + new com.sunclient.hooks.BrowseGame().place()[1] + ", shader " + shader + ", packs " + mc.options.resourcePacks
                    + ", mods " + net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods().stream().filter(m -> m.getContainingMod().isEmpty()).map(m -> m.getMetadata().getId()).toList()
                    + (mc.getSingleplayerServer() == null ? "" : ", data packs " + mc.getSingleplayerServer().getPackRepository().getSelectedIds().stream().filter(p -> p.startsWith("file/")).toList());
        }
    }

    private static void install(int i) {
        com.sunclient.SunClient.LOG.info("[browsetest] {} results, error {}", Browse.results.size(), Browse.error);
        if (i < Browse.results.size()) Browse.install(Browse.results.get(i));
    }

    private static void shot(Minecraft mc, String name) {
        com.sunclient.SunClient.LOG.info("[browsetest] {}: {}", name, Browse.status);
        AutoTest.shot(mc, "browse_" + name);
    }
}
