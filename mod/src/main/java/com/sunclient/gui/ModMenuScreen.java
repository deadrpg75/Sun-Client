package com.sunclient.gui;

import com.sunclient.SunClient;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.PresetFiles;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Solar Mods (Right Shift, then MODS): a dark glass panel with presets on the left and a card per mod (icon, options,
 * on / off). The Appearance page sets the panel's background: translucent or semi-solid, opacity and tint.
 */
public class ModMenuScreen extends SunScreen {
    private static final String[] TABS = {"ALL", "ON", "HUD", "MODS", "PERFORMANCE"};
    private static final float HEAD = 38, SIDE = 136, PAD = 12;
    private int page, tab;
    private String query = "";
    private Module open;
    private boolean dragOpacity;
    private String hint = "", note = "";
    private long noteUntil;
    private final ModuleSettings settings = new ModuleSettings();

    public ModMenuScreen(GuiScreen parent) {
        super(parent);
        com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        if (s.rememberSearch && s.menuQuery != null) query = s.menuQuery;
        if (s.reopenMenu) {
            tab = Math.max(0, Math.min(TABS.length - 1, s.menuChip));
            for (Module m : SunClient.modules.all()) if (m.getId().equals(s.menuMod)) open = m;
        }
    }

    public ModMenuScreen(GuiScreen parent, Module open) {
        super(parent);
        this.open = open;
    }

    @Override protected String menuTab() { return page == 1 ? "Appearance" : "Mods"; }

    /** Opens on a page: 0 mods, 1 appearance. */
    public ModMenuScreen show(int page) { this.page = page; return this; }

    @Override protected boolean panel() { return true; }

    private List<Module> visible() {
        List<Module> out = new ArrayList<Module>();
        List<Module> deep = new ArrayList<Module>();
        String q = query.toLowerCase();
        for (Module m : SunClient.modules.all()) {
            if (tab == 1 && !m.isEnabled()) continue;
            if (tab == 2 && m.getCategory() != Category.HUD) continue;
            if (tab == 3 && m.getCategory() != Category.MODS) continue;
            if (tab == 4 && m.getCategory() != Category.PERFORMANCE) continue;
            if (q.trim().isEmpty() || ModuleSettings.has(m.getName() + " " + m.getDescription(), q)) out.add(m);
            else if (inside(m) != null) deep.add(m);
        }
        out.addAll(deep);                                  // mods with an option of that name come after the mods themselves
        return out;
    }

    private final java.util.Map<Module, String> found = new java.util.HashMap<Module, String>();
    private String foundFor = "";

    /** The option of {@code m} you searched for, when the mod's own name isn't it; null otherwise. */
    private String inside(Module m) {
        String q = query.trim().toLowerCase();
        if (q.isEmpty()) return null;
        if (!q.equals(foundFor)) { found.clear(); foundFor = q; }
        if (!found.containsKey(m)) found.put(m, ModuleSettings.has(m.getName(), q) ? null : ModuleSettings.find(m, q));
        return found.get(m);
    }

    static boolean quality() { return "quality".equals(com.sunclient.config.ClientSettings.get().impactView); }

    @Override
    protected void render(float pt) {
            hint = "";
            menuBar();
            sidebar();
            float x = SIDE + PAD * 2, w = width - x - PAD;
            if (page == 1) appearance(x, HEAD + 12, w);
            else if (open != null) options(x, HEAD + 12, w);
            else mods(x, HEAD + 12, w);
    }

    private void sidebar() {
        RenderUtil.rect(SIDE + PAD, HEAD + 0.5f, 0.5f, height - HEAD - 1, 0x2CFFFFFF);
        final float x = PAD, w = SIDE - PAD + 2, top = HEAD + 8;
        float bottom = height - PAD - 22, tools = bottom - 24 - (naming != null ? 20 : 0);
        String[] names = com.sunclient.module.Presets.ALL;
        final String[] views = {"fps", "balanced", "quality"};
        final String[] subs = {"Highest frame rate for PvP", "Good looks, still high FPS", "Best picture, lower FPS"};
        int[] dots = {com.sunclient.module.Impact.GREEN, com.sunclient.module.Impact.YELLOW, com.sunclient.module.Impact.RED};
        float rh = 18, y = top + 4 - sideScroll;
        clip(x - 2, top, w + 4, tools - top - 4);
        y = sideTitle("PERFORMANCE", x, y);
        for (int i = 0; i < names.length; i++) {
            final String p = names[i];
            if (row("pf" + i, p, x, y, w, rh, views[i].equals(com.sunclient.config.ClientSettings.get().impactView) && com.sunclient.module.ProfileTracker.current().isEmpty(), dots[i], new Runnable() { public void run() {
                String n = com.sunclient.module.Presets.apply(p);
                toast(p + " applied" + (n != null ? ". " + n : ""));
            } })) hint = subs[i] + ". Changes video and Solar settings.";
            y += rh;
        }
        y = sideTitle("HUD PRESETS", x, y + 8);
        for (final com.sunclient.module.HudPresets.Preset p : com.sunclient.module.HudPresets.ALL) {
            if (row("hp" + p.name, p.name, x, y, w, rh, p.name.equals(com.sunclient.module.HudPresets.active), p.color, new Runnable() { public void run() {
                com.sunclient.module.HudPresets.apply(p); } })) hint = p.about;
            y += rh;
        }
        y = sideTitle("YOUR PRESETS", x, y + 8);
        List<String> mine = PresetFiles.list();
        if (mine.isEmpty()) {
            Text.draw("Save your setup below", x + 1, y, 6.5f, Text.REGULAR, Theme.INK_FAINT);
            y += 12;
        }
        for (final String name : mine) {
            boolean over = row("my" + name, Text.trim(name, w - 36, 7.5f, Text.MEDIUM), x, y, w, rh, name.equals(com.sunclient.module.ProfileTracker.current()), Theme.ACCENT, new Runnable() { public void run() {
                try {
                    int n = PresetFiles.apply(name);
                    com.sunclient.module.ProfileTracker.select(name);
                    toast(name + " applied (" + n + " mods)");
                } catch (Exception e) { toast("Couldn't read " + name); }
            } });
            if (over) {
                boolean dx = hit(x + w - 16, y + 2, 14, rh - 4, new Runnable() { public void run() {
                    PresetFiles.delete(name);
                    if (name.equals(com.sunclient.module.ProfileTracker.current())) com.sunclient.module.ProfileTracker.select("");
                    toast(name + " deleted");
                } });
                Icons.close(x + w - 9, y + rh / 2f, dx ? Theme.DANGER : Theme.INK_SOFT);
            }
            y += rh;
        }
        unclip();
        sideMax = Math.max(0, y + sideScroll - (tools - 6));
        sideScroll = Math.max(0, Math.min(sideMax, sideScroll));
        overSidebar = hover(x, top, w, tools - top);

        float by = tools;
        if (naming != null) {
            MenuStyle.box(x, by, w, 16, 4, 0x38000000, Theme.ACCENT);
            float ty = by + (16 - Text.height(7)) / 2f;
            float tw = Text.draw(Text.trim(naming, w - 14, 7, Text.MEDIUM), x + 5, ty, 7, Text.MEDIUM, Theme.INK);
            if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(x + 6 + tw, by + 3.5f, 0.7f, 9, Theme.INK_SOFT);
            by += 20;
        }
        String[] labels = {"SAVE", "IMPORT", "EXPORT"};
        Runnable[] acts = {this::saveClicked, this::importClicked, this::exportClicked};
        float bw = (w - 6) / 3f;
        for (int i = 0; i < 3; i++) {
            final Runnable act = acts[i];
            boolean over = hit(x + i * (bw + 3), by, bw, 18, act);
            float f = fade("pb" + i, over);
            MenuStyle.box(x + i * (bw + 3), by, bw, 18, 4, RenderUtil.lerpColor(0x0CFFFFFF, Theme.SURFACE_HI, f), RenderUtil.lerpColor(0x24FFFFFF, 0x60FFFFFF, f));
            Text.centered(labels[i], x + i * (bw + 3) + bw / 2f, by + (18 - Text.height(6)) / 2f, 6, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK_SOFT, 0xFFFFFFFF, f));
        }
        boolean over = hit(x, bottom, w, 22, new Runnable() { public void run() {
            mc.displayGuiScreen(parent instanceof HudEditorScreen ? parent : new HudEditorScreen(parent)); } });
        float f = fade("edit", over);
        MenuStyle.box(x, bottom, w, 22, 4, Theme.alpha(Theme.ACCENT, 0x58 + (int) (0x50 * f)), Theme.ACCENT);
        Text.centered("EDIT HUD LAYOUT", x + w / 2f, bottom + (22 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, 0xFFFFFFFF);
    }

    /** Typing a preset name: null when not naming. */
    private String naming;
    private float sideScroll, sideMax;
    private boolean overSidebar;

    private float sideTitle(String t, float x, float y) {
        Text.draw(t, x + 1, y, 6.5f, Text.SEMIBOLD, Theme.INK_FAINT);
        return y + 13;
    }

    private void toast(String t) { note = t; noteUntil = System.currentTimeMillis() + 5000; }

    @Override
    protected void onScroll(int dir) {
        if (overSidebar) { sideScroll = Math.max(0, Math.min(sideMax, sideScroll + dir * 18 * Math.max(0.1f, Math.min(6f, wheelLines)))); return; }
        super.onScroll(dir);
    }

    private void saveClicked() {
        if (naming == null) { naming = com.sunclient.module.ProfileTracker.current().isEmpty() ? PresetFiles.freeName("My preset") : com.sunclient.module.ProfileTracker.current(); return; }
        if (naming.trim().isEmpty()) return;
        try {
            String saved = PresetFiles.save(naming);
            com.sunclient.module.ProfileTracker.select(saved);
            toast("Saved \"" + saved + "\"");
        } catch (Exception e) { toast("Couldn't save: " + e.getMessage()); }
        naming = null;
    }

    private void importClicked() {
        toast("Choose a ." + PresetFiles.EXT + " file…");
        Thread t = new Thread(() -> {
            File f = com.sunclient.util.FilePick.choose("Import a Sun Client preset", PresetFiles.EXT);
            mc.addScheduledTask(() -> {
                if (f == null) { toast("Import cancelled"); return; }
                try {
                    String imported = PresetFiles.importFile(f);
                    com.sunclient.module.ProfileTracker.select(imported);
                    toast("Imported and applied \"" + imported + "\"");
                } catch (Exception e) { toast("That file isn't a Sun Client preset"); }
            });
        }, "Sun Client preset import");
        t.setDaemon(true);
        t.start();
    }

    private void exportClicked() {
        try {
            File f = PresetFiles.export(com.sunclient.module.ProfileTracker.current().isEmpty() ? "My Sun Client setup" : com.sunclient.module.ProfileTracker.current());
            com.sunclient.util.FilePick.reveal(f);
            toast("Exported to Downloads: " + f.getName());
        } catch (Exception e) { toast("Couldn't export: " + e.getMessage()); }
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
        float sw = Math.min(150, x0 + w0 - x - 6), sx = x0 + w0 - sw;
        if (sw > 50) {
            MenuStyle.box(sx, y, sw, 17, 4, 0x38000000, 0x28FFFFFF);
            Icons.search(sx + 10, y + 8.5f, Theme.INK_SOFT);
            float ty = y + (17 - Text.height(7.5f)) / 2f;
            if (query.isEmpty()) Text.draw("Search mods and options", sx + 20, ty, 7.5f, Text.REGULAR, Theme.INK_FAINT);
            float qw = Text.draw(Text.trim(query, sw - 40, 7.5f, Text.MEDIUM), sx + 20, ty, 7.5f, Text.MEDIUM, Theme.INK);
            if (naming == null && (System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(sx + 20 + qw, y + 4, 0.7f, 9, Theme.INK_SOFT);
            if (!query.isEmpty()) {
                boolean cx = hit(sx + sw - 16, y + 1, 15, 15, new Runnable() { public void run() { query = ""; scroll = scrollTarget = 0; } });
                Icons.close(sx + sw - 9, y + 8.5f, cx ? 0xFFFFFFFF : Theme.INK_SOFT);
            }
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
        if (list.isEmpty()) Text.centered(query.isEmpty() ? "Nothing here yet" : "Nothing matches \"" + query + "\"", x0 + w0 / 2f, gy + 40, 8, Text.MEDIUM, Theme.INK_SOFT);
        footer(x0, w0);
    }

    /** One line at the bottom: what the mouse is over, else how many mods are on. */
    private void footer(float x, float w) {
        String t = hint;
        boolean msg = System.currentTimeMillis() < noteUntil;
        if (msg) t = note;
        else if (t.isEmpty()) {
            int on = 0;
            for (Module m : SunClient.modules.all()) if (m.isEnabled()) on++;
            t = on + " of " + SunClient.modules.all().size() + " mods on";
        }
        Text.draw(Text.trim(t, w, 7, Text.MEDIUM), x, height - 14, 7, Text.MEDIUM, msg ? Theme.ACCENT : Theme.INK_SOFT);
    }

    private void card(final Module m, float x, float y, float w, float h) {
        Runnable toggle = new Runnable() { public void run() { m.toggle(); save(); } };
        Runnable opts = new Runnable() { public void run() { openSettings(m); } };
        boolean over = hit(x, y, w, h, toggle, opts);
        float f = fade("card" + m.getId(), over);
        boolean on = m.isEnabled();
        float a = fade("on" + m.getId(), on);
        Look.card(x, y, w, h, 9, a, f);
        com.sunclient.module.Impact.Level lvl = com.sunclient.module.Impact.module(m, quality());
        Shape.circle(x + 9, y + 9, 2, com.sunclient.module.Impact.color(lvl));
        int ink = RenderUtil.lerpColor(RenderUtil.lerpColor(0xFFA9AEB6, 0xFFFFFFFF, f), 0xFFFFF3EA, a);
        if (a > 0.02f) Shape.glow(x + w / 2f, y + 20, 7, 9, Theme.alpha(Look.lo(), Math.round(0x50 * a)));
        ModIcons.draw(m, x + w / 2f, y + 20, 9.5f, RenderUtil.lerpColor(ink, Look.soft(), a * 0.6f));
        Text.centered(Text.trim(m.getName(), w - 12, 8.5f, Text.SEMIBOLD), x + w / 2f, y + 35.5f, 8.5f, Text.SEMIBOLD, ink);
        if (over) hint = (m.problem() != null ? m.problem() : m.getDescription()) + "  ·  " + com.sunclient.module.Impact.label(lvl, quality());

        // bottom row: Options pill on the left, an on/off switch on the right
        float rowY = y + h - 21, bx = x + 6;
        boolean has = !m.getSettings().isEmpty();
        float ow = w - 12 - 28;
        boolean oo = has && hit(bx, rowY, ow, 15, opts, opts);
        float of = fade("opt" + m.getId(), oo);
        Look.secondary(bx, rowY, ow, 15, of);
        String at = inside(m);
        if (at != null) RenderUtil.roundedRect(bx, rowY, ow, 15, 7.5f, Theme.alpha(Theme.ACCENT, 0x40));
        Text.centered(at != null ? Text.trim(at, ow - 8, 6.5f, Text.SEMIBOLD) : has ? "Options" : "No options", bx + ow / 2f, rowY + (15 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, has ? Theme.INK : Theme.INK_FAINT);

        float tw = 22, th = 12, tx = x + w - 6 - tw, ty = rowY + 1.5f;
        boolean so = hit(tx - 2, rowY, tw + 4, 15, toggle, opts);
        float sf = fade("sw" + m.getId(), so);
        Look.toggle(tx, ty, tw, th, a, sf);
    }

    /** The crosshair at its real in-game size over a sky/grass backdrop and a dark one. */
    private void crosshairPreview(com.sunclient.module.mods.Crosshair c, float x, float y, float w, float h) {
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
        String at = page == 0 && open == null ? inside(m) : null;
        open = m;
        page = 0;
        scrollTarget = scroll = scrollMax = 0;
        ModuleSettings.marked = "";
        if (at != null) scrollTo(ModuleSettings.reveal(m, query.trim().toLowerCase()));
    }

    private void options(float x, float y, float w) {
        final Module m = open;
        boolean bo = hit(x, y, 64, 17, new Runnable() { public void run() { open = null; scrollTarget = scroll = 0; save(); } });
        float f = fade("allmods", bo);
        Icons.arrowLeft(x + 5, y + 8.5f, RenderUtil.lerpColor(Theme.INK_SOFT, 0xFFFFFFFF, f));
        Text.draw("All mods", x + 13, y + (17 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK_SOFT, 0xFFFFFFFF, f));
        y += 24;
        MenuStyle.box(x, y, w, 40, 6, 0x30000000, 0x24FFFFFF);
        ModIcons.draw(m, x + 22, y + 20, 9, 0xFFFFFFFF);
        float bw = 74, bx = x + w - bw - 10;
        Text.draw(m.getName(), x + 42, y + 9, 10.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        String wrong = m.problem();
        Text.draw(Text.trim(wrong != null ? wrong : m.getDescription(), bx - x - 50, 7, Text.REGULAR), x + 42, y + 24, 7, Text.REGULAR, wrong != null ? Theme.ACCENT : Theme.INK_SOFT);
        boolean on = m.isEnabled();
        boolean so = hit(bx, y + 11, bw, 18, new Runnable() { public void run() { m.toggle(); save(); } });
        RenderUtil.roundedRect(bx, y + 11, bw, 18, 4, on ? (so ? MenuStyle.ON_HI : MenuStyle.ON) : (so ? MenuStyle.OFF_HI : MenuStyle.OFF));
        Text.centered(on ? "ENABLED" : "DISABLED", bx + bw / 2f, y + 11 + (18 - Text.height(7)) / 2f, 7, Text.BOLD, 0xFFFFFFFF);
        y += 48;
        boolean xhair = m instanceof com.sunclient.module.mods.Crosshair;
        float viewH = height - y - PAD;
        clip(x, y, w, viewH);
        float cy = y - scroll;
        if (xhair) { crosshairPreview((com.sunclient.module.mods.Crosshair) m, x + 1, cy + 1, w - 2, 58); cy += 68; }
        float after = settings.draw(this, m, x + 4, cy, w - 8);
        unclip();
        scrollMax = Math.max(0, after + scroll - (y + viewH) + 8);
    }

    private void appearance(float x, float y, float w) {
        final com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        float viewTop = y - 2, viewH = height - PAD - viewTop;
        clip(x - 2, viewTop, w + 4, viewH);
        y -= scroll;
        y = lookOptions(x, y, w) + 16;
        Text.draw("Menu background", x, y, 11, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw("How Solar Mods and the HUD editor look. Changes show right away.", x, y + 16, 7, Text.REGULAR, Theme.INK_SOFT);
        y += 34;
        String[] about = {"The game shows through", "A nearly solid colour"};
        float gap = 8, cw = (w - gap) / 2f, ch = 62;
        for (int i = 0; i < 2; i++) {
            final String b = MenuStyle.BACKGROUNDS[i];
            float cx = x + i * (cw + gap);
            boolean sel = b.equals(s.menuBackground);
            boolean over = hit(cx, y, cw, ch, new Runnable() { public void run() { s.menuBackground = b; s.save(); } });
            float f = fade("bg" + i, over);
            MenuStyle.box(cx, y, cw, ch, 6, RenderUtil.lerpColor(0x30000000, 0x1EFFFFFF, f), sel ? Theme.ACCENT : RenderUtil.lerpColor(0x24FFFFFF, 0x58FFFFFF, f));
            // preview: a bit of sky and grass with a small panel on it
            float px = cx + 6, py = y + 6, pw = cw - 12, ph = 28;
            RenderUtil.gradient(px, py, pw, ph * 0.6f, 0xFF7FB0E8, 0xFFB8D4F0);
            RenderUtil.gradient(px, py + ph * 0.6f, pw, ph * 0.4f, 0xFF6E9A4E, 0xFF4F7536);
            MenuStyle.box(px + pw * 0.2f, py + 4, pw * 0.6f, ph - 8, 3, Theme.alpha(MenuStyle.rgb(), i == 0 ? Math.round(s.menuTranslucent * 2.55f) : Math.round(s.menuSolid * 2.55f)), 0x40FFFFFF);
            Text.draw(b, cx + 8, y + 37, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(about[i], cx + 8, y + 48, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            if (sel) Icons.check(cx + cw - 12, y + 47, Theme.ACCENT);
        }
        y += ch + 10;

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
            if (tx + tw > x + w) { tx = x + 80; y += 22; }
            boolean sel = t.equals(s.menuTint);
            boolean over = hit(tx, y, tw, 18, new Runnable() { public void run() { s.menuTint = t; s.save(); } });
            float f = fade("tint" + t, over);
            MenuStyle.box(tx, y, tw, 18, 4, RenderUtil.lerpColor(0x0CFFFFFF, Theme.SURFACE_HI, f), sel ? Theme.ACCENT : 0x24FFFFFF);
            RenderUtil.circle(tx + 10, y + 9, 4.2f, 0x90FFFFFF);
            RenderUtil.circle(tx + 10, y + 9, 3.6f, RenderUtil.lerpColor(0xFF000000 | MenuStyle.rgb(t), 0xFFFFFFFF, 0.14f));
            Text.draw(t, tx + 19, y + (18 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK_SOFT);
            tx += tw + 4;
        }
        y += 28;
        String[] tl = {"Liquid glass", "Sunrise intro", "Remember search", "Reopen last page"};
        String[] td = {"Panels bend and blur what's behind them", "The sun and clouds when Right Shift opens the logo screen",
                "Keeps the words you searched for", "Right Shift opens the page you left, as it was"};
        boolean[] on = {s.liquidGlass, s.sunIntro, s.rememberSearch, s.reopenMenu};
        float rw = (w - 8) / 2f;
        for (int i = 0; i < 4; i++) {
            final int k = i;
            float rx = x + (i % 2) * (rw + 8), ry = y + (i / 2) * 36;
            boolean ov = hit(rx, ry, rw, 30, new Runnable() { public void run() {
                if (k == 0) s.liquidGlass = !s.liquidGlass;
                else if (k == 1) s.sunIntro = !s.sunIntro;
                else if (k == 2) s.rememberSearch = !s.rememberSearch;
                else s.reopenMenu = !s.reopenMenu;
                s.save();
            } });
            float f = fade("look" + i, ov);
            MenuStyle.box(rx, ry, rw, 30, 5, RenderUtil.lerpColor(0x24000000, 0x1EFFFFFF, f), 0x24FFFFFF);
            Text.draw(tl[i], rx + 9, ry + 5, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(Text.trim(td[i], rw - 44, 6.5f, Text.REGULAR), rx + 9, ry + 17.5f, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            Theme.toggle(rx + rw - 27, ry + 10, on[i], fade("lookon" + i, on[i]));
        }
        y += 78;
        {
            float bw = 110;
            chip("resetlook", "RESET TO DEFAULT", x, y, bw, 18, false, Theme.ACCENT, new Runnable() { public void run() {
                s.menuBackground = "Translucent"; s.menuTint = "Graphite"; s.liquidGlass = s.sunIntro = s.rememberSearch = true; s.reopenMenu = false; s.menuTranslucent = 62; s.menuSolid = 92;
                s.lookScheme = "Sunset"; s.lookCorners = "Round"; s.lookButtons = "Pill"; s.lookToggles = "Switch"; s.lookCards = "Raised"; s.lookEdges = "Hairline"; s.glassBlur = "Soft"; s.lookSize = "Normal"; s.lookHeadings = "Sora"; s.save(); } });
        }
        unclip();
        scrollMax = Math.max(0, y + 24 + scroll - (viewTop + viewH));
    }

    private interface LookPick { void pick(String v); }

    /** Appearance → Look: a live sample, the colour scheme and the shape options. Returns the y below it. */
    private float lookOptions(float x, float y, float w) {
        final com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        Text.draw("Look", x, y, 11, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw("Colours and shapes of the Right Shift menu, Locker and Sunmarket.", x, y + 16, 7, Text.REGULAR, Theme.INK_SOFT);
        y += 32;

        // live sample: a mod card, its switch, and both buttons
        float sh = 70;
        Shape.box(x, y, w, sh, Look.r(10), 0x30000000, 0x18000000, 0.5f, 0x18FFFFFF);
        float cw = 92, cx = x + 10, cy = y + 8, ch = sh - 16;
        Look.card(cx, cy, cw, ch, 9, 1, 0);
        Shape.glow(cx + cw / 2f, cy + 16, 6, 8, Theme.alpha(Look.lo(), 0x50));
        RenderUtil.icon("telescope", cx + cw / 2f - 7, cy + 9, 14, Look.soft());
        Text.centered("Telescope", cx + cw / 2f, cy + 27, 7.5f, Text.SEMIBOLD, 0xFFFFF3EA);
        Look.toggle(cx + cw / 2f - 11, cy + ch - 15, 22, 12, 1, 0);
        Look.card(cx + cw + 8, cy, cw, ch, 9, 0, 0);
        RenderUtil.icon("fps", cx + cw + 8 + cw / 2f - 7, cy + 9, 14, 0xFFA9AEB6);
        Text.centered("FPS", cx + cw + 8 + cw / 2f, cy + 27, 7.5f, Text.SEMIBOLD, 0xFFA9AEB6);
        Look.toggle(cx + cw + 8 + cw / 2f - 11, cy + ch - 15, 22, 12, 0, 0);
        float bx = cx + cw * 2 + 24, by = y + sh / 2f - 22, pw = Math.min(90, x + w - 12 - bx);
        Look.primary(bx, by, pw, 20, 0);
        Text.centered("Equip", bx + pw / 2f, by + (20 - Text.height(8)) / 2f, 8, Text.SEMIBOLD, Look.ink());
        Look.secondary(bx, by + 25, pw, 20, 0);
        Text.centered("Preview", bx + pw / 2f, by + 25 + (20 - Text.height(8)) / 2f, 8, Text.SEMIBOLD, 0xFFFFF3EA);
        
        y += sh + 12;

        // colour scheme
        Text.draw("Colours", x, y + 5, 8, Text.SEMIBOLD, Theme.INK);
        float tx = x + 80, gap = 5, tw = (w - 80 - gap * 2) / 3f;
        for (int i = 0; i < Look.SCHEMES.length; i++) {
            final String name = Look.SCHEMES[i];
            int[] c = Look.scheme(name);
            float sx = tx + (i % 3) * (tw + gap);
            if (i == 3) y += 25;
            boolean sel = name.equals(s.lookScheme);
            boolean over = hit(sx, y, tw, 20, new Runnable() { public void run() { s.lookScheme = name; s.save(); } });
            float f = fade("scheme" + i, over);
            Shape.box(sx, y, tw, 20, Look.r(6), RenderUtil.lerpColor(0x10FFFFFF, 0x1EFFFFFF, f), 0x08FFFFFF, sel ? 1f : 0.5f, sel ? c[0] : 0x24FFFFFF);
            Shape.circle(sx + 10, y + 10, 4.5f, c[0], c[1], 0, 0);
            Text.draw(Text.trim(name, tw - 22, 7, Text.SEMIBOLD), sx + 18, y + (20 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK_SOFT);
        }
        y += 28;

        y = lookRow("Size", Look.SIZES, s.lookSize, x, y, w, new LookPick() { public void pick(String v) { s.lookSize = v; } });
        y = lookRow("Headings", Look.HEADINGS, s.lookHeadings, x, y, w, new LookPick() { public void pick(String v) { s.lookHeadings = v; } });
        y = lookRow("Corners", Look.CORNERS, s.lookCorners, x, y, w, new LookPick() { public void pick(String v) { s.lookCorners = v; } });
        y = lookRow("Buttons", Look.BUTTONS, s.lookButtons, x, y, w, new LookPick() { public void pick(String v) { s.lookButtons = v; } });
        y = lookRow("Switches", Look.TOGGLES, s.lookToggles, x, y, w, new LookPick() { public void pick(String v) { s.lookToggles = v; } });
        y = lookRow("Cards", Look.CARDS, s.lookCards, x, y, w, new LookPick() { public void pick(String v) { s.lookCards = v; } });
        y = lookRow("Edges", Look.EDGES, s.lookEdges, x, y, w, new LookPick() { public void pick(String v) { s.lookEdges = v; } });
        y = lookRow("Blur", Look.BLURS, s.liquidGlass ? s.glassBlur : "Off", x, y, w, new LookPick() { public void pick(String v) {
            s.liquidGlass = !v.equals("Off");
            if (s.liquidGlass) s.glassBlur = v; } });
        return y;
    }

    private float lookRow(String label, String[] options, String current, float x, float y, float w, final LookPick pick) {
        Text.draw(label, x, y + 4, 8, Text.SEMIBOLD, Theme.INK);
        float cx = x + 80;
        for (final String o : options) {
            float bw = Text.width(o, 7, Text.SEMIBOLD) + 20;
            boolean sel = o.equals(current);
            boolean over = hit(cx, y, bw, 17, new Runnable() { public void run() { pick.pick(o); com.sunclient.config.ClientSettings.get().save(); } });
            float f = fade("lr" + label + o, over);
            if (sel) Look.primary(cx, y, bw, 17, f); else Look.secondary(cx, y, bw, 17, f);
            Text.centered(o, cx + bw / 2f, y + (17 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? Look.ink() : 0xFFE4E7EB);
            cx += bw + 5;
        }
        return y + 24;
    }

    private void save() { SunClient.config.save(SunClient.modules); }

    @Override
    protected void keyTyped(char c, int key) {
        if (ModuleSettings.typed(c, key)) return;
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
        if (key == com.sunclient.util.Chords.now(SunClient.OPEN_MENU) && mc.theWorld != null) { mc.displayGuiScreen(null); return; }
        if (open != null || page != 0) return;
        if (key == Keyboard.KEY_BACK) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); }
        else if (c >= 32 && c < 127 && query.length() < 24) query += c;
        else return;
        scrollTarget = 0;
    }

    @Override
    public void onGuiClosed() {
        com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        s.menuQuery = s.rememberSearch ? query : "";
        s.menuChip = tab;
        s.menuMod = open != null ? open.getId() : "";
        s.save();
        save();
    }

}
