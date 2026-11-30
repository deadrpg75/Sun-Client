package com.sunclient.util;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Your skin. Offline accounts have none, so Sun Client looks up the account named in the launcher's "Skin from"
 * setting (-Dsun.skin) or your username on Mojang's API, and shows that skin on the title screen and on you.
 */
public final class Skins {
    private Skins() {}

    private static volatile Supplier<PlayerSkin> mine;
    private static boolean started;

    public static PlayerSkin mine() {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            started = true;
            String name = System.getProperty("sun.skin");
            if (name == null || name.isEmpty()) name = mc.getUser().getName();
            final String lookup = name;
            Thread t = new Thread(() -> {
                try {
                    Optional<GameProfile> p = mc.services().profileResolver().fetchByName(lookup);
                    p.ifPresent(profile -> mc.execute(() -> mine = mc.getSkinManager().createLookup(profile, false)));
                } catch (Throwable ignored) {}
            }, "Sun Client skin");
            t.setDaemon(true);
            t.start();
        }
        Supplier<PlayerSkin> s = mine;
        return s != null ? s.get() : DefaultPlayerSkin.get(mc.getGameProfile());
    }

    /** The borrowed skin once it has loaded, else null (then the game's own skin is used). */
    public static PlayerSkin borrowed() {
        Supplier<PlayerSkin> s = mine;
        if (s == null) { mine(); return null; }
        return s.get();
    }
}
