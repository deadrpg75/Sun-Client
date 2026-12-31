package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.util.Skins;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.List;

/**
 * The Sun Client lobby, as on 1.8.9: the Cherry Grove under the tabs (HORIZON, SOLARIUM, SOLSTICE PASS,
 * SUNMARKET, FRIENDS, SOLAR SETTINGS), petals, your character and party on the grass, LONER / ARENA and PLAY.
 */
public final class SunLobby extends SunScreen {
    private static final String[] TABS = {"HORIZON", "SOLARIUM", "SOLSTICE PASS", "SUNMARKET", "FRIENDS", "SOLAR SETTINGS"};
    private static final int HOME = 0, LOCKER = 1, PASS = 2, MARKET = 3, FRIENDS = 4;
    /** Party slots beside you: x offset (fraction of width), scale. */
    private static final float[][] SLOTS = {{-0.2f, 0.86f}, {0.2f, 0.86f}, {0.34f, 0.74f}};

    private int tab = HOME, mode = 1, lockerCat;
    private float zoom = 1f, knob = -1, passScroll, spinY, dragFrom = Float.NaN;
    private long idCopiedUntil;
    private boolean partyOpen;
    private String toast = "";
    private long toastAt;
    private final Petals petals = new Petals();
    private Model.Simple wide, slim;
    private Model.Simple meWide, meSlim;
    private final Field partyField = new Field("Minecraft name, username or Sun ID"), friendField = new Field("Minecraft name, username or Sun ID"), skinField = new Field("Account name");

    public SunLobby() { super(null); }

    @Override public boolean isPauseScreen() { return false; }
    @Override protected void render(float pt) {}

    /** Opens on a tab (screenshot test). */
    public SunLobby show(int t) { tab = t; return this; }
    @Override protected void back() {}

    private void say(String s) { toast = s; toastAt = System.currentTimeMillis(); }

    private void setTab(int t) {
        if (t == 5) { mc.gui.setScreen(HubScreen.settings(this)); return; }
        if (t != tab) switched();
        tab = t;
        partyOpen = false;
    }

    private static float fitZoom(int w, int h) {
        float k = Math.min(w / 760f, h / 430f);
        return k <= 1f ? Math.max(0.6f, Math.min(1f, Math.min(w / 640f, h / 360f))) : Math.round(k * 4f) / 4f;
    }

    // ------------------------------------------------------------------ frame

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY(); float pt = g.deltaTracker().getGameTimeDeltaPartialTick(true);
        RenderUtil.G = g;
        Theme.pollAuto();
        int realW = width, realH = height;
        Scenery.draw(0, 0, realW, realH, 0.42f);
        boolean day = tab != HOME;
        if (day) {
            // Daybreak paper over the photo on every tab but Horizon
            Theme.daybreak();
            RenderUtil.hGradient(0, 0, realW * 0.55f, realH, 0xF5FFF7EE, 0xE6FFF7EE);
            RenderUtil.hGradient(realW * 0.55f, 0, realW * 0.45f + 1, realH, 0xE6FFF7EE, 0x59FFF7EE);
        } else {
            stage(g, realW, realH, mouseX, mouseY);
            RenderUtil.gradient(0, 0, realW, realH * 0.14f, 0x66000000, 0x00000000);
            RenderUtil.gradient(0, realH * 0.82f, realW, realH * 0.18f, 0x00000000, 0x60000000);
        }

        zoom = fitZoom(realW, realH);
        g.pose().pushMatrix();
        g.pose().scale(zoom, zoom);
        width = (int) (realW / zoom);
        height = (int) (realH / zoom);
        mx = (int) (mouseX / zoom);
        my = (int) (mouseY / zoom);
        clearHits();
        try {
            if (!day) petals.drawCanopy(width, height);
            if (tab == HOME) tags();
            if (!day) petals.drawFalling(width, height);
            topBar();
            for (Field f : fields()) f.visible = false;
            switch (tab) {
                case HOME: home(); break;
                case LOCKER: wardrobe(false); break;
                case PASS: pass(); break;
                case MARKET:
                    if (com.sunclient.cosmetic.Catalog.SOON) soonPage("SUNMARKET", "Sunmarket", "Capes, wings, pets and more arrive in a later update. What you already picked stays saved.");
                    else wardrobe(true);
                    break;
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
            Theme.endDaybreak();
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
        float cx = realW * (0.5f + camX + dx), feet = realH * 0.80f;
        // people further back stand higher up on the meadow, by its own perspective
        if (tab == HOME) feet -= (1 - scale) * (Meadow.EYE * block(realW, realH) + 0.045f * h / scale);
        return new float[]{cx - w / 2f, feet - h, w, h};
    }

    private final Meadow meadow = new Meadow();

    /** The size of a block where you stand (your skin is just under two of them tall). */
    private static float block(int realW, int realH) { return 0.97f * Math.min(realH * 0.36f, realW * 0.24f) / 2.125f; }

    private void stage(GuiGraphicsExtractor g, int realW, int realH, int mouseX, int mouseY) {
        if (tab != HOME) return;
        float[] spot = playerRect(realW, realH, 0, 1);
        meadow.draw(realW, realH, spot[0] + spot[2] / 2, spot[1] + spot[3] * 0.955f, block(realW, realH));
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
        PlayerSkin mine = Skins.mine();
        if (mine != null) {
            // you wear your outfit and cape (your own model objects, so party members don't get them)
            if (meWide == null) {
                meWide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
                meSlim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
            }
            boolean thin = mine.model() == PlayerModelType.SLIM;
            float since = (System.currentTimeMillis() - emoteAt) / 1000f;
            boolean dancing = emote != null && since < emote.length;
            Preview.pose(thin ? meSlim : meWide, dancing ? emote.name().toLowerCase(java.util.Locale.ROOT) : null, dancing ? since : (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f,
                    com.sunclient.util.Cosmetics.capeTexture(com.sunclient.config.ClientSettings.get().cape));
            Preview.outfit(com.sunclient.cosmetic.Catalog.mine(), thin);
            if (petEmote >= 0 && System.currentTimeMillis() - petEmoteAt < 4000) Preview.petMove(petEmote);
            // your head looks at the cursor; the body stands still (and only turns when you drag it)
            if (!dancing && Float.isNaN(dragFrom)) {
                String at = System.getProperty("sun.test.mouse");             // pictures without a mouse: "0.9,0.1" of the screen
                float atX = at == null ? mouseX : realW * Float.parseFloat(at.split(",")[0]), atY = at == null ? mouseY : realH * Float.parseFloat(at.split(",")[1]);
                float eyes = me[1] + me[3] * 0.18f;
                var head = (thin ? meSlim : meWide).root().getChild("head");
                head.yRot = (float) Math.toRadians(-Math.max(-45, Math.min(45, (atX - (me[0] + me[2] / 2)) / (realW * 0.011f))));
                head.xRot = (float) Math.toRadians(Math.max(-30, Math.min(30, (atY - eyes) / (realH * 0.02f))));
            }
        }
        drawPlayer(g, mine, me, spinY, true);
    }

    private static com.sunclient.emote.Emote emote;
    private static int petEmote = -1;
    private static long emoteAt, petEmoteAt;

    /** From the emote wheel: you (or your pet) in the lobby. */
    void playEmote(com.sunclient.emote.Emote e) { emote = e; emoteAt = System.currentTimeMillis(); }
    void playPetEmote(int style) { petEmote = style; petEmoteAt = System.currentTimeMillis(); }

    private void drawPlayer(GuiGraphicsExtractor g, PlayerSkin skin, float[] r, float yaw) { drawPlayer(g, skin, r, yaw, false); }

    private void drawPlayer(GuiGraphicsExtractor g, PlayerSkin skin, float[] r, float yaw, boolean you) {
        if (skin == null) return;
        Model.Simple model = you && meWide != null ? (skin.model() == PlayerModelType.SLIM ? meSlim : meWide) : skin.model() == PlayerModelType.SLIM ? slim : wide;
        // standing on the meadow: a soft contact shadow, wider and fainter outside
        float feet = r[1] + r[3] * 0.955f, cx = r[0] + r[2] / 2f;
        for (int i = 3; i >= 1; i--) {
            float sw = r[2] * (0.45f + 0.18f * i), sh = r[3] * (0.018f + 0.012f * i);
            RenderUtil.roundedRect(cx - sw / 2, feet - sh / 2, sw, sh, sh / 2, (0x22 + 0x10 * (3 - i)) << 24);
        }
        float scale = 0.97f * r[3] / 2.125f;
        Preview.figure(g, model, skin.body().texturePath(), scale, yaw, cx, r[1] + r[3]);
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
        if (over) tooltip(com.sunclient.net.SunNet.SOON ? "Parties: coming soon" : "Party up", cx + 16, cy - 6, false);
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
        dayTabs(x + 6, y, h);
        float sw = 108, sx = width - m - sw;
        themeSwitch(sx, y, sw, h);
        sceneButton(sx - 6 - h, y, h);
    }

    private static final String[] DAY_TABS = {"Play", "Solarium", "Solstice Pass", "Sunmarket", "Friends", "Settings"};

    /** Daybreak tabs: plain words, the current one with an underline; ink on paper, white over the scene. */
    private void dayTabs(float x, float y, float h) {
        float size = 7.5f, gap = 15;
        boolean paper = Theme.isDaybreak();
        int ink = 0xFF24170F;
        if (!paper) backdropTabs(x, y, h, size, gap);
        for (int i = 0; i < DAY_TABS.length; i++) {
            final int idx = i;
            boolean on = i == tab;
            String face = on ? Text.SEMIBOLD : Text.MEDIUM;
            float tw = Text.width(DAY_TABS[i], size, face);
            boolean over = hit(x - 3, y, tw + 6, h, () -> setTab(idx));
            float f = fade("tab" + i, over || on);
            float ty = y + (h - Text.height(size)) / 2f;
            Text.draw(DAY_TABS[i], x, ty, size, face, RenderUtil.lerpColor(0xFF8A7262, ink, f));
            if (on) { lineTo = x; lineW = tw; lineY = ty + Text.height(size) + 3; }
            x += tw + gap;
        }
        // the underline slides to the tab you picked
        long now = System.nanoTime();
        float dt = lineAt == 0 ? 1 : Math.min(0.1f, (now - lineAt) / 1e9f);
        lineAt = now;
        if (lineX < 0) { lineX = lineTo; lineWNow = lineW; }
        float k = Math.min(1, dt * 14);
        lineX += (lineTo - lineX) * k;
        lineWNow += (lineW - lineWNow) * k;
        RenderUtil.roundedRect(lineX, lineY, lineWNow, 1.2f, 0.6f, 0xFF24170F);
    }

    private float lineX = -1, lineTo, lineW, lineWNow, lineY;
    private long lineAt;

    /** Over the scene: an off-white pill behind the tab words so they stay readable on any photo. */
    private void backdropTabs(float x, float y, float h, float size, float gap) {
        float w = -gap;
        for (String t : DAY_TABS) w += Text.width(t, size, Text.SEMIBOLD) + gap;
        RenderUtil.roundedRect(x - 12, y + 1.5f, w + 24, h, h / 2f, 0x30000000);
        RenderUtil.roundedRect(x - 12, y, w + 24, h, h / 2f, 0xF2FFF7EE);
    }

    private void themeSwitch(float x, float y, float w, float h) {
        final ClientSettings s = ClientSettings.get();
        float target = Theme.LIGHT ? 0 : 1;
        if (knob < 0) knob = target;
        knob += (target - knob) * 0.25f;
        RenderUtil.roundedRect(x, y + 1.5f, w, h, h / 2f, 0x1E783C14);
        RenderUtil.roundedRect(x, y, w, h, h / 2f, 0xFFFFFFFF);
        float pad = 2, kw = w / 2f - pad;
        RenderUtil.roundedRect(x + pad + knob * (w / 2f - pad), y + pad, kw, h - pad * 2, (h - pad * 2) / 2f, 0xFF24170F);
        String[] names = {"Sunrise", "Sunset"};
        for (int i = 0; i < 2; i++) {
            final String n = names[i];
            float hx = x + i * w / 2f;
            boolean over = hit(hx, y, w / 2f, h, () -> { s.theme = n; s.persist(); Theme.apply(n); });
            boolean on = Math.round(knob) == i;
            int ink = on ? 0xFFFFF7EE : over ? 0xFF24170F : 0xFF8A7262;
            Text.centered(n, hx + w / 4f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD, ink);
        }
    }

    private void sceneButton(float x, float y, float s) {
        boolean over = hit(x, y, s, s, Scenery::next);
        float f = fade("scene", over);
        RenderUtil.circle(x + s / 2f, y + s / 2f + 1.2f, s / 2f, 0x1E783C14);
        RenderUtil.circle(x + s / 2f, y + s / 2f, s / 2f, RenderUtil.lerpColor(0xFFFFFFFF, 0xFF24170F, f));
        int ic = RenderUtil.lerpColor(0xFF24170F, 0xFFFFF7EE, f);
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
        RenderUtil.roundedRect(px, sy + 1.5f, pw, 18, 9, 0x30000000);
        RenderUtil.roundedRect(px, sy, pw, 18, 9, 0xF2FFF7EE);
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            float hx = px + i * pw / 2f;
            boolean over = hit(hx, sy, pw / 2f, 18, () -> mode = idx);
            boolean on = mode == i;
            if (on) RenderUtil.roundedRect(hx + 2, sy + 2, pw / 2f - 4, 14, 7, 0xFF24170F);
            Text.centered(i == 0 ? "Loner" : "Arena", hx + pw / 4f, sy + (18 - Text.height(7)) / 2f, 7, Text.SEMIBOLD,
                    on ? 0xFFFFF7EE : over ? 0xFF24170F : 0xFF8A7262);
        }
        Text.right(hints[mode], px + pw, sy - 12, 6.5f, Text.MEDIUM, 0xD0FFFFFF);
        boolean over = hit(px, py, pw, ph, () -> mc.gui.setScreen(mode == 0 ? new SelectWorldScreen(this) : new JoinMultiplayerScreen(this)));
        float f = fade("play", over);
        dayPlay(px, py, pw, ph, 10, f);

        float bx = m, by = height - m - 18;
        bx += chip("party", com.sunclient.net.SunNet.SOON ? "PARTY  SOON" : "PARTY  " + (Friends.party().size() + 1) + "/4", bx, by, () -> partyOpen = !partyOpen) + 6;
        bx += chip("mods", "MODS", bx, by, () -> mc.gui.setScreen(HubScreen.mods(this))) + 6;
        bx += chip("options", "OPTIONS", bx, by, () -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(this, mc.options))) + 6;
        bx += chip("minigames", "MINIGAMES", bx, by, () -> mc.gui.setScreen(new MinigamesScreen(this))) + 6;
        bx += chip("quit", "QUIT", bx, by, mc::stop) + 10;
        Text.draw("Right Shift in game for Solar Mods", bx, by + (18 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, 0xC8FFFFFF);
        String head = Theme.LIGHT ? "First light." : "Golden hour.";
        Text.draw(greeting().toUpperCase() + ", " + mc.getUser().getName().toUpperCase(), m + 1, 46, 6.5f, Text.BOLD, 0xFFFFC49A);
        for (int k = 3; k >= 1; k--) Text.draw(head, m, 55 + k * 0.6f, 30, Text.DISPLAY, 0x26000000);
        Text.draw(head, m, 55, 30, Text.DISPLAY, 0xFFFFFFFF);
    }

    /** The Play button: Daybreak orange, off-white words, soft drop. */
    private void dayPlay(float x, float y, float w, float h, float size, float f) {
        RenderUtil.roundedRect(x, y + 3, w, h, 8, 0x40A0400F);
        RenderUtil.roundedRect(x, y - f, w, h, 8, RenderUtil.lerpColor(0xFFE8743B, 0xFFF08A4E, f));
        float tw = Text.width("Play", size, Text.SEMIBOLD);
        float cx = x + w / 2f + 4, cy = y + h / 2f - f;
        RenderUtil.triangle(cx - tw / 2f - 9, cy - size * 0.38f, cx - tw / 2f - 9, cy + size * 0.38f, cx - tw / 2f - 2.5f, cy, 0xFFFFF7EE);
        Text.draw("Play", cx - tw / 2f, cy - Text.height(size) / 2f, size, Text.SEMIBOLD, 0xFFFFF7EE);
    }

    private float chip(String key, String label, float x, float y, Runnable action) {
        float w = trackedWidth(label, 6.5f) + 18, h = 18;
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        RenderUtil.roundedRect(x, y + 1.5f, w, h, 6, 0x30000000);
        RenderUtil.roundedRect(x, y, w, h, 6, RenderUtil.lerpColor(0xF2FFF7EE, 0xFFFFFFFF, f));
        drawTracked(label, x + 9, y + (h - Text.height(6.5f)) / 2f, 6.5f, 0xFF24170F);
        return w;
    }

    private static String greeting() {
        int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return hr < 5 ? "Up late" : hr < 12 ? "Good morning" : hr < 18 ? "Good afternoon" : "Good evening";
    }

    // ------------------------------------------------------------------ panels

    private float[] panel(float x, float y, float w, float h, String eyebrow, String title) {
        hit(x, y, w, h, () -> {});
        if (Theme.isDaybreak()) {
            Text.draw(eyebrow, x + 4, y + 8, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            Text.draw(title, x + 4, y + 17, 24, Text.DISPLAY, Theme.INK_STRONG);
            return new float[]{x + 4, y + 26 + Text.height(24), w - 8};
        }
        RenderUtil.roundedRect(x, y + 2, w, h, 10, 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, 10, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        Text.draw(eyebrow, x + 14, y + 12, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        Text.draw(title, x + 14, y + 20, 15, Text.DISPLAY, Theme.INK_STRONG);
        return new float[]{x + 14, y + 26 + Text.height(15), w - 28};
    }

    private boolean button(String key, String label, float x, float y, float w, float h, boolean primary, boolean enabled, Runnable action) {
        boolean over = enabled && hit(x, y, w, h, action);
        float f = fade(key, over);
        boolean day = Theme.isDaybreak();
        int bg = !enabled ? Theme.alpha(Theme.INK_SOFT, 0x30)
                : primary ? (day ? RenderUtil.lerpColor(0xFF24170F, 0xFF3C281A, f) : RenderUtil.lerpColor(0xFFFFC94D, 0xFFFFD873, f))
                : day ? RenderUtil.lerpColor(0xFFFFFFFF, 0xFFFBF2E8, f)
                : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x14), Theme.alpha(Theme.INK, 0x2C), f);
        float r = day ? Math.min(h / 2f, 6) : h / 2f;
        if (day && enabled) RenderUtil.roundedRect(x, y + 1.5f, w, h, r, primary ? 0x30241710 : 0x14783C14);
        RenderUtil.roundedRect(x, y, w, h, r, bg);
        Text.centered(label, x + w / 2f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD,
                !enabled ? Theme.INK_FAINT : primary ? (day ? 0xFFFFF7EE : 0xFF22150A) : Theme.INK);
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
        RenderUtil.G.pose().pushMatrix();
        RenderUtil.G.pose().scale(1 / zoom, 1 / zoom);
        Preview.figure(RenderUtil.G, model, skin.body().texturePath(), 0.97f * h * zoom / 2.125f, -18, cx * zoom, feet * zoom);
        RenderUtil.G.pose().popMatrix();
    }

    // ------------------------------------------------------------------ SOLARIUM + SUNMARKET (one layout, as on 1.8.9)
    //
    // Left: your character on a piece of the scene (drag to turn, Reset view) and the picked item's card. Middle:
    // search, filter, cart and the items in sections. Right: Browse with counts and Play. Each one has a door to the
    // other (the gold / dusk pill top right of the middle panel).

    private static final String[] LOCKER_CATS = {"Skin", "Themes"};
    private static final String[] LOCKER_KIND = {"skin", "theme"};
    private static final String[] MARKET_CATS = {"All", "Featured", "On sale", "Bundles", "Capes", "Wings", "Halos", "Headphones", "Eyewear",
            "Bandanas", "Scarves", "Gloves", "Shoes", "Auras", "Pets", "Pet emotes"};
    private static final String[] MARKET_KIND = {null, null, null, "bundle", "cape", "wings", "halo", "headphones", "eyewear",
            "bandana", "scarf", "gloves", "shoes", "aura", "pet", "petemote"};
    private static final String[] RARITIES = {"All", "Common", "Rare", "Epic", "Legendary", "Solar"};

    private static String kindTitle(String k) {
        com.sunclient.cosmetic.Slot sl = com.sunclient.cosmetic.Slot.of(k);
        if (sl != null) return sl.plural;
        switch (k == null ? "" : k) {
            case "bundle": return "Bundles";
            case "skin": return "Skins";
            case "theme": return "Themes";
            default: return "More";
        }
    }

    private static String kindName(String k) {
        com.sunclient.cosmetic.Slot sl = com.sunclient.cosmetic.Slot.of(k);
        if (sl != null) return sl.single;
        String t = kindTitle(k);
        return t.endsWith("s") ? t.substring(0, t.length() - 1) : t;
    }

    private static int indexOf(String[] a, String v) {
        for (int i = 0; i < a.length; i++) if (v != null && v.equals(a[i])) return i;
        return -1;
    }

    private interface Art { void draw(float x, float y, float w, float h, boolean over); }

    /** One thing you can wear or buy, as the shared layout sees it. */
    private static final class Entry {
        String id = "", name = "", kind = "", rarity = "", about = "", sub = "", done = "Equipped";
        int price, was, parts = 1;
        boolean equipped, owned;
        PlayerSkin skin;
        Art art;
        Runnable equip;
    }

    private int marketCat, rarityFilter;
    private String selLocker = "", selMarket = "", hoverId = "", nextHoverId = "";
    private float gridScroll, gridMax, viewYaw, shownYaw = -18;
    private boolean dragging, cartOnly;
    private float[] previewRect, resetRect;
    private final Field searchField = new Field("Search");
    private final java.util.Set<String> cart = new java.util.LinkedHashSet<>();

    /** Screenshot tests: pick an item (its id) on the open tab, or open a category. */
    public SunLobby select(String id) { if (tab == MARKET) selMarket = id; else selLocker = id; return this; }

    public SunLobby category(int c) { if (tab == MARKET) marketCat = c; else lockerCat = c; return this; }

    private void goLocker(String kind) {
        tab = LOCKER;
        int c = indexOf(LOCKER_KIND, kind);
        if (c >= 0) lockerCat = c;
        switched();
    }

    private void goMarket(String kind) {
        tab = MARKET;
        int c = indexOf(MARKET_KIND, kind);
        marketCat = Math.max(0, c);
        cartOnly = false;
        switched();
    }

    private void switched() {
        gridScroll = 0;
        searchField.text = "";
        searchField.focused = false;
        partyOpen = false;
    }

    // ---- the entries

    private List<Entry> marketEntries() {
        List<Entry> out = new ArrayList<>();
        for (Store.Item it : Store.items()) {
            Entry e = new Entry();
            e.id = "shop:" + it.name;
            e.name = it.name; e.kind = it.kind; e.rarity = it.rarity; e.about = it.about;
            e.price = it.price; e.was = it.was; e.parts = it.parts();
            e.owned = true;
            for (com.sunclient.cosmetic.Cosmetic c : Store.cosmetics(it)) if (!com.sunclient.cosmetic.Catalog.owned(c)) e.owned = false;
            e.sub = kindName(it.kind) + (e.parts > 1 ? "  ·  " + e.parts + " items" : "");
            final Entry fe = e;
            e.art = (x, y, w, h, over) -> glyph(fe, x + w / 2f, y + h / 2f, Math.min(w, h) * 0.34f);
            out.add(e);
        }
        return out;
    }

    private boolean marketMatches(Entry e, int cat) {
        Store.Item it = null;
        for (Store.Item i : Store.items()) if (("shop:" + i.name).equals(e.id)) it = i;
        if (cat == 1 && (it == null || !it.featured)) return false;
        if (cat == 2 && e.was <= e.price) return false;
        return MARKET_KIND[cat] == null || MARKET_KIND[cat].equals(e.kind);
    }

    private List<Entry> lockerEntries(int cat) {
        final ClientSettings s = ClientSettings.get();
        List<Entry> out = new ArrayList<>();
        if (cat == 0) {
            final String me = mc.getUser().getName();
            String[][] opts = {{"own", "Your account", me}, {"classic", "Classic", "Steve or Alex"}};
            for (int i = 0; i < 2; i++) {
                final int k = i;
                Entry e = new Entry();
                e.id = "skin:" + opts[i][0]; e.kind = "skin"; e.name = opts[i][1]; e.sub = opts[i][2];
                e.about = k == 0 ? "The skin of the account you play on (or the one you wear below)." : "The classic default skin.";
                e.equipped = k == 0 ? "Online".equals(s.skinSource) : "Default".equals(s.skinSource);
                e.skin = k == 0 ? Skins.mine() : net.minecraft.client.resources.DefaultPlayerSkin.get(mc.getGameProfile());
                e.done = "Wearing";
                e.equip = () -> {
                    if (k == 0) { Skins.wear(""); skinField.text = ""; }
                    else { s.skinSource = "Default"; s.persist(); Skins.reload(); }
                };
                final Entry fe = e;
                // head to knees, like a portrait
                e.art = (x, y, w, h, over) -> miniPlayer(fe.skin, x + w / 2f, y + h + h * 0.22f, Math.min(h * 1.12f, w * 1.9f));
                out.add(e);
            }
        } else {
            String[][] sets = {Theme.SUNRISE_STYLES, Theme.SUNSET_STYLES};
            for (int k = 0; k < 2; k++) {
                final String theme = k == 0 ? "Sunrise" : "Sunset";
                for (final String st : sets[k]) {
                    Entry e = new Entry();
                    e.id = "theme:" + theme + ":" + st; e.kind = "theme"; e.name = st; e.sub = theme;
                    e.about = "The " + theme + " theme in its " + st + " style: menus, colours and the lobby light.";
                    e.equipped = theme.equals(Theme.name) && st.equals(k == 0 ? s.sunriseStyle : s.sunsetStyle);
                    e.done = "In use";
                    e.equip = () -> {
                        if (theme.equals("Sunrise")) s.sunriseStyle = st; else s.sunsetStyle = st;
                        s.theme = theme;
                        s.persist();
                        Theme.apply(theme);
                    };
                    final int[] pv = Theme.preview(theme, st);
                    e.art = (x, y, w, h, over) -> {
                        Scenery.draw(Identifier.fromNamespaceAndPath("sunclient", "textures/gui/" + (theme.equals("Sunrise") ? "sunrise_1" : "sunset_1") + ".png"),
                                Scenery.W, Scenery.H, x, y, w, h, 0.5f);
                        RenderUtil.gradient(x, y, w, h, Theme.alpha(pv[3], 0x50), Theme.alpha(pv[4], 0x60));
                        RenderUtil.halfDisc(x + w - 16, y + h - 4, 8, pv[2]);
                        RenderUtil.halfDisc(x + w - 16, y + h - 4.4f, 6.5f, pv[1]);
                        RenderUtil.roundedRect(x + 8, y + h - 10, 22, 4, 2, pv[0]);
                    };
                    out.add(e);
                }
            }
        }
        return out;
    }

    /** Items drawn as a symbol of their kind (no 3D preview of shop items on this version yet). */
    private void glyph(Entry e, float cx, float cy, float r) {
        int c = 0xFFFFFFFF;
        switch (e.kind) {
            case "cape":
                RenderUtil.roundedRect(cx - r * 0.55f, cy - r * 0.75f, r * 1.1f, r * 1.5f, 2, 0xE0FFFFFF);
                RenderUtil.rect(cx - r * 0.7f, cy - r * 0.85f, r * 1.4f, r * 0.18f, c);
                RenderUtil.halfDisc(cx, cy + r * 0.1f, r * 0.3f, Store.rarityColor(e.rarity));
                break;
            case "bundle":
                RenderUtil.roundedRect(cx - r * 0.8f, cy - r * 0.4f, r * 1.6f, r * 1.1f, 3, 0xE0FFFFFF);
                RenderUtil.rect(cx - r * 0.9f, cy - r * 0.6f, r * 1.8f, r * 0.3f, c);
                RenderUtil.rect(cx - r * 0.1f, cy - r * 0.6f, r * 0.2f, r * 1.3f, Store.rarityColor(e.rarity));
                break;
            default:
                kindIcon(e.kind, cx, cy, r / 7f, c, Store.rarityColor(e.rarity));
        }
    }

    // ---- the layout

    private void wardrobe(boolean market) {
        float m = 16, top = 40, bottom = height - 16, H = bottom - top, gap = 8;
        float lw = Math.max(150, Math.min(210, width * 0.25f));
        float rw = Math.max(108, Math.min(150, width * 0.17f));
        float lx = m, cx = m + lw + gap, rx = width - m - rw, cw = rx - gap - cx;
        List<Entry> all = new ArrayList<>();
        int[] counts;
        if (market) {
            all = marketEntries();
            counts = new int[MARKET_CATS.length];
            for (Entry e : all) for (int c = 0; c < counts.length; c++) if (marketMatches(e, c)) counts[c]++;
        } else {
            counts = new int[LOCKER_CATS.length];
            for (int c = 0; c < counts.length; c++) {
                List<Entry> l = lockerEntries(c);
                counts[c] = l.size();
                if (c == lockerCat) all = l;
            }
        }
        String q = searchField.text.trim().toLowerCase();
        List<Entry> shown = new ArrayList<>();
        for (Entry e : all) {
            if (market && !cartOnly && !marketMatches(e, marketCat)) continue;
            if (market && cartOnly && !cart.contains(e.id)) continue;
            if (market && rarityFilter > 0 && !RARITIES[rarityFilter].equalsIgnoreCase(e.rarity)) continue;
            if (!q.isEmpty() && !e.name.toLowerCase().contains(q) && !kindTitle(e.kind).toLowerCase().contains(q)) continue;
            shown.add(e);
        }
        Entry picked = find(all, market ? selMarket : selLocker);
        if (picked == null) for (Entry e : all) if (e.equipped) { picked = e; break; }
        if (picked == null && !shown.isEmpty()) picked = shown.get(0);
        Entry hovered = find(all, hoverId);
        Entry preview = hovered != null ? hovered : picked;
        previewPanel(lx, top, lw, H, preview, picked, market);
        centrePanel(cx, top, cw, H, shown, picked, market);
        rightPanel(rx, top, rw, H, counts, market);
        hoverId = nextHoverId;
        nextHoverId = "";
    }

    private static Entry find(List<Entry> list, String id) {
        if (id == null || id.isEmpty()) return null;
        for (Entry e : list) if (e.id.equals(id)) return e;
        return null;
    }

    private void glass(float x, float y, float w, float h) {
        if (Theme.isDaybreak()) {
            for (int i = 3; i >= 1; i--) RenderUtil.roundedRect(x - i, y + i * 0.6f, w + i * 2, h + i * 2, 14 + i, 0x0C783C14);
            RenderUtil.roundedRect(x, y, w, h, 14, 0xFFFFFFFF);
            return;
        }
        RenderUtil.roundedRect(x, y + 2, w, h, 10, 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, 10, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
    }

    private void previewPanel(float x, float y, float w, float h, Entry preview, Entry picked, boolean market) {
        float infoH = Math.max(118, Math.min(150, h * 0.4f)), ph = h - infoH - 8;
        glass(x, y, w, ph);
        float vx = x + 4, vy = y + 4, vw = w - 8, vh = ph - 8;
        previewRect = new float[]{vx, vy, vw, vh};
        Scenery.draw(vx, vy, vw, vh, 0.5f);
        RenderUtil.gradient(vx, vy + vh * 0.55f, vw, vh * 0.45f, 0x00000000, 0x55000000);
        // you, on a soft shadow
        float target = viewYaw - 18;
        shownYaw += (target - shownYaw) * 0.25f;
        PlayerSkin skin = preview != null && preview.skin != null ? preview.skin : Skins.mine();
        // the skin renderer centres the figure in its box at about 0.86 of the box height
        float ch = Math.min((vh - 40) * 0.82f, vw * 1.3f), feet = vy + vh - 24;
        float sole = feet - ch * 0.07f;      // where the shoes are inside the box
        for (int i = 3; i >= 1; i--) {
            float sw = ch * (0.22f + 0.09f * i), sh = ch * (0.018f + 0.012f * i);
            RenderUtil.roundedRect(vx + vw / 2f - sw / 2, sole - sh / 2, sw, sh, sh / 2, (0x22 + 0x10 * (3 - i)) << 24);
        }
        pushClip(vx, vy, vw, vh);
        bigPlayer(skin, vx + vw / 2f, feet, ch, shownYaw);
        popClip();
        String label = preview == null ? "YOUR LOOK" : preview == picked ? "PREVIEW" : "TRYING ON";
        float lbw = Text.width(label, 5.8f, Text.BOLD) + 12;
        RenderUtil.roundedRect(vx + 6, vy + 6, lbw, 11, 5.5f, 0x90000000);
        Text.draw(label, vx + 12, vy + 6 + (11 - Text.height(5.8f)) / 2f, 5.8f, Text.BOLD, 0xFFFFFFFF);
        if (market && preview != null) Text.centered("Wearable preview arrives with the item", vx + vw / 2f, vy + 22, 6, Text.MEDIUM, 0xE0FFFFFF);
        boolean turned = Math.abs(viewYaw) > 0.5f;
        String rl = turned ? "Reset view" : "Drag to turn";
        float rwid = Text.width(rl, 6.5f, Text.SEMIBOLD) + 18;
        float rx = vx + (vw - rwid) / 2f, ry = vy + vh - 20;
        resetRect = turned ? new float[]{rx, ry, rwid, 14} : null;
        boolean over = turned && hit(rx, ry, rwid, 14, () -> viewYaw = 0);
        float f = fade("resetview", over);
        RenderUtil.roundedRect(rx, ry, rwid, 14, 7, turned ? RenderUtil.lerpColor(0xB0000000, 0xF2FFFFFF, f) : 0x60000000);
        Text.centered(rl, rx + rwid / 2f, ry + (14 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD,
                turned ? RenderUtil.lerpColor(0xFFFFFFFF, 0xFF1A140E, f) : 0xC0FFFFFF);

        float iy = y + ph + 8;
        glass(x, iy, w, infoH);
        float tx = x + 12, tw = w - 24, ty = iy + 10;
        if (picked == null) { Text.draw(cartOnly ? "Your cart is empty" : "Nothing here", tx, ty, 11, Text.DISPLAY, Theme.INK_STRONG); return; }
        Text.draw(Text.trim(picked.name, tw, 12, Text.DISPLAY), tx, ty, 12, Text.DISPLAY, Theme.INK_STRONG);
        ty += Text.height(12) + 4;
        float kx = tx;
        if (market) {
            int rc = Store.rarityColor(picked.rarity);
            RenderUtil.circle(kx + 2.5f, ty + Text.height(6.5f) / 2f, 2.5f, rc);
            kx += 8;
            kx += Text.draw(picked.rarity.toUpperCase(), kx, ty, 6.5f, Text.BOLD, rc) + 6;
        }
        Text.draw(kindName(picked.kind) + (picked.parts > 1 ? "  ·  " + picked.parts + " items" : ""), kx, ty, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
        ty += 12;
        if (market) {
            if (picked.owned) Text.draw("OWNED", tx, ty, 8, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            else price(picked, tx, ty, 9);
            ty += 14;
        }
        float btnY = iy + infoH - 26;
        for (String l : Text.wrap(picked.about, tw, 6.5f, Text.REGULAR)) {
            if (ty + 8 >= btnY) break;
            Text.draw(l, tx, ty, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            ty += 8.5f;
        }
        float bw = (tw - 6) / 2f;
        final Entry p = picked;
        if (market) {
            if (p.owned) button("wearit", "Wear it in Solarium", tx, btnY, tw, 18, true, true, () -> goLocker(p.kind));
            else {
                final boolean inCart = cart.contains(p.id);
                button("addcart", inCart ? "In cart  ✓" : "Add to cart", tx, btnY, bw, 18, false, true, () -> { if (inCart) cart.remove(p.id); else cart.add(p.id); });
                button("buynow", "Buy now", tx + bw + 6, btnY, bw, 18, true, true, () -> say(p.name + " arrives when the Sunmarket opens"));
            }
        } else {
            boolean ok = !p.equipped && p.equip != null;
            button("equip", p.equipped ? p.done + "  ✓" : "Equip", tx, btnY, bw, 18, true, ok, () -> p.equip.run());
            if (!com.sunclient.cosmetic.Catalog.SOON) button("more", "More in Sunmarket", tx + bw + 6, btnY, bw, 18, false, true, () -> goMarket(null));
        }
    }

    /** Your character, big: the skin renderer works in real pixels, so undo the lobby zoom around it. */
    private void bigPlayer(PlayerSkin skin, float cx, float feet, float h, float yaw) {
        if (wide == null) {
            wide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
            slim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
        }
        Model.Simple model = skin.model() == PlayerModelType.SLIM ? slim : wide;
        RenderUtil.G.pose().pushMatrix();
        RenderUtil.G.pose().scale(1 / zoom, 1 / zoom);
        Preview.figure(RenderUtil.G, model, skin.body().texturePath(), 0.97f * h * zoom / 2.125f, yaw, cx * zoom, feet * zoom);
        RenderUtil.G.pose().popMatrix();
    }

    private float price(Entry e, float x, float y, float size) {
        sunCoin(x + 4.5f, y + Text.height(size) / 2f);
        float px = x + 11;
        px += Text.draw(String.valueOf(e.price), px, y, size, Text.SEMIBOLD, Theme.INK_STRONG) + 5;
        if (e.was > e.price) {
            float ws = size * 0.78f, wy = y + (Text.height(size) - Text.height(ws)) / 2f;
            float ww = Text.draw(String.valueOf(e.was), px, wy, ws, Text.MEDIUM, Theme.INK_FAINT);
            RenderUtil.rect(px - 0.5f, wy + Text.height(ws) / 2f, ww + 1, 0.8f, Theme.INK_FAINT);
            px += ww + 5;
        }
        return px - x;
    }

    private static int percentOff(Entry e) { return e.was > e.price ? Math.round(100f * (e.was - e.price) / e.was) : 0; }

    private void centrePanel(float x, float y, float w, float h, List<Entry> shown, Entry picked, boolean market) {
        glass(x, y, w, h);
        boolean bo = hit(x + 10, y + 10, 18, 18, () -> setTab(HOME));
        float bf = fade("wback", bo);
        RenderUtil.circle(x + 19, y + 19, 9, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.INK, 0x2A), bf));
        Icons.arrowLeft(x + 19, y + 19, Theme.INK_STRONG);
        String title = market ? (cartOnly ? "Your cart" : "Sunmarket") : "Solarium";
        float titleW = Text.draw(title, x + 34, y + 11, 15, Text.DISPLAY, Theme.INK_STRONG);
        float doorX = door(x + w - 12, y + 9, market);
        float sx = x + 34 + titleW + 10, sy = y + 13 + (Text.height(15) - Text.height(7)) / 2f;
        String side = market ? "0 " + Store.currency : "Your locker";
        float sideW = Text.width(side, 7, Text.SEMIBOLD) + (market ? 11 : 0);
        if (sx + sideW < doorX - 8) {
            if (market) { sunCoin(sx + 4.5f, sy + Text.height(7) / 2f); Text.draw(side, sx + 11, sy, 7, Text.SEMIBOLD, Theme.INK_SOFT); }
            else Text.draw(side, sx, sy, 7, Text.SEMIBOLD, Theme.INK_SOFT);
        }
        float ry = y + 36, rh = 18, right = x + w - 12;
        if (market) {
            String cl = "Cart (" + cart.size() + ")";
            float cwid = Text.width(cl, 7, Text.SEMIBOLD) + 22;
            right -= cwid;
            pill("cart", cl, right, ry, cwid, rh, cartOnly, () -> { cartOnly = !cartOnly; gridScroll = 0; });
            String fl = rarityFilter == 0 ? "Filter" : RARITIES[rarityFilter];
            float fw = Text.width(fl, 7, Text.SEMIBOLD) + 22;
            right -= fw + 5;
            pill("filter", fl, right, ry, fw, rh, rarityFilter > 0, () -> { rarityFilter = (rarityFilter + 1) % RARITIES.length; gridScroll = 0; });
            right -= 5;
        } else {
            String hl = "Hover to try it on";
            right -= Text.width(hl, 6.5f, Text.MEDIUM);
            Text.draw(hl, right, ry + (rh - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
            right -= 10;
        }
        searchField.place(x + 12, ry, right - x - 12, rh);
        searchField.draw();
        if (searchField.text.isEmpty() && !searchField.focused) Icons.search(right - 10, ry + rh / 2f, Theme.INK_FAINT);

        float gx = x + 12, gw = w - 24, gy0 = ry + rh + 8, gy1 = y + h - 8;
        int cols = Math.max(2, (int) ((gw + 6) / (market ? 92 : 86)));
        float cardW = (gw - (cols - 1) * 6) / cols, cardH = Math.min(128, cardW * (market ? 1.22f : 1.14f));
        gridScroll = Math.max(0, Math.min(gridScroll, gridMax));
        float cy = gy0 - gridScroll;
        pushClip(gx, gy0, gw, gy1 - gy0);
        List<String> kinds = new ArrayList<>();
        for (Entry e : shown) if (!kinds.contains(e.kind)) kinds.add(e.kind);
        if (shown.isEmpty()) Text.centered(cartOnly ? "Nothing in your cart yet" : "Nothing matches", gx + gw / 2f, gy0 + 30, 8, Text.SEMIBOLD, Theme.INK_SOFT);
        if (market && cartOnly && !shown.isEmpty()) {
            int total = 0;
            for (Entry e : shown) total += e.price;
            final int sum = total;
            Text.draw("Total", gx, cy + 4, 7.5f, Text.SEMIBOLD, Theme.INK_SOFT);
            sunCoin(gx + 30, cy + 4 + Text.height(7.5f) / 2f);
            Text.draw(String.valueOf(total), gx + 37, cy + 4, 7.5f, Text.BOLD, Theme.INK_STRONG);
            if (cy + 18 > gy0) button("checkout", "Check out", gx + gw - 70, cy, 70, 16, true, true,
                    () -> say("Checkout opens with the Sunmarket (" + sum + " " + Store.currency + ")"));
            cy += 24;
        }
        for (String kind : kinds) {
            int n = 0;
            for (Entry e : shown) if (e.kind.equals(kind)) n++;
            float hw = Text.draw(kindTitle(kind).toUpperCase(), gx, cy, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            Text.draw(String.valueOf(n), gx + hw + 5, cy, 6.5f, Text.BOLD, Theme.INK_FAINT);
            RenderUtil.rect(gx + hw + 14 + Text.width(String.valueOf(n), 6.5f, Text.BOLD), cy + Text.height(6.5f) / 2f, gw, 0.6f, Theme.alpha(Theme.INK, 0x18));
            cy += 12;
            int i = 0;
            for (Entry e : shown) {
                if (!e.kind.equals(kind)) continue;
                float ix = gx + (i % cols) * (cardW + 6), iy = cy + (i / cols) * (cardH + 6);
                if (iy + cardH > gy0 - 4 && iy < gy1 + 4) card(e, ix, iy, cardW, cardH, gy0, gy1, picked != null && picked.id.equals(e.id), market);
                i++;
            }
            cy += ((i + cols - 1) / cols) * (cardH + 6) + 6;
        }
        if (!market && lockerCat == 0) cy = skinRow(gx, cy + 2, gw);
        popClip();
        gridMax = Math.max(0, cy + gridScroll - gy1 + 6);
        if (gridMax > 0) {
            float vh = gy1 - gy0, bh = Math.max(20, vh * vh / (vh + gridMax));
            float by = gy0 + (vh - bh) * (gridScroll / gridMax);
            RenderUtil.roundedRect(x + w - 6, by, 2.5f, bh, 1.25f, Theme.alpha(Theme.INK, 0x30));
        }
    }

    /** The door to the other half: Solarium in the Sunmarket, Sunmarket in the Solarium. Returns its left edge. */
    private float door(float right, float y, boolean market) {
        if (com.sunclient.cosmetic.Catalog.SOON) return right;
        String label = market ? "SOLARIUM" : "SUNMARKET", sub = market ? "Wear what you own" : "Find something new";
        float w = Math.max(trackedWidth(label, 7), Text.width(sub, 5.8f, Text.MEDIUM)) + 40, h = 22, x = right - w;
        final String kind = market ? MARKET_KIND[marketCat] : LOCKER_KIND[lockerCat];
        boolean over = hit(x, y, w, h, () -> { if (market) goLocker(kind); else goMarket(kind); });
        float f = fade("door", over);
        int a = market ? 0xFF6A5ACD : 0xFFFFC94D, b = market ? 0xFFE0709A : 0xFFFF8E6B;
        RenderUtil.roundedRect(x, y + 1.5f, w, h, h / 2f, 0x40000000);
        RenderUtil.hGradient(x + h / 2f, y - f, w - h, h, a, b);
        RenderUtil.circle(x + h / 2f, y - f + h / 2f, h / 2f, a);
        RenderUtil.circle(x + w - h / 2f, y - f + h / 2f, h / 2f, b);
        // a slow shine runs across it
        float shine = (System.currentTimeMillis() % 3200L) / 3200f;
        if (shine < 0.4f) {
            float shx = x + h / 2f + (w - h) * (shine / 0.4f);
            RenderUtil.hGradient(shx - 8, y - f + 2, 8, h - 4, 0x00FFFFFF, 0x50FFFFFF);
            RenderUtil.hGradient(shx, y - f + 2, 8, h - 4, 0x50FFFFFF, 0x00FFFFFF);
        }
        int ink = market ? 0xFFFFFFFF : 0xFF22150A;
        float ix = x + 12, iy = y - f + h / 2f;
        if (market) {      // a coat hanger
            RenderUtil.circle(ix, iy - 3.5f, 1.6f, ink);
            RenderUtil.triangle(ix, iy - 2, ix - 6, iy + 3.5f, ix + 6, iy + 3.5f, ink);
            RenderUtil.triangle(ix, iy, ix - 3.8f, iy + 2.6f, ix + 3.8f, iy + 2.6f, a);
        } else {           // a sunstone
            RenderUtil.circle(ix, iy, 5, 0xFFE8A33D);
            RenderUtil.circle(ix, iy, 3.7f, 0xFFFFE0A0);
            RenderUtil.halfDisc(ix, iy + 0.9f, 2.2f, 0xFFE8A33D);
        }
        drawTracked(label, x + 22, y - f + 3.5f, 7, ink);
        Text.draw(sub, x + 22, y - f + 12.5f, 5.8f, Text.MEDIUM, Theme.alpha(ink, 0xC8));
        Icons.chevronRight(x + w - 9 + f * 1.5f, y - f + h / 2f, ink);
        return x;
    }

    private void pill(String key, String label, float x, float y, float w, float h, boolean on, Runnable action) {
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        boolean day = Theme.isDaybreak();
        RenderUtil.roundedRect(x, y, w, h, h / 2f, on ? (day ? 0xFF24170F : Theme.alpha(Theme.ACCENT, 0xFF))
                : day ? RenderUtil.lerpColor(0xFFFFFFFF, 0xFFF6EDE3, f)
                : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x10), Theme.alpha(Theme.INK, 0x26), f));
        Text.centered(label, x + w / 2f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD, on ? (day ? 0xFFFFF7EE : 0xFFFFFFFF) : Theme.INK);
    }

    private boolean clippedHit(float x, float y, float w, float h, float y0, float y1, Runnable action) {
        float a = Math.max(y, y0), b = Math.min(y + h, y1);
        return b > a && hit(x, a, w, b - a, action);
    }

    private void card(Entry e, float x, float y, float w, float h, float y0, float y1, boolean picked, boolean market) {
        boolean over = clippedHit(x, y, w, h, y0, y1, () -> { if (market) selMarket = e.id; else selLocker = e.id; });
        if (over) nextHoverId = e.id;
        float f = fade("card" + e.id, over || picked);
        y -= over ? 1.2f : 0;
        if (Theme.isDaybreak()) {
            if (picked) RenderUtil.roundedRect(x - 1.2f, y - 1.2f, w + 2.4f, h + 2.4f, 10.2f, 0xFF24170F);
            RenderUtil.roundedRect(x, y + 2 + f, w, h, 9, Theme.alpha(0x783C14, 0x16 + (int) (0x10 * f)));
            RenderUtil.roundedRect(x, y, w, h, 9, 0xFFFFFFFF);
        } else {
            RenderUtil.roundedRect(x, y + 1.5f, w, h, 8, 0x28000000);
            RenderUtil.roundedRect(x, y, w, h, 8, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x0E), Theme.alpha(Theme.ACCENT, 0x1E), f));
        }
        float artH = h - (market ? 52 : 44);
        // the art box: a piece of the scene (themes draw their own), tinted by rarity in the shop, clipped to the box
        float ax = x + 3, ay = y + 3, aw = w - 6;
        pushClip(ax, ay, aw, artH);
        if (!"theme".equals(e.kind)) {
            Scenery.draw(ax, ay, aw, artH, 0.55f);
            int tint = market ? Store.rarityColor(e.rarity) : Theme.SUN_A;
            RenderUtil.gradient(ax, ay, aw, artH, Theme.alpha(tint, market ? 0x70 : 0x38), Theme.alpha(tint, 0x10));
            RenderUtil.gradient(ax, ay + artH * 0.55f, aw, artH * 0.45f, 0x00000000, 0x70000000);
            RenderUtil.roundedRect(ax + aw / 2f - aw * 0.22f, ay + artH - 6, aw * 0.44f, 4, 2, 0x40000000);
        }
        if (e.art != null) e.art.draw(ax, ay, aw, artH, over);
        RenderUtil.outline(ax, ay, aw, artH, 0.6f, 0x30FFFFFF);
        popClip();
        int off = percentOff(e);
        if (market && off > 0) {
            String bl = off + "% OFF";
            float bw = Text.width(bl, 5.5f, Text.BOLD) + 8;
            RenderUtil.roundedRect(x + 6, y + 6, bw, 10, 5, 0xFFFF6A4D);
            Text.draw(bl, x + 10, y + 6 + (10 - Text.height(5.5f)) / 2f, 5.5f, Text.BOLD, 0xFFFFFFFF);
        }
        if (e.equipped && !market) {
            RenderUtil.circle(x + w - 11, y + 11, 5.5f, Theme.ACCENT);
            Icons.check(x + w - 11, y + 11, 0xFFFFFFFF);
        }
        if (picked) RenderUtil.roundedOutline(x, y, w, h, 8, 1.2f, Theme.ACCENT);
        float ty = y + 3 + artH + 5;
        Text.draw(Text.trim(e.name, w - 12, 7.5f, Text.SEMIBOLD), x + 7, ty, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        ty += 10;
        if (market) {
            if (e.owned) Text.draw("Owned", x + 7, ty, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            else price(e, x + 7, ty, 7);
            if (e.parts > 1) Text.right(e.parts + " bundled", x + w - 7, ty + 1, 5.8f, Text.MEDIUM, Theme.INK_SOFT);
            final boolean inCart = cart.contains(e.id);
            float by = y + h - 17, bw = w - 12;
            boolean bo = !e.owned && clippedHit(x + 6, by, bw, 12, y0, y1, () -> {
                if (inCart) cart.remove(e.id); else { cart.add(e.id); say(e.name + " is in your cart"); }
            });
            float bf = fade("cartbtn" + e.id, bo);
            RenderUtil.roundedRect(x + 6, by, bw, 12, 6, inCart ? Theme.alpha(Theme.ACCENT, 0xFF)
                    : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.INK, 0x2C), bf));
            String bl = e.owned ? "Owned" : inCart ? "In cart  ✓" : "+  Add to cart";
            Text.centered(bl, x + w / 2f, by + (12 - Text.height(6.2f)) / 2f, 6.2f, Text.SEMIBOLD, inCart ? 0xFFFFFFFF : Theme.INK);
        } else {
            Text.draw(Text.trim(e.sub, w - 14, 5.8f, Text.MEDIUM), x + 7, ty, 5.8f, Text.MEDIUM, Theme.INK_SOFT);
            float by = y + h - 15, bw = w - 12;
            boolean can = !e.equipped && e.equip != null;
            boolean bo = can && clippedHit(x + 6, by, bw, 11, y0, y1, () -> { e.equip.run(); selLocker = e.id; });
            float bf = fade("eqbtn" + e.id, bo);
            RenderUtil.roundedRect(x + 6, by, bw, 11, 5.5f, e.equipped ? Theme.alpha(Theme.ACCENT, 0x30)
                    : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.ACCENT, 0xFF), bf));
            Text.centered(e.equipped ? e.done : "Equip", x + w / 2f, by + (11 - Text.height(6)) / 2f, 6, Text.SEMIBOLD,
                    e.equipped ? Theme.alpha(Theme.ACCENT, 0xFF) : bf > 0.5f ? 0xFFFFFFFF : Theme.INK);
        }
    }

    private float skinRow(float x, float y, float w) {
        Text.draw("Wear another account's skin", x, y, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        y += 12;
        skinField.place(x, y, w - 60, 18);
        skinField.draw();
        button("wear", "Wear", x + w - 54, y, 54, 18, true, true, () -> wear(skinField.text));
        y += 26;
        for (String l : Text.wrap("Offline accounts have no skin: wear any Minecraft account's skin here. You see it on you in game too.", w, 6.5f, Text.REGULAR)) {
            Text.draw(l, x, y, 6.5f, Text.REGULAR, Theme.INK_SOFT); y += 8.5f;
        }
        return y + 6;
    }

    private void rightPanel(float x, float y, float w, float h, int[] counts, boolean market) {
        String[] cats = market ? MARKET_CATS : LOCKER_CATS;
        float rowH = 15, playH = 74;
        float bh = 30 + cats.length * (rowH + 1) + 6;
        boolean play = bh + 8 + playH <= h;
        if (!play) bh = h;
        glass(x, y, w, bh);
        Text.draw("BROWSE", x + 12, y + 12, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        float ry = y + 26;
        int cur = market ? (cartOnly ? -1 : marketCat) : lockerCat;
        for (int i = 0; i < cats.length && ry + rowH <= y + bh - 4; i++) {
            final int idx = i;
            boolean over = hit(x + 6, ry, w - 12, rowH, () -> {
                if (market) { marketCat = idx; cartOnly = false; } else lockerCat = idx;
                gridScroll = 0;
            });
            float f = fade("browse" + i, over);
            boolean on = i == cur;
            if (on) {
                RenderUtil.roundedRect(x + 6, ry, w - 12, rowH, 5, Theme.alpha(Theme.ACCENT, 0x2C));
                RenderUtil.roundedRect(x + 6, ry + 3, 2, rowH - 6, 1, Theme.alpha(Theme.ACCENT, 0xFF));
            } else if (f > 0.01f) RenderUtil.roundedRect(x + 6, ry, w - 12, rowH, 5, Theme.alpha(Theme.INK, (int) (0x12 * f)));
            float ty = ry + (rowH - Text.height(7)) / 2f;
            Text.draw(cats[i], x + 14, ty, 7, on ? Text.SEMIBOLD : Text.MEDIUM, on ? Theme.INK_STRONG : Theme.INK);
            Text.right(String.valueOf(counts[i]), x + w - 13, ty, 6.5f, Text.SEMIBOLD, on ? Theme.alpha(Theme.ACCENT, 0xFF) : Theme.INK_FAINT);
            ry += rowH + 1;
        }
        if (!play) return;
        float py = y + h - playH;
        glass(x, py, w, playH);
        Text.draw("PLAY", x + 12, py + 10, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        String[] modes = {"LONER", "ARENA"};
        float sx = x + 10, sw = w - 20, sy = py + 22;
        RenderUtil.roundedRect(sx, sy, sw, 16, 8, Theme.alpha(Theme.INK, 0x14));
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            float hx = sx + i * sw / 2f;
            boolean over = hit(hx, sy, sw / 2f, 16, () -> mode = idx);
            boolean on = mode == i;
            if (on) RenderUtil.roundedRect(hx + 2, sy + 2, sw / 2f - 4, 12, 6, Theme.LIGHT ? 0xFF1A140E : 0xF2FFFFFF);
            drawTracked(modes[i], hx + sw / 4f - trackedWidth(modes[i], 6.2f) / 2f, sy + (16 - Text.height(6.2f)) / 2f, 6.2f,
                    on ? (Theme.LIGHT ? 0xFFFFFFFF : 0xFF1A140E) : over ? Theme.INK_STRONG : Theme.INK_SOFT);
        }
        float bx = sx, by = sy + 22, bw = sw, bhh = 24;
        boolean over = hit(bx, by, bw, bhh, () -> mc.gui.setScreen(mode == 0 ? new SelectWorldScreen(this) : new JoinMultiplayerScreen(this)));
        float f = fade("wplay", over);
        dayPlay(bx, by, bw, bhh, 8.5f, f);
    }

    private void wear(String name) {
        name = name.trim();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) { say("That isn't a Minecraft name"); return; }
        Skins.wear(name);
        say("Wearing " + name + "'s skin");
    }

    // ------------------------------------------------------------------ SOLSTICE PASS

    /** The Solstice Pass and the Sunmarket until cosmetics open. */
    private void soonPage(String eyebrow, String title, String text) {
        float[] c = panel(16, 40, width - 32, height - 56, eyebrow, title);
        Text.draw("Coming soon", c[0], c[1] + 2, 11, Text.SEMIBOLD, Theme.INK_STRONG);
        float y = c[1] + 20;
        for (String l : Text.wrap(text, Math.min(300, c[2]), 8, Text.REGULAR)) {
            Text.draw(l, c[0], y, 8, Text.REGULAR, Theme.INK_SOFT);
            y += 11.5f;
        }
    }

    private void pass() {
        if (com.sunclient.cosmetic.Catalog.SOON) {
            soonPage("SOLSTICE PASS", "Solstice Pass", "Levels and rewards arrive in a later update, together with capes, wings and pets.");
            return;
        }
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        float[] c = panel(x, y, w, h, "SOLSTICE PASS", Store.season);
        float cx = c[0], cy = c[1], cw = c[2];
        Text.draw("Level 0 / 30  ·  play to earn stars (coming soon)", cx, cy - 2, 7, Text.MEDIUM, Theme.INK_SOFT);
        RenderUtil.roundedRect(cx, cy + 9, 160, 4, 2, Theme.alpha(Theme.INK, 0x18));
        button("unlock", "Unlock Premium  ·  " + Store.passPrice + " " + Store.currency, cx + cw - 150, cy - 6, 150, 18, true, true,
                () -> say("The Solstice Pass opens with the Sun Client servers"));
        float top = cy + 22, rowH = Math.max(66, Math.min(124, (y + h - 22 - top - 20) / 2f)), tileW = Math.max(54, Math.min(84, rowH * 0.74f)), gap = 6;
        float viewW = cw - 46, maxScroll = Math.max(0, 30 * (tileW + gap) + 24 - viewW);
        passScroll = Math.max(0, Math.min(passScroll, maxScroll));
        Text.draw("FREE", cx, top + rowH / 2f - 4, 7, Text.BOLD, Theme.INK);
        Text.draw("PREMIUM", cx, top + rowH + 20 + rowH / 2f - 4, 7, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        float lx = cx + 46;
        pushClip(lx, 0, viewW, height);
        java.util.Map<Integer, Store.Item> free = new java.util.HashMap<>(), prem = new java.util.HashMap<>();
        for (Store.Item it : Store.free()) free.put(it.tier, it);
        for (Store.Item it : Store.premium()) prem.put(it.tier, it);
        RewardArt.begin();
        for (int t = 1; t <= 30; t++) {
            float tx = lx + (t - 1) * (tileW + gap) - passScroll + (t == 30 ? 4 : 0);
            float tw = t == 30 ? tileW + 18 : tileW;
            if (tx > lx + viewW || tx + tw < lx) continue;
            passTile(tx, top, tw, rowH, t, free.get(t), false);
            Text.centered(String.valueOf(t), tx + tw / 2f, top + rowH + 5, 7, Text.BOLD, t % 10 == 0 ? Theme.alpha(Theme.ACCENT, 0xFF) : Theme.INK_SOFT);
            passTile(tx, top + rowH + 20, tw, rowH, t, prem.get(t), true);
        }
        popClip();
        if (passScroll > 0) button("pl", "<", lx - 2, top + rowH + 4, 16, 16, false, true, () -> passScroll -= 240);
        if (passScroll < maxScroll) button("pr", ">", lx + viewW - 14, top + rowH + 4, 16, 16, false, true, () -> passScroll += 240);
        Text.draw("Season 1 is just the start: 30 tiers now, new rewards every season. Hover one to turn it.", cx, y + h - 16, 6.5f, Text.REGULAR, Theme.INK_SOFT);
    }

    private void passTile(float x, float y, float w, float h, int tier, Store.Item it, boolean premium) {
        int metal = !premium ? 0 : tier == 10 ? 0xFFB87333 : tier == 20 ? 0xFFC0C6CF : tier == 30 ? 0xFFFFC83A : 0;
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
            RenderUtil.cornerMasks(x, y, w, h, 6, Theme.isDaybreak() ? 0xFFFFF7EE : Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        } else {
            RenderUtil.roundedRect(x, y, w, h, 6, premium ? Theme.alpha(Theme.ACCENT, 0x2A) : Theme.alpha(Theme.INK, 0x16));
        }
        int ink = metal != 0 ? 0xFF1A140E : Theme.INK_STRONG;
        // the reward itself on a piece of the scene, clipped to its box and to the scrolling strip
        float head = metal != 0 ? 11 : 3, ax = x + 3, ay = y + head, aw = w - 6, ah = h - head - 21;
        int tint = metal != 0 ? metal : premium ? Theme.ACCENT : Theme.SUN_A;
        pushClip(ax, ay, aw, ah);
        Scenery.draw(ax, ay, aw, ah, 0.55f);
        RenderUtil.gradient(ax, ay, aw, ah, Theme.alpha(tint, 0x70), Theme.alpha(tint, 0x18));
        RenderUtil.gradient(ax, ay + ah * 0.55f, aw, ah * 0.45f, 0x00000000, 0x70000000);
        RewardArt.draw(it, ax * zoom, ay * zoom, aw * zoom, ah * zoom, over);
        popClip();
        RenderUtil.outline(ax, ay, aw, ah, 0.6f, 0x30FFFFFF);
        boolean mine = true;
        for (com.sunclient.cosmetic.Cosmetic cs : Store.cosmetics(it)) if (!com.sunclient.cosmetic.Catalog.owned(cs)) mine = false;
        if (mine) { RenderUtil.circle(x + w - 9, ay + 6, 4.5f, Theme.alpha(Theme.ACCENT, 0xFF)); Icons.check(x + w - 9, ay + 6, 0xFFFFFFFF); }
        List<String> lines = Text.wrap(it.name, w - 6, 5.8f, Text.SEMIBOLD);
        int n = Math.min(2, lines.size());
        for (int i = 0; i < n; i++) Text.centered(lines.get(i), x + w / 2f, y + h - 18 + (n == 1 ? 3.5f : 0) + i * 7.5f, 5.8f, Text.SEMIBOLD, ink);
        if (metal != 0 && tier == 30) Text.centered("GRAND PRIZE", x + w / 2f, y + 3.5f, 5, Text.BOLD, 0xFF5A3A08);
        else if (metal != 0) Text.centered(tier == 10 ? "BRONZE" : "SILVER", x + w / 2f, y + 3.5f, 5, Text.BOLD, 0xFF2A1E12);
        if (over) tooltip(it.name + "  ·  " + it.about, x + w / 2f - 10, y + h + 4, false);
    }

    /** A little symbol per kind, about 14 units wide at k = 1 (a = its second colour). */
    private static void kindIcon(String kind, float x, float y, float k, int c, int a) {
        switch (kind) {
            case "cape":
                RenderUtil.roundedRect(x - 5 * k, y - 6 * k, 10 * k, 13 * k, 1.5f * k, c);
                RenderUtil.rect(x - 6 * k, y - 7 * k, 12 * k, 2 * k, c);
                RenderUtil.halfDisc(x, y + 2 * k, 3 * k, a);
                break;
            case "wings":
                for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 3; i++)
                    RenderUtil.triangle(x + s * k, y - 2 * k + i * 2 * k, x + s * (8 - i * 1.6f) * k, y - (6 - i * 4) * k, x + s * k, y + (1 + i * 2) * k, i == 1 ? a : c);
                break;
            case "halo":
                RenderUtil.ring(x, y, 4.6f * k, 6.6f * k, c, c);
                break;
            case "headphones":
                RenderUtil.ring(x, y, 5 * k, 6.4f * k, c, c);
                RenderUtil.roundedRect(x - 8 * k, y - 1 * k, 4 * k, 7 * k, 1.8f * k, a);
                RenderUtil.roundedRect(x + 4 * k, y - 1 * k, 4 * k, 7 * k, 1.8f * k, a);
                break;
            case "eyewear":
                RenderUtil.roundedRect(x - 8 * k, y - 3 * k, 7 * k, 6 * k, 2 * k, c);
                RenderUtil.roundedRect(x + 1 * k, y - 3 * k, 7 * k, 6 * k, 2 * k, c);
                RenderUtil.rect(x - 1 * k, y - 1.5f * k, 2 * k, 1.4f * k, c);
                break;
            case "bandana":
                RenderUtil.roundedRect(x - 7 * k, y - 4 * k, 12 * k, 5 * k, 1.2f * k, c);
                RenderUtil.triangle(x + 4 * k, y - 2 * k, x + 9 * k, y + 1 * k, x + 7 * k, y + 5 * k, a);
                break;
            case "scarf":
                RenderUtil.roundedRect(x - 6 * k, y - 6 * k, 12 * k, 5 * k, 2 * k, c);
                RenderUtil.roundedRect(x + 1 * k, y - 3 * k, 4 * k, 10 * k, 1 * k, a);
                break;
            case "gloves":
                RenderUtil.roundedRect(x - 4 * k, y - 5 * k, 8 * k, 8 * k, 2.4f * k, c);
                RenderUtil.roundedRect(x + 3 * k, y - 2 * k, 3 * k, 5 * k, 1.4f * k, c);
                RenderUtil.rect(x - 4 * k, y + 4 * k, 8 * k, 2 * k, a);
                break;
            case "shoes":
                RenderUtil.roundedRect(x - 6 * k, y - 4 * k, 6 * k, 8 * k, 1.4f * k, c);
                RenderUtil.roundedRect(x - 6 * k, y, 13 * k, 4 * k, 1.6f * k, c);
                RenderUtil.rect(x - 6 * k, y + 4.4f * k, 13 * k, 1.4f * k, a);
                break;
            case "aura":
                for (int i = 0; i < 8; i++) {
                    double t = Math.PI * i / 4;
                    RenderUtil.circle(x + (float) Math.cos(t) * 6 * k, y + (float) Math.sin(t) * 6 * k, (i % 2 == 0 ? 1.5f : 0.9f) * k, i % 2 == 0 ? c : a);
                }
                RenderUtil.circle(x, y, 2.4f * k, c);
                break;
            case "pet": case "petemote": case "grand":
                RenderUtil.circle(x, y + 2.4f * k, 3.4f * k, c);          // a paw
                for (int i = 0; i < 4; i++) RenderUtil.circle(x + (i - 1.5f) * 3.4f * k, y - (i == 1 || i == 2 ? 4 : 2) * k, 1.6f * k, "pet".equals(kind) ? c : a);
                break;
            default:
                RenderUtil.roundedRect(x - 5 * k, y - 6 * k, 10 * k, 12 * k, 2 * k, c);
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
        com.sunclient.net.SunNet n = Friends.net();
        float left = Math.min(220, cw * 0.42f);
        // you: name, permanent ID (click to copy), status
        Text.draw("You: " + n.sunName(), cx, cy, 8, Text.SEMIBOLD, Theme.INK_STRONG);
        final String myId = n.sunId();
        float iy = cy + 13;
        if (!myId.isEmpty()) {
            String idLabel = System.currentTimeMillis() < idCopiedUntil ? "Copied!" : "ID " + myId;
            float iw = Text.width(idLabel, 6.5f, Text.SEMIBOLD) + 14;
            boolean over = hit(cx, iy, iw, 14, () -> { mc.keyboardHandler.setClipboard(myId); idCopiedUntil = System.currentTimeMillis() + 1500; say("Copied your Sun ID " + myId); });
            RenderUtil.roundedRect(cx, iy, iw, 14, 7, Theme.alpha(Theme.INK, over ? 0x22 : 0x10));
            Text.draw(idLabel, cx + 7, iy + (14 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, Theme.INK);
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
        for (final com.sunclient.net.SunNet.Request q : n.requests()) {
            RenderUtil.roundedRect(lx, ly, lw, 22, 6, Theme.alpha(Theme.ACCENT, 0x18));
            Text.draw(q.name + " wants to be friends", lx + 8, ly + (22 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            button("acc" + q.uid, "Accept", lx + lw - 104, ly + 3, 52, 16, true, true, () -> Friends.act("…", this::say, () -> { n.acceptRequest(q.uid); return "You're friends with " + q.name; }));
            button("dec" + q.uid, "Decline", lx + lw - 48, ly + 3, 46, 16, false, true, () -> Friends.act("…", this::say, () -> { n.declineRequest(q.uid); return null; }));
            ly += 26;
        }
        for (final com.sunclient.net.SunNet.Invite iv : n.invites()) {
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
        if (com.sunclient.net.SunNet.SOON) {
            Text.draw("Coming soon", cx, cy, 9, Text.SEMIBOLD, Theme.INK_STRONG);
            float sy = cy + 16;
            for (String l : Text.wrap("Friends, parties and invites arrive in a later update.", cw, 7, Text.REGULAR)) {
                Text.draw(l, cx, sy, 7, Text.REGULAR, Theme.INK_SOFT);
                sy += 9.5f;
            }
            return;
        }
        Text.draw("Sign in to party up", cx, cy, 9, Text.SEMIBOLD, Theme.INK_STRONG);
        float ly = cy + 16;
        for (String l : Text.wrap("Parties and friends are for Sun Client accounts. Open the launcher, go to Friends and continue "
                + "with your Microsoft account. Add people by their Minecraft name, Sun Client username or Sun ID.", cw, 7, Text.REGULAR)) {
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
        RenderUtil.G.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, tex, (int) x, (int) y, 8, 8, sz, sz, 8, 8, 64, 64);
        RenderUtil.G.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, tex, (int) x, (int) y, 40, 8, sz, sz, 8, 8, 64, 64);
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
        final com.sunclient.net.SunNet n = Friends.net();
        final com.sunclient.net.SunNet.Party p = n.party();
        float[] c = panel(x, y, w, h, "PARTY UP", "Your party  " + p.members.size() + "/" + com.sunclient.net.SunNet.PARTY_MAX);
        float cx = c[0], cy = c[1], cw = c[2];
        button("pclose", "Done", x + w - 54, y + 12, 42, 16, false, true, () -> { partyOpen = false; memberMenu = -1; });
        for (int i = 0; i < p.members.size(); i++) {
            final com.sunclient.net.SunNet.Person m = p.members.get(i);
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
        if (p.members.size() < com.sunclient.net.SunNet.PARTY_MAX) {
            partyField.place(cx, ay, cw - 56, 18);
            partyField.draw();
            button("padd", "Invite", cx + cw - 50, ay, 50, 18, true, true, () -> addToParty(partyField.text));
            Text.draw("Invite by Sun Client username or Sun ID. Click a member for options.", cx, ay + 22, 6.5f, Text.REGULAR, Theme.INK_SOFT);
        } else Text.draw("Party full.", cx, ay + 4, 7, Text.MEDIUM, Theme.INK_SOFT);
        if (!p.id.isEmpty()) button("pleave", "Leave", x + 14, y + h - 22, 44, 14, false, true,
                () -> Friends.act("Leaving…", this::say, () -> { n.leaveParty(); return "You left the party"; }));
        if (memberMenu >= 0 && memberMenu < p.members.size()) {
            final com.sunclient.net.SunNet.Person m = p.members.get(memberMenu);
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
        for (Field f : fields()) f.focused = f.visible && f.contains((int) z.x(), (int) z.y());
        int realW = width, realH = height;
        float[] me = playerRect(realW, realH, 0, 1);
        float[] pv = previewRect;
        float[] rr = resetRect;
        boolean onReset = rr != null && z.x() >= rr[0] && z.x() < rr[0] + rr[2] && z.y() >= rr[1] && z.y() < rr[1] + rr[3];
        if ((tab == LOCKER || tab == MARKET && !com.sunclient.cosmetic.Catalog.SOON) && Mouse.button(e.button()) == 0 && pv != null && !partyOpen && !onReset
                && z.x() >= pv[0] && z.x() < pv[0] + pv[2] && z.y() >= pv[1] && z.y() < pv[1] + pv[3]) {
            dragging = true;                       // drag the preview to turn yourself around
            return true;
        }
        if (tab == HOME && Mouse.button(e.button()) == 0 && e.x() >= me[0] && e.x() < me[0] + me[2] && e.y() >= me[1] && e.y() < me[1] + me[3] && !partyOpen) {
            dragFrom = (float) e.x();
            return true;
        }
        width = (int) (realW / zoom); height = (int) (realH / zoom);
        try { return super.mouseClicked(z, dbl); } finally { width = realW; height = realH; }
    }

    private Field[] fields() { return new Field[]{partyField, friendField, skinField, searchField}; }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!Float.isNaN(dragFrom)) { spinY += (float) dx * 2.5f; return true; }
        if (dragging) { viewYaw += (float) dx / zoom * 1.6f; shownYaw += (float) dx / zoom * 1.6f; return true; }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (!Float.isNaN(dragFrom)) { dragFrom = Float.NaN; spinY *= 0; return true; }
        if (dragging) { dragging = false; return true; }
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (tab == PASS) passScroll -= (float) sy * 40;
        if (tab == LOCKER || tab == MARKET && !com.sunclient.cosmetic.Catalog.SOON) gridScroll = Math.max(0, Math.min(gridMax, gridScroll - (float) Math.signum(sy) * 48));
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        boolean typing = false;
        for (Field f : fields()) typing |= f.focused && f.visible;
        if (!typing && !partyOpen && com.sunclient.SunClient.MINIGAMES.matches(e)) { mc.gui.setScreen(new MinigamesScreen(this)); return true; }
        if (!typing && !partyOpen && tab == 0 && com.sunclient.SunClient.EMOTES.matches(e)) { mc.gui.setScreen(new EmoteWheel(this, true)); return true; }
        return super.keyPressed(e);
    }

    @Override
    protected void keyTyped(char c, int key) {
        for (Field f : fields()) {
            if (!f.focused) continue;
            if (key == Keyboard.KEY_ESCAPE) { f.focused = false; return; }
            if (f == searchField) { f.type(c, key); gridScroll = 0; return; }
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
