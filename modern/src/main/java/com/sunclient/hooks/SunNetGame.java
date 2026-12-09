package com.sunclient.hooks;

import com.sunclient.ui.InvitePopup;
import com.sunclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.File;

/**
 * SunNet in game (1.21.11), as on 1.8.9: the launcher's signed-in session (shared data folder, -Dsun.data). While you
 * play, the game keeps your presence (in game, which server, Idle while its window isn't focused), shows party invites
 * in a corner (InvitePopup) and publishes your Minecraft name and skin so friends see you.
 */
public final class SunNetGame {
    private SunNetGame() {}

    private static SunNet net;
    private static String lastServer = "", lastLook = "";
    private static long lastCheck;

    public static void start() {
        try {
            String data = System.getProperty("sun.data");
            if (data == null) return;
            net = SunNet.get(new File(data));
            if (!net.configured() || !net.signedIn()) return;
            net.setInGame(true, "");
            net.beatNow();
            net.setNotifier(new SunNet.Notifier() {
                public void notify(String title, String body) {
                    Minecraft mc = Minecraft.getInstance();
                    mc.execute(() -> { if (mc.player != null) mc.player.displayClientMessage(Component.literal("§6☀ Sun Client §f" + body), false); });
                }

                // a corner popup in game; the launcher posts the macOS notification while you're away (Idle)
                public void invite(SunNet.Invite i) { InvitePopup.INSTANCE.add(i); }
            });
        } catch (Exception ignored) {}
    }

    public static void tick(Minecraft mc) {
        if (net == null || !net.signedIn()) return;
        net.setAutoIdle(!mc.isWindowActive());
        long now = System.currentTimeMillis();
        if (now - lastCheck < 5000) return;
        lastCheck = now;
        String server = mc.level == null ? "" : mc.getCurrentServer() != null ? mc.getCurrentServer().ip : mc.hasSingleplayerServer() ? "singleplayer" : "";
        if (!server.equals(lastServer)) { lastServer = server; net.setInGame(true, server); net.beatNow(); }
        String mcName = mc.getUser().getName();
        String skin = System.getProperty("sun.skin", "");
        if (skin.isEmpty()) skin = mcName;
        String look = mcName + "|" + skin + "|" + com.sunclient.util.Cosmetics.lookKey();
        if (!look.equals(lastLook) && net.live()) {
            lastLook = look;
            final String n = mcName, sk = skin;
            final com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
            final String cape = cs.cape;
            final boolean icon = cs.nametagIcon;
            final int color = com.sunclient.util.Cosmetics.iconColor(cs.iconColor);
            final String fit = cs.outfit;
            new Thread(() -> { try { net.publishLook(n, sk, cape, "stand", icon, color, fit); } catch (Exception ignored) {} }, "sunnet-publish").start();
        }
    }
}
