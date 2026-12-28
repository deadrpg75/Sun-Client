package com.sunclient.util;

import com.sunclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;

/**
 * /sunparty &lt;name&gt; in chat invites a player to your Sun Client party by Minecraft name, Sun Client username or
 * Sun ID (signed in with Microsoft in the launcher). /sunparty alone lists your party. Never sent to the server, and
 * named so it can't clash with a server's own /party.
 */
public final class PartyCommand {
    private PartyCommand() {}

    public static boolean onSend(String message) {
        String m = message.trim(), low = m.toLowerCase();
        if (!(low.equals("/sunparty") || low.startsWith("/sunparty "))) return false;
        final String who = m.substring("/sunparty".length()).trim();
        if (SunNet.SOON) { say("§6☀ §fParties are coming soon."); return true; }
        final SunNet n = SunNet.current();
        if (n == null || !n.configured() || !n.signedIn()) {
            say("§6☀ §fSign in with Microsoft in the launcher (Friends) to use parties.");
            return true;
        }
        if (who.isEmpty()) {
            SunNet.Party p = n.party();
            StringBuilder b = new StringBuilder();
            for (SunNet.Person q : p.members) b.append(b.length() == 0 ? "" : ", ").append(q.mcName.isEmpty() ? q.sunName : q.mcName);
            say(p.members.isEmpty() ? "§6☀ §fNo party yet. §7/sunparty <Minecraft name> invites someone."
                    : "§6☀ §fYour party: §e" + b + " §7(" + p.members.size() + "/" + SunNet.PARTY_MAX + ")");
            return true;
        }
        say("§6☀ §7Inviting " + who + "…");
        new Thread(new Runnable() {
            public void run() {
                try { say("§6☀ §aInvited " + n.inviteByName(who) + " to your party."); }
                catch (Exception e) { say("§6☀ §c" + e.getMessage()); }
            }
        }, "sunparty").start();
        return true;
    }

    private static void say(final String text) {
        final Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(new Runnable() {
            public void run() { if (mc.thePlayer != null) mc.thePlayer.addChatMessage(new ChatComponentText(text)); }
        });
    }
}
