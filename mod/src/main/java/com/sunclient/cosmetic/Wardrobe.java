package com.sunclient.cosmetic;

import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;

import static com.sunclient.cosmetic.Mesh.*;

/**
 * Puts an outfit on a posed player model. Call it where the model's parts were just drawn (model space: after the
 * usual scale(-1, -1, 1) and translate(0, -1.501, 0)), with its rotations still set. Pieces follow their body part
 * (head, body, arms, legs); wings and auras live on the body / around the feet. Used by the lobby, the previews and
 * the layer on players in game.
 */
public final class Wardrobe {
    private Wardrobe() {}

    /** How the wearer moves, for wings and tails, and what armour hides. */
    public static final class Motion {
        public boolean onGround = true, helmet, chestplate, boots, sneaking;
        /** A cape is worn too: the wings come out through it at the shoulder blades, so they stay on the back. */
        public boolean cape;
        /** 0 standing still .. 1 sprinting. */
        public float speed;
        /** 0 alive .. 1 lying dead: the wings stop beating and fold. */
        public float dead;
        /** Vertical speed, blocks per tick (falling < 0). */
        public float vy;
        /** Seconds, for animation. */
        public float time = (System.currentTimeMillis() % 3600000L) / 1000f;
        /** Offsets animations so two players don't move in step. */
        public int seed;
    }

    /** How far the cape moves away from the back when wings are worn (blocks). */
    public static final float CAPE_OUT = 0.3f / 16;

    public static void render(ModelPlayer m, Fit fit, Motion mo, boolean slim) {
        if (fit == null || fit.isEmpty()) return;
        boolean blendWas = GL11.glIsEnabled(GL11.GL_BLEND);
        GlStateManager.pushMatrix();
        GlStateManager.enableRescaleNormal();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.02f);
        GlStateManager.color(1, 1, 1, 1);
        // ModelBiped.render lowers the whole model by 0.2 while sneaking, but only inside its own push/pop:
        // layers drawn after it (armour, capes, us) repeat the shift or they float above the crouched body
        if (mo.sneaking) GlStateManager.translate(0.0F, 0.2F, 0.0F);
        float t = mo.time + (mo.seed % 997) * 0.37f;

        Cosmetic c;
        // ---- on the head
        if (!mo.helmet) {
            if ((c = fit.get(Slot.BANDANA)) != null) { attach(m.bipedHead); bandana(c, t); GlStateManager.popMatrix(); }
            if ((c = fit.get(Slot.HEADPHONES)) != null) { attach(m.bipedHead); headphones(c); GlStateManager.popMatrix(); }
            if ((c = fit.get(Slot.EYEWEAR)) != null) { attach(m.bipedHead); eyewear(c); GlStateManager.popMatrix(); }
        }
        if ((c = fit.get(Slot.HALO)) != null) { attach(m.bipedHead); halo(c, t); GlStateManager.popMatrix(); }
        // ---- body, arms, legs
        if ((c = fit.get(Slot.SCARF)) != null && !mo.chestplate) { attach(m.bipedBody); scarf(c); GlStateManager.popMatrix(); }
        if ((c = fit.get(Slot.GLOVES)) != null) {
            attach(m.bipedRightArm); glove(c, true, slim); GlStateManager.popMatrix();
            attach(m.bipedLeftArm); glove(c, false, slim); GlStateManager.popMatrix();
        }
        if ((c = fit.get(Slot.SHOES)) != null && !mo.boots) {
            attach(m.bipedRightLeg); shoe(c, true); GlStateManager.popMatrix();
            attach(m.bipedLeftLeg); shoe(c, false); GlStateManager.popMatrix();
        }
        if ((c = fit.get(Slot.WINGS)) != null) { attach(m.bipedBody); wings(c, mo, t); GlStateManager.popMatrix(); }
        if ((c = fit.get(Slot.AURA)) != null) {
            GlStateManager.pushMatrix();
            GlStateManager.scale(0.0625f, 0.0625f, 0.0625f);
            aura(c, t);
            GlStateManager.popMatrix();
        }

        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        if (!blendWas) GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }

    /** Only the gloves, on the arm you see in first person. */
    public static void firstPersonGlove(ModelRenderer arm, Cosmetic c, boolean right, boolean slim) {
        if (c == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.disableCull();
        attach(arm);
        glove(c, right, slim);
        GlStateManager.popMatrix();
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }

    /** Moves into a body part's space, in skin pixels. Pair with popMatrix. */
    private static void attach(ModelRenderer part) {
        GlStateManager.pushMatrix();
        part.postRender(0.0625f);
        GlStateManager.scale(0.0625f, 0.0625f, 0.0625f);
    }

    // ------------------------------------------------------------------ glow (unlit, full bright)

    private static boolean lightmapWas;

    static void glowBegin(boolean additive) {
        GlStateManager.disableLighting();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        lightmapWas = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableBlend();
        if (additive) GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        else GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.depthMask(false);
    }

    static void glowEnd() {
        GlStateManager.depthMask(true);
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        if (lightmapWas) {
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.enableTexture2D();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        }
        GlStateManager.enableLighting();
    }

    private static void white() { GlStateManager.bindTexture(HiTex.whiteId()); }

    // ------------------------------------------------------------------ headphones (head space: x -4..4, y -8..0, z -4..4)

    private static void headphones(final Cosmetic c) {
        Art.bindMaterials();
        final int shell = c.c(0), band = c.c(1), pad = c.c(2);
        final int st = c.style;
        list("hp_" + c.id, new Build() { public void build() {
            final float cupR = st == Catalog.P_BASS ? 3.0f : 2.45f, cupL = st == Catalog.P_BASS ? 2.0f : 1.45f;
            // the band: straight up the sides and over the top, clear of the corners of the head and the hair on it
            final float B = 4.9f, cy = -3.4f, r = 1.15f;
            java.util.List<float[]> way = new java.util.ArrayList<float[]>();
            for (int side = 1; side >= -1; side -= 2) {
                float[][] half = new float[10][];
                half[0] = p(side * (B + cupL * 0.45f), cy - cupR * 0.9f, 0.2f);
                half[1] = p(side * 5.27f, -7.4f, 0.2f);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 2 * i / 7;
                    half[2 + i] = p(side * (4.1f + (float) Math.cos(a) * r), -8.1f - (float) Math.sin(a) * r, 0.2f);
                }
                for (int i = 0; i < 10; i++) way.add(half[side > 0 ? i : 9 - i]);
                if (side > 0) for (int i = 1; i < 8; i++) {
                    float x = 4.1f - 8.2f * i / 8;
                    way.add(p(x, -8.1f - r - 0.12f * (float) Math.cos(x / 4.1f * Math.PI / 2), 0.2f));
                }
            }
            float[][] pts = way.toArray(new float[0][]);
            cell(st == Catalog.P_RETRO ? Art.M_LEATHER : st == Catalog.P_STUDIO || st == Catalog.P_GAMER ? Art.M_METAL : Art.M_PLASTIC, 4);
            tube(pts, new float[]{st == Catalog.P_RETRO ? 0.55f : 0.42f}, 10, solid(band), true);
            // padding under the top
            float[][] padPts = new float[12][];
            for (int i = 0; i < 12; i++) {
                float x = 2.7f - 5.4f * i / 11;
                padPts[i] = p(x, -8.98f - 0.1f * (float) Math.cos(x / 4.1f * Math.PI / 2), 0.2f);
            }
            cell(Art.M_LEATHER, 4);
            tube(padPts, new float[]{0.42f}, 10, solid(pad), true);
            // the cups
        for (int side = -1; side <= 1; side += 2) {
                float x0 = side * B, x1 = side * (B + cupL);
                cell(st == Catalog.P_RETRO ? Art.M_WOOD : Art.M_PLASTIC, 4);
                cylinder(p(x0, -3.4f, 0.2f), p(x1, -3.4f, 0.2f), cupR, 28, shell, Mesh.shade(shell, 1.08f));
                cell(Art.M_CUSHION, 4);
                torus(p(side * 5.0f, -3.4f, 0.2f), p(0, 0, 1), p(0, 1, 0), cupR * 0.78f, 0.46f, 0, (float) Math.PI * 2, 28, 10, solid(pad));
                cell(Art.M_METAL, 4);
                torus(p(x1, -3.4f, 0.2f), p(0, 0, 1), p(0, 1, 0), cupR * 0.86f, 0.16f, 0, (float) Math.PI * 2, 28, 6, solid(band));
                // a small sun mark on the outside
                cell(Art.M_PLAIN, 4);
                extrude(p(x1 + side * 0.05f, -3.4f, 0.2f), p(0, 0, 1), p(0, 1, 0), circle(cupR * 0.32f, 20), 0.06f, band, band, band);
            }
            if (st == Catalog.P_KITTY) {
                for (int side = -1; side <= 1; side += 2) {
                    float x = side * 2.9f, y = -9.25f;
                    cell(Art.M_PLASTIC, 4);
                    extrude(p(x, y, 0.2f), p(1, 0, 0), p(0, 1, 0), new float[]{-1.6f, 0.4f, 1.6f, 0.4f, side * 0.6f, -2.6f}, 0.9f, shell, shell, Mesh.shade(shell, 0.85f));
                    cell(Art.M_PLAIN, 4);
                    extrude(p(x, y, -0.3f), p(1, 0, 0), p(0, 1, 0), new float[]{-0.9f, 0.1f, 0.9f, 0.1f, side * 0.4f, -1.6f}, 0.05f, pad, pad, pad);
                }
            }
            if (st == Catalog.P_BUNNY) {
                for (int side = -1; side <= 1; side += 2) {
                    cell(Art.M_SUEDE, 4);
                    tube(new float[][]{p(side * 1.6f, -9.0f, 0.2f), p(side * 2.1f, -11.5f, 0.3f), p(side * 2.4f, -13.6f, 0.9f), p(side * 2.2f, -14.8f, 1.8f)},
                            new float[]{0.95f, 1.1f, 0.95f, 0.5f}, 14, solid(shell), true);
                    cell(Art.M_PLAIN, 4);
                    tube(new float[][]{p(side * 1.6f, -9.4f, -0.45f), p(side * 2.1f, -11.5f, -0.5f), p(side * 2.4f, -13.4f, 0.1f)},
                            new float[]{0.45f, 0.55f, 0.3f}, 10, solid(pad), true);
                }
            }
            if (st == Catalog.P_GAMER) {
                cell(Art.M_RUBBER, 4);
                tube(new float[][]{p(-5.7f, -1.6f, -0.4f), p(-5.5f, -0.8f, -2.4f), p(-5.2f, -0.6f, -4.6f), p(-4.4f, -0.8f, -5.3f), p(-2.8f, -1.2f, -5.4f)},
                        new float[]{0.2f}, 8, solid(shell), true);
                cell(Art.M_FABRIC, 4);
                sphere(p(-2.4f, -1.25f, -5.45f), 0.55f, 14, 8, Mesh.shade(shell, 1.4f));
            }
        } });
        if (st == Catalog.P_GAMER || c.id.equals("neon")) {           // lit accent rings
            glowBegin(true);
            white();
            list("hpg_" + c.id, new Build() { public void build() {
                float cupL = 1.45f;
                for (int side = -1; side <= 1; side += 2)
                    torus(p(side * (4.97f + cupL), -3.4f, 0.2f), p(0, 0, 1), p(0, 1, 0), 2.1f, 0.12f, 0, (float) Math.PI * 2, 32, 6, solid(Mesh.alpha(band, 0xD0)));
            } });
            glowEnd();
        }
    }

    // ------------------------------------------------------------------ eyewear (lenses over the eyes at y -3.5, x +-2)

    private static void eyewear(final Cosmetic c) {
        final int frame = c.c(0), lens = c.c(1), alt = c.c(2);
        final int st = c.style;
        final float z = -4.62f;
        Art.bindMaterials();
        list("ew_" + c.id, new Build() { public void build() {
            cell(st == Catalog.E_AVIATOR || st == Catalog.E_MONOCLE ? Art.M_GOLD : Art.M_PLASTIC, 4);
            float tubeR = st == Catalog.E_SCHOLAR || st == Catalog.E_ANAGLYPH ? 0.32f : st == Catalog.E_WAYFARER || st == Catalog.E_HEART || st == Catalog.E_STAR ? 0.26f : 0.15f;
            if (st == Catalog.E_VISOR) {
                visorFrame(frame);
            } else if (st == Catalog.E_GOGGLES) {
                cell(Art.M_RUBBER, 4);
                for (int side = -1; side <= 1; side += 2) {
                    float[] o = lensShape(st, side);
                    tube(loop(o, side * 2.05f, -3.6f, z - 0.15f), new float[]{0.45f}, 10, solid(alt), false);
                }
                // strap round the head
                roundBox(-4.72f, -4.4f, -4.72f, 4.72f, -2.8f, 4.72f, 0.4f, 3, faces(alt));
            } else if (st == Catalog.E_MONOCLE) {
                tube(loop(circle(1.5f, 36), -2.0f, -3.5f, z), new float[]{0.17f}, 10, solid(frame), false);
                tube(new float[][]{p(-2.0f, -2.0f, z), p(-2.6f, -0.6f, z - 0.2f), p(-3.4f, 1.0f, z - 0.4f), p(-3.9f, 3.2f, z + 0.6f), p(-3.8f, 5.0f, z + 2.0f)},
                        new float[]{0.07f}, 6, solid(alt), true);
            } else {
                for (int side = -1; side <= 1; side += 2) {
                    float[] o = lensShape(st, side);
                    tube(loop(o, side * 2.0f, -3.55f, z), new float[]{tubeR}, 10, solid(frame), false);
                }
                // bridge and temples
                tube(new float[][]{p(-0.75f, -3.95f, z), p(0, -4.25f, z - 0.05f), p(0.75f, -3.95f, z)}, new float[]{tubeR * 0.8f}, 8, solid(frame), true);
                for (int side = -1; side <= 1; side += 2)
                    tube(new float[][]{p(side * 3.55f, -3.9f, z), p(side * 4.6f, -3.95f, z + 0.35f), p(side * 4.64f, -3.95f, -1.5f), p(side * 4.64f, -3.8f, 2.6f), p(side * 4.6f, -3.1f, 3.4f)},
                            new float[]{Math.max(0.12f, tubeR * 0.65f)}, 8, solid(frame), true);
            }
            if (st == Catalog.E_GOGGLES || st == Catalog.E_VISOR) {
                // nothing more
            }
        } });
        // lenses: see-through
        glowBegin(false);
        GlStateManager.enableLighting();
        Art.bindMaterials();
        list("ewl_" + c.id, new Build() { public void build() {
            cell(Art.M_LENS, 4);
            if (st == Catalog.E_VISOR) { visorLens(lens, alt); return; }
            if (st == Catalog.E_MONOCLE) { extrude(p(-2.0f, -3.5f, z), p(1, 0, 0), p(0, 1, 0), circle(1.45f, 36), 0.04f, alpha(lens, 0x50), alpha(lens, 0x50), 0); return; }
            for (int side = -1; side <= 1; side += 2) {
                int col = st == Catalog.E_ANAGLYPH ? (side < 0 ? alt : lens) : lens;
                int a = st == Catalog.E_ROUND || st == Catalog.E_SCHOLAR ? 0x48 : st == Catalog.E_GOGGLES ? 0xE0 : 0xC8;
                float cx = side * (st == Catalog.E_GOGGLES ? 2.05f : 2.0f), cy = st == Catalog.E_GOGGLES ? -3.6f : -3.55f;
                extrude(p(cx, cy, z - (st == Catalog.E_GOGGLES ? 0.25f : 0)), p(1, 0, 0), p(0, 1, 0), lensShape(st, side), 0.04f, alpha(col, a), alpha(col, a), 0);
            }
        } });
        glowEnd();
    }

    /** A lens outline for the style, in the lens plane (x right, y down), for the eye on {@code side}. */
    private static float[] lensShape(int st, int side) {
        switch (st) {
            case Catalog.E_AVIATOR: {
                int n = 40;
                float[] o = new float[n * 2];
                for (int i = 0; i < n; i++) {
                    double a = Math.PI * 2 * i / n;
                    float x = (float) Math.cos(a) * 1.6f, y = (float) Math.sin(a);
                    y *= y > 0 ? 1.45f : 0.95f;
                    x += y > 0 ? -side * 0.28f * y : 0;
                    o[i * 2] = x; o[i * 2 + 1] = y;
                }
                return o;
            }
            case Catalog.E_ROUND: return circle(1.42f, 40);
            case Catalog.E_HEART: {
                int n = 48;
                float[] o = new float[n * 2];
                for (int i = 0; i < n; i++) {
                    double t = Math.PI * 2 * i / n;
                    double hx = 16 * Math.pow(Math.sin(t), 3), hy = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t);
                    o[i * 2] = (float) hx / 17f * 1.65f; o[i * 2 + 1] = (float) -hy / 17f * 1.65f + 0.15f;
                }
                return o;
            }
            case Catalog.E_STAR: {
                float[] o = new float[20];
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + Math.PI * i / 5;
                    float r = i % 2 == 0 ? 1.95f : 0.85f;
                    o[i * 2] = (float) Math.cos(a) * r; o[i * 2 + 1] = (float) Math.sin(a) * r + 0.15f;
                }
                return o;
            }
            case Catalog.E_GOGGLES: return superellipse(1.85f, 1.45f, 4, 40);
            case Catalog.E_SCHOLAR: case Catalog.E_ANAGLYPH: return superellipse(1.6f, 1.15f, 5, 40);
            case Catalog.E_WAYFARER: default: {
                float[] o = superellipse(1.62f, 1.1f, 4, 40);
                for (int i = 0; i < o.length / 2; i++) if (o[i * 2 + 1] < 0) o[i * 2] *= 1.1f;      // wider at the top
                return o;
            }
        }
    }

    private static void visorFrame(int frame) {
        int n = 24;
        float[][] top = new float[n][];
        for (int i = 0; i < n; i++) {
            double a = -Math.PI / 2 - 1.05 + 2.1 * i / (n - 1);
            top[i] = p((float) Math.cos(a) * 4.9f, -4.7f, 0.3f + (float) Math.sin(a) * 5.0f);
        }
        tube(top, new float[]{0.22f}, 8, solid(frame), true);
        for (int side = -1; side <= 1; side += 2)
            tube(new float[][]{p(side * 4.62f, -4.6f, -2.0f), p(side * 4.64f, -4.4f, 1.0f), p(side * 4.6f, -3.6f, 3.4f)}, new float[]{0.18f}, 8, solid(frame), true);
    }

    private static void visorLens(int a, int b) {
        int n = 24;
        float[][] mid = new float[n][], wid = new float[n][];
        for (int i = 0; i < n; i++) {
            double ang = -Math.PI / 2 - 1.05 + 2.1 * i / (n - 1);
            mid[i] = p((float) Math.cos(ang) * 4.9f, -3.65f, 0.3f + (float) Math.sin(ang) * 5.0f);
            wid[i] = p(0, 1.0f, 0);
        }
        ribbon(mid, wid, fade(alpha(a, 0xC0), alpha(b, 0xC0)));
    }

    // ------------------------------------------------------------------ halos (above the head)

    private static void halo(final Cosmetic c, float t) {
        final int a = c.c(0), b = c.c(1);
        final int st = c.style;
        final float R = 3.3f, r = 0.34f;
        GlStateManager.pushMatrix();
        float bob = c.animated ? (float) Math.sin(t * 1.6f) * 0.3f : 0;
        GlStateManager.translate(0, -10.6f + bob, 0.3f);
        GlStateManager.rotate(-8, 1, 0, 0);
        if (st == Catalog.H_SERAPHIC) GlStateManager.rotate(t * 25, 0, 1, 0);
        Art.bindMaterials();
        if (st != Catalog.H_NEON) {
            list("halo_" + c.id, new Build() { public void build() {
                cell(st == Catalog.H_THORN ? Art.M_WOOD : st == Catalog.H_LAUREL ? Art.M_WOOD : Art.M_GOLD, 4);
                float[] o = p(0, 0, 0), e1 = p(1, 0, 0), e2 = p(0, 0, 1);
                switch (st) {
                    case Catalog.H_THORN:
                        torus(o, e1, e2, R, 0.26f, 0, (float) Math.PI * 2, 48, 8, solid(a));
                        torus(o, e1, e2, R, 0.18f, 0.3f, (float) Math.PI * 2 + 0.3f, 48, 6, solid(b));
                        for (int i = 0; i < 16; i++) {
                            double ang = Math.PI * 2 * i / 16;
                            float cx = (float) Math.cos(ang) * R, cz = (float) Math.sin(ang) * R;
                            float ox = (float) Math.cos(ang + (i % 2 == 0 ? 0.5 : -0.5)), oz = (float) Math.sin(ang + (i % 2 == 0 ? 0.5 : -0.5));
                            tube(new float[][]{p(cx, 0, cz), p(cx + ox * 0.6f, (i % 3 - 1) * 0.4f - 0.2f, cz + oz * 0.6f), p(cx + ox * 1.1f, (i % 3 - 1) * 0.7f - 0.4f, cz + oz * 1.1f)},
                                    new float[]{0.16f, 0.09f, 0.02f}, 6, solid(b), false);
                        }
                        break;
                    case Catalog.H_LAUREL:
                        torus(o, e1, e2, R, 0.13f, 0, (float) Math.PI * 2, 48, 6, solid(0xFF6A4A2A));
                        cell(Art.M_PLAIN, 4);
                        for (int i = 0; i < 28; i++) {
                            double ang = Math.PI * 2 * i / 28;
                            float cx = (float) Math.cos(ang) * R, cz = (float) Math.sin(ang) * R;
                            float[] tang = p((float) -Math.sin(ang), 0, (float) Math.cos(ang));
                            float[] out = p((float) Math.cos(ang), (i % 2 == 0 ? -0.45f : 0.45f), (float) Math.sin(ang));
                            extrude(p(cx + out[0] * 0.45f, out[1] * 0.6f, cz + out[2] * 0.45f), norm(add(tang, scale(out, 0.6f))), norm(cross(tang, p(0, 1, 0))),
                                    leafShape(0.85f, 0.38f), 0.05f, i % 3 == 0 ? b : a, Mesh.shade(a, 0.8f), a);
                        }
                        break;
                    case Catalog.H_SHATTERED:
                        for (int i = 0; i < 7; i++) {
                            float a0 = (float) (Math.PI * 2 * i / 7) + 0.08f, a1 = (float) (Math.PI * 2 * (i + 1) / 7) - 0.12f;
                            float dy = (Paint.rnd(i, 3) - 0.5f) * 0.9f, dr = (Paint.rnd(i, 4) - 0.5f) * 0.6f;
                            torus(p(0, dy, 0), e1, e2, R + dr, r, a0, a1, 10, 8, solid(i % 2 == 0 ? a : Paint.mix(a, b, 0.5f) | 0xFF000000));
                        }
                        break;
                    case Catalog.H_CORONA:
                        torus(o, e1, e2, R, r, 0, (float) Math.PI * 2, 56, 10, fade(a, b));
                        break;
                    default:
                        torus(o, e1, e2, R, r, 0, (float) Math.PI * 2, 56, 12, solid(a));
                        if (st == Catalog.H_SERAPHIC) for (int i = 0; i < 8; i++) {
                            double ang = Math.PI * 2 * i / 8;
                            sphere(p((float) Math.cos(ang) * R, 0, (float) Math.sin(ang) * R), 0.5f, 12, 8, b);
                        }
                        if (st == Catalog.H_ORBIT || st == Catalog.H_STARLIT) {
                            torus(o, e1, e2, R + 0.6f, 0.08f, 0, (float) Math.PI * 2, 48, 6, solid(alpha(b, 0xFF)));
                        }
                        break;
                }
            } });
        }
        // glow and moving parts
        glowBegin(true);
        Art.bindSprites();
        final float pulse = st == Catalog.H_SERAPHIC ? 0.65f + 0.35f * (float) Math.sin(t * 2.2f) : 0.6f;
        final float tt = t;
        if (st == Catalog.H_NEON) {
            final int col = Mesh.hsb((t * 0.12f) % 1f, 0.85f, 1f);
            white();
            now(new Build() { public void build() {
                torus(p(0, 0, 0), p(1, 0, 0), p(0, 0, 1), R, r * 0.9f, 0, (float) Math.PI * 2, 56, 10, solid(col));
                torus(p(0, 0, 0), p(1, 0, 0), p(0, 0, 1), R, r * 1.9f, 0, (float) Math.PI * 2, 56, 10, solid(alpha(col, 0x40)));
            } });
            Art.bindSprites();
        }
        cameraAxes();
        now(new Build() { public void build() {
            cell(Catalog.SP_ORB, 4);
            int gc = st == Catalog.H_NEON ? Mesh.hsb((tt * 0.12f) % 1f, 0.7f, 1f) : b;
            if (st != Catalog.H_THORN && st != Catalog.H_LAUREL) {
                for (int i = 0; i < 12; i++) {
                    double ang = Math.PI * 2 * i / 12;
                    sprite((float) Math.cos(ang) * R, 0, (float) Math.sin(ang) * R, 2.6f, 0, alpha(gc, (int) (0x70 * pulse)));
                }
            }
            if (st == Catalog.H_ORBIT) {
                cell(Catalog.SP_MOON, 4);
                for (int i = 0; i < 3; i++) {
                    double ang = tt * 1.4 + Math.PI * 2 * i / 3;
                    sprite((float) Math.cos(ang) * (R + 0.6f), (float) Math.sin(ang * 2) * 0.3f, (float) Math.sin(ang) * (R + 0.6f), 1.5f, 0, alpha(b, 0xFF));
                }
            }
            if (st == Catalog.H_STARLIT) {
                cell(Catalog.SP_STAR, 4);
                for (int i = 0; i < 8; i++) {
                    double ang = tt * 0.9 + Math.PI * 2 * i / 8;
                    float tw = 0.7f + 0.3f * (float) Math.sin(tt * 4 + i);
                    sprite((float) Math.cos(ang) * (R + 0.6f), 0, (float) Math.sin(ang) * (R + 0.6f), 1.6f * tw, (float) ang, alpha(a, 0xFF));
                }
            }
            if (st == Catalog.H_CORONA) {
                cell(Catalog.SP_SUN, 4);
                sprite(0, -0.2f, 0, 2.0f, 0, alpha(a, 0x60));
            }
        } });
        if (st == Catalog.H_CORONA) {            // rays turning in the ring's plane
            white();
            now(new Build() { public void build() {
                for (int i = 0; i < 18; i++) {
                    double ang = tt * 0.6 + Math.PI * 2 * i / 18;
                    float len = 1.2f + 0.6f * (float) Math.sin(tt * 3 + i * 1.7);
                    float[] dir = p((float) Math.cos(ang), 0, (float) Math.sin(ang)), side = p((float) -Math.sin(ang) * 0.22f, 0, (float) Math.cos(ang) * 0.22f);
                    float[] base = scale(dir, R + 0.3f), tip = scale(dir, R + 0.3f + len);
                    tri(sub(base, side), add(base, side), tip, alpha(a, 0xC0));
                }
            } });
        }
        glowEnd();
        GlStateManager.popMatrix();
    }

    private static float[] leafShape(float l, float w) {
        int n = 16;
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            o[i * 2] = (float) Math.cos(a) * l / 2;
            o[i * 2 + 1] = (float) Math.sin(a) * w / 2 * (float) Math.abs(Math.cos(a * 0.5)) * 1.3f;
        }
        return o;
    }

    // ------------------------------------------------------------------ bandanas

    private static void bandana(final Cosmetic c, final float t) {
        final int st = c.style;
        final boolean face = st == Catalog.B_FACE;
        Art.bindBandana(c);
        float scroll = c.animated ? (t * (c.id.equals("cipher") ? 0.05f : 0.025f)) % 0.25f : 0;
        float flicker = 1;
        if (c.id.equals("storm")) {
            double k = (t * 1.7) % 3.0;
            flicker = k < 0.08 || (k > 0.18 && k < 0.24) ? 1.6f : 1;
        }
        final float u0 = scroll;
        final int tint = flicker > 1 ? 0xFFFFFFFF : 0xFFE8E8E8;
        Build band = new Build() { public void build() {
            tile(u0, 0, u0 + 0.45f, face ? 0.8f : 0.35f);
            if (face) {
                roundBox(-4.66f, -3.35f, -4.66f, 4.66f, 0.2f, 4.66f, 0.35f, 3, faces(tint));
                tile(u0, 0.4f, u0 + 0.3f, 0.95f);
                extrude(p(0, 0.15f, -4.68f), p(1, 0, 0), p(0, 1, 0), new float[]{-4.2f, -0.3f, 4.2f, -0.3f, 0, 2.2f}, 0.06f, tint, tint, tint);
            } else {
                roundBox(-4.64f, -7.3f, -4.64f, 4.64f, -5.4f, 4.64f, 0.3f, 3, faces(tint));
            }
        } };
        if (c.animated) now(band); else list("bd_" + c.id, band);
        // the knot and its tails at the back of the head
        final float ky = face ? -1.6f : -6.35f;
        final boolean longTails = st == Catalog.B_LONG;
        final boolean flutter = c.animated;
        Build tails = new Build() { public void build() {
            tile(0.55f, 0.2f, 0.62f, 0.8f);
            ellipsoid(p(-0.55f, ky, 4.85f), 0.75f, 0.85f, 0.45f, 12, 8, tint);
            ellipsoid(p(0.55f, ky, 4.85f), 0.75f, 0.85f, 0.45f, 12, 8, tint);
            for (int side = -1; side <= 1; side += 2) {
                int n = 10;
                float len = longTails ? 13 : face ? 4.5f : 5.5f;
                float[][] pts = new float[n][], wid = new float[n][];
                for (int i = 0; i < n; i++) {
                    float k = i / (n - 1f);
                    float wave = flutter ? (float) Math.sin(t * 7 - k * 5 + side) * k * (longTails ? 1.6f : 0.8f) : 0;
                    float back = longTails ? k * 6.5f : k * 1.2f;
                    pts[i] = p(side * (0.4f + k * 1.1f) + wave * 0.3f, ky + 0.5f + k * len * (longTails ? 0.55f : 1), 4.9f + back + wave);
                    wid[i] = p(0.5f - k * 0.12f, 0, 0);
                }
                ribbon(pts, wid, solid(tint));
            }
        } };
        if (c.animated) now(tails); else list("bdt_" + c.id, tails);
    }

    // ------------------------------------------------------------------ scarves (body space: x -4..4, y 0..12, z -2..2)

    private static void scarf(final Cosmetic c) {
        Art.bindScarf(c);
        list("sc_" + c.id, new Build() { public void build() {
            int tint = 0xFFFFFFFF;
            tile(0, 0, 1, 0.5f);
            tube(ellipse(0, 0.95f, 0, 4.85f, 2.95f, 40, 0), new float[]{1.05f}, 14, solid(tint), false);
            tile(0, 0.5f, 1, 1);
            tube(ellipse(0, 2.05f, -0.15f, 4.55f, 2.7f, 40, 0.12f), new float[]{0.82f}, 12, solid(tint), false);
            // the tail(s) hanging down the front
            int tails = c.style == 1 ? 2 : 1;
            for (int k = 0; k < tails; k++) {
                float x = tails == 1 ? 1.7f : (k == 0 ? -1.6f : 1.6f);
                int n = 10;
                float[][] pts = new float[n][], wid = new float[n][], th = new float[n][];
                for (int i = 0; i < n; i++) {
                    float f = i / (n - 1f);
                    pts[i] = p(x + f * 0.35f * (k == 0 ? 1 : -1) * (tails == 1 ? 0.6f : 1), 1.4f + f * 8.4f, -3.45f + f * 0.85f + f * f * 0.1f);
                    wid[i] = p(1.25f, 0, 0);
                    th[i] = p(0, 0, 0.28f);
                }
                tile(0, 0, 0.55f, 0.6f);
                slab(pts, wid, th, solid(tint));
                // fringe
                int fringe = c.style == 1 ? 0xFFFFD27A : c.c(1);
                for (int f = 0; f < 6; f++) {
                    float fx = pts[n - 1][0] - 1.05f + f * 0.42f;
                    tile(0, 0, 0.1f, 0.1f);
                    tube(new float[][]{p(fx, pts[n - 1][1], pts[n - 1][2]), p(fx + 0.05f, pts[n - 1][1] + 1.1f, pts[n - 1][2] + 0.1f)}, new float[]{0.11f}, 5, solid(fringe), true);
                }
            }
        } });
    }

    /** Points round an ellipse (closed, last = first), tilted forward by {@code tilt}. */
    private static float[][] ellipse(float cx, float cy, float cz, float rx, float rz, int n, float tilt) {
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * 2 * i / n;
            float x = (float) Math.cos(a) * rx, z = (float) Math.sin(a) * rz;
            p[i] = p(cx + x, cy - z * tilt, cz + z);
        }
        return p;
    }

    // ------------------------------------------------------------------ gloves (arm space)

    private static void glove(final Cosmetic c, final boolean right, final boolean slim) {
        Art.bindMaterials();
        list("gl_" + c.id + (right ? "R" : "L") + (slim ? "s" : "w"), new Build() { public void build() {
            float x0 = right ? (slim ? -2 : -3) : -1, x1 = right ? 1 : (slim ? 2 : 3);
            float outer = right ? x0 : x1, sgn = right ? -1 : 1;
            int a = c.c(0), b = c.c(1), d = c.c(2);
            switch (c.style) {
                case Catalog.G_BOXING:
                    cell(Art.M_LEATHER, 4);
                    roundBox(x0 - 0.9f, 6.9f, -2.9f, x1 + 0.9f, 11.6f, 2.9f, 1.7f, 5, faces(a));
                    cell(Art.M_FABRIC, 4);
                    roundBox(x0 - 0.55f, 5.6f, -2.55f, x1 + 0.55f, 7.4f, 2.55f, 0.45f, 3, faces(b));
                    break;
                case Catalog.G_GAUNTLET:
                    cell(Art.M_GOLD, 4);
                    roundBox(x0 - 0.42f, 6.6f, -2.42f, x1 + 0.42f, 10.4f, 2.42f, 0.45f, 3, faces(a));
                    roundBox(x0 - 0.8f, 5.4f, -2.8f, x1 + 0.8f, 7.0f, 2.8f, 0.5f, 3, faces(Mesh.shade(a, 0.85f)));
                    cell(Art.M_METAL, 4);
                    extrude(p(outer + sgn * 0.47f, 8.4f, 0), p(0, 0, 1), p(0, 1, 0), circle(1.2f, 24), 0.12f, b, b, b);
                    for (int i = 0; i < 8; i++) {
                        double ang = Math.PI * 2 * i / 8;
                        float zz = (float) Math.cos(ang), yy = (float) Math.sin(ang);
                        tube(new float[][]{p(outer + sgn * 0.5f, 8.4f + yy * 1.35f, zz * 1.35f), p(outer + sgn * 0.5f, 8.4f + yy * 1.85f, zz * 1.85f)}, new float[]{0.14f, 0.04f}, 5, solid(d), false);
                    }
                    break;
                case Catalog.G_MITTEN:
                    cell(Art.M_KNIT, 4);
                    roundBox(x0 - 0.45f, 6.8f, -2.45f, x1 + 0.45f, 10.8f, 2.45f, 1.0f, 4, faces(a));
                    ellipsoid(p((x0 + x1) / 2 - sgn * 0.6f, 8.6f, -2.6f), 0.8f, 1.3f, 0.7f, 12, 8, a);
                    cell(Art.M_SUEDE, 4);
                    roundBox(x0 - 0.75f, 5.9f, -2.75f, x1 + 0.75f, 7.3f, 2.75f, 0.65f, 4, faces(b));
                    break;
                case Catalog.G_CYBER:
                    cell(Art.M_CARBON, 4);
                    roundBox(x0 - 0.35f, 6.4f, -2.35f, x1 + 0.35f, 10.35f, 2.35f, 0.3f, 3, faces(a));
                    roundBox(x0 - 0.55f, 6.0f, -2.55f, x1 + 0.55f, 6.9f, 2.55f, 0.3f, 3, faces(d));
                    break;
                case Catalog.G_FINGERLESS:
                default:
                    cell(Art.M_LEATHER, 4);
                    roundBox(x0 - 0.33f, 6.7f, -2.33f, x1 + 0.33f, 9.35f, 2.33f, 0.35f, 3, faces(a));
                    roundBox(x0 - 0.5f, 6.2f, -2.5f, x1 + 0.5f, 7.1f, 2.5f, 0.35f, 3, faces(b));
                    cell(Art.M_METAL, 4);
                    sphere(p(outer + sgn * 0.4f, 7.8f, 0), 0.35f, 10, 6, d);
                    break;
            }
        } });
        if (c.style == Catalog.G_CYBER) {
            final float x0 = right ? (slim ? -2 : -3) : -1, x1 = right ? 1 : (slim ? 2 : 3);
            glowBegin(true);
            white();
            list("glg_" + c.id + (right ? "R" : "L") + (slim ? "s" : "w"), new Build() { public void build() {
                int g = alpha(c.c(1), 0xE0);
                for (int s = -1; s <= 1; s += 2) {
                    float x = s < 0 ? x0 - 0.37f : x1 + 0.37f;
                    tube(new float[][]{p(x, 6.9f, -1.4f), p(x, 9.8f, -1.4f)}, new float[]{0.09f}, 5, solid(g), true);
                    tube(new float[][]{p(x, 6.9f, 1.4f), p(x, 9.8f, 1.4f)}, new float[]{0.09f}, 5, solid(g), true);
                }
                tube(new float[][]{p(x0 - 0.38f, 10.4f, -2.38f), p(x1 + 0.38f, 10.4f, -2.38f)}, new float[]{0.08f}, 5, solid(g), true);
            } });
            glowEnd();
        }
    }

    // ------------------------------------------------------------------ shoes (leg space: x -2..2, y 0..12, z -2..2)

    private static void shoe(final Cosmetic c, final boolean right) {
        final boolean checker = c.style == Catalog.S_SLIPON;
        if (checker) Art.bindBandana(Catalog.get(Slot.BANDANA, "checker")); else Art.bindMaterials();
        list("sh_" + c.id + (right ? "R" : "L"), new Build() { public void build() {
            int up = c.c(0), sole = c.c(1), x = c.c(2);
            float sgn = right ? -1 : 1;
            switch (c.style) {
                case Catalog.S_HIGHTOP:
                    cell(Art.M_FABRIC, 4);
                    roundBox(-2.42f, 7.6f, -2.95f, 2.42f, 11.6f, 2.42f, 0.7f, 4, faces(up));
                    cell(Art.M_RUBBER, 4);
                    roundBox(-2.5f, 11.1f, -3.05f, 2.5f, 12.0f, 2.5f, 0.35f, 3, faces(x));
                    roundBox(-2.46f, 10.4f, -3.0f, 2.46f, 11.2f, -1.6f, 0.4f, 3, faces(x));      // toe cap
                    cell(Art.M_PLAIN, 4);
                    tube(new float[][]{p(sgn * 2.46f, 10.6f, 1.8f), p(sgn * 2.47f, 9.2f, 0), p(sgn * 2.47f, 8.4f, -1.2f)}, new float[]{0.22f}, 6, solid(sole), true);
                    laces(-2.2f, 7.9f, 9.6f, x);
                    break;
                case Catalog.S_BOOT:
                    cell(c.id.equals("lava") ? Art.M_RUBBER : Art.M_LEATHER, 4);
                    roundBox(-2.45f, 6.8f, -3.0f, 2.45f, 11.5f, 2.45f, 0.75f, 4, faces(up));
                    cell(Art.M_RUBBER, 4);
                    roundBox(-2.6f, 11.0f, -3.15f, 2.6f, 12.0f, 2.6f, 0.3f, 3, faces(sole));
                    for (int i = 0; i < 6; i++) roundBox(-2.62f, 11.75f, -2.9f + i * 0.95f, 2.62f, 12.02f, -2.55f + i * 0.95f, 0.1f, 2, faces(Mesh.shade(sole, 0.7f)));
                    if (!c.id.equals("lava")) laces(-2.25f, 7.2f, 9.8f, x);
                    break;
                case Catalog.S_COWBOY:
                    cell(Art.M_LEATHER, 4);
                    roundBox(-2.42f, 5.2f, -2.42f, 2.42f, 11.4f, 2.42f, 0.6f, 4, faces(up));
                    roundBox(-1.9f, 9.6f, -3.9f, 1.9f, 11.5f, -1.0f, 0.9f, 4, faces(up));      // pointed toe
                    cell(Art.M_WOOD, 4);
                    roundBox(-2.0f, 10.8f, 1.0f, 2.0f, 12.0f, 2.45f, 0.2f, 2, faces(sole));      // heel
                    roundBox(-2.0f, 11.4f, -3.9f, 2.0f, 12.0f, 1.0f, 0.2f, 2, faces(sole));
                    cell(Art.M_PLAIN, 4);
                    for (int s = -1; s <= 1; s += 2) {
                        float[][] st = new float[8][];
                        for (int i = 0; i < 8; i++) st[i] = p(s * 2.45f, 6.0f + i * 0.5f, (float) Math.sin(i * 0.9) * 0.9f);
                        tube(st, new float[]{0.1f}, 5, solid(x), true);
                    }
                    break;
                case Catalog.S_MOON:
                    cell(Art.M_PLASTIC, 4);
                    roundBox(-3.0f, 6.4f, -3.4f, 3.0f, 11.4f, 3.0f, 1.8f, 5, faces(up));
                    cell(Art.M_RUBBER, 4);
                    roundBox(-3.1f, 10.9f, -3.5f, 3.1f, 12.0f, 3.1f, 0.5f, 3, faces(sole));
                    for (int i = 0; i < 3; i++)
                        torus(p(0, 7.6f + i * 1.2f, -0.2f), p(1, 0, 0), p(0, 0, 1), 2.95f, 0.18f, 0, (float) Math.PI * 2, 32, 6, solid(x));
                    break;
                case Catalog.S_SLIPON:
                    tile(0, 0, 0.3f, 0.6f);
                    roundBox(-2.4f, 9.6f, -3.0f, 2.4f, 11.6f, 2.4f, 0.8f, 4, faces(0xFFFFFFFF));
                    tile(0.9f, 0.45f, 0.95f, 0.5f);
                    roundBox(-2.5f, 11.1f, -3.1f, 2.5f, 12.0f, 2.5f, 0.35f, 3, faces(0xFFF4F4F4));
                    break;
                case Catalog.S_SNEAKER:
                default:
                    cell(Art.M_MESH, 4);
                    roundBox(-2.4f, 9.2f, -3.0f, 2.4f, 11.6f, 2.4f, 0.8f, 4, faces(up));
                    cell(Art.M_RUBBER, 4);
                    float soleTop = c.id.equals("cloud") ? 10.6f : 11.15f;
                    roundBox(-2.55f, soleTop, -3.1f, 2.55f, 12.0f, 2.55f, c.id.equals("cloud") ? 0.6f : 0.38f, 3, faces(x));
                    cell(Art.M_PLAIN, 4);
                    // a sweeping side stripe
                    float[][] sw = new float[10][], ww = new float[10][];
                    for (int i = 0; i < 10; i++) {
                        float k = i / 9f;
                        sw[i] = p(sgn * 2.43f, 10.8f - k * 1.0f + (float) Math.sin(k * 3) * 0.25f, 1.9f - k * 4.0f);
                        ww[i] = p(0, 0.28f - k * 0.18f, 0);
                    }
                    ribbon(sw, ww, solid(sole));
                    // heel tab
                    roundBox(-0.8f, 8.7f, 2.2f, 0.8f, 10.2f, 2.75f, 0.25f, 2, faces(sole));
                    laces(-2.15f, 9.4f, 10.4f, sole == 0xFFFFFFFF ? x : 0xFFFFFFFF);
                    break;
            }
        } });
        if (c.id.equals("lava")) {
            glowBegin(true);
            white();
            list("shg_lava" + (right ? "R" : "L"), new Build() { public void build() {
                for (int i = 0; i < 9; i++) {
                    float[][] cr = new float[4][];
                    float side = i % 2 == 0 ? 2.47f : -2.47f;
                    float y = 7.2f + Paint.rnd(i, 51) * 3.6f, z = -2.4f + Paint.rnd(i, 52) * 4.4f;
                    for (int k = 0; k < 4; k++) cr[k] = p(side, y + (Paint.rnd(i * 4 + k, 53) - 0.5f) * 1.4f * k, z + (Paint.rnd(i * 4 + k, 54) - 0.5f) * 1.6f * k);
                    tube(cr, new float[]{0.12f, 0.08f, 0.05f, 0.02f}, 5, solid(0xE0FF6A1E), true);
                }
            } });
            glowEnd();
        }
    }

    private static void laces(float zFront, float y0, float y1, int col) {
        for (int i = 0; i < 3; i++) {
            float y = y0 + (y1 - y0) * i / 2.6f + 0.3f;
            float z = zFront - 0.88f + i * 0.08f;
            tube(new float[][]{p(-1.1f, y, z), p(0, y - 0.1f, z - 0.12f), p(1.1f, y, z)}, new float[]{0.15f}, 6, solid(col), true);
        }
    }

    // ------------------------------------------------------------------ wings (body space; they hinge on the shoulder blades)

    private static void wings(final Cosmetic c, Motion mo, float t) {
        Art.bindWing(c);
        boolean air = true;                // always the steady flying beat, whatever the wearer does
        float speed, amp, base;
        switch (c.style) {
            case Catalog.W_BUTTERFLY: speed = air ? 11 : 3.2f; amp = air ? 34 : 16; base = 28; break;
            case Catalog.W_MECH: speed = air ? 6 : 1.4f; amp = air ? 22 : 5; base = 30; break;
            case Catalog.W_BLADES: speed = air ? 6 : 1.6f; amp = air ? 24 : 7; base = 22; break;
            case Catalog.W_MEMBRANE: speed = air ? 7.5f : 2.0f; amp = air ? 32 : 9; base = 34; break;
            default: speed = air ? 8 : 2.2f; amp = air ? 30 : 10; base = 32; break;
        }
        float beat = (float) Math.sin(t * speed);
        float sweep = base - amp * beat;
        float fold = c.style == Catalog.W_BUTTERFLY ? 4 : 14 + 10 * (float) Math.sin(t * speed - 0.8f) * (1 - mo.dead);
        float lift = c.style == Catalog.W_BUTTERFLY ? 12 : 18 + (air ? 10 * beat : 0);
        final float L = c.style == Catalog.W_BUTTERFLY ? 15 : 19, H = c.style == Catalog.W_BUTTERFLY ? 15 : 17;

        GlStateManager.enableBlend();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        // Keep them out of the body: they start behind the jacket (or the chestplate), through the cape, never fold flatter
        // than a little off the back, and lean back out of the way of the arms while the wearer runs.
        final float hinge = mo.cape ? 1.7f : 1.2f, out = (mo.chestplate ? 3.4f : 2.85f) + (mo.cape ? 0.75f : 0);
        double arm = Math.min(1, mo.speed) * 1.0;
        float least = Math.max(14, Math.min(58, (float) Math.toDegrees(Math.atan((9 * Math.sin(arm) + 2.3 * Math.cos(arm) - out) / 2.8))));
        float range = Math.min(2 * amp, 82 - least);
        sweep = least + range * (0.5f - 0.5f * beat);
        lift += 10 * Math.min(1, mo.speed);
        // turning the wing up would push its top corner back through the spine: move it out by as much
        sweep += (80 - sweep) * mo.dead;
        lift += (6 - lift) * mo.dead;
        final float shift = 4.2f * (float) Math.sin(Math.toRadians(Math.max(0, lift)));
        for (int side = -1; side <= 1; side += 2) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(side * hinge, 2.6f, out);
            if (side < 0) GlStateManager.scale(-1, 1, 1);
            GlStateManager.rotate(-sweep, 0, 1, 0);
            GlStateManager.translate(shift, 0, 0);
            GlStateManager.rotate(-lift, 0, 0, 1);
            wingSegment(c.id + "_in", 0, L / 2, 0, 0.5f, H);
            GlStateManager.translate(L / 2, 0, 0);
            GlStateManager.rotate(-fold, 0, 1, 0);
            wingSegment(c.id + "_out", 0, L / 2, 0.5f, 1, H);
            GlStateManager.popMatrix();
        }
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.02f);
        if (c.id.equals("phoenix") || c.id.equals("daybreak") || c.id.equals("solar") || c.id.equals("circuit") || c.id.equals("frostbite")) {
            // a glowing copy on top, breathing with the beat
            glowBegin(true);
            float k = c.id.equals("circuit") ? 0.35f + 0.25f * (float) Math.sin(t * 5) : 0.3f + 0.2f * beat;
            GlStateManager.color(1, 1, 1, k);
            Art.bindWing(c);
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * hinge, 2.6f, out);
                if (side < 0) GlStateManager.scale(-1, 1, 1);
                GlStateManager.rotate(-sweep, 0, 1, 0);
                GlStateManager.translate(shift, 0, 0);
                GlStateManager.rotate(-lift, 0, 0, 1);
                wingSegment(c.id + "_in", 0, L / 2, 0, 0.5f, H);
                GlStateManager.translate(L / 2, 0, 0);
                GlStateManager.rotate(-fold, 0, 1, 0);
                wingSegment(c.id + "_out", 0, L / 2, 0.5f, 1, H);
                GlStateManager.popMatrix();
            }
            GlStateManager.color(1, 1, 1, 1);
            glowEnd();
        }
    }

    /** One flat piece of a wing from x0 to x1 (pixels), showing texture u0..u1; the arm line sits at y = -3.7. */
    private static void wingSegment(String key, final float x0, final float x1, final float u0, final float u1, final float H) {
        list("wg_" + key, new Build() { public void build() {
            tile(u0, 0, u1, 1);
            float top = -0.22f * H - 0.3f, bot = top + H;
            quadUV(p(x0, top, 0), p(x1, top, 0), p(x1, bot, 0), p(x0, bot, 0), 0, 0, 1, 1, 0xFFFFFFFF);
        } });
    }

    // ------------------------------------------------------------------ auras (model space in pixels; feet at y = 24)

    private static void aura(final Cosmetic c, final float t) {
        final int obj = c.c(0), cloud = c.c(1), accent = c.c(2);
        final int sp = c.style;
        Art.bindSprites();
        cameraAxes();
        glowBegin(false);
        GlStateManager.disableLighting();
        // the coloured cloud: soft puffs drifting round the feet and up the body
        now(new Build() { public void build() {
            cell(Catalog.SP_PUFF, 4);
            for (int i = 0; i < 14; i++) {
                float ang = t * (0.35f + (i % 3) * 0.08f) + i * 0.9f;
                float r = 9 + (i % 4) * 2.2f + (float) Math.sin(t * 0.7f + i) * 1.2f;
                float y = 23.5f - (i % 5) * 2.4f - (float) Math.sin(t * 0.5f + i * 1.3f) * 1.2f;
                float size = 9 + (i % 3) * 3 + (float) Math.sin(t + i) * 1.5f;
                int a = (int) (0x48 - (24 - y) * 2.0f);
                sprite((float) Math.cos(ang) * r, y, (float) Math.sin(ang) * r, size, ang * 0.3f, alpha(i % 4 == 0 ? accent : cloud, a));
            }
        } });
        boolean additive = sp == Catalog.SP_SUN || sp == Catalog.SP_STAR || sp == Catalog.SP_SPARK || sp == Catalog.SP_ORB
                || sp == Catalog.SP_RUNE || sp == Catalog.SP_FLAME || sp == Catalog.SP_GEM || sp == Catalog.SP_NOTE || sp == Catalog.SP_SNOW;
        if (additive) GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        else GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        now(new Build() { public void build() {
            cell(sp, 4);
            int n = 10;
            for (int i = 0; i < n; i++) {
                float ph = i / (float) n;
                float x, y, z, size = 3.2f + (i % 3) * 0.8f, rot = 0, alphaK = 1;
                switch (sp) {
                    case Catalog.SP_PETAL: case Catalog.SP_LEAF: case Catalog.SP_SNOW: {          // drifting down in a spiral
                        float k = ((t * 0.18f + ph) % 1f);
                        float ang = t * 0.8f + i * 2.4f;
                        float r = 11 + (float) Math.sin(i * 1.7f) * 3;
                        x = (float) Math.cos(ang) * r; z = (float) Math.sin(ang) * r; y = -6 + k * 30;
                        rot = t * (1.5f + i % 3) + i;
                        alphaK = Math.min(1, Math.min(k * 6, (1 - k) * 6));
                        break;
                    }
                    case Catalog.SP_BUBBLE: case Catalog.SP_FLAME: case Catalog.SP_NOTE: case Catalog.SP_HEART: {      // rising
                        float k = ((t * 0.22f + ph * 1.37f) % 1f);
                        float ang = i * 2.399f + (float) Math.sin(t * 0.6f + i) * 0.5f;
                        float r = 10 + (i % 3) * 2;
                        x = (float) Math.cos(ang) * r; z = (float) Math.sin(ang) * r; y = 24 - k * 30;
                        rot = (float) Math.sin(t * 2 + i) * 0.4f;
                        alphaK = Math.min(1, Math.min(k * 5, (1 - k) * 4));
                        if (sp == Catalog.SP_FLAME) size *= 1.2f - k * 0.5f;
                        break;
                    }
                    case Catalog.SP_STAR: {          // a rising spiral
                        float k = ((t * 0.15f + ph) % 1f);
                        float ang = k * 12 + i;
                        x = (float) Math.cos(ang) * 12; z = (float) Math.sin(ang) * 12; y = 24 - k * 32;
                        rot = t * 2 + i;
                        alphaK = Math.min(1, Math.min(k * 5, (1 - k) * 5)) * (0.7f + 0.3f * (float) Math.sin(t * 6 + i));
                        break;
                    }
                    case Catalog.SP_SPARK: {         // flickering around you
                        float ang = i * 2.399f + (float) Math.floor(t * 4 + i) * 1.3f;
                        x = (float) Math.cos(ang) * 11; z = (float) Math.sin(ang) * 11; y = 4 + ((i * 7) % 18);
                        rot = (float) Math.floor(t * 4 + i) * 0.8f;
                        alphaK = (Math.sin(t * 23 + i * 5) > 0.2) ? 1 : 0.15f;
                        break;
                    }
                    case Catalog.SP_BUTTERFLY: {      // fluttering orbits at different heights
                        float ang = t * (0.6f + (i % 3) * 0.15f) + i * 2.1f;
                        float r = 10 + (i % 4) * 1.6f;
                        x = (float) Math.cos(ang) * r; z = (float) Math.sin(ang) * r; y = 4 + (i % 5) * 4 + (float) Math.sin(t * 3 + i) * 1.5f;
                        size *= 0.75f + 0.25f * Math.abs((float) Math.sin(t * 14 + i));        // wings beating
                        break;
                    }
                    case Catalog.SP_ORB: {            // dark orbs pulled in and out
                        float ang = t * 1.1f + i * 0.628f;
                        float r = 8 + 5 * (0.5f + 0.5f * (float) Math.sin(t * 1.4f + i));
                        x = (float) Math.cos(ang) * r; z = (float) Math.sin(ang) * r; y = 6 + (i % 5) * 3.5f;
                        size *= 0.8f + 0.3f * (float) Math.sin(t * 3 + i);
                        break;
                    }
                    default: {                        // a steady orbit on two tilted rings
                        float ang = t * 0.9f * (i % 2 == 0 ? 1 : -0.8f) + i * 1.256f;
                        float r = 12.5f;
                        x = (float) Math.cos(ang) * r; z = (float) Math.sin(ang) * r;
                        y = 12 + (float) Math.sin(ang + (i % 2) * 2) * 5 - (i % 2) * 4;
                        rot = sp == Catalog.SP_RUNE || sp == Catalog.SP_GEM ? t * 0.8f + i : 0;
                        size *= sp == Catalog.SP_SUN ? 1.1f : 1;
                        break;
                    }
                }
                sprite(x, y, z, size, rot, alpha(i % 4 == 3 ? accent : obj, (int) (0xF0 * alphaK)));
            }
            // small sparkles along with them
            cell(Catalog.SP_ORB, 4);
            for (int i = 0; i < 8; i++) {
                float ang = t * 0.5f + i * 0.785f;
                float y = 24 - ((t * 3 + i * 4) % 28);
                sprite((float) Math.cos(ang) * 8, y, (float) Math.sin(ang) * 8, 1.2f, 0, alpha(accent, (int) (0x90 * Math.max(0, Math.sin((y / 28) * Math.PI)))));
            }
        } });
        glowEnd();
    }

    // ------------------------------------------------------------------ outlines

    static float[] circle(float r, int n) {
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) { double a = Math.PI * 2 * i / n; o[i * 2] = (float) Math.cos(a) * r; o[i * 2 + 1] = (float) Math.sin(a) * r; }
        return o;
    }

    static float[] superellipse(float rx, float ry, float e, int n) {
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, c = Math.cos(a), s = Math.sin(a);
            o[i * 2] = (float) (Math.signum(c) * Math.pow(Math.abs(c), 2 / e)) * rx;
            o[i * 2 + 1] = (float) (Math.signum(s) * Math.pow(Math.abs(s), 2 / e)) * ry;
        }
        return o;
    }

    /** An outline as a closed loop of 3D points in a plane facing the front, centred at (cx, cy, z). */
    static float[][] loop(float[] o, float cx, float cy, float z) {
        int n = o.length / 2;
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) p[i] = p(cx + o[(i % n) * 2], cy + o[(i % n) * 2 + 1], z);
        return p;
    }
}
