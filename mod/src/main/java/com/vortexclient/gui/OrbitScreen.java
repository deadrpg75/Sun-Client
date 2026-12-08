package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import com.vortexclient.module.Module;
import com.vortexclient.util.UiSound;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;

/**
 * The Right Shift menu: a sun with six planets around it. Hold Right Shift, move the mouse toward a planet and let go
 * to open it; a quick tap leaves the orbit open to click. The planet you point at is previewed in a card on the right.
 */
public class OrbitScreen extends GuiScreen {
    private static final String[] NAMES = {"Mods", "Sol AI", "Sunmarket", "Locker", "Waypoints", "HUD", "Settings"};
    private static final String[] ICONS = {"mods", "solar", "solar_flare", "cosmetics", "waypoints", "edit_hud", "settings"};
    private static final String[] TEXT = {
            "Turn mods on and off, pick a setup and tune every option.",
            "Your coach watches your fights and turns mistakes into drills.",
            "Capes, emotes, poses and bundles. Try anything on before you buy.",
            "Capes, your name tag sun and what others see on you.",
            "Your saved spots in this world, with beams you can see from afar.",
            "Move, resize and restyle every HUD element on screen.",
            "Theme, Retina, sound, keybinds and SunNet."};
    /** Degrees around the sun, 0 = right, clockwise (screen y points down). */
    private static final float[] ANGLE = new float[7];
    static { for (int i = 0; i < ANGLE.length; i++) ANGLE[i] = -90 + i * 360f / ANGLE.length; }

    /** Screenshot tests: force the pointed planet (-1 = follow the mouse) and the open animation (0..1, -1 = clock). */
    public static int testPick = -1;
    public static float testOpen = -1;

    private final long openedAt = System.currentTimeMillis();
    private boolean held;
    private int startX = Integer.MIN_VALUE, startY;
    private int pick = -1;
    private final float[] hover = new float[NAMES.length];
    private float cardFade, cardFor = -1;
    private int shown = -1;
    private long last;

    @Override
    public void initGui() {
        int key = VortexClient.OPEN_MENU.getKeyCode();
        held = key > 0 && Keyboard.isKeyDown(key);
    }

    private float open() {
        if (testOpen >= 0) return testOpen;
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 280f);
        float u = 1 - t;
        return 1 - u * u * u;
    }

    private static float q(float v) { return Math.round(v * 2f) / 2f; }

    // ------------------------------------------------------------------ layout

    private float S, R, cx, cy, br, sunR, cardX, cardY, cardW, cardH;
    private boolean card;

    private void layout() {
        S = Math.min(height, width * 0.62f);
        card = width >= height * 1.45f;
        R = S * 0.31f;
        br = Math.max(11, S * 0.055f);
        sunR = S * 0.1f;
        cx = card ? width * 0.36f : width / 2f;
        cy = height / 2f;
        cardW = Math.min(width * 0.31f, S * 0.62f);
        cardH = Math.min(height - 40, S * 0.78f);
        cardX = Math.max(cx + R + br + 30, width * 0.6f);
        cardY = (height - cardH) / 2f;
    }

    private float px(int i, float r) { return cx + (float) Math.cos(Math.toRadians(ANGLE[i])) * r; }

    private float py(int i, float r) { return cy + (float) Math.sin(Math.toRadians(ANGLE[i])) * r; }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float pt) {
        layout();
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float e = open();

        if (startX == Integer.MIN_VALUE) { startX = mouseX; startY = mouseY; }
        pick = pointed(mouseX, mouseY);
        if (testPick >= 0) pick = testPick;
        if (pick >= 0) { cardFor = pick; }
        for (int i = 0; i < hover.length; i++) hover[i] += ((i == pick ? 1 : 0) - hover[i]) * Math.min(1, dt * 14);
        cardFade += ((cardFor >= 0 ? 1 : 0) - cardFade) * Math.min(1, dt * 10);
        if (pick >= 0 && pick != shown) { shown = pick; }

        // the world behind: dimmed toward the edges, warm toward the sun
        RenderUtil.rect(0, 0, width, height, Theme.alpha(0x0A0612, Math.round(0x98 * e)));
        Shape.glow(cx, cy, S * 0.42f, S * 0.5f, Theme.alpha(0x0A0612, Math.round(0x40 * e)));
        Glass.capture();

        float r = R * (0.72f + 0.28f * e);
        // orbit rings and the highlighted arc toward the pointed planet
        Shape.outline(cx - r, cy - r, r * 2, r * 2, r, 0.6f, Theme.alpha(0xFFC896, Math.round(0x40 * e)));
        float r2 = r * 0.62f;
        Shape.outline(cx - r2, cy - r2, r2 * 2, r2 * 2, r2, 0.5f, Theme.alpha(0xFFC896, Math.round(0x22 * e)));
        if (pick >= 0) {
            RenderUtil.ringSegment(cx, cy, r - 0.9f, r + 0.9f, ANGLE[pick] - 13, ANGLE[pick] + 13,
                    Theme.alpha(0xFFB070, Math.round(0xB0 * e)), Theme.alpha(0xFFB070, Math.round(0xB0 * e)));
        }

        // the sun
        float s = sunR * (0.5f + 0.5f * e);
        Shape.glow(cx, cy, s * 1.1f, s * 1.3f, Theme.alpha(0xFF8A5C, Math.round(0x90 * e)));
        Shape.circle(cx, cy, s, Theme.alpha(0xFFE0AD, Math.round(255 * e)), Theme.alpha(0xFF8A5C, Math.round(255 * e)), 0, 0);
        float ls = q(Math.max(6, S * 0.03f));
        Text.centered("SUN", cx, cy - ls * 0.95f, ls, Text.DISPLAY, Theme.alpha(0x2A1206, Math.round(255 * e)));
        float ss = q(Math.max(5, S * 0.019f));
        Text.centered(held ? "release to open" : "last page", cx, cy + ls * 0.3f, ss, Text.SEMIBOLD, Theme.alpha(0x2A1206, Math.round(0xB0 * e)));

        // planets
        float lbl = q(Math.max(6, S * 0.026f)), sub = q(Math.max(5, S * 0.02f));
        for (int i = 0; i < NAMES.length; i++) {
            float h = hover[i], x = px(i, r), y = py(i, r), b = br * (1 + 0.18f * h);
            int a = Math.round(255 * e);
            Shape.shadow(x - b, y - b + b * 0.25f, b * 2, b * 2, b, b * 0.6f, Theme.alpha(0x000000, Math.round(0x60 * e)));
            if (h > 0.02f) Shape.glow(x, y, b, b * 0.9f, Theme.alpha(0xFF8A5C, Math.round(0xA0 * h * e)));
            if (!Glass.draw(x - b, y - b, b * 2, b * 2, b, Theme.alpha(0x181222, 0x90)))
                Shape.circle(x, y, b, Theme.alpha(0x221A30, Math.round(0xD8 * e)), Theme.alpha(0x140E1E, Math.round(0xD8 * e)), 0, 0);
            if (h > 0.02f)
                Shape.circle(x, y, b, Theme.alpha(0xFFC48A, Math.round(255 * h * e)), Theme.alpha(0xFF8A5C, Math.round(255 * h * e)), 0, 0);
            Shape.outline(x - b, y - b, b * 2, b * 2, b, 0.6f,
                    Theme.alpha(RenderUtil.lerpColor(0xFFFFFFFF, 0xFFFFE1BE, h), Math.round((0x30 + 0x90 * h) * e)));
            float is = b * 0.9f;
            RenderUtil.icon(ICONS[i], x - is / 2f, y - is / 2f, is, Theme.alpha(RenderUtil.lerpColor(0xFFF3E3EA, 0xFF2A1206, h), a));
            Text.centered(NAMES[i], x, y + b + 4, lbl, Text.SEMIBOLD, Theme.alpha(RenderUtil.lerpColor(0xFFFFF3EA, 0xFFFFD2A8, h), a));
            Text.centered(subtitle(i), x, y + b + 4 + lbl * 1.3f, sub, Text.REGULAR, Theme.alpha(0xCBB9C6, a));
        }

        if (card && cardFor >= 0) drawCard((int) cardFor, cardFade * e);

        String tip = held ? "Move toward a planet and let go of Right Shift" : "Click a planet · the sun opens your last page · Esc closes";
        float ts = q(Math.max(5.5f, S * 0.021f));
        Text.centered(tip, cx, height - ts * 3.2f, ts, Text.MEDIUM, Theme.alpha(0xE8D8E2, Math.round(0xC8 * e)));
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private String subtitle(int i) {
        ClientSettings s = ClientSettings.get();
        switch (i) {
            case 0: {
                int on = 0;
                for (Module m : VortexClient.modules.all()) if (m.isEnabled()) on++;
                return on + " on";
            }
            case 1: return com.vortexclient.module.mods.SunCoach.INSTANCE != null && com.vortexclient.module.mods.SunCoach.INSTANCE.isEnabled() ? "Coach" : "Off";
            case 2: {
                int sale = 0;
                for (com.vortexclient.gui.lobby.Store.Item it : com.vortexclient.gui.lobby.Store.items()) if (it.was > it.price) sale++;
                return sale > 0 ? sale + " on sale" : "Shop";
            }
            case 3: return "none".equals(s.cape) ? "No cape" : cap(s.cape) + " cape";
            case 4: return "This world";
            case 5: return "Edit layout";
            default: return s.theme == null ? "Theme" : s.theme;
        }
    }

    private static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    /** The preview card: what the pointed planet holds, set like a magazine page. */
    private void drawCard(int i, float f) {
        if (f < 0.02f) return;
        float x = cardX + (1 - f) * 16, y = cardY, w = cardW, h = cardH, rad = Math.max(10, w * 0.06f);
        int a = Math.round(255 * f);
        Shape.shadow(x, y + 10, w, h, rad, 30, Theme.alpha(0x000000, Math.round(0x70 * f)));
        if (!Glass.draw(x, y, w, h, rad, Theme.alpha(0x181222, 0x96)))
            Shape.box(x, y, w, h, rad, Theme.alpha(0x1E1628, Math.round(0xE6 * f)), Theme.alpha(0x140E1C, Math.round(0xE6 * f)), 0, 0);
        Shape.outline(x, y, w, h, rad, 0.6f, Theme.alpha(0xFFFFFF, Math.round(0x22 * f)));

        // art: the planet's icon on a dusk gradient with a soft sun
        float m = w * 0.04f, artH = h * 0.42f, ar = rad * 0.7f;
        Shape.box(x + m, y + m, w - m * 2, artH, ar, Theme.alpha(0x2B1A3D, a), Theme.alpha(0x0C0A14, a), 0, 0);
        float acx = x + w / 2f, acy = y + m + artH / 2f, ir = artH * 0.26f;
        Shape.glow(acx, acy, ir, ir * 1.2f, Theme.alpha(0xFF9A5C, Math.round(0x90 * f)));
        Shape.circle(acx, acy, ir, Theme.alpha(0xFFC48A, a), Theme.alpha(0xFF8A5C, a), 0, 0);
        float is = ir * 1.1f;
        RenderUtil.icon(ICONS[i], acx - is / 2f, acy - is / 2f, is, Theme.alpha(0x2A1206, a));

        float tx = x + w * 0.08f, tw = w * 0.84f, ty = y + m + artH + h * 0.06f;
        float k = q(Math.max(5, w * 0.032f));
        Text.draw(NAMES[i].toUpperCase(java.util.Locale.ROOT), tx, ty, k, Text.BOLD, Theme.alpha(0xFFB36B, a));
        float big = q(Math.max(12, w * 0.13f));
        Text.draw(NAMES[i], tx, ty + k * 1.6f, big, Text.DISPLAY, Theme.alpha(0xFFF3EA, a));
        float body = q(Math.max(6, w * 0.042f));
        float ly = ty + k * 1.6f + big * 1.15f;
        for (String line : Text.wrap(TEXT[i], tw, body, Text.REGULAR)) {
            Text.draw(line, tx, ly, body, Text.REGULAR, Theme.alpha(0xD6C6D2, a));
            ly += body * 1.5f;
        }
        // the open pill
        float bh = body * 2.6f, bw = Text.width("Open", body, Text.SEMIBOLD) + bh * 1.4f, by = y + h - m - bh - h * 0.02f;
        Shape.shadow(tx, by + 3, bw, bh, bh / 2f, 8, Theme.alpha(0xFF8A5C, Math.round(0x60 * f)));
        Shape.box(tx, by, bw, bh, bh / 2f, Theme.alpha(0xFFC48A, a), Theme.alpha(0xFF8A5C, a), 0, 0);
        Text.centered("Open", tx + bw / 2f, by + (bh - Text.height(body)) / 2f, body, Text.SEMIBOLD, Theme.alpha(0x2A1206, a));
        String sub = subtitle(i);
        Text.right(sub, x + w - w * 0.08f, by + (bh - Text.height(body)) / 2f, body, Text.MEDIUM, Theme.alpha(0xBFB0BF, a));
    }

    // ------------------------------------------------------------------ input

    /** The planet under the mouse, else the one the mouse has moved toward since the orbit opened. */
    private int pointed(int mouseX, int mouseY) {
        float r = R;
        for (int i = 0; i < NAMES.length; i++) {
            float dx = mouseX - px(i, r), dy = mouseY - py(i, r);
            if (dx * dx + dy * dy <= br * br * 1.8f) return i;
        }
        float dx = mouseX - startX, dy = mouseY - startY;
        if (dx * dx + dy * dy < (S * 0.05f) * (S * 0.05f)) return mouseOverCard(mouseX, mouseY) ? (int) cardFor : -1;
        double ang = Math.toDegrees(Math.atan2(dy, dx));
        int best = -1;
        double bestD = 999;
        for (int i = 0; i < ANGLE.length; i++) {
            double d = Math.abs(((ang - ANGLE[i]) % 360 + 540) % 360 - 180);
            if (d < bestD) { bestD = d; best = i; }
        }
        return bestD <= 180f / ANGLE.length ? best : -1;
    }

    private boolean mouseOverCard(int mx, int my) {
        return card && cardFor >= 0 && mx >= cardX && mx <= cardX + cardW && my >= cardY && my <= cardY + cardH;
    }

    private GuiScreen target(int i) {
        switch (i) {
            case 0: return new ModMenuScreen(this);
            case 1: return new SolAIScreen(this);
            case 2: return new SunmarketScreen(this);
            case 3: return new CosmeticsScreen(this);
            case 4: return new WaypointsScreen(this);
            case 5: return new HudEditorScreen(this);
            default: return new VortexSettingsScreen(this, true);
        }
    }

    private void go(int i) {
        UiSound.click();
        ClientSettings.get().lastMenu = i == 2 || i == 3 ? "Cosmetics" : i == 4 ? "Waypoints" : i == 6 ? "Settings" : "Mods";
        mc.displayGuiScreen(target(i));
    }

    @Override
    public void handleKeyboardInput() {
        int key = Keyboard.getEventKey(), menu = VortexClient.OPEN_MENU.getKeyCode();
        if (key == menu && menu > 0) {
            if (!Keyboard.getEventKeyState() && held) {
                held = false;
                long ms = System.currentTimeMillis() - openedAt;
                if (pick >= 0 && ms > 120) { go(pick); return; }
            } else if (Keyboard.getEventKeyState() && !held && !Keyboard.isRepeatEvent()) {
                mc.displayGuiScreen(null);
                return;
            }
            return;
        }
        try { super.handleKeyboardInput(); } catch (Exception e) { throw com.vortexclient.util.Sneaky.rethrow(e); }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(null);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;
        float dx = mouseX - cx, dy = mouseY - cy;
        if (dx * dx + dy * dy <= sunR * sunR) { UiSound.click(); mc.displayGuiScreen(SolarMenu.resume(this)); return; }
        for (int i = 0; i < NAMES.length; i++) {
            float ex = mouseX - px(i, R), ey = mouseY - py(i, R);
            if (ex * ex + ey * ey <= br * br * 1.8f) { go(i); return; }
        }
        if (mouseOverCard(mouseX, mouseY) && cardFor >= 0) { go((int) cardFor); return; }
        mc.displayGuiScreen(null);
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
