package com.sunclient;

import com.sunclient.config.Config;
import com.sunclient.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import com.sunclient.event.EventBus;
import com.sunclient.platform.Platform;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

import java.io.File;

/** Sun Client for 1.8.9. Started by the loader's entry point (ForgeEntry, FabricEntry) after it set the Platform. */
public class SunClient {
    static {
        // The Sun font renderer uses AWT only to rasterise glyphs. Headless keeps AWT from starting
        // its macOS toolkit, which would fight LWJGL for the main thread.
        if (System.getProperty("java.awt.headless") == null) System.setProperty("java.awt.headless", "true");
    }

    public static final String MODID = "sunclient";
    public static final String NAME = "Sun Client";
    public static final String VERSION = "0.4.0";
    public static final Logger LOG = LogManager.getLogger(NAME);

    // no colons in these names: Minecraft splits the lines of options.txt at every one and never finds the key again
    public static final KeyBinding OPEN_MENU = new KeyBinding("Open mod menu", Keyboard.KEY_RSHIFT, NAME);
    public static final KeyBinding ZOOM = new KeyBinding("Zoom", Keyboard.KEY_C, NAME);
    public static final KeyBinding MUSIC_PLAY = new KeyBinding("Music - play / pause", Keyboard.KEY_NONE, NAME);
    public static final KeyBinding MUSIC_NEXT = new KeyBinding("Music - next song", Keyboard.KEY_NONE, NAME);
    public static final KeyBinding MUSIC_PREV = new KeyBinding("Music - previous song", Keyboard.KEY_NONE, NAME);
    public static final KeyBinding AFTERGLOW_RECORD = new KeyBinding("Afterglow - start / stop recording", Keyboard.KEY_F9, NAME);
    public static final KeyBinding AFTERGLOW_SAVE = new KeyBinding("Afterglow - save the last seconds", Keyboard.KEY_F10, NAME);
    public static final KeyBinding REWIND = new KeyBinding("Rewind - open replay", Keyboard.KEY_R, NAME);
    public static final KeyBinding MINIGAMES = new KeyBinding("Minigames", Keyboard.KEY_M, NAME);
    public static final KeyBinding EMOTES = new KeyBinding("Emote wheel (hold)", Keyboard.KEY_B, NAME);
    public static final KeyBinding INVENTORY_HUD = new KeyBinding("Inventory HUD - show / hide", Keyboard.KEY_I, NAME);
    public static final KeyBinding INVITE_ACCEPT = new KeyBinding("Party invite - accept", Keyboard.KEY_Y, NAME);
    public static final KeyBinding INVITE_REJECT = new KeyBinding("Party invite - reject", Keyboard.KEY_N, NAME);
    public static final KeyBinding ADD_WAYPOINT = new KeyBinding("Waypoints - add one here", Keyboard.KEY_J, NAME);
    public static final KeyBinding SOL_AI = new KeyBinding("Sol AI - open", Keyboard.KEY_K, NAME);
    public static final KeyBinding SORT_HOTBAR = new KeyBinding("Sundial - sort hotbar (inventory open)", Keyboard.KEY_NONE, NAME);

    public static ModuleManager modules;
    public static Config config;

    public void init() {
        Platform platform = Platform.get();
        keepOldKeys(MUSIC_PLAY, MUSIC_NEXT, MUSIC_PREV, AFTERGLOW_RECORD, AFTERGLOW_SAVE, REWIND, INVENTORY_HUD, INVITE_ACCEPT, INVITE_REJECT, ADD_WAYPOINT, SOL_AI, SORT_HOTBAR);
        platform.registerKey(OPEN_MENU);
        platform.registerKey(ZOOM);
        platform.registerKey(MUSIC_PLAY);
        platform.registerKey(SORT_HOTBAR);
        platform.registerKey(INVENTORY_HUD);
        platform.registerKey(EMOTES);
        platform.registerKey(MINIGAMES);
        platform.registerKey(AFTERGLOW_RECORD);
        platform.registerKey(AFTERGLOW_SAVE);
        platform.registerKey(REWIND);
        platform.registerKey(MUSIC_NEXT);
        platform.registerKey(MUSIC_PREV);
        platform.registerKey(INVITE_ACCEPT);
        platform.registerKey(INVITE_REJECT);
        platform.registerKey(ADD_WAYPOINT);
        platform.registerKey(SOL_AI);

        com.sunclient.gui.Theme.applySaved();
        modules = new ModuleManager();
        migrateOldNames(Minecraft.getMinecraft().mcDataDir);
        config = new Config(new File(Minecraft.getMinecraft().mcDataDir, "config/sun.json"));
        config.load(modules);

        for (java.util.Map.Entry<String, net.minecraft.client.renderer.entity.RenderPlayer> e : ((com.sunclient.mixin.access.AccessorRenderManager) Minecraft.getMinecraft().getRenderManager()).sun$skinMap().entrySet()) {
            e.getValue().addLayer(new com.sunclient.gui.lobby.LayerWings(e.getValue()));
            e.getValue().addLayer(new com.sunclient.cosmetic.LayerCosmetics(e.getValue(), "slim".equals(e.getKey())));
        }
        startSunNet();
        ClientEvents events = new ClientEvents();
        EventBus.register(events);
        EventBus.register(com.sunclient.gui.InvitePopup.INSTANCE);
        EventBus.register(com.sunclient.util.BackgroundMute.INSTANCE);
        EventBus.register(com.sunclient.gui.NameTagIcons.INSTANCE);
        com.sunclient.util.MacActivity.begin();
        // offer crosshairs from resource packs for the Sun library (checked after every resource reload)
        net.minecraft.client.resources.IResourceManager rm = Minecraft.getMinecraft().getResourceManager();
        if (rm instanceof net.minecraft.client.resources.IReloadableResourceManager) {
            com.sunclient.util.PackCrosshair pc = new com.sunclient.util.PackCrosshair();
            ((net.minecraft.client.resources.IReloadableResourceManager) rm).registerReloadListener(pc);
            pc.onResourceManagerReload(rm);           // the packs that are already loaded
        }
        com.sunclient.util.Hardware.capture();       // GL renderer, CPU, RAM -> log + hardware.properties for the launcher
        if (com.sunclient.util.Bench.enabled()) EventBus.register(new com.sunclient.util.Bench());
        if (com.sunclient.util.PerfLog.enabled()) EventBus.register(new com.sunclient.util.PerfLog());
        if (com.sunclient.util.FpsFinder.enabled()) EventBus.register(new com.sunclient.util.FpsFinder());
        if (System.getProperty("sun.openWorld") != null) EventBus.register(new com.sunclient.util.BrowseGame.OpenWorld());
        if (com.sunclient.util.BrowseTest.ON) EventBus.register(new com.sunclient.util.BrowseTest());
        if (Boolean.getBoolean("sun.menutest")) EventBus.register(new com.sunclient.util.MenuTest());
        if (com.sunclient.util.ModSweep.enabled()) EventBus.register(new com.sunclient.util.ModSweep());
        if (com.sunclient.util.AutoShot.enabled()) {
            com.sunclient.util.AutoShot shot = new com.sunclient.util.AutoShot();
            EventBus.register(shot);
        }

        String label = System.getProperty("sun.label", "").replace('_', ' ');
        Display.setTitle(NAME + " " + VERSION + " | 1.8.9" + (label.isEmpty() ? "" : " | " + label));
        LOG.info("{} {} loaded with {} modules", NAME, VERSION, modules.all().size());
    }

    /**
     * SunNet in game: the launcher's signed-in session (shared data folder, -Dsun.data). While you play, the game
     * keeps your status (in game, which server), shows party invites, and publishes your Minecraft name and look.
     */
    private static void startSunNet() {
        try {
            String data = System.getProperty("sun.data");
            final File dir = data != null ? new File(data) : new File(Minecraft.getMinecraft().mcDataDir, "../..").getCanonicalFile();
            final com.sunclient.net.SunNet net = com.sunclient.net.SunNet.get(dir);
            if (!net.configured() || !net.signedIn()) return;
            net.setInGame(true, "");
            net.beatNow();
            net.setNotifier(new com.sunclient.net.SunNet.Notifier() {
                public void notify(final String title, final String body) {
                    final Minecraft mc = Minecraft.getMinecraft();
                    mc.addScheduledTask(new Runnable() { public void run() {
                        if (mc.thePlayer != null) mc.thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText("\u00a76\u2600 Sun Client \u00a7f" + body));
                    } });
                }

                // a corner popup in game; the launcher posts the macOS notification while you're away (Idle)
                public void invite(com.sunclient.net.SunNet.Invite i) { com.sunclient.gui.InvitePopup.INSTANCE.add(i); }
            });
            Thread t = new Thread(new Runnable() {
                String lastServer = "", lastLook = "";
                public void run() {
                    while (true) {
                        try {
                            Minecraft mc = Minecraft.getMinecraft();
                            net.minecraft.client.multiplayer.ServerData sd = mc.getCurrentServerData();
                            String server = mc.theWorld == null ? "" : sd != null ? sd.serverIP : mc.isSingleplayer() ? "singleplayer" : "";
                            if (!server.equals(lastServer)) { lastServer = server; net.setInGame(true, server); net.beatNow(); }
                            com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
                            String skin = com.sunclient.util.SkinManager.wearing();
                            String look = mc.getSession().getUsername() + "|" + skin + "|" + s.pose + "|" + com.sunclient.util.Cosmetics.lookKey();
                            if (!look.equals(lastLook) && net.live()) {
                                lastLook = look;
                                net.publishLook(mc.getSession().getUsername(), skin, s.cape, s.pose, s.nametagIcon, com.sunclient.util.Cosmetics.iconColor(s.iconColor), s.outfit);
                            }
                        } catch (Exception ignored) {}
                        try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
                    }
                }
            }, "sunnet-game");
            t.setDaemon(true);
            t.start();
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() { public void run() { net.setInGame(false, ""); } }));
        } catch (Exception e) {
            LOG.warn("SunNet unavailable: {}", e.toString());
        }
    }

    /** Before v0.6 the client saved config/vortex.json, config/vortex-client.json and config/vortex/: rename them once. */
    public static void migrateOldNames(File dir) {
        String[][] moves = {{"config/vortex.json", "config/sun.json"}, {"config/vortex-client.json", "config/sun-client.json"},
                {"config/vortex", "config/sun"}};
        for (String[] m : moves) {
            File a = new File(dir, m[0]), b = new File(dir, m[1]);
            if (a.exists() && !b.exists()) a.renameTo(b);
        }
    }

    /** Up to 0.8.6 these names had a colon, so Minecraft saved your choice but never read it back: take it over once. */
    private static void keepOldKeys(KeyBinding... keys) {
        File f = new File(Minecraft.getMinecraft().mcDataDir, "options.txt");
        if (!f.isFile()) return;
        java.util.List<String> lines;
        try { lines = java.nio.file.Files.readAllLines(f.toPath(), java.nio.charset.StandardCharsets.UTF_8); }
        catch (java.io.IOException e) { return; }
        for (KeyBinding k : keys) {
            String now = "key_" + k.getKeyDescription() + ":", old = now.replace(" - ", ": "), code = null;
            boolean known = false;
            for (String l : lines) {
                if (l.startsWith(now)) known = true;
                else if (l.startsWith(old)) code = l.substring(old.length()).trim();
            }
            if (known || code == null) continue;
            try { k.setKeyCode(Integer.parseInt(code)); LOG.info("Kept your key for {}", k.getKeyDescription()); } catch (NumberFormatException ignored) {}
        }
        KeyBinding.resetKeyBindingArrayAndHash();
    }
}
