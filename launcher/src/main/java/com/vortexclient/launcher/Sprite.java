package com.vortexclient.launcher;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.InputStream;

/**
 * The tour guide: a Minecraft skin drawn as a little 2D character. Side view while walking (arms and legs swing
 * from the shoulder and hip), front view while talking, pointing, waving or jumping. Pixels stay crisp.
 */
final class Sprite {
    /** The guide always wears gay_af_'s skin (never yours): looked up online, cached, bundled copy as fallback. */
    static final String GUIDE = "gay_af_";
    volatile BufferedImage skin;
    volatile boolean slim;

    // pose, set by the tour each frame
    float walk;              // walk cycle phase (radians); only used while walking
    boolean walking;
    int facing = 1;          // 1 = right, -1 = left
    float pointDeg = -999;   // front view: right arm points at this angle (0 = right, -90 = up), -999 = down
    float wave;              // 0..1 waving amount (left arm up, swaying)
    float lift;              // jump height in skin pixels
    float breathe;           // idle phase

    Sprite(BufferedImage skin, boolean slim) { this.skin = skin; this.slim = slim; }

    /**
     * Looks up the guide's current skin from Mojang in the background (cached for a day in {@code cacheDir});
     * {@code onUpdate} runs on the Swing thread when a newer skin arrived.
     */
    void refresh(final java.io.File cacheDir, final Runnable onUpdate) {
        final java.io.File png = new java.io.File(cacheDir, "guide-" + GUIDE + ".png"), thin = new java.io.File(cacheDir, "guide-" + GUIDE + ".slim");
        if (png.isFile()) {
            try { BufferedImage img = ImageIO.read(png); if (img != null) { skin = img; slim = thin.isFile(); } } catch (Exception ignored) {}
            if (System.currentTimeMillis() - png.lastModified() < 24L * 3600 * 1000) return;
        }
        Thread t = new Thread(() -> {
            for (int attempt = 0; attempt < 4; attempt++) {
                if (attempt > 0) { try { Thread.sleep(30000L * attempt); } catch (InterruptedException e) { return; } }
                if (fetchGuide(cacheDir, png, thin, onUpdate)) return;
            }
        }, "guide-skin");
        t.setDaemon(true);
        t.start();
    }

    private boolean fetchGuide(java.io.File cacheDir, java.io.File png, java.io.File thin, Runnable onUpdate) {
        {
            try {
                java.util.Map<String, Object> prof = Json.obj(Json.parse(Http.getString("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + GUIDE)));
                String id = Json.str(prof.get("id"));
                java.util.Map<String, Object> session = Json.obj(Json.parse(Http.getString("https://sessionserver.mojang.com/session/minecraft/profile/" + id)));
                String b64 = Json.str(Json.obj(Json.arr(session.get("properties")).get(0)).get("value"));
                String tex = new String(java.util.Base64.getDecoder().decode(b64), java.nio.charset.StandardCharsets.UTF_8);
                java.util.Map<String, Object> skinObj = Json.obj(Json.obj(Json.obj(Json.parse(tex)).get("textures")).get("SKIN"));
                boolean isSlim = skinObj.get("metadata") != null && "slim".equals(Json.str(Json.obj(skinObj.get("metadata")).get("model")));
                cacheDir.mkdirs();
                java.io.File tmp = new java.io.File(cacheDir, "guide-" + GUIDE + ".new.png");
                tmp.delete();
                Http.download(Json.str(skinObj.get("url")), tmp, null);
                final BufferedImage img = ImageIO.read(tmp);
                if (img == null || img.getWidth() != 64) { tmp.delete(); return false; }
                png.delete();
                tmp.renameTo(png);
                if (isSlim) thin.createNewFile(); else thin.delete();
                javax.swing.SwingUtilities.invokeLater(() -> { skin = img; slim = isSlim; if (onUpdate != null) onUpdate.run(); });
                return true;
            } catch (Exception e) {
                return false;          // offline or Mojang unreachable: the cached or bundled skin stays
            }
        }
    }

    static Sprite load() {
        BufferedImage img = null;
        boolean slim = false;
        try (InputStream in = Sprite.class.getResourceAsStream("/guide/skin.png")) {
            if (in != null) img = ImageIO.read(in);
        } catch (Exception ignored) {}
        try (InputStream in = Sprite.class.getResourceAsStream("/guide/model.txt")) {
            if (in != null) slim = Modrinth.readAll(in).trim().equals("slim");
        } catch (Exception ignored) {}
        return new Sprite(img, slim);
    }

    /** Draws with the feet centred at (x, y), {@code px} screen pixels per skin pixel. */
    void paint(Graphics2D g0, float x, float y, float px) {
        if (skin == null) return;
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        // shadow on the ground, smaller while in the air
        float sh = 1f - Math.min(1f, lift / 14f);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0, 0, 0, (int) (70 * sh)));
        g.fill(new java.awt.geom.Ellipse2D.Float(x - 7 * px * sh, y - 1.2f * px, 14 * px * sh, 2.6f * px));
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        float bob = walking ? Math.abs((float) Math.sin(walk)) * 0.8f : (float) Math.sin(breathe) * 0.25f;
        g.translate(x, y - (lift + bob) * px);
        g.scale(px, px);
        if (walking) side(g); else front(g);
        g.dispose();
    }

    private int armW() { return slim ? 3 : 4; }

    /** Front view, origin at the feet centre, in skin pixels (y up is negative). */
    private void front(Graphics2D g) {
        int aw = armW();
        // legs
        part(g, 4, 20, 4, 12, -4, -12, 0, 0);
        part(g, 4, 36, 4, 12, -4, -12, 0, 0);
        part(g, 20, 52, 4, 12, 0, -12, 0, 0);
        part(g, 4, 52, 4, 12, 0, -12, 0, 0);
        // body
        part(g, 20, 20, 8, 12, -4, -24, 0, 0);
        part(g, 20, 36, 8, 12, -4, -24, 0, 0);
        // the arm on the target's side points (an arm hangs at 90 degrees, so rotate by angle - 90);
        // the viewer's right arm waves when it isn't pointing
        boolean pointing = pointDeg > -900;
        boolean pointRight = pointing && Math.cos(Math.toRadians(pointDeg)) > 0;
        float wv = wave > 0 ? -(150 + 18 * (float) Math.sin(System.currentTimeMillis() / 110.0)) * wave : -3;
        float leftA = pointing && !pointRight ? pointDeg - 90 : 3;
        float rightA = pointRight ? pointDeg - 90 : wv;
        limb(g, 44, 20, 44, 36, aw, -4 - aw, -24, leftA, true);
        limb(g, 36, 52, 52, 52, aw, 4, -24, rightA, false);
        // head + hat
        part(g, 8, 8, 8, 8, -4, -32, 0, 0);
        part(g, 40, 8, 8, 8, -4.3f, -32.3f, 0.6f, 0.6f);
    }

    /** One arm hanging from (sx .. sx+w, sy), rotated by deg around its shoulder. */
    private void limb(Graphics2D g, int u, int v, int ou, int ov, int w, float sx, float sy, float deg, boolean right) {
        AffineTransform t = g.getTransform();
        float pivotX = right ? sx + w : sx;                     // the shoulder joint, next to the body
        g.translate(pivotX, sy);
        g.rotate(Math.toRadians(right ? deg : deg));
        g.translate(-pivotX, -sy);
        part(g, u, v, w, 12, sx, sy, 0, 0);
        part(g, ou, ov, w, 12, sx, sy, 0, 0);
        g.setTransform(t);
    }

    /** Side view (character's right side, mirrored when facing right). */
    private void side(Graphics2D g) {
        if (facing > 0) g.scale(-1, 1);
        float swing = (float) Math.sin(walk) * 30, arm = (float) Math.sin(walk) * 24;
        // far leg and arm (darker)
        sideLimb(g, 0, 20, 0, 36, -2, -12, -swing, true);
        sideLimb(g, 40, 20, 40, 36, -2, -24, arm, true);
        // body (side faces are 4 wide)
        part(g, 16, 20, 4, 12, -2, -24, 0, 0);
        part(g, 16, 36, 4, 12, -2, -24, 0, 0);
        sideLimb(g, 0, 20, 0, 36, -2, -12, swing, false);
        // head (right side), facing left on screen
        part(g, 0, 8, 8, 8, -4, -32, 0, 0);
        part(g, 32, 8, 8, 8, -4.3f, -32.3f, 0.6f, 0.6f);
        sideLimb(g, 40, 20, 40, 36, -2, -24, -arm, false);
    }

    private void sideLimb(Graphics2D g, int u, int v, int ou, int ov, float x, float y, float deg, boolean far) {
        AffineTransform t = g.getTransform();
        g.translate(x + 2, y);
        g.rotate(Math.toRadians(deg));
        g.translate(-(x + 2), -y);
        Composite c = g.getComposite();
        part(g, u, v, 4, 12, x, y, 0, 0);
        part(g, ou, ov, 4, 12, x, y, 0, 0);
        if (far) {   // shade the far limb
            g.setColor(new Color(0, 0, 0, 70));
            g.fill(new java.awt.geom.Rectangle2D.Float(x, y, 4, 12));
        }
        g.setComposite(c);
        g.setTransform(t);
    }

    /** Draws skin region (u, v, w, h) at (x, y) in skin pixels, grown by (gx, gy) for overlay layers. */
    private void part(Graphics2D g, int u, int v, int w, int h, float x, float y, float gx, float gy) {
        if (u + w > skin.getWidth() || v + h > skin.getHeight()) return;
        AffineTransform t = g.getTransform();
        g.translate(x, y);
        g.scale((w + gx) / w, (h + gy) / h);
        g.drawImage(skin, 0, 0, w, h, u, v, u + w, v + h, null);
        g.setTransform(t);
    }
}
