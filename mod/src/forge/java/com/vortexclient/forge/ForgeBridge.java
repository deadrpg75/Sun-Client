package com.vortexclient.forge;

import com.vortexclient.event.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Forge → Sun Client events. Each Forge event becomes the matching com.vortexclient.event one; what listeners
 * change (cancel, the screen to open, fog colour, FOV, chat message) is copied back to Forge's event.
 */
public final class ForgeBridge {
    private static TickEvent.Phase phase(net.minecraftforge.fml.common.gameevent.TickEvent.Phase p) {
        return p == net.minecraftforge.fml.common.gameevent.TickEvent.Phase.START ? TickEvent.Phase.START : TickEvent.Phase.END;
    }

    private static RenderGameOverlayEvent.ElementType type(net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType t) {
        if (t == net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType.ALL) return RenderGameOverlayEvent.ElementType.ALL;
        if (t == net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType.CROSSHAIRS) return RenderGameOverlayEvent.ElementType.CROSSHAIRS;
        return null;
    }

    private static void cancel(net.minecraftforge.fml.common.eventhandler.Event forge, Event ours) {
        if (ours.isCanceled() && forge.isCancelable()) forge.setCanceled(true);
    }

    @SubscribeEvent
    public void clientTick(net.minecraftforge.fml.common.gameevent.TickEvent.ClientTickEvent e) {
        EventBus.post(new TickEvent.ClientTickEvent(phase(e.phase)));
    }

    @SubscribeEvent
    public void renderTick(net.minecraftforge.fml.common.gameevent.TickEvent.RenderTickEvent e) {
        EventBus.post(new TickEvent.RenderTickEvent(phase(e.phase), e.renderTickTime));
    }

    @SubscribeEvent
    public void overlayPre(net.minecraftforge.client.event.RenderGameOverlayEvent.Pre e) {
        RenderGameOverlayEvent.ElementType t = type(e.type);
        if (t == null) return;
        RenderGameOverlayEvent.Pre ours = new RenderGameOverlayEvent.Pre(e.partialTicks, e.resolution, t);
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void overlayPost(net.minecraftforge.client.event.RenderGameOverlayEvent.Post e) {
        RenderGameOverlayEvent.ElementType t = type(e.type);
        if (t != null) EventBus.post(new RenderGameOverlayEvent.Post(e.partialTicks, e.resolution, t));
    }

    @SubscribeEvent
    public void mouse(net.minecraftforge.client.event.MouseEvent e) {
        MouseEvent ours = new MouseEvent();
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void keyInput(net.minecraftforge.fml.common.gameevent.InputEvent.KeyInputEvent e) {
        EventBus.post(new InputEvent.KeyInputEvent());
    }

    @SubscribeEvent
    public void guiOpen(net.minecraftforge.client.event.GuiOpenEvent e) {
        GuiOpenEvent ours = new GuiOpenEvent(e.gui);
        EventBus.post(ours);
        e.gui = ours.gui;
        cancel(e, ours);
    }

    @SubscribeEvent
    public void background(net.minecraftforge.client.event.GuiScreenEvent.BackgroundDrawnEvent e) {
        EventBus.post(new GuiScreenEvent.BackgroundDrawnEvent(e.gui));
    }

    @SubscribeEvent
    public void drawPre(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Pre e) {
        GuiScreenEvent.DrawScreenEvent.Pre ours = new GuiScreenEvent.DrawScreenEvent.Pre(e.gui, e.mouseX, e.mouseY, e.renderPartialTicks);
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void drawPost(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post e) {
        EventBus.post(new GuiScreenEvent.DrawScreenEvent.Post(e.gui, e.mouseX, e.mouseY, e.renderPartialTicks));
    }

    @SubscribeEvent
    public void mouseInPre(net.minecraftforge.client.event.GuiScreenEvent.MouseInputEvent.Pre e) {
        GuiScreenEvent.MouseInputEvent.Pre ours = new GuiScreenEvent.MouseInputEvent.Pre(e.gui);
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void mouseInPost(net.minecraftforge.client.event.GuiScreenEvent.MouseInputEvent.Post e) {
        EventBus.post(new GuiScreenEvent.MouseInputEvent.Post(e.gui));
    }

    @SubscribeEvent
    public void keyInPre(net.minecraftforge.client.event.GuiScreenEvent.KeyboardInputEvent.Pre e) {
        GuiScreenEvent.KeyboardInputEvent.Pre ours = new GuiScreenEvent.KeyboardInputEvent.Pre(e.gui);
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void keyInPost(net.minecraftforge.client.event.GuiScreenEvent.KeyboardInputEvent.Post e) {
        EventBus.post(new GuiScreenEvent.KeyboardInputEvent.Post(e.gui));
    }

    @SubscribeEvent
    public void initPre(net.minecraftforge.client.event.GuiScreenEvent.InitGuiEvent.Pre e) {
        EventBus.post(new GuiScreenEvent.InitGuiEvent.Pre(e.gui, e.buttonList));
    }

    @SubscribeEvent
    public void initPost(net.minecraftforge.client.event.GuiScreenEvent.InitGuiEvent.Post e) {
        GuiScreenEvent.InitGuiEvent.Post ours = new GuiScreenEvent.InitGuiEvent.Post(e.gui, e.buttonList);
        EventBus.post(ours);
        e.buttonList = ours.buttonList;
    }

    @SubscribeEvent
    public void action(net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent.Pre e) {
        GuiScreenEvent.ActionPerformedEvent.Pre ours = new GuiScreenEvent.ActionPerformedEvent.Pre(e.gui, e.button, e.buttonList);
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void fog(net.minecraftforge.client.event.EntityViewRenderEvent.FogColors e) {
        EntityViewRenderEvent.FogColors ours = new EntityViewRenderEvent.FogColors(e.renderer, e.entity, e.block, e.renderPartialTicks, e.red, e.green, e.blue);
        EventBus.post(ours);
        e.red = ours.red; e.green = ours.green; e.blue = ours.blue;
    }

    @SubscribeEvent
    public void fov(net.minecraftforge.client.event.EntityViewRenderEvent.FOVModifier e) {
        EntityViewRenderEvent.FOVModifier ours = new EntityViewRenderEvent.FOVModifier(e.renderer, e.entity, e.block, e.renderPartialTicks, e.getFOV());
        EventBus.post(ours);
        e.setFOV(ours.getFOV());
    }

    @SubscribeEvent
    public void attack(net.minecraftforge.event.entity.player.AttackEntityEvent e) {
        AttackEntityEvent ours = new AttackEntityEvent(e.entityPlayer, e.target);
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void highlight(net.minecraftforge.client.event.DrawBlockHighlightEvent e) {
        DrawBlockHighlightEvent ours = new DrawBlockHighlightEvent(e.context, e.player, e.target, e.subID, e.currentItem, e.partialTicks);
        EventBus.post(ours);
        cancel(e, ours);
    }

    @SubscribeEvent
    public void chat(net.minecraftforge.client.event.ClientChatReceivedEvent e) {
        ClientChatReceivedEvent ours = new ClientChatReceivedEvent(e.type, e.message);
        EventBus.post(ours);
        e.message = ours.message;
        cancel(e, ours);
    }

    @SubscribeEvent
    public void worldLast(net.minecraftforge.client.event.RenderWorldLastEvent e) {
        EventBus.post(new RenderWorldLastEvent(e.context, e.partialTicks));
    }

    @SubscribeEvent
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void specials(net.minecraftforge.client.event.RenderLivingEvent.Specials.Post e) {
        EventBus.post(new RenderLivingEvent.Specials.Post(e.entity, e.renderer, e.x, e.y, e.z));
    }
}
