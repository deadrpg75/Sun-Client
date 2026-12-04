package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.mods.Crosshair;
import com.vortexclient.util.PackCrosshair;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

import java.io.IOException;
import java.util.List;

/**
 * Shown when loaded resource packs bring their own crosshairs: a preview of each (with a tick box) and what
 * keeping a copy in the Vortex crosshair library gives you. "Add" saves the ticked ones and makes the one from
 * the highest pack (what's on screen now) the Vortex crosshair; "Not now" leaves everything as it is. Either way
 * these crosshairs aren't offered again.
 */
public class CrosshairPackPrompt extends VortexScreen {
    private final List<PackCrosshair.Found> found;
    private final boolean[] ticked;

    public CrosshairPackPrompt(GuiScreen parent, List<PackCrosshair.Found> found) {
        super(parent);
        this.found = found;
        this.ticked = new boolean[found.size()];
        java.util.Arrays.fill(ticked, true);
    }

    private static final float ROW = 40;

    @Override
    protected void render(float pt) {
        int n = found.size();
        float w = Math.min(320, width - 40), x = (width - w) / 2f;
        float tw = w - 36;
        float intro = 70, buttons = 40;
        float listH = Math.min(n * ROW, Math.max(ROW, height - 40 - 50 - intro - buttons));
        float h = 50 + listH + intro + buttons;
        float y = Math.max(12, (height - h) / 2f);
        Theme.card(x, y, w, h, 12, Theme.SURFACE);
        float cx = x + 18, cy = y + 16;

        Text.draw(n == 1 ? "NEW CROSSHAIR FOUND" : n + " NEW CROSSHAIRS FOUND", cx, cy, 6.5f, Text.BOLD, Theme.ACCENT);
        cy += Text.height(6.5f) + 4;
        String title = n == 1 ? found.get(0).pack + " has its own crosshair" : "Your resource packs have their own crosshairs";
        Text.draw(Text.trim(title, tw, 11, Text.BOLD), cx, cy, 11, Text.BOLD, Theme.INK_STRONG);
        cy += Text.height(11) + 8;

        // one row per crosshair: tick box, preview over light and dark halves, pack name (highest pack first)
        float listTop = cy;
        clip(cx - 2, listTop, tw + 4, listH);
        Crosshair ch = VortexClient.modules.crosshair;
        int sf = new ScaledResolution(mc).getScaleFactor();
        float ry = listTop - scroll;
        for (int k = n - 1; k >= 0; k--) {
            final int i = k;
            PackCrosshair.Found f = found.get(i);
            boolean over = hit(cx, ry, tw, ROW - 4, new Runnable() { public void run() { ticked[i] = !ticked[i]; } });
            RenderUtil.roundedRect(cx, ry, tw, ROW - 4, 7, over ? Theme.SURFACE_HI : Theme.SURFACE_LO);
            // tick box
            float bx = cx + 8, by = ry + (ROW - 4) / 2f - 5;
            RenderUtil.roundedRect(bx, by, 10, 10, 3, ticked[i] ? Theme.ACCENT : Theme.LINE);
            if (ticked[i]) Text.centered("✓", bx + 5, by + (10 - Text.height(7)) / 2f, 7, Text.BOLD, 0xFFFFFFFF);
            // preview
            float pw = 64, ph = ROW - 12, px = bx + 18, py = ry + 4;
            pushClip(px, py, pw, ph);
            RenderUtil.gradient(px, py, pw / 2f, ph, 0xFF87B6E8, 0xFF5E8C4A);
            RenderUtil.gradient(px + pw / 2f, py, pw / 2f, ph, 0xFF2B2E3A, 0xFF3D2B22);
            GlStateManager.pushMatrix();
            GlStateManager.scale(1f / sf, 1f / sf, 1f);
            ch.drawEntryAt(f.entry, (px + pw / 4f) * sf, (py + ph / 2f) * sf, 1);
            ch.drawEntryAt(f.entry, (px + pw * 3 / 4f) * sf, (py + ph / 2f) * sf, 1);
            GlStateManager.popMatrix();
            popClip();
            // name, and which one is on screen now
            float nx = px + pw + 10, nw = cx + tw - nx - 6;
            Text.draw(Text.trim(f.pack, nw, 8, Text.SEMIBOLD), nx, ry + 8, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(f.inUse ? "In use now" : "Hidden by a higher pack", nx, ry + 20, 6.5f, Text.REGULAR, f.inUse ? Theme.ACCENT : Theme.INK_SOFT);
            ry += ROW;
        }
        unclip();
        scrollMax = Math.max(0, n * ROW - listH);
        cy = listTop + listH + 10;

        for (String line : Text.wrap("You can keep a copy in your Solar crosshair library. Saved there, a crosshair:", tw, 7.5f, Text.REGULAR)) {
            Text.draw(line, cx, cy, 7.5f, Text.REGULAR, Theme.INK);
            cy += Text.height(7.5f) + 1;
        }
        cy += 3;
        String[] points = {
                "stays with you when you change or remove resource packs",
                "can be recoloured, faded or resized, and change colour on a target",
                "is drawn in real pixels, so it stays sharp at any GUI scale",
        };
        for (String p : points) {
            RenderUtil.circle(cx + 3, cy + Text.height(7f) / 2f, 1.6f, Theme.ACCENT);
            Text.draw(Text.trim(p, tw - 10, 7f, Text.REGULAR), cx + 10, cy, 7f, Text.REGULAR, Theme.INK_SOFT);
            cy += Text.height(7f) + 2;
        }

        int count = 0;
        for (boolean t : ticked) if (t) count++;
        float bby = y + h - 30, bw = (tw - 6) / 2f;
        button("later", "Not now", cx, bby, bw, 18, false, new Runnable() { public void run() { close(false); } });
        String add = n == 1 ? "Add to library" : count == 0 ? "Add to library" : "Add " + count + " to library";
        final boolean any = count > 0;
        button("add", add, cx + bw + 6, bby, bw, 18, true, new Runnable() { public void run() { if (any) close(true); } });
    }

    /** Same as clicking "Add" (true) or "Not now" (false). */
    public void close(boolean add) {
        if (add) {
            // save the ticked ones; use the one on screen now if ticked, else the highest ticked one
            Crosshair ch = VortexClient.modules.crosshair;
            int use = -1, inUse = -1;
            for (int i = 0; i < found.size(); i++) {
                if (!ticked[i]) continue;
                use = ch.addToLibrary(found.get(i).entry);
                if (found.get(i).inUse) inUse = use;
            }
            if (inUse >= 0) use = inUse;
            if (use >= 0) ch.useFromLibrary(use);
        }
        PackCrosshair.answered(found);
        back();
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == org.lwjgl.input.Keyboard.KEY_ESCAPE) { close(false); return; }
        try { super.keyTyped(c, key); } catch (Exception e) { throw com.vortexclient.util.Sneaky.rethrow(e); }
    }

    @Override
    public boolean doesGuiPauseGame() { return true; }
}
