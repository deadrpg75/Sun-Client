package com.vortexclient.fabric;

import com.vortexclient.VortexClient;
import com.vortexclient.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

/**
 * Sun Client on Legacy Fabric. Started from MixinFabricMinecraft in Minecraft.startGame right before the first
 * screen opens, where Forge sends its init event: textures, renderers and options all exist by then.
 */
public final class FabricEntry {
    private static boolean started;

    private FabricEntry() {}

    public static void start() {
        if (started) return;
        started = true;
        Platform.set(new FabricPlatform());
        new VortexClient().init();
        // our keys were added after options.txt was read: read it again so their saved keys apply
        Minecraft mc = Minecraft.getMinecraft();
        mc.gameSettings.loadOptions();
        KeyBinding.resetKeyBindingArrayAndHash();
    }
}
