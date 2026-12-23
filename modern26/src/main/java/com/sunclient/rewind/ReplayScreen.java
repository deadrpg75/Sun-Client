package com.sunclient.rewind;

import com.mojang.authlib.GameProfile;
import com.sunclient.ui.Keyboard;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.SunScreen;
import com.sunclient.ui.Text;
import com.sunclient.util.Afterglow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Plays a Rewind reel back in the live world: everyone on the tape gets a stand-in where they were, the real
 * entities are hidden, and you watch from a free camera, behind a player or through their eyes. The game keeps
 * running underneath, so it doesn't pause.
 */
public class ReplayScreen extends SunScreen {
    private static ReplayScreen active;

    /** While a replay shows, every real entity is hidden (paintings and item frames stay). */
    public static boolean hides(Entity e) {
        return active != null && e.getId() > -100000 && !(e instanceof HangingEntity);
    }

    /** Poses the stand-ins and the camera; called at the start of every frame. */
    public static void frame() { if (active != null) active.step(); }

    private enum Mode { FOLLOW("Follow"), EYES("Eyes"), FREE("Free");
        final String label; Mode(String l) { label = l; } }

    private static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1f, 2f};
    private static final String[] SPEED_LABELS = {"0.1x", "0.25x", "0.5x", "1x", "2x"};

    private final Tape.Reel reel;
    private final int last;
    private final List<Integer> hits = new ArrayList<>();
    private final List<Entity> ghosts = new ArrayList<>();
    private RemotePlayer cam;
    private Entity savedCam;
    private boolean savedHide, started;

    private double t;
    private int lastFrame = -1;
    private boolean playing = true, uiHidden, scrubbing, looking, exporting;
    private int speed = 3;
    private Mode mode = Mode.FOLLOW;
    private int target;
    private double cx, cy, cz;
    private float yaw, pitch, orbitYaw, orbitPitch = 15, dist = 4, flySpeed = 8;
    private int lookX, lookY;
    private long lastNs;
    private String note = "";
    private long noteUntil;

    public ReplayScreen(Tape.Reel reel) {
        super(null);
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

    @Override public boolean isPauseScreen() { return false; }
    @Override protected void drawBackdrop() {}

    @Override
    protected void init() {
        super.init();
        if (started) return;
        started = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        savedCam = mc.getCameraEntity();
        savedHide = RewindSwing.hudHidden();
        cam = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "Rewind"));
        Entity p = mc.player;
        cx = p.getX(); cy = p.getEyeY(); cz = p.getZ();
        yaw = p.getYRot(); pitch = p.getXRot(); orbitYaw = yaw;
        List<Tape.Actor> ps = reel.players(0);
        target = ps.isEmpty() ? -1 : ps.get(0).id;
        if (target < 0) mode = Mode.FREE;
        for (Tape.Actor a : reel.actors.values()) {
            Entity g = a.ghost(mc.level);
            if (g == null) continue;
            g.setPos(0, -1000, 0);
            mc.level.addEntity(g);
            ghosts.add(g);
        }
        active = this;
        RewindSwing.hideHud(true);
        mc.setCameraEntity(cam);
        lastNs = System.nanoTime();
        step();
    }

    @Override
    public void removed() {
        super.removed();
        if (!started || active != this) return;
        if (exporting) stopExport(false);
        active = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) for (Entity g : ghosts) mc.level.removeEntity(g.getId(), Entity.RemovalReason.DISCARDED);
        ghosts.clear();
        RewindSwing.hideHud(savedHide);
        mc.setCameraEntity(savedCam != null && savedCam.level() == mc.level ? savedCam : mc.player);
    }

    private void say(String s) { note = s; noteUntil = System.currentTimeMillis() + 2500; }

    // ------------------------------------------------------------------ time and camera

    private void step() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != reel.level || cam == null) { mc.gui.setScreen(null); return; }
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastNs) / 1e9);
        lastNs = now;
        if (playing && !scrubbing) {
            t += dt * 20 * SPEEDS[speed];
            if (t >= last) { t = last; playing = false; if (exporting) stopExport(true); }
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
        if (looking && mouseDown) {
            float dx = (mx - lookX) * 0.45f, dy = (my - lookY) * 0.45f;
            lookX = mx; lookY = my;
            if (mode == Mode.FOLLOW) { orbitYaw += dx; orbitPitch = Math.clamp(orbitPitch + dy, -80, 85); }
            else if (mode == Mode.FREE) { yaw += dx; pitch = Math.clamp(pitch + dy, -90, 90); }
        } else looking = false;

        int i = (int) Math.floor(t);
        float f = (float) (t - i);
        boolean crossed = i != lastFrame;
        lastFrame = i;
        for (Tape.Actor a : reel.actors.values()) {
            Entity g = a.ghost;
            if (g == null) continue;
            if (reel.snap(i, a.id) == null || (mode == Mode.EYES && a.id == target)) { g.setPos(g.getX(), -1000, g.getZ()); g.yo = g.yOld = -1000; continue; }
            reel.pose(a, i, f, g, crossed);
        }
        Tape.Snap s0 = reel.snap(i, target), s1 = reel.snap(i + 1, target);
        if (s1 == null) s1 = s0;
        if (mode != Mode.FREE && s0 != null) {
            double ex = Mth.lerp(f, s0.x, s1.x), ez = Mth.lerp(f, s0.z, s1.z);
            double ey = Mth.lerp(f, s0.y, s1.y) + (s0.pose == net.minecraft.world.entity.Pose.CROUCHING ? 1.27 : 1.62);
            if (mode == Mode.EYES) {
                cx = ex; cy = ey; cz = ez;
                yaw = Mth.rotLerp(f, s0.headYaw, s1.headYaw);
                pitch = Mth.lerp(f, s0.pitch, s1.pitch);
            } else {
                double r = Math.toRadians(orbitYaw), pr = Math.toRadians(orbitPitch);
                double lx = -Math.sin(r) * Math.cos(pr), ly = -Math.sin(pr), lz = Math.cos(r) * Math.cos(pr);
                cx = ex - lx * dist; cy = ey - ly * dist; cz = ez - lz * dist;
                yaw = orbitYaw; pitch = orbitPitch;
            }
        }
        double feet = cy - cam.getEyeHeight();
        cam.setPos(cx, feet, cz);
        cam.xo = cam.xOld = cx; cam.yo = cam.yOld = feet; cam.zo = cam.zOld = cz;
        cam.setYRot(yaw); cam.yRotO = yaw; cam.yHeadRot = cam.yHeadRotO = yaw;
        cam.setXRot(pitch); cam.xRotO = pitch;
    }

    // ------------------------------------------------------------------ export through Afterglow

    private void startExport() {
        com.sunclient.module.mods.Extras.Afterglow m = com.sunclient.module.Modules.AFTERGLOW;
        if (m == null || !m.on()) { say("Turn on Afterglow in Solar Mods to export"); return; }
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

    // ------------------------------------------------------------------ drawing

    private float barY() { return height - 36; }
    private float tlX() { return 50; }
    private float tlW() { return width - 50 - 250; }

    private float[] btn(int k) {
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
    protected void render(float partial) {
        if (exporting || uiHidden) {
            if (!exporting && System.currentTimeMillis() < noteUntil) Text.centered(note, width / 2f, 12, 9, Text.MEDIUM, 0xFFFFFFFF);
            if (!exporting) hit(0, 0, width, height, this::toggleUi);
            return;
        }
        int ink = 0xFFFFFFFF, soft = 0xB4FFFFFF, glass = 0xB0101420, hi = 0x30FFFFFF, accent = 0xFFFFB648;
        String help = mode == Mode.FREE ? "WASD move · Space / Shift up, down · Ctrl faster · drag to look · scroll = speed"
                : mode == Mode.FOLLOW ? "Drag to orbit · scroll = distance · Tab next player · F camera" : "Tab next player · F camera";
        float hw = Text.width(help, 7, Text.REGULAR);
        RenderUtil.roundedRect(width / 2f - hw / 2f - 8, 6, hw + 16, 14, 7, glass);
        Text.centered(help, width / 2f, 9.5f, 7, Text.REGULAR, soft);
        Text.draw("REWIND", 10, 9, 8, Text.BOLD, accent);
        if (System.currentTimeMillis() < noteUntil) {
            float w = Text.width(note, 8, Text.MEDIUM) + 16;
            RenderUtil.roundedRect(width / 2f - w / 2f, 26, w, 16, 8, glass);
            Text.centered(note, width / 2f, 30, 8, Text.MEDIUM, ink);
        }
        float y = barY();
        RenderUtil.roundedRect(8, y, width - 16, 28, 10, glass);
        hit(8, y, width - 16, 28, null);                          // clicks on the bar don't turn the camera
        boolean hp = hover(14, y + 4, 22, 20);
        RenderUtil.roundedRect(14, y + 4, 22, 20, 6, hp ? hi : 0x18FFFFFF);
        if (playing) { RenderUtil.rect(21, y + 9, 3, 10, ink); RenderUtil.rect(26, y + 9, 3, 10, ink); }
        else RenderUtil.triangle(21, y + 8.5f, 21, y + 19.5f, 30, y + 14, ink);
        hit(14, y + 4, 22, 20, this::togglePlay);
        float x0 = tlX(), w = tlW(), ty = y + 17;
        Text.draw(time(t) + " / " + time(last), x0, y + 4, 7, Text.MEDIUM, soft);
        Text.right(String.format("-%.1f s", (last - t) / 20.0), x0 + w, y + 4, 7, Text.REGULAR, soft);
        RenderUtil.roundedRect(x0, ty, w, 4, 2, 0x40FFFFFF);
        float px = x0 + (float) (t / last) * w;
        RenderUtil.roundedRect(x0, ty, Math.max(0, px - x0), 4, 2, accent);
        for (int h : hits) RenderUtil.rect(x0 + h / (float) last * w - 0.5f, ty - 2, 1, 8, 0xC0FF5A5A);
        RenderUtil.circle(px, ty + 2, scrubbing ? 5 : 4, ink);
        hit(x0 - 4, y + 12, w + 8, 14, () -> { scrubbing = true; scrub(mx); });
        String[] labels = {SPEED_LABELS[speed], mode.label, "< " + targetName() + " >", "Export"};
        Runnable[] acts = {() -> speed = (speed + 1) % SPEEDS.length, this::nextMode, this::nextTarget, this::startExport};
        for (int k = 0; k < 4; k++) {
            if (k == 2 && mode == Mode.FREE) continue;
            float[] r = btn(k);
            boolean hv = hover(r[0], r[1], r[2], r[3]);
            RenderUtil.roundedRect(r[0], r[1], r[2], r[3], 6, k == 3 ? (hv ? 0xFFFFC870 : accent) : hv ? hi : 0x18FFFFFF);
            Text.centered(Text.trim(labels[k], r[2] - 8, 7, Text.MEDIUM), r[0] + r[2] / 2f, r[1] + 4.5f, 7, Text.MEDIUM, k == 3 ? 0xFF1A1206 : ink);
            hit(r[0], r[1], r[2], r[3], acts[k]);
        }
        Text.draw("K play · Left / Right 1 s · , . frame · [ ] speed · H hide · Esc close", 14, y - 10, 6.5f, Text.REGULAR, 0x90FFFFFF);
    }

    // ------------------------------------------------------------------ input

    private void toggleUi() { uiHidden = !uiHidden; }

    private void seek(double ticks) { t = Math.max(0, Math.min(last, ticks)); }

    private void scrub(int x) { seek((x - tlX()) / tlW() * last); }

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
        if (mode == Mode.FREE) {              // step back so the camera isn't inside someone
            double r = Math.toRadians(yaw), pr = Math.toRadians(pitch);
            cx += Math.sin(r) * Math.cos(pr) * 3; cy += Math.sin(pr) * 3 + 0.5; cz -= Math.cos(r) * Math.cos(pr) * 3;
        } else if (reel.snap((int) t, target) == null) nextTarget();
    }

    private void togglePlay() {
        if (!playing && t >= last) t = 0;
        playing = !playing;
    }

    @Override
    protected void onEmptyClick(int x, int y, int button) {
        if (button == 0 && !exporting) { looking = true; lookX = x; lookY = y; }
    }

    @Override
    protected void mouseClickMove(int x, int y, int button) { if (scrubbing) scrub(x); }

    @Override
    protected void mouseReleased(int x, int y, int state) { scrubbing = false; looking = false; }

    @Override
    protected void onScroll(int dir) {
        if (exporting) return;
        if (mode == Mode.FOLLOW) dist = Math.clamp(dist + dir * 0.5f, 1.5f, 16);
        else if (mode == Mode.FREE) flySpeed = Math.clamp(flySpeed * (dir < 0 ? 1.25f : 0.8f), 1, 60);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            if (exporting) { stopExport(false); playing = false; return; }
            Minecraft.getInstance().gui.setScreen(null);
            return;
        }
        if (exporting) return;
        if (key == Keyboard.KEY_LEFT) seek(t - 20);
        else if (key == Keyboard.KEY_RIGHT) seek(t + 20);
        else if (key == Keyboard.KEY_TAB) nextTarget();
        switch (Character.toLowerCase(c)) {
            case 'k': togglePlay(); break;
            case ',': playing = false; seek(Math.floor(t) - 1); break;
            case '.': playing = false; seek(Math.floor(t) + 1); break;
            case 'f': nextMode(); break;
            case 'h': toggleUi(); break;
            case '[': speed = Math.max(0, speed - 1); break;
            case ']': speed = Math.min(SPEEDS.length - 1, speed + 1); break;
            default: break;
        }
    }

    /** Test hook. */
    public void testKey(char c) { keyTyped(c, 0); }
}
