package com.sunclient.util;

import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.config.ClientSettings;
import com.sunclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerSkin;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * Sun Client cosmetics on 1.21.11: the capes (painted like 1.8.9's), the ☀ next to every Sun Client player's name tag
 * and your look published through SunNet (mc/{name}), so other signed-in Sun Client players see them.
 */
public final class Cosmetics {
    private Cosmetics() {}

    /** Capes you can wear: "none" plus every owned cape of the catalog, as {id, name, top colour, bottom colour}. */
    public static java.util.List<String[]> capes() {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        out.add(new String[]{"none", "No cape", "", ""});
        for (com.sunclient.cosmetic.Cosmetic c : com.sunclient.cosmetic.Catalog.of(com.sunclient.cosmetic.Slot.CAPE))
            if (com.sunclient.cosmetic.Catalog.owned(c)) out.add(new String[]{c.id, c.name, String.format("%06X", c.c(0) & 0xFFFFFF), String.format("%06X", c.c(1) & 0xFFFFFF)});
        return out;
    }

    public static final String[] ICON_COLORS = {"Gold", "Coral", "White", "Sky", "Blossom", "Mint"};
    private static final int[] ICON_RGB = {0xFFFFC44D, 0xFFFF7A5A, 0xFFFFFFFF, 0xFF7FB8FF, 0xFFFF9EC8, 0xFF6FE3A8};
    public static final String[] INV_SPOTS = {"Above", "Below", "Left", "Right", "Off"};

    public static int iconColor(String name) {
        for (int i = 0; i < ICON_COLORS.length; i++) if (ICON_COLORS[i].equals(name)) return ICON_RGB[i];
        return ICON_RGB[0];
    }

    public static String capeName(String id) {
        com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(com.sunclient.cosmetic.Slot.CAPE, id);
        return c == null ? "No cape" : c.name;
    }

    // ------------------------------------------------------------------ name tag icon

    /** The ☀ glyph lives in a tiny bitmap font (assets/sunclient/font/icons.json) so it sits in the name tag itself. */
    private static final FontDescription ICON_FONT = new FontDescription.Resource(ResourceLocation.fromNamespaceAndPath("sunclient", "icons"));

    /** The look a player shows: yours from your settings, anyone else's from SunNet; null if they aren't Sun Client. */
    public static SunNet.Look look(String mcName) {
        Minecraft mc = Minecraft.getInstance();
        if (mcName == null) return null;
        if (mc.getUser() != null && mcName.equalsIgnoreCase(mc.getUser().getName())) return mine();
        SunNet n = SunNet.current();
        return n == null ? null : n.look(mcName);
    }

    public static SunNet.Look mine() {
        ClientSettings s = ClientSettings.get();
        SunNet.Look l = new SunNet.Look();
        l.uid = "me";
        l.cape = com.sunclient.cosmetic.Catalog.cape();
        l.icon = s.nametagIcon;
        l.color = iconColor(s.iconColor);
        l.fit = com.sunclient.cosmetic.Catalog.SOON ? "" : s.outfit;
        return l;
    }

    /** The name tag with the ☀ in front, or the tag itself when that player has no icon. */
    public static Component nameTag(String mcName, Component tag) {
        if (tag == null) return null;
        Minecraft mc = Minecraft.getInstance();
        boolean me = mc.getUser() != null && mcName.equalsIgnoreCase(mc.getUser().getName());
        if (!me && !ClientSettings.get().othersIcons) return tag;
        SunNet.Look l = look(mcName);
        if (l == null || !l.icon) return tag;
        MutableComponent icon = Component.literal("").withStyle(Style.EMPTY.withFont(ICON_FONT).withColor(l.color & 0xFFFFFF));
        return Component.empty().append(icon).append(Component.literal(" ")).append(tag);
    }

    /** Tab list: names without the sun move over by its width, so every name starts at the same place. */
    public static Component tabName(String mcName, Component name) {
        Component c = nameTag(mcName, name);
        ClientSettings s = ClientSettings.get();
        if (c != name || name == null || !(s.othersIcons || s.nametagIcon)) return c;
        return Component.empty().append(Component.literal("\ue001").withStyle(Style.EMPTY.withFont(ICON_FONT))).append(Component.literal(" ")).append(name);
    }

    // ------------------------------------------------------------------ capes


    /** The skin with the player's Sun Client cape added, or the skin itself. */
    public static PlayerSkin withCape(String mcName, PlayerSkin skin) {
        if (skin == null) return null;
        Minecraft mc = Minecraft.getInstance();
        boolean me = mc.getUser() != null && mcName.equalsIgnoreCase(mc.getUser().getName());
        if (!me && !ClientSettings.get().othersCapes) return skin;
        if (skin.cape() != null && !me) return skin;              // a real Minecraft cape wins for other players
        SunNet.Look l = look(mcName);
        if (l == null) return skin;
        final ResourceLocation id = capeTexture(l.cape);
        if (id == null) return skin;
        ClientAsset.Texture tex = new ClientAsset.Texture() {
            public ResourceLocation id() { return id; }
            public ResourceLocation texturePath() { return id; }
        };
        return new PlayerSkin(skin.body(), tex, tex, skin.model(), skin.secure());
    }

    /** The cape's 4K texture (design on the outside of the cape), or null for no cape. */
    public static ResourceLocation capeTexture(String cape) {
        if (cape == null || cape.equals("none") || com.sunclient.cosmetic.Catalog.SOON) return null;
        com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(com.sunclient.cosmetic.Slot.CAPE, cape);
        if (c == null) return null;
        return com.sunclient.cosmetic.HiTex.location("cape_" + c.id, com.sunclient.cosmetic.CapeArt.W, com.sunclient.cosmetic.CapeArt.H,
                com.sunclient.cosmetic.CapeArt.painter(c));
    }


    /** The outfit another player shows (their SunNet look; respects "Their capes"), or null. */
    public static com.sunclient.cosmetic.Fit fitOf(String mcName) {
        if (!ClientSettings.get().othersCapes) return null;
        SunNet.Look l = look(mcName);
        return l == null || l.fit == null || l.fit.isEmpty() ? null : com.sunclient.cosmetic.Fit.parse(l.fit);
    }

    /** What SunNetGame publishes; a change re-publishes. */
    public static String lookKey() {
        ClientSettings s = ClientSettings.get();
        return s.cape + "|" + s.nametagIcon + "|" + s.iconColor + "|" + s.outfit;
    }
}
