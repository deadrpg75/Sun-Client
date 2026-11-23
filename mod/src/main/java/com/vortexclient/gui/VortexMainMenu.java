package com.vortexclient.gui;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.GuiModList;

import java.util.ArrayList;
import java.util.List;

/**
 * Title screen built from the owner's reference: a tracked slate wordmark over a misty backdrop,
 * a framed landscape (the game's own panorama, slowly panning), a cream tab bar with a terracotta
 * active tab, and a profile card with the player's head and a ready status.
 */
public class VortexMainMenu extends GuiScreen {
    private static final ResourceLocation[] PANORAMA = new ResourceLocation[4];
    static {
        for (int i = 0; i < 4; i++) PANORAMA[i] = new ResourceLocation("textures/gui/title/background/panorama_" + i + ".png");
    }

    private static final String[] TABS = {"PLAY", "WORLDS", "SERVERS", "SETTINGS"};
    private static final int A_PLAY = 0, A_WORLDS = 1, A_SERVERS = 2, A_SETTINGS = 3,
            A_MODS = 10, A_FORGE = 11, A_QUIT = 12;

    private final long opened = System.currentTimeMillis();
    private final List<float[]> hits = new ArrayList<float[]>(); // x, y, w, h, action
    private final float[] tabHover = new float[TABS.length];
    private ServerData firstServer;

    @Override
    public void initGui() {
        buttonList.clear();
        ServerList list = new ServerList(mc);
        list.loadServerList();
        firstServer = list.countServers() > 0 ? list.getServerData(0) : null;
    }

    // ------------------------------------------------------------------ actions

    private void run(int action) {
        switch (action) {
            case A_PLAY:
                if (firstServer != null) mc.displayGuiScreen(new GuiConnecting(this, mc, firstServer));
                else mc.displayGuiScreen(new GuiMultiplayer(this));
                break;
            case A_WORLDS: mc.displayGuiScreen(new GuiSelectWorld(this)); break;
            case A_SERVERS: mc.displayGuiScreen(new GuiMultiplayer(this)); break;
            case A_SETTINGS: mc.displayGuiScreen(new GuiOptions(this, mc.gameSettings)); break;
            case A_MODS: mc.displayGuiScreen(new ModMenuScreen(this)); break;
            case A_FORGE: mc.displayGuiScreen(new GuiModList(this)); break;
            case A_QUIT: mc.shutdown(); break;
            default: break;
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;
        for (float[] h : hits) {
            if (RenderUtil.inside(mouseX, mouseY, h[0], h[1], h[2], h[3])) {
                mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1.0F));
                run((int) h[4]);
                return;
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        // The title screen ignores Esc.
    }

    private boolean hit(int mx, int my, float x, float y, float w, float h, int action) {
        hits.add(new float[]{x, y, w, h, action});
        return RenderUtil.inside(mx, my, x, y, w, h);
    }

    // ------------------------------------------------------------------ layout + drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        hits.clear();
        float t = (System.currentTimeMillis() - opened) / 1000f;
        float intro = Math.min(1f, t / 0.6f);
        float ease = 1f - (1f - intro) * (1f - intro) * (1f - intro);

        float m = Math.max(12, Math.min(32, width * 0.045f));
        float contentW = Math.min(width - m * 2, 560);
        float x = (width - contentW) / 2f;

        // backdrop
        RenderUtil.gradient(0, 0, width, height, Theme.MIST_TOP, Theme.MIST_BOTTOM);
        drawContours(t);

        // vertical rhythm, bottom-up so the hero gets whatever is left
        float titleScale = width >= 360 ? 3f : 2f;
        float titleY = m * 0.8f;
        float heroY = titleY + 9 * titleScale + 10;
        float profileH = 26, tabsH = 24, gap = 7;
        float profileY = height - m * 0.8f - profileH;
        float tabsY = profileY - gap - tabsH;
        float heroH = Math.max(40, tabsY - gap - heroY);

        float lift = (1 - ease) * 10;
        drawTitle(x, titleY - lift * 0.5f, titleScale, ease);
        drawCrosshair(x + contentW - 14, titleY + 9 * titleScale / 2f, t);
        drawHero(x, heroY + lift * 0.3f, contentW, heroH, t);
        drawTabs(mouseX, mouseY, x, tabsY + lift * 0.6f, contentW, tabsH);
        drawProfile(mouseX, mouseY, x, profileY + lift, contentW, profileH);
    }

    /** Thin pale arcs across the mist, like the contour lines in the reference. */
    private void drawContours(float t) {
        float cx = width * 0.78f, cy = height * 0.12f;
        for (int i = 0; i < 3; i++) {
            float r = 40 + i * 26;
            RenderUtil.arc(cx, cy, r, 0.8f, 150 + i * 12 + t * 2, 70, 0x33FFFFFF);
        }
        RenderUtil.arc(width * 0.1f, height * 0.95f, 70, 0.8f, 10, 60, 0x26FFFFFF);
    }

    private void drawTitle(float x, float y, float scale, float alpha) {
        int a = Math.max(4, (int) (alpha * 255)) << 24;
        Theme.tracked("§lVORTEX", x, y, scale, 2f, (Theme.SLATE & 0xFFFFFF) | a);
        float w = Theme.trackedWidth("§lVORTEX", scale, 2f);
        RenderUtil.textScaled("CLIENT  ·  1.8.9", x + w + 8, y + 9 * scale - 8, 0.75f,
                (Theme.SLATE_SOFT & 0xFFFFFF) | a, false);
    }

    /** Compass crosshair with a terracotta dot, top right. */
    private void drawCrosshair(float cx, float cy, float t) {
        float r = 10;
        RenderUtil.arc(cx, cy, r, 0.8f, 0, 360, 0x66FFFFFF);
        RenderUtil.rect(cx - r - 5, cy - 0.4f, r * 2 + 10, 0.8f, 0x66FFFFFF);
        RenderUtil.rect(cx - 0.4f, cy - r - 5, 0.8f, r * 2 + 10, 0x66FFFFFF);
        float pulse = 2.6f + (float) Math.sin(t * 2.2) * 0.3f;
        RenderUtil.circle(cx, cy, pulse, Theme.TERRACOTTA);
    }

    /** Cream-framed window onto the game's panorama, panning slowly around the four side faces. */
    private void drawHero(float x, float y, float w, float h, float t) {
        float frame = 2.5f, r = 7;
        RenderUtil.roundedRect(x - 1, y + 1, w + 2, h + 2, r + 1, 0x22000000);   // shadow
        RenderUtil.roundedRect(x, y, w, h, r, Theme.CREAM_HI);

        float ix = x + frame, iy = y + frame, iw = w - frame * 2, ih = h - frame * 2;
        float face = Math.max(iw * 0.62f, ih * 1.35f);          // square faces, a bit taller than the window
        float strip = face * 4;
        float offset = (t * face * 0.012f) % strip;
        float fy = iy + (ih - face) * 0.55f;

        RenderUtil.scissor(ix, iy, iw, ih);
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        for (int i = -1; i * face - offset < iw + face; i++) {
            float fx = ix + i * face - offset;
            if (fx + face < ix) continue;
            mc.getTextureManager().bindTexture(PANORAMA[((i % 4) + 4) % 4]);
            Gui.drawModalRectWithCustomSizedTexture((int) Math.floor(fx), (int) fy, 0, 0,
                    (int) Math.ceil(face) + 1, (int) Math.ceil(face), face, face);
        }
        // morning haze: lighter sky, soft bottom
        RenderUtil.gradient(ix, iy, iw, ih * 0.45f, 0x40F7F5F0, 0x00F7F5F0);
        RenderUtil.gradient(ix, iy + ih * 0.7f, iw, ih * 0.3f + 1, 0x00000000, 0x30101A22);
        RenderUtil.endScissor();
        RenderUtil.cornerMasks(ix, iy, iw, ih, r - 2, Theme.CREAM_HI);

        String caption = "Minecraft 1.8.9  ·  Forge";
        RenderUtil.textScaled(caption, ix + 8, iy + ih - 12, 0.75f, 0xE6FFFFFF, true);
    }

    private void drawTabs(int mx, int my, float x, float y, float w, float h) {
        RenderUtil.roundedRect(x, y + 1, w, h, 6, 0x1A000000);
        RenderUtil.roundedRect(x, y, w, h, 6, Theme.CREAM_LO);
        float tw = w / TABS.length;
        int hovered = -1;
        for (int i = 0; i < TABS.length; i++) {
            if (hit(mx, my, x + i * tw, y, tw, h, i)) hovered = i;
        }
        int active = hovered >= 0 ? hovered : A_PLAY;
        for (int i = 0; i < TABS.length; i++) {
            tabHover[i] = RenderUtil.approach(tabHover[i], i == active ? 1f : 0f, 0.3f);
            float cx = x + i * tw + tw / 2f;
            String label = "§l" + TABS[i];
            float lw = Theme.trackedWidth(label, 1f, 1f);
            int color = RenderUtil.lerpColor(Theme.SLATE, Theme.TERRACOTTA, tabHover[i]);
            Theme.tracked(label, cx - lw / 2f, y + (h - 8) / 2f, 1f, 1f, color);
            float uw = (lw + 8) * tabHover[i];
            if (uw > 1) RenderUtil.rect(cx - uw / 2f, y + h - 5, uw, 1, Theme.TERRACOTTA);
            if (i > 0) RenderUtil.rect(x + i * tw, y + 6, 1, h - 12, Theme.LINE);
        }
    }

    private void drawProfile(int mx, int my, float x, float y, float w, float h) {
        RenderUtil.roundedRect(x, y + 1, w, h, 6, 0x1A000000);
        RenderUtil.roundedRect(x, y, w, h, 6, Theme.CREAM);

        drawHead(x + 8, y + 5, 16);
        String name = mc.getSession().getUsername();
        RenderUtil.text(name, x + 30, y + 5, Theme.SLATE_DEEP);
        RenderUtil.textScaled("Offline account", x + 30, y + 15, 0.75f, Theme.SLATE_SOFT, false);

        // status on the right
        String status = firstServer != null ? "Ready to join " + trim(firstServer.serverName, 90) : "Ready to play";
        float sw = RenderUtil.width(status);
        float sx = x + w - 10 - sw;
        RenderUtil.text(status, sx, y + (h - 8) / 2f, Theme.SLATE_SOFT);
        RenderUtil.circle(sx - 7, y + h / 2f, 2.2f, Theme.SAGE);
        float divider = sx - 16;
        RenderUtil.rect(divider, y + 6, 1, h - 12, Theme.LINE);

        // small links between name and status
        String[] links = {"Vortex Mods", "Forge Mods", "Quit"};
        int[] actions = {A_MODS, A_FORGE, A_QUIT};
        float lx = divider - 10;
        float minX = x + 34 + RenderUtil.width(name);
        for (int i = links.length - 1; i >= 0; i--) {
            float lw = RenderUtil.width(links[i]);
            lx -= lw;
            if (lx < minX) break;
            boolean over = hit(mx, my, lx - 3, y + 4, lw + 6, h - 8, actions[i]);
            RenderUtil.text(links[i], lx, y + (h - 8) / 2f, over ? Theme.TERRACOTTA : Theme.SLATE);
            lx -= 12;
        }
    }

    /** The player's face from the default skin for their offline UUID (Steve or Alex), with the hat layer. */
    private void drawHead(float x, float y, float size) {
        ResourceLocation skin = DefaultPlayerSkin.getDefaultSkin(net.minecraft.entity.player.EntityPlayer.getOfflineUUID(mc.getSession().getUsername()));
        mc.getTextureManager().bindTexture(skin);
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        Gui.drawScaledCustomSizeModalRect((int) x, (int) y, 8, 8, 8, 8, (int) size, (int) size, 64, 64);
        Gui.drawScaledCustomSizeModalRect((int) x, (int) y, 40, 8, 8, 8, (int) size, (int) size, 64, 64);
    }

    private static String trim(String s, int maxWidth) {
        if (s == null) return "";
        if (RenderUtil.width(s) <= maxWidth) return s;
        while (s.length() > 1 && RenderUtil.width(s + "...") > maxWidth) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
