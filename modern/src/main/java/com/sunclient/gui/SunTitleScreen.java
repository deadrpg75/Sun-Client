package com.sunclient.gui;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import com.sunclient.config.Config;
import com.sunclient.util.Skins;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.time.LocalTime;
import java.util.Random;

/**
 * The Sun Client title screen: a Cherry Grove scene drifting behind the wordmark, petals falling, your skin
 * turning slowly on the right (drag to spin it), and the menu as soft pills.
 */
public final class SunTitleScreen extends TitleScreen {
    private final Ui ui = new Ui();
    private PlayerModel wide, slim;
    private float spinY = -25, spinX = -5, dragFrom;
    private boolean dragging;
    private final float[][] petals = new float[38][];
    private final Random rnd = new Random();
    private long last;

    public SunTitleScreen() { super(false); }

    @Override protected void init() {
        for (int i = 0; i < petals.length; i++) petals[i] = petal(true);
    }

    private float[] petal(boolean anywhere) {
        float depth = 0.5f + rnd.nextFloat() * 0.5f;
        return new float[]{rnd.nextFloat() * 1.1f - 0.05f, anywhere ? rnd.nextFloat() : -0.05f, 0.01f + rnd.nextFloat() * 0.02f,
                (0.035f + rnd.nextFloat() * 0.03f) * depth, rnd.nextFloat() * 6.28f, 1 + rnd.nextFloat() * 2.5f, (1.6f + rnd.nextFloat() * 1.8f) * depth,
                rnd.nextFloat(), depth};
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) { ui.renderFrame(g, mx, my, partial); }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean dbl) {
        int[] r = modelRect();
        if (e.button() == 0 && e.x() >= r[0] && e.x() < r[0] + r[2] && e.y() >= r[1] && e.y() < r[1] + r[3]) {
            dragging = true; dragFrom = (float) e.x(); return true;
        }
        return ui.mouseClicked(e, dbl);
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) {
        if (dragging) { spinY += (float) dx * 2.5f; spinX = Math.max(-40, Math.min(40, spinX - (float) dy * 2.5f)); return true; }
        return ui.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) {
        if (dragging) { dragging = false; return true; }
        return ui.mouseReleased(e);
    }
    @Override public boolean shouldCloseOnEsc() { return false; }

    private int[] modelRect() {
        int h = Math.max(80, Math.min(height - 96, 200)), w = h / 2;
        return new int[]{width - w - Math.max(36, width / 9), (height - h) / 2 + 16, w, h};
    }

    /** The drawing and click regions live in a SunScreen so the title screen gets the same widgets. */
    private final class Ui extends SunScreen {
        Ui() { super("Sun Client", null); }

        void renderFrame(GuiGraphics g, int mx, int my, float partial) {
            this.width = SunTitleScreen.this.width;
            this.height = SunTitleScreen.this.height;
            render(g, mx, my, partial);
        }

        @Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
            SunTitleScreen s = SunTitleScreen.this;
            int w = width, h = height;
            Scenery.draw(g, w, h, 1f);
            // readable left side: a wash in the theme's colour
            int wash = Theme.light ? 0xF6F1EC : 0x0C1630;
            Draw.hgradient(g, 0, 0, Math.max(200, w * 2 / 3), h, Draw.withAlpha(wash, Theme.light ? 215 : 200), Draw.withAlpha(wash, 0));
            Draw.gradient(g, 0, h - 70, w, 70, 0, Draw.withAlpha(wash, 150));
            s.petals(g, w, h);

            float t = out(openT());
            // compact on small windows: everything scales with the room there is
            float k = Math.max(0.7f, Math.min(1f, (h - 36) / 250f));
            int x = Math.max(20, w / 14);
            int bh = Math.round(22 * k), gap = Math.round(26 * k), bw = Math.round(150 * Math.max(0.85f, k));
            int block = 24 + Math.round(30 * k) + 14 + 12 + gap * 4 + bh;
            int y = Math.max(10, (h - 18 - block) / 2) + Math.round((1 - t) * 12);
            logo(g, x, y, 20, Theme.ACCENT);
            Text.draw(g, "SUN CLIENT", Text.UI_BOLD, x + 28, y + 2, Theme.TEXT_2);
            Text.draw(g, "1.21.11", Text.SMALL, x + 28, y + 12, Theme.MUTED);
            // greeting: as big as fits before the skin
            String hello = greeting();
            int room = s.modelRect()[0] - x - 16;
            net.minecraft.network.chat.Component gc = Text.of(hello, Text.DISPLAY_LIGHT);
            float gs = Math.min(k, room / (float) Math.max(1, Text.width(gc)));
            Text.scaled(g, gc, x, y + 26, gs, Theme.TEXT);
            int ty = y + 26 + Math.round(28 * gs) + 4;
            Text.draw(g, "The Sun always comes before the moon.", Text.UI, x, ty, Theme.MUTED);

            int by = ty + 18;
            pill(g, "sp", "Singleplayer", x, by, bw, bh, true, () -> minecraft.setScreen(new SelectWorldScreen(s)));
            pill(g, "mp", "Multiplayer", x, by + gap, bw, bh, false, () -> minecraft.setScreen(new JoinMultiplayerScreen(s)));
            pill(g, "solar", "☀  Solar Mods", x, by + gap * 2, bw, bh, false, () -> minecraft.setScreen(new ModsScreen(s)));
            int half = (bw - 4) / 2;
            pill(g, "opt", "Options", x, by + gap * 3, half, bh, false, () -> minecraft.setScreen(new OptionsScreen(s, minecraft.options)));
            pill(g, "mods", "Mods", x + half + 4, by + gap * 3, half, bh, false, s::openModMenu);
            pill(g, "quit", "Quit", x, by + gap * 4, bw, bh, false, minecraft::stop);

            s.drawModel(g, mx, my);

            // top right: Sunrise | Sunset, next scene
            String[] opts = {"Sunrise", "Sunset"};
            int sx = w - 150, sy = 12;
            Draw.round(g, sx, sy, 112, 20, 10, Theme.light ? 0x90FFFFFF : 0x50000000);
            for (int i = 0; i < 2; i++) {
                final String o = opts[i];
                boolean sel = Theme.name.equals(o);
                int ox = sx + 2 + i * 54;
                float hv = region("theme:" + o, ox, sy + 2, 54, 16, () -> { ClientSettings.get().theme = o; Theme.refresh(); Config.dirty(); });
                if (sel) Draw.round(g, ox, sy + 2, 54, 16, 8, Theme.light ? 0xFF18212E : Theme.ACCENT);
                Text.centered(g, o, Text.SMALL, ox + 27, sy + 7, sel ? (Theme.light ? 0xFFFFFFFF : 0xFF0C1630) : Draw.mix(Theme.MUTED, Theme.TEXT, hv));
            }
            float hn = region("scene", w - 32, 12, 20, 20, Scenery::next);
            Draw.round(g, w - 32, 12, 20, 20, 10, Draw.mix(Theme.light ? 0x90FFFFFF : 0x50000000, Theme.light ? 0xFFFFFFFF : 0x80000000, hn));
            Text.centered(g, "↻", Text.UI_BOLD, w - 22, 18, Theme.TEXT);

            Text.draw(g, "Minecraft 1.21.11  ·  Fabric  ·  Sun Client " + SunClient.VERSION, Text.SMALL, 8, h - 12, Theme.MUTED);
            Text.right(g, "Copyright Mojang AB. Do not distribute!", Text.SMALL, w - 8, h - 12, Draw.alpha(Theme.MUTED, 0.8f));
        }

        private void pill(GuiGraphics g, String id, String label, int x, int y, int w, int h, boolean primary, Runnable r) {
            float hv = region(id, x, y, w, h, r);
            if (primary) { button(g, id + ":b", label, x, y, w, h, true, r); return; }
            int dx = Math.round(hv * 3);
            Draw.round(g, x, y, w, h, h / 2, Draw.mix(Theme.light ? 0xA6FFFFFF : 0x38000000, Theme.light ? 0xF0FFFFFF : 0x70000000, hv));
            Draw.outline(g, x, y, w, h, h / 2, Draw.mix(Theme.BORDER_STRONG, Theme.ACCENT, hv * 0.8f));
            Text.draw(g, label, Text.UI, x + 14 + dx, y + (h - 8) / 2, Theme.TEXT);
            if (hv > 0.05f) Text.right(g, "›", Text.UI_BOLD, x + w - 12, y + (h - 8) / 2, Draw.alpha(Theme.ACCENT, hv));
        }

        @Override public void onClose() {}
    }

    private String greeting() {
        int hr = LocalTime.now().getHour();
        String part = hr < 5 ? "Good night" : hr < 12 ? "Good morning" : hr < 18 ? "Good afternoon" : "Good evening";
        return part + ", " + minecraft.getUser().getName();
    }

    private void openModMenu() {
        try {
            Class<?> c = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
            minecraft.setScreen((net.minecraft.client.gui.screens.Screen) c.getConstructor(net.minecraft.client.gui.screens.Screen.class).newInstance(this));
        } catch (Throwable e) {
            minecraft.setScreen(new ModsScreen(this));
        }
    }

    private void drawModel(GuiGraphics g, int mx, int my) {
        if (wide == null) {
            wide = new PlayerModel(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            slim = new PlayerModel(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        int[] r = modelRect();
        // soft shadow ellipse under the feet
        Draw.shadow(g, r[0] + r[2] / 4, r[1] + r[3] - 6, r[2] / 2, 4, 2, 10, 0x50000000);
        PlayerSkin skin = Skins.mine();
        PlayerModel model = skin.model() == PlayerModelType.SLIM ? slim : wide;
        float idle = dragging ? 0 : (float) Math.sin(System.currentTimeMillis() / 2600.0) * 10f;
        float scale = 0.97f * r[3] / 2.125f;
        g.submitSkinRenderState(model, skin.body().texturePath(), scale, spinX, spinY + idle, -1.0625f, r[0], r[1], r[0] + r[2], r[1] + r[3]);
        String name = minecraft.getUser().getName();
        int nw = Text.width(name, Text.UI_BOLD) + 16;
        int nx = r[0] + r[2] / 2 - nw / 2, ny = r[1] - 18;
        Draw.round(g, nx, ny, nw, 14, 7, Theme.light ? 0xC0FFFFFF : 0x80000000);
        Text.centered(g, name, Text.UI_BOLD, r[0] + r[2] / 2, ny + 4, Theme.TEXT);
    }

    private void petals(GuiGraphics g, int w, int h) {
        long now = System.currentTimeMillis();
        float dt = last == 0 ? 0 : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        for (int i = 0; i < petals.length; i++) {
            float[] p = petals[i];
            p[4] += dt * p[5];
            p[0] += (p[2] + (float) Math.sin(p[4]) * 0.02f) * dt;
            p[1] += p[3] * dt * (0.85f + 0.3f * (float) Math.cos(p[4] * 2));
            if (p[1] > 1.05f || p[0] > 1.1f) { petals[i] = petal(false); continue; }
            float flip = (float) Math.abs(Math.cos(p[4] * 0.7));
            float s = p[6];
            int shade = Theme.light ? Draw.mix(0xFFFFB7CF, 0xFFFFD7E6, p[7]) : Draw.mix(0xFFE58CB0, 0xFFFFB38A, p[7]);
            int a = Math.round(220 * p[8]);
            g.pose().pushMatrix();
            g.pose().translate(p[0] * w, p[1] * h);
            g.pose().rotate(p[4] * 0.6f + i);
            float cw = s * (0.35f + 0.65f * flip);
            g.fill(Math.round(-cw), Math.round(-s * 0.55f), Math.round(cw), Math.round(s * 0.55f), Draw.withAlpha(shade, a));
            g.pose().popMatrix();
        }
    }
}
