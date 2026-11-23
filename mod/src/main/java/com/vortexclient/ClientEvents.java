package com.vortexclient;

import com.vortexclient.gui.HudEditorScreen;
import com.vortexclient.gui.ModMenuScreen;
import com.vortexclient.gui.VortexMainMenu;
import com.vortexclient.module.HudModule;
import com.vortexclient.module.Module;
import com.vortexclient.util.CpsCounter;
import net.minecraft.client.Minecraft;
import com.vortexclient.gui.RenderUtil;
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
        for (HudModule m : VortexClient.modules.hud()) {
            if (m.isEnabled()) m.draw(event.resolution, false);
        }
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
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
    }

    /** Swap the vanilla title screen for ours. */
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui instanceof GuiMainMenu) event.gui = new VortexMainMenu();
    }

    /**
     * Themed backdrop behind vanilla screens. Drawn after vanilla's own background: opaque over the dirt
     * texture when there is no world, a slate tint over the darkened world otherwise.
     */
    @SubscribeEvent
    public void onBackground(GuiScreenEvent.BackgroundDrawnEvent event) {
        if (mc.theWorld == null) Theme.screenBackground(event.gui.width, event.gui.height);
        else Theme.worldBackground(event.gui.width, event.gui.height);
    }

    /** "Downloading terrain" draws the dirt texture directly, so it is painted over here. */
    @SubscribeEvent
    public void onDrawScreen(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.gui instanceof GuiDownloadTerrain)) return;
        Theme.screenBackground(event.gui.width, event.gui.height);
        RenderUtil.textCentered("Loading world...", event.gui.width / 2f, event.gui.height / 2f - 4, 0xFFF2EFE8);
    }

    private static final int PAUSE_MODS_ID = 0x7654;

    /** Pause menu: a "Vortex Mods" button in the empty row between Achievements and Options. */
    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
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
        if (event.phase == TickEvent.Phase.START) VortexClient.modules.zoom.update();
    }

    @SubscribeEvent
    public void onFov(EntityViewRenderEvent.FOVModifier event) {
        event.setFOV(VortexClient.modules.zoom.apply(event.getFOV()));
    }
}
