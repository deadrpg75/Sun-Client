package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.HudModule;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

/**
 * Lunar-style HUD editor. Drag an element to move it (snaps to edges, the centre and other elements;
 * hold Ctrl or turn Snapping off for free placement), drag any corner handle to resize, and click its
 * ≡ button for its settings. The toolbar turns elements on and off.
 */
public class HudEditorScreen extends VortexScreen {
    private static final int SNAP = 5;
    private static boolean snapping = true;

    private HudModule selected, dragging, resizing, popup;
    private boolean elementsOpen;
    private int dragOffX, dragOffY;
    private float resizeStartScale, resizeStartW, resizeStartH;
    private int resizeCorner, anchorX, anchorY;
    private Integer guideX, guideY;
    private final ModuleSettings settings = new ModuleSettings();

    public HudEditorScreen(GuiScreen parent) { super(parent); }

    /** Opens with {@code m} selected and its settings showing (used by the screenshot test). */
    public HudEditorScreen(GuiScreen parent, HudModule m) {
        super(parent);
        selected = popup = m;
    }

    @Override
    protected void drawBackdrop() {
        if (mc.theWorld == null) {
            Theme.backdrop(width, height);
            int grid = Theme.LIGHT ? 0x0F000000 : 0x0AFFFFFF;
            for (int gx = 0; gx < width; gx += 20) RenderUtil.rect(gx, 0, 0.5f, height, grid);
            for (int gy = 0; gy < height; gy += 20) RenderUtil.rect(0, gy, width, 0.5f, grid);
        } else {
            RenderUtil.rect(0, 0, width, height, 0x38000000);
        }
    }

    @Override
    protected void render(float pt) {
        ScaledResolution sr = new ScaledResolution(mc);
        int centre = Theme.alpha(Theme.ACCENT, 0x30);
        RenderUtil.rect(width / 2f - 0.25f, 0, 0.5f, height, centre);
        RenderUtil.rect(0, height / 2f - 0.25f, width, 0.5f, centre);

        // elements (registered first, so the handles and toolbar on top take clicks first)
        for (final HudModule m : VortexClient.modules.hud()) {
            if (!m.isEnabled() || m.getWidth(true) <= 0) continue;
            final int x = m.screenX(sr, true), y = m.screenY(sr, true), w = m.scaledWidth(true), h = m.scaledHeight(true);
            boolean over = hit(x - 2, y - 2, w + 4, h + 4, new Runnable() {
                public void run() {
                    selected = m;
                    dragging = m;
                    dragOffX = mx - x;
                    dragOffY = my - y;
                    if (popup != null && popup != m) popup = null;
                    elementsOpen = false;
                } }, new Runnable() { public void run() { selected = m; popup = m; } });
            boolean sel = m == selected;
            float f = fade("hud" + m.getId(), over || sel);
            RenderUtil.roundedRect(x - 2, y - 2, w + 4, h + 4, 2, Theme.alpha(Theme.ACCENT, (int) (0x10 + f * 0x20)));
            RenderUtil.outline(x - 2, y - 2, w + 4, h + 4, sel ? 1 : 0.5f, sel ? Theme.ACCENT : Theme.alpha(Theme.ACCENT, (int) (0x50 + f * 0x80)));
            m.draw(sr, true);
            GlStateManager.color(1f, 1f, 1f, 1f);
        }

        if (dragging != null && snapping && !isCtrlKeyDown()) {
            if (guideX != null) RenderUtil.rect(guideX - 0.5f, 0, 1, height, Theme.ACCENT);
            if (guideY != null) RenderUtil.rect(0, guideY - 0.5f, width, 1, Theme.ACCENT);
        }

        if (selected != null && selected.isEnabled()) selectionControls(sr, selected);
        if (dragging == null && resizing == null && popup == null && !elementsOpen) sun();
        toolbar();
        if (elementsOpen) elementsPanel();
        if (popup != null) settingsPopup(sr, popup);
    }

    /**
     * The sun in the middle opens Solar Mods (a panel over this editor). It keeps one physical size whatever the GUI
     * scale (like the panel), glows, and its rays turn slowly; hovering lifts it.
     */
    private void sun() {
        float k = VortexScreen.PANEL_POINTS / RenderUtil.pointsPerUnit();
        float cx = width / 2f, cy = height / 2f, r = 17 * k;
        boolean over = hit(cx - r * 1.7f, cy - r * 1.7f, r * 3.4f, r * 3.4f + 14 * k, new Runnable() {
            public void run() { mc.displayGuiScreen(new ModMenuScreen(HudEditorScreen.this)); } });
        float f = fade("sun", over);
        float t = (System.currentTimeMillis() % 120000L) / 1000f;
        float rr = r * (1 + 0.08f * f);
        for (int i = 4; i >= 1; i--) RenderUtil.circle(cx, cy, rr * (1 + i * 0.32f), Theme.alpha(Theme.SUN_A, (int) ((0x12 + 0x0C * f) * (5 - i) / 2f)));
        int n = 12;
        for (int i = 0; i < n; i++) {
            double a = t * 0.35 + i * Math.PI * 2 / n;
            float len = rr * (1.48f + 0.10f * (float) Math.sin(t * 2.2 + i * 1.7) + 0.12f * f);
            double w = Math.PI / n * 0.42;
            float bx1 = cx + (float) Math.cos(a - w) * rr * 1.1f, by1 = cy + (float) Math.sin(a - w) * rr * 1.1f;
            float bx2 = cx + (float) Math.cos(a + w) * rr * 1.1f, by2 = cy + (float) Math.sin(a + w) * rr * 1.1f;
            float tx = cx + (float) Math.cos(a) * len, ty = cy + (float) Math.sin(a) * len;
            RenderUtil.triangle(bx1, by1, tx, ty, bx2, by2, i % 2 == 0 ? Theme.SUN_A : Theme.SUN_B);
        }
        RenderUtil.circle(cx, cy, rr, Theme.SUN_B);
        RenderUtil.circle(cx, cy - rr * 0.06f, rr * 0.84f, Theme.SUN_A);
        RenderUtil.circle(cx - rr * 0.3f, cy - rr * 0.34f, rr * 0.26f, 0x55FFFFFF);
        float ts = 8.5f * k;
        String label = "Solar Mods";
        float lw = Text.width(label, ts, Text.SEMIBOLD) + 16 * k, ly = cy + rr * 1.75f;
        RenderUtil.roundedRect(cx - lw / 2f, ly, lw, ts * 1.21f + 8 * k, (ts * 1.21f + 8 * k) / 2f, Theme.alpha(Theme.SURFACE_HI, 0xE8));
        Text.centered(label, cx, ly + 4 * k, ts, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));
        if (f < 0.99f && mc.theWorld != null)
            Text.centered("Drag your HUD to move it", cx, ly + ts * 1.21f + 14 * k, 6.5f * k, Text.MEDIUM,
                    Theme.alpha(Theme.LIGHT ? Theme.INK_SOFT : 0xFFFFFFFF, (int) (0xC0 * (1 - f))));
    }

    /** Name tag, ≡ settings button and the resize handle around the selected element. */
    private void selectionControls(ScaledResolution sr, final HudModule m) {
        final int x = m.screenX(sr, true), y = m.screenY(sr, true), w = m.scaledWidth(true), h = m.scaledHeight(true);
        String label = m.getName() + "  ·  " + Math.round(m.getScale() * 100) + "%";
        float lw = Text.width(label, 6.5f, Text.SEMIBOLD) + 10;
        float ly = y - 15 < 2 ? y + h + 4 : y - 15;
        RenderUtil.roundedRect(x - 2, ly, lw, 11, 5.5f, Theme.ACCENT);
        Text.draw(label, x + 3, ly + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, 0xFFFFFFFF);

        // ≡ settings
        float bx = x + w - 10, by = ly;
        if (bx < x - 2 + lw + 3) bx = x - 2 + lw + 3;
        bx = Math.min(bx, width - 15);
        boolean mo = hit(bx, by, 13, 11, new Runnable() { public void run() { popup = popup == m ? null : m; elementsOpen = false; } });
        Theme.card(bx, by, 13, 11, 5.5f, mo || popup == m ? Theme.ACCENT : Theme.SURFACE_HI);
        Icons.menu(bx + 6.5f, by + 5.5f, mo || popup == m ? 0xFFFFFFFF : Theme.INK);

        // a resize handle on every corner; dragging one keeps the opposite corner in place
        for (int corner = 0; corner < 4; corner++) {
            final int c = corner;
            boolean right = (c & 1) == 1, bottom = (c & 2) == 2;
            float hx = (right ? x + w + 2 : x - 2) - 4, hy = (bottom ? y + h + 2 : y - 2) - 4;
            hx = Math.max(0, Math.min(width - 8, hx));        // keep handles on screen at the edges
            hy = Math.max(0, Math.min(height - 8, hy));
            boolean active = resizing == m && resizeCorner == c;
            boolean ro = hit(hx - 2, hy - 2, 12, 12, new Runnable() {
                public void run() {
                    resizing = m;
                    resizeCorner = c;
                    resizeStartScale = m.getScale();
                    resizeStartW = Math.max(1, m.scaledWidth(true));
                    resizeStartH = Math.max(1, m.scaledHeight(true));
                    anchorX = (c & 1) == 1 ? x : x + w;            // the opposite corner stays put
                    anchorY = (c & 2) == 2 ? y : y + h;
                } });
            RenderUtil.roundedRect(hx, hy, 8, 8, 2.5f, ro || active ? Theme.ACCENT : Theme.SURFACE_HI);
            RenderUtil.outline(hx, hy, 8, 8, 0.5f, Theme.ACCENT);
            if (ro || active) Icons.resize(hx + 4, hy + 4, 0xFFFFFFFF);
        }
    }

    private void toolbar() {
        String[] labels = {"Elements", snapping ? "Snapping on" : "Snapping off", "Reset all", "Solar Mods", "Done"};
        float[] ws = new float[labels.length];
        float total = 0;
        for (int i = 0; i < labels.length; i++) { ws[i] = Text.width(labels[i], 7.5f, Text.SEMIBOLD) + 20; total += ws[i] + 4; }
        total += 8 - 4;
        float x = (width - total) / 2f, y = height - 54;   // above the hotbar row, where the armour HUD sits
        hit(x, y, total, 22, null);
        Theme.card(x, y, total, 22, 11, Theme.alpha(Theme.SURFACE_HI, 0xF0));
        float bx = x + 4;
        Runnable[] actions = {
                new Runnable() { public void run() { elementsOpen = !elementsOpen; popup = null; } },
                new Runnable() { public void run() { snapping = !snapping; } },
                new Runnable() { public void run() { for (HudModule m : VortexClient.modules.hud()) m.resetPosition(); } },
                new Runnable() { public void run() { mc.displayGuiScreen(parent instanceof ModMenuScreen ? parent : new ModMenuScreen(HudEditorScreen.this)); } },
                new Runnable() { public void run() { back(); } },
        };
        for (int i = 0; i < labels.length; i++) {
            boolean primary = i == labels.length - 1;
            button("tb" + i, labels[i], bx, y + 3, ws[i], 16, primary, actions[i]);
            bx += ws[i] + 4;
        }
    }

    /** Every HUD element with an on/off switch. */
    private void elementsPanel() {
        float w = 150, rowH = 18;
        float h = 26 + VortexClient.modules.hud().size() * rowH + 6;
        float x = (width - w) / 2f, y = height - 34 - h;
        hit(x, y, w, h, null);
        Theme.card(x, y, w, h, 9, Theme.SURFACE_HI);
        Text.draw("HUD elements", x + 12, y + 9, 8.5f, Text.BOLD, Theme.INK_STRONG);
        float ry = y + 26;
        for (final HudModule m : VortexClient.modules.hud()) {
            boolean over = hit(x + 4, ry, w - 8, rowH, new Runnable() { public void run() { m.toggle(); if (!m.isEnabled() && selected == m) selected = null; } });
            if (over) RenderUtil.roundedRect(x + 4, ry, w - 8, rowH, 5, Theme.SURFACE_LO);
            Text.draw(m.getName(), x + 12, ry + (rowH - Text.height(7.5f)) / 2f, 7.5f, Text.MEDIUM, Theme.INK);
            Theme.toggle(x + w - 30, ry + 4, m.isEnabled(), fade("el" + m.getId(), m.isEnabled()));
            ry += rowH;
        }
    }

    /** Settings for one element, next to it. */
    private void settingsPopup(ScaledResolution sr, final HudModule m) {
        float w = Math.min(210, width - 20);
        float h = Math.min(height - 44, 40 + ModuleSettings.height(m) + 32);
        int ex = m.screenX(sr, true), ey = m.screenY(sr, true), ew = m.scaledWidth(true);
        float x = ex + ew + 10 + w < width - 6 ? ex + ew + 10 : ex - w - 10;
        x = Math.max(6, Math.min(width - w - 6, x));
        float y = Math.max(6, Math.min(height - 40 - h, ey - 10));
        hit(x, y, w, h, null);
        Theme.card(x, y, w, h, 9, Theme.SURFACE_HI);
        Text.draw(m.getName(), x + 12, y + 10, 10, Text.BOLD, Theme.INK_STRONG);
        boolean co = hit(x + w - 20, y + 7, 14, 14, new Runnable() { public void run() { popup = null; } });
        Icons.close(x + w - 13, y + 14, co ? Theme.ACCENT : Theme.INK_SOFT);
        clip(x, y + 28, w, h - 30);
        settings.draw(this, m, x + 12, y + 30 - scroll, w - 24);
        unclip();
        scrollMax = Math.max(0, ModuleSettings.height(m) + 32 - (h - 32));
    }

    @Override
    protected void onEmptyClick(int mouseX, int mouseY, int button) {
        selected = null;
        popup = null;
        elementsOpen = false;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (resizing != null) {
            float ratio = Math.max(Math.abs(mouseX - anchorX) / resizeStartW, Math.abs(mouseY - anchorY) / resizeStartH);
            resizing.scale.set((double) Math.round(resizeStartScale * ratio * 20) / 20.0);
            // place the element so the opposite (anchor) corner doesn't move
            int nw = resizing.scaledWidth(true), nh = resizing.scaledHeight(true);
            int nx = (resizeCorner & 1) == 1 ? anchorX : anchorX - nw;
            int ny = (resizeCorner & 2) == 2 ? anchorY : anchorY - nh;
            resizing.x = clamp(nx, 0, Math.max(0, width - nw)) / (float) width;
            resizing.y = clamp(ny, 0, Math.max(0, height - nh)) / (float) height;
            resizing.moved();
            return;
        }
        if (dragging == null) return;
        int w = dragging.scaledWidth(true), h = dragging.scaledHeight(true);
        int nx = clamp(mouseX - dragOffX, 0, Math.max(0, width - w));
        int ny = clamp(mouseY - dragOffY, 0, Math.max(0, height - h));
        guideX = null;
        guideY = null;
        if (snapping && !isCtrlKeyDown()) {
            ScaledResolution sr = new ScaledResolution(mc);
            int bestDx = SNAP + 1, bestDy = SNAP + 1, snapX = nx, snapY = ny;
            for (int line : new int[]{0, width, width / 2}) {
                int[] r = snap1(nx, w, line, bestDx);
                if (r != null) { bestDx = r[0]; snapX = r[1]; guideX = line; }
            }
            for (int line : new int[]{0, height, height / 2}) {
                int[] r = snap1(ny, h, line, bestDy);
                if (r != null) { bestDy = r[0]; snapY = r[1]; guideY = line; }
            }
            for (HudModule o : VortexClient.modules.hud()) {
                if (o == dragging || !o.isEnabled() || o.getWidth(true) <= 0) continue;
                int ox = o.screenX(sr, true), oy = o.screenY(sr, true), ow = o.scaledWidth(true), oh = o.scaledHeight(true);
                for (int line : new int[]{ox, ox + ow, ox + ow / 2}) {
                    int[] r = snap1(nx, w, line, bestDx);
                    if (r != null) { bestDx = r[0]; snapX = r[1]; guideX = line; }
                }
                for (int line : new int[]{oy, oy + oh, oy + oh / 2}) {
                    int[] r = snap1(ny, h, line, bestDy);
                    if (r != null) { bestDy = r[0]; snapY = r[1]; guideY = line; }
                }
            }
            nx = clamp(snapX, 0, Math.max(0, width - w));
            ny = clamp(snapY, 0, Math.max(0, height - h));
        }
        dragging.x = nx / (float) width;
        dragging.y = ny / (float) height;
        dragging.moved();
    }

    /** Aligns the element's start, centre or end to {@code line}. Returns {distance, newPos} if closer than {@code best}. */
    private static int[] snap1(int pos, int size, int line, int best) {
        int[] result = null;
        int[] candidates = {line, line - size / 2, line - size};
        int[] anchors = {pos, pos + size / 2, pos + size};
        for (int i = 0; i < 3; i++) {
            int d = Math.abs(anchors[i] - line);
            if (d < best && d <= SNAP) {
                best = d;
                result = new int[]{d, candidates[i]};
            }
        }
        return result;
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        dragging = null;
        resizing = null;
        guideX = guideY = null;
    }

    @Override
    protected void onScroll(int dir) {
        if (popup != null) { super.onScroll(dir); return; }
        if (selected != null) selected.scale.set(selected.scale.get() + (dir < 0 ? 0.05 : -0.05));
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) {
            if (popup != null || elementsOpen) { popup = null; elementsOpen = false; }
            else back();
            return;
        }
        if (selected != null && (key == Keyboard.KEY_DELETE || key == Keyboard.KEY_BACK)) { selected.setEnabled(false); selected = null; popup = null; }
        if (selected != null && key == Keyboard.KEY_R) selected.resetPosition();
        if (key == VortexClient.OPEN_MENU.getKeyCode()) mc.displayGuiScreen(null);
    }

    @Override
    public void onGuiClosed() { VortexClient.config.save(VortexClient.modules); }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private static int clamp(int v, int min, int max) { return v < min ? min : (v > max ? max : v); }
}
