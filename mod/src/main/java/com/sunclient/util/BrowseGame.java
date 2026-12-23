package com.sunclient.util;

import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;
import com.sunclient.net.Browse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.world.storage.ISaveFormat;
import net.minecraft.world.storage.WorldInfo;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/** Turns on what Browse installed while the game runs: resource packs and shaders (OptiFine). Mods need a new start. */
public final class BrowseGame implements Browse.Game {
    @Override
    public String use(final String kind, final File file, final String title) throws Exception {
        final Minecraft mc = Minecraft.getMinecraft();
        final Object[] before = new Object[OPTIONS.length];
        String said = mc.addScheduledTask(new Callable<String>() {
            public String call() throws Exception {
                if (!kind.equals("shader")) return resourcePack(mc, file, title);
                for (int i = 0; i < OPTIONS.length; i++) before[i] = optionNow(mc, OPTIONS[i]);
                return shader(mc, file, title);
            }
        }).get(2, TimeUnit.MINUTES);
        if (!kind.equals("shader") || !said.endsWith(" is on.")) return said;
        // OptiFine compiles the pack with the next frames of a world, and only then knows whether this computer can run it
        for (int i = 0; i < 40; i++) {
            Thread.sleep(250);
            String broken = mc.addScheduledTask(new Callable<String>() {
                public String call() throws Exception {
                    if (mc.theWorld == null) return "";
                    Class<?> s = Class.forName("net.optifine.shaders.Shaders");
                    if (!s.getField("isShaderPackInitialized").getBoolean(null)) return null;
                    for (Object p : (Object[]) s.getField("ProgramsAll").get(null))
                        if ((Integer) p.getClass().getMethod("getId").invoke(p) != 0) return "";
                    pick(mc, s, "OFF");
                    boolean changed = false;
                    for (int k = 0; k < OPTIONS.length; k++) changed |= option(mc, OPTIONS[k], before[k]);
                    mc.gameSettings.saveOptions();
                    if (changed) mc.refreshResources();
                    return title + " can't run on this computer in Minecraft 1.8.9, so shaders are off again. Try another pack.";
                }
            }).get(2, TimeUnit.MINUTES);
            if (broken != null) return broken.isEmpty() ? said : broken;
        }
        return said;
    }

    @Override
    public void stop(final String kind, final File file) throws Exception {
        final Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(new Callable<Object>() {
            public Object call() throws Exception {
                if (kind.equals("resourcepack")) {
                    ResourcePackRepository packs = mc.getResourcePackRepository();
                    List<ResourcePackRepository.Entry> on = new ArrayList<ResourcePackRepository.Entry>(packs.getRepositoryEntries());
                    ResourcePackRepository.Entry gone = null;
                    for (ResourcePackRepository.Entry e : on) if (e.getResourcePackName().equals(file.getName())) gone = e;
                    if (gone == null) return null;
                    on.remove(gone);
                    packs.setRepositories(on);
                    mc.gameSettings.resourcePacks.remove(file.getName());
                    mc.gameSettings.incompatibleResourcePacks.remove(file.getName());
                    mc.gameSettings.saveOptions();
                    mc.refreshResources();
                    gone.closeResourcePack();
                } else if (kind.equals("shader")) {
                    Class<?> s;
                    try { s = Class.forName("net.optifine.shaders.Shaders"); } catch (ClassNotFoundException none) { return null; }
                    if (file.getName().equals(s.getMethod("getShaderPackName").invoke(null))) pick(mc, s, "OFF");
                }
                return null;
            }
        }).get(2, TimeUnit.MINUTES);
    }

    /** OptiFine loads no shaders with any of these on. */
    private static final String[] OPTIONS = {"ofFastRender", "ofAaLevel", "ofAfLevel"};

    private static Object optionNow(Minecraft mc, String name) {
        try { return mc.gameSettings.getClass().getField(name).get(mc.gameSettings); } catch (Exception e) { return null; }
    }

    private static void pick(Minecraft mc, Class<?> shaders, String pack) throws Exception {
        shaders.getMethod("setShaderPack", String.class).invoke(null, pack);
        shaders.getMethod("storeConfig").invoke(null);                // the next start uses it too
        shaders.getMethod("uninit").invoke(null);
        if (mc.renderGlobal != null && mc.theWorld != null) mc.renderGlobal.loadRenderers();
    }

    /** OptiFine by name: it is another mod and may not be there. */
    private static String shader(Minecraft mc, File file, String title) throws Exception {
        Class<?> shaders;
        try { shaders = Class.forName("net.optifine.shaders.Shaders"); } catch (ClassNotFoundException e) { return Browse.RESTART; }
        boolean changed = option(mc, "ofFastRender", false) | option(mc, "ofAaLevel", 0) | option(mc, "ofAfLevel", 1);
        mc.gameSettings.saveOptions();
        pick(mc, shaders, file.getName());
        if (changed) mc.refreshResources();
        if (!shaders.getField("shaderPackLoaded").getBoolean(null)) return title + " is installed, but OptiFine couldn't load it. Try another pack.";
        return title + " is on.";
    }

    private static boolean option(Minecraft mc, String name, Object value) throws Exception {
        Field f = mc.gameSettings.getClass().getField(name);
        if (value == null || value.equals(f.get(mc.gameSettings))) return false;
        f.set(mc.gameSettings, value);
        return true;
    }

    private static String resourcePack(Minecraft mc, File file, String title) {
        ResourcePackRepository packs = mc.getResourcePackRepository();
        packs.updateRepositoryEntriesAll();
        ResourcePackRepository.Entry pack = null;
        for (ResourcePackRepository.Entry e : packs.getRepositoryEntriesAll()) if (e.getResourcePackName().equals(file.getName())) pack = e;
        if (pack == null) return title + " is installed, but Minecraft can't read it as a resource pack.";
        List<ResourcePackRepository.Entry> on = new ArrayList<ResourcePackRepository.Entry>(packs.getRepositoryEntries());
        on.remove(pack);
        on.add(pack);
        packs.setRepositories(on);
        mc.gameSettings.resourcePacks.clear();
        mc.gameSettings.incompatibleResourcePacks.clear();
        for (ResourcePackRepository.Entry e : on) {
            mc.gameSettings.resourcePacks.add(e.getResourcePackName());
            if (e.func_183027_f() != 1) mc.gameSettings.incompatibleResourcePacks.add(e.getResourcePackName());
        }
        mc.gameSettings.saveOptions();
        mc.refreshResources();
        return title + " is on.";
    }

    @Override
    public String[] place() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.isSingleplayer() && mc.getIntegratedServer() != null) return new String[]{null, mc.getIntegratedServer().getFolderName()};
        return new String[]{mc.theWorld != null && mc.getCurrentServerData() != null ? mc.getCurrentServerData().serverIP : null, null};
    }

    @Override
    public void quit() {
        final Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(new Runnable() { public void run() { mc.shutdown(); } });
    }

    /** Restarted from inside a world (-Dsun.openWorld=folder): opens it once the title screen is there. */
    public static final class OpenWorld {
        private String folder = System.getProperty("sun.openWorld");

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent e) {
            Minecraft mc = Minecraft.getMinecraft();
            if (folder == null || e.phase != TickEvent.Phase.END || mc.theWorld != null || !(mc.currentScreen instanceof com.sunclient.gui.SunMainMenu)) return;
            String f = folder;
            folder = null;
            ISaveFormat saves = mc.getSaveLoader();
            WorldInfo info = saves.getWorldInfo(f);
            if (info != null && saves.canLoadWorld(f)) mc.launchIntegratedServer(f, info.getWorldName(), null);
        }
    }
}
