package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

/** The three setups of the Solar Mods preset bar (1.8.9's Presets): video settings in one click. */
public final class Setups {
    private Setups() {}

    public static final String[] ALL = {"Max FPS", "Balanced", "Max quality"};

    /** Applies a setup; returns a note for the screen or null. */
    public static String apply(String name) {
        Options o = Minecraft.getInstance().options;
        ClientSettings s = ClientSettings.get();
        switch (name) {
            case "Balanced":
                o.graphicsPreset().set(GraphicsPreset.CUSTOM);
                o.renderDistance().set(12); o.simulationDistance().set(8);
                o.ambientOcclusion().set(true); o.cloudStatus().set(CloudStatus.FAST); o.particles().set(ParticleStatus.ALL);
                o.mipmapLevels().set(2); o.entityShadows().set(true); o.biomeBlendRadius().set(1);
                s.impactView = "balanced";
                s.retina = true;
                s.lowResWorld = true;
                break;
            case "Max quality":
                o.graphicsPreset().set(GraphicsPreset.FANCY);
                o.renderDistance().set(16);
                s.impactView = "quality";
                s.retina = true;
                s.lowResWorld = false;
                break;
            default:
                o.graphicsPreset().set(GraphicsPreset.CUSTOM);
                o.renderDistance().set(8); o.simulationDistance().set(5);
                o.ambientOcclusion().set(false); o.cloudStatus().set(CloudStatus.OFF); o.particles().set(ParticleStatus.DECREASED);
                o.mipmapLevels().set(4); o.entityShadows().set(false); o.biomeBlendRadius().set(0);
                o.enableVsync().set(false); o.framerateLimit().set(260);
                s.impactView = "fps";
                if (com.sunclient.hooks.RetinaSwitch.mac()) s.retina = false;
        }
        o.save();
        s.preset = name;
        s.persist();
        Minecraft.getInstance().levelExtractor.allChanged();
        return "Max quality".equals(name) && !s.retina ? "Turn on Retina in Solar Settings for the sharpest picture" : null;
    }
}
