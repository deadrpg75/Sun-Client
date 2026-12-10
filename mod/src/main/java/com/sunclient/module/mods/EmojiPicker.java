package com.sunclient.module.mods;

import com.sunclient.event.EventBus;
import com.sunclient.event.GuiScreenEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

/**
 * A ☺ button in chat that opens a grid of symbols Minecraft's font can draw; click one to type it. Shortcodes like
 * :heart: turn into ❤ as you type. Recently used ones come first.
 */
public class EmojiPicker extends Module {
    public static EmojiPicker INSTANCE;
    static final String[][] EMOJI = {
            {"heart", "❤"}, {"star", "★"}, {"star2", "☆"}, {"smile", "☺"}, {"sad", "☹"}, {"smile2", "☻"}, {"hearts", "♥"},
            {"diamond", "♦"}, {"clubs", "♣"}, {"spades", "♠"}, {"note", "♪"}, {"notes", "♫"}, {"sun", "☀"}, {"cloud", "☁"},
            {"umbrella", "☂"}, {"snowman", "☃"}, {"comet", "☄"}, {"zap", "⚡"}, {"check", "✔"}, {"x", "✖"}, {"cross", "✘"},
            {"peace", "✌"}, {"hand", "✋"}, {"write", "✍"}, {"pencil", "✎"}, {"scissors", "✂"}, {"phone", "☎"}, {"watch", "⌚"},
            {"hourglass", "⌛"}, {"swords", "⚔"}, {"pick", "⚒"}, {"anchor", "⚓"}, {"skull", "☠"}, {"radioactive", "☢"},
            {"biohazard", "☣"}, {"yinyang", "☯"}, {"flower", "✿"}, {"flower2", "❀"}, {"snow", "❄"}, {"sparkle", "✦"},
            {"sparkle2", "✧"}, {"circlestar", "✪"}, {"arrow", "➤"}, {"arrow2", "➜"}, {"up", "↑"}, {"down", "↓"}, {"left", "←"},
            {"right", "→"}, {"infinity", "∞"}, {"crown", "♛"}, {"king", "♚"}, {"coffee", "☕"}, {"shamrock", "☘"}, {"warning", "⚠"},
            {"recycle", "♻"}, {"flag", "⚑"}, {"mail", "✉"}, {"ballot", "☑"}, {"plus", "✚"}, {"degree", "°"}, {"shrug", "¯\\_(ツ)_/¯"},
            {"tableflip", "(╯°□°)╯︵ ┻━┻"}, {"lenny", "( ͡° ͜ʖ ͡°)"}, {"gg", "ɢɢ"}};

    public final NumberSetting columns = add(new NumberSetting("Columns", 9, 5, 14, 1, ""));
    public final ModeSetting side = add(new ModeSetting("Button side", "Right", "Left"));
    public final BoolSetting shortcodes = add(new BoolSetting("Shortcodes (:heart:)", true));
    public final BoolSetting recent = add(new BoolSetting("Recent first", true));

    private final List<String> recents = new ArrayList<String>();
    private boolean open;
    private int bx, by, gx, gy, cell = 14;

    public EmojiPicker() {
        super("Chat Emoji Picker", "A symbol picker in chat, plus :shortcodes: that turn into symbols", Category.MODS, false);
        withId("emoji_picker");
        INSTANCE = this;
        EventBus.register(this);
    }

    private List<String> order() {
        List<String> l = new ArrayList<String>();
        if (recent.get()) l.addAll(recents);
        for (String[] e : EMOJI) if (!l.contains(e[1])) l.add(e[1]);
        return l;
    }

    private GuiTextField field(GuiChat chat) { return ((com.sunclient.mixin.mods.AccessorGuiChat) chat).sun$field(); }

    @SubscribeEvent
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Post e) {
        if (!isEnabled() || !(e.gui instanceof GuiChat)) { open = false; return; }
        GuiChat chat = (GuiChat) e.gui;
        GuiTextField f = field(chat);
        if (shortcodes.get() && f != null) shortcode(f);
        FontRenderer fr = mc.fontRendererObj;
        bx = side.is("Right") ? chat.width - 14 : 2;
        by = chat.height - 14;
        boolean over = e.mouseX >= bx && e.mouseX < bx + 12 && e.mouseY >= by && e.mouseY < by + 12;
        Gui.drawRect(bx, by, bx + 12, by + 12, over || open ? 0xC0FFC44D : 0x80000000);
        fr.drawStringWithShadow("☺", bx + 2, by + 2, 0xFFFFFF);
        if (!open) return;
        List<String> l = order();
        int cols = columns.getInt(), rows = (l.size() + cols - 1) / cols;
        int w = cols * cell + 4, h = rows * cell + 4;
        gx = side.is("Right") ? chat.width - w - 2 : 2;
        gy = by - h - 2;
        Gui.drawRect(gx, gy, gx + w, gy + h, 0xD0101010);
        for (int i = 0; i < l.size(); i++) {
            int cx = gx + 2 + (i % cols) * cell, cy = gy + 2 + (i / cols) * cell;
            boolean o = e.mouseX >= cx && e.mouseX < cx + cell && e.mouseY >= cy && e.mouseY < cy + cell;
            if (o) Gui.drawRect(cx, cy, cx + cell, cy + cell, 0x60FFFFFF);
            String s = l.get(i);
            String shown = fr.getStringWidth(s) > cell ? fr.trimStringToWidth(s, cell - 2) : s;
            fr.drawStringWithShadow(shown, cx + (cell - fr.getStringWidth(shown)) / 2f, cy + 3, 0xFFFFFF);
            if (o) {
                String name = ":" + nameOf(s) + ":";
                fr.drawStringWithShadow(name, gx, gy - 10, 0xFFE0E0E0);
            }
        }
    }

    private static String nameOf(String s) { for (String[] e : EMOJI) if (e[1].equals(s)) return e[0]; return ""; }

    @SubscribeEvent
    public void onMouse(GuiScreenEvent.MouseInputEvent.Pre e) {
        if (!isEnabled() || !(e.gui instanceof GuiChat) || Mouse.getEventButton() != 0 || !Mouse.getEventButtonState()) return;
        int mx = com.sunclient.util.Retina.px(Mouse.getEventX()) * e.gui.width / mc.displayWidth;
        int my = e.gui.height - com.sunclient.util.Retina.px(Mouse.getEventY()) * e.gui.height / mc.displayHeight - 1;
        if (mx >= bx && mx < bx + 12 && my >= by && my < by + 12) { open = !open; e.setCanceled(true); return; }
        if (!open) return;
        List<String> l = order();
        int cols = columns.getInt();
        for (int i = 0; i < l.size(); i++) {
            int cx = gx + 2 + (i % cols) * cell, cy = gy + 2 + (i / cols) * cell;
            if (mx >= cx && mx < cx + cell && my >= cy && my < cy + cell) {
                String s = l.get(i);
                GuiTextField f = field((GuiChat) e.gui);
                if (f != null) f.writeText(s);
                recents.remove(s);
                recents.add(0, s);
                while (recents.size() > columns.getInt()) recents.remove(recents.size() - 1);
                com.sunclient.util.UiSound.click();
                e.setCanceled(true);
                return;
            }
        }
    }

    /** ":name:" right before the cursor becomes its symbol. */
    private void shortcode(GuiTextField f) {
        String t = f.getText();
        int end = f.getCursorPosition();
        if (end < 3 || end > t.length() || t.charAt(end - 1) != ':') return;
        int start = t.lastIndexOf(':', end - 2);
        if (start < 0) return;
        String name = t.substring(start + 1, end - 1).toLowerCase();
        for (String[] em : EMOJI) {
            if (em[0].equals(name)) {
                String nt = t.substring(0, start) + em[1] + t.substring(end);
                if (nt.length() > f.getMaxStringLength()) return;
                f.setText(nt);
                f.setCursorPosition(start + em[1].length());
                return;
            }
        }
    }
}
