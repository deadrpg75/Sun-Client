package com.sunclient.module.mods;

import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Optional;

/** Nick Hider: your name shows as a nickname you pick (chat, tab list, your name tag, scoreboard), for videos and streams. */
public final class NickHider extends Module {
    public final Setting.Text nick = add(new Setting.Text("Nickname", "You"));
    public final Setting.Bool chat = add(new Setting.Bool("In chat", true));
    public final Setting.Bool tab = add(new Setting.Bool("In the tab list", true));
    public final Setting.Bool tag = add(new Setting.Bool("On your name tag", true));
    public final Setting.Bool board = add(new Setting.Bool("On the scoreboard", true));

    public NickHider() { super("nick_hider", "Nick Hider", "Hides your real name", Category.UTILITY, false); }

    private static String me() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getUser() == null ? "" : mc.getUser().getName();
    }

    public String replace(String s) {
        String n = me();
        if (!on() || s == null || n.length() < 2 || !s.contains(n)) return s;
        return s.replace(n, nick.get());
    }

    /** The component with your name replaced, keeping every part's style; the same object when your name isn't in it. */
    public Component replace(Component c) {
        String n = me();
        if (!on() || c == null || n.length() < 2 || !c.getString().contains(n)) return c;
        MutableComponent out = Component.empty();
        c.visit((style, text) -> { out.append(Component.literal(text.replace(n, nick.get())).withStyle(style)); return Optional.<net.minecraft.util.Unit>empty(); },
                net.minecraft.util.Unit.INSTANCE, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    public Component chat(Component c) { return chat.on() ? replace(c) : c; }
    public Component tab(Component c) { return tab.on() ? replace(c) : c; }
    public Component tag(Component c) { return tag.on() ? replace(c) : c; }
    public Component board(Component c) { return board.on() ? replace(c) : c; }
}
