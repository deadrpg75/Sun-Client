package com.sunclient.ui;

import com.sunclient.module.Modules;
import com.sunclient.util.WaypointStore;
import com.sunclient.util.WaypointStore.Waypoint;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Waypoints, a tab of the Right Shift menu: this world's waypoints (this dimension first) with colour, name, coordinates
 * and distance; click a name to rename it, the dot to change its colour, the eye to hide it, ✕ to delete it.
 */
public class WaypointsScreen extends VortexScreen {
    private Waypoint editing;
    private String draft = "";

    public WaypointsScreen(Screen parent) { super(parent); }

    @Override protected boolean panel() { return true; }
    @Override protected String menuTab() { return "Waypoints"; }

    @Override
    protected void render(float pt) {
        float top = menuBar();
        float x = 14, w = width - 28;
        boolean inWorld = mc.level != null && mc.player != null;

        // header: what this is, the module switch, add here
        Text.draw("Waypoints", x, top, 12, Text.BOLD, Theme.INK_STRONG);
        String sub = inWorld ? "Press J in game to add one where you stand. Dying leaves a red death waypoint." : "Join a world to see and add its waypoints.";
        Text.draw(sub, x, top + Text.height(12) + 2, 7, Text.REGULAR, Theme.INK_SOFT);
        float bw = 112;
        if (inWorld) button("addwp", "+  ADD AT MY POSITION", x + w - bw, top + 2, bw, 16, true, () -> Modules.WAYPOINTS.addHere());
        float sw = 18, sx = x + w - bw - 8 - sw - Text.width("Show", 7, Text.SEMIBOLD) - 6;
        Text.draw("Show", sx, top + 2 + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.INK);
        hit(sx + Text.width("Show", 7, Text.SEMIBOLD) + 4, top + 2, sw + 8, 16, () -> { Modules.WAYPOINTS.toggle(); com.sunclient.config.Config.save(); });
        Theme.toggle(sx + Text.width("Show", 7, Text.SEMIBOLD) + 6, top + 5, Modules.WAYPOINTS.on(), fade("wpon", Modules.WAYPOINTS.on()));

        float ly = top + 30, lh = height - ly - 10;
        RenderUtil.rect(x, ly - 5, w, 0.6f, Theme.alpha(Theme.INK, 0x22));
        if (!inWorld) return;
        List<Waypoint> list = new ArrayList<>(WaypointStore.here());
        String dim = WaypointStore.dimension();
        list.sort((a, b) -> Boolean.compare(!a.dim.equals(dim), !b.dim.equals(dim)));
        if (list.isEmpty()) {
            Text.centered("No waypoints in this world yet", x + w / 2f, ly + 40, 9, Text.SEMIBOLD, Theme.INK_SOFT);
            Text.centered("Press J, or use Add at my position above.", x + w / 2f, ly + 54, 7.5f, Text.REGULAR, Theme.INK_FAINT);
            return;
        }
        clip(x - 2, ly, w + 4, lh);
        float rh = 26, y = ly - scroll;
        for (final Waypoint wp : list) {
            if (y + rh >= ly - rh && y <= ly + lh) row(wp, x, y, w, rh, dim);
            y += rh + 4;
        }
        unclip();
        scrollMax = Math.max(0, list.size() * (rh + 4) - lh);
    }

    private void row(final Waypoint wp, float x, float y, float w, float h, String dim) {
        boolean here = wp.dim.equals(dim);
        boolean over = hover(x, y, w, h);
        float f = fade("wp" + System.identityHashCode(wp), over);
        RenderUtil.roundedRect(x, y, w, h, 7, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, Theme.LIGHT ? 0xB0 : 0x90), Theme.alpha(Theme.SURFACE_HI, 0xE0), f));

        // colour: the waypoint's little sun; click for the next colour
        float cx = x + 14, cy = y + h / 2f;
        hit(cx - 9, y + 3, 18, h - 6, () -> {
            int i = 0;
            for (int k = 0; k < WaypointStore.COLORS.length; k++) if (WaypointStore.COLORS[k] == wp.color) i = k + 1;
            wp.color = WaypointStore.COLORS[i % WaypointStore.COLORS.length];
            WaypointStore.save();
        });
        RenderUtil.halfDisc(cx, cy + 2, 5.5f, wp.visible ? wp.color : Theme.alpha(wp.color, 0x60));
        RenderUtil.roundedRect(cx - 8, cy + 2, 16, 1.2f, 0.6f, Theme.INK_STRONG);

        // name (click to rename)
        float nx = x + 30;
        if (editing == wp) {
            RenderUtil.roundedRect(nx - 3, y + 4, 150, 12, 4, Theme.alpha(Theme.ACCENT, 0x30));
            float tw = Text.draw(draft, nx, y + 4 + (12 - Text.height(8.5f)) / 2f, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(nx + tw + 1, y + 6, 0.8f, 8, Theme.ACCENT);
        } else {
            float tw = Text.width(wp.name, 8.5f, Text.SEMIBOLD);
            boolean no = hit(nx - 3, y + 3, tw + 6, 13, () -> { editing = wp; draft = wp.name; });
            Text.draw(wp.name, nx, y + 4 + (12 - Text.height(8.5f)) / 2f, 8.5f, Text.SEMIBOLD, no ? Theme.ACCENT : Theme.INK_STRONG);
            if (wp.death) {
                float bx = nx + tw + 6;
                RenderUtil.roundedRect(bx, y + 6, Text.width("DEATH", 5.5f, Text.BOLD) + 8, 9, 4.5f, Theme.alpha(0xFFFF5A5A, 0x40));
                Text.draw("DEATH", bx + 4, y + 6 + (9 - Text.height(5.5f)) / 2f, 5.5f, Text.BOLD, 0xFFFF7A7A);
            }
        }
        String where = String.format(Locale.ROOT, "%d, %d, %d", wp.x, wp.y, wp.z);
        String dimName = here ? "" : "  ·  " + prettyDim(wp.dim);
        Text.draw(where + dimName, nx, y + 16, 6.5f, Text.REGULAR, Theme.INK_SOFT);

        // distance
        String dist = "";
        if (here && mc.player != null) {
            double d = Math.sqrt(mc.player.distanceToSqr(wp.x + 0.5, wp.y, wp.z + 0.5));
            dist = d >= 1000 ? String.format(Locale.ROOT, "%.1f km", d / 1000) : Math.round(d) + " m";
        }
        float rx = x + w - 10;
        // delete
        boolean dx = hit(rx - 16, y + 5, 16, 16, () -> { WaypointStore.remove(wp); if (editing == wp) editing = null; });
        Icons.close(rx - 8, y + h / 2f, dx ? Theme.DANGER : Theme.INK_SOFT);
        rx -= 22;
        // show / hide
        boolean vo = hit(rx - 30, y + 5, 30, 16, () -> { wp.visible = !wp.visible; WaypointStore.save(); });
        RenderUtil.roundedRect(rx - 30, y + 6, 30, 14, 4, wp.visible ? Theme.alpha(Theme.OK, vo ? 0x60 : 0x38) : Theme.alpha(Theme.INK, vo ? 0x30 : 0x18));
        Text.centered(wp.visible ? "SHOWN" : "HIDDEN", rx - 15, y + 6 + (14 - Text.height(5.5f)) / 2f, 5.5f, Text.BOLD, wp.visible ? Theme.OK : Theme.INK_SOFT);
        rx -= 38;
        if (!dist.isEmpty()) Text.right(dist, rx, y + (h - Text.height(8)) / 2f, 8, Text.SEMIBOLD, Theme.INK);
    }

    private static String prettyDim(String dim) {
        String p = dim.contains(":") ? dim.substring(dim.indexOf(':') + 1) : dim;
        switch (p) {
            case "overworld": return "Overworld";
            case "the_nether": return "Nether";
            case "the_end": return "The End";
            default: return p;
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (editing != null) {
            if (key == Keyboard.KEY_ESCAPE) editing = null;
            else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                if (!draft.trim().isEmpty()) { editing.name = draft.trim(); WaypointStore.save(); }
                editing = null;
            } else if (key == Keyboard.KEY_BACK) { if (!draft.isEmpty()) draft = draft.substring(0, draft.length() - 1); }
            else if (c >= 32 && c != 127 && draft.length() < 32) draft += c;
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (key != 0 && key == net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(com.sunclient.SunClient.MENU).getValue()
                && mc.level != null) mc.gui.setScreen(null);
    }

    @Override
    public void removed() { if (editing != null && !draft.trim().isEmpty()) { editing.name = draft.trim(); WaypointStore.save(); } }

    @Override
    public boolean isPauseScreen() { return false; }
}
