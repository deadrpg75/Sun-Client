package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.emote.Emote;
import com.vortexclient.emote.Emotes;
import com.vortexclient.util.UiSound;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Hold B: a radial menu of emotes over the Cherry Grove scene of your theme, with your skin in the middle
 * previewing the one you point at. Let go of B (or click) to play it; 1-5 pick directly; the centre cancels.
 */
public class EmoteWheel extends GuiScreen {
    private static final Emote[] EMOTES = Emote.values();
    private final long opened = System.currentTimeMillis();
    /** Opened from the lobby: the emote plays on your lobby character and the lobby comes back. */
    private final VortexMainMenu lobby;

    /** Opened by holding B (let go to play); false when opened with a click (then click or 1-5 picks). */
    private final boolean held;

    public EmoteWheel() { this(null, true); }

    public EmoteWheel(VortexMainMenu lobby, boolean held) { this.lobby = lobby; this.held = held; }
    private final float[] pop = new float[EMOTES.length];
    private int hovered = -1;
    private long hoverSince = System.currentTimeMillis();
    private boolean done;
    /** Design checks: pretend the mouse points at this slice and B is held. */
    public int testHover = -1;

    @Override
    public void initGui() { Theme.applySaved(); }

    @Override
    public void updateScreen() {
        int key = VortexClient.EMOTES.getKeyCode();
        if (testHover >= 0 || com.vortexclient.util.AutoShot.enabled() || !held) return;
        if (!done && key > 0 && !Keyboard.isKeyDown(key) && System.currentTimeMillis() - opened > 120) choose(hovered);
    }

    private void choose(int i) {
        if (done) return;
        done = true;
        if (lobby != null) {
            mc.displayGuiScreen(lobby);
            if (i >= 0) { UiSound.click(); lobby.playEmote(EMOTES[i]); }
            return;
        }
        mc.displayGuiScreen(null);
        if (i >= 0) { UiSound.click(); Emotes.play(EMOTES[i]); }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0) choose(hovered);
        else if (button == 1) choose(-1);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) { choose(-1); return; }
        if (key >= Keyboard.KEY_1 && key < Keyboard.KEY_1 + EMOTES.length) choose(key - Keyboard.KEY_1);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.currentTimeMillis();
        float in = Math.min(1f, (now - opened) / 220f);
        float ease = 1 - (1 - in) * (1 - in) * (1 - in);

        // the scene of your theme, dimmed so the wheel reads
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        Scenery.draw(0, 0, width, height, 0.55f);
        RenderUtil.gradient(0, 0, width, height, Theme.alpha(0x000000, (int) (0x55 * ease)), Theme.alpha(0x000000, (int) (0x99 * ease)));

        float cx = width / 2f, cy = height / 2f + 6;
        float R = Math.min(width, height) * 0.36f * (0.9f + 0.1f * ease), r = R * 0.5f;

        // which slice the mouse points at (none near the centre)
        float dx = mouseX - cx, dy = mouseY - cy;
        int h = -1;
        if (dx * dx + dy * dy > (r * 0.45f) * (r * 0.45f)) {
            double a = Math.toDegrees(Math.atan2(dy, dx)) + 90 + 360.0 / EMOTES.length / 2;
            h = (int) (((a % 360) + 360) % 360 / (360.0 / EMOTES.length));
        }
        if (testHover >= 0) h = testHover;
        if (h != hovered) { hovered = h; hoverSince = now; }

        float slice = 360f / EMOTES.length, gap = 2.2f;
        for (int i = 0; i < EMOTES.length; i++) {
            pop[i] += ((i == hovered ? 1f : 0f) - pop[i]) * 0.35f;
            float p = pop[i];
            float a0 = -90 - slice / 2 + i * slice + gap / 2, a1 = a0 + slice - gap;
            float rr = R + p * 6;
            int glassIn = Theme.alpha(0x000000, (int) (0x70 * ease)), glassOut = Theme.alpha(0x000000, (int) (0x48 * ease));
            int hotIn = Theme.alpha(Theme.SUN_B, (int) (0xE6 * ease)), hotOut = Theme.alpha(Theme.SUN_A, (int) (0xF0 * ease));
            RenderUtil.ringSegment(cx, cy, r, rr, a0, a1, RenderUtil.lerpColor(glassIn, hotIn, p), RenderUtil.lerpColor(glassOut, hotOut, p));
            RenderUtil.ringSegment(cx, cy, rr - 1.2f, rr, a0, a1, Theme.alpha(0xFFFFFF, (int) ((0x30 + 0x70 * p) * ease)), Theme.alpha(0xFFFFFF, (int) ((0x30 + 0x70 * p) * ease)));

            double mid = Math.toRadians((a0 + a1) / 2);
            float lr = (r + rr) / 2f;
            float lx = cx + (float) Math.cos(mid) * lr, ly = cy + (float) Math.sin(mid) * lr;
            int ink = p > 0.5f ? 0xFF1A1208 : 0xFFFFFFFF;
            float ts = 9.5f + p * 0.8f;
            Text.centered(EMOTES[i].title, lx, ly - Text.height(ts) / 2f - 3, ts, Text.DISPLAY, Theme.alpha(ink, (int) (0xFF * ease)));
            Text.centered(EMOTES[i].line, lx, ly + 5, 6.5f, Text.MEDIUM, Theme.alpha(p > 0.5f ? 0x3A2410 : 0xD8D8E0, (int) (0xFF * ease)));
            Text.centered(String.valueOf(i + 1), lx, ly - Text.height(ts) / 2f - 13, 6f, Text.SEMIBOLD, Theme.alpha(p > 0.5f ? 0x3A2410 : 0x9A9AB0, (int) (0xFF * ease)));
        }

        // the middle: your skin, previewing the emote you point at
        RenderUtil.circle(cx, cy, r - 3, Theme.alpha(0x000000, (int) (0x55 * ease)));
        RenderUtil.ringSegment(cx, cy, r - 4, r - 3, 0, 360, Theme.alpha(0xFFFFFF, (int) (0x40 * ease)), Theme.alpha(0xFFFFFF, (int) (0x40 * ease)));
        Emote preview = hovered >= 0 ? EMOTES[hovered] : null;
        float t = (now - hoverSince) / 1000f;
        float modelH = r * 1.25f;
        float lookYaw = Math.max(-35, Math.min(35, (mouseX - cx) / 4f)), lookPitch = Math.max(-20, Math.min(20, (mouseY - cy) / 6f));
        // a soft shadow on the "ground" inside the circle
        for (int i = 0; i < 4; i++) RenderUtil.roundedRect(cx - modelH * 0.22f + i * 2, cy + modelH * 0.5f - 1 + i * 0.4f, modelH * 0.44f - i * 4, 3.5f - i * 0.6f, 2, 0x22000000);
        PlayerPreview.draw(cx, cy + modelH * 0.5f, modelH * ease, -12 + (preview == null ? lookYaw * 0.4f : 0),
                preview == null ? lookYaw * 0.6f : 0, preview == null ? lookPitch : 0, preview, t);
        String name = mc.getSession().getUsername();
        float nw = Text.width(name, 6.5f, Text.SEMIBOLD) + 12;
        RenderUtil.roundedRect(cx - nw / 2f, cy + modelH * 0.5f + 5, nw, 11, 5.5f, Theme.alpha(0x000000, 0x88));
        Text.centered(name, cx, cy + modelH * 0.5f + 5 + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, 0xFFFFFFFF);

        // header + hint
        String eb = "EMOTES";
        Text.centered(eb, cx, cy - R - 30, 7, Text.BOLD, Theme.alpha(Theme.SUN_A, (int) (0xFF * ease)));
        String title = preview != null ? preview.title : "Pick an emote";
        Text.centered(title, cx, cy - R - 21, 13, Text.DISPLAY, Theme.alpha(0xFFFFFF, (int) (0xFF * ease)));
        String hint = !held ? "Click an emote or press 1-5  ·  Esc closes" : "Let go of B to play  ·  1-5 or click  ·  middle cancels  ·  moving stops it";
        Text.centered(hint, cx, cy + R + 14, 6.5f, Text.MEDIUM, Theme.alpha(0xE0E0EA, (int) (0xCC * ease)));
        if (Mouse.isGrabbed()) Mouse.setGrabbed(false);
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
