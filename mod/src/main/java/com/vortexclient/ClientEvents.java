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
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

public class ClientEvents {
    private final Minecraft mc = Minecraft.getMinecraft();

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        if (mc.gameSettings.showDebugInfo || mc.currentScreen instanceof HudEditorScreen) return;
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
        if (cache) com.vortexclient.util.HudCache.render(sr, perf.hudRefresh.getInt(), drawHud);
        else drawHud.run();
        com.vortexclient.util.HudState.clean();
    }

    /** Custom crosshair replaces the vanilla one (only where vanilla would draw it). */
    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        com.vortexclient.module.mods.Crosshair c = VortexClient.modules.crosshair;
        if (c == null || !c.isEnabled()) return;
        event.setCanceled(true);
        c.render(event.resolution);
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        // Skybeat: right-click on a button of the player in the sky
        com.vortexclient.module.mods.Skybeat sky = com.vortexclient.module.mods.Skybeat.INSTANCE;
        if (event.button == 1 && event.buttonstate && sky != null && sky.onRightClick()) {
            event.setCanceled(true);
            return;
        }
        if (event.buttonstate) CpsCounter.click(event.button);
        if (event.dwheel != 0 && VortexClient.modules.zoom.onScroll(event.dwheel)) event.setCanceled(true);
    }

    /** Right Shift (only the right one) opens the mod menu. Checked on the raw key event so nothing can swallow it. */
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (mc.currentScreen != null || !Keyboard.getEventKeyState()) return;
        int key = Keyboard.getEventKey();
        if (key == VortexClient.OPEN_MENU.getKeyCode() && key != Keyboard.KEY_NONE) {
            mc.displayGuiScreen(new ModMenuScreen(null));
        }
        if (key == Keyboard.KEY_NONE) return;
        if (key == VortexClient.MUSIC_PLAY.getKeyCode()) com.vortexclient.util.NowPlaying.togglePlay();
        else if (key == VortexClient.MUSIC_NEXT.getKeyCode()) com.vortexclient.util.NowPlaying.next();
        else if (key == VortexClient.MUSIC_PREV.getKeyCode()) com.vortexclient.util.NowPlaying.previous();
    }

    /** Swap the vanilla title screen for ours. */
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui instanceof GuiMainMenu) event.gui = new VortexMainMenu();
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
    public void onMouseInputPre(GuiScreenEvent.MouseInputEvent.Pre event) { menuScope(event.gui, true); }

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
        menuScope(event.gui, false);
        if (event.gui instanceof GuiIngameMenu) {
            for (HudModule m : VortexClient.modules.hud()) {
                if (m instanceof com.vortexclient.module.hud.MusicHud && m.isEnabled()) {
                    m.draw(new net.minecraft.client.gui.ScaledResolution(mc), false);
                    GlStateManager.color(1f, 1f, 1f, 1f);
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

    private static final int PAUSE_MODS_ID = 0x7654;

    /** Pause menu: a "Vortex Mods" button in the empty row between Achievements and Options. */
    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        menuScope(event.gui, false);
        if (!(event.gui instanceof GuiIngameMenu)) return;
        event.buttonList.add(new GuiButton(PAUSE_MODS_ID, event.gui.width / 2 - 100, event.gui.height / 4 + 56, 200, 20, "Vortex Mods"));
    }

    @SubscribeEvent
    public void onPauseAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.gui instanceof GuiIngameMenu && event.button.id == PAUSE_MODS_ID) {
            mc.displayGuiScreen(new ModMenuScreen(event.gui));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        for (Module m : VortexClient.modules.all()) {
            if (m.isEnabled()) m.onTick();
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        com.vortexclient.module.mods.TimeChanger time = com.vortexclient.module.mods.TimeChanger.INSTANCE;
        if (event.phase == TickEvent.Phase.START) {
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
    public void onAttack(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        if (event.entityPlayer != mc.thePlayer || !(event.target instanceof net.minecraft.entity.EntityLivingBase)) return;
        if (com.vortexclient.module.hud.ComboHud.INSTANCE != null && com.vortexclient.module.hud.ComboHud.INSTANCE.isEnabled())
            com.vortexclient.module.hud.ComboHud.INSTANCE.onHit();
        if (com.vortexclient.module.hud.ReachHud.INSTANCE != null && com.vortexclient.module.hud.ReachHud.INSTANCE.isEnabled())
            com.vortexclient.module.hud.ReachHud.INSTANCE.onHit();
    }

    @SubscribeEvent
    public void onBlockHighlight(net.minecraftforge.client.event.DrawBlockHighlightEvent event) {
        com.vortexclient.module.mods.BlockOutline o = com.vortexclient.module.mods.BlockOutline.INSTANCE;
        if (o == null || !o.isEnabled() || event.subID != 0) return;
        if (o.draw(event.player, event.target, event.partialTicks)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onChat(net.minecraftforge.client.event.ClientChatReceivedEvent event) {
        com.vortexclient.module.mods.ChatTimestamps t = com.vortexclient.module.mods.ChatTimestamps.INSTANCE;
        if (t != null && t.isEnabled() && event.type != 2 && event.message != null) event.message = t.stamp(event.message);
    }

    @SubscribeEvent
    public void onFov(EntityViewRenderEvent.FOVModifier event) {
        event.setFOV(VortexClient.modules.zoom.apply(event.getFOV()));
    }
}
