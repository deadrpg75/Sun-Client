package com.vortexclient.fabric.mixin;

import com.vortexclient.event.ClientChatReceivedEvent;
import com.vortexclient.event.EventBus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S02PacketChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chat lines: listeners can change or hide them (Forge: ClientChatReceivedEvent). */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinFabricNetHandler {
    @Shadow private Minecraft gameController;

    @Inject(method = "handleChat", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/PacketThreadUtil;checkThreadAndEnqueue(Lnet/minecraft/network/Packet;Lnet/minecraft/network/INetHandler;Lnet/minecraft/util/IThreadListener;)V"))
    private void sun$chat(S02PacketChat packet, CallbackInfo ci) {
        ClientChatReceivedEvent e = new ClientChatReceivedEvent(packet.getType(), packet.getChatComponent());
        if (EventBus.post(e) || e.message == null) { ci.cancel(); return; }
        if (e.message == packet.getChatComponent()) return;          // unchanged: vanilla prints it
        ci.cancel();
        if (e.type == 2) gameController.ingameGUI.setRecordPlaying(e.message, false);
        else gameController.ingameGUI.getChatGUI().printChatMessage(e.message);
    }
}
