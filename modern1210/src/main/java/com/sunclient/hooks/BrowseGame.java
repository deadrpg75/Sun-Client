package com.sunclient.hooks;

import com.sunclient.net.Browse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Turns on what Browse installed while the game runs: mods (see LiveMods), resource packs, shaders (Iris) and data packs. */
public final class BrowseGame implements Browse.Game {
    @Override
    public String use(String kind, File file, String title) throws Exception {
        if (kind.equals("datapack")) return dataPack(file, title);
        return Minecraft.getInstance().submit(() -> {
            try {
                if (kind.equals("shader")) return shader(file, title);
                return resourcePack(file, title);
            } catch (Exception e) { throw new RuntimeException(e.getMessage() == null ? e.toString() : e.getMessage(), e); }
        }).get(2, TimeUnit.MINUTES);
    }

    @Override
    public void stop(String kind, File file) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        if (kind.equals("datapack")) {
            IntegratedServer server = mc.getSingleplayerServer();
            if (server == null) return;
            server.submit(() -> {
                List<String> ids = new ArrayList<>(server.getPackRepository().getSelectedIds());
                return ids.remove("file/" + file.getName()) ? server.reloadResources(ids) : java.util.concurrent.CompletableFuture.<Void>completedFuture(null);
            }).thenCompose(done -> done).get(2, TimeUnit.MINUTES);
            return;
        }
        mc.submit(() -> {
            if (kind.equals("resourcepack")) {
                PackRepository packs = mc.getResourcePackRepository();
                if (packs.removePack("file/" + file.getName())) mc.options.updateResourcePacks(packs);
                return null;
            }
            try {
                Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
                Object config = iris.getMethod("getIrisConfig").invoke(null);
                Object now = ((java.util.Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config)).orElse(null);
                if (!file.getName().equals(now)) return null;
                config.getClass().getMethod("setShaderPackName", String.class).invoke(config, (Object) null);
                config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, false);
                config.getClass().getMethod("save").invoke(config);
                iris.getMethod("reload").invoke(null);
            } catch (ClassNotFoundException none) {            // no Iris: nothing is using it
            } catch (Exception e) { throw new RuntimeException("Iris couldn't switch it off", e); }
            return null;
        }).get(2, TimeUnit.MINUTES);
    }

    /** Iris by name: it is another mod and may not be there. */
    private static String shader(File file, String title) throws Exception {
        Class<?> iris;
        try { iris = Class.forName("net.irisshaders.iris.Iris"); } catch (ClassNotFoundException e) { return Browse.RESTART; }
        Object config = iris.getMethod("getIrisConfig").invoke(null);
        config.getClass().getMethod("setShaderPackName", String.class).invoke(config, file.getName());
        config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, true);
        config.getClass().getMethod("save").invoke(config);
        iris.getMethod("reload").invoke(null);
        if (((java.util.Optional<?>) iris.getMethod("getCurrentPack").invoke(null)).isEmpty()) return title + " is installed, but Iris couldn't load it. Try another pack.";
        return title + " is on.";
    }

    private static String resourcePack(File file, String title) {
        Minecraft mc = Minecraft.getInstance();
        PackRepository packs = mc.getResourcePackRepository();
        packs.reload();
        String id = "file/" + file.getName();
        if (!packs.isAvailable(id)) return title + " is installed, but Minecraft can't read it as a resource pack.";
        packs.addPack(id);
        mc.options.updateResourcePacks(packs);           // saves the choice and reloads
        return title + " is on.";
    }

    private static String dataPack(File file, String title) throws Exception {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return title + " is saved. Open one of your worlds, then press Add to world here.";
        Path to = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(file.getName());
        Files.createDirectories(to.getParent());
        Files.copy(file.toPath(), to, StandardCopyOption.REPLACE_EXISTING);
        boolean on;
        try { on = server.submit(() -> {
            PackRepository packs = server.getPackRepository();
            packs.reload();
            List<String> ids = new ArrayList<>(packs.getSelectedIds());
            String id = "file/" + file.getName();
            if (!packs.isAvailable(id)) return null;
            if (!ids.contains(id)) ids.add(id);
            return server.reloadResources(ids);
        }).thenCompose(done -> done == null ? java.util.concurrent.CompletableFuture.completedFuture(false) : done.thenApply(v -> true))
                .get(2, TimeUnit.MINUTES);
        } catch (java.util.concurrent.ExecutionException e) {
            // new structures and biomes can only join while a world opens; Minecraft then turns on packs it finds there by itself
            com.sunclient.SunClient.LOG.warn("{} can't load into the open world", file.getName(), e);
            if (Browse.restart == null) Browse.restart = "";
            return title + " adds to world generation. It turns on when you open this world again.";
        }
        if (!on) { Files.deleteIfExists(to); return title + " is installed, but Minecraft can't read it as a data pack."; }
        return title + " is on in this world. New terrain and structures may need the world to be opened again.";
    }

    @Override
    public String[] place() {
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) return new String[]{null, server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString()};
        return new String[]{mc.level != null && mc.getCurrentServer() != null ? mc.getCurrentServer().ip : null, null};
    }

    @Override
    public String join(List<File> mods) {
        try { com.sunclient.live.LiveMods.add(mods); return null; } catch (com.sunclient.live.NeedsRestart e) { return e.getMessage(); }
    }

    @Override
    public String check(List<File> mods) { return com.sunclient.live.LiveMods.preview(mods); }

    @Override
    public String leave(List<File> mods) {
        try { com.sunclient.live.LiveMods.remove(mods); return null; } catch (com.sunclient.live.NeedsRestart e) { return e.getMessage(); }
    }

    @Override
    public void quit() { Minecraft mc = Minecraft.getInstance(); mc.execute(mc::stop); }
}
