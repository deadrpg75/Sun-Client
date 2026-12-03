package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.mods.Waypoints;
import com.vortexclient.util.WaypointStore;
import com.vortexclient.util.WaypointStore.Waypoint;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Waypoints, a tab of the Right Shift menu: this world's waypoints (this dimension first) with colour, name, coordinates
 * and distance; click a name to rename it, the sun to change its colour, SHOWN / HIDDEN to hide it, ✕ to delete it.
 */
public class WaypointsScreen extends VortexScreen {
    private Waypoint editing;
    private String draft = "";

    public WaypointsScreen(GuiScreen parent) { super(parent); }

    @Override protected boolean panel() { return true; }
    @Override protected String menuTab() { return "Waypoints"; }

    @Override
    protected void render(float pt) {
        float top = menuBar();
        float x = 14, w = width - 28;
        boolean inWorld = mc.theWorld != null && mc.thePlayer != null;
        final Waypoints mod = Waypoints.INSTANCE;

        Text.draw("Waypoints", x, top, 12, Text.BOLD, Theme.INK_STRONG);
        String sub = inWorld ? "Press J in game to add one where you stand. Dying leaves a red death waypoint." : "Join a world to see and add its waypoints.";
        Text.draw(sub, x, top + Text.height(12) + 2, 7, Text.REGULAR, Theme.INK_SOFT);
        float bw = 112;
        if (inWorld) button("addwp", "+  ADD AT MY POSITION", x + w - bw, top + 2, bw, 16, true, new Runnable() { public void run() { mod.addHere(); } });
        float lw = Text.width("Show", 7, Text.SEMIBOLD);
        float sw = 18, sx = x + w - bw - 8 - sw - lw - 6;
        Text.draw("Show", sx, top + 2 + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.INK);
        hit(sx + lw + 4, top + 2, sw + 8, 16, new Runnable() { public void run() { mod.toggle(); VortexClient.config.save(VortexClient.modules); } });
        Theme.toggle(sx + lw + 6, top + 5, mod.isEnabled(), fade("wpon", mod.isEnabled()));

        float ly = top + 30, lh = height - ly - 10;
        RenderUtil.rect(x, ly - 5, w, 0.6f, Theme.alpha(Theme.INK, 0x22));
        if (!inWorld) return;
        List<Waypoint> list = new ArrayList<Waypoint>(WaypointStore.here());
        final String dim = WaypointStore.dimension();
        Collections.sort(list, new Comparator<Waypoint>() {
            public int compare(Waypoint a, Waypoint b) { return Boolean.compare(!a.dim.equals(dim), !b.dim.equals(dim)); }
        });
        if (list.isEmpty()) {
            Text.centered("No waypoints in this world yet", x + w / 2f, ly + 40, 9, Text.SEMIBOLD, Theme.INK_SOFT);
            Text.centered("Press J, or use Add at my position above.", x + w / 2f, ly + 54, 7.5f, Text.REGULAR, Theme.INK_FAINT);
            return;
        }
        clip(x - 2, ly, w + 4, lh);
        float rh = 26, y = ly - scroll;
        for (Waypoint wp : list) {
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

        float cx = x + 14, cy = y + h / 2f;
        hit(cx - 9, y + 3, 18, h - 6, new Runnable() { public void run() {
            int i = 0;
            for (int k = 0; k < WaypointStore.COLORS.length; k++) if (WaypointStore.COLORS[k] == wp.color) i = k + 1;
            wp.color = WaypointStore.COLORS[i % WaypointStore.COLORS.length];
            WaypointStore.save();
        } });
        RenderUtil.halfDisc(cx, cy + 2, 5.5f, wp.visible ? wp.color : Theme.alpha(wp.color, 0x60));
        RenderUtil.roundedRect(cx - 8, cy + 2, 16, 1.2f, 0.6f, Theme.INK_STRONG);

        float nx = x + 30;
        if (editing == wp) {
            RenderUtil.roundedRect(nx - 3, y + 4, 150, 12, 4, Theme.alpha(Theme.ACCENT, 0x30));
            float tw = Text.draw(draft, nx, y + 4 + (12 - Text.height(8.5f)) / 2f, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(nx + tw + 1, y + 6, 0.8f, 8, Theme.ACCENT);
        } else {
            float tw = Text.width(wp.name, 8.5f, Text.SEMIBOLD);
            boolean no = hit(nx - 3, y + 3, tw + 6, 13, new Runnable() { public void run() { editing = wp; draft = wp.name; } });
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

        String dist = "";
        if (here && mc.thePlayer != null) dist = Waypoints.distText((float) Math.sqrt(mc.thePlayer.getDistanceSq(wp.x + 0.5, wp.y, wp.z + 0.5)));
        float rx = x + w - 10;
        boolean dx = hit(rx - 16, y + 5, 16, 16, new Runnable() { public void run() { WaypointStore.remove(wp); if (editing == wp) editing = null; } });
        Icons.close(rx - 8, y + h / 2f, dx ? Theme.DANGER : Theme.INK_SOFT);
        rx -= 22;
        boolean vo = hit(rx - 30, y + 5, 30, 16, new Runnable() { public void run() { wp.visible = !wp.visible; WaypointStore.save(); } });
        RenderUtil.roundedRect(rx - 30, y + 6, 30, 14, 4, wp.visible ? Theme.alpha(Theme.OK, vo ? 0x60 : 0x38) : Theme.alpha(Theme.INK, vo ? 0x30 : 0x18));
        Text.centered(wp.visible ? "SHOWN" : "HIDDEN", rx - 15, y + 6 + (14 - Text.height(5.5f)) / 2f, 5.5f, Text.BOLD, wp.visible ? Theme.OK : Theme.INK_SOFT);
        rx -= 38;
        if (!dist.isEmpty()) Text.right(dist, rx, y + (h - Text.height(8)) / 2f, 8, Text.SEMIBOLD, Theme.INK);
    }

    private static String prettyDim(String dim) {
        String p = dim.contains(":") ? dim.substring(dim.indexOf(':') + 1) : dim;
        if (p.equals("overworld")) return "Overworld";
        if (p.equals("the_nether")) return "Nether";
        if (p.equals("the_end")) return "The End";
        return p;
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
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
        if (key != 0 && key == VortexClient.OPEN_MENU.getKeyCode() && mc.theWorld != null) mc.displayGuiScreen(null);
    }

    @Override
    public void onGuiClosed() { if (editing != null && !draft.trim().isEmpty()) { editing.name = draft.trim(); WaypointStore.save(); } }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
