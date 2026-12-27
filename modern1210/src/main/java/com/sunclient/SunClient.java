package com.sunclient;

import com.mojang.blaze3d.platform.InputConstants;
import com.sunclient.config.ClientSettings;
import com.sunclient.config.Config;
import com.sunclient.ui.HudEditorScreen;
import com.sunclient.ui.ModMenuScreen;
import com.sunclient.ui.Theme;
import com.sunclient.hud.HudRenderer;
import com.sunclient.module.Module;
import com.sunclient.module.Modules;
import com.sunclient.util.AutoTest;
import com.sunclient.util.Stats;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sun Client for Minecraft 1.21.11 (Fabric). */
public final class SunClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Sun Client");
    public static final String VERSION = "0.5.0";

    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(ResourceLocation.fromNamespaceAndPath("sunclient", "main"));
    public static KeyMapping MENU, ZOOM, HUD_EDITOR, INVITE_ACCEPT, INVITE_REJECT, WAYPOINT, SOL_AI, SUNDIAL, AFTERGLOW_RECORD, AFTERGLOW_SAVE, REWIND, MINIGAMES, EMOTES;

    @Override
    public void onInitializeClient() {
        Modules.init();
        if (System.getProperty("java.awt.headless") == null) System.setProperty("java.awt.headless", "true");
        Config.load();
        Theme.applySaved();

        MENU = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));
        ZOOM = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY));
        HUD_EDITOR = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.hud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        INVITE_ACCEPT = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.invite_accept", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY));
        INVITE_REJECT = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.invite_reject", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATEGORY));
        WAYPOINT = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.waypoint", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY));
        AFTERGLOW_RECORD = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.afterglow_record", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, CATEGORY));
        AFTERGLOW_SAVE = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.afterglow_save", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F10, CATEGORY));
        REWIND = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.rewind", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY));
        MINIGAMES = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.minigames", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, CATEGORY));
        EMOTES = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.emotes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY));
        SUNDIAL = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.sundial", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        SOL_AI = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sunclient.sol_ai", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY));
        com.sunclient.hooks.SunNetGame.start();

        HudElementRegistry.attachElementAfter(VanillaHudElements.SUBTITLES, ResourceLocation.fromNamespaceAndPath("sunclient", "hud"), HudRenderer::render);
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (g, delta) -> {
            if (Minecraft.getInstance().screen instanceof com.sunclient.ui.SunScreen vs && vs.inMenu() || Minecraft.getInstance().screen instanceof HudEditorScreen || Minecraft.getInstance().screen instanceof com.sunclient.ui.OrbitScreen) return;   // it would show through the panel
            if (!Modules.CROSSHAIR.on() || !HudRenderer.crosshairVisible()) vanilla.render(g, delta);
            else if (!Modules.CROSSHAIR.draw(g)) vanilla.render(g, delta);
        });
        HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, ResourceLocation.fromNamespaceAndPath("sunclient", "waypoints"), (g, delta) -> {
            if (Modules.WAYPOINTS.on() && !(Minecraft.getInstance().screen instanceof HudEditorScreen)) Modules.WAYPOINTS.draw(g);
            Modules.TEAM_VIEW.draw(g);
            Modules.SKYBEAT.draw(g);
            com.sunclient.hooks.AfterglowToast.draw(g);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, vanilla -> (g, delta) -> {
            com.sunclient.module.mods.Extras.BossBar b = Modules.BOSS_BAR;
            if (!b.on()) { vanilla.render(g, delta); return; }
            if (b.hide.on()) return;
            float s = b.size.get().floatValue() / 100f;
            g.pose().pushMatrix();
            g.pose().translate(g.guiWidth() / 2f * (1 - s), b.offset.get().floatValue());
            g.pose().scale(s, s);
            vanilla.render(g, delta);
            g.pose().popMatrix();
        });
        HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, vanilla -> (g, delta) -> {
            if (!Modules.SCOREBOARD.replacesVanilla()) vanilla.render(g, delta);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.STATUS_EFFECTS, vanilla -> (g, delta) -> {
            if (!Modules.POTIONS.hidesVanilla()) vanilla.render(g, delta);
        });

        ClientTickEvents.END_CLIENT_TICK.register(SunClient::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> Config.save());
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, sw, sh) ->
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, h, v) -> !Modules.SCROLL_TOOLTIPS.scroll(v)));
        ClientLifecycleEvents.CLIENT_STARTED.register(AutoTest::started);
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> { Modules.MENU_BLUR.apply(); if (Modules.GLINT.on()) com.sunclient.hooks.GlintTint.apply(); });
        ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> { Stats.reset(); Stats.joinedAt = System.currentTimeMillis(); });
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) { Modules.AUTO_GG.onMessage(msg.getString()); Modules.CHAT_CHANNELS.onMessage(msg.getString()); com.sunclient.module.mods.SunCoach.onChat(msg.getString()); } });
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> { Modules.AUTO_GG.onMessage(msg.getString()); Modules.CHAT_CHANNELS.onMessage(msg.getString()); com.sunclient.module.mods.SunCoach.onChat(msg.getString()); });
        // Sol AI: /sol and /coach open its window; your attacks go to its match recorder
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> !com.sunclient.module.mods.SunCoach.onCommand(cmd) && !com.sunclient.hooks.PartyCommand.onCommand(cmd));
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide()) com.sunclient.module.mods.SunCoach.onAttack(entity);
            return net.minecraft.world.InteractionResult.PASS;
        });

        // SunNet party invites: drawn over every menu and clickable there
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> com.sunclient.ui.InvitePopup.INSTANCE.draw(g, s.width, s.height, mx, my));
            net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !(e.button() == 0 && com.sunclient.ui.InvitePopup.INSTANCE.click()));
            if (com.sunclient.ui.Radial.applies(screen)) {
                if (screen instanceof net.minecraft.client.gui.screens.options.VideoSettingsScreen && com.sunclient.config.ClientSettings.get().sunVideo
                        && net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen).stream().noneMatch(b -> b.getMessage().getString().startsWith("Quality Presets")))     // still there after a resize
                    net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen).add(Button.builder(Component.literal("Quality Presets..."),
                            b -> mc.setScreen(com.sunclient.ui.VideoScreen.presetsFrom(screen))).bounds(w / 2 - 155, 4, 150, 20).build());
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
                    if (e.button() == 0 && !com.sunclient.ui.InvitePopup.INSTANCE.click()) com.sunclient.ui.Radial.press(s, e);
                    return false;
                });
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> { com.sunclient.ui.Radial.letGo(); return true; });
                net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> com.sunclient.ui.Radial.key(s, e.key()));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, sx, sy) -> { com.sunclient.ui.Radial.wheel(s, sy); return false; });
            }
            if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> com.sunclient.ui.ChatExtras.draw(s, g, mx, my));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !(e.button() == 0 && com.sunclient.ui.ChatExtras.click(s, e.x(), e.y())));
            }
            // the ☀ by your inventory
            if (com.sunclient.ui.InventoryButton.applies(screen) || screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                    || screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> com.sunclient.ui.InventoryButton.draw(s, g, mx, my));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !(e.button() == 0 && com.sunclient.ui.InventoryButton.click(s, e.x(), e.y())));
            }
        });

        // Pause menu: Solar Mods and Edit HUD in a row right above "Save and Quit to Title" (which moves down a row)
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof PauseScreen)) return;
            java.util.List<net.minecraft.client.gui.components.AbstractWidget> list = net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen);
            net.minecraft.client.gui.components.AbstractWidget quit = null;
            for (net.minecraft.client.gui.components.AbstractWidget b : list) {
                if (b.getWidth() < 150) continue;                    // the wide buttons only (not the icon row)
                if (quit == null || b.getY() > quit.getY()) quit = b;  // the lowest one: Save and Quit / Disconnect
            }
            int bw = 98, y = quit != null ? quit.getY() : h / 4 + 8 + 24 * 5 + 4;
            if (quit != null) quit.setY(Math.min(y + 24, h - 24));
            list.add(Button.builder(Component.literal("☀ Solar Mods"),
                    b -> mc.setScreen(new ModMenuScreen(new HudEditorScreen(screen)))).bounds(w / 2 - 102, y, bw, 20).build());
            list.add(Button.builder(Component.literal("Edit HUD"),
                    b -> mc.setScreen(new HudEditorScreen(screen))).bounds(w / 2 + 4, y, bw, 20).build());
        });
        LOG.info("Sun Client {} loaded with {} Solar mods", VERSION, Modules.all().size());
    }

    private static void tick(Minecraft mc) {
        com.sunclient.hooks.Chords.tick(mc);
        while (MINIGAMES.consumeClick()) if (mc.screen == null) mc.setScreen(new com.sunclient.ui.MinigamesScreen(null));
        while (EMOTES.consumeClick()) if (mc.screen == null && mc.player != null) mc.setScreen(new com.sunclient.ui.EmoteWheel());
        com.sunclient.emote.Emotes.tick();
        com.sunclient.emote.EmoteSync.tick();
        Theme.pollAuto();
        while (MENU.consumeClick()) if (mc.screen == null) mc.setScreen(com.sunclient.ui.SolarMenu.start());   // the sun first; it opens Solar Mods
        while (SOL_AI.consumeClick()) if (mc.screen == null && Modules.SOL_AI.on()) mc.setScreen(new com.sunclient.ui.SolAIScreen(null));
        com.sunclient.util.Afterglow.testTick();
        while (AFTERGLOW_RECORD.consumeClick()) com.sunclient.util.Afterglow.toggleRecording();
        while (AFTERGLOW_SAVE.consumeClick()) com.sunclient.util.Afterglow.saveShadow();
        while (REWIND.consumeClick()) if (mc.screen == null) Modules.REWIND.open();
        while (SUNDIAL.consumeClick()) Modules.SUNDIAL.sort();
        while (WAYPOINT.consumeClick()) if (mc.screen == null && Modules.WAYPOINTS.on()) Modules.WAYPOINTS.addHere();
        while (HUD_EDITOR.consumeClick()) if (mc.screen == null) mc.setScreen(new HudEditorScreen(null));
        if (mc.player != null) for (Module m : Modules.all()) if (m.on()) { try { m.tick(); } catch (RuntimeException | LinkageError x) { Modules.failed(m, x); } }
        com.sunclient.hooks.RetinaSwitch.tick(mc);
        com.sunclient.hooks.SunNetGame.tick(mc);
        com.sunclient.cosmetic.Pets.tick();
        com.sunclient.hooks.BackgroundMute.tick(mc);
        com.sunclient.ui.InvitePopup.INSTANCE.tick(mc);
        Config.tick();
        AutoTest.tick(mc);
        if (ClientSettings.get().fpsInTitle && mc.getWindow() != null && mc.player != null && mc.level != null && mc.level.getGameTime() % 20 == 0) {
            mc.getWindow().setTitle("Sun Client " + VERSION + "  ·  " + mc.getFps() + " FPS");
        }
    }
}
