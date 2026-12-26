package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;
import com.sunclient.gui.Radial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Mouse;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;

/**
 * Hidden test of the Esc menu and the menus inside it (-Dsun.menutest=true): opens a flat world, walks through the
 * menus with real mouse clicks, saves pictures during and after every change (screenshots/menu-*.png) and logs how long
 * the frames of each change took. -Dsun.menutest.path=a,b,c = buttons to click by label, "hub", or @x;y = that far across the screen, that many units down;
 * a ? at the end only points at it.
 */
public final class MenuTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String[] PATH = System.getProperty("sun.menutest.path",
            "Options,Video Settings,Fullscreen?,Clouds,hub,Music,hub,Skin,hub,Chat Settings,hub,hub,hub").split(",");
    private int ticks, step = -1, wait, shot, frames;
    private long clicked, last, settled;
    private float worst, sum;
    private StringBuilder slow = new StringBuilder();

    static void f(String n, int v) throws Exception { Field f = Mouse.class.getDeclaredField(n); f.setAccessible(true); f.setInt(null, v); }
    static void hover(int x, int y) throws Exception {
        Field i = Mouse.class.getDeclaredField("implementation"); i.setAccessible(true); Object d = i.get(null);
        Field m = d.getClass().getDeclaredField("mouse"); m.setAccessible(true); Object n = m.get(d);
        for (String k : new String[]{"last_x", "last_y"}) { Field l = n.getClass().getDeclaredField(k); l.setAccessible(true); l.setFloat(n, k.endsWith("x") ? x : y); }
    }
    static int cx, cy; static int due = -1;
    /** Cursor there now, pressed three ticks later: like a person. */
    static void click(int gx, int gy) throws Exception { cx = gx; cy = gy; due = 3;
        int s = new ScaledResolution(mc).getScaleFactor(); hover(Math.round((gx * s + 1) / Retina.scale()), Math.round((mc.displayHeight - gy * s - 1) / Retina.scale())); }
    static void press(int gx, int gy) throws Exception {
        ScaledResolution r = new ScaledResolution(mc); int s = r.getScaleFactor();
        int x = Math.round((gx * s + 1) / Retina.scale()), y = Math.round((mc.displayHeight - gy * s - 1) / Retina.scale());
        Field b = Mouse.class.getDeclaredField("readBuffer"); b.setAccessible(true); ByteBuffer q = (ByteBuffer) b.get(null);
        q.compact();
        for (int st = 1; st >= 0; st--) { q.put((byte) 0).put((byte) st).putInt(x).putInt(y).putInt(0).putLong(System.nanoTime()); }
        q.flip(); f("x", x); f("y", y);
    }

    private static void say(String s) { SunClient.LOG.info("MENUTEST " + s); }

    private static void picture(String name) {
        net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        try { run(); } catch (Throwable x) { SunClient.LOG.error("MENUTEST failed", x); mc.shutdown(); }
    }

    private void run() throws Exception {
        ticks++;
        if (due >= 0 && due-- == 0) { press(cx, cy); clicked = System.nanoTime(); shot = frames = 0; worst = sum = 0; last = 0; slow.setLength(0); }
        if (step < 0) {
            if (ticks < 60) return;
            if (mc.theWorld == null) {
                if (ticks != 60) return;
                mc.gameSettings.pauseOnLostFocus = false;
                com.sunclient.module.mods.Performance.INSTANCE.unfocusedFps.set(0.0);      // a hidden window counts as tabbed out
                net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(1L, net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.DEFAULT);
                mc.launchIntegratedServer("menutest", "menutest", ws);
                return;
            }
            if (mc.thePlayer == null || mc.currentScreen != null && !(mc.currentScreen instanceof com.sunclient.gui.PauseRadial)) { wait = 100; return; }
            if (settled == 0) settled = System.nanoTime() + 8000000000L;      // the world has to be loaded and drawn smoothly
            if (System.nanoTime() < settled) return;
            mc.displayInGameMenu();
            clicked = System.nanoTime(); last = 0; shot = 0;
            step = 0; wait = 20;
            return;
        }
        if (wait-- > 0) return;
        if (step > 0 && step <= PATH.length) say(String.format("%s: %d frames, average %.2f ms, longest %.2f ms, over 17:%s", PATH[step - 1], frames, sum / Math.max(1, frames), worst, slow));
        picture("menu-" + (step < 10 ? "0" : "") + step + ".png");
        if (mc.currentScreen instanceof net.minecraft.client.gui.GuiScreenResourcePacks) {
            net.minecraft.client.gui.GuiScreenResourcePacks g = (net.minecraft.client.gui.GuiScreenResourcePacks) mc.currentScreen;
            say(g.getAvailableResourcePacks().size() + " packs available, " + g.getSelectedResourcePacks().size() + " selected");
        }
        say("at " + (mc.currentScreen == null ? "the game" : mc.currentScreen.getClass().getSimpleName() + " " + Radial.describe()));
        if (step >= PATH.length || mc.currentScreen == null) { say("done"); mc.shutdown(); return; }
        String p = PATH[step].trim();
        boolean hoverOnly = p.endsWith("?");
        int[] at = p.startsWith("@") ? new int[]{Math.round(mc.currentScreen.width * Float.parseFloat(p.substring(1, p.indexOf(';')))), Integer.parseInt(p.substring(p.indexOf(';') + 1))} : Radial.find(hoverOnly ? p.substring(0, p.length() - 1) : p);
        if (at == null) say("NOT FOUND: " + p);
        else if (hoverOnly) hover(Math.round(at[0] * new ScaledResolution(mc).getScaleFactor()), Math.round(mc.displayHeight - at[1] * new ScaledResolution(mc).getScaleFactor()));
        else click(at[0], at[1]);
        step++;
        wait = 22;
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || clicked == 0) return;
        long now = System.nanoTime();
        float at = (now - clicked) / 1e6f;
        if (at > 450) return;
        if (last != 0) { float ms = (now - last) / 1e6f; frames++; sum += ms; if (ms > 17) slow.append(String.format(" %.0f@%.0f", ms, at)); worst = Math.max(worst, ms); }
        last = now;
        if (Boolean.getBoolean("sun.menutest.motion") && shot < 5 && at > Integer.getInteger("sun.menutest.at", 40) + shot * 40) { picture("menu-" + (step < 10 ? "0" : "") + step + "-" + shot++ + ".png"); last = 0; }
    }
}
