package com.vortexclient.gui;

import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Every loaded Forge mod: a searchable list on the left, details and its config screen on the right. */
public class ForgeModsScreen extends VortexScreen {
    private final List<ModContainer> all = new ArrayList<ModContainer>();
    private ModContainer selected;
    private String query = "";
    private boolean searchFocused = true;

    public ForgeModsScreen(GuiScreen parent) {
        super(parent);
        for (ModContainer m : Loader.instance().getModList()) all.add(m);
        if (!all.isEmpty()) selected = all.get(0);
    }

    private List<ModContainer> filtered() {
        List<ModContainer> out = new ArrayList<ModContainer>();
        String q = query.toLowerCase();
        for (ModContainer m : all) {
            if (q.isEmpty() || m.getName().toLowerCase().contains(q) || m.getModId().toLowerCase().contains(q)) out.add(m);
        }
        return out;
    }

    private static IModGuiFactory factory(ModContainer m) {
        try { return FMLClientHandler.instance().getGuiFactoryFor(m); } catch (Throwable t) { return null; }
    }

    private void openConfig(ModContainer m) {
        IModGuiFactory f = factory(m);
        if (f == null || f.mainConfigGuiClass() == null) return;
        try {
            GuiScreen gui = f.mainConfigGuiClass().getConstructor(GuiScreen.class).newInstance(this);
            mc.displayGuiScreen(gui);
        } catch (Throwable t) {
            com.vortexclient.VortexClient.LOG.warn("Could not open config for {}", m.getModId(), t);
        }
    }

    @Override
    protected void render(float pt) {
        float top = header("Forge Mods", all.size() + " loaded");
        float pad = pad();
        float listW = Math.min(190, width * 0.4f);
        float x = pad, y = top + 2, h = height - y - pad;

        // search
        Theme.card(x, y, listW, 18, 9, Theme.SURFACE);
        hit(x, y, listW, 18, new Runnable() { public void run() { searchFocused = true; } });
        Icons.search(x + 11, y + 9, Theme.INK_SOFT);
        boolean caret = searchFocused && (System.currentTimeMillis() / 500) % 2 == 0;
        if (query.isEmpty()) Text.draw("Search mods", x + 23, y + 5, 7.5f, Text.REGULAR, Theme.INK_FAINT);
        float qw = Text.draw(query, x + 20, y + 5, 7.5f, Text.MEDIUM, Theme.INK);
        if (caret) RenderUtil.rect(x + 21 + qw, y + 4, 0.8f, 10, Theme.ACCENT);

        // list
        float ly = y + 24, lh = h - 24;
        Theme.card(x, ly, listW, lh, 8, Theme.SURFACE);
        clip(x, ly + 3, listW, lh - 6);
        List<ModContainer> mods = filtered();
        float rowH = 24, ry = ly + 4 - scroll;
        for (final ModContainer m : mods) {
            boolean sel = m == selected;
            boolean over = hit(x + 4, ry, listW - 8, rowH - 2, new Runnable() { public void run() { selected = m; } });
            float f = fade("m" + m.getModId(), over || sel);
            if (f > 0.01f) RenderUtil.roundedRect(x + 4, ry, listW - 8, rowH - 2, 5, sel ? Theme.alpha(Theme.ACCENT, 0x2A) : RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));
            // letter badge
            RenderUtil.roundedRect(x + 9, ry + 4, 14, 14, 4, sel ? Theme.ACCENT : Theme.SURFACE_LO);
            String letter = m.getName().isEmpty() ? "?" : m.getName().substring(0, 1).toUpperCase();
            Text.centered(letter, x + 16, ry + 4 + (14 - Text.height(7.5f)) / 2f, 7.5f, Text.BOLD, sel ? 0xFFFFFFFF : Theme.INK);
            Text.draw(Text.trim(m.getName(), listW - 44, 8, Text.SEMIBOLD), x + 28, ry + 2, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(Text.trim(m.getVersion(), listW - 44, 6.5f, Text.REGULAR), x + 28, ry + 12, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            com.vortexclient.module.Impact.Level lvl = com.vortexclient.module.Impact.forgeMod(m.getModId(), ModMenuScreen.quality());
            if (lvl != null) RenderUtil.circle(x + listW - 10, ry + 8, 2.4f, com.vortexclient.module.Impact.color(lvl));
            ry += rowH;
        }
        unclip();
        scrollMax = Math.max(0, mods.size() * rowH - (lh - 8));

        // details
        float dx = x + listW + 10, dw = width - dx - pad;
        Theme.card(dx, y, dw, h + 0, 8, Theme.SURFACE);
        if (selected == null) {
            Text.centered("No mods match", dx + dw / 2f, y + h / 2f, 8, Text.MEDIUM, Theme.INK_SOFT);
            return;
        }
        final ModContainer m = selected;
        float cy = y + 14;
        Text.draw(Text.trim(m.getName(), dw - 28, 14, Text.BOLD), dx + 14, cy, 14, Text.BOLD, Theme.INK_STRONG);
        cy += Text.height(14) + 2;
        Text.draw("Version " + m.getVersion() + "   ·   " + m.getModId(), dx + 14, cy, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        cy += 16;

        IModGuiFactory f = factory(m);
        boolean configurable = f != null && f.mainConfigGuiClass() != null;
        if (configurable) {
            button("config", "Configure", dx + 14, cy, 70, 18, true, new Runnable() { public void run() { openConfig(m); } });
        } else {
            RenderUtil.roundedRect(dx + 14, cy, 98, 18, 9, Theme.SURFACE_LO);
            Text.centered("No settings screen", dx + 63, cy + (18 - Text.height(7)) / 2f, 7, Text.MEDIUM, Theme.INK_FAINT);
        }
        cy += 30;

        RenderUtil.rect(dx + 14, cy, dw - 28, 1, Theme.LINE);
        cy += 10;
        String desc = m.getMetadata() != null ? m.getMetadata().description : null;
        if (desc == null || desc.trim().isEmpty()) desc = "No description.";
        for (String line : Text.wrap(desc.replace("\n", " "), dw - 28, 8, Text.REGULAR)) {
            if (cy > y + h - 36) break;
            Text.draw(line, dx + 14, cy, 8, Text.REGULAR, Theme.INK);
            cy += Text.height(8) + 2;
        }
        if (m.getMetadata() != null && m.getMetadata().authorList != null && !m.getMetadata().authorList.isEmpty()) {
            StringBuilder a = new StringBuilder();
            for (String s : m.getMetadata().authorList) a.append(a.length() == 0 ? "" : ", ").append(s);
            Text.draw(Text.trim("By " + a, dw - 28, 7.5f, Text.MEDIUM), dx + 14, y + h - 22, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (!searchFocused) return;
        if (key == Keyboard.KEY_BACK) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); }
        else if (c >= 32 && c < 127 && query.length() < 32) query += c;
        scrollTarget = 0;
        List<ModContainer> f = filtered();
        if (!f.contains(selected)) selected = f.isEmpty() ? null : f.get(0);
    }
}
