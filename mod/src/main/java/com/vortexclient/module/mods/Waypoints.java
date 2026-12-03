package com.vortexclient.module.mods;

import com.vortexclient.VortexClient;
import com.vortexclient.module.setting.KeySetting;
import com.vortexclient.gui.RenderUtil;
import com.vortexclient.gui.Text;
import com.vortexclient.gui.Theme;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import com.vortexclient.module.setting.NumberSetting;
import com.vortexclient.util.WaypointStore;
import com.vortexclient.util.WaypointStore.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Waypoints with a Sun Client look: a "sun pillar" of light rising from each spot, a half-sun marker and a glass label
 * with the name and distance (Smart labels show the name only near your crosshair). Waypoints you aren't facing show as
 * arrows at the screen edge. J adds one where you stand, dying drops a death waypoint, Right Shift → Waypoints edits.
 * The world pass only records the camera matrices; everything is drawn flat on the HUD.
 */
public class Waypoints extends Module {
    public static Waypoints INSTANCE;
    public final KeySetting key = add(new KeySetting("Add waypoint key", VortexClient.ADD_WAYPOINT));
    public final BoolSetting beams = add(new BoolSetting("Sun pillars", true));
    public final ModeSetting labels = add(new ModeSetting("Labels", "Smart", "Full", "Distance", "None"));
    public final BoolSetting arrows = add(new BoolSetting("Edge arrows", true));
    public final NumberSetting maxDist = add(new NumberSetting("Max distance", 0, 0, 10000, 100, " m").zeroLabel("Any"));
    public final BoolSetting deaths = add(new BoolSetting("Death waypoints", true));
    public final NumberSetting size = add(new NumberSetting("Label size", 100, 60, 160, 10, "%"));

    private final FloatBuffer mv = BufferUtils.createFloatBuffer(16), pj = BufferUtils.createFloatBuffer(16);
    private final IntBuffer vp = BufferUtils.createIntBuffer(16);
    private final float[] m = new float[16], p = new float[16];
    private double camX, camY, camZ;
    private boolean have, wasDead;

    public Waypoints() {
        super("Waypoints", "Mark places and find your way back: J adds one, Right Shift → Waypoints edits them", Category.MODS, true);
        INSTANCE = this;
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override
    public void onTick() {
        EntityPlayerSP pl = mc.thePlayer;
        if (pl == null) { wasDead = false; return; }
        boolean dead = pl.getHealth() <= 0 || pl.isDead;
        if (dead && !wasDead && deaths.on()) {
            BlockPos b = new BlockPos(pl);
            WaypointStore.add("Death", b.getX(), b.getY(), b.getZ(), true);
            WaypointStore.trimDeaths(3);
        }
        wasDead = dead;
    }

    /** J: a waypoint where you stand, named after the biome. */
    public void addHere() {
        EntityPlayerSP pl = mc.thePlayer;
        if (pl == null || mc.theWorld == null) return;
        BlockPos b = new BlockPos(pl);
        String base;
        try { base = mc.theWorld.getBiomeGenForCoords(b).biomeName; } catch (Exception e) { base = "Waypoint"; }
        if (base == null || base.isEmpty()) base = "Waypoint";
        int n = 1;
        for (Waypoint w : WaypointStore.here()) if (w.name.equals(base) || w.name.startsWith(base + " ")) n++;
        String name = n == 1 ? base : base + " " + n;
        WaypointStore.add(name, b.getX(), b.getY(), b.getZ(), false);
        mc.ingameGUI.setRecordPlaying("§6Waypoint §e" + name + "§f added §7(Right Shift → Waypoints to edit)", false);
    }

    /** Remembers this frame's camera so the HUD pass can place waypoints on screen. */
    @SubscribeEvent
    public void onWorldLast(RenderWorldLastEvent e) {
        if (!isEnabled()) { have = false; return; }
        mv.clear(); pj.clear(); vp.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, mv);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, pj);
        GL11.glGetInteger(GL11.GL_VIEWPORT, vp);
        mv.get(m); pj.get(p);
        net.minecraft.client.renderer.entity.RenderManager rm = mc.getRenderManager();
        camX = rm.viewerPosX; camY = rm.viewerPosY; camZ = rm.viewerPosZ;
        have = true;
    }

    private static final class Shown {
        Waypoint w; float sx, sy, topY, dist, ex, ey, angle; boolean onScreen;
        boolean full; float px, py, pw, ph;
    }

    /** eye = M v; returns {x, y, z, w} in clip space with eye kept in e. */
    private float[] project(double wx, double wy, double wz, float[] eye) {
        float x = (float) (wx - camX), y = (float) (wy - camY), z = (float) (wz - camZ);
        float ex = m[0] * x + m[4] * y + m[8] * z + m[12];
        float ey = m[1] * x + m[5] * y + m[9] * z + m[13];
        float ez = m[2] * x + m[6] * y + m[10] * z + m[14];
        float ew = m[3] * x + m[7] * y + m[11] * z + m[15];
        if (eye != null) { eye[0] = ex; eye[1] = ey; eye[2] = ez; }
        return new float[]{
                p[0] * ex + p[4] * ey + p[8] * ez + p[12] * ew,
                p[1] * ex + p[5] * ey + p[9] * ez + p[13] * ew,
                p[2] * ex + p[6] * ey + p[10] * ez + p[14] * ew,
                p[3] * ex + p[7] * ey + p[11] * ez + p[15] * ew};
    }

    /** Drawn on the HUD before the HUD elements (never into the HUD cache, so it follows the camera every frame). */
    public void draw(ScaledResolution sr) {
        if (!isEnabled() || !have || mc.thePlayer == null || mc.theWorld == null || mc.gameSettings.hideGUI) return;
        List<Waypoint> all = WaypointStore.here();
        if (all.isEmpty()) return;
        float W = sr.getScaledWidth(), H = sr.getScaledHeight();
        String dim = WaypointStore.dimension();
        List<Shown> shown = new ArrayList<Shown>();
        float[] eye = new float[3];
        for (Waypoint w : all) {
            if (!w.visible || !w.dim.equals(dim)) continue;
            double ax = w.x + 0.5, ay = w.y + 0.2, az = w.z + 0.5;
            double dx = ax - camX, dy = ay - camY, dz = az - camZ;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (maxDist.get() > 0 && dist > maxDist.get()) continue;
            Shown s = new Shown();
            s.w = w;
            s.dist = dist;
            float[] c = project(ax, ay, az, eye);
            if (c[3] > 0.05f) {
                s.sx = (c[0] / c[3] + 1) / 2f * W;
                s.sy = (1 - c[1] / c[3]) / 2f * H;
                s.onScreen = s.sx > -20 && s.sx < W + 20 && s.sy > -20 && s.sy < H + 20;
                float[] t = project(ax, ay + Math.min(160, 40 + dist * 0.6), az, null);
                s.topY = t[3] > 0.05f ? (1 - t[1] / t[3]) / 2f * H : -H;
            }
            if (!s.onScreen) {
                float rx = eye[0], ry = eye[1];
                if (eye[2] > 0 && Math.abs(rx) < 1e-3f) rx = 1e-3f;      // straight behind: pick a side
                s.angle = (float) Math.atan2(-ry, rx);
                float mx = W / 2f - 18, my = H / 2f - 18;
                float cs = (float) Math.cos(s.angle), sn = (float) Math.sin(s.angle);
                float k = Math.min(Math.abs(cs) < 1e-4f ? 1e9f : mx / Math.abs(cs), Math.abs(sn) < 1e-4f ? 1e9f : my / Math.abs(sn));
                s.ex = W / 2f + cs * k;
                s.ey = H / 2f + sn * k;
            }
            shown.add(s);
        }
        Collections.sort(shown, new Comparator<Shown>() {
            public int compare(Shown a, Shown b) { return Float.compare(b.dist, a.dist); }
        });
        float scale = (float) (size.get() / 100.0);
        layoutLabels(shown, W, H, scale);
        if (beams.on()) for (Shown s : shown) if (s.onScreen) pillar(s);
        for (Shown s : shown) {
            if (s.onScreen) marker(s, W, H, scale);
            else if (arrows.on()) arrow(s, scale);
        }
    }

    private void pillar(Shown s) {
        float bw = Math.max(1.2f, Math.min(7f, 90f / Math.max(1f, s.dist)));
        float top = Math.min(s.topY, s.sy - 8);
        int c = s.w.color;
        RenderUtil.gradient(s.sx - bw * 1.8f, top, bw * 3.6f, s.sy - top, c & 0x00FFFFFF, Theme.alpha(c, 0x30));
        RenderUtil.gradient(s.sx - bw / 2f, top, bw, s.sy - top, c & 0x00FFFFFF, Theme.alpha(c, 0xB0));
        RenderUtil.gradient(s.sx - 0.35f, top + (s.sy - top) * 0.3f, 0.7f, (s.sy - top) * 0.7f, 0x00FFFFFF, 0xC0FFFFFF);
    }

    private void marker(Shown s, float W, float H, float scale) {
        int c = s.w.color;
        float r = 4.2f * scale;
        RenderUtil.circle(s.sx, s.sy, r * 1.9f, Theme.alpha(c, 0x26));
        RenderUtil.halfDisc(s.sx, s.sy + r * 0.35f, r, Theme.alpha(c, 0xFF));
        RenderUtil.roundedRect(s.sx - r * 1.6f, s.sy + r * 0.35f, r * 3.2f, 1.2f * scale, 0.6f, 0xF0FFFFFF);
        if (s.w.death) RenderUtil.roundedRect(s.sx - 0.6f * scale, s.sy - r * 1.9f, 1.2f * scale, r * 1.2f, 0.6f, 0xFFFFFFFF);

        if (labels.is("None")) return;
        String dist = distText(s.dist);
        boolean full = s.full;
        float ts = 7.5f * scale, ds = 6.5f * scale;
        float nw = full ? Text.width(s.w.name, ts, Text.SEMIBOLD) : 0;
        float gap = full ? 5 * scale : 0, pw = s.pw, ph = s.ph;
        float px = s.px, py = s.py;
        if (py < s.sy - r * 2.2f - ph - 0.5f)      // pushed up by a nearer label: a thin stem back to its marker
            RenderUtil.rect(s.sx - 0.4f * scale, py + ph, 0.8f * scale, s.sy - r * 2.2f - (py + ph), Theme.alpha(c, 0x90));
        RenderUtil.roundedRect(px, py, pw, ph, ph / 2f, 0x8C0E0F14);
        RenderUtil.roundedRect(px + ph / 2f, py, pw - ph, 0.8f * scale, 0.4f, Theme.alpha(c, 0xE0));
        float tx = px + 6 * scale;
        if (full) {
            Text.draw(s.w.name, tx, py + (ph - Text.height(ts)) / 2f, ts, Text.SEMIBOLD, 0xFFFFFFFF);
            tx += nw + gap;
        }
        Text.draw(dist, tx, py + (ph - Text.height(ds)) / 2f, ds, Text.MEDIUM, full ? 0xC8FFFFFF : 0xF0FFFFFF);
    }

    /** Label sizes and places; nearer waypoints keep their spot and farther labels that would overlap move up. */
    private void layoutLabels(List<Shown> shown, float W, float H, float scale) {
        List<Shown> placed = new ArrayList<Shown>();
        for (int i = shown.size() - 1; i >= 0; i--) {         // shown is far first: walk near to far
            Shown s = shown.get(i);
            if (!s.onScreen) continue;
            if (labels.is("Full")) s.full = true;
            else if (labels.is("Distance")) s.full = false;
            else {      // Smart: the name shows near your crosshair (or when it's close)
                float dx = s.sx - W / 2f, dy = s.sy - H / 2f;
                s.full = dx * dx + dy * dy < (W * 0.16f) * (W * 0.16f) || s.dist < 24;
            }
            float ts = 7.5f * scale, ds = 6.5f * scale, r = 4.2f * scale;
            float nw = s.full ? Text.width(s.w.name, ts, Text.SEMIBOLD) : 0, dw = Text.width(distText(s.dist), ds, Text.MEDIUM);
            s.pw = nw + (s.full ? 5 * scale : 0) + dw + 12 * scale;
            s.ph = 13 * scale;
            s.px = s.sx - s.pw / 2f;
            s.py = s.sy - r * 2.2f - s.ph;
            for (int tries = 0; tries < 8; tries++) {
                Shown hit = null;
                for (Shown o : placed)
                    if (s.px < o.px + o.pw + 2 && o.px < s.px + s.pw + 2 && s.py < o.py + o.ph + 2 && o.py < s.py + s.ph + 2) { hit = o; break; }
                if (hit == null) break;
                s.py = hit.py - s.ph - 3 * scale;
            }
            placed.add(s);
        }
    }

    private void arrow(Shown s, float scale) {
        int c = s.w.color;
        float r = 5.5f * scale;
        float ca = (float) Math.cos(s.angle), sa = (float) Math.sin(s.angle);
        RenderUtil.circle(s.ex, s.ey, r + 2.5f * scale, 0x8C0E0F14);
        float tipX = s.ex + ca * r, tipY = s.ey + sa * r;
        float bx = s.ex - ca * r * 0.5f, by = s.ey - sa * r * 0.5f;
        float px = -sa * r * 0.75f, py = ca * r * 0.75f;
        RenderUtil.triangle(tipX, tipY, bx + px, by + py, bx - px, by - py, Theme.alpha(c, 0xFF));
        String dist = distText(s.dist);
        float ds = 6 * scale;
        float tw = Text.width(dist, ds, Text.MEDIUM);
        float lx = s.ex - ca * (r + 10 * scale) - tw / 2f, ly = s.ey - sa * (r + 10 * scale) - Text.height(ds) / 2f;
        Text.draw(dist, lx, ly, ds, Text.MEDIUM, 0xE6FFFFFF);
    }

    public static String distText(float d) {
        return d >= 1000 ? String.format(Locale.ROOT, "%.1f km", d / 1000f) : Math.round(d) + " m";
    }
}
