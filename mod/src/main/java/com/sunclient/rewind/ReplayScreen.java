package com.sunclient.rewind;

import com.mojang.authlib.GameProfile;
import com.sunclient.gui.RenderUtil;
import com.sunclient.gui.Text;
import com.sunclient.module.mods.AfterglowMod;
import com.sunclient.util.Afterglow;
import com.sunclient.util.Sneaky;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Plays a Rewind reel back in the live world: everyone on the tape is drawn as a stand-in where they were, the real
 * entities are hidden, and you watch from a free camera, behind a player or through their eyes. The game keeps
 * running underneath (you're still in the world), so it doesn't pause.
 */
public class ReplayScreen extends GuiScreen {
    private static ReplayScreen active;

    /** True while a replay shows: the real entities are hidden (see MixinRenderManager). */
    public static boolean hiding() { return active != null; }

    private enum Mode { FOLLOW("Follow"), EYES("Eyes"), FREE("Free");
        final String label; Mode(String l) { label = l; } }

    private static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1f, 2f};
    private static final String[] SPEED_LABELS = {"0.1x", "0.25x", "0.5x", "1x", "2x"};

    private final Tape.Reel reel;
    private final int last;
    private final List<Integer> hits = new ArrayList<Integer>();
    private EntityOtherPlayerMP cam;
    private Entity savedView;
    private boolean savedHide, started;
    private int savedThird;

    private double t;                      // playhead in ticks
    private boolean playing = true, uiHidden, scrubbing, looking, exporting, mouseLocked, gameHud = true;
    private int speed = 3;
    private Mode mode = Mode.FOLLOW;
    private int target;                    // actor id followed
    private double cx, cy, cz;             // free camera eye
    private float yaw, pitch, orbitYaw, orbitPitch = 15, dist = 4, flySpeed = 8;
    private int lastMx, lastMy;
    private double lastCx, lastCy, lastCz;
    private float lastYaw, lastPitch;
    private long lastNs;
    private String note = "";
    private long noteUntil;

    public ReplayScreen(Tape.Reel reel) {
        this.reel = reel;
        this.last = Math.max(1, reel.length() - 1);
        for (int i = 1; i < reel.length(); i++) {
            for (java.util.Map.Entry<Integer, Tape.Snap> e : reel.frames.get(i).snaps.entrySet()) {
                Tape.Snap prev = reel.frames.get(i - 1).snaps.get(e.getKey());
                Tape.Actor a = reel.actors.get(e.getKey());
                if (a != null && a.player && prev != null && e.getValue().hurt > prev.hurt) { hits.add(i); break; }
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void initGui() {
        if (started) return;
        started = true;
        active = this;
        savedView = mc.getRenderViewEntity();
        savedHide = mc.gameSettings.hideGUI;
        savedThird = mc.gameSettings.thirdPersonView;
        cam = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "Rewind"));
        Entity p = mc.thePlayer;
        cx = p.posX; cy = p.posY + p.getEyeHeight(); cz = p.posZ;
        yaw = p.rotationYaw; pitch = p.rotationPitch;
        orbitYaw = p.rotationYaw;
        List<Tape.Actor> players = reel.players(0);
        target = players.isEmpty() ? -1 : players.get(0).id;
        if (target < 0) mode = Mode.FREE;
        mc.gameSettings.hideGUI = true;
        mc.gameSettings.thirdPersonView = 0;
        mc.setRenderViewEntity(cam);
        lastNs = System.nanoTime();
    }

    @Override
    public void onGuiClosed() {
        if (exporting) stopExport(false);
        active = null;
        mc.gameSettings.hideGUI = savedHide;
        mc.gameSettings.thirdPersonView = savedThird;
        mc.setRenderViewEntity(savedView != null && savedView.worldObj == mc.theWorld ? savedView : mc.thePlayer);
        Keyboard.enableRepeatEvents(false);
        if (mouseLocked) Mouse.setGrabbed(false);
        if (mc.renderGlobal != null) mc.renderGlobal.loadRenderers();     // chunks around you again, freshly built
    }

    private void say(String s) { note = s; noteUntil = System.currentTimeMillis() + 2500; }

    // ------------------------------------------------------------------ time and camera

    private void step() {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastNs) / 1e9);
        lastNs = now;
        if (mc.theWorld != reel.world) { mc.displayGuiScreen(null); return; }
        if (playing && !scrubbing) {
            t += dt * 20 * SPEEDS[speed];
            if (t >= last) {
                t = last;
                playing = false;
                if (exporting) stopExport(true);
            }
        }
        float move = (float) (dt * flySpeed * (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) ? 3 : 1));
        if (mode == Mode.FREE) {
            double r = Math.toRadians(yaw);
            double fx = -Math.sin(r), fz = Math.cos(r);
            if (Keyboard.isKeyDown(Keyboard.KEY_W)) { cx += fx * move; cz += fz * move; }
            if (Keyboard.isKeyDown(Keyboard.KEY_S)) { cx -= fx * move; cz -= fz * move; }
            if (Keyboard.isKeyDown(Keyboard.KEY_A)) { cx += fz * move; cz -= fx * move; }
            if (Keyboard.isKeyDown(Keyboard.KEY_D)) { cx -= fz * move; cz += fx * move; }
            if (Keyboard.isKeyDown(Keyboard.KEY_SPACE)) cy += move;
            if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)) cy -= move;
        }
        if (mouseLocked) {
            float s = mc.gameSettings.mouseSensitivity * 0.6f + 0.2f, k = s * s * s * 8f * 0.15f;
            float dx = Mouse.getDX() * k, dy = Mouse.getDY() * k * (mc.gameSettings.invertMouse ? -1 : 1);
            if (mode == Mode.FOLLOW) { orbitYaw += dx; orbitPitch = MathHelper.clamp_float(orbitPitch - dy, -80, 85); }
            else if (mode == Mode.FREE) { yaw += dx; pitch = MathHelper.clamp_float(pitch - dy, -90, 90); }
        } else if (looking && Mouse.isButtonDown(0)) {
            int mx = Mouse.getX(), my = Mouse.getY();
            float dx = (mx - lastMx) * 0.18f, dy = (my - lastMy) * 0.18f;
            lastMx = mx; lastMy = my;
            if (mode == Mode.FOLLOW) { orbitYaw += dx; orbitPitch = MathHelper.clamp_float(orbitPitch - dy, -80, 85); }
            else if (mode == Mode.FREE) { yaw += dx; pitch = MathHelper.clamp_float(pitch - dy, -90, 90); }
        } else looking = false;

        int i = (int) Math.floor(t);
        float f = (float) (t - i);
        Tape.Snap s0 = reel.snap(i, target), s1 = reel.snap(i + 1, target);
        if (s1 == null) s1 = s0;
        if (mode != Mode.FREE && s0 != null) {
            double ex = s0.x + (s1.x - s0.x) * f, ez = s0.z + (s1.z - s0.z) * f;
            boolean sneak = (s0.flags & 2) != 0;
            double ey = s0.y + (s1.y - s0.y) * f + (sneak ? 1.54 : 1.62);
            if (mode == Mode.EYES) {
                cx = ex; cy = ey; cz = ez;
                yaw = s0.headYaw + MathHelper.wrapAngleTo180_float(s1.headYaw - s0.headYaw) * f;
                pitch = s0.pitch + (s1.pitch - s0.pitch) * f;
            } else {
                double r = Math.toRadians(orbitYaw), pr = Math.toRadians(orbitPitch);
                double lx = -Math.sin(r) * Math.cos(pr), ly = -Math.sin(pr), lz = Math.cos(r) * Math.cos(pr);
                cx = ex - lx * dist; cy = ey - ly * dist; cz = ez - lz * dist;
                yaw = orbitYaw; pitch = orbitPitch;
            }
        }
        // the camera jumps around without moving like an entity: redo chunk visibility when it moved or turned
        if (Math.abs(cx - lastCx) + Math.abs(cy - lastCy) + Math.abs(cz - lastCz) > 0.01 || Math.abs(yaw - lastYaw) + Math.abs(pitch - lastPitch) > 0.1) {
            if (mc.renderGlobal != null) mc.renderGlobal.setDisplayListEntitiesDirty();
            lastCx = cx; lastCy = cy; lastCz = cz; lastYaw = yaw; lastPitch = pitch;
        }
        double feet = cy - cam.getEyeHeight();
        // the camera isn't in the world, so its chunk would stay at 0, 0 and the world would load around there
        cam.chunkCoordX = MathHelper.floor_double(cx) >> 4;
        cam.chunkCoordY = MathHelper.floor_double(feet) >> 4;
        cam.chunkCoordZ = MathHelper.floor_double(cz) >> 4;
        cam.posX = cam.prevPosX = cam.lastTickPosX = cx;
        cam.posY = cam.prevPosY = cam.lastTickPosY = feet;
        cam.posZ = cam.prevPosZ = cam.lastTickPosZ = cz;
        cam.rotationYaw = cam.prevRotationYaw = cam.rotationYawHead = cam.prevRotationYawHead = yaw;
        cam.rotationPitch = cam.prevRotationPitch = pitch;
    }

    /** Draws everyone on the tape (RenderWorldLastEvent). */
    public void renderWorld(float partial) {
        if (mc.theWorld != reel.world) return;
        int i = (int) Math.floor(t);
        float f = (float) (t - i);
        Tape.Frame frame = i >= 0 && i < reel.frames.size() ? reel.frames.get(i) : null;
        if (frame == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        RenderHelper.enableStandardItemLighting();
        mc.entityRenderer.enableLightmap();
        for (Integer id : frame.snaps.keySet()) {
            if (mode == Mode.EYES && id == target) continue;
            Tape.Actor a = reel.actors.get(id);
            if (a == null) continue;
            Entity g = reel.pose(a, i, mc.theWorld);
            if (g == null) continue;
            try { mc.getRenderManager().renderEntityStatic(g, f, false); } catch (Throwable ignored) {}
        }
        mc.entityRenderer.disableLightmap();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }

    // ------------------------------------------------------------------ export through Afterglow

    private void startExport() {
        AfterglowMod m = AfterglowMod.INSTANCE;
        if (m == null || !m.isEnabled()) { say("Turn on Afterglow in Solar Mods to export"); return; }
        if (Afterglow.recording()) { say("Afterglow is already recording"); return; }
        if (t >= last - 2) t = 0;
        Afterglow.toggleRecording();
        if (!Afterglow.recording()) { String s = Afterglow.toast(); say(s != null ? s : "Couldn't start the export"); return; }
        exporting = true;
        playing = true;
    }

    private void stopExport(boolean done) {
        exporting = false;
        if (Afterglow.recording()) Afterglow.toggleRecording();
        say(done ? "Exported to recordings/" : "Export stopped (saved so far to recordings/)");
    }

    // ------------------------------------------------------------------ layout

    private float barY() { return height - 36; }
    private float tlX() { return 50; }
    private float tlW() { return width - 50 - 250; }

    private float[] btn(int k) {                     // right side buttons: speed, mode, target, export
        float x = width - 244, y = barY() + 6;
        float[][] r = {{x, y, 34, 16}, {x + 38, y, 46, 16}, {x + 88, y, 86, 16}, {x + 178, y, 56, 16}};
        return r[k];
    }

    private String targetName() {
        Tape.Actor a = reel.actors.get(target);
        return a == null ? "-" : a.you ? a.name + " (you)" : a.name;
    }

    private static String time(double ticks) {
        double s = ticks / 20.0;
        return String.format("%d:%04.1f", (int) (s / 60), s % 60);
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        step();
        if (gameHud) drawGameHud(partial);
        if (exporting || uiHidden) {
            if (!exporting && System.currentTimeMillis() < noteUntil) Text.centered(note, width / 2f, 12, 9, Text.MEDIUM, 0xFFFFFFFF);
            return;
        }
        int ink = 0xFFFFFFFF, soft = 0xB4FFFFFF, glass = 0xB0101420, hi = 0x30FFFFFF, accent = 0xFFFFB648;
        // help line
        String help = mode == Mode.FREE ? "WASD move · Space / Shift up, down · Ctrl faster · drag to look · scroll = speed"
                : mode == Mode.FOLLOW ? "Drag to orbit · scroll = distance · Tab next player · F camera" : "Tab next player · F camera";
        RenderUtil.roundedRect(width / 2f - Text.width(help, 7, Text.REGULAR) / 2f - 8, 6, Text.width(help, 7, Text.REGULAR) + 16, 14, 7, glass);
        Text.centered(help, width / 2f, 9.5f, 7, Text.REGULAR, soft);
        Text.draw("REWIND", 10, 9, 8, Text.BOLD, accent);
        if (System.currentTimeMillis() < noteUntil) {
            float w = Text.width(note, 8, Text.MEDIUM) + 16;
            RenderUtil.roundedRect(width / 2f - w / 2f, 26, w, 16, 8, glass);
            Text.centered(note, width / 2f, 30, 8, Text.MEDIUM, ink);
        }
        // bar
        float y = barY();
        RenderUtil.roundedRect(8, y, width - 16, 28, 10, glass);
        boolean hp = RenderUtil.inside(mx, my, 14, y + 4, 22, 20);
        RenderUtil.roundedRect(14, y + 4, 22, 20, 6, hp ? hi : 0x18FFFFFF);
        if (playing) { RenderUtil.rect(21, y + 9, 3, 10, ink); RenderUtil.rect(26, y + 9, 3, 10, ink); }
        else RenderUtil.triangle(21, y + 8.5f, 21, y + 19.5f, 30, y + 14, ink);
        // timeline
        float x0 = tlX(), w = tlW(), ty = y + 17;
        Text.draw(time(t) + " / " + time(last), x0, y + 4, 7, Text.MEDIUM, soft);
        Text.right(String.format("-%.1f s", (last - t) / 20.0), x0 + w, y + 4, 7, Text.REGULAR, soft);
        RenderUtil.roundedRect(x0, ty, w, 4, 2, 0x40FFFFFF);
        float px = x0 + (float) (t / last) * w;
        RenderUtil.roundedRect(x0, ty, px - x0, 4, 2, accent);
        for (int h : hits) RenderUtil.rect(x0 + h / (float) last * w - 0.5f, ty - 2, 1, 8, 0xC0FF5A5A);
        RenderUtil.circle(px, ty + 2, scrubbing ? 5 : 4, ink);
        // buttons
        String[] labels = {SPEED_LABELS[speed], mode.label, "< " + targetName() + " >", "Export"};
        for (int k = 0; k < 4; k++) {
            if (k == 2 && mode == Mode.FREE) continue;
            float[] r = btn(k);
            boolean hv = RenderUtil.inside(mx, my, r[0], r[1], r[2], r[3]);
            RenderUtil.roundedRect(r[0], r[1], r[2], r[3], 6, k == 3 ? (hv ? 0xFFFFC870 : accent) : hv ? hi : 0x18FFFFFF);
            String l = Text.trim(labels[k], r[2] - 8, 7, Text.MEDIUM);
            Text.centered(l, r[0] + r[2] / 2f, r[1] + 4.5f, 7, Text.MEDIUM, k == 3 ? 0xFF1A1206 : ink);
        }
        Text.draw("K play · Left / Right 1 s · , . frame · M / right click lock mouse · G game HUD · H hide · Esc close", 14, y - 10, 6.5f, Text.REGULAR, 0x90FFFFFF);
    }

    // ------------------------------------------------------------------ your HUD as it was

    private static final net.minecraft.util.ResourceLocation WIDGETS = new net.minecraft.util.ResourceLocation("textures/gui/widgets.png");
    private static final net.minecraft.util.ResourceLocation ICONS = new net.minecraft.util.ResourceLocation("textures/gui/icons.png");

    /**
     * Your hotbar, health, food, armour and XP from the tape (when following you or seeing through your eyes, or in
     * Free), plus the Solar HUD mods. Drawn like the game draws them, above the replay bar.
     */
    private void drawGameHud(float partial) {
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc);
        Tape.Actor ta = reel.actors.get(target);
        boolean yours = mode == Mode.FREE || ta == null || ta.you;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, exporting || uiHidden ? 0 : -40, 0);       // above the bar
        Tape.Hud h = yours ? reel.hud((int) t) : null;
        if (h != null) drawVanillaHud(h, sr.getScaledWidth(), sr.getScaledHeight());
        GlStateManager.popMatrix();
        try {
            for (com.sunclient.module.HudModule m : com.sunclient.SunClient.modules.hud()) if (m.isEnabled()) m.draw(sr, false);
        } catch (Throwable ignored) {}
        com.sunclient.util.HudState.clean();
        GlStateManager.color(1, 1, 1, 1);
    }

    private void drawVanillaHud(Tape.Hud h, int w, int hgt) {
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1, 1, 1, 1);
        int cx = w / 2;
        mc.getTextureManager().bindTexture(WIDGETS);
        drawTexturedModalRect(cx - 91, hgt - 22, 0, 0, 182, 22);
        drawTexturedModalRect(cx - 91 - 1 + h.slot * 20, hgt - 22 - 1, 0, 22, 24, 22);
        mc.getTextureManager().bindTexture(ICONS);
        // XP bar
        int xpTop = hgt - 29;
        drawTexturedModalRect(cx - 91, xpTop, 0, 64, 182, 5);
        int fill = (int) (h.xp * 183);
        if (fill > 0) drawTexturedModalRect(cx - 91, xpTop, 0, 69, fill, 5);
        // hearts (with absorption after them), armour above, food on the right
        int hearts = MathHelper.ceiling_float_int((h.maxHealth + h.absorption) / 2f), rows = MathHelper.ceiling_float_int(hearts / 10f);
        int rowH = Math.max(10 - (rows - 2), 3), top = hgt - 39;
        int hp = MathHelper.ceiling_float_int(h.health), abs = MathHelper.ceiling_float_int(h.absorption);
        for (int i = hearts - 1; i >= 0; i--) {
            int x = cx - 91 + (i % 10) * 8, y = top - (i / 10) * rowH;
            drawTexturedModalRect(x, y, 16, 0, 9, 9);
            if (i * 2 + 1 < hp) drawTexturedModalRect(x, y, 52, 0, 9, 9);
            else if (i * 2 + 1 == hp) drawTexturedModalRect(x, y, 61, 0, 9, 9);
            else if (i * 2 >= MathHelper.ceiling_float_int(h.maxHealth) && (i * 2 - MathHelper.ceiling_float_int(h.maxHealth)) < abs) {
                int k = i * 2 - MathHelper.ceiling_float_int(h.maxHealth);
                drawTexturedModalRect(x, y, k + 1 < abs ? 160 : 169, 0, 9, 9);
            }
        }
        int armorTop = top - (rows - 1) * rowH - 10;
        if (h.armor > 0) for (int i = 0; i < 10; i++) {
            int x = cx - 91 + i * 8;
            drawTexturedModalRect(x, armorTop, i * 2 + 1 < h.armor ? 34 : i * 2 + 1 == h.armor ? 25 : 16, 9, 9, 9);
        }
        for (int i = 0; i < 10; i++) {
            int x = cx + 91 - i * 8 - 9;
            drawTexturedModalRect(x, top, 16, 27, 9, 9);
            if (i * 2 + 1 < h.food) drawTexturedModalRect(x, top, 52, 27, 9, 9);
            else if (i * 2 + 1 == h.food) drawTexturedModalRect(x, top, 61, 27, 9, 9);
        }
        if (h.level > 0) {
            String lv = String.valueOf(h.level);
            int lx = cx - mc.fontRendererObj.getStringWidth(lv) / 2, ly = hgt - 35;
            mc.fontRendererObj.drawString(lv, lx + 1, ly, 0); mc.fontRendererObj.drawString(lv, lx - 1, ly, 0);
            mc.fontRendererObj.drawString(lv, lx, ly + 1, 0); mc.fontRendererObj.drawString(lv, lx, ly - 1, 0);
            mc.fontRendererObj.drawString(lv, lx, ly, 8453920);
        }
        // hotbar items
        if (h.hotbar != null) {
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            for (int i = 0; i < 9; i++) {
                net.minecraft.item.ItemStack st = h.hotbar[i];
                if (st == null) continue;
                int x = cx - 90 + i * 20 + 2, y = hgt - 19;
                mc.getRenderItem().renderItemAndEffectIntoGUI(st, x, y);
                mc.getRenderItem().renderItemOverlays(mc.fontRendererObj, st, x, y);
            }
            GlStateManager.disableRescaleNormal();
            RenderHelper.disableStandardItemLighting();
        }
        GlStateManager.color(1, 1, 1, 1);
    }

    // ------------------------------------------------------------------ input

    private void seek(double ticks) { t = Math.max(0, Math.min(last, ticks)); }

    private void nextTarget() {
        List<Tape.Actor> ps = reel.players((int) t);
        if (ps.isEmpty()) return;
        int k = 0;
        for (int j = 0; j < ps.size(); j++) if (ps.get(j).id == target) k = j + 1;
        target = ps.get(k % ps.size()).id;
        Tape.Snap s = reel.snap((int) t, target);
        if (s != null) orbitYaw = s.headYaw;
    }

    private void nextMode() {
        mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
        if (mode == Mode.FREE) {              // step back from where the camera was so you aren't inside someone
            double r = Math.toRadians(yaw), pr = Math.toRadians(pitch);
            cx += Math.sin(r) * Math.cos(pr) * 3; cy += Math.sin(pr) * 3 + 0.5; cz -= Math.cos(r) * Math.cos(pr) * 3;
        }
        if (mode != Mode.FREE && reel.snap((int) t, target) == null) nextTarget();
    }

    private void lockMouse(boolean on) {
        mouseLocked = on;
        Mouse.setGrabbed(on);
        if (on) { Mouse.getDX(); Mouse.getDY(); }
        else Mouse.setCursorPosition(mc.displayWidth / 2, mc.displayHeight / 2);
        say(on ? "Mouse locked: move to look · M or Esc to unlock" : "Mouse unlocked");
    }

    @Override
    public void mouseClicked(int mx, int my, int button) {
        if (exporting) return;
        if (button == 1) { lockMouse(!mouseLocked); return; }
        if (mouseLocked) return;
        if (!uiHidden && button == 0) {
            float y = barY();
            if (RenderUtil.inside(mx, my, 14, y + 4, 22, 20)) { togglePlay(); return; }
            if (RenderUtil.inside(mx, my, tlX() - 4, y + 12, tlW() + 8, 14)) { scrubbing = true; scrub(mx); return; }
            for (int k = 0; k < 4; k++) {
                float[] r = btn(k);
                if (k == 2 && mode == Mode.FREE) continue;
                if (!RenderUtil.inside(mx, my, r[0], r[1], r[2], r[3])) continue;
                if (k == 0) speed = (speed + 1) % SPEEDS.length;
                else if (k == 1) nextMode();
                else if (k == 2) nextTarget();
                else startExport();
                return;
            }
            if (RenderUtil.inside(mx, my, 8, y, width - 16, 28)) return;
        }
        if (button == 0) { looking = true; lastMx = Mouse.getX(); lastMy = Mouse.getY(); }
    }

    private void scrub(int mx) { seek((mx - tlX()) / tlW() * last); }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long held) {
        if (scrubbing) scrub(mx);
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        scrubbing = false;
        looking = false;
    }

    @Override
    public void handleMouseInput() {
        try { super.handleMouseInput(); } catch (Exception e) { throw Sneaky.rethrow(e); }
        int w = Mouse.getEventDWheel();
        if (w == 0 || exporting) return;
        if (mode == Mode.FOLLOW) dist = MathHelper.clamp_float(dist - Math.signum(w) * 0.5f, 1.5f, 16);
        else if (mode == Mode.FREE) flySpeed = MathHelper.clamp_float(flySpeed * (w > 0 ? 1.25f : 0.8f), 1, 60);
    }

    private void togglePlay() {
        if (!playing && t >= last) t = 0;
        playing = !playing;
    }

    @Override
    public void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE && mouseLocked) { lockMouse(false); return; }
        if (key == Keyboard.KEY_ESCAPE) {
            if (exporting) { stopExport(false); playing = false; return; }
            mc.displayGuiScreen(null);
            return;
        }
        if (exporting) return;
        switch (key) {
            case Keyboard.KEY_K: togglePlay(); break;
            case Keyboard.KEY_LEFT: seek(t - 20); break;
            case Keyboard.KEY_RIGHT: seek(t + 20); break;
            case Keyboard.KEY_COMMA: playing = false; seek(Math.floor(t) - 1); break;
            case Keyboard.KEY_PERIOD: playing = false; seek(Math.floor(t) + 1); break;
            case Keyboard.KEY_TAB: nextTarget(); break;
            case Keyboard.KEY_F: nextMode(); break;
            case Keyboard.KEY_H: uiHidden = !uiHidden; break;
            case Keyboard.KEY_M: lockMouse(!mouseLocked); break;
            case Keyboard.KEY_G: gameHud = !gameHud; break;
            case Keyboard.KEY_LBRACKET: speed = Math.max(0, speed - 1); break;
            case Keyboard.KEY_RBRACKET: speed = Math.min(SPEEDS.length - 1, speed + 1); break;
            default: break;
        }
    }
}
