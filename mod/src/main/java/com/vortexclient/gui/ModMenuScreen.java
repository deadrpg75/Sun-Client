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

    /** A card over the HUD editor (its sun opens this), the same physical size at any GUI scale. */
    @Override protected boolean panel() { return true; }

    /** HUD presets (Minimalist, PvP, Bedwars, …): they only arrange HUD elements. Returns the y below. */
    private float hudRow(float x, float y, float w) {
        Text.draw("HUD PRESETS", x, y + (16 - Text.height(6.5f)) / 2f, 6.5f, Text.BOLD, Theme.ACCENT);
        float bx = x + Text.width("HUD PRESETS", 6.5f, Text.BOLD) + 8;
        for (final com.vortexclient.module.HudPresets.Preset p : com.vortexclient.module.HudPresets.ALL) {
            float cw = Text.width(p.name, 7.5f, Text.SEMIBOLD) + 22;
            if (bx + cw > x + w) break;
            boolean sel = p.name.equals(com.vortexclient.module.HudPresets.active);
            boolean over = hit(bx, y, cw, 16, new Runnable() { public void run() { com.vortexclient.module.HudPresets.apply(p); } });
            float f = fade("hp" + p.name, over);
            RenderUtil.roundedRect(bx, y, cw, 16, 8, sel ? Theme.ACCENT : RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, 0xC0), Theme.SURFACE_HI, f));
            RenderUtil.circle(bx + 8, y + 8, 2.4f, sel ? 0xFFFFFFFF : p.color);
            Text.draw(p.name, bx + 14, y + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
            if (over) Text.draw(Text.trim(p.about, x + w - bx, 6.5f, Text.REGULAR), x, y + 18, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            bx += cw + 4;
        }
        return y + 28;
    }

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
        // best first for the chosen view (stable, so the usual order stays within a colour)
        final boolean qv = quality();
        java.util.Collections.sort(out, new java.util.Comparator<Module>() {
            public int compare(Module a, Module b) { return Integer.compare(com.vortexclient.module.Impact.rank(a, qv), com.vortexclient.module.Impact.rank(b, qv)); }
        });
        return out;
    }

    static boolean quality() { return "quality".equals(com.vortexclient.config.ClientSettings.get().impactView); }

    private String note = "";
    private long noteUntil;

    /** "Max FPS | Max quality" switch: which colours and sort order the cards use. */
    private float viewSwitch(float right, float y) {
        String[] opts = {"Max FPS", "Max quality"};
        float x = right;
        for (int i = opts.length - 1; i >= 0; i--) x -= Text.width(opts[i], 7, Text.SEMIBOLD) + 14;
        x -= 4;
        float x0 = x;
        RenderUtil.roundedRect(x - 2, y, right - x + 2, 16, 8, Theme.alpha(Theme.SURFACE, 0xC0));
        for (int i = 0; i < opts.length; i++) {
            final String v = i == 0 ? "fps" : "quality";
            float w = Text.width(opts[i], 7, Text.SEMIBOLD) + 14;
            boolean sel = v.equals(com.vortexclient.config.ClientSettings.get().impactView);
            boolean over = hit(x, y + 1, w, 14, new Runnable() { public void run() {
                com.vortexclient.config.ClientSettings.get().impactView = v; com.vortexclient.config.ClientSettings.get().save(); } });
            if (sel || over) RenderUtil.roundedRect(x, y + 1, w, 14, 7, sel ? Theme.ACCENT : Theme.SURFACE_HI);
            Text.centered(opts[i], x + w / 2f, y + 1 + (14 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
            x += w;
        }
        return x0;
    }

    /**
     * The three setups as one bar: Max FPS | Balanced | Max quality. Clicking applies that preset (Vortex mods,
     * video, OptiFine, Retina) and switches the card colours to match. Returns the y below it.
     */
    private float presetBar(float x, float y, float w) {
        String[] names = com.vortexclient.module.Presets.ALL;
        String[] subs = {"Highest frame rate for PvP", "Good looks, still high FPS", "Best picture, lower FPS"};
        String[] views = {"fps", "balanced", "quality"};
        int[] dots = {com.vortexclient.module.Impact.GREEN, com.vortexclient.module.Impact.YELLOW, com.vortexclient.module.Impact.RED};
        String current = com.vortexclient.config.ClientSettings.get().impactView;
        float gap = 6, sw = (w - gap * 2) / 3f, h = 34;
        for (int i = 0; i < 3; i++) {
            final String p = names[i];
            float sx = x + i * (sw + gap);
            boolean sel = views[i].equals(current);
            boolean over = hit(sx, y, sw, h, new Runnable() { public void run() {
                String n = com.vortexclient.module.Presets.apply(p);
                note = p + " applied: video, OptiFine and Solar settings changed" + (n != null ? ". " + n : ".");
                noteUntil = System.currentTimeMillis() + 5000;
            } });
            float f = fade("preset" + i, over);
            Theme.card(sx, y, sw, h, 8, sel ? Theme.ACCENT : RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));
            RenderUtil.circle(sx + 13, y + 11, 3f, sel ? 0xFFFFFFFF : dots[i]);
            Text.draw(p, sx + 22, y + 6, 9.5f, Text.BOLD, sel ? 0xFFFFFFFF : Theme.INK_STRONG);
            Text.draw(Text.trim(subs[i], sw - 30, 7, Text.REGULAR), sx + 22, y + 20, 7, Text.REGULAR, sel ? 0xE6FFFFFF : Theme.INK_SOFT);
        }
        y += h + 6;
        // legend for the colours on the cards
        boolean q = quality();
        String[] words = q ? new String[]{"Best quality", "Some loss", "Lower quality"} : new String[]{"No FPS cost", "Small cost", "Costs FPS"};
        float lx = x;
        for (int i = 0; i < 3; i++) {
            RenderUtil.circle(lx + 3, y + 4.5f, 2.2f, dots[i]);
            Text.draw(words[i], lx + 8, y + 4.5f - Text.height(6.5f) / 2f, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
            lx += Text.width(words[i], 6.5f, Text.MEDIUM) + 18;
        }
        if (System.currentTimeMillis() < noteUntil)
            Text.draw(note, lx + 6, y + 4.5f - Text.height(7) / 2f, 7, Text.SEMIBOLD, Theme.ACCENT);
        return y + 12;
    }

    /** Preset buttons and the colour legend. Returns the y below them. */
    private float presetRow(float x, float y, float right) {
        Text.draw("PRESETS", x, y + (16 - Text.height(6.5f)) / 2f, 6.5f, Text.BOLD, Theme.ACCENT);
        float bx = x + Text.width("PRESETS", 6.5f, Text.BOLD) + 8;
        int[] dots = {com.vortexclient.module.Impact.GREEN, com.vortexclient.module.Impact.YELLOW, com.vortexclient.module.Impact.RED};
        for (int i = 0; i < com.vortexclient.module.Presets.ALL.length; i++) {
            final String p = com.vortexclient.module.Presets.ALL[i];
            float w = Text.width(p, 7.5f, Text.SEMIBOLD) + 26;
            button("preset" + i, p, bx, y, w, 16, false, new Runnable() { public void run() {
                String n = com.vortexclient.module.Presets.apply(p);
                note = p + " applied" + (n != null ? ". " + n : "");
                noteUntil = System.currentTimeMillis() + 4000;
            } });
            RenderUtil.circle(bx + 8, y + 8, 2.4f, dots[i]);
            bx += w + 4;
        }
        // legend, right aligned
        boolean q = quality();
        String[] words = q ? new String[]{"Best", "Some loss", "Lower quality"} : new String[]{"No cost", "Small cost", "Costs FPS"};
        float lx = right;
        for (int i = words.length - 1; i >= 0; i--) {
            float w = Text.width(words[i], 6.5f, Text.MEDIUM);
            lx -= w;
            if (lx < bx + 8) break;
            Text.draw(words[i], lx, y + (16 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
            RenderUtil.circle(lx - 5, y + 8, 2.2f, dots[i]);
            lx -= 14;
        }
        if (System.currentTimeMillis() < noteUntil)
            Text.draw(note, x, y + 19, 7, Text.SEMIBOLD, Theme.ACCENT);
        return y + (System.currentTimeMillis() < noteUntil ? 32 : 22);
    }

    @Override
    protected void render(float pt) {
        int on = 0;
        for (Module m : VortexClient.modules.all()) if (m.isEnabled()) on++;
        float top = header("Solar Mods", on + " of " + VortexClient.modules.all().size() + " on");
        float pad = pad();

        // HUD editor, top right
        float ew = Text.width("Solar HUD", 7.5f, Text.SEMIBOLD) + 30;
        button("hud", "Solar HUD", width - pad - ew, pad, ew, 16, true, new Runnable() {
            public void run() { if (parent instanceof HudEditorScreen) back(); else mc.displayGuiScreen(new HudEditorScreen(ModMenuScreen.this)); } });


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

        // presets + legend, then the grid
        float gy = hudRow(pad, presetBar(pad, y + 22, width - pad * 2), width - pad * 2) + 2, gh = height - gy - 6;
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
        // FPS / quality effect of having it on
        com.vortexclient.module.Impact.Level lvl = com.vortexclient.module.Impact.module(m, quality());
        int ic = com.vortexclient.module.Impact.color(lvl);
        String il = com.vortexclient.module.Impact.label(lvl, quality());
        float ix = x + 11 + Text.width("Off", 7.5f, Text.SEMIBOLD) + 9;
        float iw = Text.width(il, 6.5f, Text.SEMIBOLD) + 14;
        if (ix + iw < x + w - 34) {
            RenderUtil.roundedRect(ix, y + h - 16.5f, iw, 11, 5.5f, Theme.alpha(ic, 0x30));
            RenderUtil.circle(ix + 5.5f, y + h - 11, 2f, ic);
            Text.draw(il, ix + 10, y + h - 16.5f + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, Theme.LIGHT ? Theme.INK : ic);
        }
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
        if (key == VortexClient.OPEN_MENU.getKeyCode() && (parent == null || parent instanceof HudEditorScreen) && mc.theWorld != null) { mc.displayGuiScreen(null); return; }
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
