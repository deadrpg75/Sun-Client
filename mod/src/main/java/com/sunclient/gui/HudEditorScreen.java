package com.sunclient.gui;

import com.sunclient.SunClient;
import com.sunclient.module.HudModule;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

/**
 * HUD editor. Drag an element to move it (snaps to edges, the centre and other elements;
 * hold Ctrl or turn Snapping off for free placement), drag any corner handle to resize, and click its
 * ≡ button for its settings. The toolbar turns elements on and off.
 */
public class HudEditorScreen extends SunScreen {
    private static final int SNAP = 5;
    private static boolean snapping = true;

    private HudModule selected, dragging, resizing, popup;
    private boolean elementsOpen;
    private int dragOffX, dragOffY;
    private float resizeStartScale, resizeStartW, resizeStartH;
    private int resizeCorner, anchorX, anchorY;
    private Integer guideX, guideY;
    private final ModuleSettings settings = new ModuleSettings();

    public HudEditorScreen(GuiScreen parent) { super(parent); }

    /** Opens with {@code m} selected and its settings showing (used by the screenshot test). */
    public HudEditorScreen(GuiScreen parent, HudModule m) {
        super(parent);
        selected = popup = m;
    }

    /** Screenshot tests: selected, without its settings. */
    public HudEditorScreen closePopup() { popup = null; return this; }

    @Override
    protected void drawBackdrop() {
        if (mc.theWorld == null) {
            Theme.backdrop(width, height);
            int grid = Theme.LIGHT ? 0x0F000000 : 0x0AFFFFFF;
            for (int gx = 0; gx < width; gx += 20) RenderUtil.rect(gx, 0, 0.5f, height, grid);
            for (int gy = 0; gy < height; gy += 20) RenderUtil.rect(0, gy, width, 0.5f, grid);
        } else {
            RenderUtil.rect(0, 0, width, height, 0x38000000);
        }
    }

    /** The part of the screen Solar Mods covers while this screen shows behind it (x, y, w, h). */
    static float[] covered;

    @Override
    protected void render(float pt) {
        if (mx == -1 && my == -1) { renderBehind(); return; }
        MenuStyle.push();
        try { renderEditor(); } finally { MenuStyle.pop(); }
    }

    /** Behind Solar Mods: just the HUD elements the panel doesn't cover, so nothing shows through it. */
    private void renderBehind() {
        ScaledResolution sr = new ScaledResolution(mc);
        for (HudModule m : SunClient.modules.hud()) {
            if (!m.isEnabled() || m.getWidth(true) <= 0) continue;
            float x = m.screenX(sr, true), y = m.screenY(sr, true), w = m.scaledWidth(true), h = m.scaledHeight(true);
            if (covered != null && x < covered[0] + covered[2] && x + w > covered[0] && y < covered[1] + covered[3] && y + h > covered[1]) continue;
            m.draw(sr, true);
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
    }

    private void renderEditor() {
        ScaledResolution sr = new ScaledResolution(mc);
        int centre = Theme.alpha(Theme.ACCENT, 0x30);
        RenderUtil.rect(width / 2f - 0.25f, 0, 0.5f, height, centre);
        RenderUtil.rect(0, height / 2f - 0.25f, width, 0.5f, centre);

        // elements (registered first, so the handles and toolbar on top take clicks first)
        for (final HudModule m : SunClient.modules.hud()) {
            if (!m.isEnabled() || m.getWidth(true) <= 0) continue;
            final int x = m.screenX(sr, true), y = m.screenY(sr, true), w = m.scaledWidth(true), h = m.scaledHeight(true);
            boolean over = hit(x - 2, y - 2, w + 4, h + 4, new Runnable() {
                public void run() {
                    selected = m;
                    if (!m.locked) dragging = m;
                    dragOffX = mx - x;
                    dragOffY = my - y;
                    if (popup != null && popup != m) popup = null;
                    elementsOpen = false;
                } }, new Runnable() { public void run() { selected = m; popup = m; } });
            boolean sel = m == selected;
            float f = fade("hud" + m.getId(), over || sel);
            RenderUtil.roundedRect(x - 2, y - 2, w + 4, h + 4, 2, Theme.alpha(0x000000, (int) (0x30 + f * 0x20)));
            RenderUtil.roundedOutline(x - 2, y - 2, w + 4, h + 4, 2, sel ? 1 : 0.5f, sel ? Theme.ACCENT : RenderUtil.lerpColor(0x50FFFFFF, Theme.ACCENT, f));
            m.draw(sr, true);
            GlStateManager.color(1f, 1f, 1f, 1f);
        }

        if (dragging != null && snapping && !isCtrlKeyDown()) {
            if (guideX != null) RenderUtil.rect(guideX - 0.5f, 0, 1, height, Theme.ACCENT);
            if (guideY != null) RenderUtil.rect(0, guideY - 0.5f, width, 1, Theme.ACCENT);
        }

        Glass.capture();
        SolarMenu.logo();
        if (committed == null) commit();
        org.lwjgl.opengl.GL11.glClear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);   // items are drawn raised: keep them under the pop-ups
        if (selected != null && selected.isEnabled()) selectionControls(sr, selected);
        if (dragging == null && resizing == null && selected == null && popup == null && !elementsOpen) centre();
        toolbar();
        if (elementsOpen) elementsPanel();
        if (popup != null) settingsPopup(sr, popup);
    }

    // ------------------------------------------------------------------ the middle: sunrise, logo and buttons

    /** Screenshot tests: 0..1 forces the Solar Mods button open; -1 = follow the mouse. */
    public static float testRoll = -1;
    /** Screenshot tests: seconds into the sunrise; -1 = the clock. */
    public static float testIntro = -1;
    private long introStart, rollLast;
    /** The intro plays once per game session; after that the logo screen opens without animation. */
    private static boolean introSeen;
    private boolean playIntro;
    private float roll;

    private static float ease(float x) { float u = 1 - Math.max(0, Math.min(1, x)); return 1 - u * u * u; }

    private static float span(float t, float from, float to) { return Math.max(0, Math.min(1, (t - from) / (to - from))); }

    /**
     * The sun rises out of the middle of the screen while two clouds part left and right and fade away; then the name
     * and Appearance | Solar Mods | Settings appear. The Solar Mods button is a small pill that slides open on hover.
     */
    private void centre() {
        long now = System.nanoTime();
        if (introStart == 0) { introStart = now; playIntro = !introSeen; introSeen = true; }
        float t = testIntro >= 0 ? testIntro : playIntro && com.sunclient.config.ClientSettings.get().sunIntro ? (now - introStart) / 1e9f : 99;
        float dt = rollLast == 0 ? 0 : Math.min(0.1f, (now - rollLast) / 1e9f);
        rollLast = now;
        float k = 1.5f * SunScreen.PANEL_POINTS / RenderUtil.pointsPerUnit();
        k = Math.min(k, Math.min(width / 320f, height / 200f));
        float cx = width / 2f, cy = height / 2f, hy = cy - 30 * k, r = 19 * k;

        // sun: up from below the horizon line, only its part above the line shows
        float rise = ease(span(t, 0.1f, 1.5f)), sy = hy + r * 1.25f * (1 - rise);
        RenderUtil.scissor(cx - r * 2, hy - r * 3, r * 4, r * 3);
        RenderUtil.ring(cx, sy, r, r * 1.7f, Theme.alpha(Theme.SUN_A, (int) (0x48 * rise)), Theme.alpha(Theme.SUN_A, 0));
        RenderUtil.disc(cx, sy, r, Theme.SUN_A, Theme.SUN_B);
        RenderUtil.endScissor();
        float line = r * 3.1f * ease(span(t, 0f, 0.7f));
        RenderUtil.roundedRect(cx - line / 2f, hy, line, 1.8f * k, 0.9f * k, 0xFFFFFFFF);
        for (int i = 0; i < 2; i++) {
            float lw = r * (1.8f - 0.8f * i) * rise * (1 + 0.04f * (float) Math.sin(now / 4e8 + i * 2));
            RenderUtil.roundedRect(cx - lw / 2f, hy + (5 + 4.6f * i) * k, lw, 1.7f * k, 0.85f * k, Theme.alpha(Theme.SUN_B, 0xD0 - i * 0x48));
        }
        // clouds
        float part = span(t, 0.5f, 2.1f), gone = 1 - span(t, 0.9f, 2.1f);
        if (false && gone > 0.01f) {   // clouds removed: the sun rises on its own
            float move = part * part * (3 - 2 * part) * 78 * k;
            cloud(cx - 13 * k - move, hy - 4 * k, 1.05f * k, gone, false);
            cloud(cx + 13 * k + move, hy + 1 * k, 0.95f * k, gone, true);
        }

        float name = ease(span(t, 1.2f, 1.9f)), btn = ease(span(t, 1.6f, 2.2f));
        if (name > 0.02f) {
            float ts = 13 * k, gap = 4 * k;
            float w1 = Text.width("SUN", ts, Text.DISPLAY), w2 = Text.width("CLIENT", ts, Text.DISPLAY_LIGHT);
            float tx = cx - (w1 + gap + w2) / 2f, ty = cy - 18 * k + 4 * k * (1 - name);
            for (int i = 0; i < 2; i++) {
                float o = i == 0 ? 0.6f * k : 0;
                int c = i == 0 ? Theme.alpha(0, (int) (0x70 * name)) : Theme.alpha(0xFFFFFF, (int) (0xFF * name));
                Text.draw("SUN", tx + o, ty + o, ts, Text.DISPLAY, c);
                Text.draw("CLIENT", tx + w1 + gap + o, ty + o, ts, Text.DISPLAY_LIGHT, c);
            }
        }
        if (btn <= 0.02f) return;

        // the buttons: Appearance | (sun) Solar Mods | Settings
        float h = 28 * k, g = 4 * k, y = cy + 6 * k + 6 * k * (1 - btn), ls = 9.5f * k;
        String label = "Solar Mods";
        float compact = 46 * k, full = 34 * k + Text.width(label, ls, Text.SEMIBOLD) + 14 * k;
        float e = ease(roll), mw = compact + (full - compact) * e;
        boolean live = btn > 0.6f;
        boolean over = live && hit(cx - mw / 2f, y, mw, h, new Runnable() { public void run() { mc.displayGuiScreen(SolarMenu.resume(HudEditorScreen.this)); } });
        boolean peek = t > 2.0f && t < 3.6f;                // shows its name once after the sunrise
        roll += ((over || peek ? 1f : 0f) - roll) * (1f - (float) Math.exp(-dt * 10f));
        if (testRoll >= 0) roll = testRoll;
        e = ease(roll);
        mw = compact + (full - compact) * e;
        float mx0 = cx - mw / 2f;
        button("mods", mx0, y, mw, h, k, btn, over || testRoll > 0);
        float mr = 5.6f * k, mcx = mx0 + compact / 2f - 6 * k * e, mcy = y + h / 2f + 2 * k;
        float lift = mr * 0.3f * e;
        RenderUtil.scissor(mcx - mr * 2, mcy - mr * 2.4f, mr * 4, mr * 2.4f);
        RenderUtil.disc(mcx, mcy + mr * 0.15f - lift, mr, RenderUtil.withAlpha(Theme.SUN_A, btn), RenderUtil.withAlpha(Theme.SUN_B, btn));
        RenderUtil.endScissor();
        RenderUtil.roundedRect(mcx - mr * 1.5f, mcy, mr * 3, 1.1f * k, 0.55f * k, Theme.alpha(0xFFFFFF, (int) (0xFF * btn)));
        RenderUtil.roundedRect(mcx - mr * 0.8f, mcy + 2.7f * k, mr * 1.6f, 0.9f * k, 0.45f * k, Theme.alpha(Theme.SUN_B, (int) (0xC0 * btn)));
        float ta = span(e, 0.3f, 0.95f) * btn;
        if (ta > 0.02f) {
            RenderUtil.scissor(mx0, y, mw, h);
            Text.draw(label, mx0 + 34 * k - 8 * k * (1 - ta), y + (h - Text.height(ls)) / 2f, ls, Text.SEMIBOLD, Theme.alpha(0xFFFFFF, (int) (0xFF * ta)));
            RenderUtil.endScissor();
        }
        if (e > 0.02f) RenderUtil.beam(mx0 + 10 * k, y + h + 2.6f * k, mw - 20 * k, Theme.alpha(Theme.ACCENT, (int) (0xFF * e * btn)));

        float x = mx0 - g - h;
        boolean lo = live && hit(x, y, h, h, new Runnable() { public void run() { SolarMenu.open("Appearance", HudEditorScreen.this); } });
        button("look", x, y, h, h, k, btn, lo);
        ModIcons.draw("hit_color", x + h / 2f, y + h / 2f, 6 * k, Theme.alpha(0xFFFFFF, (int) (0xF0 * btn)));
        x = mx0 + mw + g;
        boolean so = live && hit(x, y, h, h, new Runnable() { public void run() { SolarMenu.open("Settings", HudEditorScreen.this); } });
        button("settings", x, y, h, h, k, btn, so);
        RenderUtil.push();
        RenderUtil.translate(x + h / 2f, y + h / 2f);
        RenderUtil.scale(1.4f * k, 1.4f * k);
        Icons.sliders(0, 0, Theme.alpha(0xFFFFFF, (int) (0xF0 * btn)));
        RenderUtil.pop();
    }

    /** A soft cloud of round puffs. */
    private void cloud(float x, float y, float k, float a, boolean flip) {
        float[][] puffs = {{-21, 4, 9}, {-12, -1, 12}, {0, -6, 15}, {12, -1, 12.5f}, {22, 4, 9}, {-6, 5, 11}, {7, 5, 11}};
        for (int pass = 0; pass < 2; pass++)
            for (float[] f : puffs) {
                float px = x + (flip ? -f[0] : f[0]) * k, py = y + f[1] * k + (pass == 0 ? 2 * k : 0), pr = f[2] * k;
                int c = pass == 0 ? 0xD9DCE8 : 0xFFFFFF;
                RenderUtil.disc(px, py, pr * 0.62f, Theme.alpha(c, (int) ((pass == 0 ? 0xA0 : 0xF0) * a)), Theme.alpha(c, (int) ((pass == 0 ? 0x60 : 0xC8) * a)));
                RenderUtil.ring(px, py, pr * 0.62f, pr, Theme.alpha(c, (int) ((pass == 0 ? 0x60 : 0xC8) * a)), Theme.alpha(c, 0));
            }
    }

    private void button(String key, float x, float y, float w, float h, float k, float a, boolean over) {
        float f = fade("glass" + key, over);
        int tint = RenderUtil.lerpColor(MenuStyle.background(), Theme.alpha(RenderUtil.lerpColor(0xFF000000 | MenuStyle.rgb(), 0xFFFFFFFF, 0.2f), 0xB0), f);
        if (a > 0.98f) MenuStyle.glass(x, y, w, h, 9 * k, tint);
        else RenderUtil.roundedRect(x, y, w, h, 9 * k, RenderUtil.withAlpha(tint, a));
        RenderUtil.roundedOutline(x, y, w, h, 9 * k, 0.6f * k, RenderUtil.withAlpha(RenderUtil.lerpColor(0x40FFFFFF, Theme.ACCENT, f), a));
    }

    // ------------------------------------------------------------------ the selected element

    private boolean opacityDrag;
    private float opX, opW;

    /**
     * The size handle sits on one corner, the one facing the middle of the screen (an element at the bottom left has it
     * at its top right). Under the element: opacity, lock, hide, delete and settings.
     */
    private void selectionControls(ScaledResolution sr, final HudModule m) {
        final int x = m.screenX(sr, true), y = m.screenY(sr, true), w = m.scaledWidth(true), h = m.scaledHeight(true);
        final boolean right = x + w / 2f < width / 2f, bottom = y + h / 2f < height / 2f;

        float bw = 168, bh = 20;
        boolean below = y + h + 6 + bh < height - 4;
        float bx = Math.max(4, Math.min(width - bw - 4, x + w / 2f - bw / 2f));
        float by = below ? y + h + 7 : Math.max(4, y - 7 - bh);
        hit(bx, by, bw, bh, null);
        MenuStyle.popup(bx, by, bw, bh, 8);

        // opacity
        opX = bx + 10;
        opW = 48;
        if (!mouseDown) opacityDrag = false;
        if (opacityDrag) m.opacity.setFraction(Math.max(0, Math.min(1, (mx - opX) / opW)));
        hit(opX - 5, by + 1, opW + 10, bh - 2, new Runnable() { public void run() { opacityDrag = mouseDown = true; } });
        float of = (float) m.opacity.fraction();
        RenderUtil.roundedRect(opX, by + bh / 2f - 1, opW, 2, 1, 0x50FFFFFF);
        RenderUtil.roundedRect(opX, by + bh / 2f - 1, Math.max(0.5f, opW * of), 2, 1, Theme.ACCENT);
        RenderUtil.circle(opX + opW * of, by + bh / 2f, 3.4f, 0xFFFFFFFF);
        Text.draw(Math.round(m.opacity.getFloat()) + "%", opX + opW + 6, by + (bh - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, Theme.INK);

        String[] icons = {m.locked ? "ui_lock" : "ui_unlock", m.hidden ? "ui_eye_off" : "ui_eye", "ui_trash", ""};
        String[] tips = {m.locked ? "Unlock" : "Lock in place", m.hidden ? "Show" : "Hide", "Remove from HUD", "Settings"};
        Runnable[] acts = {
                new Runnable() { public void run() { m.locked = !m.locked; } },
                new Runnable() { public void run() { m.hidden = !m.hidden; } },
                new Runnable() { public void run() { m.setEnabled(false); selected = null; popup = null; } },
                new Runnable() { public void run() { popup = popup == m ? null : m; elementsOpen = false; } } };
        for (int i = 0; i < 4; i++) {
            float ix = bx + bw - 4 - (4 - i) * 19;
            boolean o = hit(ix, by + 2, 17, 16, acts[i]);
            boolean act = i == 0 && m.locked || i == 1 && m.hidden || i == 3 && popup == m;
            float f = fade("act" + i, o);
            if (act || f > 0.02f) RenderUtil.roundedRect(ix, by + 2, 17, 16, 5, act ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.alpha(i == 2 ? MenuStyle.OFF : 0xFFFFFF, (int) ((i == 2 ? 0xFF : 0x38) * f)));
            if (i == 3) Icons.sliders(ix + 8.5f, by + 10, 0xFFFFFFFF);
            else ModIcons.draw(icons[i], ix + 8.5f, by + 10, 4.8f, 0xFFFFFFFF);
            if (o) {
                float tw = Text.width(tips[i], 6.5f, Text.SEMIBOLD) + 12, tx = Math.max(2, Math.min(width - tw - 2, ix + 8.5f - tw / 2f));
                float ty = below ? by + bh + 3 : by - 14;
                RenderUtil.roundedRect(tx, ty, tw, 11, 4, 0xF0101216);
                Text.centered(tips[i], tx + tw / 2f, ty + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, 0xFFFFFFFF);
            }
        }

        // name tag on the other side of the element
        String label = m.getName() + "  ·  " + Math.round(m.getScale() * 100) + "%" + (m.locked ? "  ·  Locked" : "") + (m.hidden ? "  ·  Hidden" : "");
        float lw = Text.width(label, 6.5f, Text.SEMIBOLD) + 12, lx = Math.max(2, Math.min(width - lw - 2, x + w / 2f - lw / 2f));
        float ly = below ? y - 17 : y + h + 6;
        if (below && ly < 2) ly = by + bh + 16;
        if (!below && ly + 11 > height - 2) ly = by - 28;
        RenderUtil.roundedRect(lx, ly, lw, 11, 5.5f, Theme.ACCENT);
        Text.centered(label, lx + lw / 2f, ly + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, 0xFFFFFFFF);

        if (m.locked) return;
        final int c = (right ? 1 : 0) | (bottom ? 2 : 0);
        float hx = Math.max(0, Math.min(width - 9, (right ? x + w + 2 : x - 2) - 4.5f));
        float hy = Math.max(0, Math.min(height - 9, (bottom ? y + h + 2 : y - 2) - 4.5f));
        boolean active = resizing == m;
        boolean ro = hit(hx - 3, hy - 3, 15, 15, new Runnable() {
            public void run() {
                resizing = m;
                resizeCorner = c;
                resizeStartScale = m.getScale();
                resizeStartW = Math.max(1, m.scaledWidth(true));
                resizeStartH = Math.max(1, m.scaledHeight(true));
                anchorX = right ? x : x + w;               // the opposite corner stays put
                anchorY = bottom ? y : y + h;
            } });
        RenderUtil.circle(hx + 4.5f, hy + 4.5f, 5.2f, ro || active ? Theme.ACCENT : 0xFFFFFFFF);
        RenderUtil.circle(hx + 4.5f, hy + 4.5f, 4.2f, ro || active ? 0xFFFFFFFF : Theme.ACCENT);
    }

    private void toolbar() {
        String[] labels = {"Elements", snapping ? "Snapping on" : "Snapping off", "Reset all", "Done"};
        float[] ws = new float[labels.length];
        float total = 0;
        for (int i = 0; i < labels.length; i++) { ws[i] = Text.width(labels[i], 7.5f, Text.SEMIBOLD) + 20; total += ws[i] + 4; }
        total += 8 - 4;
        float x = (width - total) / 2f, y = height - 54;   // above the hotbar row, where the armour HUD sits
        hit(x, y, total, 22, null);
        MenuStyle.popup(x, y, total, 22, 6);
        float bx = x + 4;
        Runnable[] actions = {
                new Runnable() { public void run() { elementsOpen = !elementsOpen; popup = null; } },
                new Runnable() { public void run() { snapping = !snapping; } },
                new Runnable() { public void run() { for (HudModule m : SunClient.modules.hud()) if (!m.locked) m.resetPosition(); } },
                new Runnable() { public void run() { back(); } },
        };
        for (int i = 0; i < labels.length; i++) {
            boolean primary = i == labels.length - 1;
            button("tb" + i, labels[i], bx, y + 3, ws[i], 16, primary, actions[i]);
            bx += ws[i] + 4;
        }
    }

    /** Every HUD element with an on/off switch. */
    private void elementsPanel() {
        float w = 150, rowH = 18;
        float h = 26 + SunClient.modules.hud().size() * rowH + 6;
        float x = (width - w) / 2f, y = height - 34 - h;
        hit(x, y, w, h, null);
        MenuStyle.popup(x, y, w, h, 7);
        Text.draw("HUD elements", x + 12, y + 9, 8.5f, Text.BOLD, Theme.INK_STRONG);
        float ry = y + 26;
        for (final HudModule m : SunClient.modules.hud()) {
            boolean over = hit(x + 4, ry, w - 8, rowH, new Runnable() { public void run() { m.toggle(); if (!m.isEnabled()) { if (selected == m) selected = null; } else selected = m; } });
            if (over) RenderUtil.roundedRect(x + 4, ry, w - 8, rowH, 5, Theme.SURFACE_LO);
            Text.draw(m.getName(), x + 12, ry + (rowH - Text.height(7.5f)) / 2f, 7.5f, Text.MEDIUM, Theme.INK);
            Theme.toggle(x + w - 30, ry + 4, m.isEnabled(), fade("el" + m.getId(), m.isEnabled()));
            ry += rowH;
        }
    }

    /** Settings for one element, next to it. */
    private void settingsPopup(ScaledResolution sr, final HudModule m) {
        float w = Math.min(210, width - 20);
        float h = Math.min(height - 44, 40 + ModuleSettings.height(m) + 32);
        int ex = m.screenX(sr, true), ey = m.screenY(sr, true), ew = m.scaledWidth(true);
        float x = ex + ew + 10 + w < width - 6 ? ex + ew + 10 : ex - w - 10;
        x = Math.max(6, Math.min(width - w - 6, x));
        float y = Math.max(6, Math.min(height - 40 - h, ey - 10));
        hit(x, y, w, h, null);
        MenuStyle.popup(x, y, w, h, 7);
        Text.draw(m.getName(), x + 12, y + 10, 10, Text.BOLD, Theme.INK_STRONG);
        boolean co = hit(x + w - 20, y + 7, 14, 14, new Runnable() { public void run() { popup = null; } });
        Icons.close(x + w - 13, y + 14, co ? Theme.ACCENT : Theme.INK_SOFT);
        clip(x, y + 28, w, h - 30);
        settings.draw(this, m, x + 12, y + 30 - scroll, w - 24);
        unclip();
        scrollMax = Math.max(0, ModuleSettings.height(m) + 32 - (h - 32));
    }

    // ------------------------------------------------------------------ undo (Cmd / Ctrl + Z, with Shift: redo)

    private java.util.Map<String, String> committed;
    private final java.util.ArrayDeque<java.util.Map<String, String>> undo = new java.util.ArrayDeque<java.util.Map<String, String>>(),
            redo = new java.util.ArrayDeque<java.util.Map<String, String>>();
    private long wheelAt;

    /** Every HUD element as it is saved: place, size, on or off, and its options. */
    private static java.util.Map<String, String> state() {
        java.util.Map<String, String> out = new java.util.HashMap<String, String>();
        for (HudModule m : SunClient.modules.hud()) {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            m.save(o);
            out.put(m.getId(), o.toString());
        }
        return out;
    }

    /** Before the next change: whatever the last one did becomes one undo step. */
    private void commit() {
        java.util.Map<String, String> now = state();
        if (committed != null && !committed.equals(now)) {
            undo.push(committed);
            if (undo.size() > 100) undo.removeLast();
            redo.clear();
        }
        committed = now;
    }

    @Override protected void beforeInput() { if (dragging == null && resizing == null) commit(); }

    private void step(java.util.ArrayDeque<java.util.Map<String, String>> from, java.util.ArrayDeque<java.util.Map<String, String>> to) {
        if (dragging != null || resizing != null || from.isEmpty()) return;
        to.push(committed);
        java.util.Map<String, String> want = from.pop();
        for (HudModule m : SunClient.modules.hud()) {
            String s = want.get(m.getId());
            if (s == null || s.equals(committed.get(m.getId()))) continue;
            com.google.gson.JsonObject o = new com.google.gson.JsonParser().parse(s).getAsJsonObject();
            m.setEnabled(o.get("enabled").getAsBoolean());
            m.load(o);
        }
        committed = state();
        com.sunclient.module.ProfileTracker.changed();
        if (selected != null && !selected.isEnabled()) selected = popup = null;
    }

    @Override
    protected void onEmptyClick(int mouseX, int mouseY, int button) {
        selected = null;
        popup = null;
        elementsOpen = false;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (resizing != null) {
            float ratio = Math.max(Math.abs(mouseX - anchorX) / resizeStartW, Math.abs(mouseY - anchorY) / resizeStartH);
            resizing.scale.set((double) Math.round(resizeStartScale * ratio * 20) / 20.0);
            // place the element so the opposite (anchor) corner doesn't move
            int nw = resizing.scaledWidth(true), nh = resizing.scaledHeight(true);
            int nx = (resizeCorner & 1) == 1 ? anchorX : anchorX - nw;
            int ny = (resizeCorner & 2) == 2 ? anchorY : anchorY - nh;
            resizing.x = clamp(nx, 0, Math.max(0, width - nw)) / (float) width;
            resizing.y = clamp(ny, 0, Math.max(0, height - nh)) / (float) height;
            resizing.moved();
            return;
        }
        if (dragging == null) return;
        int w = dragging.scaledWidth(true), h = dragging.scaledHeight(true);
        int nx = clamp(mouseX - dragOffX, 0, Math.max(0, width - w));
        int ny = clamp(mouseY - dragOffY, 0, Math.max(0, height - h));
        guideX = null;
        guideY = null;
        if (snapping && !isCtrlKeyDown()) {
            ScaledResolution sr = new ScaledResolution(mc);
            int bestDx = SNAP + 1, bestDy = SNAP + 1, snapX = nx, snapY = ny;
            for (int line : new int[]{0, width, width / 2}) {
                int[] r = snap1(nx, w, line, bestDx);
                if (r != null) { bestDx = r[0]; snapX = r[1]; guideX = line; }
            }
            for (int line : new int[]{0, height, height / 2}) {
                int[] r = snap1(ny, h, line, bestDy);
                if (r != null) { bestDy = r[0]; snapY = r[1]; guideY = line; }
            }
            for (HudModule o : SunClient.modules.hud()) {
                if (o == dragging || !o.isEnabled() || o.getWidth(true) <= 0) continue;
                int ox = o.screenX(sr, true), oy = o.screenY(sr, true), ow = o.scaledWidth(true), oh = o.scaledHeight(true);
                for (int line : new int[]{ox, ox + ow, ox + ow / 2}) {
                    int[] r = snap1(nx, w, line, bestDx);
                    if (r != null) { bestDx = r[0]; snapX = r[1]; guideX = line; }
                }
                for (int line : new int[]{oy, oy + oh, oy + oh / 2}) {
                    int[] r = snap1(ny, h, line, bestDy);
                    if (r != null) { bestDy = r[0]; snapY = r[1]; guideY = line; }
                }
            }
            nx = clamp(snapX, 0, Math.max(0, width - w));
            ny = clamp(snapY, 0, Math.max(0, height - h));
        }
        dragging.x = nx / (float) width;
        dragging.y = ny / (float) height;
        dragging.moved();
    }

    /** Aligns the element's start, centre or end to {@code line}. Returns {distance, newPos} if closer than {@code best}. */
    private static int[] snap1(int pos, int size, int line, int best) {
        int[] result = null;
        int[] candidates = {line, line - size / 2, line - size};
        int[] anchors = {pos, pos + size / 2, pos + size};
        for (int i = 0; i < 3; i++) {
            int d = Math.abs(anchors[i] - line);
            if (d < best && d <= SNAP) {
                best = d;
                result = new int[]{d, candidates[i]};
            }
        }
        return result;
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        dragging = null;
        resizing = null;
        guideX = guideY = null;
    }

    @Override
    protected void onScroll(int dir) {
        if (popup != null) { super.onScroll(dir); return; }
        long now = System.currentTimeMillis();
        if (now - wheelAt > 700) beforeInput();          // one turn of the wheel is one undo step
        wheelAt = now;
        if (selected != null && !selected.locked) selected.scale.set(selected.scale.get() + (dir < 0 ? 0.05 : -0.05));
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_Z && isCtrlKeyDown()) { if (isShiftKeyDown()) step(redo, undo); else step(undo, redo); return; }
        if (ModuleSettings.typed(c, key)) return;
        if (key == Keyboard.KEY_ESCAPE) {
            if (popup != null || elementsOpen) { popup = null; elementsOpen = false; }
            else back();
            return;
        }
        if (selected != null && (key == Keyboard.KEY_DELETE || key == Keyboard.KEY_BACK)) { selected.setEnabled(false); selected = null; popup = null; }
        if (selected != null && !selected.locked && key == Keyboard.KEY_R) selected.resetPosition();
        if (key == com.sunclient.util.Chords.now(SunClient.OPEN_MENU)) mc.displayGuiScreen(null);
    }

    @Override
    public void onGuiClosed() { SunClient.config.save(SunClient.modules); }


    private static int clamp(int v, int min, int max) { return v < min ? min : (v > max ? max : v); }
}
