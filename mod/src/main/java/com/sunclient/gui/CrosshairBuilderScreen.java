package com.sunclient.gui;

import com.sunclient.SunClient;
import com.sunclient.module.mods.Crosshair;
import com.sunclient.module.mods.CrosshairArt;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

import java.io.IOException;

/**
 * Pixel-art crosshair builder: draw on an 8x8 to 64x64 grid (left click draws, right click erases),
 * mirror left/right and up/down, start from a preset, and see it at its real in-game size. The Colour tab
 * sets colour, opacity, outline and the target colour; the Library tab saves and recalls whole crosshairs.
 */
public class CrosshairBuilderScreen extends SunScreen {
    private final Crosshair crosshair;
    private CrosshairArt work;
    private boolean erase, mirrorX = true, mirrorY = true;
    private int painting = -1;            // -1 none, 0 erase, 1 draw
    private float gx, gy, gs;             // grid rect
    private int panel = Integer.getInteger("sun.autoshot.builderTab", 0);   // 0 Draw, 1 Colour, 2 Library

    public CrosshairBuilderScreen(GuiScreen parent, Crosshair crosshair) {
        super(parent);
        this.crosshair = crosshair;
        this.work = CrosshairArt.decode(crosshair.art.get());
    }

    /** True once the drawing was edited here (then closing switches the crosshair to Pixel art). */
    private boolean edited;

    private void commit() {
        edited = true;
        crosshair.art.set(work.encode());
        crosshair.style.set("Pixel art");
        if (!crosshair.isEnabled()) crosshair.setEnabled(true);
    }

    @Override
    protected void render(float pt) {
        float top = header("Crosshair Builder", work.size + " × " + work.size);
        float pad = pad();
        float panelW = Math.min(170, width * 0.36f);
        gs = Math.min(height - top - pad, width - panelW - pad * 3);
        gx = pad;
        gy = top;

        // grid
        Theme.card(gx - 4, gy - 4, gs + 8, gs + 8, 8, Theme.SURFACE);
        int n = work.size;
        float cell = gs / n;
        RenderUtil.rect(gx, gy, gs, gs, 0xFF1C2833);
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++)
                if (n <= 32 && ((x + y) & 1) == 0) RenderUtil.rect(gx + x * cell, gy + y * cell, cell, cell, 0xFF22303D);
        int col = crosshair.color.argb() | 0xFF000000;
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++)
                if (work.get(x, y)) RenderUtil.rect(gx + x * cell, gy + y * cell, cell, cell, col);
        // grid: a line between every cell, stronger every 4 cells
        for (int i = 1; i < n; i++) {
            boolean major = i % 4 == 0;
            if (n >= 64 && !major && i % 2 == 1) continue;          // 64x64: every other line, so it stays readable
            int lc = major ? 0x40FFFFFF : 0x1CFFFFFF;
            float t = major ? 0.6f : 0.35f;
            RenderUtil.rect(gx + i * cell - t / 2f, gy, t, gs, lc);
            RenderUtil.rect(gx, gy + i * cell - t / 2f, gs, t, lc);
        }
        int guide = Theme.alpha(Theme.ACCENT, 0x70);
        if (mirrorX) RenderUtil.rect(gx + gs / 2f - 0.25f, gy, 0.5f, gs, guide);
        if (mirrorY) RenderUtil.rect(gx, gy + gs / 2f - 0.25f, gs, 0.5f, guide);
        // hovered cell
        int[] hc = cellAt(mx, my);
        if (hc != null) RenderUtil.outline(gx + hc[0] * cell, gy + hc[1] * cell, cell, cell, Math.max(0.5f, cell / 10f), Theme.ACCENT);

        // side panel: Draw / Colour / Library tabs
        float px = gx + gs + pad, pw = width - px - pad, y = top;
        String[] tabs = {"Draw", "Colour", "Library"};
        float tx = px;
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            float w = (pw - 6) / 3f;
            chip("tab" + i, tabs[i], tx, y, w, panel == i, new Runnable() { public void run() { panel = idx; } });
            tx += w + 3;
        }
        y += 24;
        float cx;
        if (panel == 0) {
            y = label("Grid size", px, y);
            cx = px;
            for (final int size : Crosshair.GRIDS) {
                float w = Text.width(size + "×", 7.5f, Text.SEMIBOLD) + 14;
                boolean sel = size == work.size;
                chip("g" + size, size + "×", cx, y, w, sel, new Runnable() { public void run() { work = work.resized(size); commit(); } });
                cx += w + 3;
            }
            y += 22;

            y = label("Tool", px, y);
            chip("draw", "Draw", px, y, 40, !erase, new Runnable() { public void run() { erase = false; } });
            chip("erase", "Erase", px + 43, y, 40, erase, new Runnable() { public void run() { erase = true; } });
            chip("clear", "Clear", px + 86, y, 40, false, new Runnable() { public void run() { work.clear(); commit(); } });
            y += 22;
            y = label("Mirror", px, y);
            chip("mx", "Left ↔ right", px, y, 62, mirrorX, new Runnable() { public void run() { mirrorX = !mirrorX; } });
            chip("my", "Up ↕ down", px + 65, y, 56, mirrorY, new Runnable() { public void run() { mirrorY = !mirrorY; } });
            y += 22;

            y = label("Presets", px, y);
            cx = px;
            for (final String name : CrosshairArt.PRESETS) {
                float w = Text.width(name, 7, Text.SEMIBOLD) + 12;
                if (cx + w > px + pw) { cx = px; y += 19; }
                chip("p" + name, name, cx, y, w, false, new Runnable() { public void run() { work = CrosshairArt.preset(name, work.size); commit(); } });
                cx += w + 3;
            }
            y += 24;
        } else if (panel == 1) {
            y = label("Colour", px, y);
            y = swatches("c", crosshair.color, px, y, pw) + 4;
            y = label("Opacity", px, y);
            cx = px;
            for (final int o : new int[]{25, 50, 75, 100}) {
                float w = (pw - 9) / 4f;
                chip("o" + o, o + "%", cx, y, w, crosshair.opacity.getInt() == o, new Runnable() { public void run() { crosshair.opacity.set((double) o); } });
                cx += w + 3;
            }
            y += 20;
            chip("outline", "Black outline", px, y, (pw - 3) / 2f, crosshair.outline.on(), new Runnable() { public void run() { crosshair.outline.toggle(); } });
            chip("invert", "Invert", px + (pw - 3) / 2f + 3, y, (pw - 3) / 2f, crosshair.invert.on(), new Runnable() { public void run() { crosshair.invert.toggle(); } });
            y += 24;
            y = label("On a target in range", px, y);
            final com.sunclient.module.mods.FocalPoint fp = com.sunclient.module.mods.FocalPoint.INSTANCE;
            chip("tc", fp.isEnabled() ? "Focal Point: on" : "Focal Point: off", px, y, pw, fp.isEnabled(),
                    new Runnable() { public void run() { fp.toggle(); } });
            y += 20;
            if (fp.isEnabled()) {
                y = swatches("t", fp.color, px, y, pw) + 2;
                chip("tp", "Players", px, y, (pw - 3) / 2f, fp.targets.is("Players"), new Runnable() { public void run() { fp.targets.set("Players"); } });
                chip("tm", "Players + mobs", px + (pw - 3) / 2f + 3, y, (pw - 3) / 2f, fp.targets.is("Players + mobs"),
                        new Runnable() { public void run() { fp.targets.set("Players + mobs"); } });
                y += 20;
                Text.draw("Size, opacity and shape: Solar Mods > Focal Point", px, y, 6.5f, Text.REGULAR, Theme.INK_SOFT);
                y += 14;
            }
        } else {
            button("save", "Save current to library", px, y, pw, 16, true, new Runnable() { public void run() { if (edited) commit(); crosshair.saveToLibrary(null); } });
            y += 22;
            java.util.List<java.util.Map<String, Object>> lib = crosshair.libraryEntries();
            if (lib.isEmpty()) {
                Text.draw("Nothing saved yet.", px, y, 7, Text.REGULAR, Theme.INK_SOFT);
                y += 14;
            } else {
                Text.draw("Click to use · right-click to delete", px, y, 6.5f, Text.REGULAR, Theme.INK_SOFT);
                y += 12;
                float tile = 34, gap = 4;
                int cols = Math.max(1, (int) ((pw + gap) / (tile + gap)));
                int sf = new ScaledResolution(mc).getScaleFactor();
                for (int i = 0; i < lib.size(); i++) {
                    final int idx = i;
                    float tx2 = px + (i % cols) * (tile + gap), ty = y + (i / cols) * (tile + gap);
                    boolean over = hit(tx2, ty, tile, tile,
                            new Runnable() { public void run() { crosshair.useFromLibrary(idx); work = CrosshairArt.decode(crosshair.art.get()); edited = false; } },
                            new Runnable() { public void run() { crosshair.deleteFromLibrary(idx); } });
                    RenderUtil.roundedRect(tx2, ty, tile, tile, 6, over ? Theme.ACCENT : Theme.LINE);
                    RenderUtil.roundedRect(tx2 + 1, ty + 1, tile - 2, tile - 2, 5, 0xFF2B2E3A);
                    GlStateManager.pushMatrix();
                    GlStateManager.scale(1f / sf, 1f / sf, 1f);
                    clip(tx2 + 1, ty + 1, tile - 2, tile - 2);
                    crosshair.drawEntryAt(lib.get(i), (tx2 + tile / 2f) * sf, (ty + tile / 2f) * sf, 1);
                    unclip();
                    GlStateManager.popMatrix();
                }
                y += ((lib.size() + cols - 1) / cols) * (tile + gap) + 6;
            }
        }

        // live preview at real size, over light and dark halves
        y = label("In game", px, y);
        float ph = Math.max(30, Math.min(90, height - y - pad - 18 - 14));
        Theme.card(px, y, pw, ph, 8, Theme.SURFACE);
        RenderUtil.gradient(px + 3, y + 3, pw / 2f - 3, ph - 6, 0xFF87B6E8, 0xFF5E8C4A);
        RenderUtil.gradient(px + pw / 2f, y + 3, pw / 2f - 3, ph - 6, 0xFF2B2E3A, 0xFF3D2B22);
        float sf = new ScaledResolution(mc).getScaleFactor() / (com.sunclient.util.Retina.halfWorld() ? 2f : 1f);
        GlStateManager.pushMatrix();
        GlStateManager.scale(1f / sf, 1f / sf, 1f);
        clip(px + 3, y + 3, pw - 6, ph - 6);
        boolean was = crosshair.style.is("Pixel art") || panel != 0;   // Colour / Library tabs show the real style
        String keep = crosshair.style.get();
        if (panel == 0) crosshair.style.set("Pixel art");
        crosshair.drawAt((px + pw / 4f) * sf, (y + ph / 2f) * sf, 1);
        crosshair.drawAt((px + pw * 3 / 4f) * sf, (y + ph / 2f) * sf, 1);
        if (!was) crosshair.style.set(keep);
        unclip();
        GlStateManager.popMatrix();
        y += ph + 8;

        button("done", panel == 0 ? "Use this crosshair" : "Done", px, y, pw, 18, true, new Runnable() {
            public void run() { if (panel == 0) commit(); back(); } });
    }

    /** The palette as round swatches; returns the y below them. */
    private float swatches(String key, final com.sunclient.module.setting.ColorSetting c, float x, float y, float w) {
        float sx = x;
        for (final int col : com.sunclient.module.setting.ColorSetting.PALETTE) {
            if (sx + 14 > x + w) { sx = x; y += 17; }
            boolean sel = (col & 0xFFFFFF) == (c.argb() & 0xFFFFFF);
            boolean over = hit(sx, y, 14, 14, new Runnable() { public void run() { c.set((col & 0xFFFFFF) | 0xFF000000); } });
            if (sel || over) RenderUtil.circle(sx + 7, y + 7, 7, sel ? Theme.ACCENT : Theme.LINE);
            RenderUtil.circle(sx + 7, y + 7, 5.2f, Theme.SURFACE);
            RenderUtil.circle(sx + 7, y + 7, 4.6f, col | 0xFF000000);
            sx += 17;
        }
        return y + 17;
    }

    private float label(String s, float x, float y) {
        Text.draw(s.toUpperCase(), x, y, 6.5f, Text.BOLD, Theme.ACCENT);
        return y + Text.height(6.5f) + 3;
    }

    private void chip(String key, String text, float x, float y, float w, boolean sel, Runnable r) {
        boolean over = hit(x, y, w, 16, r);
        float f = fade(key, over);
        RenderUtil.roundedRect(x, y, w, 16, 8, sel ? Theme.ACCENT : RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));
        Text.centered(text, x + w / 2f, y + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
    }

    private int[] cellAt(int mouseX, int mouseY) {
        if (!RenderUtil.inside(mouseX, mouseY, gx, gy, gs, gs)) return null;
        int n = work.size;
        return new int[]{Math.min(n - 1, (int) ((mouseX - gx) / gs * n)), Math.min(n - 1, (int) ((mouseY - gy) / gs * n))};
    }

    private void paint(int mouseX, int mouseY) {
        int[] c = cellAt(mouseX, mouseY);
        if (c == null || painting < 0) return;
        boolean on = painting == 1;
        int n = work.size;
        work.set(c[0], c[1], on);
        if (mirrorX) work.set(n - 1 - c[0], c[1], on);
        if (mirrorY) work.set(c[0], n - 1 - c[1], on);
        if (mirrorX && mirrorY) work.set(n - 1 - c[0], n - 1 - c[1], on);
    }

    @Override
    protected void onEmptyClick(int mouseX, int mouseY, int button) {
        if (cellAt(mouseX, mouseY) == null) return;
        painting = button == 1 || erase ? 0 : 1;
        paint(mouseX, mouseY);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) { paint(mouseX, mouseY); }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (painting >= 0) commit();
        painting = -1;
    }

    @Override
    protected void keyTyped(char c, int key) {
        try { super.keyTyped(c, key); } catch (Exception e) { throw com.sunclient.util.Sneaky.rethrow(e); }
    }

    @Override
    public void onGuiClosed() {
        if (edited) commit();
        SunClient.config.save(SunClient.modules);
    }
}
