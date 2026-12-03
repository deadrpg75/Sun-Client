package com.vortexclient.gui;

import com.vortexclient.module.HudModule;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.ActionSetting;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ColorSetting;
import com.vortexclient.module.setting.ModeSetting;
import com.vortexclient.module.setting.NumberSetting;
import com.vortexclient.module.setting.Setting;
import org.lwjgl.input.Mouse;

/** Draws a module's settings as rows inside a {@link VortexScreen}: switches, sliders, chips, swatches, buttons. */
final class ModuleSettings {
    private NumberSetting dragging;
    private float dragX, dragW;

    static final float ROW = 26;

    /** Height the rows for {@code m} need. */
    static float height(Module m) {
        float h = 0;
        for (Setting<?> s : m.getSettings()) h += rowHeight(s);
        return h;
    }

    private static float rowHeight(Setting<?> s) {
        if (s instanceof com.vortexclient.module.setting.TextSetting) return 0;   // saved data, not a control
        return s instanceof ColorSetting ? ROW + 14 : ROW;
    }

    /** Draws the rows from y; returns the y after the last row. */
    float draw(final VortexScreen sc, Module m, float x, float y, float w) {
        if (dragging != null) {
            if (!Mouse.isButtonDown(0)) dragging = null;
            else dragging.setFraction(Math.max(0, Math.min(1, (sc.mx - dragX) / dragW)));
        }
        for (final Setting<?> s : m.getSettings()) {
            float rh = rowHeight(s);
            if (rh == 0) continue;
            RenderUtil.rect(x, y + rh - 0.5f, w, 0.5f, Theme.alpha(Theme.LINE, 0x90));
            if (com.vortexclient.module.Impact.rated(s)) {
                int ic = com.vortexclient.module.Impact.color(com.vortexclient.module.Impact.setting(m, s, ModMenuScreen.quality()));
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
            } else if (s instanceof com.vortexclient.module.setting.KeySetting) {
                KeyCapture.draw(sc, (com.vortexclient.module.setting.KeySetting) s, right, y + 3);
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
