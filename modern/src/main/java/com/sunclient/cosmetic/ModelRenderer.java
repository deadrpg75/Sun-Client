package com.sunclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.8.9's ModelRenderer, enough of it for {@link PetModel}: boxes with the classic texture layout, a pivot, rotations,
 * children, drawn through {@link Mesh} with the bound texture.
 */
public final class ModelRenderer {
    public float rotationPointX, rotationPointY, rotationPointZ, rotateAngleX, rotateAngleY, rotateAngleZ;
    public boolean showModel = true, isHidden;
    private final int u, v, texW, texH;
    private final List<float[]> boxes = new ArrayList<float[]>();
    private List<ModelRenderer> children;
    private final String key;
    private static int counter;

    public ModelRenderer(PetModel owner, int u, int v) {
        this.u = u; this.v = v; this.texW = owner.textureWidth; this.texH = owner.textureHeight;
        this.key = "mr" + (counter++);
    }

    public void addBox(float x, float y, float z, int w, int h, int d) { boxes.add(new float[]{x, y, z, w, h, d}); }

    public void setRotationPoint(float x, float y, float z) { rotationPointX = x; rotationPointY = y; rotationPointZ = z; }

    public void addChild(ModelRenderer c) {
        if (children == null) children = new ArrayList<ModelRenderer>();
        children.add(c);
    }

    public void render(float scale) {
        if (!showModel || isHidden) return;
        GL.pushMatrix();
        postRender(scale);
        if (!boxes.isEmpty()) {
            GL.pushMatrix();
            GL.scale(scale, scale, scale);
            Mesh.list(key, new Mesh.Build() { public void build() { for (float[] b : boxes) box(b); } });
            GL.popMatrix();
        }
        if (children != null) for (ModelRenderer c : children) c.render(scale);
        GL.popMatrix();
    }

    public void postRender(float scale) {
        GL.translate(rotationPointX * scale, rotationPointY * scale, rotationPointZ * scale);
        if (rotateAngleZ != 0) GL.rotate((float) Math.toDegrees(rotateAngleZ), 0, 0, 1);
        if (rotateAngleY != 0) GL.rotate((float) Math.toDegrees(rotateAngleY), 0, 1, 0);
        if (rotateAngleX != 0) GL.rotate((float) Math.toDegrees(rotateAngleX), 1, 0, 0);
    }

    /** A box with 1.8.9 ModelBox's vertices and texture layout. */
    private void box(float[] b) {
        float x0 = b[0], y0 = b[1], z0 = b[2], x1 = x0 + b[3], y1 = y0 + b[4], z1 = z0 + b[5];
        int w = (int) b[3], h = (int) b[4], d = (int) b[5];
        float[] v7 = {x0, y0, z0}, v0 = {x1, y0, z0}, v1 = {x1, y1, z0}, v2 = {x0, y1, z0},
                v3 = {x0, y0, z1}, v4 = {x1, y0, z1}, v5 = {x1, y1, z1}, v6 = {x0, y1, z1};
        face(v4, v0, v1, v5, u + d + w, v + d, u + d + w + d, v + d + h);
        face(v7, v3, v6, v2, u, v + d, u + d, v + d + h);
        face(v4, v3, v7, v0, u + d, v, u + d + w, v + d);
        face(v1, v2, v6, v5, u + d + w, v + d, u + d + w + w, v);
        face(v0, v7, v2, v1, u + d, v + d, u + d + w, v + d + h);
        face(v3, v4, v5, v6, u + d + w + d, v + d, u + d + w + d + w, v + d + h);
    }

    /** One textured quad like 1.8.9's TexturedQuad: q0 gets (U2, V1), q1 (U1, V1), q2 (U1, V2), q3 (U2, V2). */
    private void face(float[] q0, float[] q1, float[] q2, float[] q3, float U1, float V1, float U2, float V2) {
        Mesh.tile(0, 0, 1, 1);
        Mesh.quadUV(q0, q1, q2, q3, U2 / texW, V1 / texH, U1 / texW, V2 / texH, 0xFFFFFFFF);
    }
}
