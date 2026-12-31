package com.sunclient.util;

import com.sunclient.SunClient;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Test only (-Dsun.shaderbench=true with -Dsunclient.autotest=true): measures the shader pack in a world, once per line of
 * shaderbench.txt ("name: OPTION=value ... @80%"), so settings are compared in one session. Every frame is timed.
 */
public final class ShaderBench {
    public static final boolean ON = Boolean.getBoolean("sun.shaderbench");
    private static final long SETTLE = Long.getLong("sun.shaderbench.settle", 5000), VIEW = Long.getLong("sun.shaderbench.view", 4000);
    private static final float[][] VIEWS = {{135, 5}, {-45, 8}, {45, -12}};

    private static List<String> sets;
    private static int set = -1, view;
    private static long since, last;
    private static double[] times = new double[1 << 16];
    private static int n;
    private static boolean measuring, unfocused, menuShot;
    private static long menu;
    private static final StringBuilder REPORT = new StringBuilder();

    private ShaderBench() {}

    /** Start of every frame. */
    public static void frame() {
        if (!ON) return;
        long now = System.nanoTime();
        if (measuring && n < times.length) times[n++] = (now - last) / 1e6;
        last = now;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        try {
            if (menu != 0) {
                long open = System.currentTimeMillis() - menu;
                if (open > 1500 && !menuShot) { menuShot = true; AutoTest.shot(mc, "shader_menu"); }
                if (open > 2500) mc.stop();
                return;
            }
            if (sets == null) {
                File list = new File(mc.gameDirectory, System.getProperty("sun.shaderbench.file", "shaderbench.txt"));
                sets = list.exists() ? new ArrayList<>(Files.readAllLines(list.toPath())) : new ArrayList<>(List.of("base: OFF"));
                sets.removeIf(l -> l.isBlank() || l.startsWith("#"));
                mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
                if (mc.player.isDeadOrDying()) mc.player.respawn();
                mc.player.connection.sendCommand("gamemode creative");
                mc.player.connection.sendCommand("time set 3000");
                mc.player.connection.sendCommand("weather clear");
                forest(mc);
                if (Boolean.getBoolean("sun.shaderbench.behind")) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                next(mc);
                since += Long.getLong("sun.shaderbench.load", 6000);
                return;
            }
            float[] v = VIEWS[view];
            // turns slowly, as a player would, so new parts of the world keep coming into view
            mc.player.setYRot(v[0] + (System.currentTimeMillis() - since) * 0.02f);
            mc.player.setXRot(v[1]);
            long ms = System.currentTimeMillis() - since;
            if (!mc.isWindowActive() && !Boolean.getBoolean("sun.hidden")) unfocused = true;
            if (!measuring) {
                if (ms > (view == 0 ? SETTLE : 700)) { measuring = true; since = System.currentTimeMillis(); }
                return;
            }
            if (ms < VIEW) return;
            measuring = false;
            if (view == 0) AutoTest.shot(mc, "shader_" + name());
            since = System.currentTimeMillis();
            if (++view < VIEWS.length) return;
            double[] t = Arrays.copyOf(times, n);
            Arrays.sort(t);
            double sum = 0;
            for (double d : t) sum += d;
            String line = String.format("%-26s avg %6.1f  1%%low %6.1f  p50 %5.1fms p95 %5.1fms  %dx%d%s", name(), 1000 * n / sum, 1000 / t[(int) (n * 0.99)],
                    t[n / 2], t[(int) (n * 0.95)], mc.getWindow().getWidth(), mc.getWindow().getHeight(), unfocused ? "  (window not in front)" : "");
            SunClient.LOG.info("[shaderbench] {}", line);
            REPORT.append(line).append('\n');
            next(mc);
        } catch (Exception e) {
            SunClient.LOG.error("[shaderbench] failed", e);
            mc.stop();
        }
    }

    /** The nearest forest: trees, grass, water and hills are what shaders are slow on (the spawn is a flat field). */
    private static void forest(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null || Boolean.getBoolean("sun.shaderbench.spawn")) return;
        server.execute(() -> {
            var level = server.overworld();
            var at = level.findClosestBiome3d(b -> b.is(net.minecraft.tags.BiomeTags.IS_FOREST), new net.minecraft.core.BlockPos(0, 70, 0), 6400, 32, 64);
            if (at == null) return;
            int x = at.getFirst().getX(), z = at.getFirst().getZ(), y = 0;
            // dry ground with trees close by
            for (int i = 0; i < 400; i++) {
                double a = i * 2.39996, r = 6 * Math.sqrt(i);
                int px = at.getFirst().getX() + (int) (Math.cos(a) * r), pz = at.getFirst().getZ() + (int) (Math.sin(a) * r);
                level.getChunk(px >> 4, pz >> 4);
                y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
                var pos = new net.minecraft.core.BlockPos(px, y - 1, pz);
                if (!level.getFluidState(pos).isEmpty() || !level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) continue;
                int trees = 0;
                for (int dx = -12; dx <= 12; dx += 4) for (int dz = -12; dz <= 12; dz += 4)
                    if (level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, px + dx, pz + dz) > y + 3) trees++;
                if (trees >= 6 && level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, px, pz) == y) { x = px; z = pz; break; }
            }
            var player = server.getPlayerList().getPlayers().get(0);
            player.connection.teleport(x + 0.5, y, z + 0.5, 135, 5);
            SunClient.LOG.info("[shaderbench] forest at {} {} {}", x, y, z);
        });
    }

    /** "key=value": writes the line into options.txt and lets Minecraft load it again (any vanilla option). */
    private static void setOption(Minecraft mc, String kv) throws Exception {
        String[] p = kv.split("=", 2);
        java.nio.file.Path f = new File(mc.gameDirectory, "options.txt").toPath();
        mc.options.save();
        List<String> lines = new ArrayList<>(Files.readAllLines(f));
        lines.removeIf(l -> l.startsWith(p[0] + ":"));
        lines.add(p[0] + ":" + p[1]);
        Files.write(f, lines);
        mc.options.load();
        mc.levelExtractor.allChanged();
    }

    private static String name() { return sets.get(set).split(":", 2)[0].trim(); }

    private static void next(Minecraft mc) throws Exception {
        view = 0; n = 0; unfocused = false;
        mc.debugEntries.setOverlayVisible(false);
        if (++set >= sets.size()) {
            Files.write(new File(mc.gameDirectory, "shaderbench-result.txt").toPath(), REPORT.toString().getBytes(StandardCharsets.UTF_8));
            mc.gui.setScreen(Boolean.getBoolean("sun.test.rightshift") ? com.sunclient.ui.SolarMenu.start() : new com.sunclient.ui.ModMenuScreen(null));      // the glass panel over the scaled world, for a picture
            menu = System.currentTimeMillis();
            return;
        }
        String opts = sets.get(set).contains(":") ? sets.get(set).split(":", 2)[1].trim() : "";
        // "@80%" or "@Auto": Solar Flare's shader resolution for this line (100% without it)
        String size = "100%";
        java.util.regex.Matcher at = java.util.regex.Pattern.compile("(?<!\\S)@(\\S+)").matcher(opts);
        if (at.find()) { size = at.group(1); opts = at.replaceAll("").trim(); }
        com.sunclient.module.Modules.FPS_BOOST.setEnabled(true);
        com.sunclient.module.Modules.FPS_BOOST.shaderResolution.set(size);
        // game settings for this line: rd=N (render distance), sim=N, mod:<id>=on|off, opt:<name>=<value> (options.txt key)
        StringBuilder rest = new StringBuilder();
        for (String tok : opts.split("\\s+")) {
            if (tok.isEmpty()) continue;
            if (tok.startsWith("rd=")) { mc.options.renderDistance().set(Integer.parseInt(tok.substring(3))); continue; }
            if (tok.startsWith("sim=")) { mc.options.simulationDistance().set(Integer.parseInt(tok.substring(4))); continue; }
            if (tok.startsWith("mod:")) {
                String[] kv = tok.substring(4).split("=", 2);
                for (com.sunclient.module.Module m : com.sunclient.module.Modules.all())
                    if (m.id.equals(kv[0])) m.setEnabled(!"off".equals(kv[1]));
                continue;
            }
            if (tok.startsWith("passes=")) { Class.forName("com.sunclient.hooks.FramePasses").getField("on").setBoolean(null, !tok.endsWith("off")); continue; }
            if (tok.startsWith("free=")) { Class.forName("com.sunclient.hooks.FreeFrames").getField("on").setBoolean(null, !tok.endsWith("off")); continue; }      // 26.4
            if (tok.startsWith("cmd:")) { mc.player.connection.sendCommand(tok.substring(4).replace('+', ' ')); continue; }
            if (tok.startsWith("set:")) {                      // a switch of ClientSettings
                String[] kv = tok.substring(4).split("=", 2);
                com.sunclient.config.ClientSettings.class.getField(kv[0]).setBoolean(com.sunclient.config.ClientSettings.get(), Boolean.parseBoolean(kv[1]));
                continue;
            }
            if (tok.startsWith("opt:")) { setOption(mc, tok.substring(4)); continue; }
            rest.append(rest.length() == 0 ? "" : " ").append(tok);
        }
        opts = rest.toString();
        if (opts.isEmpty()) opts = "OFF";
        Class<?> iris;
        try { iris = Class.forName("net.irisshaders.iris.Iris"); } catch (ClassNotFoundException e) { since = System.currentTimeMillis(); return; }
        Object config = iris.getMethod("getIrisConfig").invoke(null);
        boolean off = opts.equals("OFF");
        config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, !off);
        config.getClass().getMethod("save").invoke(config);
        String pack = ((java.util.Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config)).map(Object::toString).orElse("");
        if (!off) Files.write(new File(mc.gameDirectory, "shaderpacks/" + pack + ".txt").toPath(), Arrays.asList(opts.split("\\s+")), StandardCharsets.ISO_8859_1);
        iris.getMethod("reload").invoke(null);
        since = System.currentTimeMillis();
    }
}
