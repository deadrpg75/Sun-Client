package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.Module;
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
 * Title screen in the launcher's style: a dark sidebar with navigation and the player,
 * dimmed panorama art behind the content, a white Play button, server cards, and a
 * session panel with quick module toggles.
 */
public class VortexMainMenu extends GuiScreen {
    private static final ResourceLocation[] PANORAMA = {
            new ResourceLocation("textures/gui/title/background/panorama_1.png"),
            new ResourceLocation("textures/gui/title/background/panorama_3.png"),
    };

    // palette (matches the launcher)
    private static final int BG = 0xFF09090A, SIDEBAR = 0xF20D0D0E, SURFACE = 0xE6131315, SURFACE_2 = 0xFF1C1C1F;
    private static final int BORDER = 0xFF252529, BORDER_STRONG = 0xFF3A3A40;
    private static final int TEXT = 0xFFF4F4F5, TEXT_2 = 0xFFC4C4C9, MUTED = 0xFF83838B, FAINT = 0xFF5A5A62;
    private static final int ACCENT = 0xFF4ADE80, GOLD = 0xFFE8C547;

    private static final String[] NAV = {"Singleplayer", "Multiplayer", "Vortex Mods", "Options", "Forge Mods"};

    private final long opened = System.currentTimeMillis();
    private final List<ServerData> servers = new ArrayList<ServerData>();
    private final List<float[]> hits = new ArrayList<float[]>(); // x, y, w, h, action
    private int sidebarW, panelW;

    @Override
    public void initGui() {
        buttonList.clear();
        servers.clear();
        ServerList list = new ServerList(mc);
        list.loadServerList();
        for (int i = 0; i < list.countServers() && servers.size() < 3; i++) servers.add(list.getServerData(i));
    }

    // ------------------------------------------------------------------ actions

    private static final int A_SINGLE = 0, A_MULTI = 1, A_MODS = 2, A_OPTIONS = 3, A_FORGE = 4, A_QUIT = 5,
            A_PLAY = 6, A_ADD_SERVER = 7, A_SERVER = 100, A_MODULE = 200;

    private void run(int action) {
        if (action >= A_MODULE) {
            List<Module> mods = quickModules();
            int i = action - A_MODULE;
            if (i < mods.size()) {
                mods.get(i).toggle();
                VortexClient.config.save(VortexClient.modules);
            }
            return;
        }
        if (action >= A_SERVER) {
            int i = action - A_SERVER;
            if (i < servers.size()) mc.displayGuiScreen(new GuiConnecting(this, mc, servers.get(i)));
            return;
        }
        switch (action) {
            case A_SINGLE: mc.displayGuiScreen(new GuiSelectWorld(this)); break;
            case A_MULTI: case A_PLAY: case A_ADD_SERVER: mc.displayGuiScreen(new GuiMultiplayer(this)); break;
            case A_MODS: mc.displayGuiScreen(new ModMenuScreen(this)); break;
            case A_OPTIONS: mc.displayGuiScreen(new GuiOptions(this, mc.gameSettings)); break;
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

    private List<Module> quickModules() {
        List<Module> out = new ArrayList<Module>();
        for (Module m : VortexClient.modules.all()) {
            out.add(m);
            if (out.size() == 6) break;
        }
        return out;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        hits.clear();
        float t = (System.currentTimeMillis() - opened) / 1000f;
        float intro = Math.min(1f, t / 0.5f);
        sidebarW = width >= 420 ? 120 : 96;
        panelW = width >= 600 ? 156 : 0;

        RenderUtil.rect(0, 0, width, height, BG);
        drawBackdrop(t);
        drawContent(mouseX, mouseY, intro);
        if (panelW > 0) drawPanel(mouseX, mouseY);
        drawTopbar(mouseX, mouseY);
        drawSidebar(mouseX, mouseY);
    }

    /** Slowly drifting, heavily dimmed panorama behind the content area. */
    private void drawBackdrop(float t) {
        int x0 = sidebarW, w = width - sidebarW;
        float size = Math.max(w, height) * 1.25f;
        float drift = (float) Math.sin(t * 0.05) * size * 0.06f;
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 0.5f);
        mc.getTextureManager().bindTexture(PANORAMA[0]);
        Gui.drawModalRectWithCustomSizedTexture((int) (x0 + (w - size) / 2 + drift), (int) ((height - size) / 2), 0, 0,
                (int) size, (int) size, size, size);
        GlStateManager.color(1f, 1f, 1f, 1f);
        RenderUtil.gradient(x0, 0, w, height, 0xB809090A, 0xFA09090A);
    }

    private void drawSidebar(int mx, int my) {
        int w = sidebarW;
        RenderUtil.rect(0, 0, w, height, SIDEBAR);
        RenderUtil.rect(w - 1, 0, 1, height, BORDER);

        // logo
        float lx = 10, ly = 10;
        drawLogo(lx + 6, ly + 6, 6, TEXT);
        RenderUtil.text("§lVortex", lx + 17, ly + 2, TEXT);
        String v = VortexClient.VERSION;
        RenderUtil.text(v, w - 8 - RenderUtil.width(v), ly + 2, FAINT);

        float y = 36;
        RenderUtil.text("Navigate", 9, y, MUTED);
        y += 12;
        for (int i = 0; i < NAV.length; i++) {
            boolean over = hit(mx, my, 6, y, w - 12, 15, i);
            if (over) RenderUtil.roundedRect(6, y, w - 12, 15, 3, SURFACE_2);
            drawNavIcon(i, 12, y + 4, over ? TEXT : MUTED);
            RenderUtil.text(NAV[i], 25, y + 4, over ? TEXT : TEXT_2);
            y += 17;
        }

        // bottom: quit link + player
        float by = height - 52;
        boolean quit = hit(mx, my, 8, by, w - 16, 12, A_QUIT);
        RenderUtil.text("Quit game", 10, by + 2, quit ? TEXT : MUTED);
        RenderUtil.rect(0, height - 34, w, 1, BORDER);
        drawHead(10, height - 26, 18);
        String name = mc.getSession().getUsername();
        RenderUtil.text(trim(name, w - 40), 34, height - 26, TEXT);
        RenderUtil.textScaled("Offline account", 34, height - 15, 0.75f, GOLD, false);
    }

    private void drawTopbar(int mx, int my) {
        int x = sidebarW, w = width - sidebarW, h = 20;
        RenderUtil.rect(x, 0, w, h, 0xC009090A);
        RenderUtil.rect(x, h - 1, w, 1, BORDER);
        RenderUtil.text("Main menu", x + 12, 6, TEXT);
        RenderUtil.text("·  Minecraft 1.8.9 Forge", x + 14 + RenderUtil.width("Main menu"), 6, MUTED);

        String label = "§lPLAY";
        float bw = RenderUtil.width(label) + 18, bx = width - 10 - bw;
        boolean over = hit(mx, my, bx, 4, bw, 12, A_PLAY);
        RenderUtil.roundedRect(bx, 4, bw, 12, 2, over ? 0xFFE7E7EA : 0xFFFFFFFF);
        RenderUtil.textCentered(label, bx + bw / 2f, 6, 0xFF0A0A0B);
    }

    private void drawContent(int mx, int my, float intro) {
        int left = sidebarW, right = width - panelW;
        float pad = Math.max(16, Math.min(40, (right - left) * 0.08f));
        float x = left + pad, cw = right - left - pad * 2;
        float y = 38 + (1 - intro) * 8;
        int a = (int) (intro * 255) << 24;

        RenderUtil.text("§l←  WELCOME BACK", x, y, (TEXT_2 & 0xFFFFFF) | a);
        y += 14;
        float scale = cw > 220 ? 3f : 2f;
        RenderUtil.textScaled("§lVortex Client", x, y, scale, (TEXT & 0xFFFFFF) | a, false);
        y += 9 * scale + 6;
        RenderUtil.text("For", x, y, MUTED);
        RenderUtil.text("§lMinecraft 1.8.9 Forge", x + RenderUtil.width("For "), y, TEXT);
        y += 16;
        RenderUtil.rect(x, y, cw, 1, BORDER);
        y += 14;

        // primary actions
        float bh = 20;
        float bw1 = Math.min(110, cw * 0.4f);
        boolean o1 = hit(mx, my, x, y, bw1, bh, A_MULTI);
        RenderUtil.roundedRect(x, y, bw1, bh, 3, o1 ? 0xFFE7E7EA : 0xFFFFFFFF);
        RenderUtil.textCentered("§lMultiplayer", x + bw1 / 2f, y + 6, 0xFF0A0A0B);
        float bw2 = Math.min(100, cw * 0.36f), x2 = x + bw1 + 6;
        boolean o2 = hit(mx, my, x2, y, bw2, bh, A_SINGLE);
        RenderUtil.roundedRect(x2, y, bw2, bh, 3, o2 ? SURFACE_2 : SURFACE);
        border(x2, y, bw2, bh, o2 ? BORDER_STRONG : BORDER);
        RenderUtil.textCentered("Singleplayer", x2 + bw2 / 2f, y + 6, TEXT);
        y += bh + 20;

        // server cards (like the reference's thumbnails) + dashed "add" tile
        RenderUtil.text("§lServers", x, y, TEXT);
        y += 13;
        int cols = cw > 300 ? 4 : cw > 200 ? 3 : 2;
        float gap = 6, cardW = (cw - gap * (cols - 1)) / cols, cardH = Math.min(70, Math.max(46, height - y - 16));
        int shown = Math.min(servers.size(), cols - 1);
        for (int i = 0; i < shown; i++) {
            float cx = x + i * (cardW + gap);
            boolean over = hit(mx, my, cx, y, cardW, cardH, A_SERVER + i);
            drawServerCard(servers.get(i), cx, y, cardW, cardH, over, i);
        }
        float ax = x + shown * (cardW + gap);
        boolean overAdd = hit(mx, my, ax, y, cardW, cardH, A_ADD_SERVER);
        if (overAdd) RenderUtil.roundedRect(ax, y, cardW, cardH, 4, 0x0DFFFFFF);
        dashed(ax, y, cardW, cardH, overAdd ? MUTED : BORDER_STRONG);
        RenderUtil.textCentered("+", ax + cardW / 2f, y + cardH / 2f - 9, overAdd ? TEXT : MUTED);
        RenderUtil.textCentered(servers.isEmpty() ? "Add a server" : "All servers", ax + cardW / 2f, y + cardH / 2f + 2, overAdd ? TEXT : MUTED);
    }

    private void drawServerCard(ServerData s, float x, float y, float w, float h, boolean over, int i) {
        RenderUtil.roundedRect(x, y, w, h, 4, SURFACE);
        // panorama crop as a thumbnail
        RenderUtil.scissor(x + 1, y + 1, w - 2, h - 18);
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, over ? 0.9f : 0.65f);
        mc.getTextureManager().bindTexture(PANORAMA[i % PANORAMA.length]);
        float size = Math.max(w, h) * 1.6f;
        Gui.drawModalRectWithCustomSizedTexture((int) (x + (w - size) / 2), (int) (y - size * 0.48f), 0, 0, (int) size, (int) size, size, size);
        GlStateManager.color(1f, 1f, 1f, 1f);
        RenderUtil.endScissor();
        RenderUtil.gradient(x, y + (h - 18) * 0.4f, w, (h - 18) * 0.6f + 1, 0x00131315, 0xFF131315);
        RenderUtil.text(trim(s.serverName, (int) w - 10), x + 5, y + h - 17, TEXT);
        RenderUtil.textScaled(trim(s.serverIP, (int) ((w - 10) / 0.75f)), x + 5, y + h - 8, 0.75f, MUTED, false);
        if (over) {
            border(x, y, w, h, ACCENT);
            border(x + 0.5f, y + 0.5f, w - 1, h - 1, ACCENT);
            RenderUtil.roundedRect(x + w - 26, y + 4, 22, 9, 2, 0xFFFFFFFF);
            RenderUtil.textScaled("§lJOIN", x + w - 23, y + 6, 0.75f, 0xFF0A0A0B, false);
        } else {
            border(x, y, w, h, BORDER);
        }
    }

    private void drawPanel(int mx, int my) {
        int x = width - panelW, w = panelW;
        RenderUtil.rect(x, 0, w, height, 0xE60D0D0E);
        RenderUtil.rect(x, 0, 1, height, BORDER);
        float px = x + 12, y = 30;
        RenderUtil.textScaled("§lSession", px, y, 1.5f, TEXT, false);
        y += 20;
        RenderUtil.rect(px, y, w - 24, 1, BORDER);
        y += 10;

        RenderUtil.text("§lAccount", px, y, TEXT);
        y += 11;
        RenderUtil.textScaled(trim("Offline mode. Change it in the launcher.", (int) ((w - 24) / 0.75f)), px, y, 0.75f, MUTED, false);
        y += 11;
        RenderUtil.roundedRect(px, y, w - 24, 26, 3, SURFACE);
        border(px, y, w - 24, 26, BORDER);
        drawHead(px + 5, y + 5, 16);
        RenderUtil.text(trim(mc.getSession().getUsername(), w - 56), px + 27, y + 5, TEXT);
        RenderUtil.textScaled("#offline  ·  1.8.9", px + 27, y + 16, 0.75f, MUTED, false);
        y += 36;
        RenderUtil.rect(px, y, w - 24, 1, BORDER);
        y += 10;

        RenderUtil.text("§lQuick mods", px, y, TEXT);
        y += 13;
        List<Module> mods = quickModules();
        for (int i = 0; i < mods.size() && y < height - 40; i++) {
            Module m = mods.get(i);
            boolean over = hit(mx, my, px - 3, y - 3, w - 18, 14, A_MODULE + i);
            if (over) RenderUtil.roundedRect(px - 3, y - 3, w - 18, 14, 2, 0x0DFFFFFF);
            RenderUtil.circle(px + 2, y + 3.5f, 2, m.isEnabled() ? ACCENT : FAINT);
            RenderUtil.text(trim(m.getName(), w - 60), px + 9, y, m.isEnabled() ? TEXT_2 : MUTED);
            // switch
            float sx = x + w - 30;
            RenderUtil.roundedRect(sx, y, 16, 8, 4, m.isEnabled() ? ACCENT : BORDER_STRONG);
            RenderUtil.circle(m.isEnabled() ? sx + 12 : sx + 4, y + 4, 3, 0xFFFFFFFF);
            y += 15;
        }

        String hint = "Right Shift  ·  all mods";
        boolean over = hit(mx, my, px, height - 22, w - 24, 12, A_MODS);
        RenderUtil.text(hint, x + w - 12 - RenderUtil.width(hint), height - 20, over ? TEXT : MUTED);
    }

    // ------------------------------------------------------------------ small pieces

    /** The Vortex mark: two offset arcs and a dot. */
    private void drawLogo(float cx, float cy, float r, int color) {
        RenderUtil.arc(cx, cy, r, 1.1f, 30, 270, color);
        RenderUtil.arc(cx, cy, r * 0.58f, 1.1f, 150, 270, color);
        RenderUtil.circle(cx, cy, r * 0.2f, color);
    }

    private void drawNavIcon(int i, float x, float y, int c) {
        switch (i) {
            case 0: RenderUtil.outline(x, y, 8, 8, 1, c); RenderUtil.rect(x + 3, y + 3, 2, 2, c); break;           // world
            case 1: RenderUtil.outline(x, y, 8, 3.5f, 1, c); RenderUtil.outline(x, y + 4.5f, 8, 3.5f, 1, c); break; // servers
            case 2: drawLogo(x + 4, y + 4, 4, c); break;                                                             // vortex
            case 3: RenderUtil.rect(x, y + 1, 8, 1, c); RenderUtil.rect(x, y + 4, 8, 1, c); RenderUtil.rect(x, y + 7, 8, 1, c);
                    RenderUtil.rect(x + 5, y, 1.5f, 3, c); RenderUtil.rect(x + 1.5f, y + 3, 1.5f, 3, c); break;       // sliders
            default: RenderUtil.outline(x, y, 8, 8, 1, c); RenderUtil.rect(x + 2, y + 2, 4, 1, c); RenderUtil.rect(x + 2, y + 5, 4, 1, c);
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

    private static void border(float x, float y, float w, float h, int c) { RenderUtil.outline(x, y, w, h, 1, c); }

    private static void dashed(float x, float y, float w, float h, int c) {
        for (float i = 0; i < w; i += 6) {
            RenderUtil.rect(x + i, y, Math.min(3, w - i), 1, c);
            RenderUtil.rect(x + i, y + h - 1, Math.min(3, w - i), 1, c);
        }
        for (float i = 0; i < h; i += 6) {
            RenderUtil.rect(x, y + i, 1, Math.min(3, h - i), c);
            RenderUtil.rect(x + w - 1, y + i, 1, Math.min(3, h - i), c);
        }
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
