package com.sunclient.cosmetic;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;

import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.sunclient.cosmetic.Paint.*;

/**
 * The pets: small block-built animals in the 64 x 32 texture layout, painted at 4096 x 2048 (fur strokes, eyes with
 * highlights, scales). Model space like a mob: y down, feet at y = 24, facing -z. {@link Anim} poses it: walking,
 * idling, and the five pet emotes.
 */
public final class PetModel extends ModelBase {
    /** One block-part: texture corner, box (relative to its pivot), pivot, parent and resting angles. */
    private static final class Part {
        final String name, parent;
        final int u, v, w, h, d;
        final float bx, by, bz, px, py, pz, rx, ry, rz;
        ModelRenderer r;

        Part(String name, String parent, int u, int v, float bx, float by, float bz, int w, int h, int d, float px, float py, float pz, float rx, float ry, float rz) {
            this.name = name; this.parent = parent; this.u = u; this.v = v; this.bx = bx; this.by = by; this.bz = bz; this.w = w; this.h = h; this.d = d;
            this.px = px; this.py = py; this.pz = pz; this.rx = rx; this.ry = ry; this.rz = rz;
        }
    }

    public final int kind;
    private final List<Part> parts = new ArrayList<Part>();
    private final Map<String, Part> byName = new HashMap<String, Part>();
    private final List<ModelRenderer> roots = new ArrayList<ModelRenderer>();

    private static final Map<Integer, PetModel> MODELS = new HashMap<Integer, PetModel>();

    public static PetModel of(int kind) {
        PetModel m = MODELS.get(kind);
        if (m == null) { m = new PetModel(kind); MODELS.put(kind, m); }
        return m;
    }

    private PetModel(int kind) {
        this.kind = kind;
        textureWidth = 64;
        textureHeight = 32;
        for (Part p : layout(kind)) {
            ModelRenderer r = new ModelRenderer(this, p.u, p.v);
            r.addBox(p.bx, p.by, p.bz, p.w, p.h, p.d);
            r.setRotationPoint(p.px, p.py, p.pz);
            p.r = r;
            parts.add(p);
            byName.put(p.name, p);
        }
        for (Part p : parts) {
            if (p.parent == null) roots.add(p.r);
            else byName.get(p.parent).r.addChild(p.r);
        }
    }

    private static List<Part> layout(int kind) {
        List<Part> l = new ArrayList<Part>();
        switch (kind) {
            case Catalog.PET_CAT:
                l.add(new Part("body", null, 0, 0, -2, -2, -3.5f, 4, 4, 7, 0, 18, 0, 0, 0, 0));
                l.add(new Part("head", null, 22, 0, -2.5f, -3.5f, -4, 5, 4, 4, 0, 17.3f, -3.2f, 0, 0, 0));
                l.add(new Part("snout", "head", 0, 11, -1, -0.5f, -1, 2, 1, 1, 0, -0.3f, -4, 0, 0, 0));
                l.add(new Part("earL", "head", 10, 11, -1, -2, -0.5f, 2, 2, 1, -1.5f, -3.5f, -1.8f, 0, 0, -0.2f));
                l.add(new Part("earR", "head", 16, 11, -1, -2, -0.5f, 2, 2, 1, 1.5f, -3.5f, -1.8f, 0, 0, 0.2f));
                l.add(new Part("tail", "body", 40, 0, -0.5f, -0.5f, 0, 1, 1, 7, 0, -1.4f, 3.4f, 0.9f, 0, 0));
                addLegs(l, 22, 11, 30, 11, 20, 2.3f, 4);
                break;
            case Catalog.PET_PENGUIN:
                l.add(new Part("body", null, 0, 0, -2.5f, -7, -2, 5, 7, 4, 0, 23, 0, 0, 0, 0));
                l.add(new Part("head", "body", 22, 0, -2, -4, -2, 4, 4, 4, 0, -7, 0, 0, 0, 0));
                l.add(new Part("snout", "head", 0, 11, -1, -1, -2, 2, 1, 2, 0, -1.5f, -2, 0, 0, 0));
                l.add(new Part("flipL", "body", 10, 11, -1, 0, -1, 1, 5, 2, -2.5f, -6.5f, 0, 0, 0, 0.2f));
                l.add(new Part("flipR", "body", 16, 11, 0, 0, -1, 1, 5, 2, 2.5f, -6.5f, 0, 0, 0, -0.2f));
                l.add(new Part("footL", null, 22, 11, -1, 0, -2, 2, 1, 3, -1.2f, 23, -0.4f, 0, 0, 0));
                l.add(new Part("footR", null, 32, 11, -1, 0, -2, 2, 1, 3, 1.2f, 23, -0.4f, 0, 0, 0));
                break;
            case Catalog.PET_DRAGON:
                l.add(new Part("body", null, 0, 0, -2, -2, -3, 4, 4, 6, 0, 19, 0, 0, 0, 0));
                l.add(new Part("head", null, 20, 0, -2, -3, -4, 4, 3, 4, 0, 18, -2.8f, 0, 0, 0));
                l.add(new Part("snout", "head", 0, 11, -1, -1, -2, 2, 2, 2, 0, -0.8f, -4, 0, 0, 0));
                l.add(new Part("earL", "head", 8, 11, -0.5f, -2, 0, 1, 2, 1, -1.2f, -3, -1.5f, -0.6f, 0, 0));
                l.add(new Part("earR", "head", 12, 11, -0.5f, -2, 0, 1, 2, 1, 1.2f, -3, -1.5f, -0.6f, 0, 0));
                l.add(new Part("tail", "body", 36, 0, -1, -1, 0, 2, 2, 6, 0, -0.5f, 3, 0.25f, 0, 0));
                l.add(new Part("tail2", "tail", 52, 0, -0.5f, -0.5f, 0, 1, 1, 4, 0, 0, 6, -0.3f, 0, 0));
                l.add(new Part("wingL", "body", 32, 11, -6, 0, 0, 6, 1, 5, -2, -2, -1.5f, 0, 0, 0.35f));
                l.add(new Part("wingR", "body", 32, 17, 0, 0, 0, 6, 1, 5, 2, -2, -1.5f, 0, 0, -0.35f));
                addLegs(l, 16, 11, 24, 11, 21, 2.1f, 3);
                break;
            case Catalog.PET_BUNNY:
                l.add(new Part("body", null, 0, 0, -2, -2.5f, -2.5f, 4, 5, 5, 0, 19.5f, 0.6f, -0.25f, 0, 0));
                l.add(new Part("head", null, 18, 0, -2, -3.5f, -3.5f, 4, 4, 4, 0, 17.6f, -1.6f, 0, 0, 0));
                l.add(new Part("earL", "head", 34, 0, -1, -5, -0.5f, 2, 5, 1, -1.1f, -3.5f, -1.6f, -0.15f, 0, -0.18f));
                l.add(new Part("earR", "head", 40, 0, -1, -5, -0.5f, 2, 5, 1, 1.1f, -3.5f, -1.6f, -0.15f, 0, 0.18f));
                l.add(new Part("tail", "body", 46, 0, -1, -1, 0, 2, 2, 2, 0, 0.6f, 2.3f, 0, 0, 0));
                l.add(new Part("legBL", null, 0, 11, -1, 0, -2, 2, 2, 4, -1.5f, 22, 1.2f, 0, 0, 0));
                l.add(new Part("legBR", null, 12, 11, -1, 0, -2, 2, 2, 4, 1.5f, 22, 1.2f, 0, 0, 0));
                l.add(new Part("legFL", null, 24, 11, -0.5f, 0, -0.5f, 1, 3, 1, -1.1f, 21, -1.8f, 0, 0, 0));
                l.add(new Part("legFR", null, 28, 11, -0.5f, 0, -0.5f, 1, 3, 1, 1.1f, 21, -1.8f, 0, 0, 0));
                break;
            case Catalog.PET_FOX:
            default:
                l.add(new Part("body", null, 0, 0, -2, -2, -3.5f, 4, 4, 7, 0, 18, 0, 0, 0, 0));
                l.add(new Part("head", null, 22, 0, -2.5f, -3, -4, 5, 4, 4, 0, 17, -3.2f, 0, 0, 0));
                l.add(new Part("snout", "head", 0, 11, -1.5f, -1, -2, 3, 2, 2, 0, 0, -4, 0, 0, 0));
                l.add(new Part("earL", "head", 10, 11, -1, -2, -0.5f, 2, 2, 1, -1.5f, -3, -2, 0, 0, 0));
                l.add(new Part("earR", "head", 16, 11, -1, -2, -0.5f, 2, 2, 1, 1.5f, -3, -2, 0, 0, 0));
                l.add(new Part("tail", "body", 40, 0, -1.5f, -1.5f, 0, 3, 3, 6, 0, -1, 3.3f, 0.2f, 0, 0));
                addLegs(l, 22, 11, 30, 11, 20, 2.3f, 4);
                break;
        }
        return l;
    }

    private static void addLegs(List<Part> l, int bu, int bv, int fu, int fv, float y, float z, int h) {
        l.add(new Part("legFL", null, fu, fv, -1, 0, -1, 2, h, 2, -1.2f, y, -z, 0, 0, 0));
        l.add(new Part("legFR", null, fu, fv, -1, 0, -1, 2, h, 2, 1.2f, y, -z, 0, 0, 0));
        l.add(new Part("legBL", null, bu, bv, -1, 0, -1, 2, h, 2, -1.2f, y, z, 0, 0, 0));
        l.add(new Part("legBR", null, bu, bv, -1, 0, -1, 2, h, 2, 1.2f, y, z, 0, 0, 0));
    }

    // ------------------------------------------------------------------ posing

    /** What the pet is doing this frame. */
    public static final class Anim {
        /** Walk cycle position and how much it walks (0..1). */
        public float walk, walkAmt;
        /** Seconds, for idle motion. */
        public float time;
        /** Head turn (degrees) and look up/down. */
        public float headYaw, headPitch;
        /** 1 = full size. */
        public float size = 1;
        /** Playing pet emote (Catalog pet emote style) and its time; -1 none. */
        public int emote = -1;
        public float emoteT;
        /** Climbing a block / flying: 0..1. */
        public float hop, fly;
        /** Filled in by pose(): the whole model's extra lift (pixels), spin and flip (degrees), lying down. */
        float lift, spin, flip, roll;
    }

    public static float emoteLength(int e) {
        switch (e) {
            case 0: return 4.0f;
            case 1: return 1.8f;
            case 2: return 1.4f;
            case 3: return 6.0f;
            case 4: return 3.0f;
            default: return 0;
        }
    }

    private void reset() {
        for (Part p : parts) {
            p.r.rotateAngleX = p.rx; p.r.rotateAngleY = p.ry; p.r.rotateAngleZ = p.rz;
            p.r.rotationPointX = p.px; p.r.rotationPointY = p.py; p.r.rotationPointZ = p.pz;
        }
    }

    private ModelRenderer r(String n) { Part p = byName.get(n); return p == null ? null : p.r; }

    private void rot(String n, float x, float y, float z) {
        ModelRenderer m = r(n);
        if (m == null) return;
        m.rotateAngleX += x; m.rotateAngleY += y; m.rotateAngleZ += z;
    }

    private void move(String n, float x, float y, float z) {
        ModelRenderer m = r(n);
        if (m == null) return;
        m.rotationPointX += x; m.rotationPointY += y; m.rotationPointZ += z;
    }

    void pose(Anim a) {
        reset();
        float t = a.time, w = a.walk, amt = Math.min(1, a.walkAmt);
        a.lift = 0; a.spin = 0; a.flip = 0; a.roll = 0;
        rot("head", (float) Math.toRadians(a.headPitch), (float) Math.toRadians(a.headYaw), 0);
        float breathe = (float) Math.sin(t * 2.2f) * 0.25f;
        switch (kind) {
            case Catalog.PET_PENGUIN: {
                float s = (float) Math.sin(w * 0.9f);
                a.roll = s * 9 * amt + (float) Math.sin(t * 1.6f) * 1.5f;
                move("footL", 0, 0, s * 1.2f * amt);
                move("footR", 0, 0, -s * 1.2f * amt);
                rot("flipL", 0, 0, 0.25f * amt + (float) Math.sin(t * 2) * 0.05f);
                rot("flipR", 0, 0, -0.25f * amt - (float) Math.sin(t * 2) * 0.05f);
                break;
            }
            case Catalog.PET_BUNNY: {
                float hopPh = (w * 0.45f) % ((float) Math.PI * 2);
                float hop = (float) Math.max(0, Math.sin(hopPh)) * amt;
                a.lift = hop * 3.2f;
                rot("legBL", -hop * 0.9f, 0, 0); rot("legBR", -hop * 0.9f, 0, 0);
                rot("legFL", hop * 0.7f, 0, 0); rot("legFR", hop * 0.7f, 0, 0);
                rot("body", -hop * 0.25f, 0, 0);
                float twitch = (t % 3.3f) < 0.2f ? 0.25f : 0;
                rot("earL", -hop * 0.4f + twitch, 0, 0);
                rot("earR", -hop * 0.4f, 0, 0);
                move("head", 0, breathe * 0.3f, 0);
                break;
            }
            default: {
                float s = (float) Math.cos(w * 0.6662f) * 1.2f * amt;
                rot("legFL", s, 0, 0); rot("legBR", s, 0, 0);
                rot("legFR", -s, 0, 0); rot("legBL", -s, 0, 0);
                float wag = (float) Math.sin(t * (amt > 0.3f ? 9 : 3.2f)) * (kind == Catalog.PET_CAT ? 0.35f : 0.45f);
                rot("tail", 0, wag, 0);
                if (kind == Catalog.PET_CAT) rot("tail", (float) Math.sin(t * 1.3f) * 0.15f, 0, 0);
                float twitch = (t % 4.1f) < 0.18f ? 0.3f : 0;
                rot("earL", 0, 0, -twitch); rot("earR", 0, 0, twitch);
                move("body", 0, breathe * 0.2f, 0);
                if (kind == Catalog.PET_DRAGON) {
                    float flapSpeed = a.fly > 0.1f || amt > 0.5f ? 14 : 3;
                    float flap = (float) Math.sin(t * flapSpeed) * (a.fly > 0.1f ? 0.8f : 0.25f);
                    rot("wingL", 0, 0, flap); rot("wingR", 0, 0, -flap);
                    rot("tail2", 0, wag * 0.8f, 0);
                    a.lift = a.fly * 6;
                }
                break;
            }
        }
        if (a.hop > 0) { a.lift += (float) Math.sin(a.hop * Math.PI) * 1.5f; rot("body", -0.3f * (float) Math.sin(a.hop * Math.PI * 2), 0, 0); }
        if (a.emote >= 0) emote(a);
    }

    private void emote(Anim a) {
        float e = a.emoteT, len = emoteLength(a.emote);
        float in = Math.min(1, Math.min(e / 0.3f, (len - e) / 0.3f));
        in = Math.max(0, in);
        switch (a.emote) {
            case 0: {        // sit
                if (kind == Catalog.PET_PENGUIN) { a.roll = 0; rot("head", -0.4f * in, 0, 0); rot("flipL", 0, 0, 0.6f * in * Math.abs((float) Math.sin(e * 3))); break; }
                sit(in);
                rot("head", -0.25f * in, 0, (float) Math.sin(e * 2) * 0.1f * in);
                break;
            }
            case 1: {        // chase its tail
                float k = Math.min(1, e / len);
                a.spin = k * k * (3 - 2 * k) * 720;
                a.lift = (float) Math.abs(Math.sin(k * Math.PI * 4)) * 1.2f;
                rot("head", 0, 0.5f * in, 0);
                rot("tail", 0, -0.6f * in, 0);
                break;
            }
            case 2: {        // backflip
                float k = Math.min(1, e / len);
                float air = k < 0.15f ? 0 : k > 0.9f ? 0 : (k - 0.15f) / 0.75f;
                a.lift = (float) Math.sin(air * Math.PI) * 14;
                a.flip = air * 360;
                rot("legFL", -0.9f * (air > 0 ? 1 : 0), 0, 0); rot("legFR", -0.9f * (air > 0 ? 1 : 0), 0, 0);
                break;
            }
            case 3: {        // nap
                a.lift = -2.2f * in;
                for (String leg : new String[]{"legFL", "legFR", "legBL", "legBR"}) rot(leg, -1.4f * in, 0, 0);
                rot("legFL", 0, 0.5f * in, 0); rot("legFR", 0, -0.5f * in, 0);
                rot("head", 0.35f * in, -0.6f * in, 0.3f * in);
                move("head", 0, 1.6f * in, 0);
                if (kind == Catalog.PET_PENGUIN) { a.roll = 70 * in; }
                rot("tail", 0, 1.2f * in, 0);
                move("body", 0, (float) Math.sin(e * 1.6f) * 0.25f * in, 0);
                break;
            }
            case 4: {        // love: hops in a little circle
                a.spin = (float) Math.sin(e / len * Math.PI * 2) * 40;
                a.lift = (float) Math.abs(Math.sin(e * 6.5f)) * 3 * in;
                rot("head", -0.3f * in, 0, (float) Math.sin(e * 6.5f) * 0.25f * in);
                rot("tail", 0, (float) Math.sin(e * 18) * 0.6f, 0);
                break;
            }
            default: break;
        }
    }

    /** Sits down on four legs: the rump on the ground, the hind legs flat and forward beside it, the front legs and the head still on the body. */
    private void sit(float in) {
        Part body = byName.get("body"), head = byName.get("head");
        boolean bunny = kind == Catalog.PET_BUNNY;
        float angle = kind == Catalog.PET_DRAGON ? -0.5f : -0.6f;                    // how far the chest is up, from level
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        float top = body.by, bottom = body.by + body.h, front = body.bz, back = body.bz + body.d;
        float y = 24 - (bottom * cos - back * sin);                                  // the lowest corner of the rump is on the ground
        rot("body", (angle - body.rx) * in, 0, 0);
        move("body", 0, (y - body.py) * in, 0);
        // the head's lower back edge stays over the top of the chest
        float neckY = y + top * cos - front * sin + 0.9f, neckZ = body.pz + top * sin + front * cos + 0.8f;
        move("head", 0, (neckY - (head.by + head.h) - head.py) * in, (neckZ - (head.bz + head.d) - head.pz) * in);
        if (!bunny) {                                                                // a bunny's hind feet are flat already
            for (int i = 0; i < 2; i++) {
                String leg = i == 0 ? "legBL" : "legBR";
                rot(leg, -(float) Math.PI / 2 * in, 0, 0);
                move(leg, (i == 0 ? -0.5f : 0.5f) * in, (23 - byName.get(leg).py) * in, 0);
            }
        }
        rot("tail", (kind == Catalog.PET_FOX ? 0.45f : kind == Catalog.PET_DRAGON ? 0.3f : 0) * in, 0, 0);
    }

    /**
     * Draws the pet in model space (after scale(-1, -1, 1) / translate(0, -1.501, 0) like a mob), posed by {@code a},
     * with its 4K texture (the art {@code c}).
     */
    public void render(Cosmetic c, Anim a) {
        pose(a);
        bindTexture(c);
        GlStateManager.pushMatrix();
        float pivotY = 21f;
        GlStateManager.translate(0, (pivotY - a.lift) * 0.0625f, 0);
        if (a.spin != 0) GlStateManager.rotate(a.spin, 0, 1, 0);
        if (a.flip != 0) GlStateManager.rotate(-a.flip, 1, 0, 0);
        if (a.roll != 0) GlStateManager.rotate(a.roll, 0, 0, 1);
        GlStateManager.translate(0, -pivotY * 0.0625f, 0);
        for (ModelRenderer r : roots) r.render(0.0625f);
        GlStateManager.popMatrix();
    }

    // ------------------------------------------------------------------ texture

    public static void bindTexture(Cosmetic c) { HiTex.bind("pet_" + c.id, 4096, 2048, painter(c)); }

    static HiTex.Painter painter(final Cosmetic c) {
        return new HiTex.Painter() {
            public void paint(Graphics2D g, int w, int h) {
                g.scale(w / 64f, h / 32f);
                PetModel m = of(c.style);
                for (Part p : m.parts) paintPart(g, m.kind, p, c);
            }

            public void post(int[] px, int w, int h) { Paint.grain(px, w, h, w / 64f, 0.08f, 17); }
        };
    }

    private static void paintPart(Graphics2D g, int kind, Part p, Cosmetic c) {
        int u = p.u, v = p.v, w = p.w, h = p.h, d = p.d;
        Rectangle2D[] faces = {
                new Rectangle2D.Float(u + d + w, v + d, d, h),      // 0 +x side
                new Rectangle2D.Float(u, v + d, d, h),              // 1 -x side
                new Rectangle2D.Float(u + d, v, w, d),              // 2 top
                new Rectangle2D.Float(u + d + w, v, w, d),          // 3 bottom
                new Rectangle2D.Float(u + d, v + d, w, h),          // 4 front
                new Rectangle2D.Float(u + d + w + d, v + d, w, h)}; // 5 back
        for (int f = 0; f < 6; f++) {
            Rectangle2D r = faces[f];
            if (r.getWidth() <= 0 || r.getHeight() <= 0) continue;
            Graphics2D gg = (Graphics2D) g.create();
            // a hair of overlap so mip levels don't show seams
            gg.clip(new Rectangle2D.Double(r.getX() - 0.02, r.getY() - 0.02, r.getWidth() + 0.04, r.getHeight() + 0.04));
            face(gg, kind, p.name, f, (float) r.getX(), (float) r.getY(), (float) r.getWidth(), (float) r.getHeight(), c);
            gg.dispose();
        }
    }

    private static void face(Graphics2D g, int kind, String part, int f, float x, float y, float w, float h, Cosmetic c) {
        int main = c.c(0), second = c.c(1), dark = c.c(2);
        boolean front = f == 4, bottom = f == 3, top = f == 2;
        // base: main colour, a little lighter on top
        int base = main;
        if (kind == Catalog.PET_PENGUIN && (part.equals("body") && front || part.equals("head") && front)) base = second;
        if (kind == Catalog.PET_PENGUIN && (part.startsWith("foot") || part.equals("snout"))) base = dark;
        if (kind == Catalog.PET_DRAGON && (part.startsWith("wing"))) base = bottom || top ? second : main;
        if (kind == Catalog.PET_DRAGON && part.equals("earL") || kind == Catalog.PET_DRAGON && part.equals("earR")) base = second;
        if (kind == Catalog.PET_FOX && (part.equals("snout") && (bottom || front))) base = second;
        if (kind == Catalog.PET_FOX && part.startsWith("leg")) base = Paint.mix(main, dark, 0.55f) | 0xFF000000;
        if (bottom && part.equals("body") && kind != Catalog.PET_PENGUIN) base = second;
        vGrad(g, x, y, w, h, Paint.scaleRgb(base | 0xFF000000, 1.08f), Paint.scaleRgb(base | 0xFF000000, 0.9f));
        // fur, or scales on the dragon
        if (kind == Catalog.PET_DRAGON) scales(g, x, y, w, h, base);
        else fur(g, x, y, w, h, base, part.hashCode() * 31 + f);
        // details
        if (part.equals("head") && front) eyes(g, kind, x, y, w, h, c);
        if (part.equals("snout") && front) {
            if (kind == Catalog.PET_PENGUIN) vGrad(g, x, y, w, h, 0xFFFFC04D, 0xFFE08A1E);
            else disc(g, x + w / 2, y + h * 0.3f, Math.min(w, h) * 0.28f, dark | 0xFF000000);
            if (kind == Catalog.PET_DRAGON) { disc(g, x + w * 0.3f, y + h * 0.35f, 0.18f, 0xFF2A0A06); disc(g, x + w * 0.7f, y + h * 0.35f, 0.18f, 0xFF2A0A06); }
        }
        if (kind == Catalog.PET_FOX) {
            if (part.equals("head") && front) {          // white cheeks
                fill(g, new Ellipse2D.Float(x - 0.3f, y + h * 0.55f, w * 0.42f, h * 0.55f), second | 0xFF000000);
                fill(g, new Ellipse2D.Float(x + w * 0.88f - w * 0.3f, y + h * 0.55f, w * 0.42f, h * 0.55f), second | 0xFF000000);
                eyes(g, kind, x, y, w, h, c);
            }
            if (part.startsWith("ear") && (front)) { vGrad(g, x + w * 0.25f, y + h * 0.3f, w * 0.5f, h * 0.7f, 0xFF3A2016, 0xFF6A3A26); }
            if (part.equals("tail") && f == 5) vGrad(g, x, y, w, h, second | 0xFF000000, second | 0xFF000000);
            if (part.equals("tail") && f != 5) { hGrad(g, x + w * 0.72f, y, w * 0.28f, h, main | 0xFF000000, second | 0xFF000000); }
            if (part.startsWith("leg")) vGrad(g, x, y + h * 0.6f, w, h * 0.4f, dark | 0xFF000000, dark | 0xFF000000);
        }
        if (kind == Catalog.PET_CAT) {
            if (part.equals("body") || part.equals("head") && top) {
                for (int i = 0; i < 4; i++) line(g, x + w * (0.2f + i * 0.2f), y, x + w * (0.15f + i * 0.2f), y + h * 0.45f, 0.35f, Paint.c(dark, 0x50).getRGB());
            }
            if (part.startsWith("ear") && front) fill(g, new Ellipse2D.Float(x + w * 0.25f, y + h * 0.3f, w * 0.5f, h * 0.6f), second | 0xFF000000);
            if (part.equals("tail")) for (int i = 0; i < 4; i++) fill(g, new Rectangle2D.Float(x, y + h * (0.15f + i * 0.22f), w, h * 0.08f), Paint.c(dark, 0x60).getRGB());
        }
        if (kind == Catalog.PET_BUNNY) {
            if (part.startsWith("ear") && front) fill(g, new Ellipse2D.Float(x + w * 0.2f, y + h * 0.1f, w * 0.6f, h * 0.85f), second | 0xFF000000);
            if (part.equals("tail")) { radial(g, x + w / 2, y + h / 2, Math.max(w, h) * 0.75f, 0xFFFFFFFF, 0xFFE8E4E0); }
            if (part.equals("head") && front) { disc(g, x + w / 2, y + h * 0.66f, 0.32f, 0xFFFF9AB0); }
        }
        if (kind == Catalog.PET_DRAGON) {
            if (part.equals("body") && (bottom || front)) { for (int i = 0; i < 5; i++) fill(g, new Rectangle2D.Float(x + 0.2f, y + i * h / 5f + 0.1f, w - 0.4f, h / 5f - 0.25f), second | 0xFF000000); }
            if (part.equals("body") && top) for (int i = 0; i < 4; i++) {
                GeneralPath sp = new GeneralPath();
                float sy = y + 0.5f + i * h / 4f;
                sp.moveTo(x + w / 2 - 0.6f, sy + 0.8f); sp.lineTo(x + w / 2, sy); sp.lineTo(x + w / 2 + 0.6f, sy + 0.8f); sp.closePath();
                fill(g, sp, second | 0xFF000000);
            }
            if (part.startsWith("wing") && (top || bottom)) {
                for (int i = 0; i < 4; i++) line(g, x + 0.2f, y + 0.3f, x + w * (0.3f + i * 0.23f), y + h, 0.25f, dark | 0xFF000000);
            }
        }
        if (kind == Catalog.PET_PENGUIN && part.equals("head") && front) {
            fill(g, new Ellipse2D.Float(x + 0.4f, y + 0.6f, w - 0.8f, h * 0.9f), second | 0xFF000000);
            eyes(g, kind, x, y, w, h, c);
            disc(g, x + w * 0.18f, y + h * 0.72f, 0.4f, 0x60FF8AA0);
            disc(g, x + w * 0.82f, y + h * 0.72f, 0.4f, 0x60FF8AA0);
        }
        // soft shading toward the edges of every face
        g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(x + w / 2, y + h / 2), Math.max(w, h) * 0.75f,
                new float[]{0.55f, 1}, new java.awt.Color[]{Paint.c(0x00000000), Paint.c(0x30000000)}));
        g.fill(new Rectangle2D.Float(x, y, w, h));
    }

    private static void eyes(Graphics2D g, int kind, float x, float y, float w, float h, Cosmetic c) {
        float ey = y + h * (kind == Catalog.PET_PENGUIN ? 0.42f : 0.38f), r = Math.min(w, h) * 0.13f;
        int iris = kind == Catalog.PET_CAT ? 0xFF6AC86A : kind == Catalog.PET_DRAGON ? 0xFFFFC94D : 0xFF2A1A14;
        for (int s = -1; s <= 1; s += 2) {
            float ex = x + w / 2 + s * w * 0.26f;
            disc(g, ex, ey, r * 1.15f, 0xFF140C0A);
            disc(g, ex, ey, r * 0.95f, iris);
            if (kind == Catalog.PET_CAT || kind == Catalog.PET_DRAGON) fill(g, new Ellipse2D.Float(ex - r * 0.18f, ey - r * 0.8f, r * 0.36f, r * 1.6f), 0xFF0A0606);
            else disc(g, ex, ey, r * 0.55f, 0xFF0A0606);
            disc(g, ex - r * 0.35f, ey - r * 0.4f, r * 0.32f, 0xF0FFFFFF);
            disc(g, ex + r * 0.3f, ey + r * 0.35f, r * 0.14f, 0xA0FFFFFF);
        }
    }

    private static void fur(Graphics2D g, float x, float y, float w, float h, int base, int seed) {
        int n = (int) (w * h * 14);
        for (int i = 0; i < n; i++) {
            float fx = x + rnd(i, seed) * w, fy = y + rnd(i, seed + 1) * h;
            float len = 0.25f + rnd(i, seed + 2) * 0.35f;
            float ang = 1.4f + (rnd(i, seed + 3) - 0.5f) * 0.8f;
            boolean light = rnd(i, seed + 4) > 0.5f;
            int col = Paint.scaleRgb(base | 0xFF000000, light ? 1.16f : 0.84f);
            line(g, fx, fy, fx + (float) Math.cos(ang) * len, fy + (float) Math.sin(ang) * len, 0.045f, Paint.c(col, 0x70).getRGB());
        }
    }

    private static void scales(Graphics2D g, float x, float y, float w, float h, int base) {
        float s = 0.7f;
        for (float yy = y - s; yy < y + h + s; yy += s * 0.6f) {
            int row = (int) ((yy - y) / (s * 0.6f));
            for (float xx = x - s + (row % 2) * s * 0.5f; xx < x + w + s; xx += s) {
                g.setPaint(new GradientPaint(xx, yy, Paint.c(Paint.scaleRgb(base | 0xFF000000, 1.2f)), xx, yy + s, Paint.c(Paint.scaleRgb(base | 0xFF000000, 0.8f))));
                g.fill(new java.awt.geom.Arc2D.Float(xx, yy - s * 0.5f, s, s, 180, 180, java.awt.geom.Arc2D.CHORD));
                g.setPaint(Paint.c(0x30000000));
                g.setStroke(new java.awt.BasicStroke(0.04f));
                g.draw(new java.awt.geom.Arc2D.Float(xx, yy - s * 0.5f, s, s, 180, 180, java.awt.geom.Arc2D.OPEN));
            }
        }
    }
}
