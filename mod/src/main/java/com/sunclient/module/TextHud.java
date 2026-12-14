package com.sunclient.module;

import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.Setting;
import com.sunclient.module.setting.TemplateSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

import java.util.ArrayList;
import java.util.List;

/**
 * Text box: lines on a translucent background. Every text HUD shares these looks: background colour and
 * opacity, rounded corners, border, padding, alignment, line spacing, and a separate colour for the "Label:"
 * part of a line (the text before the first ": "), so values can stand out.
 */
public abstract class TextHud extends HudModule {
    public final BoolSetting background = add(new BoolSetting("Background", true));
    public final ColorSetting backgroundColor = add(new ColorSetting("Background color", 0xFF000000));
    public final NumberSetting backgroundOpacity = add(new NumberSetting("Background opacity", 44, 0, 100, 1, "%"));
    public final NumberSetting radius = add(new NumberSetting("Rounded corners", 0, 0, 8, 1, "px"));
    public final BoolSetting border = add(new BoolSetting("Border", false));
    public final ColorSetting borderColor = add(new ColorSetting("Border color", 0x80FFFFFF));
    public final NumberSetting padding = add(new NumberSetting("Padding", 4, 0, 10, 1, "px"));
    public final ModeSetting align = add(new ModeSetting("Text align", "Center", "Left", "Right"));
    public final NumberSetting spacing = add(new NumberSetting("Line spacing", 1, 0, 6, 1, "px"));
    public final BoolSetting brackets = add(new BoolSetting("Brackets", false));
    public final BoolSetting shadow = add(new BoolSetting("Text shadow", true));
    public final ColorSetting textColor = add(new ColorSetting("Text color", 0xFFFFFFFF));
    public final BoolSetting labelColorOn = add(new BoolSetting("Separate label color", false));
    public final ColorSetting labelColor = add(new ColorSetting("Label color", 0xFFFFC46B));

    private TemplateSetting template;

    /** The HUD's wording box, shown first in its options. The default text is the HUD's own wording. */
    protected TemplateSetting template(String defaultText) {
        template = add(new TemplateSetting("Text", defaultText));
        return template;
    }

    /**
     * The line to draw: the HUD's own wording while the text box is untouched, else the box with [token] replaced by
     * the value.
     */
    protected String shaped(String fallback, String token, String value) {
        if (template == null || template.isDefault()) return fallback;
        return template.get().replace("[" + token + "]", value);
    }

    protected TextHud(String name, String description, boolean enabledByDefault, float x, float y) {
        super(name, description, enabledByDefault, x, y);
    }

    protected TextHud(String name, String description, Category category, boolean enabledByDefault, float x, float y) {
        super(name, description, category, enabledByDefault, x, y);
    }

    /** Called once the subclass's own settings exist: the shared style rows go below them. */
    public void styleLast() {
        moveLast(background, backgroundColor, backgroundOpacity, radius, border, borderColor, padding, align, spacing,
                brackets, shadow, textColor, labelColorOn, labelColor);
        styleRows = java.util.Arrays.<Setting<?>>asList(background, backgroundColor, backgroundOpacity, radius, border,
                borderColor, padding, align, spacing, brackets, shadow, textColor, labelColorOn, labelColor);
    }

    private List<Setting<?>> styleRows = java.util.Collections.emptyList();

    /** True for the shared style rows (they go under their own "Style" heading in the options). */
    public boolean isStyle(Setting<?> s) { return styleRows.contains(s); }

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

    private int pad() { return background.on() || border.on() ? padding.getInt() : 0; }

    private int lineStep() { return font().FONT_HEIGHT + spacing.getInt(); }

    @Override
    public int getWidth(boolean editing) {
        List<String> lines = formatted(editing);
        if (lines.isEmpty()) return 0;
        int w = 0;
        for (String s : lines) w = Math.max(w, font().getStringWidth(s));
        return background.on() ? Math.max(w + pad() * 2, 56) : w + pad() * 2;
    }

    @Override
    public int getHeight(boolean editing) {
        int n = formatted(editing).size();
        if (n == 0) return 0;
        return n * lineStep() - spacing.getInt() + pad() * 2;
    }

    @Override
    public void render(boolean editing) {
        List<String> lines = formatted(editing);
        if (lines.isEmpty()) return;
        int w = getWidth(editing), h = getHeight(editing), pad = pad();
        float r = radius.getFloat();
        if (background.on()) {
            int bg = ((int) Math.round(backgroundOpacity.get() * 2.55) << 24) | (backgroundColor.argb() & 0xFFFFFF);
            if (r <= 0) Gui.drawRect(0, 0, w, h, bg);
            else com.sunclient.gui.RenderUtil.roundedRect(0, 0, w, h, r, bg);
        }
        if (border.on()) com.sunclient.gui.RenderUtil.roundedOutline(0, 0, w, h, r, 1, borderColor.argb());
        if (background.on() && r > 0 || border.on()) com.sunclient.util.HudState.clean();
        int y = pad;
        for (String s : lines) {
            int sw = font().getStringWidth(s);
            float x = align.is("Left") ? pad : align.is("Right") ? w - pad - sw : (w - sw) / 2f;
            int cut = labelColorOn.on() ? s.indexOf(": ") : -1;
            if (cut > 0) {
                String label = s.substring(0, cut + 1);
                font().drawString(label, x, y, labelColor.argb(), shadow.on());
                font().drawString(s.substring(cut + 1), x + font().getStringWidth(label), y, textColor.argb(), shadow.on());
            } else {
                font().drawString(s, x, y, textColor.argb(), shadow.on());
            }
            y += lineStep();
        }
    }
}
