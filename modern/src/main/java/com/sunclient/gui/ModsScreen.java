package com.sunclient.gui;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import com.sunclient.config.Config;
import com.sunclient.module.HudModule;
import com.sunclient.module.Module;
import com.sunclient.module.Modules;
import com.sunclient.module.Presets;
import com.sunclient.module.Setting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Solar Mods (Right Shift): every mod as a card, its settings, the kits and Solar Settings. */
public final class ModsScreen extends SunScreen {
    private enum Tab { ALL("All mods"), HUD("HUD"), PVP("PvP"), VISUAL("Visual"), UTILITY("Utility"), KITS("Kits"), SETTINGS("Solar Settings");
        final String label; Tab(String l) { label = l; } }

    private Tab tab = Tab.ALL;
    private Module open;                 // settings of this mod are shown
    private float scroll, scrollTarget;
    private int contentHeight, viewHeight;
    private String toast;
    private long toastAt;

    public ModsScreen(Screen parent) { super("Solar Mods", parent); }

    // ------------------------------------------------------------------ frame

    @Override
    protected void draw(GuiGraphics g, int mx, int my, float partial) {
        float t = out(openT());
        // backdrop: the world (or the title scene) under a theme wash
        if (minecraft.level == null) Scenery.draw(g, width, height, 0.0f);
        g.fillGradient(0, 0, width, height, Draw.alpha(Theme.SCRIM, 0.85f * t), Draw.alpha(Theme.SCRIM, t));

        int pw = Math.min(width - 24, 600), ph = Math.min(height - 24, 340);
        int px = (width - pw) / 2, py = (height - ph) / 2 + Math.round((1 - t) * 10);
        Draw.shadow(g, px, py, pw, ph, 12, 14, Draw.alpha(0x60000000, t));
        Draw.round(g, px, py, pw, ph, 12, Draw.alpha(Theme.light ? 0xF2FBF8F4 : 0xF0101A3A, t));
        Draw.outline(g, px, py, pw, ph, 12, Theme.BORDER);

        // rail
        int rw = 122;
        Draw.round(g, px, py, rw, ph, 12, Theme.light ? 0x0D18212E : 0x26000000);
        logo(g, px + 14, py + 12, 16, Theme.ACCENT);
        Text.draw(g, "SUN CLIENT", Text.UI_BOLD, px + 36, py + 13, Theme.TEXT);
        Text.draw(g, "1.21.11  ·  " + SunClient.VERSION, Text.SMALL, px + 36, py + 23, Theme.MUTED);
        int ny = py + 44;
        // rows shrink to fit short windows (7 tabs, a divider and the Edit HUD button)
        int rowH = Math.max(14, Math.min(21, (ph - 44 - 9 - 32) / Tab.values().length));
        for (Tab tb : Tab.values()) {
            if (tb == Tab.KITS) { g.fill(px + 14, ny + 3, px + rw - 14, ny + 4, Theme.BORDER); ny += 7; }
            boolean sel = tb == tab && (open == null || tb != Tab.KITS && tb != Tab.SETTINGS);
            final Tab target = tb;
            int th = rowH - 2;
            float hv = region("tab:" + tb, px + 8, ny, rw - 16, th, () -> { tab = target; open = null; scrollTarget = 0; });
            float s = eased("tabsel:" + tb, sel);
            if (s > 0 || hv > 0) Draw.round(g, px + 8, ny, rw - 16, th, 6,
                    Draw.mix(Draw.alpha(Theme.TEXT, 0.06f * hv), Theme.light ? 0xFF18212E : Draw.alpha(Theme.ACCENT, 0.22f), s));
            int c = Draw.mix(Theme.TEXT_2, Theme.light ? 0xFFFFFFFF : Theme.ACCENT_TEXT, s);
            Text.draw(g, tb.label, Text.UI, px + 18, ny + (th - 8) / 2 + 1, c);
            if (tb.ordinal() <= Tab.UTILITY.ordinal()) {
                String n = String.valueOf(count(tb));
                Text.right(g, n, Text.SMALL, px + rw - 16, ny + (th - 7) / 2 + 1, Draw.alpha(c, 0.6f));
            }
            ny += rowH;
        }
        button(g, "hud", "Edit HUD", px + 12, py + ph - 28, rw - 24, 20, true,
                () -> minecraft.setScreen(new HudEditorScreen(this)));

        // content
        int cx = px + rw + 14, cy = py + 14, cw = pw - rw - 28, ch = ph - 28;
        if (open != null) settings(g, cx, cy, cw, ch);
        else if (tab == Tab.KITS) kits(g, cx, cy, cw, ch);
        else if (tab == Tab.SETTINGS) solarSettings(g, cx, cy, cw, ch);
        else grid(g, cx, cy, cw, ch);

        if (toast != null && System.currentTimeMillis() - toastAt < 2200) {
            float a = Math.min(1, (2200 - (System.currentTimeMillis() - toastAt)) / 300f);
            int tw = Text.width(toast, Text.UI) + 24;
            int tx = (width - tw) / 2, ty = py + ph - 30;
            Draw.round(g, tx, ty, tw, 20, 10, Draw.alpha(Theme.PRIMARY_BG, a));
            Text.centered(g, toast, Text.UI, width / 2, ty + 6, Draw.alpha(Theme.PRIMARY_FG, a));
        }
    }

    private int count(Tab tb) {
        int n = 0;
        for (Module m : Modules.all()) if (inTab(m, tb)) n++;
        return n;
    }

    private static boolean inTab(Module m, Tab tb) {
        switch (tb) {
            case HUD: return m.category == Module.Category.HUD;
            case PVP: return m.category == Module.Category.PVP;
            case VISUAL: return m.category == Module.Category.VISUAL;
            case UTILITY: return m.category == Module.Category.UTILITY;
            default: return true;
        }
    }

    private void say(String s) { toast = s; toastAt = System.currentTimeMillis(); }

    // ------------------------------------------------------------------ mod grid

    private void grid(GuiGraphics g, int x, int y, int w, int h) {
        Text.draw(g, tab.label, Text.DISPLAY, x, y + 1, Theme.TEXT);
        field(g, "search", x + w - 130, y, 130, 20, "Search mods…");
        String q = fieldText("search").toLowerCase(Locale.ROOT).trim();
        List<Module> list = new ArrayList<>();
        for (Module m : Modules.all()) {
            if (!inTab(m, tab)) continue;
            if (!q.isEmpty() && !(m.name.toLowerCase(Locale.ROOT).contains(q) || m.description.toLowerCase(Locale.ROOT).contains(q))) continue;
            list.add(m);
        }
        int top = y + 30, vh = h - 30;
        int cols = w >= 420 ? 3 : 2, gap = 8, cardW = (w - gap * (cols - 1)) / cols, cardH = 62;
        int rows = (list.size() + cols - 1) / cols;
        contentHeight = rows * (cardH + gap);
        viewHeight = vh;
        scroll += (scrollTarget - scroll) * Math.min(1, dt / 70f);
        g.enableScissor(x - 4, top, x + w + 4, top + vh);
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int cx = x + (i % cols) * (cardW + gap), cy = top + (i / cols) * (cardH + gap) - Math.round(scroll);
            if (cy + cardH < top || cy > top + vh) continue;
            card(g, m, cx, cy, cardW, cardH, i);
        }
        g.disableScissor();
        if (list.isEmpty()) Text.centered(g, "No mods match \"" + q + "\"", Text.UI, x + w / 2, top + 40, Theme.MUTED);
        scrollbar(g, x + w + 6, top, vh);
    }

    private void card(GuiGraphics g, Module m, int x, int y, int w, int h, int index) {
        float appear = out((System.currentTimeMillis() - opened - index * 18) / 240f);
        y += Math.round((1 - appear) * 8);
        float hv = region("card:" + m.id, x, y, w, h, () -> { open = m; scrollTarget = 0; scroll = 0; });
        float on = eased("on:" + m.id, m.on());
        Draw.shadow(g, x, y + 1, w, h, 8, 4, Draw.alpha(0x30000000, hv * appear));
        Draw.round(g, x, y, w, h, 8, Draw.alpha(Draw.mix(Theme.light ? 0xB0FFFFFF : 0x20FFFFFF, Theme.light ? 0xFFFFFFFF : 0x34FFFFFF, hv), appear));
        Draw.outline(g, x, y, w, h, 8, Draw.mix(Theme.BORDER, Draw.alpha(Theme.ACCENT, 0.7f), on * 0.6f));
        // a warm glow line on the left while switched on
        if (on > 0) Draw.round(g, x, y + 10, 2, h - 20, 1, Draw.alpha(Theme.ACCENT, on));
        Text.draw(g, Text.fit(m.name, Text.UI_BOLD, w - 52), Text.UI_BOLD, x + 10, y + 9, Theme.TEXT);
        toggle(g, "tg:" + m.id, x + w - 40, y + 7, m.on(), m::toggle);
        List<String> lines = wrap(m.description, Text.SMALL, w - 20, 2);
        for (int i = 0; i < lines.size(); i++) Text.draw(g, lines.get(i), Text.SMALL, x + 10, y + 26 + i * 9, Theme.MUTED);
        String chip = m.category.label + (m.tag.isEmpty() ? "" : "  ·  " + m.tag);
        Text.draw(g, Text.fit(chip, Text.SMALL, w - 60), Text.SMALL, x + 10, y + h - 13, Draw.alpha(Theme.ACCENT_TEXT, 0.9f));
        if (!m.settings.isEmpty()) Text.right(g, "Settings ›", Text.SMALL, x + w - 10, y + h - 13, Draw.mix(Theme.FAINT, Theme.TEXT, hv));
    }

    private void scrollbar(GuiGraphics g, int x, int y, int h) {
        if (contentHeight <= viewHeight) return;
        int bh = Math.max(20, h * viewHeight / contentHeight);
        int by = y + Math.round((h - bh) * (scroll / Math.max(1, contentHeight - viewHeight)));
        Draw.round(g, x, by, 3, bh, 1, Draw.alpha(Theme.TEXT, 0.25f));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        int max = Math.max(0, contentHeight - viewHeight);
        scrollTarget = (float) Math.max(0, Math.min(max, scrollTarget - sy * 24));
        return true;
    }

    // ------------------------------------------------------------------ one mod's settings

    private void settings(GuiGraphics g, int x, int y, int w, int h) {
        Module m = open;
        float hb = region("back", x, y, 70, 14, () -> open = null);
        Text.draw(g, "‹  " + tab.label, Text.UI, x, y + 3, Draw.mix(Theme.MUTED, Theme.TEXT, hb));
        Text.draw(g, m.name, Text.DISPLAY, x, y + 20, Theme.TEXT);
        toggle(g, "tg:" + m.id, x + w - 32, y + 22, m.on(), m::toggle);
        List<String> about = wrap(m.description, Text.UI, w - 50, 2);
        for (int i = 0; i < about.size(); i++) Text.draw(g, about.get(i), Text.UI, x, y + 42 + i * 10, Theme.MUTED);

        int top = y + 66, vh = h - 66;
        List<Setting<?>> rows = new ArrayList<>();
        for (Setting<?> s : m.settings) if (s.visible.getAsBoolean()) rows.add(s);
        int rowH = 26;
        int extra = m instanceof HudModule ? 30 : 0;
        contentHeight = rows.size() * rowH + extra + 30;
        viewHeight = vh;
        scroll += (scrollTarget - scroll) * Math.min(1, dt / 70f);
        g.enableScissor(x - 4, top, x + w + 4, top + vh);
        int ry = top - Math.round(scroll);
        for (Setting<?> s : rows) {
            row(g, m, s, x, ry, w, rowH);
            ry += rowH;
        }
        if (m instanceof HudModule) {
            HudModule hm = (HudModule) m;
            ry += 6;
            button(g, "edit:" + m.id, "Move in HUD editor", x, ry, 128, 20, false, () -> minecraft.setScreen(new HudEditorScreen(this)));
            button(g, "rst:" + m.id, "Reset", x + 136, ry, 60, 20, false, () -> { hm.resetSettings(); say("Reset " + m.name); });
        } else if (!rows.isEmpty()) {
            button(g, "rst:" + m.id, "Reset settings", x, ry + 6, 100, 20, false, () -> { m.resetSettings(); say("Reset " + m.name); });
        }
        g.disableScissor();
        scrollbar(g, x + w + 6, top, vh);
    }

    private void row(GuiGraphics g, Module m, Setting<?> s, int x, int y, int w, int h) {
        g.fill(x, y + h - 1, x + w, y + h, Theme.BORDER);
        Text.draw(g, s.name, Text.UI, x, y + 7, Theme.TEXT);
        if (!s.help.isEmpty()) Text.draw(g, Text.fit(s.help, Text.SMALL, w / 2 - 10), Text.SMALL, x, y + 17, Theme.FAINT);
        String id = m.id + "." + s.key;
        int right = x + w;
        if (s instanceof Setting.Bool) {
            Setting.Bool b = (Setting.Bool) s;
            toggle(g, "set:" + id, right - 30, y + 5, b.on(), b::toggle);
        } else if (s instanceof Setting.Num) {
            Setting.Num n = (Setting.Num) s;
            String v = n.display();
            Text.right(g, v, Text.UI_BOLD, right, y + 7, Theme.ACCENT_TEXT);
            int sw = Math.min(150, w / 2 - 40);
            slider(g, "set:" + id, right - 44 - sw, y + 10, sw, n.get(), n.min, n.max, n::set);
        } else if (s instanceof Setting.Choice) {
            Setting.Choice c = (Setting.Choice) s;
            if (c.options.length <= 4) {
                int segW = 0;
                for (String o : c.options) segW += Text.width(o, Text.SMALL) + 14;
                int sx = right - segW;
                Draw.round(g, sx - 2, y + 3, segW + 4, 18, 9, Theme.light ? 0x1418212E : 0x30000000);
                for (String o : c.options) {
                    int ow = Text.width(o, Text.SMALL) + 14;
                    boolean sel = c.is(o);
                    float hv = region("set:" + id + ":" + o, sx, y + 5, ow, 14, () -> c.set(o));
                    if (sel) Draw.round(g, sx, y + 5, ow, 14, 7, Theme.light ? 0xFF18212E : Theme.ACCENT);
                    Text.centered(g, o, Text.SMALL, sx + ow / 2, y + 9, sel ? (Theme.light ? 0xFFFFFFFF : 0xFF0C1630) : Draw.mix(Theme.MUTED, Theme.TEXT, hv));
                    sx += ow;
                }
            } else {
                String v = c.get();
                int vw = Math.max(80, Text.width(v, Text.UI) + 40);
                float hl = region("set:" + id + ":l", right - vw, y + 4, 16, 16, () -> c.cycle(-1));
                float hr = region("set:" + id + ":r", right - 16, y + 4, 16, 16, () -> c.cycle(1));
                Draw.round(g, right - vw, y + 4, vw, 16, 8, Theme.light ? 0x1418212E : 0x30000000);
                Text.draw(g, "‹", Text.UI_BOLD, right - vw + 6, y + 8, Draw.mix(Theme.MUTED, Theme.ACCENT, hl));
                Text.draw(g, "›", Text.UI_BOLD, right - 11, y + 8, Draw.mix(Theme.MUTED, Theme.ACCENT, hr));
                Text.centered(g, v, Text.UI, right - vw / 2, y + 8, Theme.TEXT);
            }
        } else if (s instanceof Setting.Color) {
            colorRow(g, (Setting.Color) s, "set:" + id, right, y);
        } else if (s instanceof Setting.Text) {
            Setting.Text tx = (Setting.Text) s;
            String fid = "text:" + id;
            if (!fields.containsKey(fid)) setField(fid, tx.get());
            field(g, fid, right - Math.min(220, w / 2 + 20), y + 3, Math.min(220, w / 2 + 20), 18, s.name);
            if (!fid.equals(focused) && !fieldText(fid).equals(tx.get())) tx.set(fieldText(fid));
        }
    }

    private static final int[] SWATCHES = {0xFFFFFFFF, 0xFF18212E, 0xFFFFB347, 0xFFFF6A3D, 0xFFFF453A, 0xFFFF5E7E,
            0xFFD96CFF, 0xFF7A5CFF, 0xFF5AC8FA, 0xFF34C759, 0xFFFFD60A, 0xFF000000};

    private void colorRow(GuiGraphics g, Setting.Color c, String id, int right, int y) {
        int alpha = c.get() >>> 24;
        int sx = right - SWATCHES.length * 12 - 64;
        for (int i = 0; i < SWATCHES.length; i++) {
            final int rgb = SWATCHES[i] & 0xFFFFFF;
            int bx = sx + i * 12;
            boolean sel = !c.chroma && (c.get() & 0xFFFFFF) == rgb;
            float hv = region(id + ":" + i, bx, y + 6, 10, 10, () -> { c.chroma = false; c.set((alpha << 24) | rgb); });
            if (sel) Draw.round(g, bx - 1, y + 5, 12, 12, 6, Theme.ACCENT);
            Draw.round(g, bx, y + 6 - Math.round(hv), 10, 10, 5, 0xFF000000 | rgb);
        }
        // chroma
        float hc = region(id + ":chroma", right - 60, y + 6, 10, 10, () -> { c.chroma = !c.chroma; Config.dirty(); });
        if (c.chroma) Draw.round(g, right - 61, y + 5, 12, 12, 6, Theme.ACCENT);
        Draw.round(g, right - 60, y + 6 - Math.round(hc), 10, 10, 5, Draw.chroma(0, 255));
        // opacity
        slider(g, id + ":a", right - 44, y + 10, 40, alpha, 0, 255, v -> c.set(((int) Math.round(v) << 24) | (c.get() & 0xFFFFFF)));
    }

    // ------------------------------------------------------------------ kits

    private void kits(GuiGraphics g, int x, int y, int w, int h) {
        Text.draw(g, "Kits", Text.DISPLAY, x, y + 1, Theme.TEXT);
        Text.draw(g, "Ready-made mods and HUD layouts for how you play. You can change everything after.", Text.UI, x, y + 22, Theme.MUTED);
        int top = y + 38, vh = h - 38;
        int cols = w >= 420 ? 3 : 2, gap = 8, cw = (w - gap * (cols - 1)) / cols, chh = 92;
        List<Presets.Kit> list = Presets.ALL;
        contentHeight = ((list.size() + cols - 1) / cols) * (chh + gap);
        viewHeight = vh;
        scroll += (scrollTarget - scroll) * Math.min(1, dt / 70f);
        g.enableScissor(x - 4, top, x + w + 4, top + vh);
        for (int i = 0; i < list.size(); i++) {
            Presets.Kit k = list.get(i);
            int kx = x + (i % cols) * (cw + gap), ky = top + (i / cols) * (chh + gap) - Math.round(scroll);
            boolean active = k.name.equals(Config.preset);
            float hv = region("kit:" + k.name, kx, ky, cw, chh, () -> {
                Presets.apply(k.name);
                say(k.name + " kit is on");
            });
            Draw.shadow(g, kx, ky + 1, cw, chh, 9, 5, Draw.alpha(0x40000000, hv));
            Draw.round(g, kx, ky, cw, chh, 9, Theme.light ? 0xD0FFFFFF : 0x24FFFFFF);
            // gradient band
            // gradient band: rounded top corners, square bottom
            Draw.round(g, kx, ky, 18, 18, 9, k.a);
            Draw.round(g, kx + cw - 18, ky, 18, 18, 9, k.b);
            Draw.hgradient(g, kx + 9, ky, cw - 18, 9, Draw.mix(k.a, k.b, 9f / cw), Draw.mix(k.a, k.b, 1 - 9f / cw));
            Draw.hgradient(g, kx, ky + 9, cw, 21, k.a, k.b);
            Draw.gradient(g, kx, ky + 18, cw, 12, 0x00000000, Theme.light ? 0x30FFFFFF : 0x30000000);
            Text.draw(g, k.name, Text.UI_BOLD, kx + 10, ky + 8, 0xFFFFFFFF);
            Text.draw(g, k.tagline, Text.SMALL, kx + 10, ky + 18, 0xE0FFFFFF);
            if (active) Text.right(g, "● Active", Text.SMALL, kx + cw - 10, ky + 9, 0xFFFFFFFF);
            List<String> lines = wrap(k.about, Text.SMALL, cw - 20, 3);
            for (int j = 0; j < lines.size(); j++) Text.draw(g, lines.get(j), Text.SMALL, kx + 10, ky + 36 + j * 9, Theme.TEXT_2);
            int chx = kx + 10;
            for (String c : k.chips) {
                int chw = Text.width(c, Text.SMALL) + 10;
                if (chx + chw > kx + cw - 8) break;
                Draw.round(g, chx, ky + chh - 17, chw, 11, 5, Draw.alpha(k.a, 0.22f));
                Text.draw(g, c, Text.SMALL, chx + 5, ky + chh - 15, Theme.TEXT);
                chx += chw + 4;
            }
            Draw.outline(g, kx, ky, cw, chh, 9, active ? Theme.ACCENT : Draw.mix(Theme.BORDER, Theme.BORDER_STRONG, hv));
        }
        g.disableScissor();
        scrollbar(g, x + w + 6, top, vh);
    }

    // ------------------------------------------------------------------ Solar Settings

    private void solarSettings(GuiGraphics g, int x, int y, int w, int h) {
        ClientSettings cs = ClientSettings.get();
        Text.draw(g, "Solar Settings", Text.DISPLAY, x, y + 1, Theme.TEXT);
        int ry = y + 30;
        ry = segRow(g, "Look", "Auto follows macOS light / dark.", new String[]{"Auto", "Sunrise", "Sunset"}, cs.theme, v -> { cs.theme = v; Theme.refresh(); }, x, ry, w);
        ry = segRow(g, "HUD font", "Minecraft's pixel font or Inter.", new String[]{"Minecraft", "Inter"}, cs.hudFont, v -> cs.hudFont = v, x, ry, w);
        ry = segRow(g, "HUD corners", "Square like most PvP HUDs, or rounded.", new String[]{"Square", "Soft", "Round"},
                cs.hudRadius == 0 ? "Square" : cs.hudRadius <= 3 ? "Soft" : "Round", v -> cs.hudRadius = v.equals("Square") ? 0 : v.equals("Soft") ? 3 : 6, x, ry, w);
        ry = boolRow(g, "Sun Client title screen", "The Cherry Grove menu instead of the vanilla one.", cs.titleScreen, () -> cs.titleScreen = !cs.titleScreen, x, ry, w);
        ry = boolRow(g, "Retina (sharper, lower FPS)", "Renders at your screen's full 2x resolution. Applies after a restart.", cs.retina,
                () -> { cs.retina = !cs.retina; cs.syncRetina(); say("Restart Minecraft to apply Retina"); }, x, ry, w);
        ry = boolRow(g, "Click sounds", "A soft click in Sun Client menus.", cs.clickSounds, () -> cs.clickSounds = !cs.clickSounds, x, ry, w);
        ry = boolRow(g, "FPS in window title", "Handy for benchmarks.", cs.fpsInTitle, () -> cs.fpsInTitle = !cs.fpsInTitle, x, ry, w);
        button(g, "mcopts", "Minecraft options", x, ry + 8, 120, 20, false, () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)));
        Config.dirty();
    }

    private int boolRow(GuiGraphics g, String name, String help, boolean on, Runnable flip, int x, int y, int w) {
        g.fill(x, y + 25, x + w, y + 26, Theme.BORDER);
        Text.draw(g, name, Text.UI, x, y + 4, Theme.TEXT);
        Text.draw(g, help, Text.SMALL, x, y + 14, Theme.FAINT);
        toggle(g, "cs:" + name, x + w - 30, y + 5, on, flip);
        return y + 27;
    }

    private int segRow(GuiGraphics g, String name, String help, String[] opts, String cur, java.util.function.Consumer<String> set, int x, int y, int w) {
        g.fill(x, y + 25, x + w, y + 26, Theme.BORDER);
        Text.draw(g, name, Text.UI, x, y + 4, Theme.TEXT);
        Text.draw(g, help, Text.SMALL, x, y + 14, Theme.FAINT);
        int segW = 0;
        for (String o : opts) segW += Text.width(o, Text.SMALL) + 14;
        int sx = x + w - segW;
        Draw.round(g, sx - 2, y + 3, segW + 4, 18, 9, Theme.light ? 0x1418212E : 0x30000000);
        for (String o : opts) {
            int ow = Text.width(o, Text.SMALL) + 14;
            boolean sel = o.equals(cur);
            float hv = region("cs:" + name + ":" + o, sx, y + 5, ow, 14, () -> { set.accept(o); Config.dirty(); });
            if (sel) Draw.round(g, sx, y + 5, ow, 14, 7, Theme.light ? 0xFF18212E : Theme.ACCENT);
            Text.centered(g, o, Text.SMALL, sx + ow / 2, y + 9, sel ? (Theme.light ? 0xFFFFFFFF : 0xFF0C1630) : Draw.mix(Theme.MUTED, Theme.TEXT, hv));
            sx += ow;
        }
        return y + 27;
    }

    // ------------------------------------------------------------------ helpers

    static List<String> wrap(String text, net.minecraft.network.chat.FontDescription f, int width, int maxLines) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String tryLine = line.length() == 0 ? word : line + " " + word;
            if (Text.width(tryLine, f) > width && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
                if (out.size() == maxLines) break;
            } else line = new StringBuilder(tryLine);
        }
        if (out.size() < maxLines && line.length() > 0) out.add(line.toString());
        if (out.size() == maxLines) out.set(maxLines - 1, Text.fit(out.get(maxLines - 1), f, width));
        return out;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        if (focused == null && SunClient.MENU.matches(e)) { onClose(); return true; }
        if (focused == null && e.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && open != null) { open = null; return true; }
        return super.keyPressed(e);
    }

    @Override public void removed() { Config.save(); }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        if (minecraft.level != null) super.renderBackground(g, mx, my, partial);
    }
}
