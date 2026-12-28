package com.sunclient.module.mods;

import com.sunclient.event.EventBus;
import com.sunclient.event.RenderWorldLastEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Set;

/**
 * A marker above your teammates: your SunNet party and / or players on your scoreboard team. Only players the game
 * already shows you (in render distance); the marker can show through walls so you can find each other.
 */
public class TeamView extends Module {
    public static TeamView INSTANCE;
    public final ModeSetting source = add(new ModeSetting("Teammates", "Party and team", "Party", "Scoreboard team"));
    public final ColorSetting color = add(new ColorSetting("Marker colour", 0xFF5CE1E6));
    public final BoolSetting teamColour = add(new BoolSetting("Use team colour", true));
    public final NumberSetting size = add(new NumberSetting("Marker size", 100, 50, 250, 10, "%"));
    public final BoolSetting distance = add(new BoolSetting("Show distance", true));
    public final BoolSetting names = add(new BoolSetting("Show name", false));
    public final BoolSetting walls = add(new BoolSetting("Through walls", true));

    private final Set<String> party = new HashSet<String>();
    private long partyAt;

    public TeamView() {
        super("Team View", com.sunclient.net.SunNet.SOON ? "Markers above your teammates" : "Markers above party members", Category.MODS, false);
        withId("team_view");
        INSTANCE = this;
        EventBus.register(this);
    }

    private void refreshParty() {
        if (System.currentTimeMillis() - partyAt < 2000) return;
        partyAt = System.currentTimeMillis();
        party.clear();
        com.sunclient.net.SunNet net = com.sunclient.net.SunNet.current();
        if (net == null || !net.signedIn()) return;
        for (com.sunclient.net.SunNet.Person p : net.party().members) if (p.mcName != null && !p.mcName.isEmpty()) party.add(p.mcName.toLowerCase());
    }

    @Override public String problem() {
        return com.sunclient.net.SunNet.SOON && source.is("Party") ? "Parties are coming soon" : super.problem();
    }

    private boolean mate(EntityPlayer p) {
        if (p == mc.thePlayer || p.isInvisible()) return false;
        boolean usePart = !source.is("Scoreboard team"), useTeam = !source.is("Party");
        if (usePart && party.contains(p.getName().toLowerCase())) return true;
        return useTeam && mc.thePlayer.getTeam() != null && mc.thePlayer.isOnSameTeam(p);
    }

    @SubscribeEvent
    public void onWorld(RenderWorldLastEvent e) {
        if (!isEnabled() || mc.theWorld == null || mc.thePlayer == null) return;
        refreshParty();
        Entity view = mc.getRenderViewEntity();
        float pt = e.partialTicks;
        double vx = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double vy = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double vz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        for (EntityPlayer p : mc.theWorld.playerEntities) {
            if (!mate(p)) continue;
            double x = p.lastTickPosX + (p.posX - p.lastTickPosX) * pt - vx;
            double y = p.lastTickPosY + (p.posY - p.lastTickPosY) * pt - vy + p.height + 0.8;
            double z = p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * pt - vz;
            int c = color.get();
            if (teamColour.get() && p.getTeam() != null) {
                String pre = net.minecraft.scoreboard.ScorePlayerTeam.formatPlayerName(p.getTeam(), "x");
                int i = pre.lastIndexOf('§');
                if (i >= 0 && i + 1 < pre.length()) {
                    int code = "0123456789abcdef".indexOf(Character.toLowerCase(pre.charAt(i + 1)));
                    if (code >= 0) c = 0xFF000000 | mc.fontRendererObj.getColorCode("0123456789abcdef".charAt(code));
                }
            }
            draw(p, x, y, z, c, Math.sqrt(x * x + y * y + z * z));
        }
    }

    private void draw(EntityPlayer p, double x, double y, double z, int c, double dist) {
        float s = (float) Math.max(0.025, dist * 0.004) * size.getFloat() / 100f;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0, 1, 0);
        GlStateManager.rotate(mc.getRenderManager().playerViewX, 1, 0, 0);
        GlStateManager.scale(-s, -s, s);
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        if (walls.get()) GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableTexture2D();
        float r = ((c >> 16) & 255) / 255f, g = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);   // a downward-pointing diamond
        w.pos(0, -10, 0).color(r, g, b, 1f).endVertex(); w.pos(-6, -4, 0).color(r, g, b, 1f).endVertex(); w.pos(6, -4, 0).color(r, g, b, 1f).endVertex();
        w.pos(-6, -4, 0).color(r * 0.7f, g * 0.7f, b * 0.7f, 1f).endVertex(); w.pos(0, 6, 0).color(r * 0.7f, g * 0.7f, b * 0.7f, 1f).endVertex(); w.pos(6, -4, 0).color(r * 0.7f, g * 0.7f, b * 0.7f, 1f).endVertex();
        t.draw();
        GlStateManager.enableTexture2D();
        String text = (names.get() ? p.getName() + " " : "") + (distance.get() ? (int) dist + "m" : "");
        if (!text.trim().isEmpty()) {
            int tw = mc.fontRendererObj.getStringWidth(text);
            mc.fontRendererObj.drawStringWithShadow(text, -tw / 2f, -22, 0xFFFFFFFF);
        }
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }
}
