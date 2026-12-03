package com.vortexclient.gui;

import com.vortexclient.util.UiSound;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Base for the Vortex menus: themed backdrop, a header with a back button, click areas registered
 * while drawing, hover fades, mouse-wheel scrolling and Esc to go back.
 */
public abstract class VortexScreen extends GuiScreen {
    protected final GuiScreen parent;
    private final List<Object[]> hits = new ArrayList<Object[]>();   // {float[] rect, Runnable left, Runnable right}
    private final Map<String, Float> fades = new HashMap<String, Float>();
    protected int mx, my;
    /** Left mouse button held. */
    protected boolean mouseDown;
    protected float scroll, scrollTarget, scrollMax;

    protected VortexScreen(GuiScreen parent) { this.parent = parent; }

    // ------------------------------------------------------------------ panel mode

    /**
     * Panel screens (Solar Mods) are a centred card over the screen behind them instead of a full-screen page, and
     * keep the same physical size whatever the GUI scale is (one layout unit = {@link #PANEL_POINTS} screen points).
     */
    protected boolean panel() { return false; }

    public static final float PANEL_POINTS = 1.6f, PANEL_W = 660, PANEL_H = 390;
    private float panelX, panelY, ui = 1f;

    /** What shows behind the panel: the screen it was opened from (the HUD editor). */
    protected void drawUnder(float pt) {
        if (parent == null) { drawBackdrop(); return; }
        if (parent.width != width || parent.height != height) parent.setWorldAndResolution(mc, width, height);
        parent.drawScreen(-1, -1, pt);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        stepScroll();
        mouseDown = Mouse.isButtonDown(0);
        if (!panel()) {
            hits.clear();
            mx = mouseX;
            my = mouseY;
            drawBackdrop();
            render(partialTicks);
            GlStateManager.color(1f, 1f, 1f, 1f);
            return;
        }
        int realW = width, realH = height;
        ui = PANEL_POINTS / RenderUtil.pointsPerUnit();
        float pw = Math.min(PANEL_W, realW / ui - 24), ph = Math.min(PANEL_H, realH / ui - 24);
        panelX = (realW - pw * ui) / 2f;
        panelY = (realH - ph * ui) / 2f;
        HudEditorScreen.covered = new float[]{panelX, panelY, pw * ui, ph * ui};
        drawUnder(partialTicks);
        org.lwjgl.opengl.GL11.glClear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
        hits.clear();
        RenderUtil.rect(0, 0, realW, realH, Theme.LIGHT ? 0x40000000 : 0x60000000);
        GlStateManager.pushMatrix();
        GlStateManager.translate(panelX, panelY, 0);
        GlStateManager.scale(ui, ui, 1);
        RenderUtil.clipTransform(panelX, panelY, ui);
        width = Math.round(pw);
        height = Math.round(ph);
        mx = (int) ((mouseX - panelX) / ui);
        my = (int) ((mouseY - panelY) / ui);
        try {
            // clicks outside the card close it
            hits.add(new Object[]{new float[]{-10000, -10000, 30000, 30000}, new Runnable() { public void run() { back(); } }, null});
            hits.add(new Object[]{new float[]{0, 0, width, height}, null, null});
            drawPanel();
            render(partialTicks);
        } finally {
            width = realW;
            height = realH;
            RenderUtil.clipTransform(0, 0, 1f);
            RenderUtil.endScissor();
            GlStateManager.popMatrix();
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
    }

    /** The panel's background. */
    protected void drawPanel() { MenuStyle.box(0, 0, width, height, 10, MenuStyle.background(), 0x38FFFFFF); }

    /** Themed backdrop, or a tint over the world in game. */
    protected void drawBackdrop() {
        if (mc.theWorld == null) Theme.backdrop(width, height);
        else Theme.worldBackground(width, height);
    }

    /** Draw the screen's content. */
    protected abstract void render(float partialTicks);

    // ------------------------------------------------------------------ input

    protected boolean hover(float x, float y, float w, float h) { return RenderUtil.inside(mx, my, x, y, w, h); }

    /** Registers a click area; later registrations win when they overlap. Returns whether it's hovered. */
    protected boolean hit(float x, float y, float w, float h, Runnable left) { return hit(x, y, w, h, left, null); }

    protected boolean hit(float x, float y, float w, float h, Runnable left, Runnable right) {
        if (clipRect != null) { // only the visible part of a scrolled item is clickable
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
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (panel()) { mouseX = (int) ((mouseX - panelX) / ui); mouseY = (int) ((mouseY - panelY) / ui); }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] h = hits.get(i);
            float[] r = (float[]) h[0];
            if (!RenderUtil.inside(mouseX, mouseY, r[0], r[1], r[2], r[3])) continue;
            Runnable action = (Runnable) (button == 1 ? h[2] : button == 0 ? h[1] : null);
            if (action != null) {
                UiSound.click();
                action.run();
            }
            return;
        }
        onEmptyClick(mouseX, mouseY, button);
    }

    protected void onEmptyClick(int mouseX, int mouseY, int button) {}

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) { wheelLines = Math.abs(wheel) / 120f; onScroll(wheel > 0 ? -1 : 1); }   // LWJGL: 120 per line
    }

    /** Lines the last wheel event moved (a notch = 1, trackpads send small, accelerated amounts). */
    protected float wheelLines = 1;
    private long scrollLast;

    /** Scrolls by the wheel's real amount, so trackpads glide and a mouse notch is 28 units. */
    protected void onScroll(int dir) { scrollTarget += dir * 28 * Math.max(0.05f, Math.min(8f, wheelLines)); }

    /** Eases {@code scroll} towards its target on the clock (same feel at 60 or 1000 FPS). */
    private void stepScroll() {
        scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget));
        long now = System.nanoTime();
        float dt = scrollLast == 0 ? 0.016f : Math.min(0.1f, (now - scrollLast) / 1e9f);
        scrollLast = now;
        float d = scrollTarget - scroll;
        scroll = Math.abs(d) < 0.05f ? scrollTarget : scroll + d * (1f - (float) Math.exp(-dt * 18f));
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) back();
    }

    protected void back() { mc.displayGuiScreen(parent); }

    @Override
    public boolean doesGuiPauseGame() { return mc.theWorld != null && parent != null; }

    // ------------------------------------------------------------------ pieces

    /** Back pill + title + optional subtitle at the top. Returns the y where content can start. */
    protected float header(String title, String subtitle) {
        float pad = pad();
        float bw = Text.width("Back", 7.5f, Text.SEMIBOLD) + 22;
        boolean over = hit(pad, pad, bw, 16, new Runnable() { public void run() { back(); } });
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

    /** Rounded button. {@code primary} uses the accent colour. Returns true when hovered. */
    protected boolean button(String key, String label, float x, float y, float w, float h, boolean primary, Runnable action) {
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        if (primary) {
            // Horizon primary: ink body with the glowing sun beam underneath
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

    /** Clips drawing to a rectangle (GUI units). */
    private float[] clipRect;

    protected void clip(float x, float y, float w, float h) {
        clipRect = new float[]{x, y, w, h};
        RenderUtil.scissor(x, y, w, h);
    }

    protected void unclip() {
        clipRect = null;
        RenderUtil.endScissor();
    }

    private final java.util.ArrayDeque<float[]> clipStack = new java.util.ArrayDeque<float[]>();

    /** Clip inside the current clip (if any); undo with {@link #popClip()}. */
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
