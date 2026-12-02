package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.util.Skins;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.List;

/**
 * The Sun Client lobby, as on 1.8.9: the Cherry Grove under the tabs (HORIZON, SOLARIUM, SOLSTICE PASS,
 * SUNMARKET, FRIENDS, SOLAR SETTINGS), petals, your character and party on the grass, LONER / ARENA and PLAY.
 */
public final class SunLobby extends VortexScreen {
    private static final String[] TABS = {"HORIZON", "SOLARIUM", "SOLSTICE PASS", "SUNMARKET", "FRIENDS", "SOLAR SETTINGS"};
    private static final int HOME = 0, LOCKER = 1, PASS = 2, MARKET = 3, FRIENDS = 4;
    /** Party slots beside you: x offset (fraction of width), scale. */
    private static final float[][] SLOTS = {{-0.2f, 0.86f}, {0.2f, 0.86f}, {0.34f, 0.74f}};
    private static final String[] LOCKER_CATS = {"Skin", "Themes"};

    private int tab = HOME, mode = 1, lockerCat;
    private float zoom = 1f, knob = -1, passScroll, spinY, dragFrom = Float.NaN;
    private boolean partyOpen;
    private String toast = "";
    private long toastAt;
    private final Petals petals = new Petals();
    private Model.Simple wide, slim;
    private final Field partyField = new Field("Username or Sun ID"), friendField = new Field("Username or Sun ID"), skinField = new Field("Account name");

    public SunLobby() { super(null); }

    @Override public boolean isPauseScreen() { return false; }
    @Override protected void render(float pt) {}

    /** Opens on a tab (screenshot test). */
    public SunLobby show(int t) { tab = t; return this; }
    @Override protected void back() {}

    private void say(String s) { toast = s; toastAt = System.currentTimeMillis(); }

    private void setTab(int t) {
        if (t == 5) { mc.gui.setScreen(HubScreen.settings(this)); return; }
        tab = t;
        partyOpen = false;
    }

    private static float fitZoom(int w, int h) {
        float k = Math.min(w / 760f, h / 430f);
        return k <= 1f ? Math.max(0.6f, Math.min(1f, Math.min(w / 640f, h / 360f))) : Math.round(k * 4f) / 4f;
    }

    // ------------------------------------------------------------------ frame

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float pt) {
        RenderUtil.G = g;
        Theme.pollAuto();
        int realW = width, realH = height;
        Scenery.draw(0, 0, realW, realH, 0.42f);
        stage(g, realW, realH, mouseX);
        RenderUtil.gradient(0, 0, realW, realH * 0.14f, 0x66000000, 0x00000000);
        RenderUtil.gradient(0, realH * 0.82f, realW, realH * 0.18f, 0x00000000, 0x60000000);

        zoom = fitZoom(realW, realH);
        g.pose().pushMatrix();
        g.pose().scale(zoom, zoom);
        width = (int) (realW / zoom);
        height = (int) (realH / zoom);
        mx = (int) (mouseX / zoom);
        my = (int) (mouseY / zoom);
        clearHits();
        try {
            petals.drawCanopy(width, height);
            if (tab == HOME || tab == LOCKER) tags();
            petals.drawFalling(width, height);
            topBar();
            for (Field f : new Field[]{partyField, friendField, skinField}) f.visible = false;
            switch (tab) {
                case HOME: home(); break;
                case LOCKER: locker(); break;
                case PASS: pass(); break;
                case MARKET: market(); break;
                case FRIENDS: friends(); break;
                default: break;
            }
            if (partyOpen) partyPanel();
            long now = System.currentTimeMillis();
            if (!toast.isEmpty() && now - toastAt < 2600) {
                float a = Math.min(1, (2600 - (now - toastAt)) / 300f);
                float tw = Text.width(toast, 8, Text.SEMIBOLD) + 24;
                RenderUtil.roundedRect(width / 2f - tw / 2, height - 46, tw, 18, 9, Theme.alpha(0x14100C, (int) (0xE0 * a)));
                Text.centered(toast, width / 2f, height - 46 + (18 - Text.height(8)) / 2f, 8, Text.SEMIBOLD, Theme.alpha(0xFFFFFF, (int) (0xFF * a)));
            }
        } finally {
            width = realW;
            height = realH;
            g.pose().popMatrix();
            RenderUtil.resetScissor();
        }
    }

    // ------------------------------------------------------------------ the stage: you and your party on the grass

    private float[] playerRect(int realW, int realH, float dx, float scale) {
        float camX = tab == LOCKER ? 0.12f : 0;          // the locker panel is on the left: step aside
        float h = Math.min(realH * 0.36f, realW * 0.24f) * scale, w = h / 2f;
        float cx = realW * (0.5f + camX + dx), feet = realH * 0.80f - (1 - scale) * realH * 0.08f;
        return new float[]{cx - w / 2f, feet - h, w, h};
    }

    private void stage(GuiGraphicsExtractor g, int realW, int realH, int mouseX) {
        if (tab != HOME && tab != LOCKER) return;
        if (!ClientSettings.get().showSkin) return;
        if (wide == null) {
            wide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
            slim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
        }
        List<Friends.Member> party = Friends.party();
        for (int i = 0; i < party.size() && i < SLOTS.length; i++) {
            Friends.Member m = party.get(i);
            float[] r = playerRect(realW, realH, SLOTS[i][0], SLOTS[i][1]);
            drawPlayer(g, Skins.of(m.skin.isEmpty() ? "Steve" : m.skin), r, i == 0 ? 22 : -22);
        }
        float[] me = playerRect(realW, realH, 0, 1);
        float look = Float.isNaN(dragFrom) ? Math.max(-28, Math.min(28, (mouseX - (me[0] + me[2] / 2)) / (realW * 0.02f))) : 0;
        drawPlayer(g, Skins.mine(), me, look + spinY);
    }

    private void drawPlayer(GuiGraphicsExtractor g, PlayerSkin skin, float[] r, float yaw) {
        Model.Simple model = skin.model() == PlayerModelType.SLIM ? slim : wide;
        // standing on the meadow: a soft contact shadow, wider and fainter outside
        float feet = r[1] + r[3] * 0.955f, cx = r[0] + r[2] / 2f;
        for (int i = 3; i >= 1; i--) {
            float sw = r[2] * (0.45f + 0.18f * i), sh = r[3] * (0.018f + 0.012f * i);
            RenderUtil.roundedRect(cx - sw / 2, feet - sh / 2, sw, sh, sh / 2, (0x22 + 0x10 * (3 - i)) << 24);
        }
        float scale = 0.97f * r[3] / 2.125f;
        g.skin(model, skin.body().texturePath(), scale, -5, yaw, -1.0625f,
                (int) r[0], (int) r[1], (int) (r[0] + r[2]), (int) (r[1] + r[3]));
    }

    /** Name tags over you and your party, and the gold "+" badges in empty party slots. */
    private void tags() {
        int realW = (int) (width * zoom), realH = (int) (height * zoom);
        List<Friends.Member> party = Friends.party();
        float[] me = playerRect(realW, realH, 0, 1);
        if (ClientSettings.get().showSkin) nameTag(Friends.online() ? Friends.net().sunName() : mc.getUser().getName(), (me[0] + me[2] / 2) / zoom, me[1] / zoom - 4, Friends.youLead());
        for (int i = 0; i < party.size() && i < SLOTS.length; i++) {
            float[] r = playerRect(realW, realH, SLOTS[i][0], SLOTS[i][1]);
            nameTag(party.get(i).name, (r[0] + r[2] / 2) / zoom, r[1] / zoom - 4, party.get(i).leader);
        }
        if (tab != HOME) return;
        int shown = 0, size = party.size();
        for (int i = 0; i < SLOTS.length; i++) {
            if (i < size) continue;
            if (i == 2 && size < 2) continue;
            if (shown++ >= 2) break;
            float[] r = playerRect(realW, realH, SLOTS[i][0], SLOTS[i][1]);
            plusBadge("slot" + i, (r[0] + r[2] / 2) / zoom, (r[1] + r[3] * 0.45f) / zoom);
        }
    }

    private void nameTag(String name, float cx, float bottom, boolean leader) {
        float tw = Text.width(name, 7, Text.SEMIBOLD) + 14 + (leader ? 10 : 0);
        RenderUtil.roundedRect(cx - tw / 2, bottom - 12, tw, 12, 6, 0x9A000000);
        float tx = cx - tw / 2 + 7;
        if (leader) { crown(tx + 3, bottom - 6); tx += 10; }
        Text.draw(name, tx, bottom - 12 + (12 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, 0xFFFFFFFF);
    }

    private void crown(float cx, float cy) {
        int g = 0xFFFFC83A;
        RenderUtil.rect(cx - 3.5f, cy - 0.5f, 7, 2.5f, g);
        RenderUtil.rect(cx - 3.5f, cy - 3, 1.5f, 3, g);
        RenderUtil.rect(cx - 0.75f, cy - 3.5f, 1.5f, 3.5f, g);
        RenderUtil.rect(cx + 2, cy - 3, 1.5f, 3, g);
    }

    private void plusBadge(String key, float cx, float cy) {
        float s = 22;
        boolean over = hit(cx - s / 2, cy - s / 2, s, s, () -> { partyOpen = true; partyField.focused = true; });
        float f = fade(key, over);
        float bob = (float) Math.sin(System.currentTimeMillis() / 600.0 + cx) * 1.2f;
        float x = cx - s / 2, y = cy - s / 2 + bob - f * 1.5f;
        RenderUtil.rect(x - 1, y - 1, s + 2, s + 2, 0xFF1A1410);
        RenderUtil.rect(x, y, s, s, RenderUtil.lerpColor(0xFFC88A2E, 0xFFE8A83A, f));
        RenderUtil.rect(x, y, s, 2, 0xFFFFE08A);
        RenderUtil.rect(x, y, 2, s, 0xFFFFD06A);
        RenderUtil.rect(x, y + s - 2, s, 2, 0xFF8A5418);
        RenderUtil.rect(x + s - 2, y, 2, s, 0xFF9A6020);
        RenderUtil.rect(cx - 1.5f, y + 5, 3, s - 10, 0xFFFFFFFF);
        RenderUtil.rect(x + 5, cy - 1.5f + bob - f * 1.5f, s - 10, 3, 0xFFFFFFFF);
        if (over) tooltip("Party up", cx + 16, cy - 6, false);
    }

    // ------------------------------------------------------------------ top bar

    private void topBar() {
        float m = 16, y = 12, h = 20;
        drawMark(m, y - 1, 18);
        float x = m + 24;
        float room = width - x - m - 108 - 32, size = 7.5f, pad = 18;
        for (int k = 0; k < 8; k++) {
            float total = 0;
            for (String t : TABS) total += trackedWidth(t, size) + pad + 4;
            if (total <= room) break;
            size -= 0.4f; pad -= 1.5f;
        }
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            float tw = trackedWidth(TABS[i], size) + pad;
            boolean over = hit(x, y, tw, h, () -> setTab(idx));
            float f = fade("tab" + i, over);
            boolean on = i == tab;
            if (on) RenderUtil.roundedRect(x, y, tw, h, h / 2f, 0xF2FFFFFF);
            else if (f > 0.01f) RenderUtil.roundedRect(x, y, tw, h, h / 2f, Theme.alpha(0xFFFFFF, (int) (0x38 * f)));
            drawTracked(TABS[i], x + pad / 2f, y + (h - Text.height(size)) / 2f, size, on ? 0xFF1A140E : 0xF2FFFFFF);
            x += tw + 4;
        }
        float sw = 108, sx = width - m - sw;
        themeSwitch(sx, y, sw, h);
        sceneButton(sx - 6 - h, y, h);
    }

    private void themeSwitch(float x, float y, float w, float h) {
        final ClientSettings s = ClientSettings.get();
        float target = Theme.LIGHT ? 0 : 1;
        if (knob < 0) knob = target;
        knob += (target - knob) * 0.25f;
        RenderUtil.roundedRect(x, y, w, h, h / 2f, 0xB01E2230);
        float pad = 2, kw = w / 2f - pad;
        RenderUtil.roundedRect(x + pad + knob * (w / 2f - pad), y + pad, kw, h - pad * 2, (h - pad * 2) / 2f, RenderUtil.lerpColor(0xFFFFC85A, 0xFFFF8E6B, knob));
        String[] names = {"Sunrise", "Sunset"};
        for (int i = 0; i < 2; i++) {
            final String n = names[i];
            float hx = x + i * w / 2f;
            boolean over = hit(hx, y, w / 2f, h, () -> { s.theme = n; s.persist(); Theme.apply(n); });
            boolean on = Math.round(knob) == i;
            int ink = on ? 0xFF22150A : over ? 0xFFFFFFFF : 0xB8FFFFFF;
            Text.centered(n, hx + w / 4f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD, ink);
        }
    }

    private void sceneButton(float x, float y, float s) {
        boolean over = hit(x, y, s, s, Scenery::next);
        float f = fade("scene", over);
        RenderUtil.circle(x + s / 2f, y + s / 2f, s / 2f, RenderUtil.lerpColor(0xB01E2230, Theme.alpha(Theme.SUN_A, 0xFF), f));
        int ic = RenderUtil.lerpColor(0xFFFFFFFF, 0xFF22150A, f);
        RenderUtil.arc(x + s / 2f, y + s / 2f, 4.2f, 1.2f, 40, 280, ic);
        Icons.chevronRight(x + s / 2f + 3.4f, y + s / 2f - 3.2f, ic);
        if (over) tooltip(Scenery.name(Scenery.index()) + "  ·  next: " + Scenery.name(Scenery.index() + 1), x + s, y + s + 5, true);
    }

    private void tooltip(String text, float x, float y, boolean right) {
        float lw = Text.width(text, 6.5f, Text.MEDIUM) + 12;
        float lx = right ? x - lw : x;
        RenderUtil.roundedRect(lx, y, lw, 11, 5.5f, 0xE81E2230);
        Text.draw(text, lx + 6, y + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------------ HORIZON

    private void home() {
        float m = 16;
        float pw = 168, ph = 30, px = width - m - pw, py = height - m - ph;
        String[] modes = {"LONER", "ARENA"};
        String[] hints = {"Singleplayer worlds", "Servers and multiplayer"};
        float sy = py - 24;
        RenderUtil.roundedRect(px, sy, pw, 18, 9, 0xA0000000);
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            float hx = px + i * pw / 2f;
            boolean over = hit(hx, sy, pw / 2f, 18, () -> mode = idx);
            boolean on = mode == i;
            if (on) RenderUtil.roundedRect(hx + 2, sy + 2, pw / 2f - 4, 14, 7, 0xF2FFFFFF);
            drawTracked(modes[i], hx + pw / 4f - trackedWidth(modes[i], 7) / 2f, sy + (18 - Text.height(7)) / 2f, 7,
                    on ? 0xFF1A140E : over ? 0xFFFFFFFF : 0xC0FFFFFF);
        }
        Text.right(hints[mode], px + pw, sy - 12, 6.5f, Text.MEDIUM, 0xD0FFFFFF);
        boolean over = hit(px, py, pw, ph, () -> mc.gui.setScreen(mode == 0 ? new SelectWorldScreen(this) : new JoinMultiplayerScreen(this)));
        float f = fade("play", over);
        RenderUtil.roundedRect(px, py + 2, pw, ph, ph / 2f, 0x50000000);
        RenderUtil.roundedRect(px, py - f, pw, ph, ph / 2f, RenderUtil.lerpColor(0xFFFFC94D, 0xFFFFD873, f));
        RenderUtil.beam(px + ph / 2f, py + ph - 2 - f, pw - ph, Theme.alpha(0xFFFFFF, 0xB0));
        float tw = trackedWidth("PLAY", 12);
        RenderUtil.triangle(px + pw / 2f - tw / 2f - 10, py + ph / 2f - 5 - f, px + pw / 2f - tw / 2f - 10, py + ph / 2f + 5 - f,
                px + pw / 2f - tw / 2f - 2, py + ph / 2f - f, 0xFF22150A);
        drawTracked("PLAY", px + pw / 2f - tw / 2f + 4, py + (ph - Text.height(12)) / 2f - f, 12, 0xFF22150A);

        float bx = m, by = height - m - 18;
        bx += chip("party", "PARTY  " + (Friends.party().size() + 1) + "/4", bx, by, () -> partyOpen = !partyOpen) + 6;
        bx += chip("mods", "MODS", bx, by, () -> mc.gui.setScreen(HubScreen.mods(this))) + 6;
        bx += chip("options", "OPTIONS", bx, by, () -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(this, mc.options))) + 6;
        bx += chip("quit", "QUIT", bx, by, mc::stop) + 10;
        Text.draw("Right Shift in game for Solar Mods", bx, by + (18 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, 0xC8FFFFFF);
        String head = Theme.LIGHT ? "First light." : "Golden hour.";
        Text.draw(head, m, 44, 20, Text.DISPLAY_LIGHT, 0xFFFFFFFF);
        Text.draw(greeting() + ", " + mc.getUser().getName() + ".", m + 1, 46 + Text.height(20), 7.5f, Text.MEDIUM, 0xE0FFFFFF);
    }

    private float chip(String key, String label, float x, float y, Runnable action) {
        float w = trackedWidth(label, 6.5f) + 18, h = 18;
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        RenderUtil.roundedRect(x, y, w, h, h / 2f, RenderUtil.lerpColor(0x8C000000, 0xF2FFFFFF, f));
        drawTracked(label, x + 9, y + (h - Text.height(6.5f)) / 2f, 6.5f, RenderUtil.lerpColor(0xFFFFFFFF, 0xFF1A140E, f));
        return w;
    }

    private static String greeting() {
        int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return hr < 5 ? "Up late" : hr < 12 ? "Good morning" : hr < 18 ? "Good afternoon" : "Good evening";
    }

    // ------------------------------------------------------------------ panels

    private float[] panel(float x, float y, float w, float h, String eyebrow, String title) {
        hit(x, y, w, h, () -> {});
        RenderUtil.roundedRect(x, y + 2, w, h, 10, 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, 10, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        Text.draw(eyebrow, x + 14, y + 12, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        Text.draw(title, x + 14, y + 20, 15, Text.DISPLAY, Theme.INK_STRONG);
        return new float[]{x + 14, y + 26 + Text.height(15), w - 28};
    }

    private boolean button(String key, String label, float x, float y, float w, float h, boolean primary, boolean enabled, Runnable action) {
        boolean over = enabled && hit(x, y, w, h, action);
        float f = fade(key, over);
        int bg = !enabled ? Theme.alpha(Theme.INK_SOFT, 0x30) : primary ? RenderUtil.lerpColor(0xFFFFC94D, 0xFFFFD873, f)
                : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x14), Theme.alpha(Theme.INK, 0x2C), f);
        RenderUtil.roundedRect(x, y, w, h, h / 2f, bg);
        Text.centered(label, x + w / 2f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD,
                !enabled ? Theme.INK_FAINT : primary ? 0xFF22150A : Theme.INK);
        return over;
    }

    private boolean tile(String key, float x, float y, float w, float h, String title, String sub, boolean selected, Runnable art, Runnable action) {
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over || selected);
        float lift = over ? 1.5f : 0;
        float py = y - lift, ph = h - 24;
        RenderUtil.roundedRect(x, py + 1.5f, w, h, 8, 0x30000000);
        RenderUtil.roundedRect(x, py, w, h, 8, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.ACCENT, 0x26), f));
        RenderUtil.gradient(x + 3, py + 3, w - 6, ph, Theme.alpha(Theme.SUN_A, Theme.LIGHT ? 0x40 : 0x30), Theme.alpha(Theme.SUN_B, 0x10));
        RenderUtil.cornerMasks(x + 3, py + 3, w - 6, ph, 6, RenderUtil.lerpColor(Theme.LIGHT ? 0xFFF3EEE8 : 0xFF1A2040, Theme.LIGHT ? 0xFFF3E4D8 : 0xFF2A2640, f));
        RenderUtil.roundedRect(x + w / 2f - 16, py + ph - 4, 32, 3.5f, 1.75f, 0x26000000);
        if (art != null) art.run();
        Text.draw(Text.trim(title, w - 12, 7.5f, Text.SEMIBOLD), x + 7, py + ph + 6, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        if (sub != null) Text.draw(Text.trim(sub, w - 12, 5.8f, Text.MEDIUM), x + 7, py + ph + 15, 5.8f, Text.MEDIUM, Theme.INK_SOFT);
        if (selected) {
            RenderUtil.outline(x, py, w, h, 1.3f, Theme.ACCENT);
            RenderUtil.circle(x + w - 10, py + 10, 5.5f, Theme.ACCENT);
            Icons.check(x + w - 10, py + 10, 0xFFFFFFFF);
        }
        return over;
    }

    /** A little standing figure in a tile (the skin in the GUI, in GUI units of the zoomed frame). */
    private void miniPlayer(PlayerSkin skin, float cx, float feet, float h) {
        if (wide == null) return;
        Model.Simple model = skin.model() == PlayerModelType.SLIM ? slim : wide;
        float w = h / 2f;
        float x0 = (cx - w / 2) * zoom, y0 = (feet - h) * zoom;
        RenderUtil.G.pose().pushMatrix();
        RenderUtil.G.pose().scale(1 / zoom, 1 / zoom);
        RenderUtil.G.skin(model, skin.body().texturePath(), 0.97f * h * zoom / 2.125f, -5, -18, -1.0625f,
                (int) x0, (int) y0, (int) (x0 + w * zoom), (int) (y0 + h * zoom));
        RenderUtil.G.pose().popMatrix();
    }

    // ------------------------------------------------------------------ SOLARIUM

    private void locker() {
        final ClientSettings s = ClientSettings.get();
        float x = 16, y = 40, w = Math.min(372, width * 0.5f), h = height - y - 16;
        float[] c = panel(x, y, w, h, "SOLARIUM", "Your locker");
        Text.right("Your look in the lobby", x + w - 14, y + 26, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
        float cx = c[0], cy = c[1], cw = c[2];
        float bx = cx;
        for (int i = 0; i < LOCKER_CATS.length; i++) {
            final int idx = i;
            float tw = Text.width(LOCKER_CATS[i], 7, Text.SEMIBOLD) + 14;
            boolean over = hit(bx, cy, tw, 15, () -> lockerCat = idx);
            float f = fade("cat" + i, over);
            boolean on = lockerCat == i;
            RenderUtil.roundedRect(bx, cy, tw, 15, 7.5f, on ? Theme.ACCENT : Theme.alpha(Theme.INK, (int) (0x10 + 0x18 * f)));
            Text.centered(LOCKER_CATS[i], bx + tw / 2f, cy + (15 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, on ? 0xFFFFFFFF : Theme.INK);
            bx += tw + 4;
        }
        cy += 24;
        final float gap = 6, tw = (cw - gap * 2) / 3, th = Math.min(96, Math.max(78, (y + h - cy - 40) / 2.2f));
        if (lockerCat == 0) {
            final String me = mc.getUser().getName();
            String[][] opts = {{"Your account", me}, {"Classic", "Steve or Alex"}};
            for (int i = 0; i < 2; i++) {
                final int k = i;
                final float tx = cx + i * (tw + gap), ty = cy;
                boolean sel = i == 0 ? "Online".equals(s.skinSource) : "Default".equals(s.skinSource);
                tile("sk" + i, tx, ty, tw, th, opts[i][0], opts[i][1], sel,
                        () -> miniPlayer(k == 0 ? Skins.mine() : net.minecraft.client.resources.DefaultPlayerSkin.get(mc.getGameProfile()), tx + tw / 2f, ty + th - 28, th - 38),
                        () -> {
                            if (k == 0) { Skins.wear(""); skinField.text = ""; }
                            else { s.skinSource = "Default"; s.persist(); Skins.reload(); }
                        });
            }
            float fy = cy + th + 12;
            Text.draw("Wear another account's skin", cx, fy, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            fy += 12;
            skinField.place(cx, fy, cw - 106, 18);
            skinField.draw();
            button("wear", "Wear", cx + cw - 100, fy, 52, 18, true, true, () -> wear(skinField.text));
            fy += 30;
            for (String l : Text.wrap("Offline accounts have no skin: wear any Minecraft account's skin here. You see it on you in game too.", cw - 50, 6.5f, Text.REGULAR)) {
                Text.draw(l, cx, fy, 6.5f, Text.REGULAR, Theme.INK_SOFT); fy += 8.5f;
            }
        } else {
            String[][] sets = {Theme.SUNRISE_STYLES, Theme.SUNSET_STYLES};
            int n = 0;
            for (int k = 0; k < 2; k++) {
                final String theme = k == 0 ? "Sunrise" : "Sunset";
                for (final String st : sets[k]) {
                    final float tw4 = (cw - gap * 3) / 4, tx = cx + (n % 4) * (tw4 + gap), ty = cy + (n / 4) * (th * 0.8f + gap);
                    n++;
                    final int[] pv = Theme.preview(theme, st);
                    boolean sel = theme.equals(Theme.name) && st.equals(k == 0 ? s.sunriseStyle : s.sunsetStyle);
                    tile("theme" + theme + st, tx, ty, tw4, th * 0.8f, st, theme, sel, () -> {
                        float ph = th * 0.8f - 30;
                        Scenery.draw(Identifier.fromNamespaceAndPath("sunclient", "textures/gui/" + (theme.equals("Sunrise") ? "sunrise_1" : "sunset_1") + ".png"),
                                Scenery.W, Scenery.H, tx + 3, ty + 3, tw4 - 6, ph, 0.5f);
                        RenderUtil.gradient(tx + 3, ty + 3, tw4 - 6, ph, Theme.alpha(pv[3], 0x50), Theme.alpha(pv[4], 0x60));
                        RenderUtil.cornerMasks(tx + 3, ty + 3, tw4 - 6, ph, 6, Theme.LIGHT ? 0xFFF3EEE8 : 0xFF1A2040);
                        RenderUtil.halfDisc(tx + tw4 - 18, ty + ph - 2, 8, pv[2]);
                        RenderUtil.halfDisc(tx + tw4 - 18, ty + ph - 2.4f, 6.5f, pv[1]);
                        RenderUtil.roundedRect(tx + 9, ty + ph - 8, 22, 4, 2, pv[0]);
                    }, () -> {
                        if (theme.equals("Sunrise")) s.sunriseStyle = st; else s.sunsetStyle = st;
                        s.theme = theme;
                        s.persist();
                        Theme.apply(theme);
                    });
                }
            }
        }
    }

    private void wear(String name) {
        name = name.trim();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) { say("That isn't a Minecraft name"); return; }
        Skins.wear(name);
        say("Wearing " + name + "'s skin");
    }

    // ------------------------------------------------------------------ SOLSTICE PASS

    private void pass() {
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        float[] c = panel(x, y, w, h, "SOLSTICE PASS", Store.season);
        float cx = c[0], cy = c[1], cw = c[2];
        Text.draw("Level 0 / 30  ·  play to earn stars (coming soon)", cx, cy - 2, 7, Text.MEDIUM, Theme.INK_SOFT);
        RenderUtil.roundedRect(cx, cy + 9, 160, 4, 2, Theme.alpha(Theme.INK, 0x18));
        button("unlock", "Unlock Premium  ·  " + Store.passPrice + " " + Store.currency, cx + cw - 150, cy - 6, 150, 18, true, true,
                () -> say("The Solstice Pass opens with the Sun Client servers"));
        float top = cy + 26, tileW = 50, gap = 6, rowH = 66;
        float viewW = cw - 46, maxScroll = Math.max(0, 30 * (tileW + gap) + 24 - viewW);
        passScroll = Math.max(0, Math.min(passScroll, maxScroll));
        Text.draw("FREE", cx, top + rowH / 2f - 4, 7, Text.BOLD, Theme.INK);
        Text.draw("PREMIUM", cx, top + rowH + 22 + rowH / 2f - 4, 7, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        float lx = cx + 46;
        pushClip(lx, 0, viewW, height);
        java.util.Map<Integer, Store.Item> free = new java.util.HashMap<>(), prem = new java.util.HashMap<>();
        for (Store.Item it : Store.free()) free.put(it.tier, it);
        for (Store.Item it : Store.premium()) prem.put(it.tier, it);
        for (int t = 1; t <= 30; t++) {
            float tx = lx + (t - 1) * (tileW + gap) - passScroll + (t == 30 ? 4 : 0);
            float tw = t == 30 ? tileW + 18 : tileW;
            if (tx > lx + viewW || tx + tw < lx) continue;
            passTile(tx, top, tw, rowH, t, free.get(t), false);
            Text.centered(String.valueOf(t), tx + tw / 2f, top + rowH + 6, 7, Text.BOLD, t % 10 == 0 ? Theme.alpha(Theme.ACCENT, 0xFF) : Theme.INK_SOFT);
            passTile(tx, top + rowH + 22, tw, rowH, t, prem.get(t), true);
        }
        popClip();
        if (passScroll > 0) button("pl", "<", lx - 2, top + rowH + 4, 16, 16, false, true, () -> passScroll -= 240);
        if (passScroll < maxScroll) button("pr", ">", lx + viewW - 14, top + rowH + 4, 16, 16, false, true, () -> passScroll += 240);
        Text.draw("Scroll to see all 30 tiers. Bronze at 10, silver at 20, the golden grand prize at 30.", cx, y + h - 16, 6.5f, Text.REGULAR, Theme.INK_SOFT);
    }

    private void passTile(float x, float y, float w, float h, int tier, Store.Item it, boolean premium) {
        int metal = tier == 10 ? 0xFFB87333 : tier == 20 ? 0xFFC0C6CF : tier == 30 ? 0xFFFFC83A : 0;
        if (it == null) {
            RenderUtil.roundedRect(x, y, w, h, 6, Theme.alpha(Theme.INK, 0x0A));
            RenderUtil.outline(x + 0.5f, y + 0.5f, w - 1, h - 1, 0.6f, Theme.alpha(Theme.INK, 0x22));
            return;
        }
        boolean over = hit(x, y, w, h, () -> {});
        if (metal != 0) {
            int light = RenderUtil.lerpColor(metal, 0xFFFFFFFF, 0.35f), dark = RenderUtil.lerpColor(metal, 0xFF000000, 0.35f);
            if (tier == 30) for (int i = 3; i >= 1; i--) RenderUtil.roundedRect(x - i * 1.5f, y - i * 1.5f, w + i * 3, h + i * 3, 7 + i, Theme.alpha(0xFFC83A, 0x22 / i));
            RenderUtil.gradient(x, y, w, h, light, dark);
            RenderUtil.cornerMasks(x, y, w, h, 6, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        } else {
            RenderUtil.roundedRect(x, y, w, h, 6, premium ? Theme.alpha(Theme.ACCENT, 0x2A) : Theme.alpha(Theme.INK, 0x16));
        }
        int ink = metal != 0 ? 0xFF1A140E : Theme.INK_STRONG;
        kindIcon(it.kind, x + w / 2f, y + 18, metal != 0 ? 0xFF1A140E : premium ? Theme.ACCENT : Theme.INK);
        List<String> lines = Text.wrap(it.name, w - 6, 5.8f, Text.SEMIBOLD);
        for (int i = 0; i < lines.size() && i < 3; i++) Text.centered(lines.get(i), x + w / 2f, y + 32 + i * 7.5f, 5.8f, Text.SEMIBOLD, ink);
        if (tier == 30) Text.centered("GRAND PRIZE", x + w / 2f, y + 4, 5, Text.BOLD, 0xFF5A3A08);
        else if (tier == 10 || tier == 20) Text.centered(tier == 10 ? "BRONZE" : "SILVER", x + w / 2f, y + 4, 5, Text.BOLD, 0xFF2A1E12);
        if (over) tooltip(it.name + "  ·  " + it.kind, x + w / 2f - 10, y + h + 4, false);
    }

    private void kindIcon(String kind, float cx, float cy, int c) {
        if ("cape".equals(kind)) { RenderUtil.roundedRect(cx - 5, cy - 7, 10, 13, 1.5f, c); RenderUtil.rect(cx - 6, cy - 8, 12, 2, c); }
        else if ("emote".equals(kind)) { RenderUtil.circle(cx, cy - 4, 3, c); RenderUtil.rect(cx - 1, cy - 1, 2, 7, c); RenderUtil.rect(cx - 5, cy - 3, 3, 1.5f, c); RenderUtil.rect(cx + 2, cy - 6, 3, 1.5f, c); }
        else if ("pose".equals(kind)) { RenderUtil.circle(cx, cy - 5, 2.6f, c); RenderUtil.rect(cx - 2, cy - 2, 4, 6, c); RenderUtil.rect(cx - 3, cy + 4, 6, 2, c); }
        else if ("currency".equals(kind)) { RenderUtil.circle(cx, cy, 6, c); RenderUtil.circle(cx, cy, 3.5f, 0x40FFFFFF); }
        else if ("spawn".equals(kind) || "grand".equals(kind)) { RenderUtil.halfDisc(cx, cy + 3, 7, c); RenderUtil.rect(cx - 8, cy + 3, 16, 1.5f, c); }
        else if ("crosshair".equals(kind)) { RenderUtil.rect(cx - 6, cy - 0.75f, 12, 1.5f, c); RenderUtil.rect(cx - 0.75f, cy - 6, 1.5f, 12, c); }
        else { RenderUtil.roundedRect(cx - 5, cy - 6, 10, 12, 2, c); }
    }

    // ------------------------------------------------------------------ SUNMARKET

    private void market() {
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        float[] c = panel(x, y, w, h, "SUNMARKET", "Shop");
        float cx = c[0], cy = c[1] - 4, cw = c[2];
        sunCoin(cx + cw - 64, c[1] - 30);
        Text.draw("0 " + Store.currency, cx + cw - 56, c[1] - 34, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        for (Store.Section sec : Store.shop()) {
            Text.draw(sec.title.toUpperCase(), cx, cy, 7, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            cy += 11;
            int cols = Math.max(2, (int) (cw / 104));
            float iw = (cw - (cols - 1) * 6) / cols, ih = 58;
            for (int i = 0; i < sec.items.size(); i++) {
                final Store.Item it = sec.items.get(i);
                float ix = cx + (i % cols) * (iw + 6), iy = cy + (i / cols) * (ih + 6);
                if (iy + ih > y + h - 22) break;
                boolean over = hit(ix, iy, iw, ih, () -> say(it.name + " arrives when the Sunmarket opens"));
                float f = fade("shop" + sec.title + i, over);
                int rc = Store.rarityColor(it.rarity);
                RenderUtil.roundedRect(ix, iy - f, iw, ih, 7, Theme.alpha(Theme.INK, 0x10));
                float band = 22;
                RenderUtil.gradient(ix, iy - f, iw, band, Theme.alpha(rc, 0x90), Theme.alpha(rc, 0x10));
                RenderUtil.cornerMasks(ix, iy - f, iw, band, 7, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
                kindIcon(it.kind, ix + 14, iy + 11 - f, 0xFFFFFFFF);
                Text.draw(it.rarity.toUpperCase(), ix + 26, iy + 8 - f, 5.5f, Text.BOLD, 0xFFFFFFFF);
                float ty = iy + band + 4 - f;
                Text.draw(Text.trim(it.name, iw - 14, 8, Text.SEMIBOLD), ix + 8, ty, 8, Text.SEMIBOLD, Theme.INK_STRONG);
                Text.draw(Text.trim(it.about, iw - 14, 6, Text.REGULAR), ix + 8, ty + 11, 6, Text.REGULAR, Theme.INK_SOFT);
                sunCoin(ix + 12, iy + ih - 9 - f);
                Text.draw(String.valueOf(it.price), ix + 19, iy + ih - 13 - f, 7, Text.SEMIBOLD, Theme.INK_STRONG);
            }
            cy += ((sec.items.size() + cols - 1) / cols) * (ih + 6) + 8;
        }
    }

    private void sunCoin(float cx, float cy) {
        RenderUtil.circle(cx, cy, 4.5f, 0xFFE8A33D);
        RenderUtil.circle(cx, cy, 3.3f, 0xFFFFD27A);
        RenderUtil.halfDisc(cx, cy + 0.8f, 2f, 0xFFE8A33D);
    }

    // ------------------------------------------------------------------ FRIENDS

    private void friends() {
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        float[] c = panel(x, y, w, h, "FRIENDS", "Friends");
        float cx = c[0], cy = c[1], cw = c[2];
        if (!Friends.online()) { signInCard(cx, cy, Math.min(320, cw)); return; }
        com.vortexclient.net.SunNet n = Friends.net();
        float left = Math.min(220, cw * 0.42f);
        // you: name, permanent ID (click to copy), status
        Text.draw("You: " + n.sunName(), cx, cy, 8, Text.SEMIBOLD, Theme.INK_STRONG);
        final String myId = n.sunId();
        float iy = cy + 13;
        if (!myId.isEmpty()) {
            float iw = Text.width("ID " + myId, 6.5f, Text.SEMIBOLD) + 14;
            boolean over = hit(cx, iy, iw, 14, () -> { mc.keyboardHandler.setClipboard(myId); say("Copied your Sun ID " + myId); });
            RenderUtil.roundedRect(cx, iy, iw, 14, 7, Theme.alpha(Theme.INK, over ? 0x22 : 0x10));
            Text.draw("ID " + myId, cx + 7, iy + (14 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, Theme.INK);
            if (over) tooltip("Click to copy. Friends can add you by it.", cx, iy + 18, false);
        }
        final String st = n.status();
        String[] ids = {"online", "idle", "dnd", "offline"}, names = {"Online", "Idle", "Do not disturb", "Appear offline"};
        float sx = cx, sy = iy + 20;
        for (int i = 0; i < 4; i++) {
            final String id = ids[i], nm = names[i];
            float bw = Text.width(nm, 6.5f, Text.SEMIBOLD) + 12;
            if (sx + bw > cx + left) { sx = cx; sy += 17; }
            boolean on = id.equals(st);
            boolean over = hit(sx, sy, bw, 14, () -> Friends.act("…", this::say, () -> { n.setStatus(id); return "You're " + nm.toLowerCase(); }));
            RenderUtil.roundedRect(sx, sy, bw, 14, 7, on ? Theme.ACCENT : Theme.alpha(Theme.INK, over ? 0x22 : 0x10));
            Text.centered(nm, sx + bw / 2f, sy + (14 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, on ? 0xFFFFFFFF : Theme.INK);
            sx += bw + 4;
        }
        float ay = sy + 26;
        Text.draw("Add a friend", cx, ay, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        friendField.place(cx, ay + 11, left - 50, 18);
        friendField.draw();
        button("addf", "Add", cx + left - 44, ay + 11, 44, 18, true, true, () -> addFriend(friendField.text));
        float hy = ay + 36;
        for (String l : Text.wrap("By their Sun Client username or Sun ID. Only people signed in to Sun Client.", left, 6.5f, Text.REGULAR)) {
            Text.draw(l, cx, hy, 6.5f, Text.REGULAR, Theme.INK_SOFT); hy += 8.5f;
        }
        // right: requests, invites, friends
        float lx = cx + left + 16, lw = cw - left - 16, ly = cy;
        for (final com.vortexclient.net.SunNet.Request q : n.requests()) {
            RenderUtil.roundedRect(lx, ly, lw, 22, 6, Theme.alpha(Theme.ACCENT, 0x18));
            Text.draw(q.name + " wants to be friends", lx + 8, ly + (22 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            button("acc" + q.uid, "Accept", lx + lw - 104, ly + 3, 52, 16, true, true, () -> Friends.act("…", this::say, () -> { n.acceptRequest(q.uid); return "You're friends with " + q.name; }));
            button("dec" + q.uid, "Decline", lx + lw - 48, ly + 3, 46, 16, false, true, () -> Friends.act("…", this::say, () -> { n.declineRequest(q.uid); return null; }));
            ly += 26;
        }
        for (final com.vortexclient.net.SunNet.Invite iv : n.invites()) {
            RenderUtil.roundedRect(lx, ly, lw, 22, 6, Theme.alpha(Theme.SUN_A, 0x26));
            Text.draw(iv.fromName + " invited you to their party", lx + 8, ly + (22 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            button("join" + iv.party, "Join", lx + lw - 104, ly + 3, 52, 16, true, true, () -> Friends.act("Joining…", this::say, () -> { n.acceptInvite(iv.party); return "You joined " + iv.fromName + "'s party"; }));
            button("nojoin" + iv.party, "Decline", lx + lw - 48, ly + 3, 46, 16, false, true, () -> Friends.act("…", this::say, () -> { n.declineInvite(iv.party); return null; }));
            ly += 26;
        }
        List<Friends.Member> list = Friends.friends();
        Text.draw(list.size() + (list.size() == 1 ? " friend" : " friends"), lx, ly, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        ly += 12;
        if (list.isEmpty()) Text.draw("No friends yet. Add someone by their Sun Client username or Sun ID.", lx, ly + 4, 7, Text.REGULAR, Theme.INK_SOFT);
        boolean room = Friends.party().size() < 3;
        for (int i = 0; i < list.size(); i++) {
            final Friends.Member f = list.get(i);
            float ry = ly + i * 30;
            if (ry > y + h - 34) break;
            RenderUtil.roundedRect(lx, ry, lw, 26, 6, Theme.alpha(Theme.INK, 0x0E));
            head(f.skin.isEmpty() ? "Steve" : f.skin, lx + 5, ry + 5, 16);
            Text.draw(f.name, lx + 27, ry + 4, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(f.status, lx + 27, ry + 14, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            RenderUtil.circle(lx + 21, ry + 20, 2.6f, stateColor(f.state));
            button("inv" + i, "Party up", lx + lw - 112, ry + 5, 58, 16, true, room, () -> Friends.act("Inviting…", this::say, () -> { n.invite(f.uid); return "Invited " + f.name; }));
            button("rmf" + i, "Remove", lx + lw - 50, ry + 5, 46, 16, false, true, () -> Friends.act("Removing…", this::say, () -> { n.removeFriend(f.uid); return f.name + " removed"; }));
        }
    }

    private static int stateColor(String st) {
        return "online".equals(st) ? 0xFF34C759 : "idle".equals(st) ? 0xFFFFC83A : "dnd".equals(st) ? 0xFFFF453A : 0xFF8A8F9C;
    }

    /** Shown instead of friends and parties until you're signed in to Sun Client. */
    private void signInCard(float cx, float cy, float cw) {
        Text.draw("Sign in to party up", cx, cy, 9, Text.SEMIBOLD, Theme.INK_STRONG);
        float ly = cy + 16;
        for (String l : Text.wrap("Parties and friends are for Sun Client accounts. Open the launcher, go to Friends and continue "
                + "with Google, then pick your username. Everyone gets a permanent Sun ID too: add people by either.", cw, 7, Text.REGULAR)) {
            Text.draw(l, cx, ly, 7, Text.REGULAR, Theme.INK_SOFT);
            ly += 9.5f;
        }
        Text.draw(Friends.hint(), cx, ly + 6, 7, Text.MEDIUM, Theme.alpha(Theme.ACCENT, 0xFF));
    }

    /** A player's face (both layers) from their skin. */
    private void head(String name, float x, float y, float size) {
        PlayerSkin s = Skins.of(name);
        Identifier tex = s.body().texturePath();
        int sz = Math.round(size);
        RenderUtil.G.blit(RenderPipelines.GUI_TEXTURED, tex, (int) x, (int) y, 8, 8, sz, sz, 8, 8, 64, 64);
        RenderUtil.G.blit(RenderPipelines.GUI_TEXTURED, tex, (int) x, (int) y, 40, 8, sz, sz, 8, 8, 64, 64);
    }

    private void addFriend(String text) {
        if (!Friends.online()) { say(Friends.hint()); return; }
        final String n = text.trim();
        if (n.isEmpty()) return;
        friendField.text = "";
        Friends.act("Sending…", this::say, () -> Friends.net().addFriend(n));
    }

    private void addToParty(String text) {
        if (!Friends.online()) { say(Friends.hint()); return; }
        final String n = text.trim();
        if (n.isEmpty()) return;
        partyField.text = "";
        Friends.act("Inviting " + n + "…", this::say, () -> "Invited " + Friends.net().inviteByName(n));
    }

    // ------------------------------------------------------------------ party panel

    private int memberMenu = -1;

    private void partyPanel() {
        float w = 280, h = Friends.online() ? 214 : 120, x = (width - w) / 2f, y = (height - h) / 2f + 10;
        hit(0, 0, width, height, () -> memberMenu = -1);
        RenderUtil.rect(0, 0, width, height, 0x60000000);
        if (!Friends.online()) {
            float[] c = panel(x, y, w, h, "PARTY UP", "Your party");
            button("pclose", "Done", x + w - 54, y + 12, 42, 16, false, true, () -> partyOpen = false);
            signInCard(c[0], c[1], c[2]);
            return;
        }
        final com.vortexclient.net.SunNet n = Friends.net();
        final com.vortexclient.net.SunNet.Party p = n.party();
        float[] c = panel(x, y, w, h, "PARTY UP", "Your party  " + p.members.size() + "/" + com.vortexclient.net.SunNet.PARTY_MAX);
        float cx = c[0], cy = c[1], cw = c[2];
        button("pclose", "Done", x + w - 54, y + 12, 42, 16, false, true, () -> { partyOpen = false; memberMenu = -1; });
        for (int i = 0; i < p.members.size(); i++) {
            final com.vortexclient.net.SunNet.Person m = p.members.get(i);
            final int idx = i;
            float ry = cy + i * 24;
            boolean mine = m.uid.equals(n.uid());
            boolean over = hit(cx, ry, cw, 20, () -> memberMenu = memberMenu == idx ? -1 : idx);
            RenderUtil.roundedRect(cx, ry, cw, 20, 6, Theme.alpha(Theme.INK, over ? 0x1C : 0x0E));
            head(!m.skin.isEmpty() ? m.skin : m.mcName.isEmpty() ? "Steve" : m.mcName, cx + 4, ry + 3, 14);
            float tx = cx + 24;
            if (m.uid.equals(p.leader)) { crown(tx + 3, ry + 10); tx += 10; }
            Text.draw(m.sunName + (mine ? "  (you)" : ""), tx, ry + (20 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            RenderUtil.circle(cx + cw - 10, ry + 10, 2.6f, stateColor(m.state));
        }
        float ay = cy + 24 * 4 + 4;
        if (p.members.size() < com.vortexclient.net.SunNet.PARTY_MAX) {
            partyField.place(cx, ay, cw - 56, 18);
            partyField.draw();
            button("padd", "Invite", cx + cw - 50, ay, 50, 18, true, true, () -> addToParty(partyField.text));
            Text.draw("Invite by Sun Client username or Sun ID. Click a member for options.", cx, ay + 22, 6.5f, Text.REGULAR, Theme.INK_SOFT);
        } else Text.draw("Party full.", cx, ay + 4, 7, Text.MEDIUM, Theme.INK_SOFT);
        if (!p.id.isEmpty()) button("pleave", "Leave", x + 14, y + h - 22, 44, 14, false, true,
                () -> Friends.act("Leaving…", this::say, () -> { n.leaveParty(); return "You left the party"; }));
        if (memberMenu >= 0 && memberMenu < p.members.size()) {
            final com.vortexclient.net.SunNet.Person m = p.members.get(memberMenu);
            boolean iLead = n.uid().equals(p.leader), mine = m.uid.equals(n.uid());
            float mx0 = x + w + 6, my0 = cy + memberMenu * 24, mw = 150;
            float mh = 64 + (iLead && !mine ? 36 : 0);
            RenderUtil.roundedRect(mx0, my0, mw, mh, 8, Theme.LIGHT ? 0xF2FBF7F2 : 0xF2141A33);
            Text.draw(m.sunName, mx0 + 10, my0 + 8, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(m.statusText(), mx0 + 10, my0 + 20, 6, Text.REGULAR, Theme.INK_SOFT);
            Text.draw("ID " + (m.sunId.isEmpty() ? "?" : m.sunId) + "  ·  Minecraft: " + (m.mcName.isEmpty() ? "?" : m.mcName), mx0 + 10, my0 + 31, 6, Text.MEDIUM, Theme.INK);
            float by = my0 + 44;
            if (iLead && !mine) {
                button("mpromote", "Promote to leader", mx0 + 8, by, mw - 16, 15, true, true, () -> { memberMenu = -1;
                    Friends.act("Promoting…", this::say, () -> { n.promote(m.uid); return m.sunName + " leads the party now (you're a member)"; }); });
                button("mkick", "Remove from party", mx0 + 8, by + 18, mw - 16, 15, false, true, () -> { memberMenu = -1;
                    Friends.act("Removing…", this::say, () -> { n.kick(m.uid); return m.sunName + " was removed"; }); });
                by += 36;
            }
            button("mclose", "Close", mx0 + 8, by, mw - 16, 15, false, true, () -> memberMenu = -1);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        MouseButtonEvent z = new MouseButtonEvent(e.x() / zoom, e.y() / zoom, e.buttonInfo());
        for (Field f : new Field[]{partyField, friendField, skinField}) f.focused = f.visible && f.contains((int) z.x(), (int) z.y());
        int realW = width, realH = height;
        float[] me = playerRect(realW, realH, 0, 1);
        if ((tab == HOME || tab == LOCKER) && Mouse.button(e.button()) == 0 && e.x() >= me[0] && e.x() < me[0] + me[2] && e.y() >= me[1] && e.y() < me[1] + me[3] && !partyOpen) {
            dragFrom = (float) e.x();
            return true;
        }
        width = (int) (realW / zoom); height = (int) (realH / zoom);
        try { return super.mouseClicked(z, dbl); } finally { width = realW; height = realH; }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!Float.isNaN(dragFrom)) { spinY += (float) dx * 2.5f; return true; }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (!Float.isNaN(dragFrom)) { dragFrom = Float.NaN; spinY *= 0; return true; }
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (tab == PASS) passScroll -= (float) sy * 40;
        return true;
    }

    @Override
    protected void keyTyped(char c, int key) {
        for (Field f : new Field[]{partyField, friendField, skinField}) {
            if (!f.focused) continue;
            if (key == Keyboard.KEY_RETURN) {
                if (f == partyField) addToParty(f.text);
                else if (f == friendField) addFriend(f.text);
                else wear(f.text);
            } else f.type(c, key);
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) { if (partyOpen) partyOpen = false; else if (tab != HOME) tab = HOME; }
    }

    // ------------------------------------------------------------------ text: tracked Sora, the mark

    private static void drawMark(float x, float y, float s) {
        float cx = x + s / 2f, hy = y + s * 0.6f, r = s * 0.3f;
        RenderUtil.halfDisc(cx, hy, r, Theme.SUN_B);
        RenderUtil.halfDisc(cx, hy - r * 0.06f, r * 0.88f, RenderUtil.lerpColor(Theme.SUN_B, Theme.SUN_A, 0.6f));
        RenderUtil.roundedRect(x + s * 0.06f, hy + s * 0.02f, s * 0.88f, s * 0.08f, s * 0.04f, 0xFFFFFFFF);
        RenderUtil.roundedRect(x + s * 0.25f, hy + s * 0.17f, s * 0.5f, s * 0.06f, s * 0.03f, 0x99FFFFFF);
        RenderUtil.roundedRect(x + s * 0.37f, hy + s * 0.29f, s * 0.26f, s * 0.055f, s * 0.03f, 0x55FFFFFF);
    }

    private static String tabFace() { return ClientSettings.get().sharpText ? Text.DISPLAY : Text.BOLD; }

    private static float trackedWidth(String s, float size) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += Text.width(String.valueOf(s.charAt(i)), size, tabFace()) + size * 0.16f;
        return w - size * 0.16f;
    }

    private static void drawTracked(String s, float x, float y, float size, int color) {
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            Text.draw(ch, x, y, size, tabFace(), color);
            x += Text.width(ch, size, tabFace()) + size * 0.16f;
        }
    }

    /** A small text field in the Sun Client style. */
    private static final class Field {
        final String placeholder;
        String text = "";
        boolean focused, visible;
        float x, y, w, h;

        Field(String placeholder) { this.placeholder = placeholder; }

        void place(float x, float y, float w, float h) { this.x = x; this.y = y; this.w = w; this.h = h; visible = true; }

        boolean contains(int mx, int my) { return mx >= x && mx < x + w && my >= y && my < y + h; }

        void type(char c, int key) {
            if (key == Keyboard.KEY_BACK) { if (!text.isEmpty()) text = text.substring(0, text.length() - 1); }
            else if (key == Keyboard.KEY_V && Keyboard.ctrl()) text += net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard().trim();
            else if (c >= 32 && text.length() < 120) text += c;
        }

        void draw() {
            RenderUtil.roundedRect(x, y, w, h, h / 2f, focused ? Theme.alpha(Theme.INK, 0x1C) : Theme.alpha(Theme.INK, 0x12));
            if (focused) RenderUtil.outline(x + h / 2f, y + h - 1, w - h, 0.8f, 0.8f, Theme.ACCENT);
            float ty = y + (h - Text.height(7.5f)) / 2f;
            if (text.isEmpty() && !focused) Text.draw(placeholder, x + 9, ty, 7.5f, Text.REGULAR, Theme.INK_FAINT);
            float tw = Text.draw(Text.trim(text, w - 18, 7.5f, Text.MEDIUM), x + 9, ty, 7.5f, Text.MEDIUM, Theme.INK);
            if (focused && (System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(x + 10 + tw, y + 4, 0.8f, h - 8, Theme.ACCENT);
        }
    }
}
