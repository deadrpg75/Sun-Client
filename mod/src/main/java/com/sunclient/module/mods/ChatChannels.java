package com.sunclient.module.mods;

import com.sunclient.event.ClientChatReceivedEvent;
import com.sunclient.event.EventBus;
import com.sunclient.event.GuiScreenEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Mouse;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat channel tabs above the chat box on Hypixel: All / Party / Guild switch the server's chat channel
 * (/chat a|p|g), DMs fills in a reply to the last person who messaged you (or that you messaged).
 */
public class ChatChannels extends Module {
    public static ChatChannels INSTANCE;
    public final BoolSetting everywhere = add(new BoolSetting("Show on every server", false));

    private static final String[] TABS = {"All", "Party", "Guild", "DMs"};
    private static final String[] CMD = {"/chat a", "/chat p", "/chat g", null};
    /** "From [MVP+] Name: hi" / "To Name: hi" */
    private static final Pattern DM = Pattern.compile("^(?:From|To) (?:\\[[^\\]]+\\] )?([A-Za-z0-9_]{1,16}):");
    /** Hypixel's answer to /chat: "You are now in the PARTY channel" */
    private static final Pattern NOW = Pattern.compile("You are now in the ([A-Z]+) channel");

    private int current;
    private String lastDm = "";
    private final int[] tx = new int[TABS.length], tw = new int[TABS.length];
    private int ty;

    public ChatChannels() {
        super("Chat Channels", "Hypixel chat tabs", Category.MODS, true);
        withId("chat_channels");
        INSTANCE = this;
        EventBus.register(this);
    }

    private boolean active() {
        if (!isEnabled() || mc.thePlayer == null) return false;
        if (everywhere.get()) return true;
        net.minecraft.client.multiplayer.ServerData s = mc.getCurrentServerData();
        return s != null && s.serverIP != null && s.serverIP.toLowerCase(java.util.Locale.ROOT).contains("hypixel");
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent e) {
        if (e.message == null || e.type == 2) return;
        String t = EnumChatFormatting.getTextWithoutFormattingCodes(e.message.getUnformattedText());
        Matcher m = DM.matcher(t);
        if (m.find()) lastDm = m.group(1);
        Matcher n = NOW.matcher(t);
        if (n.find()) {
            String c = n.group(1);
            if (c.equals("ALL")) current = 0; else if (c.equals("PARTY")) current = 1; else if (c.equals("GUILD")) current = 2;
        }
    }

    @SubscribeEvent
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Post e) {
        if (!(e.gui instanceof GuiChat) || !active()) return;
        FontRenderer fr = mc.fontRendererObj;
        ty = e.gui.height - 27;
        int x = 2;
        for (int i = 0; i < TABS.length; i++) {
            tw[i] = fr.getStringWidth(TABS[i]) + 10;
            tx[i] = x;
            boolean over = e.mouseX >= x && e.mouseX < x + tw[i] && e.mouseY >= ty && e.mouseY < ty + 12;
            int bg = i == current ? 0xD0FFC44D : over ? 0xA0303030 : 0x80000000;
            Gui.drawRect(x, ty, x + tw[i], ty + 12, bg);
            fr.drawStringWithShadow(TABS[i], x + 5, ty + 2, i == current ? 0xFF1A1206 : 0xFFE8E8E8);
            x += tw[i] + 2;
        }
    }

    @SubscribeEvent
    public void onMouse(GuiScreenEvent.MouseInputEvent.Pre e) {
        if (!(e.gui instanceof GuiChat) || !active() || Mouse.getEventButton() != 0 || !Mouse.getEventButtonState()) return;
        int mx = com.sunclient.util.Retina.px(Mouse.getEventX()) * e.gui.width / mc.displayWidth;
        int my = e.gui.height - com.sunclient.util.Retina.px(Mouse.getEventY()) * e.gui.height / mc.displayHeight - 1;
        if (my < ty || my >= ty + 12) return;
        for (int i = 0; i < TABS.length; i++) {
            if (mx < tx[i] || mx >= tx[i] + tw[i]) continue;
            current = i;
            if (CMD[i] != null) mc.thePlayer.sendChatMessage(CMD[i]);
            else {
                GuiTextField f = ((com.sunclient.mixin.mods.AccessorGuiChat) e.gui).sun$field();
                if (f != null) { f.setText(lastDm.isEmpty() ? "/msg " : "/msg " + lastDm + " "); f.setCursorPositionEnd(); }
            }
            com.sunclient.util.UiSound.click();
            e.setCanceled(true);
            return;
        }
    }
}
