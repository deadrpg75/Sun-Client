package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;

import java.io.File;
import java.io.FileWriter;
import java.io.Writer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Records why FPS is what it is in a real session. Off unless config/sun/perflog exists in the instance (or
 * -Dsun.perflog=true). Every second in a world goes to logs/perf.tsv: FPS, the slowest frame, whether you moved or
 * turned, and what is around. logs/perf-stacks.txt has what the game thread was doing, still and moving apart.
 * No chat, names or server addresses.
 */
public final class PerfLog {
    private final Minecraft mc = Minecraft.getMinecraft();
    private final File dir = new File(mc.mcDataDir, "logs");
    private final Map<String, Integer> stacks = new HashMap<String, Integer>();
    private final Thread game = Thread.currentThread();
    private volatile String state;                // null = don't sample
    private Writer out;
    private long second = System.nanoTime(), last;
    private int frames, chunks0, seconds;
    private double worst, moved, turned, px, py, pz;
    private float yaw, pitch;

    public static boolean enabled() {
        return Boolean.getBoolean("sun.perflog") || new File(Minecraft.getMinecraft().mcDataDir, "config/sun/perflog").exists();
    }

    public PerfLog() {
        Thread t = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    try { Thread.sleep(8); } catch (InterruptedException e) { return; }
                    String s = state;
                    if (s == null) continue;
                    StackTraceElement[] st = game.getStackTrace();
                    StringBuilder b = new StringBuilder(s);
                    for (int i = st.length - 1; i >= 0; i--) b.append(';').append(st[i].getClassName()).append('.').append(st[i].getMethodName());
                    String k = b.toString();
                    synchronized (stacks) { Integer n = stacks.get(k); stacks.put(k, n == null ? 1 : n + 1); }
                }
            }
        }, "Sun perf log");
        t.setDaemon(true);
        t.start();
        SunClient.LOG.info("Performance log on: logs/perf.tsv, logs/perf-stacks.txt");
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        long now = System.nanoTime();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null || mc.theWorld == null || mc.currentScreen != null) { state = null; frames = 0; worst = moved = turned = 0; second = last = now; return; }
        frames++;
        if (last != 0) worst = Math.max(worst, (now - last) / 1e6);
        last = now;
        moved += Math.abs(p.posX - px) + Math.abs(p.posY - py) + Math.abs(p.posZ - pz);
        turned += Math.abs(p.rotationYaw - yaw) + Math.abs(p.rotationPitch - pitch);
        px = p.posX; py = p.posY; pz = p.posZ; yaw = p.rotationYaw; pitch = p.rotationPitch;
        if (now - second < 1000000000L) return;
        double s = (now - second) / 1e9;
        int players = 0, stands = 0;
        for (Entity x : mc.theWorld.loadedEntityList) { if (x instanceof EntityPlayer) players++; else if (x instanceof EntityArmorStand) stands++; }
        state = moved > 1 ? "moving" : turned > 5 ? "turning" : "still";
        try {
            if (out == null) {
                out = new FileWriter(new File(dir, "perf.tsv"));
                out.write("fps\tworst_ms\tstate\tmoved\tturned\tentities\tplayers\tstands\thidden\ttiles\tchunk_updates\tparticles\n");
            }
            int cu = RenderChunk.renderChunksUpdated;
            out.write(String.format(Locale.ROOT, "%.0f\t%.1f\t%s\t%.1f\t%.0f\t%d\t%d\t%d\t%d\t%d\t%d\t%s\n", frames / s, worst, state, moved, turned,
                    mc.theWorld.loadedEntityList.size(), players, stands, EntityOcclusion.hiddenCount(), mc.theWorld.loadedTileEntityList.size(),
                    cu >= chunks0 ? cu - chunks0 : cu, mc.effectRenderer.getStatistics()));
            chunks0 = cu;
            out.flush();
            if (++seconds % 15 == 0) saveStacks();
        } catch (Exception ignored) {}
        frames = 0; worst = moved = turned = 0; second = now;
    }

    private void saveStacks() {
        final Map<String, Integer> copy;
        synchronized (stacks) { copy = new HashMap<String, Integer>(stacks); }
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    Writer w = new FileWriter(new File(dir, "perf-stacks.txt"));
                    for (Map.Entry<String, Integer> e : copy.entrySet()) w.write(e.getKey() + " " + e.getValue() + "\n");
                    w.close();
                } catch (Exception ignored) {}
            }
        }, "Sun perf log save");
        t.setDaemon(true);
        t.start();
    }
}
