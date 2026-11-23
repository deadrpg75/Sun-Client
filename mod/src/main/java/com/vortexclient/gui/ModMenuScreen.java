package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.*;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Right Shift menu: tabs, search, a grid of mod cards (click to toggle, "Options" to configure),
 * and a button to open the HUD layout editor.
 */
public class ModMenuScreen extends GuiScreen {
    private static final String[] TABS = {"All", "HUD", "Mods", "Performance"};
    private static final int CARD_W = 104, CARD_H = 64, GAP = 8, ROW_H = 22;

    private final GuiScreen parent;
    private final long opened = System.currentTimeMillis();
    private GuiTextField search;
    private int tab = 0;
    private float scroll, scrollTarget;
    private Module editing;                 // settings view when non-null
    private NumberSetting draggingSlider;
    private float sliderX, sliderW;

    // panel geometry (recomputed every frame)
    private int px, py, pw, ph;

    public ModMenuScreen(GuiScreen parent) { this.parent = parent; }

    public static void open() {
        net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(new ModMenuScreen(null));
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        layout();
        String old = search == null ? "" : search.getText();
        search = new GuiTextField(0, fontRendererObj, px + pw - 128, py + 12, 116, 12);
        search.setEnableBackgroundDrawing(false);
        search.setMaxStringLength(32);
        search.setText(old);
    }

    private void layout() {
        pw = Math.min(480, width - 30);
        ph = Math.min(300, height - 30);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        layout();
        float open = Math.min(1f, (System.currentTimeMillis() - opened) / 160f);
        float ease = 1f - (1f - open) * (1f - open);

        if (mc.theWorld == null) RenderUtil.gradient(0, 0, width, height, 0xFF34495A, 0xFF1C2833);
        else RenderUtil.rect(0, 0, width, height, RenderUtil.withAlpha(0xA0000000, ease));

        GlStateManager.pushMatrix();
        float s = 0.94f + 0.06f * ease;
        GlStateManager.translate(width / 2f, height / 2f, 0);
        GlStateManager.scale(s, s, 1f);
        GlStateManager.translate(-width / 2f, -height / 2f, 0);

        RenderUtil.roundedRect(px - 1, py - 1, pw + 2, ph + 2, 9, 0x40FFFFFF);
        RenderUtil.roundedRect(px, py, pw, ph, 8, RenderUtil.PANEL);
        drawHeader(mouseX, mouseY);
        if (editing == null) drawGrid(mouseX, mouseY);
        else drawSettings(mouseX, mouseY);
        drawFooter(mouseX, mouseY);

        GlStateManager.popMatrix();
    }

    private void drawHeader(int mx, int my) {
        RenderUtil.textScaled("VORTEX", px + 14, py + 11, 1.5f, 0xFFFFFFFF, false);
        RenderUtil.roundedRect(px + 14 + RenderUtil.width("VORTEX") * 1.5f + 6, py + 13, 3, 9, 1.5f, RenderUtil.ACCENT);

        if (editing == null) {
            int tx = px + 110;
            for (int i = 0; i < TABS.length; i++) {
                int w = RenderUtil.width(TABS[i]) + 14;
                boolean active = i == tab;
                boolean hover = RenderUtil.inside(mx, my, tx, py + 9, w, 16);
                int bg = active ? RenderUtil.ACCENT : (hover ? 0x30FFFFFF : 0x00000000);
                RenderUtil.roundedRect(tx, py + 9, w, 16, 8, bg);
                RenderUtil.textCentered(TABS[i], tx + w / 2f, py + 13, active ? 0xFFFFFFFF : RenderUtil.MUTED);
                tx += w + 4;
            }
            // search box
            search.xPosition = px + pw - 124;
            search.yPosition = py + 13;
            RenderUtil.roundedRect(px + pw - 132, py + 8, 120, 18, 9, 0xFF243444);
            if (search.getText().isEmpty() && !search.isFocused()) RenderUtil.text("Search mods...", px + pw - 124, py + 13, RenderUtil.MUTED);
            search.drawTextBox();
        }
        RenderUtil.rect(px + 12, py + 32, pw - 24, 1, 0x20FFFFFF);
    }

    private List<Module> visibleModules() {
        List<Module> out = new ArrayList<Module>();
        String q = search == null ? "" : search.getText().trim().toLowerCase();
        for (Module m : VortexClient.modules.all()) {
            if (tab == 1 && m.getCategory() != Category.HUD) continue;
            if (tab == 2 && m.getCategory() != Category.MODS) continue;
            if (tab == 3 && m.getCategory() != Category.PERFORMANCE) continue;
            if (!q.isEmpty() && !m.getName().toLowerCase().contains(q) && !m.getDescription().toLowerCase().contains(q)) continue;
            out.add(m);
        }
        return out;
    }

    private int contentTop() { return py + 40; }

    private int contentHeight() { return ph - 40 - 34; }

    private int columns() { return Math.max(1, (pw - 24 + GAP) / (CARD_W + GAP)); }

    private int gridLeft() {
        int cols = columns();
        return px + (pw - (cols * CARD_W + (cols - 1) * GAP)) / 2;
    }

    private void drawGrid(int mx, int my) {
        List<Module> mods = visibleModules();
        int cols = columns(), left = gridLeft(), top = contentTop();
        int rows = (mods.size() + cols - 1) / cols;
        float maxScroll = Math.max(0, rows * (CARD_H + GAP) - GAP - contentHeight());
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        scroll = RenderUtil.approach(scroll, scrollTarget, 0.35f);

        RenderUtil.scissor(px, top, pw, contentHeight());
        for (int i = 0; i < mods.size(); i++) {
            Module m = mods.get(i);
            int cx = left + (i % cols) * (CARD_W + GAP);
            float cy = top + (i / cols) * (CARD_H + GAP) - scroll;
            boolean hover = RenderUtil.inside(mx, my, cx, cy, CARD_W, CARD_H) && my >= top && my < top + contentHeight();
            drawCard(m, cx, cy, hover, mx, my);
        }
        RenderUtil.endScissor();

        if (mods.isEmpty()) RenderUtil.textCentered("No mods match \"" + search.getText() + "\"", px + pw / 2f, top + 40, RenderUtil.MUTED);
    }

    private void drawCard(Module m, float x, float y, boolean hover, int mx, int my) {
        RenderUtil.roundedRect(x, y, CARD_W, CARD_H, 6, hover ? RenderUtil.CARD_HOVER : RenderUtil.CARD);
        // category dot + name
        int dot = m.getCategory() == Category.HUD ? RenderUtil.ACCENT : (m.getCategory() == Category.MODS ? RenderUtil.ACCENT_2 : 0xFFFFD60A);
        RenderUtil.circle(x + 9, y + 11, 2.5f, dot);
        RenderUtil.text(fontRendererObj.trimStringToWidth(m.getName(), CARD_W - 20), x + 15, y + 7, RenderUtil.TEXT);
        // description (two small lines)
        List<String> desc = fontRendererObj.listFormattedStringToWidth(m.getDescription(), (int) ((CARD_W - 14) / 0.75f));
        for (int i = 0; i < Math.min(2, desc.size()); i++) {
            RenderUtil.textScaled(desc.get(i), x + 7, y + 20 + i * 8, 0.75f, RenderUtil.MUTED, false);
        }
        // options link
        if (!m.getSettings().isEmpty()) {
            boolean oh = RenderUtil.inside(mx, my, x + CARD_W - 20, y + 3, 17, 14);
            RenderUtil.roundedRect(x + CARD_W - 19, y + 4, 15, 12, 3, oh ? 0x40FFFFFF : 0x18FFFFFF);
            RenderUtil.textCentered("...", x + CARD_W - 11.5f, y + 4, RenderUtil.TEXT);
        }
        // status bar
        boolean on = m.isEnabled();
        RenderUtil.roundedRect(x + 6, y + CARD_H - 19, CARD_W - 12, 13, 4, on ? 0x307FB069 : 0x30FF453A);
        RenderUtil.textCentered(on ? "ENABLED" : "DISABLED", x + CARD_W / 2f, y + CARD_H - 16, on ? RenderUtil.GREEN : RenderUtil.RED);
    }

    private void drawSettings(int mx, int my) {
        Module m = editing;
        int top = contentTop();
        // back + title + enable toggle
        boolean backHover = RenderUtil.inside(mx, my, px + 110, py + 8, 44, 18);
        RenderUtil.roundedRect(px + 110, py + 8, 44, 18, 9, backHover ? 0x40FFFFFF : 0x20FFFFFF);
        RenderUtil.textCentered("< Back", px + 132, py + 13, RenderUtil.TEXT);
        RenderUtil.text(m.getName(), px + 164, py + 10, RenderUtil.TEXT);
        RenderUtil.textScaled(m.getDescription(), px + 164, py + 20, 0.75f, RenderUtil.MUTED, false);
        drawSwitch(px + pw - 40, py + 12, m.isEnabled());

        List<Setting<?>> settings = m.getSettings();
        float maxScroll = Math.max(0, settings.size() * ROW_H - contentHeight());
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        scroll = RenderUtil.approach(scroll, scrollTarget, 0.35f);

        RenderUtil.scissor(px, top, pw, contentHeight());
        for (int i = 0; i < settings.size(); i++) {
            Setting<?> s = settings.get(i);
            float y = top + i * ROW_H - scroll;
            boolean hover = RenderUtil.inside(mx, my, px + 12, y, pw - 24, ROW_H - 2);
            RenderUtil.roundedRect(px + 12, y, pw - 24, ROW_H - 2, 5, hover ? RenderUtil.CARD_HOVER : RenderUtil.CARD);
            RenderUtil.text(s.getName(), px + 22, y + 6, RenderUtil.TEXT);
            drawControl(s, px + pw - 22, y, mx, my);
        }
        RenderUtil.endScissor();
    }

    /** Draws the control right-aligned at {@code right}. */
    private void drawControl(Setting<?> s, float right, float y, int mx, int my) {
        if (s instanceof BoolSetting) {
            drawSwitch(right - 22, y + 5, ((BoolSetting) s).on());
        } else if (s instanceof NumberSetting) {
            NumberSetting n = (NumberSetting) s;
            float w = 110, x = right - w - 50;
            RenderUtil.roundedRect(x, y + 8, w, 4, 2, 0xFF3A4E60);
            RenderUtil.roundedRect(x, y + 8, (float) (w * n.fraction()), 4, 2, RenderUtil.ACCENT);
            RenderUtil.circle(x + (float) (w * n.fraction()), y + 10, 4, 0xFFFFFFFF);
            String v = n.display();
            RenderUtil.text(v, right - RenderUtil.width(v), y + 6, RenderUtil.MUTED);
        } else if (s instanceof ColorSetting) {
            int c = ((ColorSetting) s).argb();
            RenderUtil.roundedRect(right - 30, y + 4, 30, 12, 3, 0x40FFFFFF);
            RenderUtil.roundedRect(right - 29, y + 5, 28, 10, 3, c | 0xFF000000);
        } else if (s instanceof ModeSetting) {
            String v = ((ModeSetting) s).get();
            int w = RenderUtil.width(v) + 16;
            RenderUtil.roundedRect(right - w, y + 3, w, 14, 7, 0x30C8714B);
            RenderUtil.textCentered(v, right - w / 2f, y + 6, RenderUtil.TEXT);
        } else if (s instanceof ActionSetting) {
            String v = ((ActionSetting) s).getButtonLabel();
            int w = RenderUtil.width(v) + 20;
            boolean h = RenderUtil.inside(mx, my, right - w, y + 3, w, 14);
            RenderUtil.roundedRect(right - w, y + 3, w, 14, 7, h ? 0xFF9A8DFF : RenderUtil.ACCENT);
            RenderUtil.textCentered(v, right - w / 2f, y + 6, 0xFFFFFFFF);
        }
    }

    private void drawSwitch(float x, float y, boolean on) {
        RenderUtil.roundedRect(x, y, 22, 10, 5, on ? RenderUtil.ACCENT : 0xFF3A374A);
        RenderUtil.circle(on ? x + 17 : x + 5, y + 5, 3.5f, 0xFFFFFFFF);
    }

    private void drawFooter(int mx, int my) {
        int fy = py + ph - 28;
        RenderUtil.rect(px + 12, fy - 4, pw - 24, 1, 0x20FFFFFF);
        boolean h = RenderUtil.inside(mx, my, px + 12, fy + 2, 110, 18);
        RenderUtil.roundedRect(px + 12, fy + 2, 110, 18, 9, h ? 0xFF9A8DFF : RenderUtil.ACCENT);
        RenderUtil.textCentered("Edit HUD Layout", px + 67, fy + 7, 0xFFFFFFFF);
        String hint = "Right Shift to close";
        RenderUtil.text(hint, px + pw - 12 - RenderUtil.width(hint), fy + 7, RenderUtil.MUTED);
    }

    // ------------------------------------------------------------------ input

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        layout();
        int fy = py + ph - 28;
        if (RenderUtil.inside(mx, my, px + 12, fy + 2, 110, 18)) {
            mc.displayGuiScreen(new HudEditorScreen(this));
            return;
        }
        if (editing == null) clickGrid(mx, my, button);
        else clickSettings(mx, my, button);
    }

    private void clickGrid(int mx, int my, int button) {
        search.mouseClicked(mx, my, button);
        int tx = px + 110;
        for (int i = 0; i < TABS.length; i++) {
            int w = RenderUtil.width(TABS[i]) + 14;
            if (RenderUtil.inside(mx, my, tx, py + 9, w, 16)) { tab = i; scrollTarget = 0; return; }
            tx += w + 4;
        }
        int top = contentTop();
        if (my < top || my >= top + contentHeight()) return;
        List<Module> mods = visibleModules();
        int cols = columns(), left = gridLeft();
        for (int i = 0; i < mods.size(); i++) {
            Module m = mods.get(i);
            int cx = left + (i % cols) * (CARD_W + GAP);
            float cy = top + (i / cols) * (CARD_H + GAP) - scroll;
            if (!RenderUtil.inside(mx, my, cx, cy, CARD_W, CARD_H)) continue;
            boolean options = RenderUtil.inside(mx, my, cx + CARD_W - 20, cy + 3, 17, 14);
            if ((options || button == 1) && !m.getSettings().isEmpty()) {
                editing = m;
                scroll = scrollTarget = 0;
            } else if (button == 0) {
                m.toggle();
            }
            return;
        }
    }

    private void clickSettings(int mx, int my, int button) {
        if (RenderUtil.inside(mx, my, px + 110, py + 8, 44, 18)) { editing = null; scroll = scrollTarget = 0; return; }
        if (RenderUtil.inside(mx, my, px + pw - 40, py + 10, 22, 14)) { editing.toggle(); return; }
        int top = contentTop();
        if (my < top || my >= top + contentHeight()) return;
        List<Setting<?>> settings = editing.getSettings();
        int idx = (int) ((my - top + scroll) / ROW_H);
        if (idx < 0 || idx >= settings.size()) return;
        Setting<?> s = settings.get(idx);
        float right = px + pw - 22;
        int dir = button == 1 ? -1 : 1;
        if (s instanceof BoolSetting) ((BoolSetting) s).toggle();
        else if (s instanceof ColorSetting) ((ColorSetting) s).cycle(dir);
        else if (s instanceof ModeSetting) ((ModeSetting) s).cycle(dir);
        else if (s instanceof ActionSetting) ((ActionSetting) s).run();
        else if (s instanceof NumberSetting) {
            sliderW = 110;
            sliderX = right - sliderW - 50;
            if (mx >= sliderX - 6 && mx <= sliderX + sliderW + 6) {
                draggingSlider = (NumberSetting) s;
                draggingSlider.setFraction((mx - sliderX) / sliderW);
            }
        }
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long time) {
        if (draggingSlider != null) draggingSlider.setFraction(Math.max(0, Math.min(1, (mx - sliderX) / sliderW)));
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        draggingSlider = null;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) scrollTarget -= wheel > 0 ? 30 : -30;
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (editing == null && search.isFocused()) {
            if (key == Keyboard.KEY_ESCAPE) { search.setFocused(false); return; }
            search.textboxKeyTyped(c, key);
            scrollTarget = 0;
            return;
        }
        if (key == Keyboard.KEY_ESCAPE && editing != null) { editing = null; return; }
        if (key == Keyboard.KEY_ESCAPE || key == VortexClient.OPEN_MENU.getKeyCode()) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void updateScreen() {
        if (search != null) search.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        VortexClient.config.save(VortexClient.modules);
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
