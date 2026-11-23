package com.vortexclient.module;

import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ColorSetting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

import java.util.ArrayList;
import java.util.List;

/** Lunar-style text box: centred lines on a translucent background. */
public abstract class TextHud extends HudModule {
    private static final int PAD = 4;

    public final BoolSetting background = add(new BoolSetting("Background", true));
    public final BoolSetting brackets = add(new BoolSetting("Brackets", false));
    public final BoolSetting shadow = add(new BoolSetting("Text shadow", true));
    public final ColorSetting textColor = add(new ColorSetting("Text color", 0xFFFFFFFF));

    protected TextHud(String name, String description, boolean enabledByDefault, float x, float y) {
        super(name, description, enabledByDefault, x, y);
    }

    protected TextHud(String name, String description, Category category, boolean enabledByDefault, float x, float y) {
        super(name, description, category, enabledByDefault, x, y);
    }

    /** Lines to show. Return an empty list to hide the element (unless editing). */
    protected abstract List<String> lines(boolean editing);

    private List<String> formatted(boolean editing) {
        List<String> raw = lines(editing);
        if (!brackets.on()) return raw;
        List<String> out = new ArrayList<String>(raw.size());
        for (String s : raw) out.add("[" + s + "]");
        return out;
    }

    private FontRenderer font() { return mc.fontRendererObj; }

    @Override
    public int getWidth(boolean editing) {
        List<String> lines = formatted(editing);
        if (lines.isEmpty()) return 0;
        int w = 0;
        for (String s : lines) w = Math.max(w, font().getStringWidth(s));
        return background.on() ? Math.max(w + PAD * 2, 56) : w;
    }

    @Override
    public int getHeight(boolean editing) {
        int n = formatted(editing).size();
        if (n == 0) return 0;
        int text = n * (font().FONT_HEIGHT + 1) - 1;
        return background.on() ? text + PAD * 2 : text;
    }

    @Override
    public void render(boolean editing) {
        List<String> lines = formatted(editing);
        if (lines.isEmpty()) return;
        int w = getWidth(editing), h = getHeight(editing);
        if (background.on()) Gui.drawRect(0, 0, w, h, 0x6F000000);
        int y = background.on() ? PAD : 0;
        for (String s : lines) {
            float x = (w - font().getStringWidth(s)) / 2f;
            font().drawString(s, x, y, textColor.argb(), shadow.on());
            y += font().FONT_HEIGHT + 1;
        }
    }
}
