package com.sunclient.module.mods;

import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Text;
import com.sunclient.util.WaypointStore;
import com.sunclient.util.WaypointStore.Waypoint;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Waypoints with a Sun Client look: each one is a "sun pillar" (a soft beam of light rising from the spot), a small
 * rising-sun marker and a glass label with the name and distance. Labels shrink to just the distance away from your
 * crosshair, and waypoints behind you or off screen show as arrows at the edge. J adds one where you stand, dying
 * drops a death waypoint, and Right Shift → Waypoints edits them.
 */
public final class Waypoints extends Module {
    public final Setting.Key key = add(new Setting.Key("Add waypoint key", () -> com.sunclient.SunClient.WAYPOINT));
    public final Setting.Bool beams = add(new Setting.Bool("Sun pillars", true).help("A beam of light rising from each waypoint"));
    public final Setting.Choice labels = add(new Setting.Choice("Labels", "Smart", "Smart", "Full", "Distance", "None"));
    public final Setting.Bool arrows = add(new Setting.Bool("Edge arrows", true).help("Arrows at the screen edge for waypoints you aren't facing"));
    public final Setting.Num maxDist = add(new Setting.Num("Max distance", 0, 0, 10000, 100).suffix(" m").help("0 = any distance"));
    public final Setting.Bool deaths = add(new Setting.Bool("Death waypoints", true).help("Marks where you died (keeps the last 3)"));
    public final Setting.Num size = add(new Setting.Num("Label size", 100, 60, 160, 10).suffix("%"));

    private boolean wasDead;

    public Waypoints() {
        super("waypoints", "Waypoints", "Mark places and find your way back: J adds one, Right Shift → Waypoints edits them.", Category.UTILITY, true);
    }

    @Override
    public void tick() {
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        boolean dead = p.isDeadOrDying();
        if (dead && !wasDead && deaths.on()) {
            WaypointStore.add("Death", p.getBlockX(), p.getBlockY(), p.getBlockZ(), true);
            WaypointStore.trimDeaths(3);
        }
        wasDead = dead;
    }

    /** J: a waypoint where you stand, named after the biome. */
    public void addHere() {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || mc.level == null) return;
        String base = mc.level.getBiome(p.blockPosition()).unwrapKey().map(k -> pretty(k.identifier().getPath())).orElse("Waypoint");
        int n = 1;
        for (Waypoint w : WaypointStore.here()) if (w.name.equals(base) || w.name.startsWith(base + " ")) n++;
        String name = n == 1 ? base : base + " " + n;
        WaypointStore.add(name, p.getBlockX(), p.getBlockY(), p.getBlockZ(), false);
        p.sendOverlayMessage(Component.literal("§6☀ §fWaypoint §e" + name + "§f added §7(Right Shift → Waypoints to edit)"));
    }

    static String pretty(String path) {
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("_")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ drawing (HUD pass)

    private static final class Shown {
        Waypoint w; float sx, sy, topY, dist; boolean onScreen; float ex, ey, angle;
        boolean full; float px, py, pw, ph;
    }

    public void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden()) return;
        List<Waypoint> all = WaypointStore.here();
        if (all.isEmpty()) return;
        RenderUtil.G = g;
        Camera cam = mc.gameRenderer.mainCamera();
        Vec3 cp = cam.position();
        Vector3fc fwd = cam.forwardVector(), up = cam.upVector(), left = cam.leftVector();
        float W = g.guiWidth(), H = g.guiHeight();
        String dim = WaypointStore.dimension();
        List<Shown> shown = new ArrayList<>();
        for (Waypoint w : all) {
            if (!w.visible || !w.dim.equals(dim)) continue;
            Vec3 at = new Vec3(w.x + 0.5, w.y + 0.2, w.z + 0.5);
            double dist = at.distanceTo(cp);
            if (maxDist.get() > 0 && dist > maxDist.get()) continue;
            Vec3 d = at.subtract(cp);
            double fz = d.x * fwd.x() + d.y * fwd.y() + d.z * fwd.z();
            Shown s = new Shown();
            s.w = w;
            s.dist = (float) dist;
            if (fz > 0.05) {
                Vec3 ndc = mc.gameRenderer.projectPointToScreen(at);
                s.sx = (float) (ndc.x + 1) / 2f * W;
                s.sy = (float) (1 - ndc.y) / 2f * H;
                s.onScreen = s.sx > -20 && s.sx < W + 20 && s.sy > -20 && s.sy < H + 20;
                Vec3 topNdc = mc.gameRenderer.projectPointToScreen(at.add(0, Math.min(160, 40 + dist * 0.6), 0));
                s.topY = (float) (1 - topNdc.y) / 2f * H;
            }
            if (!s.onScreen) {
                // direction on screen: right = -left, up = up
                double rx = -(d.x * left.x() + d.y * left.y() + d.z * left.z());
                double ry = d.x * up.x() + d.y * up.y() + d.z * up.z();
                if (fz < 0 && Math.abs(rx) < 1e-3) rx = 1e-3;
                s.angle = (float) Math.atan2(-ry, rx);
                float mx = W / 2f - 18, my = H / 2f - 18;
                float c = (float) Math.cos(s.angle), sn = (float) Math.sin(s.angle);
                float k = Math.min(Math.abs(c) < 1e-4 ? 1e9f : mx / Math.abs(c), Math.abs(sn) < 1e-4 ? 1e9f : my / Math.abs(sn));
                s.ex = W / 2f + c * k;
                s.ey = H / 2f + sn * k;
            }
            shown.add(s);
        }
        shown.sort((a, b) -> Float.compare(b.dist, a.dist));     // far first, near on top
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
        // a soft outer glow and a bright core, fading out as it rises
        RenderUtil.gradient(s.sx - bw * 1.8f, top, bw * 3.6f, s.sy - top, c & 0x00FFFFFF, com.sunclient.ui.Theme.alpha(c, 0x30));
        RenderUtil.gradient(s.sx - bw / 2f, top, bw, s.sy - top, c & 0x00FFFFFF, com.sunclient.ui.Theme.alpha(c, 0xB0));
        RenderUtil.gradient(s.sx - 0.35f, top + (s.sy - top) * 0.3f, 0.7f, (s.sy - top) * 0.7f, 0x00FFFFFF, 0xC0FFFFFF);
    }

    private void marker(Shown s, float W, float H, float scale) {
        int c = s.w.color;
        float r = 4.2f * scale;
        // the mark: a half sun on its horizon
        RenderUtil.circle(s.sx, s.sy, r * 1.9f, com.sunclient.ui.Theme.alpha(c, 0x26));
        RenderUtil.halfDisc(s.sx, s.sy + r * 0.35f, r, com.sunclient.ui.Theme.alpha(c, 0xFF));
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
            RenderUtil.rect(s.sx - 0.4f * scale, py + ph, 0.8f * scale, s.sy - r * 2.2f - (py + ph), com.sunclient.ui.Theme.alpha(c, 0x90));
        RenderUtil.roundedRect(px, py, pw, ph, ph / 2f, 0x8C0E0F14);
        RenderUtil.roundedRect(px + ph / 2f, py, pw - ph, 0.8f * scale, 0.4f, com.sunclient.ui.Theme.alpha(c, 0xE0));
        float tx = px + 6 * scale;
        if (full) {
            Text.draw(s.w.name, tx, py + (ph - Text.height(ts)) / 2f, ts, Text.SEMIBOLD, 0xFFFFFFFF);
            tx += nw + gap;
        }
        Text.draw(dist, tx, py + (ph - Text.height(ds)) / 2f, ds, Text.MEDIUM, full ? 0xC8FFFFFF : 0xF0FFFFFF);
    }

    /** Label sizes and places; nearer waypoints keep their spot and farther labels that would overlap move up. */
    private void layoutLabels(List<Shown> shown, float W, float H, float scale) {
        List<Shown> placed = new ArrayList<>();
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
        // a chevron pointing at the waypoint
        float tipX = s.ex + ca * r, tipY = s.ey + sa * r;
        float bx = s.ex - ca * r * 0.5f, by = s.ey - sa * r * 0.5f;
        float px = -sa * r * 0.75f, py = ca * r * 0.75f;
        RenderUtil.triangle(tipX, tipY, bx + px, by + py, bx - px, by - py, com.sunclient.ui.Theme.alpha(c, 0xFF));
        String dist = distText(s.dist);
        float ds = 6 * scale;
        float tw = Text.width(dist, ds, Text.MEDIUM);
        float lx = s.ex - ca * (r + 10 * scale) - tw / 2f, ly = s.ey - sa * (r + 10 * scale) - Text.height(ds) / 2f;
        Text.draw(dist, lx, ly, ds, Text.MEDIUM, 0xE6FFFFFF);
    }

    static String distText(float d) {
        return d >= 1000 ? String.format(Locale.ROOT, "%.1f km", d / 1000f) : Math.round(d) + " m";
    }
}
