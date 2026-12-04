package com.vortexclient.gui.lobby;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** The Sun Client capes, painted once into 64 x 32 cape textures (the vanilla cape layout). */
public final class Capes {
    private Capes() {}

    private static final Map<String, ResourceLocation> TEX = new HashMap<String, ResourceLocation>();

    /** The cape's texture, or null for "none" / unknown. */
    public static ResourceLocation texture(String id) {
        if (id == null || id.equals("none")) return null;
        ResourceLocation r = TEX.get(id);
        if (r != null) return r;
        String[] c = Looks.cape(id);
        if (c == null || c[2].isEmpty()) return null;
        r = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("sun_cape_" + id, new DynamicTexture(paint(c)));
        TEX.put(id, r);
        return r;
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
        // emblem on the back of the cape (what others see): x 12..21, y 1..16
        Color ink = emblem == 2 || emblem == 5 || emblem == 6 ? new Color(0xFFD27A) : new Color(255, 255, 255, 230);
        g.setColor(ink);
        switch (emblem) {
            case 1:      // sun: half disc on a horizon line with rays
                g.fillArc(14, 6, 6, 6, 0, 180);
                g.fillRect(13, 9, 8, 1);
                g.fillRect(16, 4, 1, 1); g.fillRect(13, 6, 1, 1); g.fillRect(20, 6, 1, 1);
                break;
            case 2:      // crescent moon + star
                g.fill(new Ellipse2D.Float(14, 5, 6, 6));
                g.setColor(top);
                g.fill(new Ellipse2D.Float(15.5f, 4.5f, 6, 6));
                g.setColor(ink);
                g.fillRect(19, 12, 1, 1);
                break;
            case 3:      // horizon: line across, half sun
                g.setColor(new Color(255, 230, 190));
                g.fillArc(14, 8, 6, 6, 0, 180);
                g.setColor(Color.WHITE);
                g.fillRect(12, 11, 10, 1);
                break;
            case 4:      // petals
                int[][] pts = {{13, 3}, {18, 5}, {15, 8}, {20, 10}, {13, 12}, {17, 14}};
                for (int[] p : pts) { g.fillRect(p[0], p[1], 2, 1); g.fillRect(p[0], p[1] + 1, 1, 1); }
                break;
            case 5:      // solstice: gold sun with a ring
                g.drawOval(13, 4, 7, 7);
                g.fillRect(16, 7, 2, 2);
                g.fillRect(12, 14, 10, 1);
                break;
            case 6:      // eclipse: a black sun inside a burning gold ring
                g.fillOval(13, 4, 8, 8);
                g.setColor(new Color(0xFFF0B0));
                g.drawOval(13, 4, 8, 8);
                g.setColor(top);
                g.fillOval(14, 5, 6, 6);
                break;
            default: break;
        }
        g.dispose();
        return img;
    }

    private static Color darker(Color c) { return new Color(c.getRed() * 3 / 4, c.getGreen() * 3 / 4, c.getBlue() * 3 / 4); }
}
