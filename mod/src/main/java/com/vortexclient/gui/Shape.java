package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * Rounded boxes drawn by a signed-distance shader: edges anti-aliased per screen pixel at any size, vertical gradients,
 * borders, and soft shadows / glows that are real blurs instead of stacked outlines. Falls back to {@link RenderUtil}
 * when shaders aren't available.
 */
public final class Shape {
    private Shape() {}

    private static int program;
    private static boolean broken;
    private static int uRect, uRadius, uSoft, uTop, uBottom, uBorder, uBorderW;

    private static final String VERT = "#version 120\nvarying vec2 p;\n"
            + "void main(){p=gl_Vertex.xy;gl_Position=gl_ModelViewProjectionMatrix*gl_Vertex;}";
    private static final String FRAG = "#version 120\nvarying vec2 p;\n"
            + "uniform vec4 rect, top, bottom, border; uniform float radius, soft, borderW;\n"
            + "void main(){\n"
            + " vec2 h=rect.zw*0.5, q=abs(p-rect.xy-h)-h+radius;\n"
            + " float d=length(max(q,0.0))+min(max(q.x,q.y),0.0)-radius;\n"
            + " float aa=max(fwidth(d),1e-4);\n"
            + " vec4 fill=mix(top,bottom,clamp((p.y-rect.y)/rect.w,0.0,1.0));\n"
            + " if(soft>0.0){float a=1.0-smoothstep(-soft,soft,d);gl_FragColor=vec4(fill.rgb,fill.a*a*a);return;}\n"
            + " float inner=clamp(0.5-(d+borderW)/aa,0.0,1.0);\n"
            + " vec4 c=borderW>0.0?mix(border,fill,inner):fill;\n"
            + " gl_FragColor=vec4(c.rgb,c.a*clamp(0.5-d/aa,0.0,1.0));}";

    private static int shader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(s, 1000));
        return s;
    }

    private static boolean ready() {
        if (broken) return false;
        if (program != 0) return true;
        try {
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, shader(GL20.GL_VERTEX_SHADER, VERT));
            GL20.glAttachShader(p, shader(GL20.GL_FRAGMENT_SHADER, FRAG));
            GL20.glLinkProgram(p);
            if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(p, 1000));
            uRect = GL20.glGetUniformLocation(p, "rect");
            uRadius = GL20.glGetUniformLocation(p, "radius");
            uSoft = GL20.glGetUniformLocation(p, "soft");
            uTop = GL20.glGetUniformLocation(p, "top");
            uBottom = GL20.glGetUniformLocation(p, "bottom");
            uBorder = GL20.glGetUniformLocation(p, "border");
            uBorderW = GL20.glGetUniformLocation(p, "borderW");
            program = p;
            return true;
        } catch (Throwable t) {
            broken = true;
            VortexClient.LOG.warn("Shape shader off: {}", t.toString());
            return false;
        }
    }

    private static void colour(int loc, int c) {
        GL20.glUniform4f(loc, ((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
    }

    private static void draw(float x, float y, float w, float h, float r, float soft, int top, int bottom, float bw, int border) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        int before = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GL20.glUseProgram(program);
        GL20.glUniform4f(uRect, x, y, w, h);
        GL20.glUniform1f(uRadius, r);
        GL20.glUniform1f(uSoft, soft);
        GL20.glUniform1f(uBorderW, bw);
        colour(uTop, top);
        colour(uBottom, bottom);
        colour(uBorder, border);
        float m = soft * 1.2f + 2;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        wr.pos(x - m, y + h + m, 0).endVertex();
        wr.pos(x + w + m, y + h + m, 0).endVertex();
        wr.pos(x + w + m, y - m, 0).endVertex();
        wr.pos(x - m, y - m, 0).endVertex();
        t.draw();
        GL20.glUseProgram(before);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    /** A filled rounded box. */
    public static void box(float x, float y, float w, float h, float r, int color) { box(x, y, w, h, r, color, color, 0, 0); }

    /** A rounded box, top colour fading to bottom colour, with an inside border of width bw (0 = none). */
    public static void box(float x, float y, float w, float h, float r, int top, int bottom, float bw, int border) {
        if (ready()) { draw(x, y, w, h, r, 0, top, bottom, bw, border); return; }
        if (top == bottom) RenderUtil.roundedRect(x, y, w, h, r, top); else RenderUtil.gradient(x, y, w, h, top, bottom);
        if (bw > 0) RenderUtil.roundedOutline(x, y, w, h, r, bw, border);
    }

    /** Only the border of a rounded box. */
    public static void outline(float x, float y, float w, float h, float r, float bw, int color) {
        box(x, y, w, h, r, 0, 0, bw, color);
    }

    /** A soft shadow or glow under a box: the box's shape blurred by {@code blur} GUI units each way. */
    public static void shadow(float x, float y, float w, float h, float r, float blur, int color) {
        if (!ready()) { RenderUtil.roundedRect(x - blur * 0.3f, y - blur * 0.1f, w + blur * 0.6f, h + blur * 0.6f, r + blur * 0.3f, Theme.alpha(color, (color >>> 24) / 3)); return; }
        draw(x, y, w, h, r, Math.max(0.5f, blur), color, color, 0, 0);
    }

    public static void circle(float cx, float cy, float r, int color) { box(cx - r, cy - r, r * 2, r * 2, r, color); }

    public static void circle(float cx, float cy, float r, int top, int bottom, float bw, int border) {
        box(cx - r, cy - r, r * 2, r * 2, r, top, bottom, bw, border);
    }

    public static void glow(float cx, float cy, float r, float blur, int color) { shadow(cx - r, cy - r, r * 2, r * 2, r, blur, color); }
}
