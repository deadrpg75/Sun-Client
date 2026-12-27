package com.sunclient.gui;

import com.sunclient.module.HudModule;
import com.sunclient.module.Module;
import com.sunclient.module.setting.ActionSetting;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import com.sunclient.module.setting.Setting;
import com.sunclient.module.setting.TemplateSetting;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Draws a module's settings as rows inside a {@link SunScreen}: switches, sliders, chips, swatches, buttons. */
final class ModuleSettings {
    private NumberSetting dragging;
    private float dragX, dragW;

    static final float ROW = 26;
    /** Height of a text-box row: the label line plus the box. */
    static final float TEMPLATE_ROW = 50;

    /** The wording box being typed into, if any (one at a time, across every screen). */
    private static TemplateSetting focused;
    private static boolean mouseDown;
    private static int blink;

    /** Height the rows for {@code m} need. */
    static float height(Module m) {
        float h = 0;
        for (Object item : items(m)) {
            if (item instanceof com.sunclient.module.Section) { h += sectionHeight((com.sunclient.module.Section) item); continue; }
            Setting<?> s = (Setting<?>) item;
            h += rowHeight(s);
        }
        return h;
    }

    // ------------------------------------------------------------------ search

    /** Every word of {@code words} (lower case) is somewhere in {@code text}. */
    static boolean has(String text, String words) {
        if (text == null) return false;
        String t = text.toLowerCase(java.util.Locale.ROOT);
        for (String w : words.trim().split("\\s+")) if (!t.contains(w)) return false;
        return true;
    }

    private static boolean marks(String group, Setting<?> s, String words) {
        return !words.isEmpty() && (has(s.getName(), words) || (group != null && has(group + " " + s.getName(), words)));
    }

    /** The first option of {@code m} the words fit (a group's title counts for the group), or null. */
    static String find(Module m, String words) {
        for (com.sunclient.module.Section g : m.page()) {
            if (g.title != null && has(g.title, words)) return g.title;
            for (Setting<?> s : g.rows) {
                if (s instanceof com.sunclient.module.setting.TextSetting && !(s instanceof TemplateSetting)) continue;   // saved data
                if (marks(g.title, s, words)) return s.getName();
            }
        }
        return null;
    }

    /** The words the options page was opened with: options that fit them are tinted. */
    static String marked = "";

    /** Opens the groups the words are in and returns how far down the first hit is. */
    static float reveal(Module m, String words) {
        marked = words;
        for (com.sunclient.module.Section g : m.page()) {
            boolean in = g.title != null && has(g.title, words);
            for (Setting<?> s : g.rows) in |= marks(g.title, s, words);
            if (in && !g.open(m)) com.sunclient.config.ClientSettings.get().foldSection(g.key(m));
        }
        float y = 0;
        String group = null;
        for (Object item : items(m)) {
            if (item instanceof com.sunclient.module.Section) {
                com.sunclient.module.Section g = (com.sunclient.module.Section) item;
                group = g.title;
                if (group != null && has(group, words)) return Math.max(0, y - 6);
                y += sectionHeight(g);
                continue;
            }
            Setting<?> s = (Setting<?>) item;
            float h = rowHeight(s);
            if (h > 0 && marks(group, s, words)) return Math.max(0, y - 30);
            y += h;
        }
        return 0;
    }

    /** Height of the line above the main options. */
    static final float HEADING = 22;

    private static float rowHeight(Setting<?> s) {
        if (!s.visible.getAsBoolean()) return 0;
        if (s instanceof TemplateSetting) return TEMPLATE_ROW;
        if (s instanceof com.sunclient.module.setting.TextSetting) return 0;   // saved data, not a control
        return s instanceof ColorSetting ? ROW + 14 : ROW;
    }

    /** Feeds a typed key to the wording box being edited. Returns true when the box took it. */
    static boolean typed(char c, int key) {
        TemplateSetting t = focused;
        if (t == null) return false;
        if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) { focused = null; return true; }
        String text = t.get();
        if (key == Keyboard.KEY_BACK) { if (!text.isEmpty()) text = text.substring(0, text.length() - 1); }
        else if (c >= 32 && c != 127 && text.length() < 160) text += c;
        t.set(text);
        blink = 0;
        return true;
    }

    /** The wording box: a label, a Reset button, and a text field with its [token] hints. */
    private float drawTemplate(SunScreen sc, final TemplateSetting t, Module m, float x, float y, float w, boolean pressed) {
        Text.draw("Text", x + 9, y + 5, 8, Text.SEMIBOLD, Theme.INK);
        float right = x + w;
        float bw = Text.width("Reset", 7.5f, Text.SEMIBOLD) + 20;
        sc.button("tplreset" + m.getId(), "Reset", right - bw, y + 3, bw, 15, false, new Runnable() { public void run() { t.reset(); } });
        float fx = x + 9, fy = y + 20, fw = w - 18, fh = 17;
        boolean over = sc.mx >= fx && sc.mx < fx + fw && sc.my >= fy && sc.my < fy + fh;
        if (pressed && focused == t && !over) focused = null;
        if (pressed && over) { focused = t; blink = 0; }
        boolean on = focused == t;
        RenderUtil.roundedRect(fx, fy, fw, fh, 6, Theme.alpha(Theme.INK, on ? 0x1C : 0x10));
        if (on) RenderUtil.outline(fx, fy, fw, fh, 0.8f, Theme.alpha(Theme.ACCENT, 0xFF));
        String shown = Text.trim(t.get(), fw - 16, 7.5f, Text.MEDIUM);
        float ty = fy + (fh - Text.height(7.5f)) / 2f;
        float tw = Text.draw(shown, fx + 7, ty, 7.5f, Text.MEDIUM, Theme.INK_STRONG);
        if (on && (blink++ / 24) % 2 == 0) RenderUtil.rect(fx + 7 + tw + 0.5f, ty, 0.75f, Text.height(7.5f), Theme.INK_STRONG);
        Text.draw("use [value] for the number", fx + 7, fy + fh + 3, 6.5f, Text.REGULAR, Theme.INK_FAINT);
        return TEMPLATE_ROW;
    }

    /** Height of a section's line, with the gap below it. */
    static final float SECTION = 28;

    /** What the page shows, top to bottom: the main options, then the folding groups with the options of the open ones. */
    private static java.util.List<Object> items(Module m) {
        java.util.List<Object> out = new java.util.ArrayList<Object>();
        for (com.sunclient.module.Section s : m.page()) {
            if (!s.visible.getAsBoolean() || (s.master == null && options(s) == 0)) continue;
            out.add(s);
            if (s.open(m)) out.addAll(s.rows);
        }
        return out;
    }

    private static int options(com.sunclient.module.Section s) {
        int n = 0;
        for (Setting<?> r : s.rows) if (rowHeight(r) > 0) n++;
        return n;
    }

    private static float sectionHeight(com.sunclient.module.Section s) { return s.title == null ? HEADING : SECTION; }

    /** The Reset that was clicked once and waits for the second click. */
    private static com.sunclient.module.Section sure;
    private static long sureAt;

    /** "Reset" at the right end of a group's line; the second click does it. Returns the x left of it. */
    private float reset(SunScreen sc, Module m, final com.sunclient.module.Section s, float right, float y, float h) {
        if (!s.canReset()) return right;
        if (sure == s && System.currentTimeMillis() - sureAt > 3000) sure = null;
        final boolean asked = sure == s, same = s.isDefault();
        String label = asked ? "Sure?" : "Reset";
        float w = Text.width("Reset", 6.5f, Text.SEMIBOLD) + 14, bh = 13, by = y + (h - bh) / 2f, bx = right - w;
        boolean over = sc.hit(bx, by, w, bh, new Runnable() { public void run() {
            if (same) return;
            if (asked) { sure = null; s.reset(); } else { sure = s; sureAt = System.currentTimeMillis(); }
        } });
        float f = sc.fade("rst" + m.getId() + s.title, (over && !same) || asked);
        if (f > 0.01f) RenderUtil.roundedRect(bx, by, w, bh, 5, Theme.alpha(Theme.ACCENT, Math.round((asked ? 0xB0 : 0x50) * f)));
        Text.centered(label, bx + w / 2f, by + (bh - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, same ? Theme.alpha(Theme.INK_FAINT, 0x70) : asked ? 0xFFFFFFFF : Theme.INK);
        return bx - 6;
    }

    /** Points right (t = 0) or down (t = 1). */
    private static void arrow(float cx, float cy, float t, int color) {
        double a = Math.toRadians(90 * t);
        float c = (float) Math.cos(a), n = (float) Math.sin(a);
        float[] p = {-1.5f, -3, 1.5f, 0, -1.5f, 3}, q = new float[6];
        for (int i = 0; i < 6; i += 2) { q[i] = cx + p[i] * c - p[i + 1] * n; q[i + 1] = cy + p[i] * n + p[i + 1] * c; }
        RenderUtil.poly(q, false, 1.2f, color);
    }

    /** A section's line: click it to fold it open or shut; its own switch sits on the right. */
    private float drawSection(SunScreen sc, Module m, final com.sunclient.module.Section s, float x, float y, float w) {
        final String key = s.key(m);
        if (s.title == null) {                       // the main options: just a quiet line above them
            boolean on = sc.hit(x, y, w, HEADING, new Runnable() { public void run() {
                com.sunclient.config.ClientSettings.get().foldSection(key); } });
            float t = sc.fade("fold" + key, s.open(m));
            arrow(x + 11, y + 12.5f, t, on ? Theme.INK : Theme.INK_FAINT);
            Text.draw("GENERAL", x + 20, y + 9, 6.5f, Text.SEMIBOLD, on ? Theme.INK : Theme.INK_FAINT);
            reset(sc, m, s, x + w, y + 4, HEADING - 6);
            RenderUtil.rect(x, y + HEADING - 0.5f, w, 0.5f, Theme.alpha(Theme.LINE, 0x90));
            return HEADING;
        }
        int count = options(s);
        boolean can = count > 0, open = can && s.open(m);
        float h = SECTION - 5;
        boolean over = sc.hit(x, y, w, h, can ? new Runnable() { public void run() {
            com.sunclient.config.ClientSettings.get().foldSection(key); } } : null);
        float f = sc.fade("sec" + key, over && can), t = sc.fade("fold" + key, open);
        MenuStyle.box(x, y, w, h, 5, RenderUtil.lerpColor(0x14FFFFFF, 0x2AFFFFFF, Math.max(f, t * 0.6f)), RenderUtil.lerpColor(0x1CFFFFFF, 0x40FFFFFF, f));
        if (can) arrow(x + 11, y + h / 2f, t, Theme.INK);
        Text.draw(s.title, x + 20, y + (h - Text.height(8.5f)) / 2f, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        float right = x + w - 9;
        if (s.master != null) {
            sc.hit(right - 24, y + 2, 30, h - 4, new Runnable() { public void run() { s.master.toggle(); } });
            Theme.toggle(right - 18, y + (h - 10) / 2f, s.master.on(), sc.fade("b" + m.getId() + s.master.getId(), s.master.on()));
            right -= 28;
        }
        if (open || (over && can)) right = reset(sc, m, s, right, y, h);
        String note = s.note == null || (s.master != null && !s.master.on()) ? "" : s.note.get();
        if (note.isEmpty() && can && !open) note = count == 1 ? "1 option" : count + " options";
        if (!note.isEmpty()) Text.right(Text.trim(note, right - x - 30 - Text.width(s.title, 8.5f, Text.SEMIBOLD), 6.5f, Text.MEDIUM), right, y + (h - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.INK_FAINT);
        return SECTION;
    }

    /** Draws the rows from y; returns the y after the last row. */
    float draw(final SunScreen sc, Module m, float x, float y, float w) {
        boolean down = Mouse.isButtonDown(0);
        boolean pressed = down && !mouseDown;
        mouseDown = down;
        if (dragging != null) {
            if (!Mouse.isButtonDown(0)) dragging = null;
            else dragging.setFraction(Math.max(0, Math.min(1, (sc.mx - dragX) / dragW)));
        }
        String group = null;
        for (Object item : items(m)) {
            if (item instanceof com.sunclient.module.Section) group = ((com.sunclient.module.Section) item).title;
            if (item instanceof com.sunclient.module.Section) { y += drawSection(sc, m, (com.sunclient.module.Section) item, x, y, w); continue; }
            final Setting<?> s = (Setting<?>) item;
            float rh = rowHeight(s);
            if (rh == 0) continue;
            if (marks(group, s, marked)) RenderUtil.roundedRect(x + 2, y + 1, w - 2, rh - 3, 4, Theme.alpha(Theme.ACCENT, 0x2C));
            RenderUtil.rect(x, y + rh - 0.5f, w, 0.5f, Theme.alpha(Theme.LINE, 0x90));
            if (s instanceof TemplateSetting) {
                y += drawTemplate(sc, (TemplateSetting) s, m, x, y, w, pressed);
                continue;
            }
            if (com.sunclient.module.Impact.rated(s)) {
                int ic = com.sunclient.module.Impact.color(com.sunclient.module.Impact.setting(m, s, ModMenuScreen.quality()));
                RenderUtil.circle(x + 2.5f, y + 9.5f, 2.3f, ic);
            }
            Text.draw(s.getName(), x + 9, y + 5, 8, Text.SEMIBOLD, Theme.INK);
            float right = x + w;
            if (s instanceof BoolSetting) {
                final BoolSetting b = (BoolSetting) s;
                sc.hit(right - 24, y + 2, 26, 18, new Runnable() { public void run() { b.toggle(); } });
                Theme.toggle(right - 18, y + 5, b.on(), sc.fade("b" + m.getId() + b.getId(), b.on()));
            } else if (s instanceof NumberSetting) {
                final NumberSetting n = (NumberSetting) s;
                float sw = Math.min(110, w * 0.45f), sx = right - sw - 34;
                final float fx = sx, fw = sw;
                sc.hit(sx - 4, y + 1, sw + 8, 18, new Runnable() { public void run() { dragging = n; dragX = fx; dragW = fw; } });
                float f = (float) n.fraction();
                RenderUtil.roundedRect(sx, y + 9, sw, 2, 1, Theme.LINE);
                RenderUtil.roundedRect(sx, y + 9, sw * f, 2, 1, Theme.ACCENT);
                RenderUtil.circle(sx + sw * f, y + 10, 4, Theme.SURFACE_HI);
                RenderUtil.circle(sx + sw * f, y + 10, 3, Theme.ACCENT);
                Text.right(n.display(), right, y + 5, 7.5f, Text.SEMIBOLD, Theme.INK);
            } else if (s instanceof ModeSetting) {
                final ModeSetting mode = (ModeSetting) s;
                float vw = Math.max(50, Text.width(mode.get(), 7.5f, Text.SEMIBOLD) + 30), vx = right - vw;
                RenderUtil.roundedRect(vx, y + 3, vw, 15, 7.5f, Theme.SURFACE_LO);
                boolean l = sc.hit(vx, y + 3, 14, 15, new Runnable() { public void run() { mode.cycle(-1); } });
                boolean r = sc.hit(vx + vw - 14, y + 3, 14, 15, new Runnable() { public void run() { mode.cycle(1); } });
                Icons.chevronLeft(vx + 7, y + 10.5f, l ? Theme.ACCENT : Theme.INK_SOFT);
                Icons.chevronRight(vx + vw - 7, y + 10.5f, r ? Theme.ACCENT : Theme.INK_SOFT);
                Text.centered(mode.get(), vx + vw / 2f, y + 3 + (15 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK);
            } else if (s instanceof ColorSetting) {
                final ColorSetting c = (ColorSetting) s;
                float sx = x;
                for (final int col : ColorSetting.PALETTE) {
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
            } else if (s instanceof com.sunclient.module.setting.KeySetting) {
                KeyCapture.draw(sc, (com.sunclient.module.setting.KeySetting) s, right, y + 3);
            } else if (s instanceof ActionSetting) {
                final ActionSetting a = (ActionSetting) s;
                float bw = Text.width(a.getButtonLabel(), 7.5f, Text.SEMIBOLD) + 20;
                sc.button("a" + m.getId() + a.getId(), a.getButtonLabel(), right - bw, y + 3, bw, 15, false, new Runnable() { public void run() { a.run(); } });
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
