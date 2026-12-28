package com.sunclient;

import com.sunclient.gui.HudEditorScreen;
import com.sunclient.gui.ModMenuScreen;
import com.sunclient.gui.SunMainMenu;
import com.sunclient.module.HudModule;
import com.sunclient.module.Module;
import com.sunclient.util.CpsCounter;
import net.minecraft.client.Minecraft;
import com.sunclient.gui.Text;
import com.sunclient.gui.Theme;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.GlStateManager;
import com.sunclient.event.EntityViewRenderEvent;
import com.sunclient.event.GuiOpenEvent;
import com.sunclient.event.GuiScreenEvent;
import com.sunclient.event.MouseEvent;
import com.sunclient.event.RenderGameOverlayEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.InputEvent;
import com.sunclient.event.TickEvent;
import org.lwjgl.input.Keyboard;

public class ClientEvents {
    private final Minecraft mc = Minecraft.getMinecraft();

    /** One of the Right Shift menu's pages is open (they draw the HUD themselves, around the panel). */
    private boolean inMenu() {
        return mc.currentScreen instanceof com.sunclient.gui.SunScreen && ((com.sunclient.gui.SunScreen) mc.currentScreen).inMenu();
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        if (mc.gameSettings.showDebugInfo || mc.currentScreen instanceof HudEditorScreen || mc.currentScreen instanceof com.sunclient.gui.OrbitScreen || inMenu()) return;
        final net.minecraft.client.gui.ScaledResolution sr = event.resolution;
        Runnable drawHud = new Runnable() {
            public void run() {
                for (HudModule m : SunClient.modules.hud()) {
                    // in the pause menu the music player is drawn above the menu instead (see onDrawScreenPost)
                    if (m instanceof com.sunclient.module.hud.MusicHud && mc.currentScreen instanceof GuiIngameMenu) continue;
                    if (m.isEnabled()) m.draw(sr, false);
                }
            }
        };
        com.sunclient.module.mods.Performance perf = com.sunclient.module.mods.Performance.INSTANCE;
        // cache only in game with no menu open (menus make the music player clickable, which needs live drawing)
        boolean cache = perf != null && perf.isEnabled() && perf.hudCache.on() && mc.currentScreen == null;
        com.sunclient.util.HudState.clean();
        if (com.sunclient.module.mods.Waypoints.INSTANCE != null) {
            com.sunclient.module.mods.Waypoints.INSTANCE.draw(sr);
            com.sunclient.util.HudState.clean();
        }
        if (cache) com.sunclient.util.HudCache.render(sr, perf.hudRefresh.getInt(), drawHud);
        else drawHud.run();
        com.sunclient.util.HudState.clean();
        // side-by-side comparisons: -Dsun.label="A: Retina ON" draws a big label at the top
        String label = System.getProperty("sun.label", "").replace('_', ' ');
        if (label != null && !label.isEmpty()) {
            float lw = com.sunclient.gui.Text.width(label, 14, com.sunclient.gui.Text.BOLD) + 20;
            com.sunclient.gui.RenderUtil.roundedRect(sr.getScaledWidth() / 2f - lw / 2f, 26, lw, 24, 6, 0xE0000000);
            com.sunclient.gui.Text.centered(label, sr.getScaledWidth() / 2f, 30, 14, com.sunclient.gui.Text.BOLD, 0xFFFFD84A);
        }
        // Afterglow messages (recording started / clip saved), top right for 3 s
        String toast = com.sunclient.util.Afterglow.toast();
        if (toast != null) {
            float tw = Text.width(toast, 7.5f, Text.SEMIBOLD) + 22;
            float tx = sr.getScaledWidth() - tw - 6, ty = 6;
            com.sunclient.gui.RenderUtil.roundedRect(tx, ty, tw, 16, 8, 0xE0141014);
            com.sunclient.gui.RenderUtil.circle(tx + 9, ty + 8, 3f, com.sunclient.util.Afterglow.recording() ? 0xFFFF453A : 0xFFFFB347);
            Text.draw(toast, tx + 16, ty + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, 0xFFFFFFFF);
        }
        restoreGuiState();
    }

    /**
     * Puts blending back the way vanilla's HUD expects it. Sun text and the HUD cache leave blending on;
     * the server scoreboard (and other vanilla text) uses a nearly transparent colour that only looks solid
     * with blending off, so a leak made it ~12% visible.
     */
    public static void restoreGuiState() {
        GlStateManager.disableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        com.sunclient.util.HudState.white();
    }

    /** Custom crosshair replaces the vanilla one (only where vanilla would draw it). */
    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        if (inMenu() || mc.currentScreen instanceof HudEditorScreen || mc.currentScreen instanceof com.sunclient.gui.OrbitScreen) { event.setCanceled(true); return; }   // it would show through the panel
        com.sunclient.module.mods.Crosshair c = SunClient.modules.crosshair;
        if (c == null || !c.isEnabled()) return;
        event.setCanceled(true);
        c.render(event.resolution);
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        // Skybeat: right-click on a button of the player in the sky
        com.sunclient.module.mods.Skybeat sky = com.sunclient.module.mods.Skybeat.INSTANCE;
        if (event.button == 1 && sky != null && sky.onRightMouse(event.buttonstate)) {
            event.setCanceled(true);
            return;
        }
        if (event.dwheel != 0 && sky != null && sky.onScroll(event.dwheel)) { event.setCanceled(true); return; }
        if (event.buttonstate) CpsCounter.click(event.button);
        if (event.buttonstate && event.button == 0) com.sunclient.module.mods.SunCoach.onClick();
        if (event.dwheel != 0 && SunClient.modules.zoom.onScroll(event.dwheel)) event.setCanceled(true);
    }

    /** Right Shift (only the right one) opens the mod menu. Checked on the raw key event so nothing can swallow it. */
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (SunClient.AFTERGLOW_RECORD.isPressed()) com.sunclient.util.Afterglow.toggleRecording();
        if (SunClient.AFTERGLOW_SAVE.isPressed()) com.sunclient.util.Afterglow.saveShadow();
        if (mc.currentScreen != null || !Keyboard.getEventKeyState()) return;
        int key = Keyboard.getEventKey();
        if (key == com.sunclient.util.Chords.now(SunClient.OPEN_MENU) && key != Keyboard.KEY_NONE) {
            mc.displayGuiScreen(com.sunclient.gui.SolarMenu.start());   // the sun first; it opens Solar Mods
        }
        if (key == Keyboard.KEY_NONE) return;
        if (key == com.sunclient.util.Chords.now(SunClient.REWIND) && !Keyboard.isRepeatEvent() && com.sunclient.module.mods.Rewind.INSTANCE != null) {
            com.sunclient.module.mods.Rewind.INSTANCE.openReplay();
            return;
        }
        if (key == com.sunclient.util.Chords.now(SunClient.MINIGAMES) && !Keyboard.isRepeatEvent()) {
            mc.displayGuiScreen(new com.sunclient.minigame.MinigamesScreen(null));
            return;
        }
        if (key == com.sunclient.util.Chords.now(SunClient.EMOTES) && mc.thePlayer != null && !Keyboard.isRepeatEvent()) {
            mc.displayGuiScreen(new com.sunclient.gui.EmoteWheel());
            return;
        }
        if (key == com.sunclient.util.Chords.now(SunClient.SOL_AI) && !Keyboard.isRepeatEvent() && com.sunclient.module.mods.SunCoach.INSTANCE != null
                && com.sunclient.module.mods.SunCoach.INSTANCE.isEnabled()) {
            mc.displayGuiScreen(new com.sunclient.gui.SolAIScreen(null));
            return;
        }
        if (key == com.sunclient.util.Chords.now(SunClient.INVENTORY_HUD) && !Keyboard.isRepeatEvent()
                && com.sunclient.module.hud.InventoryHud.INSTANCE != null) com.sunclient.module.hud.InventoryHud.INSTANCE.onKey();
        if (key == com.sunclient.util.Chords.now(SunClient.ADD_WAYPOINT) && !Keyboard.isRepeatEvent() && mc.thePlayer != null
                && com.sunclient.module.mods.Waypoints.INSTANCE != null) com.sunclient.module.mods.Waypoints.INSTANCE.addHere();
        if (key == com.sunclient.util.Chords.now(SunClient.MUSIC_PLAY)) com.sunclient.util.NowPlaying.togglePlay();
        else if (key == com.sunclient.util.Chords.now(SunClient.MUSIC_NEXT)) com.sunclient.util.NowPlaying.next();
        else if (key == com.sunclient.util.Chords.now(SunClient.MUSIC_PREV)) com.sunclient.util.NowPlaying.previous();
    }

    /** Swap the vanilla title screen for ours. */
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui instanceof GuiMainMenu) event.gui = new SunMainMenu();
        else if (event.gui != null && event.gui.getClass() == GuiIngameMenu.class && com.sunclient.config.ClientSettings.get().radialPause)
            event.gui = new com.sunclient.gui.PauseRadial();
    }

    /** Themed backdrop behind vanilla screens (drawn over vanilla's dirt / dark tint). */
    @SubscribeEvent
    public void onBackground(GuiScreenEvent.BackgroundDrawnEvent event) {
        // in a world every menu is see-through: the game stays visible behind it
        if (mc.theWorld == null) Theme.backdrop(event.gui.width, event.gui.height);
        else Theme.worldBackground(event.gui.width, event.gui.height);
    }

    /**
     * Light themes: vanilla menus (world list, create world, servers, options, other mods' config screens)
     * get their white text recoloured while they draw. Inventories, chat, signs and books are left alone.
     */
    @SubscribeEvent
    public void onDrawScreenPre(GuiScreenEvent.DrawScreenEvent.Pre event) {
        com.sunclient.gui.Glass.nextFrame();
        if (com.sunclient.gui.Radial.applies(event.gui)) {
            com.sunclient.gui.Radial.draw(event.gui, event.mouseX, event.mouseY);
            restoreGuiState();
            event.setCanceled(true);
            return;
        }
        menuScope(event.gui, true);
    }

    /** Sets the menu text flags for a vanilla menu (on while it draws or handles input, off after). */
    private static void menuScope(net.minecraft.client.gui.GuiScreen gui, boolean on) {
        boolean vanilla = on && isVanillaMenu(gui);
        Theme.remapActive = vanilla && Theme.LIGHT;
        Theme.hdMenus = vanilla && com.sunclient.module.mods.SolarFont.forMenus();
    }

    @SubscribeEvent
    public void onMouseInputPre(GuiScreenEvent.MouseInputEvent.Pre event) {
        menuScope(event.gui, true);
        if (com.sunclient.gui.Radial.applies(event.gui)) {
            int mx = com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int my = event.gui.height - com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            int wheel = org.lwjgl.input.Mouse.getEventDWheel();
            boolean mine = wheel != 0 ? com.sunclient.gui.Radial.wheel(event.gui, wheel)
                    : org.lwjgl.input.Mouse.getEventButton() == 0 && (org.lwjgl.input.Mouse.getEventButtonState()
                    ? com.sunclient.gui.Radial.press(event.gui, mx, my) : com.sunclient.gui.Radial.release(event.gui, mx, my));
            if (mine) event.setCanceled(true);
            return;
        }
        // the sun button by the inventory
        if (com.sunclient.gui.InventoryButton.applies(event.gui) && org.lwjgl.input.Mouse.getEventButton() == 0 && org.lwjgl.input.Mouse.getEventButtonState()) {
            int ix = com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int iy = event.gui.height - com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            if (com.sunclient.gui.InventoryButton.click(event.gui, ix, iy)) { event.setCanceled(true); return; }
        }
        // "+ Crosshair" on the resource pack screen
        if (event.gui instanceof net.minecraft.client.gui.GuiScreenResourcePacks && org.lwjgl.input.Mouse.getEventButton() == 0
                && org.lwjgl.input.Mouse.getEventButtonState()) {
            int mx = com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int my = event.gui.height - com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            for (Object[] b : packButtons) {
                float[] r = (float[]) b[0];
                if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                    com.sunclient.util.PackCrosshair.add((com.sunclient.util.PackCrosshair.Found) b[1]);
                    com.sunclient.util.UiSound.click();
                    event.setCanceled(true);
                    return;
                }
            }
        }
        // Chat Tweaks: copy / delete buttons next to chat lines
        if (event.gui instanceof net.minecraft.client.gui.GuiChat && org.lwjgl.input.Mouse.getEventButton() == 0
                && org.lwjgl.input.Mouse.getEventButtonState() && com.sunclient.module.mods.ChatTweaks.INSTANCE != null) {
            int mx = com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int my = event.gui.height - com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            if (com.sunclient.module.mods.ChatTweaks.INSTANCE.click((net.minecraft.client.gui.GuiChat) event.gui, mx, my)) {
                event.setCanceled(true);
                return;
            }
        }
        // Sundial's "Sort" button above your inventory
        if (event.gui instanceof net.minecraft.client.gui.inventory.GuiInventory && sortButton != null && org.lwjgl.input.Mouse.getEventButton() == 0
                && org.lwjgl.input.Mouse.getEventButtonState()) {
            int mx = com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventX()) * event.gui.width / mc.displayWidth;
            int my = event.gui.height - com.sunclient.util.Retina.px(org.lwjgl.input.Mouse.getEventY()) * event.gui.height / mc.displayHeight - 1;
            float[] r = sortButton;
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                com.sunclient.module.mods.HotbarSorter.INSTANCE.sort();
                com.sunclient.util.UiSound.click();
                event.setCanceled(true);
            }
        }
    }

    private float[] sortButton;
    private int sortOnOpenIn = -1;

    /** Sundial: a "Sort" button above the player's own inventory, and the sort key while it is open. */
    private void sundialButton(net.minecraft.client.gui.inventory.GuiInventory gui, int mouseX, int mouseY) {
        com.sunclient.module.mods.HotbarSorter hs = com.sunclient.module.mods.HotbarSorter.INSTANCE;
        sortButton = null;
        if (hs == null || !hs.isEnabled()) return;
        String label = hs.busy() ? "Sorting…" : "Sort hotbar";
        float bw = com.sunclient.gui.Text.width(label, 7, com.sunclient.gui.Text.SEMIBOLD) + 18, bh = 14;
        float bx = gui.width / 2f + 88 - bw, by = gui.height / 2f - 83 - bh - 4;
        boolean over = mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
        com.sunclient.gui.RenderUtil.roundedRect(bx, by, bw, bh, 7, over ? com.sunclient.gui.Theme.ACCENT : 0xE0202020);
        com.sunclient.gui.Text.centered(label, bx + bw / 2f, by + (bh - com.sunclient.gui.Text.height(7)) / 2f, 7,
                com.sunclient.gui.Text.SEMIBOLD, 0xFFFFFFFF);
        sortButton = new float[]{bx, by, bw, bh};
        restoreGuiState();
    }

    @SubscribeEvent
    public void onKeyboardInGui(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!(event.gui instanceof net.minecraft.client.gui.inventory.GuiInventory) || !org.lwjgl.input.Keyboard.getEventKeyState()) return;
        int key = org.lwjgl.input.Keyboard.getEventKey();
        com.sunclient.module.mods.HotbarSorter hs = com.sunclient.module.mods.HotbarSorter.INSTANCE;
        if (hs != null && hs.isEnabled() && key != 0 && key == com.sunclient.util.Chords.now(SunClient.SORT_HOTBAR)) {
            hs.sort();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onOpenInventory(com.sunclient.event.GuiOpenEvent event) {
        com.sunclient.module.mods.HotbarSorter hs = com.sunclient.module.mods.HotbarSorter.INSTANCE;
        if (event.gui instanceof net.minecraft.client.gui.inventory.GuiInventory && hs != null && hs.isEnabled() && hs.onOpen.on())
            sortOnOpenIn = 3;     // a few ticks so the server's inventory contents are there
    }

    @SubscribeEvent
    public void onClientTickSundial(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || sortOnOpenIn < 0) return;
        if (--sortOnOpenIn == 0 && mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiInventory)
            com.sunclient.module.mods.HotbarSorter.INSTANCE.sort();
    }

    /** Hit boxes of the "+ Crosshair" buttons drawn last frame: {x, y, w, h} and the pack's crosshair. */
    private final java.util.List<Object[]> packButtons = new java.util.ArrayList<Object[]>();

    /** Next to each loaded pack that has its own crosshair: add it to the Sun library, or a check mark if it's there. */
    private void packCrosshairButtons(net.minecraft.client.gui.GuiScreenResourcePacks gui, int mouseX, int mouseY) {
        packButtons.clear();
        net.minecraft.client.gui.GuiResourcePackSelected list;
        try { list = ((com.sunclient.mixin.AccessorResourcePacks) gui).sun$selectedList(); } catch (Throwable t) { return; }
        if (list == null) return;
        java.util.List<net.minecraft.client.resources.ResourcePackListEntry> entries = list.getList();
        for (int i = 0; i < entries.size(); i++) {
            if (!(entries.get(i) instanceof net.minecraft.client.resources.ResourcePackListEntryFound)) continue;
            String name = ((net.minecraft.client.resources.ResourcePackListEntryFound) entries.get(i)).func_148318_i().getResourcePackName();
            com.sunclient.util.PackCrosshair.Found f = com.sunclient.util.PackCrosshair.forPack(name);
            if (f == null) continue;
            float rowY = list.top + 4 - list.getAmountScrolled() + i * list.slotHeight + list.headerPadding;
            if (rowY + list.slotHeight < list.top || rowY > list.bottom) continue;
            boolean added = com.sunclient.util.PackCrosshair.inLibrary(f);
            String label = added ? "✓ Crosshair added" : "+ Crosshair";
            float bw = com.sunclient.gui.Text.width(label, 6.5f, com.sunclient.gui.Text.SEMIBOLD) + 12, bh = 12;
            float bx = list.left + list.getListWidth() - bw - 6, by = rowY + list.slotHeight - bh - 6;
            boolean over = !added && mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
            int bg = added ? 0xCC1E3A28 : over ? com.sunclient.gui.Theme.ACCENT : 0xE0202020;
            com.sunclient.gui.RenderUtil.roundedRect(bx, by, bw, bh, 6, bg);
            com.sunclient.gui.Text.centered(label, bx + bw / 2f, by + (bh - com.sunclient.gui.Text.height(6.5f)) / 2f, 6.5f,
                    com.sunclient.gui.Text.SEMIBOLD, added ? com.sunclient.module.Impact.GREEN : 0xFFFFFFFF);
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
        if (com.sunclient.gui.InventoryButton.applies(event.gui)) {
            com.sunclient.gui.InventoryButton.draw(event.gui, event.mouseX, event.mouseY);
            restoreGuiState();
        }
        if (event.gui instanceof net.minecraft.client.gui.GuiChat && com.sunclient.module.mods.ChatTweaks.INSTANCE != null)
            com.sunclient.module.mods.ChatTweaks.INSTANCE.drawOverlay((net.minecraft.client.gui.GuiChat) event.gui, event.mouseX, event.mouseY);
        menuScope(event.gui, false);
        if (event.gui instanceof GuiIngameMenu) {
            for (HudModule m : SunClient.modules.hud()) {
                if (m instanceof com.sunclient.module.hud.MusicHud && m.isEnabled()) {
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
        if (gui == null || gui.getClass().getName().startsWith("com.sunclient.")) return false;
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
        com.sunclient.module.mods.AfterglowMod ag = com.sunclient.module.mods.AfterglowMod.INSTANCE;
        if (ag != null && ag.isEnabled()) {
            int y = event.gui.height / 4 - 16;
            event.buttonList.add(new GuiButton(PAUSE_REC_ID, event.gui.width / 2 - 100, y, 98, 20, recLabel()));
            event.buttonList.add(new GuiButton(PAUSE_CLIP_ID, event.gui.width / 2 + 2, y, 98, 20, "Save last " + ag.length.getInt() + " s"));
        }
    }

    private static final int PAUSE_REC_ID = 0x5A11, PAUSE_CLIP_ID = 0x5A12;

    private static String recLabel() {
        long s = com.sunclient.util.Afterglow.recordingSeconds();
        return com.sunclient.util.Afterglow.recording() ? String.format("Stop recording %d:%02d", s / 60, s % 60) : "Start recording";
    }

    @SubscribeEvent
    public void onPauseAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_REC_ID) {
            com.sunclient.util.Afterglow.toggleRecording();
            event.button.displayString = recLabel();
            event.setCanceled(true);
            return;
        }
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_CLIP_ID) {
            com.sunclient.util.Afterglow.saveShadow();
            event.setCanceled(true);
            return;
        }
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_MODS_ID) {
            mc.displayGuiScreen(new ModMenuScreen(new com.sunclient.gui.HudEditorScreen(event.gui)));
            event.setCanceled(true);
        }
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_HUD_ID) {
            mc.displayGuiScreen(new com.sunclient.gui.HudEditorScreen(event.gui));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        com.sunclient.gui.Theme.pollAuto();
        com.sunclient.emote.Emotes.tick();
        com.sunclient.emote.EmoteSync.tick();
        com.sunclient.cosmetic.Pets.tick();
        // a resource pack brought its own crosshair: offer it on a calm screen (never during play)
        java.util.List<com.sunclient.util.PackCrosshair.Found> pack = com.sunclient.util.PackCrosshair.pending();
        if (pack != null && !Boolean.getBoolean("sun.menutest") && !com.sunclient.util.AutoShot.enabled() && !com.sunclient.util.Bench.enabled() && !com.sunclient.util.ModSweep.enabled() && !com.sunclient.util.FpsFinder.enabled()
                && (mc.currentScreen instanceof com.sunclient.gui.SunMainMenu
                || mc.currentScreen instanceof net.minecraft.client.gui.GuiOptions
                || mc.currentScreen instanceof GuiIngameMenu)) {
            com.sunclient.gui.CrosshairPackPrompt prompt = new com.sunclient.gui.CrosshairPackPrompt(mc.currentScreen, pack);
            mc.displayGuiScreen(prompt);
            String test = System.getProperty("sun.test.packPrompt");     // tests: "accept" / "decline"
            if (test != null) prompt.close("accept".equals(test));
        }
        for (Module m : SunClient.modules.all()) {
            if (m.isEnabled()) m.onTick();
        }
    }

    @SubscribeEvent
    public void onRenderWorldPets(com.sunclient.event.RenderWorldLastEvent event) {
        com.sunclient.cosmetic.Pets.render(event.partialTicks);
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        com.sunclient.module.mods.TimeChanger time = com.sunclient.module.mods.TimeChanger.INSTANCE;
        if (event.phase == TickEvent.Phase.START) {
            com.sunclient.cosmetic.HiTex.frame();
            com.sunclient.util.EntityOcclusion.frame();
            SunClient.modules.zoom.update();
            if (time != null) time.beforeFrame();
            if (com.sunclient.module.mods.Skybeat.INSTANCE != null) com.sunclient.module.mods.Skybeat.INSTANCE.frame();
        } else if (time != null) {
            time.afterFrame();
        }
    }

    /** Skybeat: horizon / distant fog in the album or theme colour. */
    @SubscribeEvent
    public void onFogColors(EntityViewRenderEvent.FogColors event) {
        com.sunclient.module.mods.Skybeat.fogColor(event);
    }

    /** Combo counter and reach display count your hits on living things. */
    @SubscribeEvent
    public void onAttack(com.sunclient.event.AttackEntityEvent event) {
        if (event.entityPlayer != mc.thePlayer || !(event.target instanceof net.minecraft.entity.EntityLivingBase)) return;
        com.sunclient.module.mods.SunCoach.onAttack(event.target);
        if (com.sunclient.module.hud.ComboHud.INSTANCE != null && com.sunclient.module.hud.ComboHud.INSTANCE.isEnabled())
            com.sunclient.module.hud.ComboHud.INSTANCE.onHit();
        if (com.sunclient.module.hud.ReachHud.INSTANCE != null && com.sunclient.module.hud.ReachHud.INSTANCE.isEnabled())
            com.sunclient.module.hud.ReachHud.INSTANCE.onHit();
    }

    @SubscribeEvent
    public void onBlockHighlight(com.sunclient.event.DrawBlockHighlightEvent event) {
        com.sunclient.module.mods.BlockOutline o = com.sunclient.module.mods.BlockOutline.INSTANCE;
        if (o == null || !o.isEnabled() || event.subID != 0) return;
        if (o.draw(event.player, event.target, event.partialTicks)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onChat(com.sunclient.event.ClientChatReceivedEvent event) {
        if (event.type != 2 && event.message != null && com.sunclient.module.mods.AutoGG.INSTANCE != null)
            com.sunclient.module.mods.AutoGG.INSTANCE.onChat(event.message.getFormattedText());
        if (event.type == 2 || event.message == null) return;
        com.sunclient.module.mods.SunCoach.onChat(net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(event.message.getUnformattedText()));
        net.minecraft.util.IChatComponent original = event.message;
        com.sunclient.module.mods.ChatTimestamps t = com.sunclient.module.mods.ChatTimestamps.INSTANCE;
        if (t != null && t.isEnabled()) event.message = t.stamp(event.message);
        com.sunclient.module.mods.ChatTweaks tweaks = com.sunclient.module.mods.ChatTweaks.INSTANCE;
        if (tweaks != null) event.message = tweaks.onChat(original, event.message);
    }

    @SubscribeEvent
    public void onFov(EntityViewRenderEvent.FOVModifier event) {
        event.setFOV(SunClient.modules.zoom.apply(SunClient.modules.fovChanger.apply(event.getFOV())));
    }
}
