package com.sunclient.ui;

import com.sunclient.net.SunNet;

import java.util.ArrayList;
import java.util.List;

/**
 * Your party and friends in the lobby, from SunNet (as on 1.8.9). Only Sun Client accounts can party up or be friends:
 * sign in with Microsoft on the launcher's Friends page; add people by Minecraft name, Sun Client username or Sun ID.
 */
public final class Friends {
    private Friends() {}

    public static final class Member {
        public String uid = "", name = "", skin = "", pose = "stand", cape = "none", state = "offline", status = "";
        public boolean leader;
    }

    public static SunNet net() { return SunNet.current(); }

    /** Signed in, connected, with a Sun Client username. */
    public static boolean online() {
        SunNet n = net();
        return n != null && n.signedIn() && n.live() && !n.sunName().isEmpty();
    }

    /** What to do before you can party up. */
    public static String hint() {
        if (SunNet.SOON) return "Friends and parties are coming soon";
        SunNet n = net();
        if (n == null || !n.configured() || !n.signedIn()) return "Sign in with Microsoft in the launcher (Friends) to party up";
        if (!n.live()) return "Connecting to SunNet…";
        return "Pick your Sun Client username in the launcher (Friends) first";
    }

    private static Member of(SunNet.Person p, String leader) {
        Member m = new Member();
        m.uid = p.uid;
        m.name = p.sunName.isEmpty() ? "…" : p.sunName;
        m.skin = !p.skin.isEmpty() ? p.skin : p.mcName;
        m.cape = p.cape;
        m.pose = p.pose;
        m.state = p.state;
        m.status = p.statusText();
        m.leader = p.uid.equals(leader);
        return m;
    }

    /** The other people in your party (not you). */
    public static List<Member> party() {
        List<Member> out = new ArrayList<>();
        if (!online()) return out;
        SunNet.Party p = net().party();
        for (SunNet.Person m : p.members) if (!m.uid.equals(net().uid())) out.add(of(m, p.leader));
        return out;
    }

    public static List<Member> friends() {
        List<Member> out = new ArrayList<>();
        if (!online()) return out;
        for (SunNet.Person f : net().friends()) out.add(of(f, ""));
        return out;
    }

    public static boolean youLead() { return !online() || net().isLeader(); }

    /** Runs a SunNet action off the render thread and reports the result (or the error). */
    public static void act(String doing, java.util.function.Consumer<String> say, Action a) {
        say.accept(doing);
        new Thread(() -> {
            try { String m = a.run(); if (m != null) say.accept(m); }
            catch (Exception e) { say.accept(e.getMessage() == null ? "Something went wrong" : e.getMessage()); }
        }, "sunnet-action").start();
    }

    public interface Action { String run() throws Exception; }
}
