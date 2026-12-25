package com.sunclient.gui;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;

import java.nio.ByteBuffer;

/**
 * Liquid glass: what's behind a panel is copied, blurred, bent at the panel's rounded edge like a lens, tinted, and
 * given a bright rim. {@link #capture()} copies the screen (once per frame, before any glass is drawn).
 */
public final class Glass {
    private Glass() {}

    private static int tex = -1, w, h, program;
    private static boolean broken, ready;
    /** Opacity of the next boxes (menus fading in or out); set back to 1 after. */
    public static float fade = 1;

    private static final String VERT = "#version 120\nvoid main(){gl_Position=gl_ModelViewProjectionMatrix*gl_Vertex;}";
    private static final String FRAG = "#version 120\n"
            + "uniform sampler2D tex; uniform vec2 screen, origin, size; uniform float radius, px, blur, fade; uniform vec4 tint;\n"
            + "void main(){\n"
            + " vec2 p=gl_FragCoord.xy-origin-size*0.5, q=abs(p)-size*0.5+radius;\n"
            + " float d=length(max(q,0.0))+min(max(q.x,q.y),0.0)-radius;\n"
            + " vec2 n=(q.x>0.0&&q.y>0.0)?normalize(q)*sign(p):(q.x>q.y?vec2(sign(p.x),0.0):vec2(0.0,sign(p.y)));\n"
            + " float band=min(16.0*px,min(size.x,size.y)*0.3), t=clamp(1.0+d/band,0.0,1.0);\n"
            + " vec2 at=gl_FragCoord.xy-n*t*t*band*1.5;\n"
            + " vec3 c=vec3(0.0); float a=0.0;\n"
            + " for(int i=0;i<20;i++){a+=2.39996; float r=sqrt((float(i)+0.5)/20.0)*blur*px;\n"
            + "  c+=texture2D(tex,clamp((at+vec2(cos(a),sin(a))*r)/screen,0.001,0.999),1.6).rgb;}\n"
            + " c/=20.0; float l=dot(c,vec3(0.299,0.587,0.114)); c=mix(vec3(l),c,1.25);\n"
            + " c=mix(c,tint.rgb,tint.a);\n"
            + " float f=dot(n,normalize(vec2(-0.55,0.83)));\n"
            + " float rim=smoothstep(-1.7*px,-0.4*px,d)*(0.16+0.6*pow(abs(f),3.0));\n"
            + " c+=rim+t*t*t*0.05*(0.5+0.5*f);\n"
            + " gl_FragColor=vec4(c,fade*(1.0-smoothstep(-0.75,0.75,d)));}";

    public static boolean on() { return ClientSettings.get().liquidGlass && !broken; }

    private static int shader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(s, 1000));
        return s;
    }

    private static boolean wanted;

    /** A new frame of a vanilla menu: the first glass button copies what was drawn so far. */
    public static void nextFrame() { wanted = true; }

    public static boolean lazy(float x, float y, float bw, float bh, float r, int tint) {
        if (wanted) { wanted = false; capture(); }
        return draw(x, y, bw, bh, r, tint);
    }

    public static void capture() {
        ready = false;
        if (!on()) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (program == 0) {
                int p = GL20.glCreateProgram();
                GL20.glAttachShader(p, shader(GL20.GL_VERTEX_SHADER, VERT));
                GL20.glAttachShader(p, shader(GL20.GL_FRAGMENT_SHADER, FRAG));
                GL20.glLinkProgram(p);
                if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(p, 1000));
                program = p;
            }
            GlStateManager.enableTexture2D();
            if (tex < 0) tex = GL11.glGenTextures();
            GlStateManager.bindTexture(tex);
            if (w != mc.displayWidth || h != mc.displayHeight) {
                w = mc.displayWidth;
                h = mc.displayHeight;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, w, h, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            }
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
            EXTFramebufferObject.glGenerateMipmapEXT(GL11.GL_TEXTURE_2D);
            ready = true;
        } catch (Throwable t) {
            broken = true;
            SunClient.LOG.warn("Liquid glass off: {}", t.toString());
        }
    }

    /** Glass box in the current GUI coordinates; false if it can't be drawn (the caller draws a plain box). */
    public static boolean draw(float x, float y, float bw, float bh, float r, int tint) {
        if (!ready || !on() || bw <= 0 || bh <= 0) return false;
        Minecraft mc = Minecraft.getMinecraft();
        float sf = new ScaledResolution(mc).getScaleFactor() * RenderUtil.clipScale();
        float ox = RenderUtil.clipX() * sf / RenderUtil.clipScale() + x * sf, oy = RenderUtil.clipY() * sf / RenderUtil.clipScale() + y * sf;
        int before = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.bindTexture(tex);
        GL20.glUseProgram(program);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "tex"), 0);
        GL20.glUniform2f(GL20.glGetUniformLocation(program, "screen"), w, h);
        GL20.glUniform2f(GL20.glGetUniformLocation(program, "origin"), ox, mc.displayHeight - oy - bh * sf);
        GL20.glUniform2f(GL20.glGetUniformLocation(program, "size"), bw * sf, bh * sf);
        GL20.glUniform1f(GL20.glGetUniformLocation(program, "blur"), Look.blur());
        GL20.glUniform1f(GL20.glGetUniformLocation(program, "fade"), fade);
        GL20.glUniform1f(GL20.glGetUniformLocation(program, "radius"), Math.min(r, Math.min(bw, bh) / 2f) * sf);
        GL20.glUniform1f(GL20.glGetUniformLocation(program, "px"), Math.max(1f, com.sunclient.util.Retina.scale()));
        GL20.glUniform4f(GL20.glGetUniformLocation(program, "tint"), ((tint >> 16) & 0xFF) / 255f, ((tint >> 8) & 0xFF) / 255f,
                (tint & 0xFF) / 255f, (tint >>> 24) / 255f);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        wr.pos(x - 1, y + bh + 1, 0).endVertex();
        wr.pos(x + bw + 1, y + bh + 1, 0).endVertex();
        wr.pos(x + bw + 1, y - 1, 0).endVertex();
        wr.pos(x - 1, y - 1, 0).endVertex();
        t.draw();
        GL20.glUseProgram(before);
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
        return true;
    }
}
