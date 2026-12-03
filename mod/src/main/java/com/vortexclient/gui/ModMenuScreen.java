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
 * Solar Mods (Right Shift, then MODS): a dark glass panel with presets on the left and a card per mod (icon, options,
 * on / off). The Appearance page sets the panel's background: translucent or semi-solid, opacity and tint.
 */
public class ModMenuScreen extends VortexScreen {
    private static final String[] PAGES = {"MODS", "APPEARANCE", "SETTINGS"};
    private static final String[] TABS = {"ALL", "ON", "HUD", "MODS", "PERFORMANCE"};
    private static final float HEAD = 38, SIDE = 136, PAD = 12;
    private int page, tab;
    private String query = "";
    private Module open;
    private boolean dragOpacity;
    private String hint = "", note = "";
    private long noteUntil;
    private final ModuleSettings settings = new ModuleSettings();

    public ModMenuScreen(GuiScreen parent) { super(parent); }

    public ModMenuScreen(GuiScreen parent, Module open) {
        super(parent);
        this.open = open;
    }

    /** Opens on a page: 0 mods, 1 appearance. */
    public ModMenuScreen show(int page) { this.page = page; return this; }

    @Override protected boolean panel() { return true; }

    @Override
    protected void drawUnder(float pt) {
        if (parent instanceof HudEditorScreen) super.drawUnder(pt);
        else if (mc.theWorld == null) drawBackdrop();
    }

    private List<Module> visible() {
        List<Module> out = new ArrayList<Module>();
        String q = query.toLowerCase();
        for (Module m : VortexClient.modules.all()) {
            if (tab == 1 && !m.isEnabled()) continue;
            if (tab == 2 && m.getCategory() != Category.HUD) continue;
            if (tab == 3 && m.getCategory() != Category.MODS) continue;
            if (tab == 4 && m.getCategory() != Category.PERFORMANCE) continue;
            if (!q.isEmpty() && !m.getName().toLowerCase().contains(q) && !m.getDescription().toLowerCase().contains(q)) continue;
            out.add(m);
        }
        return out;
    }

    static boolean quality() { return "quality".equals(com.vortexclient.config.ClientSettings.get().impactView); }

    @Override
    protected void render(float pt) {
        MenuStyle.push();
        try {
            hint = "";
            header();
            sidebar();
            float x = SIDE + PAD * 2, w = width - x - PAD;
            if (page == 1) appearance(x, HEAD + 12, w);
            else if (open != null) options(x, HEAD + 12, w);
            else mods(x, HEAD + 12, w);
        } finally { MenuStyle.pop(); }
    }

    private void header() {
        MenuStyle.mark(PAD + 10, 21, 7);
        float tx = PAD + 25, ty = (HEAD - Text.height(10)) / 2f;
        float sw = Text.width("SUN", 10, Text.DISPLAY);
        Text.draw("SUN", tx, ty, 10, Text.DISPLAY, Theme.INK_STRONG);
        Text.draw("CLIENT", tx + sw + 3, ty, 10, Text.DISPLAY_LIGHT, Theme.INK_STRONG);
        float total = -5;
        for (String p : PAGES) total += Text.width(p, 7, Text.SEMIBOLD) + 24 + 5;
        float x = (width - total) / 2f;
        for (int i = 0; i < PAGES.length; i++) {
            final int idx = i;
            float w = Text.width(PAGES[i], 7, Text.SEMIBOLD) + 24;
            chip("page" + i, PAGES[i], x, 10, w, 18, page == i, Theme.ACCENT, new Runnable() { public void run() {
                if (idx == 2) { mc.displayGuiScreen(new VortexSettingsScreen(ModMenuScreen.this)); return; }
                page = idx;
                open = null;
                scroll = scrollTarget = scrollMax = 0;
            } });
            x += w + 5;
        }
        boolean over = hit(width - PAD - 18, 10, 18, 18, new Runnable() { public void run() { back(); } });
        float f = fade("close", over);
        MenuStyle.box(width - PAD - 18, 10, 18, 18, 4, RenderUtil.lerpColor(Theme.SURFACE, MenuStyle.OFF, f), 0x24FFFFFF);
        Icons.close(width - PAD - 9, 19, Theme.INK_STRONG);
        RenderUtil.rect(0.5f, HEAD, width - 1, 0.5f, 0x2CFFFFFF);
    }

    /** Small square-ish button; selected ones are filled with {@code fill}. */
    private boolean chip(String key, String label, float x, float y, float w, float h, boolean sel, int fill, Runnable action) {
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        MenuStyle.box(x, y, w, h, 4, sel ? Theme.alpha(fill, 0x48) : RenderUtil.lerpColor(0x0CFFFFFF, Theme.SURFACE_HI, f),
                sel ? fill : RenderUtil.lerpColor(0x24FFFFFF, 0x60FFFFFF, f));
        Text.centered(label, x + w / 2f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : RenderUtil.lerpColor(Theme.INK_SOFT, 0xFFFFFFFF, f));
        return over;
    }

    private void sidebar() {
        RenderUtil.rect(SIDE + PAD, HEAD + 0.5f, 0.5f, height - HEAD - 1, 0x2CFFFFFF);
        float x = PAD, w = SIDE - PAD + 2, y = HEAD + 12;
        String[] names = com.vortexclient.module.Presets.ALL;
        final String[] views = {"fps", "balanced", "quality"};
        final String[] subs = {"Highest frame rate for PvP", "Good looks, still high FPS", "Best picture, lower FPS"};
        int[] dots = {com.vortexclient.module.Impact.GREEN, com.vortexclient.module.Impact.YELLOW, com.vortexclient.module.Impact.RED};
        int rows = names.length + com.vortexclient.module.HudPresets.ALL.size();
        float bottom = height - PAD - 22;
        float rh = Math.max(11, Math.min(20, (bottom - 10 - y - 40) / rows));
        Text.draw("PERFORMANCE", x + 1, y, 6.5f, Text.SEMIBOLD, Theme.INK_FAINT);
        y += 13;
        for (int i = 0; i < names.length; i++) {
            final String p = names[i];
            if (row("pf" + i, p, x, y, w, rh, views[i].equals(com.vortexclient.config.ClientSettings.get().impactView), dots[i], new Runnable() { public void run() {
                String n = com.vortexclient.module.Presets.apply(p);
                note = p + " applied" + (n != null ? ". " + n : "");
                noteUntil = System.currentTimeMillis() + 5000;
            } })) hint = subs[i] + ". Changes video and Solar settings.";
            y += rh;
        }
        y += 12;
        Text.draw("HUD PRESETS", x + 1, y, 6.5f, Text.SEMIBOLD, Theme.INK_FAINT);
        y += 13;
        for (final com.vortexclient.module.HudPresets.Preset p : com.vortexclient.module.HudPresets.ALL) {
            if (row("hp" + p.name, p.name, x, y, w, rh, p.name.equals(com.vortexclient.module.HudPresets.active), p.color, new Runnable() { public void run() {
                com.vortexclient.module.HudPresets.apply(p); } })) hint = p.about;
            y += rh;
        }
        boolean over = hit(x, bottom, w, 22, new Runnable() { public void run() {
            if (parent instanceof HudEditorScreen) back(); else mc.displayGuiScreen(new HudEditorScreen(ModMenuScreen.this)); } });
        float f = fade("edit", over);
        MenuStyle.box(x, bottom, w, 22, 4, Theme.alpha(Theme.ACCENT, 0x58 + (int) (0x50 * f)), Theme.ACCENT);
        Text.centered("EDIT HUD LAYOUT", x + w / 2f, bottom + (22 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, 0xFFFFFFFF);
    }

    private boolean row(String key, String label, float x, float y, float w, float h, boolean sel, int dot, Runnable action) {
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        int bg = sel ? 0x30FFFFFF : Theme.alpha(0xFFFFFF, (int) (0x1C * f));
        if (sel || f > 0.02f) RenderUtil.roundedRect(x, y + 1, w, h - 2, 4, bg);
        if (sel) RenderUtil.roundedRect(x, y + 4, 2, h - 8, 1, Theme.ACCENT);
        RenderUtil.circle(x + 10, y + h / 2f, 2.2f, dot);
        Text.draw(label, x + 18, y + (h - Text.height(7.5f)) / 2f, 7.5f, sel ? Text.SEMIBOLD : Text.MEDIUM, sel ? Theme.INK_STRONG : Theme.INK);
        return over;
    }

    private void mods(float x0, float y, float w0) {
        float x = x0;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            float w = Text.width(TABS[i], 7, Text.SEMIBOLD) + 16;
            chip("tab" + i, TABS[i], x, y, w, 17, tab == i, Theme.ACCENT, new Runnable() { public void run() { tab = idx; scroll = scrollTarget = 0; } });
            x += w + 4;
        }
        float sw = Math.min(140, x0 + w0 - x - 6), sx = x0 + w0 - sw;
        if (sw > 50) {
            MenuStyle.box(sx, y, sw, 17, 4, 0x38000000, 0x28FFFFFF);
            Icons.search(sx + 10, y + 8.5f, Theme.INK_SOFT);
            float ty = y + (17 - Text.height(7.5f)) / 2f;
            if (query.isEmpty()) Text.draw("Search", sx + 20, ty, 7.5f, Text.REGULAR, Theme.INK_FAINT);
            float qw = Text.draw(Text.trim(query, sw - 28, 7.5f, Text.MEDIUM), sx + 20, ty, 7.5f, Text.MEDIUM, Theme.INK);
            if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(sx + 20 + qw, y + 4, 0.7f, 9, Theme.INK_SOFT);
        }
        float gy = y + 25, foot = 20, gh = height - gy - foot, gap = 8, ch = 88, bar = 7;
        float gw = w0 - bar;
        int cols = Math.max(1, Math.min(4, (int) ((gw + gap) / (128 + gap))));
        float cw = (gw - gap * (cols - 1)) / cols;
        List<Module> list = visible();
        clip(x0 - 1, gy, w0 + 2, gh);
        for (int i = 0; i < list.size(); i++) {
            float cy = gy + (i / cols) * (ch + gap) - scroll;
            if (cy + ch < gy || cy > gy + gh) continue;
            card(list.get(i), x0 + (i % cols) * (cw + gap), cy, cw, ch);
        }
        unclip();
        int rows = (list.size() + cols - 1) / cols;
        float content = rows * (ch + gap) - gap;
        scrollMax = Math.max(0, content - gh);
        if (scrollMax > 0) {
            float th = Math.max(18, gh * gh / content), tx = x0 + w0 - 2.5f;
            RenderUtil.roundedRect(tx, gy, 2.5f, gh, 1.25f, 0x18FFFFFF);
            RenderUtil.roundedRect(tx, gy + (gh - th) * (scroll / scrollMax), 2.5f, th, 1.25f, 0x70FFFFFF);
        }
        if (list.isEmpty()) Text.centered(query.isEmpty() ? "Nothing here yet" : "No mods match \"" + query + "\"", x0 + w0 / 2f, gy + 40, 8, Text.MEDIUM, Theme.INK_SOFT);
        footer(x0, w0);
    }

    /** One line at the bottom: what the mouse is over, else how many mods are on. */
    private void footer(float x, float w) {
        String t = hint;
        boolean msg = System.currentTimeMillis() < noteUntil;
        if (msg) t = note;
        else if (t.isEmpty()) {
            int on = 0;
            for (Module m : VortexClient.modules.all()) if (m.isEnabled()) on++;
            t = on + " of " + VortexClient.modules.all().size() + " mods on";
        }
        Text.draw(Text.trim(t, w, 7, Text.MEDIUM), x, height - 14, 7, Text.MEDIUM, msg ? Theme.ACCENT : Theme.INK_SOFT);
    }

    private void card(final Module m, float x, float y, float w, float h) {
        Runnable toggle = new Runnable() { public void run() { m.toggle(); save(); } };
        Runnable opts = new Runnable() { public void run() { openSettings(m); } };
        boolean over = hit(x, y, w, h, toggle, opts);
        float f = fade("card" + m.getId(), over);
        boolean on = m.isEnabled();
        MenuStyle.box(x, y, w, h, 6, RenderUtil.lerpColor(0x30000000, 0x1EFFFFFF, f), RenderUtil.lerpColor(0x24FFFFFF, 0x58FFFFFF, f));
        com.vortexclient.module.Impact.Level lvl = com.vortexclient.module.Impact.module(m, quality());
        RenderUtil.circle(x + 9, y + 9, 2, com.vortexclient.module.Impact.color(lvl));
        int ink = on ? 0xFFFFFFFF : RenderUtil.lerpColor(0xFFA9AEB6, 0xFFFFFFFF, f);
        ModIcons.draw(m.getId(), x + w / 2f, y + 20, 9.5f, ink);
        Text.centered(Text.trim(m.getName(), w - 12, 8.5f, Text.MEDIUM), x + w / 2f, y + 35.5f, 8.5f, Text.MEDIUM, ink);
        if (over) hint = m.getDescription() + "  ·  " + com.vortexclient.module.Impact.label(lvl, quality());

        float bx = x + 4, bw = w - 8;
        boolean has = !m.getSettings().isEmpty();
        boolean oo = has && hit(bx, y + 51, bw, 15, opts, opts);
        float of = fade("opt" + m.getId(), oo);
        RenderUtil.roundedRect(bx, y + 51, bw, 15, 3, RenderUtil.lerpColor(0x24FFFFFF, 0x44FFFFFF, of));
        Text.centered(has ? "OPTIONS" : "NO OPTIONS", bx + bw / 2f, y + 51 + (15 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, has ? Theme.INK : Theme.INK_FAINT);
        if (has) Icons.sliders(bx + bw - 10, y + 58.5f, RenderUtil.lerpColor(Theme.INK_SOFT, 0xFFFFFFFF, of));

        boolean so = hit(bx, y + 69, bw, 15, toggle, opts);
        float sf = fade("sw" + m.getId(), so), a = fade("on" + m.getId(), on);
        int fill = RenderUtil.lerpColor(RenderUtil.lerpColor(MenuStyle.OFF, MenuStyle.OFF_HI, sf), RenderUtil.lerpColor(MenuStyle.ON, MenuStyle.ON_HI, sf), a);
        RenderUtil.roundedRect(bx, y + 69, bw, 15, 3, fill);
        Text.centered(on ? "ENABLED" : "DISABLED", bx + bw / 2f, y + 69 + (15 - Text.height(6.5f)) / 2f, 6.5f, Text.BOLD, 0xFFFFFFFF);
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
        page = 0;
        scrollTarget = scroll = 0;
    }

    private void options(float x, float y, float w) {
        final Module m = open;
        boolean bo = hit(x, y, 64, 17, new Runnable() { public void run() { open = null; scrollTarget = scroll = 0; save(); } });
        float f = fade("allmods", bo);
        Icons.arrowLeft(x + 5, y + 8.5f, RenderUtil.lerpColor(Theme.INK_SOFT, 0xFFFFFFFF, f));
        Text.draw("All mods", x + 13, y + (17 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK_SOFT, 0xFFFFFFFF, f));
        y += 24;
        MenuStyle.box(x, y, w, 40, 6, 0x30000000, 0x24FFFFFF);
        ModIcons.draw(m.getId(), x + 22, y + 20, 9, 0xFFFFFFFF);
        float bw = 74, bx = x + w - bw - 10;
        Text.draw(m.getName(), x + 42, y + 9, 10.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw(Text.trim(m.getDescription(), bx - x - 50, 7, Text.REGULAR), x + 42, y + 24, 7, Text.REGULAR, Theme.INK_SOFT);
        boolean on = m.isEnabled();
        boolean so = hit(bx, y + 11, bw, 18, new Runnable() { public void run() { m.toggle(); save(); } });
        RenderUtil.roundedRect(bx, y + 11, bw, 18, 4, on ? (so ? MenuStyle.ON_HI : MenuStyle.ON) : (so ? MenuStyle.OFF_HI : MenuStyle.OFF));
        Text.centered(on ? "ENABLED" : "DISABLED", bx + bw / 2f, y + 11 + (18 - Text.height(7)) / 2f, 7, Text.BOLD, 0xFFFFFFFF);
        y += 48;
        boolean xhair = m instanceof com.vortexclient.module.mods.Crosshair;
        float viewH = height - y - PAD;
        clip(x, y, w, viewH);
        float cy = y - scroll;
        if (xhair) { crosshairPreview((com.vortexclient.module.mods.Crosshair) m, x + 1, cy + 1, w - 2, 58); cy += 68; }
        float after = settings.draw(this, m, x + 4, cy, w - 8);
        unclip();
        scrollMax = Math.max(0, after + scroll - (y + viewH) + 8);
    }

    private void appearance(float x, float y, float w) {
        final com.vortexclient.config.ClientSettings s = com.vortexclient.config.ClientSettings.get();
        Text.draw("Menu background", x, y, 11, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw("How Solar Mods and the HUD editor look. Changes show right away.", x, y + 16, 7, Text.REGULAR, Theme.INK_SOFT);
        y += 34;
        String[] about = {"The game shows through", "A nearly solid colour"};
        float gap = 8, cw = (w - gap) / 2f, ch = 74;
        for (int i = 0; i < 2; i++) {
            final String b = MenuStyle.BACKGROUNDS[i];
            float cx = x + i * (cw + gap);
            boolean sel = b.equals(s.menuBackground);
            boolean over = hit(cx, y, cw, ch, new Runnable() { public void run() { s.menuBackground = b; s.save(); } });
            float f = fade("bg" + i, over);
            MenuStyle.box(cx, y, cw, ch, 6, RenderUtil.lerpColor(0x30000000, 0x1EFFFFFF, f), sel ? Theme.ACCENT : RenderUtil.lerpColor(0x24FFFFFF, 0x58FFFFFF, f));
            // preview: a bit of sky and grass with a small panel on it
            float px = cx + 6, py = y + 6, pw = cw - 12, ph = 40;
            RenderUtil.gradient(px, py, pw, ph * 0.6f, 0xFF7FB0E8, 0xFFB8D4F0);
            RenderUtil.gradient(px, py + ph * 0.6f, pw, ph * 0.4f, 0xFF6E9A4E, 0xFF4F7536);
            MenuStyle.box(px + pw * 0.2f, py + 5, pw * 0.6f, ph - 10, 3, Theme.alpha(MenuStyle.rgb(), i == 0 ? Math.round(s.menuTranslucent * 2.55f) : Math.round(s.menuSolid * 2.55f)), 0x40FFFFFF);
            Text.draw(b, cx + 8, y + 49, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(about[i], cx + 8, y + 60, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            if (sel) Icons.check(cx + cw - 12, y + 59, Theme.ACCENT);
        }
        y += ch + 14;

        // opacity of the chosen background
        Text.draw("Opacity", x, y + 2, 8, Text.SEMIBOLD, Theme.INK);
        float sx = x + 80, sw = w - 120;
        if (!mouseDown) { if (dragOpacity) s.save(); dragOpacity = false; }
        if (dragOpacity) MenuStyle.opacity(Math.round(MenuStyle.min() + Math.max(0, Math.min(1, (mx - sx) / sw)) * (MenuStyle.max() - MenuStyle.min())));
        hit(sx - 4, y - 3, sw + 8, 18, new Runnable() { public void run() { dragOpacity = mouseDown = true; } });
        float of = (MenuStyle.opacity() - MenuStyle.min()) / (float) (MenuStyle.max() - MenuStyle.min());
        RenderUtil.roundedRect(sx, y + 5.5f, sw, 2, 1, Theme.LINE);
        RenderUtil.roundedRect(sx, y + 5.5f, sw * of, 2, 1, Theme.ACCENT);
        RenderUtil.circle(sx + sw * of, y + 6.5f, 4, 0xFFFFFFFF);
        Text.right(MenuStyle.opacity() + "%", x + w, y + 2, 7.5f, Text.SEMIBOLD, Theme.INK);
        y += 26;

        Text.draw("Tint", x, y + 4, 8, Text.SEMIBOLD, Theme.INK);
        float tx = x + 80;
        for (final String t : MenuStyle.TINTS) {
            float tw = Text.width(t, 7, Text.SEMIBOLD) + 28;
            boolean sel = t.equals(s.menuTint);
            boolean over = hit(tx, y, tw, 18, new Runnable() { public void run() { s.menuTint = t; s.save(); } });
            float f = fade("tint" + t, over);
            MenuStyle.box(tx, y, tw, 18, 4, RenderUtil.lerpColor(0x0CFFFFFF, Theme.SURFACE_HI, f), sel ? Theme.ACCENT : 0x24FFFFFF);
            RenderUtil.circle(tx + 10, y + 9, 4.2f, 0x90FFFFFF);
            RenderUtil.circle(tx + 10, y + 9, 3.6f, RenderUtil.lerpColor(0xFF000000 | MenuStyle.rgb(t), 0xFFFFFFFF, 0.14f));
            Text.draw(t, tx + 19, y + (18 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK_SOFT);
            tx += tw + 4;
        }
        y += 32;
        if (y + 18 < height - 8) {
            float bw = 110;
            chip("resetlook", "RESET TO DEFAULT", x, y, bw, 18, false, Theme.ACCENT, new Runnable() { public void run() {
                s.menuBackground = "Translucent"; s.menuTint = "Graphite"; s.menuTranslucent = 62; s.menuSolid = 92; s.save(); } });
        }
        scrollMax = 0;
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
        if (open != null || page != 0) return;
        if (key == Keyboard.KEY_BACK) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); }
        else if (c >= 32 && c < 127 && query.length() < 24) query += c;
        else return;
        scrollTarget = 0;
    }

    @Override
    public void onGuiClosed() { save(); }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
