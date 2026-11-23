package com.vortexclient;

import com.vortexclient.gui.HudEditorScreen;
import com.vortexclient.gui.ModMenuScreen;
import com.vortexclient.gui.VortexMainMenu;
import com.vortexclient.module.HudModule;
import com.vortexclient.module.Module;
import com.vortexclient.util.CpsCounter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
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
