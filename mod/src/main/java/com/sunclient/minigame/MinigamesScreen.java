package com.sunclient.minigame;

import com.sunclient.config.ClientSettings;
import com.sunclient.util.UiSound;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * The minigame picker (M, the lobby, or Mods → Minigames): Minecraft's dirt background, its font and item icons.
 * Flappy Blocks with four difficulties (Insane unlocks the Elytra Wings), and Solar Sprint.
 */
public class MinigamesScreen extends GuiScreen {
    private static final ResourceLocation DIRT = new ResourceLocation("textures/gui/options_background.png");
    private final GuiScreen parent;
    private int hoverCard = -1, hoverLevel = -1, hoverParty = -1;
    private boolean hoverWings;

    public MinigamesScreen(GuiScreen parent) { this.parent = parent; }

    @Override
    public boolean doesGuiPauseGame() { return true; }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
        if (key >= Keyboard.KEY_1 && key <= Keyboard.KEY_4) mc.displayGuiScreen(new FlappyBlocks(this, key - Keyboard.KEY_1));
        if (key == Keyboard.KEY_5) mc.displayGuiScreen(new SolarSprint(this));
        if (key == Keyboard.KEY_6) mc.displayGuiScreen(new GhostGlide(this));
        if (key == Keyboard.KEY_7) mc.displayGuiScreen(new PrismParty(this));
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        if (button != 0) return;
        if (hoverLevel >= 0) { UiSound.click(); mc.displayGuiScreen(new FlappyBlocks(this, hoverLevel)); }
        else if (hoverParty == 0) { UiSound.click(); mc.displayGuiScreen(new GhostGlide(this)); }
        else if (hoverParty == 1) { UiSound.click(); mc.displayGuiScreen(new PrismParty(this)); }
        else if (hoverCard == 1) { UiSound.click(); mc.displayGuiScreen(new SolarSprint(this)); }
        else if (hoverWings) {
            ClientSettings s = ClientSettings.get();
            s.cape = "wings".equals(s.cape) ? "none" : "wings";
            s.save();
            UiSound.click();
        }
    }

    private void dirt() {
        mc.getTextureManager().bindTexture(DIRT);
        GlStateManager.color(1, 1, 1, 1);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        float k = 32f;
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        wr.pos(0, height, 0).tex(0, height / k).color(64, 64, 64, 255).endVertex();
        wr.pos(width, height, 0).tex(width / k, height / k).color(64, 64, 64, 255).endVertex();
        wr.pos(width, 0, 0).tex(width / k, 0).color(64, 64, 64, 255).endVertex();
        wr.pos(0, 0, 0).tex(0, 0).color(64, 64, 64, 255).endVertex();
        t.draw();
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        dirt();
        FontRenderer fr = fontRendererObj;
        drawCenteredString(fr, "§lMinigames", width / 2, 18, 0xFFFFFF);
        drawCenteredString(fr, "§7Pick a game. Esc goes back.", width / 2, 32, 0xFFFFFF);
        ClientSettings s = ClientSettings.get();
        int gap = 12, cw = Math.min(210, (width - 32 - gap * 2) / 3), ch = 170, x0 = width / 2 - (cw * 3 + gap * 2) / 2, y0 = Math.max(50, height / 2 - ch / 2);
        hoverCard = -1; hoverLevel = -1; hoverWings = false; hoverParty = -1;
        for (int i = 0; i < 3; i++) {
            int x = x0 + i * (cw + gap);
            boolean over = mx >= x && mx < x + cw && my >= y0 && my < y0 + ch;
            if (over) hoverCard = i;
            Gui.drawRect(x - 1, y0 - 1, x + cw + 1, y0 + ch + 1, over ? 0xFFFFFFFF : 0xFF000000);
            Gui.drawRect(x, y0, x + cw, y0 + ch, 0xC0101010);
            // big item icon
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 12, y0 + 12, 0);
            GlStateManager.scale(2, 2, 1);
            RenderHelper.enableGUIStandardItemLighting();
            itemRender.renderItemAndEffectIntoGUI(new ItemStack(i == 0 ? Items.feather : i == 1 ? Item(Blocks.rail) : Items.ghast_tear), 0, 0);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
            fr.drawStringWithShadow(i == 0 ? "§lFlappy Blocks" : i == 1 ? "§lSolar Sprint" : "§lParty Games", x + 50, y0 + 16, 0xFFFFFF);
            fr.drawStringWithShadow(i == 0 ? "§7Glide through pillars" : i == 1 ? "§7Jump, slide, dodge" : (com.sunclient.net.SunNet.SOON ? "§7Solo, parties coming soon" : "§7With your SunNet party"), x + 50, y0 + 28, 0xFFFFFF);
            if (i == 0) {
                fr.drawStringWithShadow("§eChoose a difficulty:", x + 12, y0 + 58, 0xFFFFFF);
                for (int l = 0; l < 4; l++) {
                    int bx = x + 12, by = y0 + 72 + l * 18, bw = cw - 24;
                    boolean o = mx >= bx && mx < bx + bw && my >= by && my < by + 15;
                    if (o) hoverLevel = l;
                    Gui.drawRect(bx, by, bx + bw, by + 15, o ? 0xFF5A5A5A : 0xFF2C2C2C);
                    Gui.drawRect(bx, by, bx + bw, by + 1, 0xFF8A8A8A);
                    Integer best = s.best.get("flappy_" + l);
                    fr.drawStringWithShadow((l + 1) + "  " + FlappyBlocks.LEVELS[l] + (l == 3 ? " §6★" : ""), bx + 6, by + 4, 0xFFFFFF);
                    String b = "§7best " + (best == null ? 0 : best);
                    fr.drawStringWithShadow(b, bx + bw - 6 - fr.getStringWidth(b), by + 4, 0xFFFFFF);
                }
                boolean has = !com.sunclient.cosmetic.Catalog.SOON && s.unlocked.contains("wings");
                int wy = y0 + ch - 20;
                if (has) {
                    boolean worn = "wings".equals(s.cape);
                    String w = worn ? "§aElytra Wings: worn §7(click to take off)" : "§6Elytra Wings unlocked §7(click to wear)";
                    hoverWings = mx >= x + 12 && mx < x + cw - 12 && my >= wy && my < wy + 12;
                    fr.drawStringWithShadow(w, x + 12, wy + 2, 0xFFFFFF);
                } else if (!com.sunclient.cosmetic.Catalog.SOON) fr.drawStringWithShadow("§7Score " + FlappyBlocks.WIN_SCORE + " on Insane: §6Elytra Wings", x + 12, wy + 2, 0xFFFFFF);
            } else if (i == 2) {
                party(fr, x, y0, cw, ch, mx, my);
            } else {
                Integer best = s.best.get("sprint");
                fr.drawStringWithShadow("§eControls", x + 12, y0 + 58, 0xFFFFFF);
                String[] lines = {"A / D  switch lanes", "Space  jump the fences", "S  slide under beams", "Dodge the TNT walls", "Grab the gold ingots"};
                for (int k = 0; k < lines.length; k++) fr.drawStringWithShadow("§7" + lines[k], x + 12, y0 + 72 + k * 12, 0xFFFFFF);
                fr.drawStringWithShadow("§7Best §f" + (best == null ? 0 : best), x + 12, y0 + ch - 34, 0xFFFFFF);
                fr.drawStringWithShadow(over ? "§a▶ Click to run (or press 5)" : "§8Click to run (or press 5)", x + 12, y0 + ch - 20, 0xFFFFFF);
            }
        }
    }

    /** The party card: Ghost Glide and Prism Party, plus who you'd play with. */
    private void party(FontRenderer fr, int x, int y0, int cw, int ch, int mx, int my) {
        String[][] games = {{"6  Ghost Glide", "Flappy race, friends as ghosts"}, {"7  Prism Party", "Stand on the colour, last one wins"}};
        for (int l = 0; l < 2; l++) {
            int bx = x + 12, by = y0 + 52 + l * 34, bw = cw - 24;
            boolean o = mx >= bx && mx < bx + bw && my >= by && my < by + 28;
            if (o) hoverParty = l;
            Gui.drawRect(bx, by, bx + bw, by + 28, o ? 0xFF5A5A5A : 0xFF2C2C2C);
            Gui.drawRect(bx, by, bx + bw, by + 1, 0xFF8A8A8A);
            fr.drawStringWithShadow(games[l][0], bx + 6, by + 5, 0xFFFFFF);
            fr.drawStringWithShadow("§7" + fr.trimStringToWidth(games[l][1], bw - 12), bx + 6, by + 16, 0xFFFFFF);
        }
        com.sunclient.net.SunNet net = com.sunclient.net.SunNet.current();
        String who;
        if (com.sunclient.net.SunNet.SOON) who = "§7Solo for now, parties coming soon";
        else if (net == null || !net.signedIn()) who = "§7Sign in to play with friends";
        else {
            int n = net.party().members.size();
            who = n > 1 ? "§aParty of " + n + " §7(leader starts)" : "§7Solo: invite with /sunparty";
        }
        fr.drawStringWithShadow(fr.trimStringToWidth(who, cw - 24), x + 12, y0 + ch - 34, 0xFFFFFF);
        fr.drawStringWithShadow("§8Last one standing wins", x + 12, y0 + ch - 20, 0xFFFFFF);
    }

    private static net.minecraft.item.Item Item(net.minecraft.block.Block b) { return net.minecraft.item.Item.getItemFromBlock(b); }
}
