package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Chat Tweaks: timestamps, (x2) for repeats, a longer history. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow public abstract void rescaleChat();
    @Unique private String sun$lastText = "";
    @Unique private int sun$repeats = 1;

    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component sun$decorate(Component c) {
        c = Modules.NICK_HIDER.chat(c);
        if (!Modules.CHAT.on() && !Modules.TIMESTAMPS.on()) return c;
        String text = c.getString();
        Component out = c;
        if (Modules.CHAT.on() && Modules.CHAT.stack.on()) {
            if (text.equals(sun$lastText) && !allMessages.isEmpty()) {
                sun$repeats++;
                allMessages.remove(0);
                sun$removeTrimmed = true;
                out = c.copy().append(Component.literal(" (x" + sun$repeats + ")").withStyle(ChatFormatting.GRAY));
            } else {
                sun$repeats = 1;
            }
            sun$lastText = text;
        }
        if (Modules.TIMESTAMPS.on()) {
            boolean twelve = Modules.TIMESTAMPS.twelve.on(), sec = Modules.TIMESTAMPS.seconds.on();
            String t = LocalTime.now().format(DateTimeFormatter.ofPattern((twelve ? "h:mm" : "HH:mm") + (sec ? ":ss" : "") + (twelve ? " a" : ""), java.util.Locale.ENGLISH));
            MutableComponent stamp = Component.literal("[" + t + "] ").withStyle(ChatFormatting.DARK_GRAY);
            out = stamp.append(out);
        }
        return out;
    }

    @Unique private boolean sun$removeTrimmed;

    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V", at = @At("TAIL"))
    private void sun$afterAdd(Component c, MessageSignature sig, net.minecraft.client.multiplayer.chat.GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
        if (sun$removeTrimmed) { sun$removeTrimmed = false; rescaleChat(); }
    }

    @ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100))
    private int sun$history(int max) {
        return Modules.CHAT.on() ? Modules.CHAT.history.i() : max;
    }
}
