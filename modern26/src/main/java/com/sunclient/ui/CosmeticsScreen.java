package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.util.Cosmetics;
import com.sunclient.util.Skins;
import com.vortexclient.net.SunNet;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Cosmetics, a tab of the Right Shift menu: your cape, the ☀ next to your name tag and its colour, where the Sun Client
 * button sits in your inventory, and whether you see other players' Sun Client icons and capes. Your look is published
 * through SunNet, so other signed-in Sun Client players see it.
 */
public class CosmeticsScreen extends VortexSettingsScreen {
    private final ClientSettings s = ClientSettings.get();
    private static Model.Simple wide, slim;
    private float spin;
    private long last = System.nanoTime();

    public CosmeticsScreen(Screen parent) { super(parent, true); }

    @Override protected String menuTab() { return "Cosmetics"; }

    @Override
    protected void render(float pt) {
        float top = menuBar();
        float leftW = 150, lx = 10;
        preview(lx, top, leftW, height - top - 10);

        float x = lx + leftW + 12, colW = width - x - 10;
        float viewTop = top, viewH = height - viewTop - 10;
        clip(x - 2, viewTop, colW + 4, viewH);
        float y = viewTop - scroll;

        y = section("Cape", "Shows on your back in game, to you and to other Sun Client players.", x, y);
        y = capes(x, y, colW) + 10;

        y = section("Name tag", null, x, y);
        y = row(x, y, colW, "Sun Client icon", "A sun icon in front of your name, seen by Sun Client players.", toggleControl("icon", s.nametagIcon, () -> {
            s.nametagIcon = !s.nametagIcon; s.persist(); }));
        y = row(x, y, colW, "Icon colour", "The colour of your sun icon.", new Control() {
            public void draw(float rx, float ry, float rw) { colours(rx, ry); }
            public float width() { return Cosmetics.ICON_COLORS.length * 19 - 3; }
        });

        y = section("Inventory", null, x, y);
        y = row(x, y, colW, "Sun Client button", "The sun by your inventory opens this menu.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("inv", Cosmetics.INV_SPOTS, s.invIcon, rx, ry, v -> { s.invIcon = v; s.persist(); }); }
            public float width() { return chipsWidth(Cosmetics.INV_SPOTS); }
        });

        y = section("Other players", null, x, y);
        y = row(x, y, colW, "Their icons", "The sun icon by other Sun Client players' names.", toggleControl("others", s.othersIcons, () -> {
            s.othersIcons = !s.othersIcons; s.persist(); }));
        y = row(x, y, colW, "Their capes", "Sun Client capes on other players.", toggleControl("ocapes", s.othersCapes, () -> {
            s.othersCapes = !s.othersCapes; s.persist(); }));
        unclip();
        scrollMax = Math.max(0, y + scroll - (viewTop + viewH) + 6);
    }

    // ------------------------------------------------------------------ preview: you, your name tag, SunNet status

    private void preview(float x, float y, float w, float h) {
        RenderUtil.roundedRect(x, y, w, h, 9, Theme.alpha(Theme.SURFACE_LO, Theme.LIGHT ? 0x70 : 0x60));
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        boolean over = hover(x, y, w, h - 40);
        spin += dt * (over ? 0 : 18);
        float look = over ? Math.max(-40, Math.min(40, (mx - (x + w / 2f)) * 0.6f)) : (float) Math.sin(spin / 30f) * 25;

        // name tag
        String name = mc.getUser().getName();
        float tagY = y + 12;
        float nw = Text.width(name, 8, Text.SEMIBOLD), iw = s.nametagIcon ? 12 : 0, tw = nw + iw + 12;
        RenderUtil.roundedRect(x + (w - tw) / 2f, tagY, tw, 14, 3, 0x66000000);
        if (s.nametagIcon) RenderUtil.icon("solar", x + (w - tw) / 2f + 5, tagY + 2.5f, 9, Cosmetics.iconColor(s.iconColor));
        Text.draw(name, x + (w - tw) / 2f + 6 + iw, tagY + (14 - Text.height(8)) / 2f, 8, Text.SEMIBOLD, 0xFFFFFFFF);

        // you
        if (wide == null) {
            wide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
            slim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
        }
        PlayerSkin skin = Skins.mine();
        float ph = h - 86, pw = ph / 2f, px = x + (w - pw) / 2f, py = tagY + 20;
        RenderUtil.roundedRect(x + w / 2f - pw * 0.55f, py + ph - 3, pw * 1.1f, 5, 2.5f, 0x30000000);
        if (skin != null) {
            Model.Simple model = skin.model() == PlayerModelType.SLIM ? slim : wide;
            RenderUtil.G.pose().pushMatrix();
            RenderUtil.G.pose().identity();
            int x0 = (int) realX(px), y0 = (int) realY(py), x1 = (int) realX(px + pw), y1 = (int) realY(py + ph);
            RenderUtil.G.skin(model, skin.body().texturePath(), 0.97f * (y1 - y0) / 2.125f, -5, look, -1.0625f, x0, y0, x1, y1);
            RenderUtil.G.pose().popMatrix();
        }
        // the cape you picked, as a swatch at the side (the GUI model has no cape layer)
        Identifier cape = Cosmetics.capeTexture(s.cape);
        if (cape != null) capeSwatch(cape, x + w - 26, py + 4, 16);

        // SunNet
        SunNet n = SunNet.current();
        boolean live = n != null && n.signedIn();
        float sy = y + h - 34;
        RenderUtil.roundedRect(x + 8, sy, w - 16, 26, 6, Theme.alpha(live ? Theme.OK : Theme.SURFACE, live ? 0x30 : 0x80));
        RenderUtil.circle(x + 16, sy + 8, 2.4f, live ? Theme.OK : Theme.INK_FAINT);
        Text.draw(live ? "Visible to Sun Client players" : "Only you see these", x + 22, sy + 4, 6.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw(Text.trim(live ? "Synced through SunNet" : "Sign in to SunNet in the launcher", w - 30, 6, Text.REGULAR),
                x + 22, sy + 14, 6, Text.REGULAR, Theme.INK_SOFT);
    }

    /** The back of a cape texture (10 x 16 at 12, 1 in the 64 x 32 layout), drawn h tall. */
    private static void capeSwatch(Identifier tex, float x, float y, float h) {
        float sc = h / 16f;
        RenderUtil.G.pose().pushMatrix();
        RenderUtil.G.pose().translate(x, y);
        RenderUtil.G.pose().scale(sc, sc);
        RenderUtil.G.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 12, 1, 10, 16, 64, 32, 0xFFFFFFFF);
        RenderUtil.G.pose().popMatrix();
    }

    // ------------------------------------------------------------------ pickers

    private float capes(float x, float y, float w) {
        int n = Cosmetics.CAPES.length;
        float gap = 6, tw = Math.min(70, (w - gap * (n - 1)) / n), th = 64;
        for (int i = 0; i < n; i++) {
            final String[] c = Cosmetics.CAPES[i];
            float tx = x + i * (tw + gap);
            boolean sel = c[0].equals(s.cape);
            boolean over = hit(tx, y, tw, th, () -> { s.cape = c[0]; s.persist(); });
            float f = fade("cape" + c[0], over);
            RenderUtil.roundedRect(tx, y, tw, th, 7, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, Theme.LIGHT ? 0xB0 : 0x90), Theme.SURFACE_HI, f));
            if (sel) RenderUtil.roundedRect(tx, y + th - 2, tw, 2, 1, Theme.ACCENT);
            Identifier tex = Cosmetics.capeTexture(c[0]);
            if (tex != null) { float sh = 30 + 2 * f; capeSwatch(tex, tx + tw / 2f - sh * 10 / 32f, y + 8 - f, sh); }
            else Icons.close(tx + tw / 2f, y + 23, Theme.INK_FAINT);
            Text.centered(c[1], tx + tw / 2f, y + th - 16, 7, Text.SEMIBOLD, sel ? Theme.ACCENT : Theme.INK);
        }
        return y + th;
    }

    private void colours(float x, float y) {
        for (int i = 0; i < Cosmetics.ICON_COLORS.length; i++) {
            final String c = Cosmetics.ICON_COLORS[i];
            float cx = x + i * 19 + 8, cy = y + 8;
            boolean sel = c.equals(s.iconColor);
            hit(cx - 8, cy - 8, 16, 16, () -> { s.iconColor = c; s.persist(); });
            if (sel) RenderUtil.circle(cx, cy, 7.5f, Theme.ACCENT);
            RenderUtil.circle(cx, cy, sel ? 6 : 6.5f, Theme.alpha(0x000000, 0x40));
            RenderUtil.circle(cx, cy, 5.5f, Cosmetics.iconColor(c));
        }
    }

    @Override
    public void removed() { s.persist(); }
}
