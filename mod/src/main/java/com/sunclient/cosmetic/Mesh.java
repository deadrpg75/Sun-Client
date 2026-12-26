package com.sunclient.cosmetic;

import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Smooth geometry for cosmetics: tubes, tori, rounded boxes, discs, extruded outlines, ribbons and camera-facing
 * sprites, with normals for lighting, a colour per vertex and texture coordinates into a tile of a texture.
 * Units are skin pixels (1/16 block) in model space: y points down, -z is the front. Shapes that never change are
 * compiled once into display lists ({@link #list}).
 */
public final class Mesh {
    private Mesh() {}

    private static WorldRenderer wr;
    private static float u0 = 0, v0 = 0, u1 = 1, v1 = 1;
    private static final Map<String, Integer> LISTS = new HashMap<String, Integer>();
    private static final Map<String, com.sunclient.util.GpuMesh> BUFFERS = new HashMap<String, com.sunclient.util.GpuMesh>();
    private static final FloatBuffer MAT = BufferUtils.createFloatBuffer(16);

    public interface Build { void build(); }

    /** Draws the shapes {@code b} makes, compiled the first time under {@code key}. */
    public static void list(String key, Build b) {
        com.sunclient.util.GpuMesh m = BUFFERS.get(key);
        if (m != null) { m.draw(); return; }
        if (!LISTS.containsKey(key) && net.minecraft.client.renderer.OpenGlHelper.useVbo()) {
            // a vertex buffer: Apple's OpenGL replays display lists of Tessellator vertices far slower
            begin();
            b.build();
            Tessellator t = Tessellator.getInstance();
            t.getWorldRenderer().finishDrawing();
            m = com.sunclient.util.GpuMesh.of(t.getWorldRenderer());
            if (m != null) {
                t.getWorldRenderer().reset();
                BUFFERS.put(key, m);
                m.draw();
                return;
            }
            t.getWorldRenderer().reset();                          // not possible: the display list below draws it
        }
        Integer id = LISTS.get(key);
        if (id == null) {
            id = GLAllocation.generateDisplayLists(1);
            GL11.glNewList(id, GL11.GL_COMPILE);
            begin();
            b.build();
            end();
            GL11.glEndList();
            LISTS.put(key, id);
        }
        GL11.glCallList(id);
    }

    /** Draws the shapes right away (for anything animated). */
    public static void now(Build b) { begin(); b.build(); end(); }

    private static void begin() {
        wr = Tessellator.getInstance().getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_TEX_COLOR_NORMAL);
        tile(0, 0, 1, 1);
    }

    private static void end() { Tessellator.getInstance().draw(); }

    /** The part of the bound texture the next shapes map onto (0..1). */
    public static void tile(float a, float b, float c, float d) { u0 = a; v0 = b; u1 = c; v1 = d; }

    /** One cell of an n x n grid texture, with a small inset so mip levels don't pick up the neighbours. */
    public static void cell(int index, int n) {
        float s = 1f / n, in = s * 0.03f;
        int cx = index % n, cy = index / n;
        tile(cx * s + in, cy * s + in, (cx + 1) * s - in, (cy + 1) * s - in);
    }

    // ------------------------------------------------------------------ vertices

    static void v(float x, float y, float z, float s, float t, int argb, float nx, float ny, float nz) {
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l > 1e-6f) { nx /= l; ny /= l; nz /= l; } else { ny = -1; }
        wr.pos(x, y, z).tex(u0 + (u1 - u0) * s, v0 + (v1 - v0) * t)
                .color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, argb >>> 24).normal(nx, ny, nz).endVertex();
    }

    static void tri(float[] a, float[] b, float[] c, int col) {
        float[] n = cross(sub(b, a), sub(c, a));
        v(a[0], a[1], a[2], 0, 0, col, n[0], n[1], n[2]);
        v(b[0], b[1], b[2], 1, 0, col, n[0], n[1], n[2]);
        v(c[0], c[1], c[2], 1, 1, col, n[0], n[1], n[2]);
    }

    /** A flat quad a b c d (counter-clockwise seen from the front), textured over the whole tile. */
    public static void quad(float[] a, float[] b, float[] c, float[] d, int col) {
        float[] n = cross(sub(b, a), sub(d, a));
        v(a[0], a[1], a[2], 0, 0, col, n[0], n[1], n[2]);
        v(b[0], b[1], b[2], 1, 0, col, n[0], n[1], n[2]);
        v(c[0], c[1], c[2], 1, 1, col, n[0], n[1], n[2]);
        v(a[0], a[1], a[2], 0, 0, col, n[0], n[1], n[2]);
        v(c[0], c[1], c[2], 1, 1, col, n[0], n[1], n[2]);
        v(d[0], d[1], d[2], 0, 1, col, n[0], n[1], n[2]);
    }

    /** A quad with its own texture corners (s, t per corner). */
    public static void quadUV(float[] a, float[] b, float[] c, float[] d, float sa, float ta, float sc, float tc, int col) {
        float[] n = cross(sub(b, a), sub(d, a));
        v(a[0], a[1], a[2], sa, ta, col, n[0], n[1], n[2]);
        v(b[0], b[1], b[2], sc, ta, col, n[0], n[1], n[2]);
        v(c[0], c[1], c[2], sc, tc, col, n[0], n[1], n[2]);
        v(a[0], a[1], a[2], sa, ta, col, n[0], n[1], n[2]);
        v(c[0], c[1], c[2], sc, tc, col, n[0], n[1], n[2]);
        v(d[0], d[1], d[2], sa, tc, col, n[0], n[1], n[2]);
    }

    // ------------------------------------------------------------------ shapes

    /**
     * A ring: centre c, the ring's plane spanned by unit vectors e1 / e2, radius R, tube radius r, from angle a0 to a1
     * (radians). {@code col} may vary along the ring (a Colour).
     */
    public static void torus(float[] c, float[] e1, float[] e2, float R, float r, float a0, float a1, int seg, int sides, Colour col) {
        float[] n = cross(e1, e2);
        for (int i = 0; i < seg; i++) {
            float ta = a0 + (a1 - a0) * i / seg, tb = a0 + (a1 - a0) * (i + 1) / seg;
            for (int j = 0; j < sides; j++) {
                float pa = (float) (Math.PI * 2 * j / sides), pb = (float) (Math.PI * 2 * (j + 1) / sides);
                float[][] p = new float[4][], nn = new float[4][];
                float[] ts = {ta, tb, tb, ta}, ps = {pa, pa, pb, pb};
                for (int k = 0; k < 4; k++) {
                    float[] radial = add(scale(e1, (float) Math.cos(ts[k])), scale(e2, (float) Math.sin(ts[k])));
                    float[] dir = add(scale(radial, (float) Math.cos(ps[k])), scale(n, (float) Math.sin(ps[k])));
                    p[k] = add(c, add(scale(radial, R), scale(dir, r)));
                    nn[k] = dir;
                }
                int[] cc = {col.at((float) i / seg), col.at((float) (i + 1) / seg), col.at((float) (i + 1) / seg), col.at((float) i / seg)};
                face(p, nn, new float[]{(float) i / seg, (float) (i + 1) / seg, (float) (i + 1) / seg, (float) i / seg},
                        new float[]{(float) j / sides, (float) j / sides, (float) (j + 1) / sides, (float) (j + 1) / sides}, cc);
            }
        }
    }

    /** A smooth tube through points, radius per point (or one radius), with rounded caps when {@code caps}. */
    public static void tube(float[][] pts, float[] radius, int sides, Colour col, boolean caps) {
        int n = pts.length;
        float[][] tang = new float[n][];
        for (int i = 0; i < n; i++) tang[i] = norm(sub(pts[Math.min(n - 1, i + 1)], pts[Math.max(0, i - 1)]));
        // a frame carried along the curve without twisting
        float[] up = Math.abs(tang[0][1]) < 0.9f ? new float[]{0, 1, 0} : new float[]{1, 0, 0};
        float[][] fa = new float[n][], fb = new float[n][];
        fa[0] = norm(cross(tang[0], up));
        fb[0] = cross(tang[0], fa[0]);
        for (int i = 1; i < n; i++) {
            float[] a = sub(fa[i - 1], scale(tang[i], dot(fa[i - 1], tang[i])));
            fa[i] = norm(a);
            fb[i] = cross(tang[i], fa[i]);
        }
        for (int i = 0; i < n - 1; i++) {
            float ra = radius[Math.min(i, radius.length - 1)], rb = radius[Math.min(i + 1, radius.length - 1)];
            for (int j = 0; j < sides; j++) {
                float pa = (float) (Math.PI * 2 * j / sides), pb = (float) (Math.PI * 2 * (j + 1) / sides);
                float[] d0 = ring(fa[i], fb[i], pa), d1 = ring(fa[i + 1], fb[i + 1], pa), d2 = ring(fa[i + 1], fb[i + 1], pb), d3 = ring(fa[i], fb[i], pb);
                float[][] p = {add(pts[i], scale(d0, ra)), add(pts[i + 1], scale(d1, rb)), add(pts[i + 1], scale(d2, rb)), add(pts[i], scale(d3, ra))};
                float s0 = (float) i / (n - 1), s1 = (float) (i + 1) / (n - 1);
                face(p, new float[][]{d0, d1, d2, d3}, new float[]{s0, s1, s1, s0},
                        new float[]{(float) j / sides, (float) j / sides, (float) (j + 1) / sides, (float) (j + 1) / sides},
                        new int[]{col.at(s0), col.at(s1), col.at(s1), col.at(s0)});
            }
        }
        if (caps) {
            sphere(pts[0], radius[0], sides, Math.max(3, sides / 2), col.at(0));
            sphere(pts[n - 1], radius[radius.length - 1], sides, Math.max(3, sides / 2), col.at(1));
        }
    }

    private static float[] ring(float[] a, float[] b, float ang) { return add(scale(a, (float) Math.cos(ang)), scale(b, (float) Math.sin(ang))); }

    public static void sphere(float[] c, float r, int seg, int rings, int col) {
        for (int i = 0; i < rings; i++) {
            float t0 = (float) (Math.PI * i / rings), t1 = (float) (Math.PI * (i + 1) / rings);
            for (int j = 0; j < seg; j++) {
                float p0 = (float) (Math.PI * 2 * j / seg), p1 = (float) (Math.PI * 2 * (j + 1) / seg);
                float[][] d = {sph(t0, p0), sph(t1, p0), sph(t1, p1), sph(t0, p1)};
                float[][] p = new float[4][];
                for (int k = 0; k < 4; k++) p[k] = add(c, scale(d[k], r));
                face(p, d, new float[]{(float) j / seg, (float) j / seg, (float) (j + 1) / seg, (float) (j + 1) / seg},
                        new float[]{(float) i / rings, (float) (i + 1) / rings, (float) (i + 1) / rings, (float) i / rings}, new int[]{col, col, col, col});
            }
        }
    }

    /** An ellipsoid: centre c, radii rx / ry / rz. */
    public static void ellipsoid(float[] c, float rx, float ry, float rz, int seg, int rings, int col) {
        for (int i = 0; i < rings; i++) {
            float t0 = (float) (Math.PI * i / rings), t1 = (float) (Math.PI * (i + 1) / rings);
            for (int j = 0; j < seg; j++) {
                float p0 = (float) (Math.PI * 2 * j / seg), p1 = (float) (Math.PI * 2 * (j + 1) / seg);
                float[][] d = {sph(t0, p0), sph(t1, p0), sph(t1, p1), sph(t0, p1)};
                float[][] p = new float[4][], nn = new float[4][];
                for (int k = 0; k < 4; k++) {
                    p[k] = new float[]{c[0] + d[k][0] * rx, c[1] + d[k][1] * ry, c[2] + d[k][2] * rz};
                    nn[k] = new float[]{d[k][0] / rx, d[k][1] / ry, d[k][2] / rz};
                }
                face(p, nn, new float[]{(float) j / seg, (float) j / seg, (float) (j + 1) / seg, (float) (j + 1) / seg},
                        new float[]{(float) i / rings, (float) (i + 1) / rings, (float) (i + 1) / rings, (float) i / rings}, new int[]{col, col, col, col});
            }
        }
    }

    private static float[] sph(float theta, float phi) {
        return new float[]{(float) (Math.sin(theta) * Math.cos(phi)), (float) -Math.cos(theta), (float) (Math.sin(theta) * Math.sin(phi))};
    }

    /**
     * A box from (x0, y0, z0) to (x1, y1, z1) with edges rounded by {@code rad}. {@code col} gets the face (0 +x,
     * 1 -x, 2 +y (bottom), 3 -y (top), 4 +z (back), 5 -z (front)) and where on it (s, t).
     */
    public static void roundBox(float x0, float y0, float z0, float x1, float y1, float z1, float rad, int seg, FaceColour col) {
        float[] c = {(x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2};
        float[] half = {(x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2};
        rad = Math.min(rad, Math.min(half[0], Math.min(half[1], half[2])) * 0.999f);
        float[] in = {half[0] - rad, half[1] - rad, half[2] - rad};
        int m = 2, k = seg + m + seg;
        float[][] axisPts = new float[3][];
        for (int a = 0; a < 3; a++) {
            float[] l = new float[k + 1];
            int idx = 0;
            for (int j = 0; j < seg; j++) l[idx++] = -in[a] - rad * (float) Math.cos(Math.PI / 2 * j / seg);
            for (int j = 0; j < m; j++) l[idx++] = -in[a] + 2 * in[a] * j / m;
            for (int j = 0; j <= seg; j++) l[idx++] = in[a] + rad * (float) Math.sin(Math.PI / 2 * j / seg);
            axisPts[a] = l;
        }
        for (int f = 0; f < 6; f++) {
            int ax = f / 2, sgn = f % 2 == 0 ? 1 : -1;
            int ua = (ax + 1) % 3, va = (ax + 2) % 3;
            float[] lu = axisPts[ua], lv = axisPts[va];
            for (int i = 0; i < lu.length - 1; i++) {
                for (int j = 0; j < lv.length - 1; j++) {
                    float[][] p = new float[4][], nn = new float[4][];
                    float[] ss = new float[4], tt = new float[4];
                    int[] ii = {i, i + 1, i + 1, i}, jj = {j, j, j + 1, j + 1};
                    for (int q = 0; q < 4; q++) {
                        float[] P = new float[3];
                        P[ax] = sgn * half[ax];
                        P[ua] = lu[ii[q]];
                        P[va] = lv[jj[q]];
                        float[] inner = {clamp(P[0], in[0]), clamp(P[1], in[1]), clamp(P[2], in[2])};
                        float[] d = norm(sub(P, inner));
                        p[q] = add(c, add(inner, scale(d, rad)));
                        nn[q] = d;
                        ss[q] = (lu[ii[q]] + half[ua]) / (2 * half[ua]);
                        tt[q] = (lv[jj[q]] + half[va]) / (2 * half[va]);
                    }
                    int col0 = col.at(faceId(ax, sgn), ss[0], tt[0]);
                    // keep the outside counter-clockwise: flip the order on negative faces
                    if (sgn < 0) {
                        face(new float[][]{p[0], p[3], p[2], p[1]}, new float[][]{nn[0], nn[3], nn[2], nn[1]},
                                new float[]{ss[0], ss[3], ss[2], ss[1]}, new float[]{tt[0], tt[3], tt[2], tt[1]},
                                new int[]{col0, col.at(faceId(ax, sgn), ss[3], tt[3]), col.at(faceId(ax, sgn), ss[2], tt[2]), col.at(faceId(ax, sgn), ss[1], tt[1])});
                    } else {
                        face(p, nn, ss, tt, new int[]{col0, col.at(faceId(ax, sgn), ss[1], tt[1]), col.at(faceId(ax, sgn), ss[2], tt[2]), col.at(faceId(ax, sgn), ss[3], tt[3])});
                    }
                }
            }
        }
    }

    private static int faceId(int ax, int sgn) {
        // 0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z
        return ax * 2 + (sgn > 0 ? 0 : 1);
    }

    private static float clamp(float v, float l) { return Math.max(-l, Math.min(l, v)); }

    /** A cylinder from a to b, radius r, with flat caps; s runs round, t along. */
    public static void cylinder(float[] a, float[] b, float r, int sides, int col, int capCol) {
        float[] ax = norm(sub(b, a));
        float[] up = Math.abs(ax[1]) < 0.9f ? new float[]{0, 1, 0} : new float[]{1, 0, 0};
        float[] e1 = norm(cross(ax, up)), e2 = cross(ax, e1);
        for (int j = 0; j < sides; j++) {
            float pa = (float) (Math.PI * 2 * j / sides), pb = (float) (Math.PI * 2 * (j + 1) / sides);
            float[] d0 = ring(e1, e2, pa), d1 = ring(e1, e2, pb);
            face(new float[][]{add(a, scale(d0, r)), add(b, scale(d0, r)), add(b, scale(d1, r)), add(a, scale(d1, r))},
                    new float[][]{d0, d0, d1, d1}, new float[]{(float) j / sides, (float) j / sides, (float) (j + 1) / sides, (float) (j + 1) / sides},
                    new float[]{0, 1, 1, 0}, new int[]{col, col, col, col});
            float[] na = scale(ax, -1);
            v(a[0], a[1], a[2], 0.5f, 0.5f, capCol, na[0], na[1], na[2]);
            float[] q1 = add(a, scale(d1, r)), q0 = add(a, scale(d0, r));
            v(q1[0], q1[1], q1[2], 0.5f + d1[0] * 0.5f, 0.5f + d1[1] * 0.5f, capCol, na[0], na[1], na[2]);
            v(q0[0], q0[1], q0[2], 0.5f + d0[0] * 0.5f, 0.5f + d0[1] * 0.5f, capCol, na[0], na[1], na[2]);
            v(b[0], b[1], b[2], 0.5f, 0.5f, capCol, ax[0], ax[1], ax[2]);
            float[] w0 = add(b, scale(d0, r)), w1 = add(b, scale(d1, r));
            v(w0[0], w0[1], w0[2], 0.5f + d0[0] * 0.5f, 0.5f + d0[1] * 0.5f, capCol, ax[0], ax[1], ax[2]);
            v(w1[0], w1[1], w1[2], 0.5f + d1[0] * 0.5f, 0.5f + d1[1] * 0.5f, capCol, ax[0], ax[1], ax[2]);
        }
    }

    /**
     * A flat outline (x, y pairs in the plane e1 / e2 around centre c) given thickness {@code depth} along the plane's
     * normal. The outline must be star-shaped around its first point's centroid (circles, hearts, stars, lenses).
     */
    public static void extrude(float[] c, float[] e1, float[] e2, float[] outline, float depth, int front, int back, int side) {
        float[] n = norm(cross(e1, e2));
        int k = outline.length / 2;
        float cx = 0, cy = 0;
        for (int i = 0; i < k; i++) { cx += outline[i * 2]; cy += outline[i * 2 + 1]; }
        cx /= k; cy /= k;
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
        for (int i = 0; i < k; i++) {
            minX = Math.min(minX, outline[i * 2]); maxX = Math.max(maxX, outline[i * 2]);
            minY = Math.min(minY, outline[i * 2 + 1]); maxY = Math.max(maxY, outline[i * 2 + 1]);
        }
        float[] fo = scale(n, depth / 2), bo = scale(n, -depth / 2);
        float[] mid = add(c, add(scale(e1, cx), scale(e2, cy)));
        for (int i = 0; i < k; i++) {
            int j = (i + 1) % k;
            float[] pi = add(c, add(scale(e1, outline[i * 2]), scale(e2, outline[i * 2 + 1])));
            float[] pj = add(c, add(scale(e1, outline[j * 2]), scale(e2, outline[j * 2 + 1])));
            float si = (outline[i * 2] - minX) / Math.max(1e-4f, maxX - minX), ti = (outline[i * 2 + 1] - minY) / Math.max(1e-4f, maxY - minY);
            float sj = (outline[j * 2] - minX) / Math.max(1e-4f, maxX - minX), tj = (outline[j * 2 + 1] - minY) / Math.max(1e-4f, maxY - minY);
            float sm = (cx - minX) / Math.max(1e-4f, maxX - minX), tm = (cy - minY) / Math.max(1e-4f, maxY - minY);
            float[] mf = add(mid, fo), pif = add(pi, fo), pjf = add(pj, fo);
            v(mf[0], mf[1], mf[2], sm, tm, front, n[0], n[1], n[2]);
            v(pif[0], pif[1], pif[2], si, ti, front, n[0], n[1], n[2]);
            v(pjf[0], pjf[1], pjf[2], sj, tj, front, n[0], n[1], n[2]);
            float[] mb = add(mid, bo), pib = add(pi, bo), pjb = add(pj, bo);
            v(mb[0], mb[1], mb[2], sm, tm, back, -n[0], -n[1], -n[2]);
            v(pjb[0], pjb[1], pjb[2], sj, tj, back, -n[0], -n[1], -n[2]);
            v(pib[0], pib[1], pib[2], si, ti, back, -n[0], -n[1], -n[2]);
            if (depth > 0) {
                float[] sn = norm(cross(sub(pj, pi), n));
                sn = scale(sn, -1);
                face(new float[][]{pif, pjf, pjb, pib}, new float[][]{sn, sn, sn, sn}, new float[]{si, sj, sj, si}, new float[]{0, 0, 1, 1},
                        new int[]{side, side, side, side});
            }
        }
    }

    /**
     * A strip along {@code pts} with half-width vectors {@code wid} per point (two-sided: drawn once, the lighting
     * uses the normal facing {@code nrm} per point). s runs across, t along.
     */
    public static void ribbon(float[][] pts, float[][] wid, Colour col) {
        int n = pts.length;
        for (int i = 0; i < n - 1; i++) {
            float[] a0 = sub(pts[i], wid[i]), a1 = add(pts[i], wid[i]), b0 = sub(pts[i + 1], wid[i + 1]), b1 = add(pts[i + 1], wid[i + 1]);
            float[] nn = norm(cross(sub(a1, a0), sub(b0, a0)));
            float t0 = (float) i / (n - 1), t1 = (float) (i + 1) / (n - 1);
            face(new float[][]{a0, a1, b1, b0}, new float[][]{nn, nn, nn, nn}, new float[]{0, 1, 1, 0}, new float[]{t0, t0, t1, t1},
                    new int[]{col.at(t0), col.at(t0), col.at(t1), col.at(t1)});
        }
    }

    /** A ribbon with thickness: {@code thick} per point is half the thickness, as a vector. */
    public static void slab(float[][] pts, float[][] wid, float[][] thick, Colour col) {
        int n = pts.length;
        float[][] top = new float[n][], bot = new float[n][], l0 = new float[n][], l1 = new float[n][], r0 = new float[n][], r1 = new float[n][];
        for (int i = 0; i < n; i++) {
            top[i] = add(pts[i], thick[i]);
            bot[i] = sub(pts[i], thick[i]);
        }
        ribbon(top, wid, col);
        ribbon(bot, wid, col);
        for (int i = 0; i < n - 1; i++) {
            float t0 = (float) i / (n - 1), t1 = (float) (i + 1) / (n - 1);
            for (int side = -1; side <= 1; side += 2) {
                float[] a = add(top[i], scale(wid[i], side)), b = add(top[i + 1], scale(wid[i + 1], side));
                float[] c = add(bot[i + 1], scale(wid[i + 1], side)), d = add(bot[i], scale(wid[i], side));
                float[] nn = norm(scale(wid[i], side));
                face(new float[][]{a, b, c, d}, new float[][]{nn, nn, nn, nn}, new float[]{0, 0, 0.05f, 0.05f}, new float[]{t0, t1, t1, t0},
                        new int[]{col.at(t0), col.at(t1), col.at(t1), col.at(t0)});
            }
        }
    }

    /** A quad given by corners, each with its own normal / uv / colour. */
    static void face(float[][] p, float[][] n, float[] s, float[] t, int[] c) {
        v(p[0][0], p[0][1], p[0][2], s[0], t[0], c[0], n[0][0], n[0][1], n[0][2]);
        v(p[1][0], p[1][1], p[1][2], s[1], t[1], c[1], n[1][0], n[1][1], n[1][2]);
        v(p[2][0], p[2][1], p[2][2], s[2], t[2], c[2], n[2][0], n[2][1], n[2][2]);
        v(p[0][0], p[0][1], p[0][2], s[0], t[0], c[0], n[0][0], n[0][1], n[0][2]);
        v(p[2][0], p[2][1], p[2][2], s[2], t[2], c[2], n[2][0], n[2][1], n[2][2]);
        v(p[3][0], p[3][1], p[3][2], s[3], t[3], c[3], n[3][0], n[3][1], n[3][2]);
    }

    // ------------------------------------------------------------------ sprites facing the camera

    private static final float[] RIGHT = new float[3], UP = new float[3];

    /** Reads the camera's right / up directions in the current model space (call before sprites). */
    public static void cameraAxes() {
        MAT.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MAT);
        RIGHT[0] = MAT.get(0); RIGHT[1] = MAT.get(4); RIGHT[2] = MAT.get(8);
        UP[0] = MAT.get(1); UP[1] = MAT.get(5); UP[2] = MAT.get(9);
        float[] r = norm(RIGHT), u = norm(UP);
        System.arraycopy(r, 0, RIGHT, 0, 3);
        System.arraycopy(u, 0, UP, 0, 3);
    }

    /** A sprite centred at (x, y, z), {@code size} across, turned by {@code rot} radians in the screen plane. */
    public static void sprite(float x, float y, float z, float size, float rot, int argb) {
        float c = (float) Math.cos(rot) * size / 2, s = (float) Math.sin(rot) * size / 2;
        float[] a = {RIGHT[0] * c + UP[0] * s, RIGHT[1] * c + UP[1] * s, RIGHT[2] * c + UP[2] * s};
        float[] b = {-RIGHT[0] * s + UP[0] * c, -RIGHT[1] * s + UP[1] * c, -RIGHT[2] * s + UP[2] * c};
        float[] n = cross(RIGHT, UP);
        float[][] p = {{x - a[0] - b[0], y - a[1] - b[1], z - a[2] - b[2]}, {x + a[0] - b[0], y + a[1] - b[1], z + a[2] - b[2]},
                {x + a[0] + b[0], y + a[1] + b[1], z + a[2] + b[2]}, {x - a[0] + b[0], y - a[1] + b[1], z - a[2] + b[2]}};
        // texture v runs down the screen: the camera's "up" in model space has y flipped by the model transform
        face(p, new float[][]{n, n, n, n}, new float[]{0, 1, 1, 0}, new float[]{1, 1, 0, 0}, new int[]{argb, argb, argb, argb});
    }

    // ------------------------------------------------------------------ vectors

    public static float[] add(float[] a, float[] b) { return new float[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]}; }
    public static float[] sub(float[] a, float[] b) { return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    public static float[] scale(float[] a, float k) { return new float[]{a[0] * k, a[1] * k, a[2] * k}; }
    public static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    public static float[] cross(float[] a, float[] b) { return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    public static float[] norm(float[] a) { float l = (float) Math.sqrt(dot(a, a)); return l < 1e-6f ? new float[]{0, -1, 0} : scale(a, 1 / l); }
    public static float[] p(float x, float y, float z) { return new float[]{x, y, z}; }

    /** A colour that may change along a shape (0..1). */
    public interface Colour { int at(float k); }

    public interface FaceColour { int at(int face, float s, float t); }

    public static Colour solid(final int c) { return new Colour() { public int at(float k) { return c; } }; }

    public static Colour fade(final int a, final int b) { return new Colour() { public int at(float k) { return lerp(a, b, k); } }; }

    public static FaceColour faces(final int c) { return new FaceColour() { public int at(int f, float s, float t) { return c; } }; }

    public static int lerp(int a, int b, float k) {
        k = Math.max(0, Math.min(1, k));
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * k) << 24 | (int) (ar + (br - ar) * k) << 16 | (int) (ag + (bg - ag) * k) << 8 | (int) (ab + (bb - ab) * k);
    }

    public static int alpha(int rgb, int a) { return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF); }

    public static int shade(int c, float k) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)), b = Math.min(255, (int) ((c & 255) * k));
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    /** HSB colour (h in turns), opaque. */
    public static int hsb(float h, float s, float b) { return 0xFF000000 | (java.awt.Color.HSBtoRGB(h, s, b) & 0xFFFFFF); }
}
