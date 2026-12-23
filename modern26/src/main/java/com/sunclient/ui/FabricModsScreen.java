package com.sunclient.ui;

import net.minecraft.client.gui.screens.Screen;
import com.sunclient.module.HudModule;
import com.sunclient.module.Module;
import com.sunclient.module.Modules;
import com.sunclient.module.Setting;
import com.sunclient.config.ClientSettings;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;


import java.util.ArrayList;
import java.util.List;

/** Every loaded Fabric mod: a searchable list on the left, details and its config screen on the right. */
public class FabricModsScreen extends SunScreen {
    private final List<ModContainer> all = new ArrayList<>();
    private ModContainer selected;
    private String query = "";
    private boolean searchFocused = true;

    public FabricModsScreen(Screen parent) {
        super(parent);
        for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
            if (m.getContainingMod().isPresent() || m.getMetadata().getId().equals("java")) continue;   // Fabric API's modules, Java itself
            all.add(m);
        }
        all.sort((a, b) -> name(a).compareToIgnoreCase(name(b)));
        if (!all.isEmpty()) selected = all.get(0);
    }

    private List<ModContainer> filtered() {
        List<ModContainer> out = new ArrayList<>();
        String q = query.toLowerCase();
        for (ModContainer m : all) {
            if (q.isEmpty() || name(m).toLowerCase().contains(q) || id(m).toLowerCase().contains(q)) out.add(m);
        }
        return out;
    }

    private static String name(ModContainer m) { return m.getMetadata().getName(); }
    private static String id(ModContainer m) { return m.getMetadata().getId(); }
    private static String version(ModContainer m) { return m.getMetadata().getVersion().getFriendlyString(); }

    /** The mod's config screen through Mod Menu's API, or null. */
    private Screen configScreen(ModContainer m) {
        try {
            for (net.fabricmc.loader.api.entrypoint.EntrypointContainer<com.terraformersmc.modmenu.api.ModMenuApi> e :
                    FabricLoader.getInstance().getEntrypointContainers("modmenu", com.terraformersmc.modmenu.api.ModMenuApi.class)) {
                if (!e.getProvider().getMetadata().getId().equals(id(m))) continue;
                com.terraformersmc.modmenu.api.ConfigScreenFactory<?> f = e.getEntrypoint().getModConfigScreenFactory();
                return f == null ? null : f.create(this);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private boolean configurable(ModContainer m) {
        try {
            for (net.fabricmc.loader.api.entrypoint.EntrypointContainer<com.terraformersmc.modmenu.api.ModMenuApi> e :
                    FabricLoader.getInstance().getEntrypointContainers("modmenu", com.terraformersmc.modmenu.api.ModMenuApi.class))
                if (e.getProvider().getMetadata().getId().equals(id(m))) return true;
        } catch (Throwable ignored) {}
        return id(m).equals("sunclient");
    }

    private void openConfig(ModContainer m) {
        if (id(m).equals("sunclient")) { mc.gui.setScreen(new ModMenuScreen(this)); return; }
        Screen s = configScreen(m);
        if (s != null) mc.gui.setScreen(s);
    }

    @Override
    protected void render(float pt) {
        float top = header("Mods", all.size() + " loaded");
        float pad = pad();
        if (com.sunclient.net.Browse.available()) button("addmods", "+  Add mods", width - pad - 74, pad, 74, 16, true, () -> { com.sunclient.net.Browse.show(false); mc.gui.setScreen(new BrowseScreen(this)); });
        if (com.sunclient.net.Browse.available()) button("removemods", "Remove mods", width - pad - 154, pad, 74, 16, false, () -> { com.sunclient.net.Browse.show(true); mc.gui.setScreen(new BrowseScreen(this)); });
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
            float f = fade("m" + id(m), over || sel);
            if (f > 0.01f) RenderUtil.roundedRect(x + 4, ry, listW - 8, rowH - 2, 5, sel ? Theme.alpha(Theme.ACCENT, 0x2A) : RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));
            // letter badge
            RenderUtil.roundedRect(x + 9, ry + 4, 14, 14, 4, sel ? Theme.ACCENT : Theme.SURFACE_LO);
            String letter = name(m).isEmpty() ? "?" : name(m).substring(0, 1).toUpperCase();
            Text.centered(letter, x + 16, ry + 4 + (14 - Text.height(7.5f)) / 2f, 7.5f, Text.BOLD, sel ? 0xFFFFFFFF : Theme.INK);
            Text.draw(Text.trim(name(m), listW - 44, 8, Text.SEMIBOLD), x + 28, ry + 2, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(Text.trim(version(m), listW - 44, 6.5f, Text.REGULAR), x + 28, ry + 12, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            Impact.Level lvl = Impact.fabricMod(id(m), ModMenuScreen.quality());
            if (lvl != null) RenderUtil.circle(x + listW - 10, ry + 8, 2.4f, Impact.color(lvl));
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
        Text.draw(Text.trim(name(m), dw - 28, 14, Text.BOLD), dx + 14, cy, 14, Text.BOLD, Theme.INK_STRONG);
        cy += Text.height(14) + 2;
        Text.draw("Version " + version(m) + "   ·   " + id(m), dx + 14, cy, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        cy += 16;

        if (configurable(m)) {
            button("config", "Configure", dx + 14, cy, 70, 18, true, new Runnable() { public void run() { openConfig(m); } });
        } else {
            RenderUtil.roundedRect(dx + 14, cy, 98, 18, 9, Theme.SURFACE_LO);
            Text.centered("No settings screen", dx + 63, cy + (18 - Text.height(7)) / 2f, 7, Text.MEDIUM, Theme.INK_FAINT);
        }
        cy += 30;

        RenderUtil.rect(dx + 14, cy, dw - 28, 1, Theme.LINE);
        cy += 10;
        String desc = m.getMetadata().getDescription();
        if (desc == null || desc.trim().isEmpty()) desc = "No description.";
        for (String line : Text.wrap(desc.replace("\n", " "), dw - 28, 8, Text.REGULAR)) {
            if (cy > y + h - 36) break;
            Text.draw(line, dx + 14, cy, 8, Text.REGULAR, Theme.INK);
            cy += Text.height(8) + 2;
        }
        if (!m.getMetadata().getAuthors().isEmpty()) {
            StringBuilder a = new StringBuilder();
            for (net.fabricmc.loader.api.metadata.Person p : m.getMetadata().getAuthors()) a.append(a.length() == 0 ? "" : ", ").append(p.getName());
            Text.draw(Text.trim("By " + a, dw - 28, 7.5f, Text.MEDIUM), dx + 14, y + h - 22, 7.5f, Text.MEDIUM, Theme.INK_SOFT);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (!searchFocused) return;
        if (key == Keyboard.KEY_BACK) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); }
        else if (c >= 32 && c < 127 && query.length() < 32) query += c;
        scrollTarget = 0;
        List<ModContainer> f = filtered();
        if (!f.contains(selected)) selected = f.isEmpty() ? null : f.get(0);
    }
}
