package com.sunclient.fabric;

import com.sunclient.SunClient;
import com.sunclient.platform.Platform;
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
        new SunClient().init();
        // our keys were added after options.txt was read: read it again so their saved keys apply
        Minecraft mc = Minecraft.getMinecraft();
        mc.gameSettings.loadOptions();
        KeyBinding.resetKeyBindingArrayAndHash();
        // Solar Core: background log writing follows its switch
        com.sunclient.module.mods.SolarCore.loggingChanged = new Runnable() {
            public void run() { com.sunclient.fabric.perf.AsyncLog.set(com.sunclient.module.mods.SolarCore.logging()); }
        };
        com.sunclient.fabric.perf.AsyncLog.set(com.sunclient.module.mods.SolarCore.logging());
    }
}
