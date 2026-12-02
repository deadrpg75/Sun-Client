package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import com.vortexclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

import java.util.ArrayList;
import java.util.List;

/**
 * SunNet party invites in game: a card in a corner of the screen (Solar Settings → Party invites) with Accept and
 * Reject (also the Y / N keys, changeable in Controls) and Snooze (quiet for 5 min). Buttons are clickable whenever
 * a menu or the chat is open. It goes away after 30 s; the invite stays in the lobby's Friends tab and the launcher.
 * Also reports Idle to SunNet while the game window isn't focused.
 */
public final class InvitePopup {
    public static final InvitePopup INSTANCE = new InvitePopup();

    private static final long SHOW_MS = 30000;
    private final List<SunNet.Invite> queue = new ArrayList<SunNet.Invite>();
    private SunNet.Invite current;
    private long shownAt;
    private String hover;                    // which button the mouse is over (menus only)
    private float[] accept, reject, snooze;  // button rectangles in GUI units
    private String flash;                    // a short result line after acting
    private long flashAt;

    private InvitePopup() {}

    public void add(SunNet.Invite i) { synchronized (queue) { queue.add(i); } }

    private static SunNet net() { return SunNet.current(); }

    // ------------------------------------------------------------------ state

    private void update() {
        SunNet n = net();
        long now = System.currentTimeMillis();
        if (current != null && (now - shownAt > SHOW_MS || n == null || n.inviteFor(current.party) == null)) current = null;
        if (current == null) synchronized (queue) {
            while (!queue.isEmpty()) {
                SunNet.Invite i = queue.remove(0);
                if (n != null && n.inviteFor(i.party) != null && n.snoozedUntil(i.from) == 0) { current = i; shownAt = now; break; }
            }
        }
    }

    private void act(final String what) {
        final SunNet.Invite i = current;
        final SunNet n = net();
        if (i == null || n == null) return;
        current = null;
        final String who = i.fromName.isEmpty() ? "them" : i.fromName;
        new Thread(new Runnable() { public void run() {
            try {
                if ("accept".equals(what)) { n.acceptInvite(i.party); say("You joined " + who + "'s party"); }
                else if ("reject".equals(what)) { n.declineInvite(i.party); say("Invite declined"); }
                else { n.snooze(i.from); say("Invites from " + who + " are snoozed for 5 min"); }
            } catch (Exception e) { say(e.getMessage() == null ? "That didn't work" : e.getMessage()); }
        } }, "sunnet-invite").start();
    }

    private void say(String s) { flash = s; flashAt = System.currentTimeMillis(); }

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        SunNet n = net();
        if (n == null || !n.signedIn()) return;
        n.setAutoIdle(!Display.isActive());          // away from the game window = Idle (when you're Online)
        update();
        Minecraft mc = Minecraft.getMinecraft();
        if (current == null) return;
        // keys while playing (in menus the buttons are clickable instead, and typing in chat must not accept)
        if (mc.currentScreen == null) {
            if (VortexClient.INVITE_ACCEPT.isPressed()) act("accept");
            else if (VortexClient.INVITE_REJECT.isPressed()) act("reject");
        }
    }

    @SubscribeEvent
    public void overlay(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL || Minecraft.getMinecraft().currentScreen != null) return;
        draw(e.resolution.getScaledWidth(), e.resolution.getScaledHeight(), -1, -1);
    }

    @SubscribeEvent
    public void screen(GuiScreenEvent.DrawScreenEvent.Post e) {
        draw(e.gui.width, e.gui.height, e.mouseX, e.mouseY);
    }

    @SubscribeEvent
    public void click(GuiScreenEvent.MouseInputEvent.Pre e) {
        if (current == null || hover == null || Mouse.getEventButton() != 0 || !Mouse.getEventButtonState()) return;
        act(hover);
        hover = null;
        e.setCanceled(true);
    }

    // ------------------------------------------------------------------ drawing

    private void draw(int sw, int sh, int mx, int my) {
        boolean flashing = flash != null && System.currentTimeMillis() - flashAt < 3000;
        if (current == null && !flashing) { hover = null; return; }
        float w = 168, h = current == null ? 22 : 62, m = 6;
        String corner = ClientSettings.get().invitePopup;
        float x = corner.endsWith("left") ? m : sw - w - m;
        float y = corner.startsWith("Bottom") ? sh - h - m - (corner.endsWith("left") ? 0 : 0) : m;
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
        // time left
        float left = 1f - Math.min(1f, (System.currentTimeMillis() - shownAt) / (float) SHOW_MS);
        RenderUtil.rect(x + 10, y + h - 3, (w - 20) * left, 1, Theme.alpha(Theme.SUN_A, 0xA0));
        boolean menu = mx >= 0;
        String ak = Keyboard.getKeyName(VortexClient.INVITE_ACCEPT.getKeyCode()), rk = Keyboard.getKeyName(VortexClient.INVITE_REJECT.getKeyCode());
        float by = y + 33, bh = 16;
        accept = new float[]{x + 10, by, 52, bh};
        reject = new float[]{x + 66, by, 46, bh};
        snooze = new float[]{x + 116, by, 42, bh};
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
