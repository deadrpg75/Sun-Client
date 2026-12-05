import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Draws the background of the macOS disk image: dusk sky, glowing horizon, a curved sun-gold arrow from the
 * app to Applications, and the tagline.
 *   java DmgArt.java <fonts dir> <out dir>   → background.png (640x420) and background@2x.png
 * Window and icon positions must match make-dmg.sh (icons centred at x 160 / 480, y 190, 128 pt).
 */
public final class DmgArt {
    static final int W = 640, H = 420;

    public static void main(String[] a) throws Exception {
        Font sora = Font.createFont(Font.TRUETYPE_FONT, new File(a[0], "Sora-SemiBold.ttf"));
        Font soraLight = Font.createFont(Font.TRUETYPE_FONT, new File(a[0], "Sora-Light.ttf"));
        for (int s = 1; s <= 2; s++) {
            BufferedImage img = new BufferedImage(W * s, H * s, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.scale(s, s);
            paint(g, sora, soraLight);
            g.dispose();
            ImageIO.write(img, "png", new File(a[1], s == 1 ? "background.png" : "background@2x.png"));
        }
    }

    static void paint(Graphics2D g, Font bold, Font light) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        // dusk sky
        float hy = H * 0.70f;
        g.setPaint(new LinearGradientPaint(0, 0, 0, hy, new float[]{0, .55f, 1},
                new Color[]{new Color(0x15132e), new Color(0x3a2550), new Color(0x8a4a5e)}));
        g.fillRect(0, 0, W, (int) hy + 1);
        g.setPaint(new LinearGradientPaint(0, hy, 0, H, new float[]{0, 1},
                new Color[]{new Color(0x3b2140), new Color(0x120f22)}));
        g.fillRect(0, (int) hy, W, H - (int) hy);

        // half-risen sun glow on the horizon, behind the arrow
        float cx = W / 2f;
        g.setPaint(new RadialGradientPaint(cx, hy, 260, new float[]{0, .35f, 1},
                new Color[]{new Color(255, 176, 102, 150), new Color(255, 120, 90, 50), new Color(255, 120, 90, 0)}));
        g.fill(new Rectangle2D.Float(0, 0, W, H));
        Shape clip = g.getClip();
        g.clip(new Rectangle2D.Float(0, 0, W, hy));
        g.setPaint(new LinearGradientPaint(0, hy - 46, 0, hy, new float[]{0, 1},
                new Color[]{new Color(0xffd08a), new Color(0xff8a5c)}));
        g.fill(new Ellipse2D.Float(cx - 46, hy - 46, 92, 92));
        g.setClip(clip);
        // reflection
        for (int i = 0; i < 6; i++) {
            float y = hy + 6 + i * 7, w = 70 - i * 10;
            g.setColor(new Color(255, 170, 110, 90 - i * 14));
            g.fill(new RoundRectangle2D.Float(cx - w / 2, y, w, 2.2f, 2, 2));
        }
        // horizon line
        g.setPaint(new LinearGradientPaint(0, 0, W, 0, new float[]{0, .5f, 1},
                new Color[]{new Color(255, 190, 130, 0), new Color(255, 214, 160, 230), new Color(255, 190, 130, 0)}));
        g.fill(new Rectangle2D.Float(0, hy - .5f, W, 1.2f));

        // stars
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < 70; i++) {
            float x = r.nextFloat() * W, y = r.nextFloat() * hy * .6f, d = .6f + r.nextFloat() * 1.2f;
            g.setColor(new Color(255, 240, 225, 40 + r.nextInt(120)));
            g.fill(new Ellipse2D.Float(x, y, d, d));
        }

        // the arrow: a rising arc from the app to Applications, gold → coral, with a glow
        Path2D arc = new Path2D.Float();
        float x0 = 236, x1 = 398, y0 = 196;
        arc.moveTo(x0, y0);
        arc.curveTo(x0 + 40, y0 - 58, x1 - 52, y0 - 58, x1, y0 - 8);
        Paint grad = new LinearGradientPaint(x0, 0, x1 + 10, 0, new float[]{0, 1},
                new Color[]{new Color(0xffd98a), new Color(0xff7a59)});
        for (int i = 6; i >= 1; i--) {               // soft glow
            g.setStroke(new BasicStroke(3 + i * 3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(255, 160, 100, 10));
            g.draw(arc);
        }
        g.setPaint(grad);
        g.setStroke(new BasicStroke(4.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(arc);
        // head, along the curve's end tangent
        double ang = Math.atan2((y0 - 8) - (y0 - 58), x1 - (x1 - 52));
        Path2D head = new Path2D.Float();
        head.moveTo(0, 0);
        head.lineTo(-17, -9.5);
        head.quadTo(-12, 0, -17, 9.5);
        head.closePath();
        AffineTransform t = g.getTransform();
        g.translate(x1 + 3, y0 - 5);
        g.rotate(ang);
        for (int i = 4; i >= 1; i--) {
            g.setStroke(new BasicStroke(i * 3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(255, 130, 90, 14));
            g.draw(head);
        }
        g.setColor(new Color(0xff7a59));
        g.fill(head);
        g.setTransform(t);
        // spark at the tail
        sparkle(g, x0 - 2, y0 + 2, 9);
        sparkle(g, x0 + 70, y0 - 54, 5);
        sparkle(g, x0 + 112, y0 - 62, 3.5f);

        // "drag to install" hint
        g.setFont(light.deriveFont(11.5f));
        String hint = "Drag Sun Client into Applications";
        center(g, hint, W / 2f, 92, new Color(255, 232, 214, 175), 0.6f);

        // tagline
        g.setFont(bold.deriveFont(17f));
        center(g, "The last client upgrade you’ll ever need.", W / 2f, H - 50, new Color(0xfff1e4), 0);
    }

    static void center(Graphics2D g, String s, float cx, float y, Color c, float tracking) {
        Font f = g.getFont();
        if (tracking != 0) {
            java.util.Map<java.awt.font.TextAttribute, Object> m = new java.util.HashMap<>();
            m.put(java.awt.font.TextAttribute.TRACKING, tracking / 10f);
            f = f.deriveFont(m);
            g.setFont(f);
        }
        float w = (float) f.getStringBounds(s, g.getFontRenderContext()).getWidth();
        g.setColor(new Color(0, 0, 0, 70));
        g.drawString(s, cx - w / 2, y + 1);
        g.setColor(c);
        g.drawString(s, cx - w / 2, y);
    }

    static void sparkle(Graphics2D g, float x, float y, float r) {
        g.setPaint(new RadialGradientPaint(x, y, r * 2.4f, new float[]{0, 1},
                new Color[]{new Color(255, 225, 170, 150), new Color(255, 200, 140, 0)}));
        g.fill(new Ellipse2D.Float(x - r * 2.4f, y - r * 2.4f, r * 4.8f, r * 4.8f));
        Path2D p = new Path2D.Float();
        p.moveTo(x, y - r); p.quadTo(x, y, x + r, y); p.quadTo(x, y, x, y + r); p.quadTo(x, y, x - r, y); p.quadTo(x, y, x, y - r);
        g.setColor(new Color(0xfff4dc));
        g.fill(p);
    }
}
