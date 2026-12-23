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
 * shaderbench.txt ("name: OPTION=value ..."), so settings are compared in one session. Every frame is timed.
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
    private static boolean measuring, unfocused;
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
            if (sets == null) {
                sets = new ArrayList<>(Files.readAllLines(new File(mc.gameDirectory, "shaderbench.txt").toPath()));
                sets.removeIf(l -> l.isBlank() || l.startsWith("#"));
                mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
                mc.player.connection.sendCommand("time set 3000");
                mc.player.connection.sendCommand("weather clear");
                next(mc);
                return;
            }
            float[] v = VIEWS[view];
            mc.player.setYRot(v[0]);
            mc.player.setXRot(v[1]);
            long ms = System.currentTimeMillis() - since;
            if (!mc.isWindowActive()) unfocused = true;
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

    private static String name() { return sets.get(set).split(":", 2)[0].trim(); }

    private static void next(Minecraft mc) throws Exception {
        view = 0; n = 0; unfocused = false;
        if (++set >= sets.size()) {
            Files.write(new File(mc.gameDirectory, "shaderbench-result.txt").toPath(), REPORT.toString().getBytes(StandardCharsets.UTF_8));
            mc.stop();
            return;
        }
        String opts = sets.get(set).contains(":") ? sets.get(set).split(":", 2)[1].trim() : "";
        Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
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
