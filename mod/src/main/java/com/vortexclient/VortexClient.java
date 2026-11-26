package com.vortexclient;

import com.vortexclient.config.Config;
import com.vortexclient.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

import java.io.File;

@Mod(modid = VortexClient.MODID, name = VortexClient.NAME, version = VortexClient.VERSION,
        acceptedMinecraftVersions = "[1.8.9]")
public class VortexClient {
    static {
        // The Vortex font renderer uses AWT only to rasterise glyphs. Headless keeps AWT from starting
        // its macOS toolkit, which would fight LWJGL for the main thread.
        if (System.getProperty("java.awt.headless") == null) System.setProperty("java.awt.headless", "true");
    }

    public static final String MODID = "sunclient";
    public static final String NAME = "Sun Client";
    public static final String VERSION = "0.4.0";
    public static final Logger LOG = LogManager.getLogger(NAME);

    public static final KeyBinding OPEN_MENU = new KeyBinding("Open mod menu", Keyboard.KEY_RSHIFT, NAME);
    public static final KeyBinding ZOOM = new KeyBinding("Zoom", Keyboard.KEY_C, NAME);
    public static final KeyBinding MUSIC_PLAY = new KeyBinding("Music: play / pause", Keyboard.KEY_NONE, NAME);
    public static final KeyBinding MUSIC_NEXT = new KeyBinding("Music: next song", Keyboard.KEY_NONE, NAME);
    public static final KeyBinding MUSIC_PREV = new KeyBinding("Music: previous song", Keyboard.KEY_NONE, NAME);
    public static final KeyBinding AFTERGLOW_RECORD = new KeyBinding("Afterglow: start / stop recording", Keyboard.KEY_F9, NAME);
    public static final KeyBinding AFTERGLOW_SAVE = new KeyBinding("Afterglow: save the last seconds", Keyboard.KEY_F10, NAME);
    public static final KeyBinding MINIGAMES = new KeyBinding("Minigames", Keyboard.KEY_G, NAME);
    public static final KeyBinding EMOTES = new KeyBinding("Emote wheel (hold)", Keyboard.KEY_B, NAME);
    public static final KeyBinding INVENTORY_HUD = new KeyBinding("Inventory HUD: show / hide", Keyboard.KEY_I, NAME);
    public static final KeyBinding SORT_HOTBAR = new KeyBinding("Sundial: sort hotbar (inventory open)", Keyboard.KEY_NONE, NAME);

    public static ModuleManager modules;
    public static Config config;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ClientRegistry.registerKeyBinding(OPEN_MENU);
        ClientRegistry.registerKeyBinding(ZOOM);
        ClientRegistry.registerKeyBinding(MUSIC_PLAY);
        ClientRegistry.registerKeyBinding(SORT_HOTBAR);
        ClientRegistry.registerKeyBinding(INVENTORY_HUD);
        ClientRegistry.registerKeyBinding(EMOTES);
        ClientRegistry.registerKeyBinding(MINIGAMES);
        ClientRegistry.registerKeyBinding(AFTERGLOW_RECORD);
        ClientRegistry.registerKeyBinding(AFTERGLOW_SAVE);
        ClientRegistry.registerKeyBinding(MUSIC_NEXT);
        ClientRegistry.registerKeyBinding(MUSIC_PREV);

        com.vortexclient.gui.Theme.applySaved();
        modules = new ModuleManager();
        config = new Config(new File(Minecraft.getMinecraft().mcDataDir, "config/vortex.json"));
        config.load(modules);

        for (net.minecraft.client.renderer.entity.RenderPlayer rp : Minecraft.getMinecraft().getRenderManager().getSkinMap().values())
            rp.addLayer(new com.vortexclient.gui.lobby.LayerWings(rp));
        ClientEvents events = new ClientEvents();
        MinecraftForge.EVENT_BUS.register(events);
        // On 1.8.9 tick/input events may live on the FML bus; registering twice is ignored if they are the same bus.
        FMLCommonHandler.instance().bus().register(events);
        com.vortexclient.util.MacActivity.begin();
        // offer crosshairs from resource packs for the Vortex library (checked after every resource reload)
        net.minecraft.client.resources.IResourceManager rm = Minecraft.getMinecraft().getResourceManager();
        if (rm instanceof net.minecraft.client.resources.IReloadableResourceManager) {
            com.vortexclient.util.PackCrosshair pc = new com.vortexclient.util.PackCrosshair();
            ((net.minecraft.client.resources.IReloadableResourceManager) rm).registerReloadListener(pc);
            pc.onResourceManagerReload(rm);           // the packs that are already loaded
        }
        if (com.vortexclient.util.Bench.enabled()) FMLCommonHandler.instance().bus().register(new com.vortexclient.util.Bench());
        if (com.vortexclient.util.AutoShot.enabled()) {
            com.vortexclient.util.AutoShot shot = new com.vortexclient.util.AutoShot();
            FMLCommonHandler.instance().bus().register(shot);
        }

        String label = System.getProperty("vortex.label", "").replace('_', ' ');
        Display.setTitle(NAME + " " + VERSION + " | 1.8.9" + (label.isEmpty() ? "" : " | " + label));
        LOG.info("{} {} loaded with {} modules", NAME, VERSION, modules.all().size());
    }
}
