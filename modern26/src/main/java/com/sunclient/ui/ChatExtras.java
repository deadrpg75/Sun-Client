package com.sunclient.ui;

import com.sunclient.mixin.ChatScreenAccess;
import com.sunclient.module.Modules;
import com.sunclient.module.mods.Extras;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;

/** Chat screen extras: Hypixel channel tabs above the input and the ☺ emoji picker. */
public final class ChatExtras {
    private ChatExtras() {}

    private static final String[] TABS = {"All", "Party", "Guild", "DMs"};
    private static boolean pickerOpen;

    private static EditBox input(Screen s) { return s instanceof ChatScreenAccess a ? a.sun$input() : null; }

    public static void draw(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        if (!(s instanceof ChatScreen)) return;
        RenderUtil.G = g;
        Minecraft mc = Minecraft.getInstance();
        int y = s.height - 28;
        if (Modules.CHAT_CHANNELS.applies()) {
            int x = 2;
            for (String t : TABS) {
                int w = mc.font.width(t) + 12;
                boolean sel = t.equals(Modules.CHAT_CHANNELS.channel), hov = mx >= x && mx < x + w && my >= y - 13 && my < y;
                RenderUtil.roundedRect(x, y - 13, w, 12, 3, sel ? 0xE0F2A23A : hov ? 0xA0303040 : 0x80000000);
                g.text(mc.font, t, x + 6, y - 11, sel ? 0xFF1A1A1A : 0xFFFFFFFF, false);
                x += w + 2;
            }
        }
        if (Modules.EMOJI_PICKER.on()) {
            int bx = s.width - 14, by = s.height - 14;
            boolean hov = mx >= bx && mx < bx + 12 && my >= by && my < by + 12;
            RenderUtil.roundedRect(bx, by, 12, 12, 3, hov || pickerOpen ? 0xE0F2A23A : 0x80000000);
            g.text(mc.font, "☺", bx + 3, by + 2, 0xFFFFFFFF, false);
            if (pickerOpen) {
                int cols = 9, cell = 14, rows = (Extras.EmojiPicker.EMOJI.length + cols - 1) / cols;
                int px = s.width - cols * cell - 6, py = by - rows * cell - 8;
                RenderUtil.roundedRect(px - 3, py - 3, cols * cell + 6, rows * cell + 6, 5, 0xE0101018);
                for (int i = 0; i < Extras.EmojiPicker.EMOJI.length; i++) {
                    int cx = px + (i % cols) * cell, cy = py + (i / cols) * cell;
                    if (mx >= cx && mx < cx + cell && my >= cy && my < cy + cell) RenderUtil.roundedRect(cx, cy, cell, cell, 3, 0x40FFFFFF);
                    g.text(mc.font, Extras.EmojiPicker.EMOJI[i], cx + 3, cy + 3, 0xFFFFFFFF, false);
                }
            }
        }
    }

    /** True when the click was ours. */
    public static boolean click(Screen s, double mx, double my) {
        if (!(s instanceof ChatScreen)) return false;
        Minecraft mc = Minecraft.getInstance();
        int y = s.height - 28;
        if (Modules.CHAT_CHANNELS.applies() && my >= y - 13 && my < y) {
            int x = 2;
            for (String t : TABS) {
                int w = mc.font.width(t) + 12;
                if (mx >= x && mx < x + w) { Modules.CHAT_CHANNELS.pick(t, input(s)); UiSound.click(); return true; }
                x += w + 2;
            }
        }
        if (Modules.EMOJI_PICKER.on()) {
            int bx = s.width - 14, by = s.height - 14;
            if (mx >= bx && mx < bx + 12 && my >= by && my < by + 12) { pickerOpen = !pickerOpen; UiSound.click(); return true; }
            if (pickerOpen) {
                int cols = 9, cell = 14, rows = (Extras.EmojiPicker.EMOJI.length + cols - 1) / cols;
                int px = s.width - cols * cell - 6, py = by - rows * cell - 8;
                if (mx >= px && mx < px + cols * cell && my >= py && my < py + rows * cell) {
                    int i = (int) ((my - py) / cell) * cols + (int) ((mx - px) / cell);
                    EditBox in = input(s);
                    if (i < Extras.EmojiPicker.EMOJI.length && in != null) in.insertText(Extras.EmojiPicker.EMOJI[i]);
                    return true;
                }
                pickerOpen = false;
            }
        }
        return false;
    }
}
