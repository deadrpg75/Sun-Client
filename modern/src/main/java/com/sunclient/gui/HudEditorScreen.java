package com.sunclient.gui;

import com.sunclient.config.Config;
import com.sunclient.module.HudModule;
import com.sunclient.module.Modules;
import com.sunclient.module.Presets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/**
 * HUD editor: drag elements (they snap to the edges, the centre lines and each other), scroll over one to resize
 * it, click its switch in the list to show or hide it. Elements keep their corner anchor when the window resizes.
 */
public final class HudEditorScreen extends SunScreen {
    private HudModule selected, dragging;
    private int offX, offY;
    private Integer guideX, guideY;
    private boolean listOpen = false;

    public HudEditorScreen(Screen parent) { super("Edit HUD", parent); }

    @Override
    protected void draw(GuiGraphics g, int mx, int my, float partial) {
        float t = out(openT());
        if (minecraft.level == null) Scenery.draw(g, width, height, 0.0f);
        g.fill(0, 0, width, height, Draw.alpha(0x50000000, t));
        // grid
        int step = 16;
        for (int x = width / 2 % step; x < width; x += step) g.fill(x, 0, x + 1, height, 0x0CFFFFFF);
        for (int y = height / 2 % step; y < height; y += step) g.fill(0, y, width, y + 1, 0x0CFFFFFF);
        g.fill(width / 2, 0, width / 2 + 1, height, 0x22FFFFFF);
        g.fill(0, height / 2, width, height / 2 + 1, 0x22FFFFFF);

        List<HudModule> huds = Modules.huds();
        for (HudModule m : huds) {
            if (!m.on()) continue;
            int[] r = m.rect(width, height);
            float hv = region("hud:" + m.id, r[0], r[1], r[2], r[3], () -> selected = m, p -> drag(m, p));
            boolean sel = m == selected;
            if (hv > 0 || sel) g.fill(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, Draw.alpha(0x30FFFFFF, Math.max(hv, sel ? 1 : 0)));
            m.draw(g, width, height, true);
            int oc = sel ? Theme.ACCENT : Draw.alpha(0xFFFFFFFF, 0.25f + 0.5f * hv);
            g.renderOutline(r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, oc);
            if (sel || hv > 0.5f) {
                String label = m.name + "  " + Math.round(m.scale.get() * 100) + "%";
                int lw = Text.width(label, Text.SMALL) + 8;
                int ly = r[1] - 12 < 2 ? r[1] + r[3] + 2 : r[1] - 12;
                Draw.round(g, r[0], ly, lw, 10, 3, Draw.alpha(Theme.PRIMARY_BG, 0.9f));
                Text.draw(g, label, Text.SMALL, r[0] + 4, ly + 2, Theme.PRIMARY_FG);
            }
        }
        if (guideX != null) g.fill(guideX, 0, guideX + 1, height, Theme.ACCENT);
        if (guideY != null) g.fill(0, guideY, width, guideY + 1, Theme.ACCENT);

        toolbar(g, t);
        if (listOpen) list(g);
    }

    private void toolbar(GuiGraphics g, float t) {
        int w = 330, h = 26, x = (width - w) / 2, y = Math.round(height - h - 10 + (1 - t) * 12);
        Draw.shadow(g, x, y, w, h, 13, 8, 0x50000000);
        Draw.round(g, x, y, w, h, 13, Theme.light ? 0xF2FFFFFF : 0xF0121C40);
        logo(g, x + 9, y + 6, 14, Theme.ACCENT);
        Text.draw(g, "Edit HUD", Text.UI_BOLD, x + 28, y + 9, Theme.TEXT);
        int bx = x + 86;
        bx += tbButton(g, "Elements", bx, y + 4, () -> listOpen = !listOpen) + 4;
        bx += tbButton(g, "Solar Mods", bx, y + 4, () -> minecraft.setScreen(new ModsScreen(this))) + 4;
        bx += tbButton(g, "Reset kit", bx, y + 4, () -> {
            String p = Config.preset == null || Config.preset.isEmpty() ? "Max FPS" : Config.preset;
            Presets.apply(p);
        }) + 4;
        button(g, "done", "Done", x + w - 58, y + 4, 52, 18, true, this::onClose);
    }

    private int tbButton(GuiGraphics g, String label, int x, int y, Runnable r) {
        int w = Text.width(label, Text.SMALL) + 14;
        float hv = region("tb:" + label, x, y, w, 18, r);
        Draw.round(g, x, y, w, 18, 9, Draw.alpha(Theme.TEXT, 0.06f + 0.08f * hv));
        Text.centered(g, label, Text.SMALL, x + w / 2, y + 6, Theme.TEXT);
        return w;
    }

    /** The element list: switch HUD elements on and off. */
    private void list(GuiGraphics g) {
        List<HudModule> huds = Modules.huds();
        int w = 170, rowH = 18, h = Math.min(height - 70, huds.size() * rowH + 12);
        int x = (width - 330) / 2, y = height - 42 - h;
        Draw.shadow(g, x, y, w, h, 10, 8, 0x50000000);
        Draw.round(g, x, y, w, h, 10, Theme.light ? 0xF6FFFFFF : 0xF4121C40);
        g.enableScissor(x, y + 6, x + w, y + h - 6);
        for (int i = 0; i < huds.size(); i++) {
            HudModule m = huds.get(i);
            int ry = y + 6 + i * rowH;
            Text.draw(g, m.name, Text.UI, x + 10, ry + 5, m.on() ? Theme.TEXT : Theme.MUTED);
            g.pose().pushMatrix();
            g.pose().translate(x + w - 40, ry + 1);
            g.pose().scale(0.85f, 0.85f);
            g.pose().popMatrix();
            toggle(g, "ls:" + m.id, x + w - 38, ry + 1, m.on(), m::toggle);
        }
        g.disableScissor();
    }

    private void drag(HudModule m, double[] p) {
        int[] r = m.rect(width, height);
        if (p[2] == 0) {
            dragging = m;
            selected = m;
            offX = (int) p[0] - r[0];
            offY = (int) p[1] - r[1];
            return;
        }
        if (p[2] == 2) { dragging = null; guideX = guideY = null; Config.dirty(); return; }
        int nx = (int) p[0] - offX, ny = (int) p[1] - offY, w = r[2], h = r[3];
        guideX = guideY = null;
        int snap = 4, margin = 3;
        // screen edges and centre
        int[][] xs = {{margin, margin}, {width - margin - w, width - margin}, {(width - w) / 2, width / 2}};
        int[][] ys = {{margin, margin}, {height - margin - h, height - margin}, {(height - h) / 2, height / 2}};
        for (int[] c : xs) if (Math.abs(nx - c[0]) <= snap) { nx = c[0]; guideX = c[1]; }
        for (int[] c : ys) if (Math.abs(ny - c[0]) <= snap) { ny = c[0]; guideY = c[1]; }
        // other elements' edges
        for (HudModule o : Modules.huds()) {
            if (o == m || !o.on()) continue;
            int[] q = o.rect(width, height);
            if (guideX == null) {
                if (Math.abs(nx - q[0]) <= snap) { nx = q[0]; guideX = q[0]; }
                else if (Math.abs(nx + w - (q[0] + q[2])) <= snap) { nx = q[0] + q[2] - w; guideX = q[0] + q[2]; }
                else if (Math.abs(nx - (q[0] + q[2] + 2)) <= snap) { nx = q[0] + q[2] + 2; guideX = q[0] + q[2] + 1; }
            }
            if (guideY == null) {
                if (Math.abs(ny - (q[1] + q[3] + 2)) <= snap) { ny = q[1] + q[3] + 2; guideY = q[1] + q[3] + 1; }
                else if (Math.abs(ny + h + 2 - q[1]) <= snap) { ny = q[1] - h - 2; guideY = q[1] - 1; }
                else if (Math.abs(ny - q[1]) <= snap) { ny = q[1]; guideY = q[1]; }
            }
        }
        nx = Math.max(0, Math.min(width - w, nx));
        ny = Math.max(0, Math.min(height - h, ny));
        m.moveTo(nx, ny, width, height);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        for (HudModule m : Modules.huds()) {
            if (!m.on()) continue;
            int[] r = m.rect(width, height);
            if (x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]) {
                int cx = r[0] + r[2] / 2, cy = r[1] + r[3] / 2;
                m.scale.set(m.scale.get() + (sy > 0 ? 0.05 : -0.05));
                int[] n = m.rect(width, height);
                m.moveTo(cx - n[2] / 2, cy - n[3] / 2, width, height);
                selected = m;
                return true;
            }
        }
        return true;
    }

    @Override protected void clickedNothing(double x, double y) { selected = null; listOpen = false; }

    @Override public void removed() { Config.save(); }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}
}
