package com.vortexclient.gui;

import com.vortexclient.config.ClientSettings;
import com.vortexclient.gui.lobby.Capes;
import com.vortexclient.gui.lobby.Looks;
import com.vortexclient.net.SunNet;
import com.vortexclient.util.Cosmetics;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;

/**
 * Cosmetics, a tab of the Right Shift menu: your cape, the sun icon next to your name tag and its colour, where the Sun
 * Client button sits in your inventory, and whether you see other players' Sun Client icons and capes. Your look is
 * published through SunNet, so other signed-in Sun Client players see it.
 */
public class CosmeticsScreen extends VortexSettingsScreen {
    private final ClientSettings s = ClientSettings.get();
    private float spin;
    private long last = System.nanoTime();

    public CosmeticsScreen(GuiScreen parent) { super(parent, true); }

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
        y = row(x, y, colW, "Sun Client icon", "A sun icon in front of your name, seen by Sun Client players.", toggleControl("icon", s.nametagIcon, new Runnable() {
            public void run() { s.nametagIcon = !s.nametagIcon; s.save(); } }));
        y = row(x, y, colW, "Icon colour", "The colour of your sun icon.", new Control() {
            public void draw(float rx, float ry, float rw) { colours(rx, ry); }
            public float width() { return Cosmetics.ICON_COLORS.length * 19 - 3; }
        });

        y = section("Inventory", null, x, y);
        y = row(x, y, colW, "Sun Client button", "The sun by your inventory opens this menu.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("inv", Cosmetics.INV_SPOTS, s.invIcon, rx, ry, new Pick() {
                public void pick(String v) { s.invIcon = v; s.save(); } }); }
            public float width() { return chipsWidth(Cosmetics.INV_SPOTS); }
        });

        y = section("Other players", null, x, y);
        y = row(x, y, colW, "Their icons", "The sun icon by other Sun Client players' names.", toggleControl("others", s.othersIcons, new Runnable() {
            public void run() { s.othersIcons = !s.othersIcons; s.save(); } }));
        y = row(x, y, colW, "Their capes", "Sun Client capes on other players.", toggleControl("ocapes", s.othersCapes, new Runnable() {
            public void run() { s.othersCapes = !s.othersCapes; s.save(); } }));
        unclip();
        scrollMax = Math.max(0, y + scroll - (viewTop + viewH) + 6);
    }

    private void preview(float x, float y, float w, float h) {
        RenderUtil.roundedRect(x, y, w, h, 9, Theme.alpha(Theme.SURFACE_LO, Theme.LIGHT ? 0x70 : 0x60));
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        boolean over = hover(x, y, w, h - 40);
        if (!over) spin += dt * 40;
        float yaw = over ? Math.max(-60, Math.min(60, (mx - (x + w / 2f)) * 0.8f)) : spin % 360f;

        String name = mc.getSession().getUsername();
        float tagY = y + 12;
        float nw = Text.width(name, 8, Text.SEMIBOLD), iw = s.nametagIcon ? 12 : 0, tw = nw + iw + 12;
        RenderUtil.roundedRect(x + (w - tw) / 2f, tagY, tw, 14, 3, 0x66000000);
        if (s.nametagIcon) RenderUtil.icon("solar", x + (w - tw) / 2f + 5, tagY + 2.5f, 9, Cosmetics.iconColor(s.iconColor));
        Text.draw(name, x + (w - tw) / 2f + 6 + iw, tagY + (14 - Text.height(8)) / 2f, 8, Text.SEMIBOLD, 0xFFFFFFFF);

        float ph = h - 86, py = tagY + 20;
        RenderUtil.roundedRect(x + w / 2f - ph * 0.28f, py + ph - 3, ph * 0.56f, 5, 2.5f, 0x30000000);
        PlayerPreview.drawLook(x + w / 2f, py + ph, ph * 0.94f, yaw, Looks.Pose.STAND, s.cape, null, 0, null);
        ClientEventsReset.gui();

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
    static void capeSwatch(ResourceLocation tex, float x, float y, float h) {
        float w = h * 10 / 16f;
        mc().getTextureManager().bindTexture(tex);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color(1, 1, 1, 1);
        float u0 = 12 / 64f, u1 = 22 / 64f, v0 = 1 / 32f, v1 = 17 / 32f;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(7, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0).tex(u0, v1).endVertex();
        wr.pos(x + w, y + h, 0).tex(u1, v1).endVertex();
        wr.pos(x + w, y, 0).tex(u1, v0).endVertex();
        wr.pos(x, y, 0).tex(u0, v0).endVertex();
        t.draw();
    }

    private static net.minecraft.client.Minecraft mc() { return net.minecraft.client.Minecraft.getMinecraft(); }

    private float capes(float x, float y, float w) {
        java.util.List<String[]> list = new java.util.ArrayList<String[]>();
        for (String[] c : Looks.CAPES) if (!c[0].equals("wings")) list.add(c);
        int n = list.size();
        float gap = 6, tw = Math.min(70, (w - gap * (n - 1)) / n), th = 64;
        for (int i = 0; i < n; i++) {
            final String[] c = list.get(i);
            float tx = x + i * (tw + gap);
            boolean sel = c[0].equals(s.cape);
            boolean over = hit(tx, y, tw, th, new Runnable() { public void run() { s.cape = c[0]; s.save(); } });
            float f = fade("cape" + c[0], over);
            RenderUtil.roundedRect(tx, y, tw, th, 7, RenderUtil.lerpColor(Theme.alpha(Theme.SURFACE, Theme.LIGHT ? 0xB0 : 0x90), Theme.SURFACE_HI, f));
            if (sel) RenderUtil.roundedRect(tx, y + th - 2, tw, 2, 1, Theme.ACCENT);
            ResourceLocation tex = Capes.texture(c[0]);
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
            hit(cx - 8, cy - 8, 16, 16, new Runnable() { public void run() { s.iconColor = c; s.save(); } });
            if (sel) RenderUtil.circle(cx, cy, 7.5f, Theme.ACCENT);
            RenderUtil.circle(cx, cy, sel ? 6 : 6.5f, Theme.alpha(0x000000, 0x40));
            RenderUtil.circle(cx, cy, 5.5f, Cosmetics.iconColor(c));
        }
    }

    /** Puts the 2D GUI state back after the 3D preview (lighting, depth). */
    private static final class ClientEventsReset {
        static void gui() {
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
            GlStateManager.disableDepth();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.color(1, 1, 1, 1);
        }
    }
}
