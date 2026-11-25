package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import com.vortexclient.gui.font.TTF;
import com.vortexclient.util.SkinManager;
import com.vortexclient.util.UiSound;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Title screen from the owner's reference: tracked VORTEX wordmark on a misty backdrop, the framed
 * landscape with the player's skin beside it, a tab bar (LONER, ARENA, SETTINGS, MODS) and a profile card.
 * Nothing animates except hover feedback (and the optional turning model).
 */
public class VortexMainMenu extends GuiScreen {
    private static final ResourceLocation LAKESIDE = new ResourceLocation("vortex", "textures/gui/menu_hero.png");
    /** Cherry grove renders (tools/panorama), 2560 x 1440: morning, noon, sunset, misty dawn. */
    private static final ResourceLocation[] CHERRY = new ResourceLocation[4];
    private static final String[] CHERRY_NAMES = {"Blossom morning", "Clear noon", "Sakura sunset", "Misty dawn"};
    static {
        for (int i = 0; i < CHERRY.length; i++) CHERRY[i] = new ResourceLocation("vortex", "textures/gui/cherry_" + (i + 1) + ".jpg");
    }
    private static final java.util.Set<ResourceLocation> MIPMAPPED = new java.util.HashSet<ResourceLocation>();
    private static final ResourceLocation PANORAMA = new ResourceLocation("textures/gui/title/background/panorama_0.png");
    private static ResourceLocation customPhoto;
    private static float customW, customH;
    private static boolean photoChecked;

    private static final String[] TABS = {"LONER", "ARENA", "SETTINGS", "MODS"};
    private static final String[] TAB_HINTS = {"Singleplayer worlds", "Servers and multiplayer", "Minecraft and Solar Settings", "Forge mods and Solar Mods"};

    private final List<Object[]> hits = new ArrayList<Object[]>();
    private final float[] tabFade = new float[TABS.length];
    private float quitFade;
    private ModelPlayer wide, slim;
    private final long opened = System.currentTimeMillis();

    /** Called when the photo setting changes. */
    public static void reloadPhoto() {
        photoChecked = false;
        customPhoto = null;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        Theme.applySaved();
    }

    // ------------------------------------------------------------------ actions

    private void open(int tab) {
        switch (tab) {
            case 0: mc.displayGuiScreen(new GuiSelectWorld(this)); break;
            case 1: mc.displayGuiScreen(new GuiMultiplayer(this)); break;
            case 2: mc.displayGuiScreen(HubScreen.settings(this)); break;
            case 3: mc.displayGuiScreen(HubScreen.mods(this)); break;
            default: break;
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;
        mouseX = (int) (mouseX / zoom);
        mouseY = (int) (mouseY / zoom);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] h = hits.get(i);
            float[] r = (float[]) h[0];
            if (RenderUtil.inside(mouseX, mouseY, r[0], r[1], r[2], r[3])) {
                UiSound.click();
                ((Runnable) h[1]).run();
                return;
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        // The title screen ignores Esc.
    }

    private boolean hit(int mx, int my, float x, float y, float w, float h, Runnable action) {
        hits.add(new Object[]{new float[]{x, y, w, h}, action});
        return RenderUtil.inside(mx, my, x, y, w, h);
    }

    // ------------------------------------------------------------------ layout

    /**
     * The layout is designed for a screen of about 760 x 430 GUI units. On bigger ones (fullscreen on a
     * Retina display, or a small GUI scale) the whole composition is scaled up uniformly instead of being
     * stretched, which used to squeeze the photo and blow up the skin.
     */
    private float zoom = 1f;

    private static float fitZoom(int w, int h) {
        float k = Math.min(w / 760f, h / 430f);
        return k <= 1f ? 1f : Math.round(k * 4f) / 4f;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        int realW = width, realH = height;
        // a world may leave fog, lighting or a tint enabled when it closes; start from clean GL state
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.color(1f, 1f, 1f, 1f);
        Theme.horizon(width, height, true);
        zoom = fitZoom(width, height);
        GlStateManager.pushMatrix();
        GlStateManager.scale(zoom, zoom, 1f);
        TTF.screenZoom = zoom;
        width = (int) (realW / zoom);
        height = (int) (realH / zoom);
        try {
            layout((int) (mouseX / zoom), (int) (mouseY / zoom));
        } finally {
            width = realW;
            height = realH;
            TTF.screenZoom = 1f;
            GlStateManager.popMatrix();
        }
    }

    private void layout(int mouseX, int mouseY) {
        hits.clear();

        float m = Math.max(12, Math.min(32, width * 0.045f));
        float titleY = m * 0.8f;
        float titleSize = width >= 360 ? 26 : 18;
        float heroY = titleY + Text.height(titleSize) + 6;
        float profileH = 28, tabsH = 26, gap = 7;
        float profileY = height - m * 0.8f - profileH;
        float tabsY = profileY - gap - tabsH;
        float heroH = Math.max(40, tabsY - gap - heroY);
        boolean skin = ClientSettings.get().showSkin && heroH > 70;
        float skinW = skin ? Math.round(heroH * 0.52f) : 0;
        float contentW = Math.min(Math.min(width - m * 2, 600), Math.max(330, heroH * 2.5f + (skin ? skinW + gap : 0)));
        float x = (width - contentW) / 2f;

        drawTitle(x, titleY, titleSize, contentW);
        float heroW = contentW - (skin ? skinW + gap : 0);
        drawHero(mouseX, mouseY, x, heroY, heroW, heroH);
        if (skin) drawSkinCard(x + heroW + gap, heroY, skinW, heroH);
        if ("Cherry Grove".equals(ClientSettings.get().titlePhoto)) drawViewSwitch(mouseX, mouseY, x, heroY, heroW, heroH);
        drawTabs(mouseX, mouseY, x, tabsY, contentW, tabsH);
        drawProfile(mouseX, mouseY, x, profileY, contentW, profileH);
    }

    private void drawTitle(float x, float y, float size, float contentW) {
        // Horizon wordmark: the sun mark, then SUN CLIENT in wide-tracked Sora Light, the tagline at the right
        float mark = size * 0.95f, my = y + (Text.height(size) - mark) / 2f;
        drawMark(x, my, mark);
        float cx = x + mark + size * 0.45f;
        String word = "SUN CLIENT";
        String face = ClientSettings.get().sharpText ? Text.DISPLAY_LIGHT : Text.BOLD;
        for (int i = 0; i < word.length(); i++) {
            String ch = String.valueOf(word.charAt(i));
            Text.draw(ch, cx, y, size, face, Theme.INK_STRONG);
            cx += Text.width(ch, size, face) + size * 0.22f;
        }
        String tag = "The Sun always comes before the moon.";
        float tw = Text.width(tag, 7, Text.MEDIUM);
        float tx = x + contentW - tw;
        if (tx > cx + 8) Text.draw(tag, tx, y + Text.height(size) - Text.height(7) - size * 0.18f, 7, Text.MEDIUM, Theme.ACCENT);
        else Text.draw("1.8.9", cx + 4, y + Text.height(size) - Text.height(7) - size * 0.18f, 7, Text.SEMIBOLD, Theme.INK_SOFT);
    }

    /** The Sun Client mark: the sun half risen over the horizon, with its reflection. */
    private static void drawMark(float x, float y, float s) {
        float cx = x + s / 2f, hy = y + s * 0.6f, r = s * 0.3f;
        RenderUtil.halfDisc(cx, hy, r, Theme.SUN_B);
        RenderUtil.halfDisc(cx, hy - r * 0.06f, r * 0.88f, RenderUtil.lerpColor(Theme.SUN_B, Theme.SUN_A, 0.6f));
        RenderUtil.roundedRect(x + s * 0.06f, hy + s * 0.02f, s * 0.88f, s * 0.08f, s * 0.04f, Theme.INK_STRONG);
        RenderUtil.roundedRect(x + s * 0.25f, hy + s * 0.17f, s * 0.5f, s * 0.06f, s * 0.03f, Theme.alpha(Theme.INK_STRONG, 0x99));
        RenderUtil.roundedRect(x + s * 0.37f, hy + s * 0.29f, s * 0.26f, s * 0.055f, s * 0.03f, Theme.alpha(Theme.INK_STRONG, 0x55));
    }

    /** The chosen photo in a frame, cropped to fill. */
    private void drawHero(int mx, int my, float x, float y, float w, float h) {
        float frame = 2.5f, r = 8;
        Theme.card(x, y, w, h, r, Theme.SURFACE_HI);
        float ix = x + frame, iy = y + frame, iw = w - frame * 2, ih = h - frame * 2;

        ResourceLocation tex = LAKESIDE;
        float pw = 778, ph = 464;
        String photo = ClientSettings.get().titlePhoto;
        if ("Cherry Grove".equals(photo)) {
            tex = CHERRY[Math.abs(ClientSettings.get().cherryView) % CHERRY.length];
            pw = 2560; ph = 1440;
        } else if ("Custom file".equals(photo)) {
            loadCustomPhoto();
            if (customPhoto != null) { tex = customPhoto; pw = customW; ph = customH; }
        } else if ("Game panorama".equals(photo)) {
            tex = PANORAMA; pw = 256; ph = 256;
        }
        float u = 0, v = 0, uw = pw, vh = ph;
        if (iw / ih > pw / ph) { vh = pw * ih / iw; v = (ph - vh) * 0.55f; }
        else { uw = ph * iw / ih; u = (pw - uw) / 2f; }

        mc.getTextureManager().bindTexture(tex);
        boolean smooth = tex != PANORAMA;
        boolean mips = smooth && mipmaps(tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, mips ? GL11.GL_LINEAR_MIPMAP_LINEAR : smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        texturedRect(ix, iy, iw, ih, u / pw, v / ph, (u + uw) / pw, (v + vh) / ph);
        RenderUtil.cornerMasks(ix, iy, iw, ih, r - 2, Theme.SURFACE_HI);
    }

    /** Builds mipmaps once for a big photo (bound), so it stays smooth when drawn smaller than its size. */
    private static boolean mipmaps(ResourceLocation tex) {
        if (MIPMAPPED.contains(tex)) return true;
        try {
            if (!org.lwjgl.opengl.GLContext.getCapabilities().GL_EXT_framebuffer_object) return false;
            org.lwjgl.opengl.EXTFramebufferObject.glGenerateMipmapEXT(GL11.GL_TEXTURE_2D);
            MIPMAPPED.add(tex);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Round "next view" button and dots on the photo's corner. */
    private void drawViewSwitch(int mx, int my, float x, float y, float w, float h) {
        final ClientSettings s = ClientSettings.get();
        int view = Math.abs(s.cherryView) % CHERRY.length;
        float bs = 18, bx = x + w - bs - 9, by = y + h - bs - 9;
        boolean over = hit(mx, my, bx, by, bs, bs, new Runnable() {
            public void run() { s.cherryView = (s.cherryView + 1) % CHERRY.length; s.save(); } });
        switchFade += ((over ? 1f : 0f) - switchFade) * 0.3f;
        RenderUtil.circle(bx + bs / 2f, by + bs / 2f + 0.6f, bs / 2f, 0x30000000);
        RenderUtil.circle(bx + bs / 2f, by + bs / 2f, bs / 2f, RenderUtil.lerpColor(0xE6FFFFFF, Theme.ACCENT, switchFade));
        int ic = RenderUtil.lerpColor(Theme.INK_STRONG, 0xFFFFFFFF, switchFade);
        RenderUtil.arc(bx + bs / 2f, by + bs / 2f, 4.2f, 1.3f, 40, 280, ic);
        Icons.chevronRight(bx + bs / 2f + 3.4f, by + bs / 2f - 3.2f, ic);

        // which view, as dots, with its name on hover
        float dotsW = CHERRY.length * 7 - 3, dx = bx - 10 - dotsW, dy = by + bs / 2f;
        RenderUtil.roundedRect(dx - 6, dy - 5, dotsW + 12, 10, 5, 0x66000000);
        for (int i = 0; i < CHERRY.length; i++) RenderUtil.circle(dx + i * 7 + 2, dy, i == view ? 2.2f : 1.6f, i == view ? 0xFFFFFFFF : 0x99FFFFFF);
        if (over) {
            String name = CHERRY_NAMES[(view + 1) % CHERRY.length];
            String label = "Next: " + name;
            float lw = Text.width(label, 6.5f, Text.MEDIUM) + 12;
            RenderUtil.roundedRect(bx + bs - lw, by - 14, lw, 11, 5.5f, Theme.INK_STRONG);
            Text.draw(label, bx + bs - lw + 6, by - 14 + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.SURFACE_HI);
        }
    }

    private float switchFade;

    private static void loadCustomPhoto() {
        if (photoChecked) return;
        photoChecked = true;
        File f = new File(ClientSettings.dir(), "title.png");
        if (!f.isFile()) f = new File(ClientSettings.dir(), "title.jpg");
        if (!f.isFile()) return;
        try {
            BufferedImage img = ImageIO.read(f);
            if (img == null) return;
            customW = img.getWidth();
            customH = img.getHeight();
            customPhoto = net.minecraft.client.Minecraft.getMinecraft().getTextureManager()
                    .getDynamicTextureLocation("vortex_title", new DynamicTexture(img));
        } catch (Exception e) {
            VortexClient.LOG.warn("Could not read {}", f, e);
        }
    }

    /** A card with the player's skin as a lit 3D model. */
    private void drawSkinCard(float x, float y, float w, float h) {
        Theme.card(x, y, w, h, 8, Theme.SURFACE);
        RenderUtil.gradient(x + 3, y + h * 0.55f, w - 6, h * 0.45f - 3, Theme.alpha(Theme.SURFACE, 0), Theme.SURFACE_LO);
        float feet = y + h - 22;
        // soft floor shadow
        for (int i = 0; i < 4; i++) RenderUtil.roundedRect(x + w / 2f - 16 + i * 2, feet - 1 + i * 0.5f, 32 - i * 4, 4 - i, 2, Theme.LIGHT ? 0x14000000 : 0x26000000);

        float yaw = ClientSettings.get().spinSkin ? ((System.currentTimeMillis() - opened) / 40f) % 360 : -22;
        float modelH = Math.min(h - 40, w * 1.75f);
        drawPlayer(x + w / 2f, feet, modelH, yaw);

        String name = mc.getSession().getUsername();
        Text.centered(Text.trim(name, w - 10, 7.5f, Text.SEMIBOLD), x + w / 2f, y + h - 15, 7.5f, Text.SEMIBOLD, Theme.INK);
    }

    /** Renders the skin with Minecraft's player model, feet at (cx, feetY), {@code height} GUI units tall. */
    private void drawPlayer(float cx, float feetY, float height, float yaw) {
        if (wide == null) { wide = model(false); slim = model(true); }
        ModelPlayer model = SkinManager.slim() ? slim : wide;
        mc.getTextureManager().bindTexture(SkinManager.skin());

        float scale = height / 2.0f;    // the model is about 2 blocks tall with the hat layer
        GlStateManager.enableDepth();
        GlStateManager.enableColorMaterial();
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, feetY, 120);
        GlStateManager.scale(-scale, scale, scale);
        GlStateManager.rotate(180, 0, 0, 1);
        GlStateManager.rotate(135, 0, 1, 0);
        RenderHelper.enableStandardItemLighting();
        GlStateManager.rotate(-135, 0, 1, 0);
        GlStateManager.rotate(-8, 1, 0, 0);
        GlStateManager.rotate(180 + yaw, 0, 1, 0);
        GlStateManager.scale(-1, -1, 1);
        GlStateManager.translate(0, -1.501f, 0);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.enableAlpha();
        GlStateManager.disableCull();
        float s = 0.0625f;
        for (ModelRenderer part : new ModelRenderer[]{model.bipedHead, model.bipedBody, model.bipedRightArm, model.bipedLeftArm,
                model.bipedRightLeg, model.bipedLeftLeg, model.bipedHeadwear, model.bipedBodyWear, model.bipedRightArmwear,
                model.bipedLeftArmwear, model.bipedRightLegwear, model.bipedLeftLegwear}) {
            part.render(s);
        }
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.disableDepth();
        GlStateManager.enableTexture2D();
    }

    private static ModelPlayer model(boolean thin) {
        ModelPlayer p = new ModelPlayer(0f, thin);
        // relaxed pose: arms slightly out; the outer layers follow their parts
        p.bipedRightArm.rotateAngleZ = 0.09f;
        p.bipedLeftArm.rotateAngleZ = -0.09f;
        p.bipedRightLeg.rotateAngleZ = 0.02f;
        p.bipedLeftLeg.rotateAngleZ = -0.02f;
        ModelBase.copyModelAngles(p.bipedRightArm, p.bipedRightArmwear);
        ModelBase.copyModelAngles(p.bipedLeftArm, p.bipedLeftArmwear);
        ModelBase.copyModelAngles(p.bipedRightLeg, p.bipedRightLegwear);
        ModelBase.copyModelAngles(p.bipedLeftLeg, p.bipedLeftLegwear);
        ModelBase.copyModelAngles(p.bipedBody, p.bipedBodyWear);
        ModelBase.copyModelAngles(p.bipedHead, p.bipedHeadwear);
        return p;
    }

    private void drawTabs(int mx, int my, float x, float y, float w, float h) {
        Theme.card(x, y, w, h, 7, Theme.SURFACE_LO);
        float tw = w / TABS.length;
        int hovered = -1;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            if (hit(mx, my, x + i * tw, y, tw, h, new Runnable() { public void run() { open(idx); } })) hovered = i;
        }
        for (int i = 0; i < TABS.length; i++) {
            tabFade[i] += ((i == hovered ? 1f : 0f) - tabFade[i]) * 0.3f;
            float f = tabFade[i];
            float cx = x + i * tw + tw / 2f;
            int color = RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f);
            float size = 9.5f;
            float lw = trackedWidth(TABS[i], size);
            drawTracked(TABS[i], cx - lw / 2f, y + (h - Text.height(size)) / 2f - 1, size, color);
            float uw = (lw + 16) * f;
            if (uw > 1) RenderUtil.beam(cx - uw / 2f, y + h - 4.5f, uw, Theme.ACCENT);        // Horizon beam
            if (i > 0) RenderUtil.rect(x + i * tw, y + 7, 0.75f, h - 14, Theme.LINE);
        }
        if (hovered >= 0) {
            String hint = TAB_HINTS[hovered];
            float hw = Text.width(hint, 6.5f, Text.MEDIUM) + 12;
            float hx = x + hovered * tw + tw / 2f - hw / 2f;
            RenderUtil.roundedRect(hx, y - 14, hw, 11, 5.5f, Theme.INK_STRONG);
            Text.centered(hint, hx + hw / 2f, y - 14 + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.SURFACE_HI);
        }
    }

    private static String tabFace() { return ClientSettings.get().sharpText ? Text.DISPLAY : Text.BOLD; }

    private static float trackedWidth(String s, float size) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += Text.width(String.valueOf(s.charAt(i)), size, tabFace()) + size * 0.2f;
        return w - size * 0.2f;
    }

    private static void drawTracked(String s, float x, float y, float size, int color) {
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            Text.draw(ch, x, y, size, tabFace(), color);
            x += Text.width(ch, size, tabFace()) + size * 0.2f;
        }
    }

    private void drawProfile(int mx, int my, float x, float y, float w, float h) {
        Theme.card(x, y, w, h, 7, Theme.SURFACE);
        drawHead(x + 8, y + 6, 16);
        String name = mc.getSession().getUsername();
        Text.draw(name, x + 30, y + 5, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw("Offline account", x + 30, y + 5 + Text.height(8.5f), 6.5f, Text.MEDIUM, Theme.INK_SOFT);

        String status = "Ready to play";
        float sw = Text.width(status, 7.5f, Text.MEDIUM);
        float sx = x + w - 12 - sw;
        Text.draw(status, sx, y + (h - Text.height(7.5f)) / 2f, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        RenderUtil.circle(sx - 7, y + h / 2f, 2.3f, Theme.OK);
        float divider = sx - 16;
        RenderUtil.rect(divider, y + 7, 0.75f, h - 14, Theme.LINE);

        String quit = "Quit";
        float qw = Text.width(quit, 7.5f, Text.SEMIBOLD);
        float qx = divider - 12 - qw;
        boolean over = hit(mx, my, qx - 6, y + 5, qw + 12, h - 10, new Runnable() { public void run() { mc.shutdown(); } });
        quitFade += ((over ? 1f : 0f) - quitFade) * 0.3f;
        if (quitFade > 0.01f) RenderUtil.roundedRect(qx - 6, y + 6, qw + 12, h - 12, (h - 12) / 2f, Theme.alpha(Theme.ACCENT, (int) (0x22 * quitFade)));
        Text.draw(quit, qx, y + (h - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, quitFade));
    }

    /** The player's face (with hat layer) from their skin. */
    private void drawHead(float x, float y, float size) {
        mc.getTextureManager().bindTexture(SkinManager.skin());
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        Gui.drawScaledCustomSizeModalRect((int) x, (int) y, 8, 8, 8, 8, (int) size, (int) size, 64, 64);
        Gui.drawScaledCustomSizeModalRect((int) x, (int) y, 40, 8, 8, 8, (int) size, (int) size, 64, 64);
    }

    private static void texturedRect(float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0).tex(u0, v1).endVertex();
        wr.pos(x + w, y + h, 0).tex(u1, v1).endVertex();
        wr.pos(x + w, y, 0).tex(u1, v0).endVertex();
        wr.pos(x, y, 0).tex(u0, v0).endVertex();
        tess.draw();
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
