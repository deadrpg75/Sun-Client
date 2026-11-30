package com.sunclient.gui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Base for Sun Client screens: immediate-mode UI. While drawing, a screen registers click regions (with what
 * they do); clicks, drags and scrolls are matched against the regions of the last frame. Hover and press
 * states ease with time so everything moves smoothly at any frame rate.
 */
public abstract class SunScreen extends Screen {
    protected final Screen parent;
    protected final long opened = System.currentTimeMillis();
    protected int mouseX, mouseY;

    private static final class Hit {
        final String id; final int x, y, w, h; final Runnable click; final Consumer<double[]> drag;
        Hit(String id, int x, int y, int w, int h, Runnable click, Consumer<double[]> drag) {
            this.id = id; this.x = x; this.y = y; this.w = w; this.h = h; this.click = click; this.drag = drag;
        }
        boolean in(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    private List<Hit> hits = new ArrayList<>(), building = new ArrayList<>();
    private final Map<String, Float> ease = new HashMap<>();
    private long lastFrame;
    protected float dt;
    private Hit dragging;
    /** The text field that has focus (by id) and its editor. */
    protected String focused;
    protected final Map<String, StringBuilder> fields = new HashMap<>();

    protected SunScreen(String title, Screen parent) {
        super(Component.literal(title));
        this.parent = parent;
    }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override public boolean isPauseScreen() { return true; }

    /** 0..1 since the screen opened (for the opening animation). */
    protected float openT() { return Math.min(1f, (System.currentTimeMillis() - opened) / 220f); }

    protected static float out(float t) { t = Math.max(0, Math.min(1, t)); return 1 - (1 - t) * (1 - t) * (1 - t); }

    @Override
    public final void render(GuiGraphics g, int mx, int my, float partial) {
        Theme.refresh();
        long now = System.currentTimeMillis();
        dt = lastFrame == 0 ? 16 : Math.min(100, now - lastFrame);
        lastFrame = now;
        mouseX = mx; mouseY = my;
        building = new ArrayList<>();
        draw(g, mx, my, partial);
        hits = building;
    }

    /** Called instead of render: draw everything, registering regions with {@link #region}. */
    protected abstract void draw(GuiGraphics g, int mx, int my, float partial);

    /** A clickable area; returns how hovered it is (eased 0..1). */
    protected float region(String id, int x, int y, int w, int h, Runnable click) {
        return region(id, x, y, w, h, click, null);
    }

    protected float region(String id, int x, int y, int w, int h, Runnable click, Consumer<double[]> drag) {
        Hit hit = new Hit(id, x, y, w, h, click, drag);
        building.add(hit);
        boolean hover = hit.in(mouseX, mouseY) && topmost(hit);
        return eased(id, hover);
    }

    private boolean topmost(Hit h) {
        // regions registered later this frame (drawn on top) win; the previous frame's list is good enough here
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit o = hits.get(i);
            if (o.in(mouseX, mouseY)) return o.id.equals(h.id);
        }
        return true;
    }

    /** Eases a named value toward 1 when {@code on}, else 0 (about 120 ms). */
    protected float eased(String id, boolean on) {
        float v = ease.getOrDefault(id, on ? 0f : 0f);
        float k = Math.min(1f, dt / 90f);
        v += ((on ? 1f : 0f) - v) * k;
        if (Math.abs(v - (on ? 1 : 0)) < 0.01f) v = on ? 1 : 0;
        ease.put(id, v);
        return v;
    }

    protected float easeTo(String id, float target, float ms) {
        float v = ease.getOrDefault(id, target);
        float k = Math.min(1f, dt / ms);
        v += (target - v) * k;
        ease.put(id, v);
        return v;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() != 0) return super.mouseClicked(e, doubleClick);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.in(e.x(), e.y())) {
                if (h.drag != null) { dragging = h; h.drag.accept(new double[]{e.x(), e.y(), 0}); }
                if (h.click != null) { click(); h.click.run(); }
                if (focused != null && !h.id.equals("field:" + focused)) focused = null;
                return true;
            }
        }
        focused = null;
        clickedNothing(e.x(), e.y());
        return true;
    }

    protected void clickedNothing(double x, double y) {}

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging != null) { dragging.drag.accept(new double[]{e.x(), e.y(), 1}); return true; }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (dragging != null) { dragging.drag.accept(new double[]{e.x(), e.y(), 2}); dragging = null; return true; }
        return super.mouseReleased(e);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (focused != null) {
            StringBuilder sb = fields.get(focused);
            if (sb != null) {
                if (e.key() == GLFW.GLFW_KEY_BACKSPACE && sb.length() > 0) { sb.setLength(sb.length() - 1); fieldChanged(focused); return true; }
                if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) { fieldDone(focused); focused = null; return true; }
                if (e.key() == GLFW.GLFW_KEY_ESCAPE) { focused = null; return true; }
                if (e.key() == GLFW.GLFW_KEY_V && (e.modifiers() & (GLFW.GLFW_MOD_SUPER | GLFW.GLFW_MOD_CONTROL)) != 0) {
                    sb.append(minecraft.keyboardHandler.getClipboard().replace("\n", ""));
                    fieldChanged(focused);
                    return true;
                }
                return true;
            }
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (focused != null) {
            StringBuilder sb = fields.get(focused);
            if (sb != null && sb.length() < 200 && e.codepoint() >= 32) {
                sb.appendCodePoint(e.codepoint());
                fieldChanged(focused);
                return true;
            }
        }
        return super.charTyped(e);
    }

    protected void fieldChanged(String id) {}
    protected void fieldDone(String id) {}

    protected void click() {
        if (ClientSettings.get().clickSounds)
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.25f));
    }

    // ------------------------------------------------------------------ widgets

    /** A pill toggle switch (36 x 18); the knob slides. */
    protected void toggle(GuiGraphics g, String id, int x, int y, boolean on, Runnable flip) {
        float hv = region(id, x, y, 30, 16, flip);
        float t = easeTo(id + ":knob", on ? 1 : 0, 70);
        int track = Draw.mix(Theme.light ? 0xFFD5DAE2 : 0xFF2A3360, Theme.ACCENT, t);
        Draw.round(g, x, y, 30, 16, 8, Draw.mix(track, Theme.TEXT, hv * 0.08f));
        int kx = x + 2 + Math.round(t * 14);
        Draw.shadow(g, kx, y + 2, 12, 12, 6, 2, 0x40000000);
        Draw.round(g, kx, y + 2, 12, 12, 6, 0xFFFFFFFF);
    }

    /** A slider for a value in [min, max]. */
    protected void slider(GuiGraphics g, String id, int x, int y, int w, double value, double min, double max, java.util.function.DoubleConsumer set) {
        float hv = region(id, x - 4, y - 6, w + 8, 16, null, p -> {
            double f = Math.max(0, Math.min(1, (p[0] - x) / w));
            set.accept(min + f * (max - min));
        });
        float f = (float) ((value - min) / (max - min));
        Draw.round(g, x, y, w, 4, 2, Theme.light ? 0x2618212E : 0x30F1ECF6);
        Draw.round(g, x, y, Math.max(4, Math.round(w * f)), 4, 2, Theme.ACCENT);
        int kx = x + Math.round(w * f) - 5;
        Draw.shadow(g, kx, y - 3, 10, 10, 5, 2, 0x40000000);
        Draw.round(g, kx, y - 3, 10, 10, 5, Draw.mix(0xFFFFFFFF, Theme.ACCENT, hv * 0.15f));
    }

    /** A text field (single line). */
    protected void field(GuiGraphics g, String id, int x, int y, int w, int h, String placeholder) {
        StringBuilder sb = fields.computeIfAbsent(id, k -> new StringBuilder());
        boolean f = id.equals(focused);
        float hv = region("field:" + id, x, y, w, h, () -> focused = id);
        Draw.round(g, x, y, w, h, 6, Draw.mix(Theme.light ? 0xA0FFFFFF : 0x40000000, Theme.light ? 0xFFFFFFFF : 0x60000000, hv));
        Draw.outline(g, x, y, w, h, 6, f ? Theme.ACCENT : Theme.BORDER_STRONG);
        String s = sb.toString();
        if (s.isEmpty() && !f) Text.draw(g, placeholder, Text.UI, x + 8, y + (h - 8) / 2, Theme.FAINT);
        else {
            String shown = Text.fit(s, Text.UI, w - 18);
            Text.draw(g, shown, Text.UI, x + 8, y + (h - 8) / 2, Theme.TEXT);
            if (f && (System.currentTimeMillis() / 500) % 2 == 0) {
                int cx = x + 8 + Text.width(shown, Text.UI) + 1;
                g.fill(cx, y + 5, cx + 1, y + h - 5, Theme.ACCENT);
            }
        }
    }

    protected String fieldText(String id) { StringBuilder sb = fields.get(id); return sb == null ? "" : sb.toString(); }

    protected void setField(String id, String v) { fields.put(id, new StringBuilder(v)); }

    /** A rounded button; primary = ink body with a glowing line. Returns the hover amount. */
    protected float button(GuiGraphics g, String id, String label, int x, int y, int w, int h, boolean primary, Runnable click) {
        float hv = region(id, x, y, w, h, click);
        int lift = Math.round(hv);
        if (primary) {
            Draw.shadow(g, x, y + 1, w, h, h / 2, 4, Draw.alpha(Theme.ACCENT, 0.25f + 0.35f * hv));
            Draw.round(g, x, y - lift, w, h, h / 2, Theme.PRIMARY_BG);
            int bw = Math.round(w * (0.35f + 0.25f * hv));
            Draw.hgradient(g, x + (w - bw) / 2, y - lift + h - 2, bw / 2, 1, Draw.alpha(Theme.ACCENT, 0), Theme.ACCENT);
            Draw.hgradient(g, x + w / 2, y - lift + h - 2, bw / 2, 1, Theme.ACCENT, Draw.alpha(Theme.ACCENT, 0));
            Text.centered(g, label, Text.UI_BOLD, x + w / 2, y - lift + (h - 8) / 2, Theme.PRIMARY_FG);
        } else {
            Draw.round(g, x, y, w, h, h / 2, Draw.mix(Theme.light ? 0x90FFFFFF : 0x30FFFFFF, Theme.light ? 0xFFFFFFFF : 0x50FFFFFF, hv));
            Draw.outline(g, x, y, w, h, h / 2, Theme.BORDER_STRONG);
            Text.centered(g, label, Text.UI, x + w / 2, y + (h - 8) / 2, Theme.TEXT);
        }
        return hv;
    }

    /** The Sun Client mark: a half-risen sun over a horizon line. */
    protected static void logo(GuiGraphics g, int x, int y, int size, int color) {
        int r = size / 2;
        Draw.round(g, x, y, size, size, r, Draw.alpha(color, 0.18f));
        Draw.round(g, x + size / 4, y + size / 4, size / 2, size / 2, size / 4, color);
        g.fill(x + 1, y + size / 2 + 1, x + size - 1, y + size / 2 + 2, Theme.light ? 0xFFF6F1EC : 0xFF0C1630);
        g.fill(x + size / 4, y + size / 2 + 2, x + size * 3 / 4, y + size * 3 / 4 + 1, Draw.alpha(color, 0.35f));
    }

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("sunclient", path); }
}
