package com.sunclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Base for the Sun Client menus (the 1.8.9 VortexScreen on 1.21.11): themed backdrop, a header with a back
 * button, click areas registered while drawing, hover fades, mouse-wheel scrolling and Esc to go back.
 */
public abstract class VortexScreen extends Screen {
    protected final Screen parent;
    private final List<Object[]> hits = new ArrayList<>();   // {float[] rect, Runnable left, Runnable right}
    private final Map<String, Float> fades = new HashMap<>();
    protected int mx, my;
    protected float scroll, scrollTarget, scrollMax;
    /** Left mouse button held (Mouse.isButtonDown(0) on 1.8.9). */
    protected boolean mouseDown;
    protected final net.minecraft.client.Minecraft mc;

    protected VortexScreen(Screen parent) {
        super(Component.literal("Sun Client"));
        this.parent = parent;
        this.mc = net.minecraft.client.Minecraft.getInstance();
    }

    /**
     * The menus were laid out for at least about 640 x 360 GUI units; on smaller GUIs (small windows, big GUI
     * scales) they're drawn smaller so the same layout fits.
     */
    protected float ui = 1f;
    private int realW, realH;

    protected float uiScale(int w, int h) { return Math.max(0.6f, Math.min(1f, Math.min(w / 640f, h / 360f))); }

    // ------------------------------------------------------------------ panel mode

    /**
     * Panel screens (Solar Mods) are a centred card over the screen behind them instead of a full-screen page, and
     * keep the same physical size whatever the GUI scale is (one layout unit = {@link #PANEL_POINTS} screen points).
     */
    protected boolean panel() { return false; }

    protected static final float PANEL_POINTS = 1.6f, PANEL_W = 660, PANEL_H = 390;
    private float panelX, panelY, panelW = PANEL_W, panelH = PANEL_H;

    /** Layout units → real GUI coordinates (for things drawn without the pose, like the 3D skin). */
    protected float realX(float x) { return panelX + x * ui; }
    protected float realY(float y) { return panelY + y * ui; }

    /** The panel's layout size for this window: PANEL_W x PANEL_H units, shrunk to fit with a margin. */
    private void layoutPanel(int realW, int realH) {
        ui = PANEL_POINTS / RenderUtil.pointsPerUnit();
        panelW = Math.min(PANEL_W, realW / ui - 24);
        panelH = Math.min(PANEL_H, realH / ui - 24);
        panelX = (realW - panelW * ui) / 2f;
        panelY = (realH - panelH * ui) / 2f;
    }

    /** What shows behind the panel: the screen it was opened from (the HUD editor), or the world. */
    protected void drawUnder(GuiGraphicsExtractor g, float pt) {
        if (parent != null) {
            // the screen behind may never have been shown at this size (opened straight into the panel)
            if (parent.width != width || parent.height != height) parent.init(width, height);
            parent.extractRenderState(g, -1, -1, pt);
            RenderUtil.G = g;
        } else drawBackdrop();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
        RenderUtil.G = g;
        Theme.pollAuto();
        realW = width; realH = height;
        if (panel()) {
            drawUnder(g, partialTicks);
            hits.clear();
            layoutPanel(realW, realH);
            RenderUtil.rect(0, 0, realW, realH, Theme.LIGHT ? 0x40000000 : 0x60000000);
        } else {
            hits.clear();
            ui = uiScale(width, height);
            panelX = panelY = 0;
        }
        g.pose().pushMatrix();
        g.pose().translate(panelX, panelY);
        g.pose().scale(ui, ui);
        width = panel() ? Math.round(panelW) : Math.round(realW / ui);
        height = panel() ? Math.round(panelH) : Math.round(realH / ui);
        mx = (int) ((mouseX - panelX) / ui);
        my = (int) ((mouseY - panelY) / ui);
        try {
            stepScroll();
            if (panel()) {
                // clicks outside the card close it
                hits.add(new Object[]{new float[]{-10000, -10000, 30000, 30000}, (Runnable) this::back, null});
                hits.add(new Object[]{new float[]{0, 0, width, height}, null, null});
                RenderUtil.roundedRect(1, 3, width, height, 14, 0x40000000);
                if (inMenu()) {
                    // the Right Shift menu: tinted glass, the game shows through
                    Theme.card(0, 0, width, height, 14, Theme.alpha(Theme.BG_TOP, Theme.LIGHT ? 0xC8 : 0xBC));
                    RenderUtil.gradient(0, 0, width, 60, Theme.alpha(Theme.SUN_A, 0x18), Theme.alpha(Theme.SUN_A, 0));
                } else Theme.card(0, 0, width, height, 14, Theme.alpha(Theme.BG_TOP, 0xF6));
                RenderUtil.scissor(0, 0, width, height);
            } else drawBackdrop();
            render(partialTicks);
        } finally {
            width = realW; height = realH;
            g.pose().popMatrix();
            RenderUtil.resetScissor();
        }
    }

    /** Mouse event in the screen's own (scaled) units. */
    protected MouseButtonEvent local(MouseButtonEvent e) {
        return ui == 1f && panelX == 0 && panelY == 0 ? e : new MouseButtonEvent((e.x() - panelX) / ui, (e.y() - panelY) / ui, e.buttonInfo());
    }

    /** Runs with width / height in the scaled units (input handlers use the layout of the last frame). */
    protected <T> T scaled(java.util.function.Supplier<T> r) {
        int w = width, h = height;
        width = panel() ? Math.round(panelW) : Math.round(w / ui);
        height = panel() ? Math.round(panelH) : Math.round(h / ui);
        try { return r.get(); } finally { width = w; height = h; }
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) {}

    /** For screens that draw their own frame (the lobby): forget last frame's click areas. */
    protected void clearHits() { hits.clear(); }

    /** Themed backdrop, or a tint over the world in game. */
    protected void drawBackdrop() {
        if (mc.level == null) Theme.backdrop(width, height);
        else Theme.worldBackground(width, height);
    }

    /** Draw the screen's content. */
    protected abstract void render(float partialTicks);

    // ------------------------------------------------------------------ input

    protected boolean hover(float x, float y, float w, float h) { return RenderUtil.inside(mx, my, x, y, w, h); }

    protected boolean hit(float x, float y, float w, float h, Runnable left) { return hit(x, y, w, h, left, null); }

    protected boolean hit(float x, float y, float w, float h, Runnable left, Runnable right) {
        if (clipRect != null) {
            float x2 = Math.min(x + w, clipRect[0] + clipRect[2]), y2 = Math.min(y + h, clipRect[1] + clipRect[3]);
            x = Math.max(x, clipRect[0]);
            y = Math.max(y, clipRect[1]);
            w = x2 - x;
            h = y2 - y;
            if (w <= 0 || h <= 0) return false;
        }
        hits.add(new Object[]{new float[]{x, y, w, h}, left, right});
        return hover(x, y, w, h);
    }

    /** Smoothly animated 0..1 value for {@code key}, heading to {@code on}. */
    protected float fade(String key, boolean on) {
        Float v = fades.get(key);
        float cur = v == null ? (on ? 1f : 0f) : v;
        cur += ((on ? 1f : 0f) - cur) * 0.3f;
        fades.put(key, cur);
        return cur;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
        final MouseButtonEvent e = local(ev);
        return scaled(() -> click(e));
    }

    private boolean click(MouseButtonEvent e) {
        int button = Mouse.button(e.button());
        if (KeyCapture.active()) { KeyCapture.mouse(button, e.button()); return true; }
        if (button == 0) mouseDown = true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] h = hits.get(i);
            float[] r = (float[]) h[0];
            if (!RenderUtil.inside(e.x(), e.y(), r[0], r[1], r[2], r[3])) continue;
            Runnable action = (Runnable) (button == 1 ? h[2] : button == 0 ? h[1] : null);
            if (action != null) {
                UiSound.click();
                action.run();
            }
            return true;
        }
        editing = null;
        onEmptyClick((int) e.x(), (int) e.y(), button);
        return true;
    }

    protected void onEmptyClick(int mouseX, int mouseY, int button) {}

    @Override
    public boolean mouseDragged(MouseButtonEvent ev, double dx, double dy) {
        final MouseButtonEvent e = local(ev);
        mx = (int) e.x(); my = (int) e.y();
        return scaled(() -> { mouseClickMove((int) e.x(), (int) e.y(), Mouse.button(e.button())); return true; });
    }

    protected void mouseClickMove(int mouseX, int mouseY, int button) {}

    @Override
    public boolean mouseReleased(MouseButtonEvent ev) {
        final MouseButtonEvent e = local(ev);
        if (Mouse.button(e.button()) == 0) mouseDown = false;
        return scaled(() -> { mouseReleased((int) e.x(), (int) e.y(), Mouse.button(e.button())); return true; });
    }

    protected void mouseReleased(int mouseX, int mouseY, int state) {}

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (sy != 0) { wheelLines = (float) Math.abs(sy); onScroll(sy > 0 ? -1 : 1); }
        return true;
    }

    /** Lines the last wheel event moved (a notch = 1, trackpads send small, accelerated amounts). */
    protected float wheelLines = 1;
    private long scrollLast;

    /** Test hook: scroll to {@code y} (clamped to the end) once the screen knows its height. */
    public VortexScreen scrollTo(float y) { pendingScroll = y; return this; }
    private float pendingScroll = -1;

    /** Scrolls by the wheel's real amount, so trackpads glide and a mouse notch is 28 units. */
    protected void onScroll(int dir) { scrollTarget += dir * 28 * Math.max(0.05f, Math.min(8f, wheelLines)); }

    /** Eases {@code scroll} towards its target on the clock (same feel at 60 or 1000 FPS). */
    private void stepScroll() {
        if (pendingScroll >= 0 && scrollMax > 0) { scrollTarget = scroll = Math.min(scrollMax, pendingScroll); pendingScroll = -1; }
        scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget));
        long now = System.nanoTime();
        float dt = scrollLast == 0 ? 0.016f : Math.min(0.1f, (now - scrollLast) / 1e9f);
        scrollLast = now;
        float d = scrollTarget - scroll;
        scroll = Math.abs(d) < 0.05f ? scrollTarget : scroll + d * (1f - (float) Math.exp(-dt * 18f));
    }

    /** A text setting being typed into (ModuleSettings), or null. */
    protected com.sunclient.module.Setting.Text editing;

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (KeyCapture.active()) { KeyCapture.key(e.key(), com.mojang.blaze3d.platform.InputConstants.getKey(e)); return true; }
        if (editing != null) {
            String v = editing.get();
            if (e.key() == Keyboard.KEY_BACK && !v.isEmpty()) editing.set(v.substring(0, v.length() - 1));
            else if (e.key() == Keyboard.KEY_RETURN || e.key() == Keyboard.KEY_ESCAPE) editing = null;
            else if (e.key() == Keyboard.KEY_V && Keyboard.ctrl()) editing.set(v + mc.keyboardHandler.getClipboard().replace("\n", ""));
            return true;
        }
        keyTyped((char) 0, e.key());
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (editing != null) {
            if (e.codepoint() >= 32 && editing.get().length() < 200) editing.set(editing.get() + e.codepointAsString());
            return true;
        }
        if (e.codepoint() >= 32 && e.codepoint() < 0x10000) keyTyped((char) e.codepoint(), 0);
        return true;
    }

    /** 1.8.9 style key handling: either a typed character (key 0) or a key code (c 0). */
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) back();
    }

    @Override public boolean shouldCloseOnEsc() { return false; }

    protected void back() { mc.gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return mc.level != null && parent != null; }

    // ------------------------------------------------------------------ pieces

    // ------------------------------------------------------------------ the Right Shift menu (Solar menu)

    /** Screens of the Solar menu (Right Shift) return their tab: "Mods", "Settings", "Cosmetics" or "Waypoints". */
    protected String menuTab() { return null; }

    protected final boolean inMenu() { return menuTab() != null; }

    /** The menu's top bar: Sun Client mark, the four tabs and close. Returns the y where content starts. */
    protected float menuBar() {
        float y = 9, h = 18;
        // brand
        float mx = 14, my = y + h / 2f;
        RenderUtil.halfDisc(mx + 7, my + 1, 6, Theme.SUN_A);
        RenderUtil.roundedRect(mx - 1, my + 0.6f, 16, 1.4f, 0.7f, Theme.INK_STRONG);
        RenderUtil.roundedRect(mx + 3, my + 3.4f, 8, 1.1f, 0.55f, Theme.alpha(Theme.SUN_B, 0xB0));
        Text.draw("SUN CLIENT", mx + 21, my - Text.height(8.5f) / 2f, 8.5f, Text.DISPLAY, Theme.INK_STRONG);
        float x = mx + 21 + Text.width("SUN CLIENT", 8.5f, Text.DISPLAY) + 16;
        // tabs
        String current = menuTab();
        for (final String t : SolarMenu.TABS) {
            String label = t.toUpperCase(java.util.Locale.ROOT);
            float w = Text.width(label, 7, Text.BOLD) + 30;
            boolean sel = t.equals(current);
            boolean over = hit(x, y, w, h, () -> { if (!t.equals(menuTab())) SolarMenu.open(t, parent); });
            float f = fade("mtab" + t, over || sel);
            RenderUtil.roundedRect(x, y, w, h, 5, sel ? Theme.ACCENT : Theme.alpha(Theme.SURFACE, 0x60 + (int) (0x60 * f)));
            if (!sel) RenderUtil.roundedRect(x, y, w, 0.6f, 0.3f, Theme.alpha(0xFFFFFF, 0x30));
            RenderUtil.icon(SolarMenu.icon(t), x + 7, y + 4.5f, 9, sel ? 0xFFFFFFFF : Theme.alpha(Theme.INK, 0xC0 + (int) (0x3F * f)));
            Text.draw(label, x + 19, y + (h - Text.height(7)) / 2f, 7, Text.BOLD, sel ? 0xFFFFFFFF : Theme.INK);
            if (sel) RenderUtil.beam(x + 4, y + h + 2, w - 8, Theme.ACCENT);
            x += w + 5;
        }
        // close
        float cs = h;
        boolean co = hit(width - 12 - cs, y, cs, cs, this::back);
        float cf = fade("mclose", co);
        RenderUtil.roundedRect(width - 12 - cs, y, cs, cs, 5, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, 0x70), Theme.DANGER, cf));
        Icons.close(width - 12 - cs / 2f, y + cs / 2f, cf > 0.5f ? 0xFFFFFFFF : Theme.INK);
        RenderUtil.rect(10, y + h + 7, width - 20, 0.6f, Theme.alpha(Theme.INK, 0x22));
        return y + h + 13;
    }

    /** Back pill + title + optional subtitle at the top. Returns the y where content can start. */
    protected float header(String title, String subtitle) {
        float pad = pad();
        float bw = Text.width("Back", 7.5f, Text.SEMIBOLD) + 22;
        boolean over = hit(pad, pad, bw, 16, this::back);
        float f = fade("back", over);
        Theme.card(pad, pad, bw, 16, 8, RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));
        Icons.arrowLeft(pad + 9, pad + 8, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));
        Text.draw("Back", pad + 15, pad + 4, 7.5f, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));

        float tx = pad + bw + 12;
        Text.draw(title, tx, pad - 1, 14, Text.DISPLAY_LIGHT, Theme.INK_STRONG);
        if (subtitle != null) Text.draw(subtitle, tx + Text.width(title, 14, Text.DISPLAY_LIGHT) + 8, pad + 5, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        return pad + 28;
    }

    protected float pad() { return Math.max(10, Math.min(24, width * 0.035f)); }

    /** Rounded button. {@code primary} uses the ink body and the sun beam. Returns true when hovered. */
    protected boolean button(String key, String label, float x, float y, float w, float h, boolean primary, Runnable action) {
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        if (primary) {
            int body = Theme.LIGHT ? Theme.INK_STRONG : Theme.INK;
            Theme.card(x, y, w, h, 5, RenderUtil.lerpColor(body, Theme.ACCENT, 0.12f * f));
            Text.centered(label, x + w / 2f, y + (h - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.LIGHT ? 0xFFFFFFFF : Theme.BG_TOP);
            float inset = w * (0.14f - 0.08f * f);
            RenderUtil.beam(x + inset, y + h + 1.6f, w - inset * 2, Theme.ACCENT);
        } else {
            Theme.card(x, y, w, h, 5, RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));
            Text.centered(label, x + w / 2f, y + (h - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));
            if (f > 0.05f) RenderUtil.beam(x + w * 0.2f, y + h + 1.2f, w * 0.6f, Theme.alpha(Theme.ACCENT, (int) (255 * f)));
        }
        return over;
    }

    private float[] clipRect;

    protected void clip(float x, float y, float w, float h) {
        if (clipRect != null) RenderUtil.endScissor();
        clipRect = new float[]{x, y, w, h};
        RenderUtil.scissor(x, y, w, h);
    }

    protected void unclip() {
        if (clipRect != null) RenderUtil.endScissor();
        clipRect = null;
    }

    private final java.util.ArrayDeque<float[]> clipStack = new java.util.ArrayDeque<>();

    protected void pushClip(float x, float y, float w, float h) {
        clipStack.push(clipRect == null ? new float[0] : clipRect);
        if (clipRect != null) {
            float x2 = Math.min(x + w, clipRect[0] + clipRect[2]), y2 = Math.min(y + h, clipRect[1] + clipRect[3]);
            x = Math.max(x, clipRect[0]);
            y = Math.max(y, clipRect[1]);
            w = Math.max(0, x2 - x);
            h = Math.max(0, y2 - y);
        }
        clip(x, y, w, h);
    }

    protected void popClip() {
        float[] prev = clipStack.isEmpty() ? new float[0] : clipStack.pop();
        if (prev.length == 0) unclip();
        else clip(prev[0], prev[1], prev[2], prev[3]);
    }
}
