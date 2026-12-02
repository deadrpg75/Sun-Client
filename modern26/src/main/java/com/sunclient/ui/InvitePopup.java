package com.sunclient.ui;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import com.vortexclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * SunNet party invites in game (as on 1.8.9): a card in a corner (Solar Settings → Party invites) with Accept and
 * Reject (also Y / N, changeable in Controls) and Snooze (quiet for 5 min). Clickable whenever a menu or the chat is
 * open. Goes away after 30 s; the invite stays in the lobby's Friends tab and in the launcher.
 */
public final class InvitePopup {
    public static final InvitePopup INSTANCE = new InvitePopup();

    private static final long SHOW_MS = 30000;
    private final List<SunNet.Invite> queue = new ArrayList<>();
    private SunNet.Invite current;
    private long shownAt;
    private String hover;
    private String flash;
    private long flashAt;

    private InvitePopup() {}

    public void add(SunNet.Invite i) { synchronized (queue) { queue.add(i); } }

    private static SunNet net() { return SunNet.current(); }

    public void tick(Minecraft mc) {
        SunNet n = net();
        long now = System.currentTimeMillis();
        if (current != null && (now - shownAt > SHOW_MS || n == null || n.inviteFor(current.party) == null)) current = null;
        if (current == null) synchronized (queue) {
            while (!queue.isEmpty()) {
                SunNet.Invite i = queue.remove(0);
                if (n != null && n.inviteFor(i.party) != null && n.snoozedUntil(i.from) == 0) { current = i; shownAt = now; break; }
            }
        }
        while (SunClient.INVITE_ACCEPT.consumeClick()) if (current != null && mc.gui.screen() == null) act("accept");
        while (SunClient.INVITE_REJECT.consumeClick()) if (current != null && mc.gui.screen() == null) act("reject");
    }

    private void act(String what) {
        final SunNet.Invite i = current;
        final SunNet n = net();
        if (i == null || n == null) return;
        current = null;
        final String who = i.fromName.isEmpty() ? "them" : i.fromName;
        new Thread(() -> {
            try {
                if ("accept".equals(what)) { n.acceptInvite(i.party); say("You joined " + who + "'s party"); }
                else if ("reject".equals(what)) { n.declineInvite(i.party); say("Invite declined"); }
                else { n.snooze(i.from); say("Invites from " + who + " are snoozed for 5 min"); }
            } catch (Exception e) { say(e.getMessage() == null ? "That didn't work" : e.getMessage()); }
        }, "sunnet-invite").start();
    }

    private void say(String s) { flash = s; flashAt = System.currentTimeMillis(); }

    /** A click in a menu: true when it hit one of the buttons (then the menu doesn't get it). */
    public boolean click() {
        if (current == null || hover == null) return false;
        act(hover);
        hover = null;
        return true;
    }

    /** Draws the card; mouse coordinates are -1 while playing (no cursor). */
    public void draw(GuiGraphicsExtractor g, int sw, int sh, int mx, int my) {
        boolean flashing = flash != null && System.currentTimeMillis() - flashAt < 3000;
        if (current == null && !flashing) { hover = null; return; }
        RenderUtil.G = g;
        float w = 168, h = current == null ? 22 : 62, m = 6;
        String corner = ClientSettings.get().invitePopup;
        float x = corner.endsWith("left") ? m : sw - w - m;
        float y = corner.startsWith("Bottom") ? sh - h - m : m;
        RenderUtil.roundedRect(x + 1, y + 2, w, h, 9, 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, 9, Theme.LIGHT ? 0xF5FBF7F2 : 0xF2141A33);
        RenderUtil.roundedRect(x, y, 3, h, 1.5f, Theme.SUN_A);
        if (current == null) {
            Text.draw(Text.trim(flash, w - 20, 7, Text.MEDIUM), x + 10, y + (h - Text.height(7)) / 2f, 7, Text.MEDIUM, Theme.INK_STRONG);
            hover = null;
            return;
        }
        String who = current.fromName.isEmpty() ? "Someone" : current.fromName;
        Text.draw("PARTY INVITE", x + 10, y + 7, 5.5f, Text.SEMIBOLD, Theme.SUN_B);
        Text.draw(Text.trim(who + " invited you", w - 20, 8, Text.SEMIBOLD), x + 10, y + 16, 8, Text.SEMIBOLD, Theme.INK_STRONG);
        float left = 1f - Math.min(1f, (System.currentTimeMillis() - shownAt) / (float) SHOW_MS);
        RenderUtil.rect(x + 10, y + h - 3, (w - 20) * left, 1, Theme.alpha(Theme.SUN_A, 0xA0));
        boolean menu = mx >= 0;
        String ak = SunClient.INVITE_ACCEPT.getTranslatedKeyMessage().getString(), rk = SunClient.INVITE_REJECT.getTranslatedKeyMessage().getString();
        float by = y + 33, bh = 16;
        float[] accept = {x + 10, by, 52, bh}, reject = {x + 66, by, 46, bh}, snooze = {x + 116, by, 42, bh};
        hover = null;
        if (menu) {
            if (RenderUtil.inside(mx, my, accept[0], accept[1], accept[2], accept[3])) hover = "accept";
            else if (RenderUtil.inside(mx, my, reject[0], reject[1], reject[2], reject[3])) hover = "reject";
            else if (RenderUtil.inside(mx, my, snooze[0], snooze[1], snooze[2], snooze[3])) hover = "snooze";
        }
        button(accept, menu ? "Accept" : "Accept  " + ak, true, "accept".equals(hover));
        button(reject, menu ? "Reject" : "Reject  " + rk, false, "reject".equals(hover));
        button(snooze, "Snooze", false, "snooze".equals(hover));
        if (!menu) Text.draw("Open chat to snooze or click", x + 10, y + 51, 5, Text.REGULAR, Theme.INK_SOFT);
    }

    private static void button(float[] r, String label, boolean primary, boolean over) {
        int fill = primary ? (over ? Theme.SUN_B : Theme.SUN_A) : Theme.alpha(Theme.INK, over ? 0x30 : 0x18);
        RenderUtil.roundedRect(r[0], r[1], r[2], r[3], r[3] / 2f, fill);
        Text.centered(label, r[0] + r[2] / 2f, r[1] + (r[3] - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, primary ? 0xFF1B1408 : Theme.INK_STRONG);
    }
}
