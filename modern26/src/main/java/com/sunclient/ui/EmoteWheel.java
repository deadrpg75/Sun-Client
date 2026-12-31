package com.sunclient.ui;

import com.sunclient.SunClient;
import com.sunclient.emote.Emote;
import com.sunclient.emote.Emotes;
import com.sunclient.cosmetic.Catalog;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.Model;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Hold B: a radial menu of emotes over the game or the lobby, with your skin in the middle
 * previewing the one you point at. Let go of B (or click) to play it; 1-5 pick directly; the centre cancels.
 * The bar on top switches to pet emotes (click it, Q / E, Tab or the scroll wheel): the same wheel for your pet.
 */
public class EmoteWheel extends SunScreen {
    private static final Emote[] EMOTES = Emote.values();
    private final long opened = System.currentTimeMillis();
    /** Opened from the lobby: the emote plays on your lobby character and the lobby comes back. */
    private final SunLobby lobby;

    /** Opened by holding B (let go to play); false when opened with a click (then click or 1-5 picks). */
    private final boolean held;

    public EmoteWheel() { this(null, true); }

    public EmoteWheel(SunLobby lobby, boolean held) { super(lobby); this.lobby = lobby; this.held = held; }
    private final float[] pop = new float[EMOTES.length];
    /** Showing pet emotes; remembered for the next time the wheel opens. */
    private static boolean petMode;
    private final float[] tabFade = new float[2];
    private long modeSince = System.currentTimeMillis();
    private final java.util.List<com.sunclient.cosmetic.Cosmetic> petEmotes = Catalog.petEmotes();

    /** Design checks: open on the pet emote bar. */
    public EmoteWheel pets(boolean on) { petMode = on; return this; }

    private int count() { return petMode ? petEmotes.size() : EMOTES.length; }

    private com.sunclient.cosmetic.Cosmetic pet() {
        return Catalog.worn(com.sunclient.cosmetic.Slot.PET);
    }

    private boolean usable(int i) {
        if (!petMode) return true;
        return pet() != null && i >= 0 && i < petEmotes.size() && Catalog.owned(petEmotes.get(i));
    }

    private void switchMode(boolean pets) {
        if (pets == petMode || com.sunclient.cosmetic.Catalog.SOON) return;
        petMode = pets;
        modeSince = System.currentTimeMillis();
        hovered = -1;
        java.util.Arrays.fill(pop, 0);
        UiSound.click();
    }
    private int hovered = -1;
    private long hoverSince = System.currentTimeMillis();
    private boolean done;
    /** Design checks: pretend the mouse points at this slice and B is held. */
    public int testHover = -1;

    private static boolean keyHeld() {
        com.mojang.blaze3d.platform.InputConstants.Key[] pair = com.sunclient.hooks.Chords.of(SunClient.EMOTES);
        return com.sunclient.hooks.Chords.down(pair != null ? pair[1] : ((com.sunclient.mixin.KeyMappingAccess) SunClient.EMOTES).sun$key());
    }

    @Override
    public void tick() {
        if (testHover >= 0 || !held || Boolean.getBoolean("sunclient.autotest")) return;
        if (!done && !keyHeld() && System.currentTimeMillis() - opened > 120) choose(hovered);
    }

    private void choose(int i) {
        if (done) return;
        if (i >= 0 && !usable(i)) return;          // locked pet emote, or no pet: keep the wheel open
        done = true;
        if (petMode) {
            int style = i >= 0 ? petEmotes.get(i).style : -1;
            if (lobby != null) {
                mc.gui.setScreen(lobby);
                if (style >= 0) { UiSound.click(); lobby.playPetEmote(style); }
                return;
            }
            mc.gui.setScreen(null);
            if (style >= 0) { UiSound.click(); com.sunclient.cosmetic.Pets.emote(style); }
            return;
        }
        if (lobby != null) {
            mc.gui.setScreen(lobby);
            if (i >= 0) { UiSound.click(); lobby.playEmote(EMOTES[i]); }
            return;
        }
        mc.gui.setScreen(null);
        if (i >= 0) { UiSound.click(); Emotes.play(EMOTES[i]); }
    }

    /** The bar on top: EMOTES | PET EMOTES. Returns the tab under the mouse, or -1. */
    private int tabAt(int mx, int my, float cx, float y) {
        float w = 74, h = 15;
        for (int i = 0; i < 2; i++) {
            float x = cx - w + i * w;
            if (mx >= x && mx < x + w && my >= y && my < y + h) return i;
        }
        return -1;
    }

    private float barY;
    private long lastFrame = System.nanoTime();

    private long wheelAt;

    @Override
    protected void onScroll(int dir) {
        long now = System.currentTimeMillis();
        if (now - wheelAt > 250) switchMode(!petMode);           // a trackpad sends many small scrolls: one switch each time
        wheelAt = now;
    }

    @Override
    protected void onEmptyClick(int mouseX, int mouseY, int button) {
        int tab = tabAt(mouseX, mouseY, width / 2f, barY);
        if (button == 0 && tab >= 0) { switchMode(tab == 1); return; }
        if (button == 0) choose(hovered);
        else if (button == 1) choose(-1);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) { choose(-1); return; }
        if (key == Keyboard.KEY_Q) { switchMode(false); return; }
        if (key == Keyboard.KEY_E) { switchMode(true); return; }
        if (key == Keyboard.KEY_TAB) { switchMode(!petMode); return; }
        if (key >= Keyboard.KEY_1 && key < Keyboard.KEY_1 + count()) choose(key - Keyboard.KEY_1);
    }

    @Override protected void drawBackdrop() {}
    @Override protected void back() { choose(-1); }

    @Override
    protected void render(float partialTicks) {
        int mouseX = mx, mouseY = my;
        long now = System.currentTimeMillis();
        float in = Math.min(1f, (now - opened) / 220f);
        float ease = 1 - (1 - in) * (1 - in) * (1 - in);

        // see-through: the game or the lobby stays visible behind the wheel
        if (mc.level == null) Scenery.draw(0, 0, width, height, 0.55f);
        int top = lobby != null ? 0x38 : 0x55, bottom = lobby != null ? 0x58 : 0x99;
        RenderUtil.gradient(0, 0, width, height, Theme.alpha(0x000000, (int) (top * ease)), Theme.alpha(0x000000, (int) (bottom * ease)));
        // the same speed at any frame rate
        float dt = Math.min(0.1f, (System.nanoTime() - lastFrame) / 1e9f);
        lastFrame = System.nanoTime();
        float step = 1 - (float) Math.exp(-dt * 24);

        float cx = width / 2f, cy = height / 2f + 6;
        float R = Math.min(width, height) * 0.36f * (0.9f + 0.1f * ease), r = R * 0.5f;

        // which slice the mouse points at (none near the centre)
        float dx = mouseX - cx, dy = mouseY - cy;
        int h = -1;
        int n = count();
        if (dx * dx + dy * dy > (r * 0.45f) * (r * 0.45f) && dx * dx + dy * dy < (R + 20) * (R + 20)) {
            double a = Math.toDegrees(Math.atan2(dy, dx)) + 90 + 360.0 / n / 2;
            h = (int) (((a % 360) + 360) % 360 / (360.0 / n));
        }
        if (testHover >= 0) h = testHover;
        if (h != hovered) { hovered = h; hoverSince = now; }

        float slice = 360f / n, gap = 2.2f;
        float swap = Math.min(1f, (now - modeSince) / 180f);
        for (int i = 0; i < n; i++) {
            boolean ok = usable(i);
            pop[i] += ((i == hovered && ok ? 1f : 0f) - pop[i]) * step;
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
            float ts = 9.5f, fa = ease * swap * (ok ? 1 : 0.45f);
            String title = petMode ? petEmotes.get(i).name : EMOTES[i].title;
            String line = petMode ? (pet() == null ? "Equip a pet" : !ok ? "In the Sunmarket" : petLine(petEmotes.get(i).style)) : EMOTES[i].line;
            Text.centered(title, lx, ly - Text.height(ts) / 2f - 3, ts, Text.DISPLAY, Theme.alpha(ink, (int) (0xFF * fa)));
            Text.centered(line, lx, ly + 5, 6.5f, Text.MEDIUM, Theme.alpha(p > 0.5f ? 0x3A2410 : 0xD8D8E0, (int) (0xFF * fa)));
            Text.centered(ok ? String.valueOf(i + 1) : "LOCKED", lx, ly - Text.height(ts) / 2f - 13, 6f, Text.SEMIBOLD, Theme.alpha(p > 0.5f ? 0x3A2410 : 0x9A9AB0, (int) (0xFF * fa)));
        }

        // the middle: your skin, previewing the emote you point at
        RenderUtil.circle(cx, cy, r - 3, Theme.alpha(0x000000, (int) (0x55 * ease)));
        RenderUtil.ringSegment(cx, cy, r - 4, r - 3, 0, 360, Theme.alpha(0xFFFFFF, (int) (0x40 * ease)), Theme.alpha(0xFFFFFF, (int) (0x40 * ease)));
        Emote preview = !petMode && hovered >= 0 ? EMOTES[hovered] : null;
        float t = (now - hoverSince) / 1000f;
        float modelH = r * 1.25f;
        float lookYaw = Math.max(-35, Math.min(35, (mouseX - cx) / 4f)), lookPitch = Math.max(-20, Math.min(20, (mouseY - cy) / 6f));
        // a soft shadow on the "ground" inside the circle
        for (int i = 0; i < 4; i++) RenderUtil.roundedRect(cx - modelH * 0.22f + i * 2, cy + modelH * 0.5f - 1 + i * 0.4f, modelH * 0.44f - i * 4, 3.5f - i * 0.6f, 2, 0x22000000);
        String name = mc.getUser().getName();
        com.sunclient.cosmetic.Cosmetic pet = pet();
        if (petMode && pet != null) {
            int style = hovered >= 0 && usable(hovered) ? petEmotes.get(hovered).style : -1;
            model(cx, cy, modelH * ease, -25 + lookYaw * 0.5f, null, 0, style, true);
            name = pet.name;
        } else if (petMode) {
            Text.centered("No pet yet", cx, cy - 10, 11, Text.DISPLAY, Theme.alpha(0xFFFFFF, (int) (0xFF * ease)));
            for (String l : Text.wrap("Pick one in the Solarium under Pets", r * 1.5f, 6.5f, Text.MEDIUM)) {
                Text.centered(l, cx, cy + 6, 6.5f, Text.MEDIUM, Theme.alpha(0xD8D8E0, (int) (0xFF * ease)));
                cy += 8.5f;
            }
            cy = height / 2f + 6;
        } else {
            model(cx, cy, modelH * ease, preview == null ? lookYaw * 0.6f : -12, preview, t, -1, false);
        }
        float nw = Text.width(name, 6.5f, Text.SEMIBOLD) + 12;
        RenderUtil.roundedRect(cx - nw / 2f, cy + modelH * 0.5f + 5, nw, 11, 5.5f, Theme.alpha(0x000000, 0x88));
        Text.centered(name, cx, cy + modelH * 0.5f + 5 + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, 0xFFFFFFFF);

        // header + hint
        // the bar: EMOTES | PET EMOTES
        barY = cy - R - 42;
        float bw = 74, bh = 15;
        RenderUtil.roundedRect(cx - bw - 3, barY - 3, bw * 2 + 6, bh + 6, (bh + 6) / 2f, Theme.alpha(0x000000, (int) (0x70 * ease)));
        int overTab = tabAt(mouseX, mouseY, cx, barY);
        String[] tabs = {"EMOTES", com.sunclient.cosmetic.Catalog.SOON ? "PETS SOON" : "PET EMOTES"};
        for (int i = 0; i < 2; i++) {
            boolean on = (i == 1) == petMode;
            tabFade[i] += ((on ? 1f : 0f) - tabFade[i]) * step;
            float x = cx - bw + i * bw, f = tabFade[i];
            if (f > 0.01f) RenderUtil.roundedRect(x + (1 - f) * bw * 0.2f, barY, bw - (1 - f) * bw * 0.4f, bh, bh / 2f,
                    RenderUtil.lerpColor(Theme.alpha(Theme.SUN_A, 0), Theme.alpha(Theme.SUN_A, (int) (0xF0 * ease)), f));
            int ink = on ? 0xFF1A1208 : overTab == i ? 0xFFFFFFFF : 0xFFC8C8D4;
            Text.centered(tabs[i], x + bw / 2f, barY + (bh - Text.height(6.8f)) / 2f, 6.8f, Text.BOLD, Theme.alpha(ink, (int) (0xFF * ease)));
        }
        Text.centered("Q", cx - bw - 12, barY + (bh - Text.height(6)) / 2f, 6, Text.BOLD, Theme.alpha(0xFFFFFF, (int) (0x90 * ease)));
        Text.centered("E", cx + bw + 12, barY + (bh - Text.height(6)) / 2f, 6, Text.BOLD, Theme.alpha(0xFFFFFF, (int) (0x90 * ease)));
        String title = petMode ? (hovered >= 0 && hovered < petEmotes.size() ? petEmotes.get(hovered).name : "Pick a pet emote")
                : preview != null ? preview.title : "Pick an emote";
        Text.centered(title, cx, cy - R - 21, 13, Text.DISPLAY, Theme.alpha(0xFFFFFF, (int) (0xFF * ease)));
        String hint = !held ? "Click an emote or press 1-5  ·  Q / E switch  ·  Esc closes" : "Let go of B to play  ·  1-5 or click  ·  Q / E switch  ·  middle cancels";
        Text.centered(hint, cx, cy + R + 14, 6.5f, Text.MEDIUM, Theme.alpha(0xE0E0EA, (int) (0xCC * ease)));
    }

    private static String petLine(int style) {
        switch (style) {
            case 0: return "Sits for you";
            case 1: return "Round and round";
            case 2: return "Big jump";
            case 3: return "Quick snooze";
            case 4: return "Hearts!";
            default: return "";
        }
    }

    private static Model.Simple wide, slim;

    /** Your skin with everything you wear, doing this emote; or only your pet. */
    private void model(float cx, float cy, float h, float yaw, Emote emote, float t, int petStyle, boolean petOnly) {
        PlayerSkin skin = com.sunclient.util.Skins.mine();
        if (skin == null || h < 4) return;
        if (wide == null) {
            wide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
            slim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
        }
        boolean thin = skin.model() == PlayerModelType.SLIM;
        Model.Simple model = thin ? slim : wide;
        Identifier cape = com.sunclient.util.Cosmetics.capeTexture(com.sunclient.config.ClientSettings.get().cape);
        Preview.pose(model, emote == null ? null : emote.name().toLowerCase(java.util.Locale.ROOT), emote == null ? (System.currentTimeMillis() - opened) / 1000f : t, cape);
        Preview.outfit(Catalog.mine(), thin);
        if (petOnly) Preview.petAlone(petStyle); else Preview.noPet();
        for (ModelPart p : model.root().getAllParts()) p.visible = !petOnly;
        // a wide box, so raised arms and wings aren't cut off; the model keeps its height
        float w = h * 1.5f, top = cy - h * 0.72f, all = h * 1.3f;
        RenderUtil.G.pose().pushMatrix();
        RenderUtil.G.pose().identity();
        int x0 = (int) realX(cx - w / 2), y0 = (int) realY(top), x1 = (int) realX(cx + w / 2), y1 = (int) realY(top + all);
        RenderUtil.G.skin(model, skin.body().texturePath(), 0.97f * (y1 - y0) / 1.3f / 2.125f, -5, yaw, -1.0625f, x0, y0, x1, y1);
        RenderUtil.G.pose().popMatrix();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
