package com.sunclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The little bit of the 1.8.9 fixed-function state the cosmetic code uses (matrix stack, bound texture, colour,
 * lighting on / off, additive blending), so Wardrobe, PetModel and Pets read like their 1.8.9 originals. Geometry from
 * {@link Mesh} goes out through whichever sink the caller set up with {@link #begin}: a buffer source (1.21.11 GUI
 * previews) or a submit collector (players and pets in the world).
 */
public final class GL {
    private GL() {}

    /** Where triangles go: one call per batch, with the render type and the pose they were made in. */
    public interface Sink {
        void draw(PoseStack pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer r);
    }

    public static Sink sinkOf(SubmitNodeCollector out) {
        return out::submitCustomGeometry;
    }

    static PoseStack ps;
    static Sink sink;
    static int light = 0xF000F0;
    /** The camera's rotation in the pose's space (identity for GUI previews, the camera in the world). */
    static Quaternionf view = new Quaternionf();
    static Identifier tex;
    static boolean lighting = true, additive;
    static float r = 1, g = 1, b = 1, a = 1;
    private static int depth;

    /** Starts drawing into {@code pose} (which stays the caller's) with packed light {@code packedLight}. */
    public static void begin(PoseStack pose, Sink s, int packedLight, Quaternionf cameraRotation) {
        if (depth++ > 0) return;
        ps = pose; sink = s; light = packedLight;
        view = cameraRotation == null ? new Quaternionf() : cameraRotation;
        tex = HiTex.white(); lighting = true; additive = false; r = g = b = a = 1;
    }

    public static void end() { if (--depth <= 0) { depth = 0; ps = null; sink = null; } }

    public static boolean active() { return ps != null; }

    // ------------------------------------------------------------------ the 1.8.9 calls

    public static void pushMatrix() { ps.pushPose(); }
    public static void popMatrix() { ps.popPose(); }
    public static void translate(float x, float y, float z) { ps.translate(x, y, z); }
    public static void translate(double x, double y, double z) { ps.translate(x, y, z); }
    public static void scale(float x, float y, float z) { ps.scale(x, y, z); }
    public static void rotate(float deg, float x, float y, float z) {
        if (deg == 0) return;
        ps.last().rotate(new Quaternionf().rotationAxis((float) Math.toRadians(deg), x, y, z));
    }
    public static void color(float cr, float cg, float cb, float ca) { r = cr; g = cg; b = cb; a = ca; }
    public static void color(float cr, float cg, float cb) { color(cr, cg, cb, 1); }
    public static void enableLighting() { lighting = true; }
    public static void disableLighting() { lighting = false; }
    public static void blendAdditive(boolean on) { additive = on; }
    public static void bind(Identifier id) { tex = id == null ? HiTex.white() : id; }

    /** Moves into a model part's space (its pivot and rotation), like 1.8.9's ModelRenderer.postRender. */
    public static void postRender(ModelPart part) { part.translateAndRotate(ps); }

    public static int light() { return light; }

    // ------------------------------------------------------------------ output

    static RenderType type() {
        if (additive) return RenderTypes.eyes(tex);
        if (!lighting) return RenderTypes.entityTranslucentEmissive(tex);
        return RenderTypes.entityTranslucent(tex);
    }

    /** Draws triangles (x y z u v, colour as two 16-bit halves, nx ny nz per vertex) with the current state. */
    static void emit(final float[] d, final int n) {
        if (ps == null || n == 0) return;
        final int lt = lighting && !additive ? light : 0xF000F0;
        final float cr = r, cg = g, cb = b, ca = a;
        sink.draw(ps, type(), (pose, vc) -> {
            Matrix4f m = pose.pose();
            Matrix3f nm = pose.normal();
            Vector3f p = new Vector3f(), nv = new Vector3f();
            for (int i = 0; i < n; i += 30) {
                for (int k = 0; k < 4; k++) {
                    int o = i + Math.min(k, 2) * 10;
                    m.transformPosition(d[o], d[o + 1], d[o + 2], p);
                    nm.transform(d[o + 7], d[o + 8], d[o + 9], nv);
                    float len = nv.length();
                    if (len > 1e-6f) nv.div(len);
                    int c = (int) d[o + 5] << 16 | (int) d[o + 6];
                    int ar = Math.round(((c >>> 24) & 255) * ca), rr = Math.round(((c >> 16) & 255) * cr),
                            gg = Math.round(((c >> 8) & 255) * cg), bb = Math.round((c & 255) * cb);
                    vc.addVertex(p.x, p.y, p.z, ar << 24 | rr << 16 | gg << 8 | bb, d[o + 3], d[o + 4],
                            OverlayTexture.NO_OVERLAY, lt, nv.x, nv.y, nv.z);
                }
            }
        });
    }

    /** The camera's right / up directions in the current model space (for sprites). */
    static void cameraAxes(float[] right, float[] up) {
        Matrix4f m = new Matrix4f().rotation(new Quaternionf(view).conjugate()).mul(ps.last().pose());
        right[0] = m.m00(); right[1] = m.m10(); right[2] = m.m20();
        up[0] = m.m01(); up[1] = m.m11(); up[2] = m.m21();
    }
}
