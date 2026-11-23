package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.HudModule;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.List;

/**
 * Drag HUD elements around. Snaps to screen edges, the centre lines and other elements
 * (hold Ctrl/Cmd to disable snapping). Scroll to resize, right-click resets size.
 */
public class HudEditorScreen extends GuiScreen {
    private static final int SNAP = 5;

    private final GuiScreen parent;
    private HudModule dragging;
    private int dragOffX, dragOffY;
    private Integer guideX, guideY;

    public HudEditorScreen(GuiScreen parent) { this.parent = parent; }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (mc.theWorld == null) RenderUtil.gradient(0, 0, width, height, 0xFF0E0D16, 0xFF1A1530);
        else RenderUtil.rect(0, 0, width, height, 0x40000000);

        // faint centre lines
        RenderUtil.rect(width / 2f - 0.5f, 0, 1, height, 0x14FFFFFF);
        RenderUtil.rect(0, height / 2f - 0.5f, width, 1, 0x14FFFFFF);

        ScaledResolution sr = new ScaledResolution(mc);
        HudModule hovered = dragging != null ? dragging : hudAt(sr, mouseX, mouseY);
        for (HudModule m : VortexClient.modules.hud()) {
            if (!m.isEnabled() || m.getWidth(true) <= 0) continue;
            int x = m.screenX(sr, true), y = m.screenY(sr, true);
            int w = m.scaledWidth(true), h = m.scaledHeight(true);
            boolean hot = m == hovered;
            RenderUtil.rect(x - 2, y - 2, w + 4, h + 4, hot ? 0x308A7CFF : 0x14FFFFFF);
            RenderUtil.outline(x - 2, y - 2, w + 4, h + 4, 1, hot ? RenderUtil.ACCENT : 0x50FFFFFF);
            m.draw(sr, true);
            if (hot) {
                String label = m.getName() + "  " + Math.round(m.getScale() * 100) + "%";
                float ly = y - 13 < 0 ? y + h + 4 : y - 13;
                RenderUtil.roundedRect(x - 2, ly, RenderUtil.width(label) + 8, 11, 3, 0xE0121119);
                RenderUtil.text(label, x + 2, ly + 2, RenderUtil.TEXT);
            }
        }
        GlStateManager.color(1f, 1f, 1f, 1f);

        if (dragging != null) {
            if (guideX != null) RenderUtil.rect(guideX - 0.5f, 0, 1, height, RenderUtil.ACCENT);
            if (guideY != null) RenderUtil.rect(0, guideY - 0.5f, width, 1, RenderUtil.ACCENT);
        }

        // top bar
        boolean backHover = RenderUtil.inside(mouseX, mouseY, width / 2f - 50, 6, 100, 18);
        RenderUtil.roundedRect(width / 2f - 50, 6, 100, 18, 9, backHover ? 0xFF9A8DFF : RenderUtil.ACCENT);
        RenderUtil.textCentered(parent instanceof ModMenuScreen ? "Back to Mods" : "Open Mods", width / 2f, 11, 0xFFFFFFFF);

        String hint = "Drag to move  ·  Scroll to resize  ·  Right-click resets size  ·  R resets all  ·  Hold Ctrl for free move";
        RenderUtil.textCentered(hint, width / 2f, height - 12, RenderUtil.MUTED);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private HudModule hudAt(ScaledResolution sr, int mx, int my) {
        List<HudModule> hud = VortexClient.modules.hud();
        for (int i = hud.size() - 1; i >= 0; i--) {
            HudModule m = hud.get(i);
            if (!m.isEnabled() || m.getWidth(true) <= 0) continue;
            int x = m.screenX(sr, true), y = m.screenY(sr, true);
            if (RenderUtil.inside(mx, my, x - 2, y - 2, m.scaledWidth(true) + 4, m.scaledHeight(true) + 4)) return m;
        }
        return null;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (button == 0 && RenderUtil.inside(mouseX, mouseY, width / 2f - 50, 6, 100, 18)) {
            mc.displayGuiScreen(parent instanceof ModMenuScreen ? parent : new ModMenuScreen(parent));
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        HudModule m = hudAt(sr, mouseX, mouseY);
        if (m == null) return;
        if (button == 0) {
            dragging = m;
            dragOffX = mouseX - m.screenX(sr, true);
            dragOffY = mouseY - m.screenY(sr, true);
        } else if (button == 1) {
            m.scale.reset();
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        if (dragging == null) return;
        int w = dragging.scaledWidth(true), h = dragging.scaledHeight(true);
        int nx = clamp(mouseX - dragOffX, 0, Math.max(0, width - w));
        int ny = clamp(mouseY - dragOffY, 0, Math.max(0, height - h));
        guideX = null;
        guideY = null;

        if (!isCtrlKeyDown()) {
            ScaledResolution sr = new ScaledResolution(mc);
            // candidate lines: screen edges, screen centre, other elements' edges and centres
            int bestDx = SNAP + 1, bestDy = SNAP + 1, snapX = nx, snapY = ny;
            int[][] xs = {{0, 0}, {width, 0}, {width / 2, 1}};
            int[][] ys = {{0, 0}, {height, 0}, {height / 2, 1}};
            for (int[] c : xs) { int[] r = snap1(nx, w, c[0], bestDx); if (r != null) { bestDx = r[0]; snapX = r[1]; guideX = c[0]; } }
            for (int[] c : ys) { int[] r = snap1(ny, h, c[0], bestDy); if (r != null) { bestDy = r[0]; snapY = r[1]; guideY = c[0]; } }
            for (HudModule o : VortexClient.modules.hud()) {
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
    }

    /** Tries aligning the element's start, centre or end to {@code line}. Returns {distance, newPos} if closer than {@code best}. */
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
        guideX = guideY = null;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * width / mc.displayWidth;
        int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        HudModule m = hudAt(new ScaledResolution(mc), mx, my);
        if (m != null) m.scale.set(m.scale.get() + (wheel > 0 ? 0.1 : -0.1));
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_R) {
            for (HudModule m : VortexClient.modules.hud()) m.resetPosition();
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
        else if (keyCode == VortexClient.OPEN_MENU.getKeyCode()) mc.displayGuiScreen(null);
    }

    @Override
    public void onGuiClosed() {
        VortexClient.config.save(VortexClient.modules);
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private static int clamp(int v, int min, int max) { return v < min ? min : (v > max ? max : v); }
}
