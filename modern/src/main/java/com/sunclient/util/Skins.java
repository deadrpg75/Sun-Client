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

    /** Looks the skin up again (Solar Settings → Skin). "Default" uses the default skin for your name. */
    public static void reload() { started = false; mine = null; }

    public static PlayerSkin mine() {
        if ("Default".equals(com.sunclient.config.ClientSettings.get().skinSource))
            return DefaultPlayerSkin.get(Minecraft.getInstance().getGameProfile());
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

    private static final java.util.Map<String, Supplier<PlayerSkin>> OTHERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Anyone's skin by Minecraft name (looked up once in the background; the default skin until then). */
    public static PlayerSkin of(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (name == null || name.isEmpty()) return mine();
        Supplier<PlayerSkin> s = OTHERS.get(name);
        if (s == null) {
            OTHERS.put(name, () -> DefaultPlayerSkin.get(java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes())));
            Thread t = new Thread(() -> {
                try {
                    mc.services().profileResolver().fetchByName(name)
                            .ifPresent(profile -> mc.execute(() -> OTHERS.put(name, mc.getSkinManager().createLookup(profile, false))));
                } catch (Throwable ignored) {}
            }, "Sun Client skin " + name);
            t.setDaemon(true);
            t.start();
            s = OTHERS.get(name);
        }
        return s.get();
    }

    /** Wears another account's skin ("" = your own). */
    public static void wear(String name) {
        if (name == null || name.isEmpty()) System.clearProperty("sun.skin"); else System.setProperty("sun.skin", name);
        com.sunclient.config.ClientSettings.get().skinSource = "Online";
        com.sunclient.config.ClientSettings.get().persist();
        reload();
    }

    /** The borrowed skin once it has loaded, else null (then the game's own skin is used). */
    public static PlayerSkin borrowed() {
        Supplier<PlayerSkin> s = mine;
        if (s == null) { mine(); return null; }
        return s.get();
    }
}
