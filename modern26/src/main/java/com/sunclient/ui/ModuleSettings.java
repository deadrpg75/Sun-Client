package com.sunclient.ui;

import net.minecraft.client.gui.screens.Screen;
import com.sunclient.module.HudModule;
import com.sunclient.module.Module;
import com.sunclient.module.Modules;
import com.sunclient.module.Setting;
import com.sunclient.config.ClientSettings;


/** Draws a module's settings as rows inside a {@link SunScreen}: switches, sliders, chips, swatches, buttons. */
final class ModuleSettings {
    private Setting.Num dragging;
    private static final int[] PALETTE = {0xFFFFFFFF, 0xFF8A7CFF, 0xFF5AC8FA, 0xFF34C759, 0xFFFFD60A,
            0xFFFF9F0A, 0xFFFF453A, 0xFFFF6FB5, 0xFFAAAAAA, 0xFF000000};
    private float dragX, dragW;

    static final float ROW = 26;

    /** Height the rows for {@code m} need. */
    static float height(Module m) {
        float h = 0;
        boolean style = false;
        for (Object item : items(m)) {
            if (item instanceof com.sunclient.module.Section) { h += SECTION; continue; }
            Setting<?> s = (Setting<?>) item;
            float rh = rowHeight(s);
            if (rh > 0 && !style && isStyle(m, s)) { h += HEADING; style = true; }
            h += rh;
        }
        return h;
    }

    /** Height of the "STYLE" heading above the rows every HUD element shares. */
    static final float HEADING = 22;
    private static final java.util.Set<String> STYLE = new java.util.HashSet<>(java.util.Arrays.asList(
            "scale", "opacity", "style", "text_colour", "background", "text_shadow"));

    private static boolean isStyle(Module m, Setting<?> s) { return m instanceof HudModule && STYLE.contains(s.key); }

    /** The same order for every mod: the text, what the mod does, its keys, then the look. */
    private static java.util.List<Setting<?>> ordered(Module m) {
        java.util.List<Setting<?>> out = new java.util.ArrayList<>(m.getSettings());
        out.sort(java.util.Comparator.comparingInt(s -> isStyle(m, s) ? 3 : s instanceof Setting.Key ? 2
                : m instanceof com.sunclient.module.TextHud && s == ((com.sunclient.module.TextHud) m).wording ? 0 : 1));
        return out;
    }

    private static float rowHeight(Setting<?> s) {
        if (!s.visible.getAsBoolean()) return 0;
        if (s instanceof Setting.Text) return ROW;
        return s instanceof Setting.Color ? ROW + 14 : ROW;
    }

    /** Height of a section's line, with the gap below it. */
    static final float SECTION = 28;

    /** What the page shows, top to bottom: options, or folding sections with the options of the open ones. */
    private static java.util.List<Object> items(Module m) {
        java.util.List<Object> out = new java.util.ArrayList<Object>(ordered(m));
        if (m.sections.isEmpty()) return out;
        for (com.sunclient.module.Section s : m.sections) { out.removeAll(s.rows); out.remove(s.master); }
        for (com.sunclient.module.Section s : m.sections) {
            if (!s.visible.getAsBoolean()) continue;
            out.add(s);
            if (com.sunclient.config.ClientSettings.get().sectionOpen(s.key(m))) out.addAll(s.rows);
        }
        return out;
    }

    /** A section's line: click it to fold it open or shut; its own switch sits on the right. */
    private float drawSection(SunScreen sc, Module m, final com.sunclient.module.Section s, float x, float y, float w) {
        final String key = s.key(m);
        int count = 0;
        for (Setting<?> r : s.rows) if (rowHeight(r) > 0) count++;
        boolean can = count > 0, open = can && com.sunclient.config.ClientSettings.get().sectionOpen(key);
        float h = SECTION - 5;
        boolean over = sc.hit(x, y, w, h, can ? new Runnable() { public void run() {
            com.sunclient.config.ClientSettings.get().foldSection(key); } } : null);
        float f = sc.fade("sec" + key, over && can), t = sc.fade("fold" + key, open);
        MenuStyle.box(x, y, w, h, 5, RenderUtil.lerpColor(0x14FFFFFF, 0x2AFFFFFF, Math.max(f, t * 0.6f)), RenderUtil.lerpColor(0x1CFFFFFF, 0x40FFFFFF, f));
        if (can) {      // the arrow turns from right to down
            double a = Math.toRadians(90 * t);
            float c = (float) Math.cos(a), n = (float) Math.sin(a), cx = x + 11, cy = y + h / 2f;
            float[] p = {-1.5f, -3, 1.5f, 0, -1.5f, 3}, q = new float[6];
            for (int i = 0; i < 6; i += 2) { q[i] = cx + p[i] * c - p[i + 1] * n; q[i + 1] = cy + p[i] * n + p[i + 1] * c; }
            RenderUtil.poly(q, false, 1.2f, Theme.INK);
        }
        Text.draw(s.title, x + 20, y + (h - Text.height(8.5f)) / 2f, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        float right = x + w - 9;
        if (s.master != null) {
            sc.hit(right - 24, y + 2, 30, h - 4, new Runnable() { public void run() { s.master.toggle(); } });
            Theme.toggle(right - 18, y + (h - 10) / 2f, s.master.on(), sc.fade("b" + m.getId() + s.master.getId(), s.master.on()));
            right -= 28;
        }
        if (can && !open) Text.right(count == 1 ? "1 option" : count + " options", right, y + (h - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.INK_FAINT);
        return SECTION;
    }

    /** Draws the rows from y; returns the y after the last row. */
    float draw(final SunScreen sc, Module m, float x, float y, float w) {
        if (dragging != null) {
            if (!sc.mouseDown) dragging = null;
            else dragging.setFraction(Math.max(0, Math.min(1, (sc.mx - dragX) / dragW)));
        }
        boolean style = false;
        for (Object item : items(m)) {
            if (item instanceof com.sunclient.module.Section) { y += drawSection(sc, m, (com.sunclient.module.Section) item, x, y, w); continue; }
            final Setting<?> s = (Setting<?>) item;
            float rh = rowHeight(s);
            if (rh == 0) continue;
            if (!style && isStyle(m, s)) {
                style = true;
                Text.draw("STYLE", x + 9, y + 9, 6.5f, Text.SEMIBOLD, Theme.INK_FAINT);
                RenderUtil.rect(x, y + HEADING - 0.5f, w, 0.5f, Theme.alpha(Theme.LINE, 0x90));
                y += HEADING;
            }
            RenderUtil.rect(x, y + rh - 0.5f, w, 0.5f, Theme.alpha(Theme.LINE, 0x90));
            if (Impact.rated(s)) {
                int ic = Impact.color(Impact.setting(m, s, ModMenuScreen.quality()));
                RenderUtil.circle(x + 2.5f, y + 9.5f, 2.3f, ic);
            }
            Text.draw(s.getName(), x + 9, y + 5, 8, Text.SEMIBOLD, Theme.INK);
            float right = x + w;
            if (s instanceof Setting.Bool) {
                final Setting.Bool b = (Setting.Bool) s;
                sc.hit(right - 24, y + 2, 26, 18, new Runnable() { public void run() { b.toggle(); } });
                Theme.toggle(right - 18, y + 5, b.on(), sc.fade("b" + m.getId() + b.getId(), b.on()));
            } else if (s instanceof Setting.Num) {
                final Setting.Num n = (Setting.Num) s;
                float sw = Math.min(110, w * 0.45f), sx = right - sw - 34;
                final float fx = sx, fw = sw;
                sc.hit(sx - 4, y + 1, sw + 8, 18, new Runnable() { public void run() { dragging = n; dragX = fx; dragW = fw; } });
                float f = (float) n.fraction();
                RenderUtil.roundedRect(sx, y + 9, sw, 2, 1, Theme.LINE);
                RenderUtil.roundedRect(sx, y + 9, sw * f, 2, 1, Theme.ACCENT);
                RenderUtil.circle(sx + sw * f, y + 10, 4, Theme.SURFACE_HI);
                RenderUtil.circle(sx + sw * f, y + 10, 3, Theme.ACCENT);
                Text.right(n.display(), right, y + 5, 7.5f, Text.SEMIBOLD, Theme.INK);
            } else if (s instanceof Setting.Choice) {
                final Setting.Choice mode = (Setting.Choice) s;
                float vw = Math.max(50, Text.width(mode.get(), 7.5f, Text.SEMIBOLD) + 30), vx = right - vw;
                RenderUtil.roundedRect(vx, y + 3, vw, 15, 7.5f, Theme.SURFACE_LO);
                boolean l = sc.hit(vx, y + 3, 14, 15, new Runnable() { public void run() { mode.cycle(-1); } });
                boolean r = sc.hit(vx + vw - 14, y + 3, 14, 15, new Runnable() { public void run() { mode.cycle(1); } });
                Icons.chevronLeft(vx + 7, y + 10.5f, l ? Theme.ACCENT : Theme.INK_SOFT);
                Icons.chevronRight(vx + vw - 7, y + 10.5f, r ? Theme.ACCENT : Theme.INK_SOFT);
                Text.centered(mode.get(), vx + vw / 2f, y + 3 + (15 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK);
            } else if (s instanceof Setting.Color) {
                final Setting.Color c = (Setting.Color) s;
                float sx = x;
                for (final int col : PALETTE) {
                    boolean sel = (col & 0xFFFFFF) == (c.argb() & 0xFFFFFF);
                    boolean over = sc.hit(sx, y + 18, 14, 14, new Runnable() {
                        public void run() {
                            int alpha = c.argb() & 0xFF000000;
                            c.set((col & 0xFFFFFF) | (alpha == 0 ? 0xFF000000 : alpha));
                        } });
                    if (sel || over) RenderUtil.circle(sx + 7, y + 25, 7, sel ? Theme.ACCENT : Theme.LINE);
                    RenderUtil.circle(sx + 7, y + 25, 5.2f, Theme.SURFACE);
                    RenderUtil.circle(sx + 7, y + 25, 4.6f, col | 0xFF000000);
                    sx += 17;
                }
            } else if (s instanceof Setting.Key) {
                KeyCapture.draw(sc, (Setting.Key) s, right, y + 3);
            } else if (s instanceof Setting.Text) {
                final Setting.Text t = (Setting.Text) s;
                float fw = Math.min(160, w * 0.6f), fx = right - fw;
                final boolean focused = sc.editing == t;
                if (!t.get().equals(t.def)) {
                    float rw = Text.width("Reset", 7, Text.SEMIBOLD) + 14;
                    sc.button("treset" + m.getId() + t.key, "Reset", fx - rw - 5, y + 3, rw, 15, false, new Runnable() { public void run() { t.reset(); } });
                }
                sc.hit(fx, y + 3, fw, 15, new Runnable() { public void run() { sc.editing = t; } });
                RenderUtil.roundedRect(fx, y + 3, fw, 15, 7.5f, focused ? Theme.SURFACE_HI : Theme.SURFACE_LO);
                String shown = Text.trim(t.get(), fw - 14, 7, Text.MEDIUM);
                float tw = Text.draw(shown, fx + 7, y + 3 + (15 - Text.height(7)) / 2f, 7, Text.MEDIUM, Theme.INK);
                if (focused && (System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(fx + 8 + tw, y + 6, 0.8f, 9, Theme.ACCENT);
            }
            y += rh;
        }
        if (m instanceof HudModule) {
            final HudModule h = (HudModule) m;
            float bw = Text.width("Reset position", 7.5f, Text.SEMIBOLD) + 20;
            sc.button("reset" + m.getId(), "Reset position", x + w - bw, y + 6, bw, 15, false, new Runnable() { public void run() { h.resetPosition(); } });
            y += 26;
        }
        return y;
    }
}
