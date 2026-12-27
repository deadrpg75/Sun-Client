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
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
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
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sun Client for Minecraft 1.21.11 (Fabric). */
public final class SunClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Sun Client");
    public static final String VERSION = "0.5.0";

    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("sunclient", "main"));
    public static KeyMapping MENU, ZOOM, HUD_EDITOR, INVITE_ACCEPT, INVITE_REJECT, WAYPOINT, SOL_AI, SUNDIAL, AFTERGLOW_RECORD, AFTERGLOW_SAVE, REWIND, MINIGAMES, EMOTES;

    @Override
    public void onInitializeClient() {
        Modules.init();
        if (System.getProperty("java.awt.headless") == null) System.setProperty("java.awt.headless", "true");
        Config.load();
        Theme.applySaved();

        MENU = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_RSHIFT, CATEGORY));
        ZOOM = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.zoom", InputConstants.Type.KEYBOARD, InputConstants.KEY_C, CATEGORY));
        HUD_EDITOR = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.hud", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
        INVITE_ACCEPT = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.invite_accept", InputConstants.Type.KEYBOARD, InputConstants.KEY_Y, CATEGORY));
        INVITE_REJECT = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.invite_reject", InputConstants.Type.KEYBOARD, InputConstants.KEY_N, CATEGORY));
        WAYPOINT = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.waypoint", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, CATEGORY));
        AFTERGLOW_RECORD = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.afterglow_record", InputConstants.Type.KEYBOARD, InputConstants.KEY_F9, CATEGORY));
        AFTERGLOW_SAVE = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.afterglow_save", InputConstants.Type.KEYBOARD, InputConstants.KEY_F10, CATEGORY));
        REWIND = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.rewind", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, CATEGORY));
        MINIGAMES = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.minigames", InputConstants.Type.KEYBOARD, InputConstants.KEY_M, CATEGORY));
        EMOTES = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.emotes", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, CATEGORY));
        SUNDIAL = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.sundial", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
        SOL_AI = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sunclient.sol_ai", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, CATEGORY));
        com.sunclient.hooks.SunNetGame.start();

        HudElementRegistry.attachElementAfter(VanillaHudElements.SUBTITLES, Identifier.fromNamespaceAndPath("sunclient", "hud"), HudRenderer::render);
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> g -> {
            if (Minecraft.getInstance().gui.screen() instanceof com.sunclient.ui.SunScreen vs && vs.inMenu() || Minecraft.getInstance().gui.screen() instanceof HudEditorScreen || Minecraft.getInstance().gui.screen() instanceof com.sunclient.ui.OrbitScreen) return;   // it would show through the panel
            if (!Modules.CROSSHAIR.on() || !HudRenderer.crosshairVisible()) vanilla.extractRenderState(g);
            else if (!Modules.CROSSHAIR.draw(g)) vanilla.extractRenderState(g);
        });
        HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath("sunclient", "waypoints"), g -> {
            if (Modules.WAYPOINTS.on() && !(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen)) Modules.WAYPOINTS.draw(g);
            Modules.TEAM_VIEW.draw(g);
            Modules.SKYBEAT.draw(g);
            com.sunclient.hooks.AfterglowToast.draw(g);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, vanilla -> g -> {
            com.sunclient.module.mods.Extras.BossBar b = Modules.BOSS_BAR;
            if (!b.on()) { vanilla.extractRenderState(g); return; }
            if (b.hide.on()) return;
            float s = b.size.get().floatValue() / 100f;
            g.pose().pushMatrix();
            g.pose().translate(g.guiWidth() / 2f * (1 - s), b.offset.get().floatValue());
            g.pose().scale(s, s);
            vanilla.extractRenderState(g);
            g.pose().popMatrix();
        });
        HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, vanilla -> g -> {
            if (!Modules.SCOREBOARD.replacesVanilla()) vanilla.extractRenderState(g);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, vanilla -> g -> {
            if (!Modules.POTIONS.hidesVanilla()) vanilla.extractRenderState(g);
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
            ScreenEvents.afterExtract(screen).register((s, g) -> com.sunclient.ui.InvitePopup.INSTANCE.draw(g, s.width, s.height, g.mouseX(), g.mouseY()));
            net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !(com.sunclient.ui.Mouse.button(e.button()) == 0 && com.sunclient.ui.InvitePopup.INSTANCE.click()));
            if (com.sunclient.ui.Radial.applies(screen)) {
                if (screen instanceof net.minecraft.client.gui.screens.options.VideoSettingsScreen && com.sunclient.config.ClientSettings.get().sunVideo
                        && net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen).stream().noneMatch(b -> b.getMessage().getString().startsWith("Quality Presets")))     // still there after a resize
                    net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen).add(Button.builder(Component.literal("Quality Presets..."),
                            b -> mc.gui.setScreen(com.sunclient.ui.VideoScreen.presetsFrom(screen))).bounds(w / 2 - 155, 4, 150, 20).build());
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
                    if (com.sunclient.ui.Mouse.button(e.button()) == 0 && !com.sunclient.ui.InvitePopup.INSTANCE.click()) com.sunclient.ui.Radial.press(s, e);
                    return false;
                });
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> { com.sunclient.ui.Radial.letGo(); return true; });
                net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> com.sunclient.ui.Radial.key(s, e.key()));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, sx, sy) -> { com.sunclient.ui.Radial.wheel(s, sy); return false; });
            }
            if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
                ScreenEvents.afterExtract(screen).register((s, g) -> com.sunclient.ui.ChatExtras.draw(s, g, g.mouseX(), g.mouseY()));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !(com.sunclient.ui.Mouse.button(e.button()) == 0 && com.sunclient.ui.ChatExtras.click(s, e.x(), e.y())));
            }
            // the sun by your inventory
            if (com.sunclient.ui.InventoryButton.applies(screen) || screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                    || screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
                ScreenEvents.afterExtract(screen).register((s, g) -> com.sunclient.ui.InventoryButton.draw(s, g, g.mouseX(), g.mouseY()));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !(com.sunclient.ui.Mouse.button(e.button()) == 0 && com.sunclient.ui.InventoryButton.click(s, e.x(), e.y())));
            }
        });

        // Pause menu: Solar Mods and Edit HUD in a row right above "Save and Quit to Title" (which moves down a row)
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof PauseScreen)) return;
            java.util.List<net.minecraft.client.gui.components.AbstractWidget> list = net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen);
            net.minecraft.client.gui.components.AbstractWidget quit = null;
            for (net.minecraft.client.gui.components.AbstractWidget b : list) {
                if (b.getWidth() < 150) continue;                    // the wide buttons only (not the icon row)
                if (quit == null || b.getY() > quit.getY()) quit = b;  // the lowest one: Save and Quit / Disconnect
            }
            int bw = 98, y = quit != null ? quit.getY() : h / 4 + 8 + 24 * 5 + 4;
            if (quit != null) quit.setY(Math.min(y + 24, h - 24));
            list.add(Button.builder(Component.literal("☀ Solar Mods"),
                    b -> mc.gui.setScreen(new ModMenuScreen(new HudEditorScreen(screen)))).bounds(w / 2 - 102, y, bw, 20).build());
            list.add(Button.builder(Component.literal("Edit HUD"),
                    b -> mc.gui.setScreen(new HudEditorScreen(screen))).bounds(w / 2 + 4, y, bw, 20).build());
        });
        LOG.info("Sun Client {} loaded with {} Solar mods", VERSION, Modules.all().size());
    }

    private static net.minecraft.client.gui.screens.Screen typingIn;

    /** 26.x sends typed letters only while something asks for them (its own text boxes do): our screens with a search or text field must too. */
    private static void textInput(Minecraft mc) {
        net.minecraft.client.gui.screens.Screen now = mc.gui.screen() instanceof com.sunclient.ui.SunScreen s ? s : null;
        if (now == typingIn) return;
        if (now != null) mc.textInputManager().startTextInput(SunClient.class); else mc.textInputManager().stopTextInput(SunClient.class);
        typingIn = now;
    }

    private static void tick(Minecraft mc) {
        textInput(mc);
        com.sunclient.hooks.Chords.tick(mc);
        while (MINIGAMES.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new com.sunclient.ui.MinigamesScreen(null));
        while (EMOTES.consumeClick()) if (mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new com.sunclient.ui.EmoteWheel());
        com.sunclient.emote.Emotes.tick();
        com.sunclient.emote.EmoteSync.tick();
        Theme.pollAuto();
        while (MENU.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(com.sunclient.ui.SolarMenu.start());   // the sun first; it opens Solar Mods
        while (SOL_AI.consumeClick()) if (mc.gui.screen() == null && Modules.SOL_AI.on()) mc.gui.setScreen(new com.sunclient.ui.SolAIScreen(null));
        com.sunclient.util.Afterglow.testTick();
        while (AFTERGLOW_RECORD.consumeClick()) com.sunclient.util.Afterglow.toggleRecording();
        while (AFTERGLOW_SAVE.consumeClick()) com.sunclient.util.Afterglow.saveShadow();
        while (REWIND.consumeClick()) if (mc.gui.screen() == null) Modules.REWIND.open();
        while (SUNDIAL.consumeClick()) Modules.SUNDIAL.sort();
        while (WAYPOINT.consumeClick()) if (mc.gui.screen() == null && Modules.WAYPOINTS.on()) Modules.WAYPOINTS.addHere();
        while (HUD_EDITOR.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new HudEditorScreen(null));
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
