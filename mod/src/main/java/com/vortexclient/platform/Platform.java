package com.vortexclient.platform;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;

import java.util.List;

/**
 * What differs between the mod loaders Sun Client runs on (Forge, Legacy Fabric): key registration and the list
 * of loaded mods. Each loader's entry point sets one before calling VortexClient.init().
 */
public abstract class Platform {
    private static Platform current;

    public static Platform get() { return current; }
    public static void set(Platform p) { current = p; }

    /** "Forge" / "Legacy Fabric". */
    public abstract String name();

    /** Adds a key binding to Minecraft's Controls (and options.txt). */
    public abstract void registerKey(KeyBinding key);

    /** Every loaded mod, for the Mods screen. */
    public abstract List<ModInfo> mods();

    public interface ConfigFactory { GuiScreen create(GuiScreen parent) throws Exception; }

    public static final class ModInfo {
        public final String id, name, version, description, authors;
        /** Opens the mod's own settings screen; null if it has none. */
        public final ConfigFactory config;

        public ModInfo(String id, String name, String version, String description, String authors, ConfigFactory config) {
            this.id = id; this.name = name; this.version = version; this.description = description; this.authors = authors; this.config = config;
        }
    }
}
