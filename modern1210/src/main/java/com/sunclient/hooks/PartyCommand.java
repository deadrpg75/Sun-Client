package com.sunclient.hooks;

import com.sunclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * /sunparty &lt;name&gt; invites a player to your Sun Client party by Minecraft name, Sun Client username or Sun ID
 * (signed in with Microsoft in the launcher); /sunparty alone lists your party. Never sent to the server.
 */
public final class PartyCommand {
    private PartyCommand() {}

    /** True when the command was ours (then it isn't sent). {@code command} has no leading slash. */
    public static boolean onCommand(String command) {
        String m = command.trim(), low = m.toLowerCase();
        if (!(low.equals("sunparty") || low.startsWith("sunparty "))) return false;
        String who = m.substring("sunparty".length()).trim();
        if (SunNet.SOON) { say("§6☀ §fParties are coming soon."); return true; }
        SunNet n = SunNet.current();
        if (n == null || !n.configured() || !n.signedIn()) { say("§6☀ §fSign in with Microsoft in the launcher (Friends) to use parties."); return true; }
        if (who.isEmpty()) {
            SunNet.Party p = n.party();
            StringBuilder b = new StringBuilder();
            for (SunNet.Person q : p.members) b.append(b.length() == 0 ? "" : ", ").append(q.mcName.isEmpty() ? q.sunName : q.mcName);
            say(p.members.isEmpty() ? "§6☀ §fNo party yet. §7/sunparty <Minecraft name> invites someone."
                    : "§6☀ §fYour party: §e" + b + " §7(" + p.members.size() + "/" + SunNet.PARTY_MAX + ")");
            return true;
        }
        say("§6☀ §7Inviting " + who + "…");
        Thread t = new Thread(() -> {
            try { say("§6☀ §aInvited " + n.inviteByName(who) + " to your party."); }
            catch (Exception e) { say("§6☀ §c" + e.getMessage()); }
        }, "sunparty");
        t.setDaemon(true);
        t.start();
        return true;
    }

    private static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), false); });
    }
}
