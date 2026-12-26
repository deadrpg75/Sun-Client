package com.sunclient.util;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

/** With the Esc menu set to "Minecraft": a resource pack that brings its own buttons gets to show them. */
public final class PackButtons {
    private PackButtons() {}

    private static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
    private static long checked;
    private static boolean own;

    public static boolean on() {
        if (ClientSettings.get().radialPause) return false;
        long now = System.currentTimeMillis();
        if (now - checked > 1000) {
            checked = now;
            own = false;
            try {
                IResource r = Minecraft.getMinecraft().getResourceManager().getResource(WIDGETS);
                String pack = r.getResourcePackName();
                own = pack != null && !pack.equals("Default");
                r.getInputStream().close();
            } catch (Exception ignored) {}
        }
        return own;
    }
}
