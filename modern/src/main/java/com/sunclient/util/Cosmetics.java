package com.sunclient.util;

import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.config.ClientSettings;
import com.vortexclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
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

    /** id, name, top colour, bottom colour, emblem (same as 1.8.9's Looks.CAPES, without the minigame wings). */
    public static final String[][] CAPES = {
            {"none", "No cape", "", "", "0"},
            {"dawn", "Dawn", "FFD27A", "FF7A5A", "1"},
            {"dusk", "Dusk", "2A2F6E", "8A3FA6", "2"},
            {"horizon", "Horizon", "6FA8E8", "FFB48A", "3"},
            {"blossom", "Blossom", "FFC0D8", "E86A9A", "4"},
            {"solstice", "Solstice", "1A1410", "C8963E", "5"},
    };

    public static final String[] ICON_COLORS = {"Gold", "Coral", "White", "Sky", "Blossom", "Mint"};
    private static final int[] ICON_RGB = {0xFFFFC44D, 0xFFFF7A5A, 0xFFFFFFFF, 0xFF7FB8FF, 0xFFFF9EC8, 0xFF6FE3A8};
    public static final String[] INV_SPOTS = {"Above", "Below", "Left", "Right", "Off"};

    public static int iconColor(String name) {
        for (int i = 0; i < ICON_COLORS.length; i++) if (ICON_COLORS[i].equals(name)) return ICON_RGB[i];
        return ICON_RGB[0];
    }

    public static String capeName(String id) {
        for (String[] c : CAPES) if (c[0].equals(id)) return c[1];
        return "No cape";
    }

    // ------------------------------------------------------------------ name tag icon

    /** The ☀ glyph lives in a tiny bitmap font (assets/sunclient/font/icons.json) so it sits in the name tag itself. */
    private static final FontDescription ICON_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("sunclient", "icons"));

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
        l.cape = s.cape;
        l.icon = s.nametagIcon;
        l.color = iconColor(s.iconColor);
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

    // ------------------------------------------------------------------ capes

    private static final Map<String, Identifier> TEX = new HashMap<>();

    /** The skin with the player's Sun Client cape added, or the skin itself. */
    public static PlayerSkin withCape(String mcName, PlayerSkin skin) {
        if (skin == null) return null;
        Minecraft mc = Minecraft.getInstance();
        boolean me = mc.getUser() != null && mcName.equalsIgnoreCase(mc.getUser().getName());
        if (!me && !ClientSettings.get().othersCapes) return skin;
        if (skin.cape() != null && !me) return skin;              // a real Minecraft cape wins for other players
        SunNet.Look l = look(mcName);
        if (l == null) return skin;
        final Identifier id = capeTexture(l.cape);
        if (id == null) return skin;
        ClientAsset.Texture tex = new ClientAsset.Texture() {
            public Identifier id() { return id; }
            public Identifier texturePath() { return id; }
        };
        return new PlayerSkin(skin.body(), tex, tex, skin.model(), skin.secure());
    }

    public static Identifier capeTexture(String cape) {
        if (cape == null || cape.equals("none")) return null;
        Identifier r = TEX.get(cape);
        if (r != null) return r;
        for (String[] c : CAPES) {
            if (!c[0].equals(cape) || c[2].isEmpty()) continue;
            BufferedImage img = paint(c);
            NativeImage ni = new NativeImage(img.getWidth(), img.getHeight(), true);
            for (int y = 0; y < img.getHeight(); y++)
                for (int x = 0; x < img.getWidth(); x++) ni.setPixel(x, y, img.getRGB(x, y));
            r = Identifier.fromNamespaceAndPath("sunclient", "cape/" + cape);
            Minecraft.getInstance().getTextureManager().register(r, new DynamicTexture(() -> "Sun Client cape " + cape, ni));
            TEX.put(cape, r);
            return r;
        }
        return null;
    }

    /** Cape UV: front 10 x 16 at (1, 1), back at (12, 1), sides at (0, 1) and (11, 1), top / bottom at (1, 0) / (11, 0). */
    static BufferedImage paint(String[] c) {
        BufferedImage img = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        Color top = new Color(Integer.parseInt(c[2], 16)), bottom = new Color(Integer.parseInt(c[3], 16));
        g.setPaint(new GradientPaint(0, 1, top, 0, 17, bottom));
        g.fillRect(0, 0, 22, 17);
        g.setColor(darker(bottom));
        g.fillRect(0, 1, 1, 16);
        g.fillRect(11, 1, 1, 16);
        int emblem = Integer.parseInt(c[4]);
        Color ink = emblem == 2 || emblem == 5 ? new Color(0xFFD27A) : new Color(255, 255, 255, 230);
        g.setColor(ink);
        switch (emblem) {
            case 1 -> {
                g.fillArc(14, 6, 6, 6, 0, 180);
                g.fillRect(13, 9, 8, 1);
                g.fillRect(16, 4, 1, 1); g.fillRect(13, 6, 1, 1); g.fillRect(20, 6, 1, 1);
            }
            case 2 -> {
                g.fill(new Ellipse2D.Float(14, 5, 6, 6));
                g.setColor(top);
                g.fill(new Ellipse2D.Float(15.5f, 4.5f, 6, 6));
                g.setColor(ink);
                g.fillRect(19, 12, 1, 1);
            }
            case 3 -> {
                g.setColor(new Color(255, 230, 190));
                g.fillArc(14, 8, 6, 6, 0, 180);
                g.setColor(Color.WHITE);
                g.fillRect(12, 11, 10, 1);
            }
            case 4 -> {
                int[][] pts = {{13, 3}, {18, 5}, {15, 8}, {20, 10}, {13, 12}, {17, 14}};
                for (int[] p : pts) { g.fillRect(p[0], p[1], 2, 1); g.fillRect(p[0], p[1] + 1, 1, 1); }
            }
            case 5 -> {
                g.drawOval(13, 4, 7, 7);
                g.fillRect(16, 7, 2, 2);
                g.fillRect(12, 14, 10, 1);
            }
            default -> {}
        }
        g.dispose();
        return img;
    }

    private static Color darker(Color c) { return new Color(c.getRed() * 3 / 4, c.getGreen() * 3 / 4, c.getBlue() * 3 / 4); }

    /** What SunNetGame publishes; a change re-publishes. */
    public static String lookKey() {
        ClientSettings s = ClientSettings.get();
        return s.cape + "|" + s.nametagIcon + "|" + s.iconColor;
    }
}
