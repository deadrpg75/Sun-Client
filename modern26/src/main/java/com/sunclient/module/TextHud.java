package com.sunclient.module;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A HUD element that shows one line of text: in a box, plain, or in [brackets]. */
public abstract class TextHud extends HudModule {
    public final Setting.Choice style;
    public final Setting.Color color, background;
    public final Setting.Bool shadow;
    private String cached = "";
    private long cachedAt;
    private boolean cachedPreview;

    protected TextHud(String id, String name, String description, boolean defaultOn, double x, double y, double ax, double ay) {
        super(id, name, description, defaultOn, x, y, ax, ay);
        style = add(new Setting.Choice("Style", "Box", "Box", "Plain", "Brackets"));
        color = add(new Setting.Color("Text colour", 0xFFFFFFFF));
        background = add(new Setting.Color("Background", 0x70000000));
        background.when(() -> style.is("Box"));
        shadow = add(new Setting.Bool("Text shadow", true));
        shadow.when(() -> !style.is("Box"));
    }

    /** The text; refreshed at most 20 times a second. */
    protected abstract String value(boolean preview);

    /** The text colour right now (Height Limit turns red near the limit). */
    protected int textColor() { return color.argb(); }

    /** How often the text changes, ms. */
    protected long refreshMs() { return 50; }

    protected final String current(boolean preview) {
        long now = System.currentTimeMillis();
        if (now - cachedAt >= refreshMs() || preview != cachedPreview) {
            String v = value(preview);
            cached = v == null ? "" : v;
            cachedAt = now;
            cachedPreview = preview;
        }
        return style.is("Brackets") ? "[" + cached + "]" : cached;
    }

    @Override public boolean empty() { return current(false).isEmpty(); }

    @Override public int width() {
        int tw = textWidth(current(false).isEmpty() ? current(true) : current(false));
        return style.is("Box") ? Math.max(52, tw + 12) : tw + 1;
    }

    @Override public int height() { return style.is("Box") ? 17 : 10; }

    @Override public void render(GuiGraphicsExtractor g, boolean preview) {
        String s = current(preview);
        if (s.isEmpty()) s = current(true);
        int w = width();
        if (style.is("Box")) {
            box(g, w, height(), background.argb());
            drawText(g, s, (w - textWidth(s)) / 2, 5, textColor(), false);
        } else {
            drawText(g, s, 0, 1, textColor(), shadow.on());
        }
    }
}
