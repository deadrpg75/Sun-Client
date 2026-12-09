package com.vortexclient;

import com.vortexclient.gui.HudEditorScreen;
import com.vortexclient.gui.ModMenuScreen;
import com.vortexclient.gui.VortexMainMenu;
import com.vortexclient.module.HudModule;
import com.vortexclient.module.Module;
import com.vortexclient.util.CpsCounter;
import net.minecraft.client.Minecraft;
import com.vortexclient.gui.Text;
import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.GlStateManager;
import com.vortexclient.event.EntityViewRenderEvent;
import com.vortexclient.event.GuiOpenEvent;
import com.vortexclient.event.GuiScreenEvent;
import com.vortexclient.event.MouseEvent;
import com.vortexclient.event.RenderGameOverlayEvent;
import com.vortexclient.event.SubscribeEvent;
import com.vortexclient.event.InputEvent;
import com.vortexclient.event.TickEvent;
import org.lwjgl.input.Keyboard;

public class ClientEvents {
    private final Minecraft mc = Minecraft.getMinecraft();

    /** One of the Right Shift menu's pages is open (they draw the HUD themselves, around the panel). */
    private boolean inMenu() {
        return mc.currentScreen instanceof com.vortexclient.gui.VortexScreen && ((com.vortexclient.gui.VortexScreen) mc.currentScreen).inMenu();
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        if (mc.gameSettings.showDebugInfo || mc.currentScreen instanceof HudEditorScreen || mc.currentScreen instanceof com.vortexclient.gui.OrbitScreen || inMenu()) return;
        final net.minecraft.client.gui.ScaledResolution sr = event.resolution;
        Runnable drawHud = new Runnable() {
            public void run() {
                for (HudModule m : VortexClient.modules.hud()) {
                    // in the pause menu the music player is drawn above the menu instead (see onDrawScreenPost)
                    if (m instanceof com.vortexclient.module.hud.MusicHud && mc.currentScreen instanceof GuiIngameMenu) continue;
                    if (m.isEnabled()) m.draw(sr, false);
                }
            }
        };
        com.vortexclient.module.mods.Performance perf = com.vortexclient.module.mods.Performance.INSTANCE;
        // cache only in game with no menu open (menus make the music player clickable, which needs live drawing)
        boolean cache = perf != null && perf.isEnabled() && perf.hudCache.on() && mc.currentScreen == null;
        com.vortexclient.util.HudState.clean();
        if (com.vortexclient.module.mods.Waypoints.INSTANCE != null) {
            com.vortexclient.module.mods.Waypoints.INSTANCE.draw(sr);
            com.vortexclient.util.HudState.clean();
        }
        if (cache) com.vortexclient.util.HudCache.render(sr, perf.hudRefresh.getInt(), drawHud);
        else drawHud.run();
        com.vortexclient.util.HudState.clean();
        // side-by-side comparisons: -Dvortex.label="A: Retina ON" draws a big label at the top
        String label = System.getProperty("vortex.label", "").replace('_', ' ');
        if (label != null && !label.isEmpty()) {
            float lw = com.vortexclient.gui.Text.width(label, 14, com.vortexclient.gui.Text.BOLD) + 20;
            com.vortexclient.gui.RenderUtil.roundedRect(sr.getScaledWidth() / 2f - lw / 2f, 26, lw, 24, 6, 0xE0000000);
            com.vortexclient.gui.Text.centered(label, sr.getScaledWidth() / 2f, 30, 14, com.vortexclient.gui.Text.BOLD, 0xFFFFD84A);
        }
        // Afterglow messages (recording started / clip saved), top right for 3 s
        String toast = com.vortexclient.util.Afterglow.toast();
        if (toast != null) {
            float tw = Text.width(toast, 7.5f, Text.SEMIBOLD) + 22;
            float tx = sr.getScaledWidth() - tw - 6, ty = 6;
            com.vortexclient.gui.RenderUtil.roundedRect(tx, ty, tw, 16, 8, 0xE0141014);
            com.vortexclient.gui.RenderUtil.circle(tx + 9, ty + 8, 3f, com.vortexclient.util.Afterglow.recording() ? 0xFFFF453A : 0xFFFFB347);
            Text.draw(toast, tx + 16, ty + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, 0xFFFFFFFF);
        }
        restoreGuiState();
    }

    /**
     * Puts blending back the way vanilla's HUD expects it. Vortex text and the HUD cache leave blending on;
     * the server scoreboard (and other vanilla text) uses a nearly transparent colour that only looks solid
     * with blending off, so a leak made it ~12% visible.
     */
    public static void restoreGuiState() {
        GlStateManager.disableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        com.vortexclient.util.HudState.white();
    }

    /** Custom crosshair replaces the vanilla one (only where vanilla would draw it). */
    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        if (inMenu() || mc.currentScreen instanceof HudEditorScreen || mc.currentScreen instanceof com.vortexclient.gui.OrbitScreen) { event.setCanceled(true); return; }   // it would show through the panel
        com.vortexclient.module.mods.Crosshair c = VortexClient.modules.crosshair;
        if (c == null || !c.isEnabled()) return;
        event.setCanceled(true);
        c.render(event.resolution);
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        // Skybeat: right-click on a button of the player in the sky
        com.vortexclient.module.mods.Skybeat sky = com.vortexclient.module.mods.Skybeat.INSTANCE;
        if (event.button == 1 && sky != null && sky.onRightMouse(event.buttonstate)) {
            event.setCanceled(true);
            return;
        }
        if (event.buttonstate) CpsCounter.click(event.button);
        if (event.buttonstate && event.button == 0) com.vortexclient.module.mods.SunCoach.onClick();
        if (event.dwheel != 0 && VortexClient.modules.zoom.onScroll(event.dwheel)) event.setCanceled(true);
    }

    /** Right Shift (only the right one) opens the mod menu. Checked on the raw key event so nothing can swallow it. */
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (VortexClient.AFTERGLOW_RECORD.isPressed()) com.vortexclient.util.Afterglow.toggleRecording();
        if (VortexClient.AFTERGLOW_SAVE.isPressed()) com.vortexclient.util.Afterglow.saveShadow();
        if (mc.currentScreen != null || !Keyboard.getEventKeyState()) return;
        int key = Keyboard.getEventKey();
        if (key == VortexClient.OPEN_MENU.getKeyCode() && key != Keyboard.KEY_NONE) {
            mc.displayGuiScreen(com.vortexclient.gui.SolarMenu.start());   // the sun first; it opens Solar Mods
        }
        if (key == Keyboard.KEY_NONE) return;
        if (key == VortexClient.MINIGAMES.getKeyCode() && !Keyboard.isRepeatEvent()) {
            mc.displayGuiScreen(new com.vortexclient.minigame.MinigamesScreen(null));
            return;
        }
        if (key == VortexClient.EMOTES.getKeyCode() && mc.thePlayer != null && !Keyboard.isRepeatEvent()) {
            mc.displayGuiScreen(new com.vortexclient.gui.EmoteWheel());
            return;
        }
        if (key == VortexClient.SOL_AI.getKeyCode() && !Keyboard.isRepeatEvent() && com.vortexclient.module.mods.SunCoach.INSTANCE != null
                && com.vortexclient.module.mods.SunCoach.INSTANCE.isEnabled()) {
            mc.displayGuiScreen(new com.vortexclient.gui.SolAIScreen(null));
            return;
        }
        if (key == VortexClient.INVENTORY_HUD.getKeyCode() && !Keyboard.isRepeatEvent()
                && com.vortexclient.module.hud.InventoryHud.INSTANCE != null) com.vortexclient.module.hud.InventoryHud.INSTANCE.onKey();
        if (key == VortexClient.ADD_WAYPOINT.getKeyCode() && !Keyboard.isRepeatEvent() && mc.thePlayer != null
                && com.vortexclient.module.mods.Waypoints.INSTANCE != null) com.vortexclient.module.mods.Waypoints.INSTANCE.addHere();
        if (key == VortexClient.MUSIC_PLAY.getKeyCode()) com.vortexclient.util.NowPlaying.togglePlay();
        else if (key == VortexClient.MUSIC_NEXT.getKeyCode()) com.vortexclient.util.NowPlaying.next();
        else if (key == VortexClient.MUSIC_PREV.getKeyCode()) com.vortexclient.util.NowPlaying.previous();
    }

    /** Swap the vanilla title screen for ours. */
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui instanceof GuiMainMenu) event.gui = new VortexMainMenu();
        else if (event.gui != null && event.gui.getClass() == GuiIngameMenu.class && com.vortexclient.config.ClientSettings.get().radialPause)
            event.gui = new com.vortexclient.gui.PauseRadial();
    }

    /** Themed backdrop behind vanilla screens (drawn over vanilla's dirt / dark tint). */
    @SubscribeEvent
    public void onBackground(GuiScreenEvent.BackgroundDrawnEvent event) {
        if (mc.theWorld == null) Theme.backdrop(event.gui.width, event.gui.height);
        else Theme.worldBackground(event.gui.width, event.gui.height);
    }

    /**
     * Light themes: vanilla menus (world list, create world, servers, options, other mods' config screens)
     * get their white text recoloured while they draw. Inventories, chat, signs and books are left alone.
     */
    @SubscribeEvent
    public void onDrawScreenPre(GuiScreenEvent.DrawScreenEvent.Pre event) {
        menuScope(event.gui, true);
    }

    /** Sets the menu text flags for a vanilla menu (on while it draws or handles input, off after). */
    private static void menuScope(net.minecraft.client.gui.GuiScreen gui, boolean on) {
        boolean vanilla = on && isVanillaMenu(gui);
        Theme.remapActive = vanilla && Theme.LIGHT;
        Theme.hdMenus = vanilla && com.vortexclient.module.mods.VortexFont.forMenus();
    }

    @SubscribeEvent
    public void onMouseInputPre(GuiScreenEvent.MouseInputEvent.Pre event) {
        menuScope(event.gui, true);
        // the sun button by the inventory
        if (com.vortexclient.gui.InventoryButton.applies(event.gui) && org.lwjgl.input.Mouse.getEventButton() == 0 && org.lwjgl.input.Mouse.getEventButtonState()) {
            int ix = com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int iy = event.gui.height - com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            if (com.vortexclient.gui.InventoryButton.click(event.gui, ix, iy)) { event.setCanceled(true); return; }
        }
        // "+ Crosshair" on the resource pack screen
        if (event.gui instanceof net.minecraft.client.gui.GuiScreenResourcePacks && org.lwjgl.input.Mouse.getEventButton() == 0
                && org.lwjgl.input.Mouse.getEventButtonState()) {
            int mx = com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int my = event.gui.height - com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            for (Object[] b : packButtons) {
                float[] r = (float[]) b[0];
                if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                    com.vortexclient.util.PackCrosshair.add((com.vortexclient.util.PackCrosshair.Found) b[1]);
                    com.vortexclient.util.UiSound.click();
                    event.setCanceled(true);
                    return;
                }
            }
        }
        // Chat Tweaks: copy / delete buttons next to chat lines
        if (event.gui instanceof net.minecraft.client.gui.GuiChat && org.lwjgl.input.Mouse.getEventButton() == 0
                && org.lwjgl.input.Mouse.getEventButtonState() && com.vortexclient.module.mods.ChatTweaks.INSTANCE != null) {
            int mx = com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int my = event.gui.height - com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            if (com.vortexclient.module.mods.ChatTweaks.INSTANCE.click((net.minecraft.client.gui.GuiChat) event.gui, mx, my)) {
                event.setCanceled(true);
                return;
            }
        }
        // Sundial's "Sort" button above your inventory
        if (event.gui instanceof net.minecraft.client.gui.inventory.GuiInventory && sortButton != null && org.lwjgl.input.Mouse.getEventButton() == 0
                && org.lwjgl.input.Mouse.getEventButtonState()) {
            int mx = com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int my = event.gui.height - com.vortexclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            float[] r = sortButton;
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                com.vortexclient.module.mods.HotbarSorter.INSTANCE.sort();
                com.vortexclient.util.UiSound.click();
                event.setCanceled(true);
            }
        }
    }

    private float[] sortButton;
    private int sortOnOpenIn = -1;

    /** Sundial: a "Sort" button above the player's own inventory, and the sort key while it is open. */
    private void sundialButton(net.minecraft.client.gui.inventory.GuiInventory gui, int mouseX, int mouseY) {
        com.vortexclient.module.mods.HotbarSorter hs = com.vortexclient.module.mods.HotbarSorter.INSTANCE;
        sortButton = null;
        if (hs == null || !hs.isEnabled()) return;
        String label = hs.busy() ? "Sorting…" : "Sort hotbar";
        float bw = com.vortexclient.gui.Text.width(label, 7, com.vortexclient.gui.Text.SEMIBOLD) + 18, bh = 14;
        float bx = gui.width / 2f + 88 - bw, by = gui.height / 2f - 83 - bh - 4;
        boolean over = mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
        com.vortexclient.gui.RenderUtil.roundedRect(bx, by, bw, bh, 7, over ? com.vortexclient.gui.Theme.ACCENT : 0xE0202020);
        com.vortexclient.gui.Text.centered(label, bx + bw / 2f, by + (bh - com.vortexclient.gui.Text.height(7)) / 2f, 7,
                com.vortexclient.gui.Text.SEMIBOLD, 0xFFFFFFFF);
        sortButton = new float[]{bx, by, bw, bh};
        restoreGuiState();
    }

    @SubscribeEvent
    public void onKeyboardInGui(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!(event.gui instanceof net.minecraft.client.gui.inventory.GuiInventory) || !org.lwjgl.input.Keyboard.getEventKeyState()) return;
        int key = org.lwjgl.input.Keyboard.getEventKey();
        com.vortexclient.module.mods.HotbarSorter hs = com.vortexclient.module.mods.HotbarSorter.INSTANCE;
        if (hs != null && hs.isEnabled() && key != 0 && key == VortexClient.SORT_HOTBAR.getKeyCode()) {
            hs.sort();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onOpenInventory(com.vortexclient.event.GuiOpenEvent event) {
        com.vortexclient.module.mods.HotbarSorter hs = com.vortexclient.module.mods.HotbarSorter.INSTANCE;
        if (event.gui instanceof net.minecraft.client.gui.inventory.GuiInventory && hs != null && hs.isEnabled() && hs.onOpen.on())
            sortOnOpenIn = 3;     // a few ticks so the server's inventory contents are there
    }

    @SubscribeEvent
    public void onClientTickSundial(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || sortOnOpenIn < 0) return;
        if (--sortOnOpenIn == 0 && mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiInventory)
            com.vortexclient.module.mods.HotbarSorter.INSTANCE.sort();
    }

    /** Hit boxes of the "+ Crosshair" buttons drawn last frame: {x, y, w, h} and the pack's crosshair. */
    private final java.util.List<Object[]> packButtons = new java.util.ArrayList<Object[]>();

    /** Next to each loaded pack that has its own crosshair: add it to the Vortex library, or a check mark if it's there. */
    private void packCrosshairButtons(net.minecraft.client.gui.GuiScreenResourcePacks gui, int mouseX, int mouseY) {
        packButtons.clear();
        net.minecraft.client.gui.GuiResourcePackSelected list;
        try { list = ((com.vortexclient.mixin.AccessorResourcePacks) gui).vortex$selectedList(); } catch (Throwable t) { return; }
        if (list == null) return;
        java.util.List<net.minecraft.client.resources.ResourcePackListEntry> entries = list.getList();
        for (int i = 0; i < entries.size(); i++) {
            if (!(entries.get(i) instanceof net.minecraft.client.resources.ResourcePackListEntryFound)) continue;
            String name = ((net.minecraft.client.resources.ResourcePackListEntryFound) entries.get(i)).func_148318_i().getResourcePackName();
            com.vortexclient.util.PackCrosshair.Found f = com.vortexclient.util.PackCrosshair.forPack(name);
            if (f == null) continue;
            float rowY = list.top + 4 - list.getAmountScrolled() + i * list.slotHeight + list.headerPadding;
            if (rowY + list.slotHeight < list.top || rowY > list.bottom) continue;
            boolean added = com.vortexclient.util.PackCrosshair.inLibrary(f);
            String label = added ? "✓ Crosshair added" : "+ Crosshair";
            float bw = com.vortexclient.gui.Text.width(label, 6.5f, com.vortexclient.gui.Text.SEMIBOLD) + 12, bh = 12;
            float bx = list.left + list.getListWidth() - bw - 6, by = rowY + list.slotHeight - bh - 6;
            boolean over = !added && mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
            int bg = added ? 0xCC1E3A28 : over ? com.vortexclient.gui.Theme.ACCENT : 0xE0202020;
            com.vortexclient.gui.RenderUtil.roundedRect(bx, by, bw, bh, 6, bg);
            com.vortexclient.gui.Text.centered(label, bx + bw / 2f, by + (bh - com.vortexclient.gui.Text.height(6.5f)) / 2f, 6.5f,
                    com.vortexclient.gui.Text.SEMIBOLD, added ? com.vortexclient.module.Impact.GREEN : 0xFFFFFFFF);
            if (!added) packButtons.add(new Object[]{new float[]{bx, by, bw, bh}, f});
        }
        restoreGuiState();
    }

    @SubscribeEvent
    public void onMouseInputPost(GuiScreenEvent.MouseInputEvent.Post event) { menuScope(event.gui, false); }

    @SubscribeEvent
    public void onKeyInputPre(GuiScreenEvent.KeyboardInputEvent.Pre event) { menuScope(event.gui, true); }

    @SubscribeEvent
    public void onKeyInputPost(GuiScreenEvent.KeyboardInputEvent.Post event) { menuScope(event.gui, false); }

    @SubscribeEvent
    public void onInitGuiPre(GuiScreenEvent.InitGuiEvent.Pre event) { menuScope(event.gui, true); }

    @SubscribeEvent
    public void onDrawScreenPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event.gui instanceof net.minecraft.client.gui.GuiScreenResourcePacks)
            packCrosshairButtons((net.minecraft.client.gui.GuiScreenResourcePacks) event.gui, event.mouseX, event.mouseY);
        if (event.gui instanceof net.minecraft.client.gui.inventory.GuiInventory)
            sundialButton((net.minecraft.client.gui.inventory.GuiInventory) event.gui, event.mouseX, event.mouseY);
        if (com.vortexclient.gui.InventoryButton.applies(event.gui)) {
            com.vortexclient.gui.InventoryButton.draw(event.gui, event.mouseX, event.mouseY);
            restoreGuiState();
        }
        if (event.gui instanceof net.minecraft.client.gui.GuiChat && com.vortexclient.module.mods.ChatTweaks.INSTANCE != null)
            com.vortexclient.module.mods.ChatTweaks.INSTANCE.drawOverlay((net.minecraft.client.gui.GuiChat) event.gui, event.mouseX, event.mouseY);
        menuScope(event.gui, false);
        if (event.gui instanceof GuiIngameMenu) {
            for (HudModule m : VortexClient.modules.hud()) {
                if (m instanceof com.vortexclient.module.hud.MusicHud && m.isEnabled()) {
                    m.draw(new net.minecraft.client.gui.ScaledResolution(mc), false);
                    restoreGuiState();
                }
            }
        }
        if (event.gui instanceof GuiDownloadTerrain) { // draws the dirt texture directly, so it is painted over
            Theme.backdrop(event.gui.width, event.gui.height);
            Text.centered("Loading world…", event.gui.width / 2f, event.gui.height / 2f - 5, 9, Text.SEMIBOLD, Theme.INK);
        }
    }

    private static boolean isVanillaMenu(net.minecraft.client.gui.GuiScreen gui) {
        if (gui == null || gui.getClass().getName().startsWith("com.vortexclient.")) return false;
        return !(gui instanceof net.minecraft.client.gui.inventory.GuiContainer)
                && !(gui instanceof net.minecraft.client.gui.GuiChat)
                && !(gui instanceof net.minecraft.client.gui.inventory.GuiEditSign)
                && !(gui instanceof net.minecraft.client.gui.GuiScreenBook)
                && !(gui instanceof net.minecraft.client.gui.GuiGameOver);
    }

    private static final int PAUSE_MODS_ID = 0x7654, PAUSE_HUD_ID = 0x7655;

    /** Pause menu: a "Solar Mods" button in the empty row between Achievements and Options. */
    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        menuScope(event.gui, false);
        if (!(event.gui instanceof GuiIngameMenu)) return;
        // Solar Mods and Edit HUD right above "Save and Quit to Title" (id 1), which moves down a row
        int row = event.gui.height / 4 + 104;
        for (GuiButton b : event.buttonList) if (b.id == 1) { row = b.yPosition; b.yPosition = Math.min(row + 24, event.gui.height - 24); }
        event.buttonList.add(new GuiButton(PAUSE_MODS_ID, event.gui.width / 2 - 100, row, 98, 20, "Solar Mods"));
        event.buttonList.add(new GuiButton(PAUSE_HUD_ID, event.gui.width / 2 + 2, row, 98, 20, "Edit HUD"));
        com.vortexclient.module.mods.AfterglowMod ag = com.vortexclient.module.mods.AfterglowMod.INSTANCE;
        if (ag != null && ag.isEnabled()) {
            int y = event.gui.height / 4 - 16;
            event.buttonList.add(new GuiButton(PAUSE_REC_ID, event.gui.width / 2 - 100, y, 98, 20, recLabel()));
            event.buttonList.add(new GuiButton(PAUSE_CLIP_ID, event.gui.width / 2 + 2, y, 98, 20, "Save last " + ag.length.getInt() + " s"));
        }
    }

    private static final int PAUSE_REC_ID = 0x5A11, PAUSE_CLIP_ID = 0x5A12;

    private static String recLabel() {
        long s = com.vortexclient.util.Afterglow.recordingSeconds();
        return com.vortexclient.util.Afterglow.recording() ? String.format("Stop recording %d:%02d", s / 60, s % 60) : "Start recording";
    }

    @SubscribeEvent
    public void onPauseAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_REC_ID) {
            com.vortexclient.util.Afterglow.toggleRecording();
            event.button.displayString = recLabel();
            event.setCanceled(true);
            return;
        }
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_CLIP_ID) {
            com.vortexclient.util.Afterglow.saveShadow();
            event.setCanceled(true);
            return;
        }
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_MODS_ID) {
            mc.displayGuiScreen(new ModMenuScreen(new com.vortexclient.gui.HudEditorScreen(event.gui)));
            event.setCanceled(true);
        }
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_HUD_ID) {
            mc.displayGuiScreen(new com.vortexclient.gui.HudEditorScreen(event.gui));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        com.vortexclient.gui.Theme.pollAuto();
        com.vortexclient.emote.Emotes.tick();
        com.vortexclient.emote.EmoteSync.tick();
        com.vortexclient.cosmetic.Pets.tick();
        // a resource pack brought its own crosshair: offer it on a calm screen (never during play)
        java.util.List<com.vortexclient.util.PackCrosshair.Found> pack = com.vortexclient.util.PackCrosshair.pending();
        if (pack != null && !com.vortexclient.util.AutoShot.enabled() && !com.vortexclient.util.Bench.enabled()
                && (mc.currentScreen instanceof com.vortexclient.gui.VortexMainMenu
                || mc.currentScreen instanceof net.minecraft.client.gui.GuiOptions
                || mc.currentScreen instanceof GuiIngameMenu)) {
            com.vortexclient.gui.CrosshairPackPrompt prompt = new com.vortexclient.gui.CrosshairPackPrompt(mc.currentScreen, pack);
            mc.displayGuiScreen(prompt);
            String test = System.getProperty("vortex.test.packPrompt");     // tests: "accept" / "decline"
            if (test != null) prompt.close("accept".equals(test));
        }
        for (Module m : VortexClient.modules.all()) {
            if (m.isEnabled()) m.onTick();
        }
    }

    @SubscribeEvent
    public void onRenderWorldPets(com.vortexclient.event.RenderWorldLastEvent event) {
        com.vortexclient.cosmetic.Pets.render(event.partialTicks);
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        com.vortexclient.module.mods.TimeChanger time = com.vortexclient.module.mods.TimeChanger.INSTANCE;
        if (event.phase == TickEvent.Phase.START) {
            com.vortexclient.cosmetic.HiTex.frame();
            VortexClient.modules.zoom.update();
            if (time != null) time.beforeFrame();
            if (com.vortexclient.module.mods.Skybeat.INSTANCE != null) com.vortexclient.module.mods.Skybeat.INSTANCE.frame();
        } else if (time != null) {
            time.afterFrame();
        }
    }

    /** Skybeat: horizon / distant fog in the album or theme colour. */
    @SubscribeEvent
    public void onFogColors(EntityViewRenderEvent.FogColors event) {
        com.vortexclient.module.mods.Skybeat.fogColor(event);
    }

    /** Combo counter and reach display count your hits on living things. */
    @SubscribeEvent
    public void onAttack(com.vortexclient.event.AttackEntityEvent event) {
        if (event.entityPlayer != mc.thePlayer || !(event.target instanceof net.minecraft.entity.EntityLivingBase)) return;
        com.vortexclient.module.mods.SunCoach.onAttack(event.target);
        if (com.vortexclient.module.hud.ComboHud.INSTANCE != null && com.vortexclient.module.hud.ComboHud.INSTANCE.isEnabled())
            com.vortexclient.module.hud.ComboHud.INSTANCE.onHit();
        if (com.vortexclient.module.hud.ReachHud.INSTANCE != null && com.vortexclient.module.hud.ReachHud.INSTANCE.isEnabled())
            com.vortexclient.module.hud.ReachHud.INSTANCE.onHit();
    }

    @SubscribeEvent
    public void onBlockHighlight(com.vortexclient.event.DrawBlockHighlightEvent event) {
        com.vortexclient.module.mods.BlockOutline o = com.vortexclient.module.mods.BlockOutline.INSTANCE;
        if (o == null || !o.isEnabled() || event.subID != 0) return;
        if (o.draw(event.player, event.target, event.partialTicks)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onChat(com.vortexclient.event.ClientChatReceivedEvent event) {
        if (event.type != 2 && event.message != null && com.vortexclient.module.mods.AutoGG.INSTANCE != null)
            com.vortexclient.module.mods.AutoGG.INSTANCE.onChat(event.message.getFormattedText());
        if (event.type == 2 || event.message == null) return;
        com.vortexclient.module.mods.SunCoach.onChat(net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(event.message.getUnformattedText()));
        net.minecraft.util.IChatComponent original = event.message;
        com.vortexclient.module.mods.ChatTimestamps t = com.vortexclient.module.mods.ChatTimestamps.INSTANCE;
        if (t != null && t.isEnabled()) event.message = t.stamp(event.message);
        com.vortexclient.module.mods.ChatTweaks tweaks = com.vortexclient.module.mods.ChatTweaks.INSTANCE;
        if (tweaks != null) event.message = tweaks.onChat(original, event.message);
    }

    @SubscribeEvent
    public void onFov(EntityViewRenderEvent.FOVModifier event) {
        event.setFOV(VortexClient.modules.zoom.apply(event.getFOV()));
    }
}
