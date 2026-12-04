package com.vortexclient.forge;

import com.vortexclient.VortexClient;
import com.vortexclient.platform.Platform;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;

/** Sun Client on Forge: sets the Forge platform, bridges Forge's events to Sun Client's and starts the client. */
@Mod(modid = VortexClient.MODID, name = VortexClient.NAME, version = VortexClient.VERSION, acceptedMinecraftVersions = "[1.8.9]")
public class ForgeEntry {
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        Platform.set(new ForgePlatform());
        ForgeBridge bridge = new ForgeBridge();
        MinecraftForge.EVENT_BUS.register(bridge);
        FMLCommonHandler.instance().bus().register(bridge);     // tick / key events (the same bus on 1.8.9: ignored then)
        new VortexClient().init();
    }
}
