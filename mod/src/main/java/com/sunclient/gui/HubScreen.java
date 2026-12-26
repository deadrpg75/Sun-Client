package com.sunclient.gui;

import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;

/** Two big cards to pick from, used for SETTINGS (Minecraft / Sun) and MODS (Forge / Sun). */
public class HubScreen extends SunScreen {
    public interface Icon { void draw(float cx, float cy, int color); }

    public static final class Option {
        final String title, description;
        final Icon icon;
        final Runnable action;
        public Option(String title, String description, Icon icon, Runnable action) {
            this.title = title;
            this.description = description;
            this.icon = icon;
            this.action = action;
        }
    }

    private final String title, subtitle;
    private Option[] options;

    public HubScreen(GuiScreen parent, String title, String subtitle, Option... options) {
        super(parent);
        this.title = title;
        this.subtitle = subtitle;
        this.options = options;
    }

    /** SETTINGS: Minecraft's own options (themed) or Sun Settings. */
    public static HubScreen settings(final GuiScreen parent) {
        final HubScreen[] self = new HubScreen[1];
        self[0] = new HubScreen(parent, "Settings", "What would you like to change?",
                new Option("Minecraft Settings", "Video, sound, controls, language, resource packs and everything else from the game.",
                        new Icon() { public void draw(float cx, float cy, int c) { Icons.sliders(cx, cy, c); } },
                        new Runnable() { public void run() { self[0].mc.displayGuiScreen(new GuiOptions(self[0], self[0].mc.gameSettings)); } }),
                new Option("Solar Settings", "Sunrise or Sunset, click sounds, your skin, the title photo and Retina.",
                        new Icon() { public void draw(float cx, float cy, int c) { Icons.sun(cx, cy, 4, c); } },
                        new Runnable() { public void run() { self[0].mc.displayGuiScreen(new SunSettingsScreen(self[0])); } }));
        return self[0];
    }

    /** MODS: every installed Forge mod, or the built-in Sun mods and HUD editor. */
    public static HubScreen mods(final GuiScreen parent) {
        final HubScreen[] self = new HubScreen[1];
        self[0] = new HubScreen(parent, "Mods", "Which mods do you want to configure?",
                new Option(com.sunclient.platform.Platform.get().name() + " Mods", "Every mod in this instance, with its details and config screen.",
                        new Icon() { public void draw(float cx, float cy, int c) { Icons.blocks(cx, cy, c); } },
                        new Runnable() { public void run() { self[0].mc.displayGuiScreen(new ModsScreen(self[0])); } }),
                new Option("Solar Mods", "HUD, presets, Afterglow, Halo, Sundial, Solar Flare and Solar HUD.",
                        new Icon() { public void draw(float cx, float cy, int c) { Icons.sun(cx, cy, 4, c); } },
                        new Runnable() { public void run() { self[0].mc.displayGuiScreen(new ModMenuScreen(self[0])); } }),
                new Option("Minigames", "Flappy Blocks (win the Elytra Wings) and Solar Sprint. Key: " + com.sunclient.util.Chords.name(com.sunclient.SunClient.MINIGAMES) + ".",
                        new Icon() { public void draw(float cx, float cy, int c) { Icons.blocks(cx, cy, c); } },
                        new Runnable() { public void run() { self[0].mc.displayGuiScreen(new com.sunclient.minigame.MinigamesScreen(self[0])); } }));
        return self[0];
    }

    @Override
    protected void render(float pt) {
        float top = header(title, subtitle);
        float pad = pad();
        float gap = 12;
        float cardW = Math.min(220, (width - pad * 2 - gap) / 2f);
        float cardH = Math.min(150, height - top - pad - 20);
        float total = cardW * options.length + gap * (options.length - 1);
        float x0 = (width - total) / 2f;
        float y = top + Math.max(0, (height - top - pad - cardH) / 2f - 8);

        for (int i = 0; i < options.length; i++) {
            final Option o = options[i];
            float x = x0 + i * (cardW + gap);
            boolean over = hit(x, y, cardW, cardH, o.action);
            float f = fade("card" + i, over);
            float lift = f * 2;
            Theme.card(x, y - lift, cardW, cardH, 8, RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, f));
            if (f > 0.01f) RenderUtil.roundedRect(x + 14, y - lift + cardH - 3, (cardW - 28) * f, 1.5f, 0.75f, Theme.ACCENT);

            // icon badge
            float bx = x + 16, by = y - lift + 16;
            RenderUtil.roundedRect(bx, by, 30, 30, 9, RenderUtil.lerpColor(Theme.SURFACE_LO, Theme.alpha(Theme.ACCENT, 0x30), f));
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.translate(bx + 15, by + 15, 0);
            net.minecraft.client.renderer.GlStateManager.scale(1.7f, 1.7f, 1f);
            o.icon.draw(0, 0, RenderUtil.lerpColor(Theme.INK, Theme.ACCENT, f));
            net.minecraft.client.renderer.GlStateManager.popMatrix();

            float ty = by + 42;
            Text.draw(o.title, x + 16, ty, 12, Text.BOLD, Theme.INK_STRONG);
            ty += Text.height(12) + 4;
            for (String line : Text.wrap(o.description, cardW - 32, 7.5f, Text.REGULAR)) {
                if (ty > y - lift + cardH - 22) break;
                Text.draw(line, x + 16, ty, 7.5f, Text.REGULAR, Theme.INK_SOFT);
                ty += Text.height(7.5f) + 1;
            }
            Text.draw("Open", x + 16, y - lift + cardH - 17, 7.5f, Text.SEMIBOLD, RenderUtil.lerpColor(Theme.INK_SOFT, Theme.ACCENT, f));
            Icons.chevronRight(x + 22 + Text.width("Open", 7.5f, Text.SEMIBOLD) + f * 2, y - lift + cardH - 17 + Text.height(7.5f) / 2f,
                    RenderUtil.lerpColor(Theme.INK_SOFT, Theme.ACCENT, f));
        }
    }
}
