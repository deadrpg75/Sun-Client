package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Vortex Mods (also Right Shift): category tabs, search, a card per module with an on/off switch and a
 * ≡ button for its settings, and the HUD editor.
 */
public class ModMenuScreen extends VortexScreen {
    private static final String[] TABS = {"All", "HUD", "Mods", "Performance"};
    private int tab;
    private String query = "";
    private Module open;
    private final ModuleSettings settings = new ModuleSettings();

    public ModMenuScreen(GuiScreen parent) { super(parent); }

    public ModMenuScreen(GuiScreen parent, Module open) {
        super(parent);
        this.open = open;
    }

    private List<Module> visible() {
        List<Module> out = new ArrayList<Module>();
        String q = query.toLowerCase();
        for (Module m : VortexClient.modules.all()) {
            if (tab == 1 && m.getCategory() != Category.HUD) continue;
            if (tab == 2 && m.getCategory() != Category.MODS) continue;
            if (tab == 3 && m.getCategory() != Category.PERFORMANCE) continue;
            if (!q.isEmpty() && !m.getName().toLowerCase().contains(q) && !m.getDescription().toLowerCase().contains(q)) continue;
            out.add(m);
        }
        return out;
    }

    @Override
    protected void render(float pt) {
        int on = 0;
        for (Module m : VortexClient.modules.all()) if (m.isEnabled()) on++;
        float top = header("Vortex Mods", on + " of " + VortexClient.modules.all().size() + " on");
        float pad = pad();

        // HUD editor, top right
        float ew = Text.width("Edit HUD", 7.5f, Text.SEMIBOLD) + 30;
        button("hud", "Edit HUD", width - pad - ew, pad, ew, 16, true, new Runnable() {
            public void run() { mc.displayGuiScreen(new HudEditorScreen(ModMenuScreen.this)); } });

        if (open != null) { renderSettings(top, pad); return; }

        // tabs + search
        float x = pad, y = top;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            float w = Text.width(TABS[i], 7.5f, Text.SEMIBOLD) + 18;
            boolean sel = tab == i;
            boolean over = hit(x, y, w, 16, new Runnable() { public void run() { tab = idx; scrollTarget = 0; } });
            float f = fade("tab" + i, over);
            RenderUtil.roundedRect(x, y, w, 16, 8, sel ? Theme.ACCENT : RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, 0xA0), Theme.SURFACE_HI, f));
            Text.centered(TABS[i], x + w / 2f, y + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
            x += w + 4;
        }
        float sw = Math.min(150, width - x - pad - 8), sx = width - pad - sw;
        if (sw > 60) {
            Theme.card(sx, y, sw, 16, 8, Theme.SURFACE);
            Icons.search(sx + 10, y + 8, Theme.INK_SOFT);
            if (query.isEmpty()) Text.draw("Search", sx + 22, y + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.REGULAR, Theme.INK_FAINT);
            float qw = Text.draw(query, sx + 19, y + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.MEDIUM, Theme.INK);
            if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(sx + 20 + qw, y + 3.5f, 0.8f, 9, Theme.ACCENT);
        }

        // grid
        float gy = y + 24, gh = height - gy - 6;
        float gap = 8, gw = width - pad * 2;
        int cols = Math.max(1, Math.min(4, (int) ((gw + gap) / (150 + gap))));
        float cw = (gw - gap * (cols - 1)) / cols, ch = 66;
        List<Module> mods = visible();
        clip(0, gy - 2, width, gh + 2);
        for (int i = 0; i < mods.size(); i++) {
            float cx = pad + (i % cols) * (cw + gap);
            float cy = gy + (i / cols) * (ch + gap) - scroll;
            card(mods.get(i), cx, cy, cw, ch);
        }
        unclip();
        int rows = (mods.size() + cols - 1) / cols;
        scrollMax = Math.max(0, rows * (ch + gap) - gh);
        if (mods.isEmpty()) Text.centered("No mods match \"" + query + "\"", width / 2f, gy + 30, 8, Text.MEDIUM, Theme.INK_SOFT);
    }

    private void card(final Module m, float x, float y, float w, float h) {
        boolean over = hit(x, y, w, h, new Runnable() { public void run() { m.toggle(); save(); } },
                new Runnable() { public void run() { openSettings(m); } });
        float f = fade("card" + m.getId(), over);
        Theme.card(x, y, w, h, 8, RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));

        int dot = m.getCategory() == Category.HUD ? Theme.ACCENT : m.getCategory() == Category.MODS ? 0xFF5E8FB3 : Theme.OK;
        RenderUtil.circle(x + 13, y + 13, 2.4f, dot);
        Text.draw(Text.trim(m.getName(), w - 50, 9, Text.BOLD), x + 20, y + 7, 9, Text.BOLD, Theme.INK_STRONG);

        float ty = y + 22;
        int lines = 0;
        for (String line : Text.wrap(m.getDescription(), w - 22, 7, Text.REGULAR)) {
            if (++lines > 2) break;
            Text.draw(line, x + 11, ty, 7, Text.REGULAR, Theme.INK_SOFT);
            ty += Text.height(7) + 1;
        }

        // settings (≡) and the switch
        if (!m.getSettings().isEmpty()) {
            boolean so = hit(x + w - 26, y + 5, 18, 16, new Runnable() { public void run() { openSettings(m); } });
            if (so) RenderUtil.roundedRect(x + w - 26, y + 5, 18, 16, 5, Theme.SURFACE_LO);
            Icons.menu(x + w - 17, y + 13, so ? Theme.ACCENT : Theme.INK_SOFT);
        }
        boolean on = m.isEnabled();
        Text.draw(on ? "On" : "Off", x + 11, y + h - 15, 7.5f, Text.SEMIBOLD, on ? Theme.ACCENT : Theme.INK_FAINT);
        Theme.toggle(x + w - 29, y + h - 16, on, fade("on" + m.getId(), on));
        if (m instanceof com.vortexclient.module.mods.Crosshair) {
            float ps = h - 30;
            crosshairPreview((com.vortexclient.module.mods.Crosshair) m, x + w - 32 - ps, y + 22, ps, ps - 8);
        }
    }

    /** The crosshair at its real in-game size over a sky/grass backdrop and a dark one. */
    private void crosshairPreview(com.vortexclient.module.mods.Crosshair c, float x, float y, float w, float h) {
        RenderUtil.roundedRect(x - 1, y - 1, w + 2, h + 2, 6, Theme.LINE);
        pushClip(x, y, w, h);
        RenderUtil.gradient(x, y, w / 2f, h * 0.62f, 0xFF7FB0E8, 0xFFB8D4F0);
        RenderUtil.gradient(x, y + h * 0.62f, w / 2f, h * 0.38f, 0xFF6E9A4E, 0xFF4F7536);
        RenderUtil.gradient(x + w / 2f, y, w / 2f, h, 0xFF262A33, 0xFF14161B);
        int sf = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.scale(1f / sf, 1f / sf, 1f);
        c.drawAt((x + w / 4f) * sf, (y + h / 2f) * sf, 1);
        c.drawAt((x + w * 3 / 4f) * sf, (y + h / 2f) * sf, 1);
        net.minecraft.client.renderer.GlStateManager.popMatrix();
        popClip();
    }

    private void openSettings(Module m) {
        open = m;
        scrollTarget = scroll = 0;
    }

    private void renderSettings(float top, float pad) {
        final Module m = open;
        float w = Math.min(380, width - pad * 2), x = (width - w) / 2f, y = top;
        boolean bo = hit(x, y, 70, 16, new Runnable() { public void run() { open = null; scrollTarget = scroll = 0; save(); } });
        Icons.arrowLeft(x + 5, y + 8, bo ? Theme.ACCENT : Theme.INK_SOFT);
        Text.draw("All mods", x + 12, y + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, bo ? Theme.ACCENT : Theme.INK_SOFT);
        y += 22;

        float viewTop = y, viewH = height - y - 6;
        boolean xhair = m instanceof com.vortexclient.module.mods.Crosshair;
        float previewH = xhair ? 70 : 0;
        float contentH = 56 + previewH + ModuleSettings.height(m) + 40;
        clip(0, viewTop, width, viewH);
        float cy = y - scroll;
        Theme.card(x, cy, w, contentH, 10, Theme.SURFACE);
        Text.draw(m.getName(), x + 16, cy + 12, 13, Text.BOLD, Theme.INK_STRONG);
        Text.draw(Text.trim(m.getDescription(), w - 80, 7.5f, Text.REGULAR), x + 16, cy + 12 + Text.height(13) + 2, 7.5f, Text.REGULAR, Theme.INK_SOFT);
        hit(x + w - 40, cy + 12, 30, 18, new Runnable() { public void run() { m.toggle(); } });
        Theme.toggle(x + w - 34, cy + 16, m.isEnabled(), fade("open" + m.getId(), m.isEnabled()));
        if (xhair) crosshairPreview((com.vortexclient.module.mods.Crosshair) m, x + 16, cy + 48, w - 32, previewH - 10);
        float after = settings.draw(this, m, x + 16, cy + 48 + previewH, w - 32);
        unclip();
        scrollMax = Math.max(0, after + scroll - (viewTop + viewH) + 16);
    }

    private void save() { VortexClient.config.save(VortexClient.modules); }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) {
            if (open != null) { open = null; scrollTarget = scroll = 0; save(); }
            else back();
            return;
        }
        if (key == VortexClient.OPEN_MENU.getKeyCode() && parent == null) { mc.displayGuiScreen(null); return; }
        if (open != null) return;
        if (key == Keyboard.KEY_BACK) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); }
        else if (c >= 32 && c < 127 && query.length() < 24) query += c;
        scrollTarget = 0;
    }

    @Override
    public void onGuiClosed() { save(); }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
