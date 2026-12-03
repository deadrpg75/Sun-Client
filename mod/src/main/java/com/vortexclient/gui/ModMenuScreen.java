package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import com.vortexclient.module.Category;
import com.vortexclient.module.HudPresets;
import com.vortexclient.module.Impact;
import com.vortexclient.module.Module;
import com.vortexclient.module.PresetFiles;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Solar Mods, the first tab of the Right Shift menu: presets down the left (setups, HUD layouts and your own, with
 * save / import / export), category chips and search, and a glass card per mod with its icon, Options and an
 * Enabled / Disabled bar.
 */
public class ModMenuScreen extends VortexScreen {
    private static final String[] TABS = {"All", "HUD", "Mods", "Performance"};
    private int tab;
    private String query = "";
    private Module open;
    private final ModuleSettings settings = new ModuleSettings();
    /** Typing a name for "Save": null when not naming. */
    private String naming;
    private static String userPreset = "";
    private String note = "";
    private long noteUntil;
    private float sideScroll;

    public ModMenuScreen(GuiScreen parent) { super(parent); }

    public ModMenuScreen(GuiScreen parent, Module open) {
        super(parent);
        this.open = open;
    }

    @Override protected boolean panel() { return true; }
    @Override protected String menuTab() { return "Mods"; }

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
        final boolean qv = quality();
        java.util.Collections.sort(out, new java.util.Comparator<Module>() {
            public int compare(Module a, Module b) { return Integer.compare(Impact.rank(a, qv), Impact.rank(b, qv)); }
        });
        return out;
    }

    static boolean quality() { return "quality".equals(ClientSettings.get().impactView); }

    private void toast(String s) { note = s; noteUntil = System.currentTimeMillis() + 5000; }

    // ------------------------------------------------------------------ layout

    @Override
    protected void render(float pt) {
        float top = menuBar();
        float sideW = 124, sx = 10, mainX = sx + sideW + 10, mainW = width - mainX - 10;
        sidebar(sx, top, sideW, height - top - 10);
        if (open != null) renderSettings(mainX, top, mainW);
        else grid(mainX, top, mainW);
        if (System.currentTimeMillis() < noteUntil) {
            float w = Math.min(mainW - 20, Text.width(note, 7, Text.SEMIBOLD) + 24), x = mainX + (mainW - w) / 2f, y = height - 30;
            Theme.card(x, y, w, 16, 8, Theme.alpha(Theme.INK_STRONG, 0xE8));
            Text.centered(Text.trim(note, w - 16, 7, Text.SEMIBOLD), x + w / 2f, y + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.LIGHT ? 0xFFFFFFFF : Theme.BG_TOP);
        }
    }

    // ------------------------------------------------------------------ presets sidebar

    private void sidebar(float x, float y, float w, float h) {
        RenderUtil.roundedRect(x, y, w, h, 9, Theme.alpha(Theme.SURFACE_LO, Theme.LIGHT ? 0x70 : 0x60));
        float bottomH = naming != null ? 64 : 48;
        float listBottom = y + h - bottomH;
        pushClip(x, y, w, listBottom - y);
        float cy = y + 8 - sideScroll;
        cy = sideTitle("SETUP", x, cy);
        String view = ClientSettings.get().impactView;
        String[] views = {"fps", "balanced", "quality"};
        int[] dots = {Impact.GREEN, Impact.YELLOW, Impact.RED};
        for (int i = 0; i < com.vortexclient.module.Presets.ALL.length; i++) {
            final String p = com.vortexclient.module.Presets.ALL[i];
            cy = sideRow("set" + i, p, dots[i], views[i].equals(view), x, cy, w, () -> {
                String n = com.vortexclient.module.Presets.apply(p);
                toast(p + " applied" + (n != null ? ". " + n : ""));
            }, null);
        }
        cy = sideTitle("HUD LAYOUT", x, cy + 4);
        for (final HudPresets.Preset k : HudPresets.ALL) {
            cy = sideRow("hud" + k.name, k.name, k.color, k.name.equals(HudPresets.active), x, cy, w, () -> {
                HudPresets.apply(k);
                userPreset = "";
                toast(k.name + ": " + k.about);
            }, null);
        }
        cy = sideTitle("YOUR PRESETS", x, cy + 4);
        List<String> mine = PresetFiles.list();
        if (mine.isEmpty()) {
            for (String line : Text.wrap("Save your setup, or import one a friend sent you.", w - 20, 6.5f, Text.REGULAR)) {
                Text.draw(line, x + 10, cy, 6.5f, Text.REGULAR, Theme.INK_SOFT);
                cy += Text.height(6.5f) + 1;
            }
        }
        for (final String name : mine) {
            cy = sideRow("my" + name, name, Theme.ACCENT, name.equals(userPreset), x, cy, w, () -> {
                try {
                    int n = PresetFiles.apply(name);
                    userPreset = name;
                    toast(name + " applied (" + n + " mods)");
                } catch (Exception e) { toast("Couldn't read " + name + ": " + e.getMessage()); }
            }, () -> {
                PresetFiles.delete(name);
                if (name.equals(userPreset)) userPreset = "";
                toast(name + " deleted");
            });
        }
        float contentH = cy + sideScroll - (y + 8);
        popClip();
        if (hover(x, y, w, listBottom - y) && contentH > listBottom - y - 8) {
            // the wheel scrolls the sidebar while the mouse is over it (see onScroll)
            sideMax = contentH - (listBottom - y - 8);
        } else sideMax = Math.max(0, contentH - (listBottom - y - 8));
        sideScroll = Math.max(0, Math.min(sideMax, sideScroll));
        overSidebar = hover(x, y, w, listBottom - y);

        // save / import / export, then Edit HUD layout
        float by = listBottom + 4;
        if (naming != null) {
            Theme.card(x + 6, by, w - 12, 14, 5, Theme.SURFACE);
            float tw = Text.draw(Text.trim(naming, w - 28, 7, Text.MEDIUM), x + 11, by + (14 - Text.height(7)) / 2f, 7, Text.MEDIUM, Theme.INK);
            if (naming.isEmpty()) Text.draw("Preset name", x + 11, by + (14 - Text.height(7)) / 2f, 7, Text.REGULAR, Theme.INK_FAINT);
            if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(x + 12 + tw, by + 3, 0.8f, 8, Theme.ACCENT);
            by += 17;
        }
        float bw = (w - 12 - 6) / 3f;
        String[] labels = {naming != null ? "Save" : "Save", "Import", "Export"};
        String[] icons = {"save", "import", "export"};
        Runnable[] acts = {this::saveClicked, this::importClicked, this::exportClicked};
        for (int i = 0; i < 3; i++) {
            float bx = x + 6 + i * (bw + 3);
            boolean over = hit(bx, by, bw, 18, acts[i]);
            float f = fade("pb" + i, over);
            RenderUtil.roundedRect(bx, by, bw, 18, 5, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, 0x90), Theme.SURFACE_HI, f));
            RenderUtil.icon(icons[i], bx + bw / 2f - 4, by + 2, 8, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));
            Text.centered(labels[i], bx + bw / 2f, by + 10.5f, 5.5f, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK_SOFT, Theme.ACCENT, f));
        }
        by += 22;
        button("edithud", "EDIT HUD LAYOUT", x + 6, by, w - 12, 15, true, () -> {
            if (parent instanceof HudEditorScreen) back(); else mc.displayGuiScreen(new HudEditorScreen(parent));
        });
    }

    private float sideMax;
    private boolean overSidebar;

    private float sideTitle(String t, float x, float y) {
        Text.draw(t, x + 10, y, 6, Text.BOLD, Theme.ACCENT);
        return y + Text.height(6) + 4;
    }

    private float sideRow(String key, String label, int dot, boolean sel, float x, float y, float w, Runnable act, final Runnable delete) {
        float h = 15, rx = x + 4, rw = w - 8;
        boolean over = hit(rx, y, rw, h, act);
        float f = fade(key, over);
        if (sel) RenderUtil.roundedRect(rx, y, rw, h, 5, Theme.alpha(Theme.ACCENT, 0x40));
        else if (f > 0.02f) RenderUtil.roundedRect(rx, y, rw, h, 5, Theme.alpha(Theme.SURFACE_HI, (int) (0xA0 * f)));
        if (sel) RenderUtil.roundedRect(rx, y + 3, 2, h - 6, 1, Theme.ACCENT);
        RenderUtil.circle(rx + 9, y + h / 2f, 2.3f, dot);
        Text.draw(Text.trim(label, rw - 30, 7.5f, Text.SEMIBOLD), rx + 16, y + (h - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD,
                sel ? Theme.INK_STRONG : Theme.INK);
        if (delete != null && over) {
            boolean dx = hit(rx + rw - 14, y + 2, 12, h - 4, delete);
            Icons.close(rx + rw - 8, y + h / 2f, dx ? Theme.DANGER : Theme.INK_SOFT);
        }
        return y + h + 1;
    }

    @Override
    protected void onScroll(int dir) {
        if (overSidebar && open == null) { sideScroll = Math.max(0, Math.min(sideMax, sideScroll + dir * 18 * Math.max(0.1f, Math.min(6f, wheelLines)))); return; }
        super.onScroll(dir);
    }

    private void saveClicked() {
        if (naming == null) { naming = userPreset.isEmpty() ? PresetFiles.freeName("My preset") : userPreset; return; }
        if (naming.trim().isEmpty()) return;
        try {
            userPreset = PresetFiles.save(naming);
            toast("Saved \"" + userPreset + "\"");
        } catch (Exception e) { toast("Couldn't save: " + e.getMessage()); }
        naming = null;
    }

    private void importClicked() {
        toast("Choose a ." + PresetFiles.EXT + " file…");
        Thread t = new Thread(() -> {
            File f = com.vortexclient.util.FilePick.choose("Import a Sun Client preset", PresetFiles.EXT);
            mc.addScheduledTask(() -> {
                if (f == null) { toast("Import cancelled"); return; }
                try {
                    userPreset = PresetFiles.importFile(f);
                    toast("Imported and applied \"" + userPreset + "\"");
                } catch (Exception e) { toast("That file isn't a Sun Client preset"); }
            });
        }, "Sun Client preset import");
        t.setDaemon(true);
        t.start();
    }

    private void exportClicked() {
        try {
            File f = PresetFiles.export(userPreset.isEmpty() ? "My Sun Client setup" : userPreset);
            com.vortexclient.util.FilePick.reveal(f);
            toast("Exported to Downloads: " + f.getName());
        } catch (Exception e) { toast("Couldn't export: " + e.getMessage()); }
    }

    // ------------------------------------------------------------------ mods grid

    private void grid(float x, float y, float w) {
        float cx = x;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            String label = TABS[i].toUpperCase();
            float cw = Text.width(label, 6.5f, Text.BOLD) + 16;
            boolean sel = tab == i;
            boolean over = hit(cx, y, cw, 15, () -> { tab = idx; scrollTarget = 0; });
            float f = fade("tab" + i, over);
            RenderUtil.roundedRect(cx, y, cw, 15, 5, sel ? Theme.ACCENT : RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, 0x80), Theme.SURFACE_HI, f));
            Text.centered(label, cx + cw / 2f, y + (15 - Text.height(6.5f)) / 2f, 6.5f, Text.BOLD, sel ? 0xFFFFFFFF : Theme.INK);
            cx += cw + 4;
        }
        float sw = Math.min(130, x + w - cx - 8), sx = x + w - sw;
        if (sw > 60) {
            RenderUtil.roundedRect(sx, y, sw, 15, 5, Theme.alpha(Theme.SURFACE, 0x90));
            Icons.search(sx + 9, y + 7.5f, Theme.INK_SOFT);
            if (query.isEmpty()) Text.draw("Search", sx + 19, y + (15 - Text.height(7)) / 2f, 7, Text.REGULAR, Theme.INK_FAINT);
            float qw = Text.draw(query, sx + 18, y + (15 - Text.height(7)) / 2f, 7, Text.MEDIUM, Theme.INK);
            if (naming == null && (System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(sx + 19 + qw, y + 3, 0.8f, 9, Theme.ACCENT);
        }

        float gy = y + 22, gh = height - gy - 10, gap = 7;
        int cols = Math.max(2, Math.min(5, (int) ((w + gap) / (112 + gap))));
        float cw = (w - gap * (cols - 1)) / cols, ch = 90;
        List<Module> mods = visible();
        clip(x - 2, gy - 2, w + 4, gh + 4);
        for (int i = 0; i < mods.size(); i++) {
            float kx = x + (i % cols) * (cw + gap);
            float ky = gy + (i / cols) * (ch + gap) - scroll;
            if (ky > gy + gh || ky + ch < gy) continue;
            card(mods.get(i), kx, ky, cw, ch);
        }
        unclip();
        int rows = (mods.size() + cols - 1) / cols;
        scrollMax = Math.max(0, rows * (ch + gap) - gap - gh);
        if (mods.isEmpty()) Text.centered("No mods match \"" + query + "\"", x + w / 2f, gy + 30, 8, Text.MEDIUM, Theme.INK_SOFT);
    }

    private void card(final Module m, float x, float y, float w, float h) {
        boolean on = m.isEnabled();
        boolean over = hit(x, y, w, h - 36, () -> { m.toggle(); save(); }, () -> openSettings(m));
        float f = fade("card" + m.getId(), over || hover(x, y, w, h));
        RenderUtil.roundedRect(x, y, w, h, 8, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, Theme.LIGHT ? 0x9C : 0x80), Theme.alpha(Theme.SURFACE_HI, 0xD0), f));
        RenderUtil.roundedRect(x + 8, y, w - 16, 0.6f, 0.3f, Theme.alpha(0xFFFFFF, 0x38));      // top edge light, glass

        int ink = Theme.LIGHT ? Theme.INK_STRONG : 0xFFFFFFFF;
        float is = 22 + 2 * f;
        RenderUtil.icon(m.iconKey(), x + w / 2f - is / 2f, y + 11 - f, is, on ? ink : Theme.alpha(ink, 0x70));
        Text.centered(Text.trim(m.getName(), w - 12, 8, Text.SEMIBOLD), x + w / 2f, y + 38, 8, Text.SEMIBOLD, on ? Theme.INK_STRONG : Theme.INK_SOFT);

        // FPS / quality effect of having it on: a dot in the corner
        Impact.Level lvl = Impact.module(m, quality());
        RenderUtil.circle(x + w - 8, y + 8, 2.2f, Impact.color(lvl));

        // Options and the Enabled / Disabled bar
        float bx = x + 6, bw = w - 12;
        boolean has = !m.getSettings().isEmpty();
        boolean oo = has && hit(bx, y + h - 35, bw, 14, () -> openSettings(m));
        float of = fade("opt" + m.getId(), oo);
        RenderUtil.roundedRect(bx, y + h - 35, bw, 14, 4, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x14), Theme.alpha(Theme.ACCENT, 0x50), of));
        Text.centered("OPTIONS", x + w / 2f, y + h - 35 + (14 - Text.height(6)) / 2f, 6, Text.BOLD,
                has ? RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, of) : Theme.INK_FAINT);
        boolean so = hit(bx, y + h - 19, bw, 14, () -> { m.toggle(); save(); });
        float sf = fade("st" + m.getId(), so);
        float onf = fade("on" + m.getId(), on);
        int bar = RenderUtil.lerpColor(0xFFD9534F, 0xFF3FB26A, onf);
        RenderUtil.roundedRect(bx, y + h - 19, bw, 14, 4, Theme.alpha(bar, 0xC8 + (int) (0x37 * sf)));
        Text.centered(on ? "ENABLED" : "DISABLED", x + w / 2f, y + h - 19 + (14 - Text.height(6)) / 2f, 6, Text.BOLD, 0xFFFFFFFF);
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

    private void renderSettings(float x, float y, float w) {
        final Module m = open;
        boolean bo = hit(x, y, 70, 15, () -> { open = null; scrollTarget = scroll = 0; save(); });
        Icons.arrowLeft(x + 5, y + 7.5f, bo ? Theme.ACCENT : Theme.INK_SOFT);
        Text.draw("All mods", x + 12, y + (15 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, bo ? Theme.ACCENT : Theme.INK_SOFT);
        y += 21;

        float viewTop = y, viewH = height - y - 10;
        boolean xhair = m instanceof com.vortexclient.module.mods.Crosshair;
        float previewH = xhair ? 70 : 0;
        float contentH = 56 + previewH + ModuleSettings.height(m) + 40;
        clip(x - 2, viewTop, w + 4, viewH);
        float cy = y - scroll;
        RenderUtil.roundedRect(x, cy, w, contentH, 10, Theme.alpha(Theme.SURFACE, Theme.LIGHT ? 0xB0 : 0x90));
        int ink = Theme.LIGHT ? Theme.INK_STRONG : 0xFFFFFFFF;
        RenderUtil.icon(m.iconKey(), x + 14, cy + 12, 22, ink);
        Text.draw(m.getName(), x + 44, cy + 11, 13, Text.BOLD, Theme.INK_STRONG);
        Text.draw(Text.trim(m.getDescription(), w - 110, 7.5f, Text.REGULAR), x + 44, cy + 11 + Text.height(13) + 2, 7.5f, Text.REGULAR, Theme.INK_SOFT);
        final boolean on = m.isEnabled();
        float tw = 64;
        boolean to = hit(x + w - tw - 14, cy + 14, tw, 15, () -> { m.toggle(); save(); });
        RenderUtil.roundedRect(x + w - tw - 14, cy + 14, tw, 15, 4, Theme.alpha(on ? 0xFF3FB26A : 0xFFD9534F, to ? 0xFF : 0xD0));
        Text.centered(on ? "ENABLED" : "DISABLED", x + w - tw / 2f - 14, cy + 14 + (15 - Text.height(6)) / 2f, 6, Text.BOLD, 0xFFFFFFFF);
        if (xhair) crosshairPreview((com.vortexclient.module.mods.Crosshair) m, x + 16, cy + 48, w - 32, previewH - 10);
        float after = settings.draw(this, m, x + 16, cy + 48 + previewH, w - 32);
        unclip();
        scrollMax = Math.max(0, after + scroll - (viewTop + viewH) + 16);
    }

    private void save() { VortexClient.config.save(VortexClient.modules); }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (naming != null) {
            if (key == Keyboard.KEY_ESCAPE) naming = null;
            else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) saveClicked();
            else if (key == Keyboard.KEY_BACK) { if (!naming.isEmpty()) naming = naming.substring(0, naming.length() - 1); }
            else if (c >= 32 && c != 127 && naming.length() < 32) naming += c;
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            if (open != null) { open = null; scrollTarget = scroll = 0; save(); }
            else back();
            return;
        }
        if (key != 0 && key == VortexClient.OPEN_MENU.getKeyCode() && mc.theWorld != null) { mc.displayGuiScreen(null); return; }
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
