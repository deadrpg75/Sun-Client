package com.sunclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** Design check with the real window: {@code -Dsun.shots=<dir>} walks through the new UI and saves 2x PNGs, then quits. */
final class Shots {
    private Shots() {}

    /** -Dsun.perf=true: plays the animations and prints how many frames arrived late. */
    static void perf(final LauncherWindow app) {
        Anim.watchEvents();
        Thread t = new Thread(() -> {
            try {
                pause(2500);
                String[][] runs = Boolean.getBoolean("sun.perf.home") ? new String[][]{{"home"}, {"hover"}, {"mode"}, {"qpdialog"}, {"focus"}}
                        : new String[][]{{"focus"}, {"pages"}, {"theme"}, {"idle"}, {"dialog"}, {"tour"}};
                for (String[] r : runs) {
                    on(() -> { Anim.frames = 0; Anim.late = 0; Anim.worstNs = 0; Anim.homePaints = 0; Anim.homePaintNs = 0; Anim.homeWorstNs = 0; Anim.homeLastNs = 0; Anim.homeGaps = 0; java.util.Arrays.fill(Anim.secNs, 0); Anim.otherPaints = 0; Anim.otherNs = 0; Anim.otherWorstNs = 0; });
                    long t0 = System.nanoTime();
                    switch (r[0]) {
                        case "focus": for (int i = 0; i < 4; i++) { on(app::toggleFocus); pause(900); } break;
                        case "pages": for (String p : new String[]{"instances", "browse", "settings", "console", "home", "settings", "home"}) { on(() -> app.show(p)); pause(500); } break;
                        case "theme": for (String th : new String[]{"Sunrise", "Sunset", "Sunrise", "Sunset"}) { on(() -> app.switchTheme(th)); pause(1000); } break;
                        case "idle": pause(3000); break;
                        case "home": on(() -> app.show("home")); pause(4000); break;
                        case "hover": for (int i = 0; i < 12; i++) { final int k = i; on(() -> app.home.testHover(k % 2 == 0 ? "qp:" + (k / 2 % 3) : "")); pause(250); } break;
                        case "mode": for (int i = 0; i < 4; i++) { final int k = i; on(() -> app.home.testMode(k % 2 == 0 ? "server" : "instance")); pause(700); } break;
                        case "qpdialog": { Anim.perfT0 = System.nanoTime(); final QuickPlayDialog[] d = new QuickPlayDialog[1];
                            Anim.perfPhase = "open"; on(() -> d[0] = QuickPlayDialog.show(app, null, (char) 0, null)); pause(800);
                            Anim.perfPhase = "step2"; on(() -> d[0].testStep(2)); pause(800);
                            Anim.perfPhase = "close"; on(() -> d[0].close()); pause(500); } break;
                        case "tour": on(() -> app.tour.start()); pause(3000); on(() -> app.tour.jump(3)); pause(1500); on(() -> app.tour.jump(6)); pause(1500); on(() -> app.tour.stop()); pause(500); break;
                        case "dialog": on(app::createInstance); pause(800); on(() -> app.dialog.choose(1)); pause(800); on(() -> app.dialog.close()); pause(600); break;
                    }
                    long ms = (System.nanoTime() - t0) / 1_000_000;
                    System.out.println(String.format("PERF %-8s %5d ms  frames=%4d  late(>1.5x)=%3d  worst=%.1f ms  target=%.1f ms | home paints=%4d (%.0f/s) avg=%.1f ms worst=%.1f ms gaps=%d",
                            r[0], ms, Anim.frames, Anim.late, Anim.worstNs / 1e6, Anim.PERIOD / 1e6,
                            Anim.homePaints, Anim.homePaints * 1000.0 / Math.max(1, ms), Anim.homePaints == 0 ? 0 : Anim.homePaintNs / 1e6 / Anim.homePaints, Anim.homeWorstNs / 1e6, Anim.homeGaps));
                    if (Anim.otherPaints > 0) System.out.println(String.format("     popup paints=%d avg=%.1f ms worst=%.1f ms", Anim.otherPaints, Anim.otherNs / 1e6 / Anim.otherPaints, Anim.otherWorstNs / 1e6));
                    if (Anim.homePaints > 0) System.out.println(String.format("     sections avg ms: scene=%.1f top=%.1f centre=%.1f card=%.1f quickplay=%.1f",
                            Anim.secNs[0] / 1e6 / Anim.homePaints, Anim.secNs[1] / 1e6 / Anim.homePaints, Anim.secNs[2] / 1e6 / Anim.homePaints, Anim.secNs[3] / 1e6 / Anim.homePaints, Anim.secNs[4] / 1e6 / Anim.homePaints));
                }
            } catch (Exception e) { e.printStackTrace(); }
            System.exit(0);
        }, "perf");
        t.setDaemon(true);
        t.start();
    }

    static void run(final LauncherWindow app, final File dir) {
        Ui.forcedScale = 2;               // the shots are 2x PNGs, also on a 1x screen
        Thread t = new Thread(() -> {
            try {
                dir.mkdirs();
                if (Boolean.getBoolean("sun.shots.migrate")) {        // the "bring over" dialog with this computer's launchers
                    pause(2500);
                    Migrate.shots(app, dir);
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.theme")) {          // Sunrise <-> Sunset while the video plays
                    on(() -> app.show("home"));
                    pause(3500);
                    for (String th : new String[]{"Sunrise", "Sunset", "Sunrise"}) {
                        long v0 = HomeVideo.at, t0 = System.nanoTime(), last = v0, seen = t0, gap = 0;
                        on(() -> app.switchTheme(th));
                        System.out.println("THEME " + th + ": switch took " + (System.nanoTime() - t0) / 1_000_000 + " ms");
                        for (int i = 0; System.nanoTime() - t0 < 900_000_000L; i++) {
                            if (HomeVideo.at != last) { last = HomeVideo.at; seen = System.nanoTime(); }
                            gap = Math.max(gap, System.nanoTime() - seen);
                            if (i % 40 == 20 && i < 200) shot(app, dir, "theme-" + th + "-" + i / 40);
                            pause(3);
                        }
                        System.out.println("THEME " + th + ": video " + v0 + " -> " + HomeVideo.at + " ms in " + (System.nanoTime() - t0) / 1_000_000 + " ms, longest pause " + gap / 1_000_000 + " ms");
                        pause(700);
                    }
                    // the headline mid-switch: old words outside the circle, new inside
                    on(() -> { app.switchTheme("Sunset"); });
                    pause(1200);
                    on(() -> { app.revealFrom = "Sunrise"; app.revealAt = new Point(app.root.getWidth() / 2, app.root.getHeight() / 2 - 40); app.revealR = 150; app.home.repaint(); });
                    pause(300);
                    shot(app, dir, "theme-reveal-headline");
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.manage")) {
                    on(() -> { app.createInstanceQuiet("Bedwars"); app.createInstanceQuiet("Duels"); app.show("instances"); });
                    pause(1500);
                    on(() -> app.instancesPage.testDrag(0, 2));
                    pause(800);
                    on(() -> { StringBuilder b = new StringBuilder("ORDER"); for (Instance i : app.instances.all()) b.append(' ').append(i.name); System.out.println(b); });
                    on(() -> app.instancesPage.testSelect(1));
                    pause(800);
                    shot(app, dir, "manage");
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.versions")) {          // the version picker and 1.21.11's pages
                    for (String theme : new String[]{"Sunset", "Sunrise"}) {
                        on(() -> { app.settings.theme = theme; app.switchTheme(theme); });
                        for (GameVersion v : GameVersion.ALL) {
                            on(() -> { app.selectVersion(v); app.show("home"); });
                            pause(1800);
                            shot(app, dir, theme + "-home-" + v.id);
                            on(() -> app.show("instances"));
                            pause(1000);
                            shot(app, dir, theme + "-instances-" + v.id);
                        }
                        on(() -> app.selectVersion(GameVersion.MODERN));
                        pause(400);
                        on(app::createInstance);
                        pause(1000);
                        shot(app, dir, theme + "-new-modern");
                        on(() -> app.dialog.choose(1));
                        pause(1100);
                        shot(app, dir, theme + "-presets-modern");
                        on(() -> app.dialog.close());
                        pause(400);
                        on(() -> app.show("browse"));
                        pause(3000);
                        shot(app, dir, theme + "-browse-modern");
                        on(() -> app.show("instance"));
                        pause(900);
                        shot(app, dir, theme + "-instance-modern");
                    }
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.menus")) {             // instance menu and New instance, for a version without Solar mods too
                    final Instance[] old = new Instance[1];
                    on(() -> { old[0] = app.instances.create("Old version", GameVersion.fabricOf("26.3")); app.select(old[0]); app.show("home"); app.home.testMode("instance"); });
                    for (String theme : new String[]{"Sunset", "Sunrise"}) {
                        on(() -> { app.settings.theme = theme; app.switchTheme(theme); });
                        pause(3000);
                        on(() -> {                                       // drawn without opening it: a popup would jump onto the screen
                          for (int k = 0; k < 2; k++) {
                            JPopupMenu m = k == 0 ? app.instanceMenu(app.home.hero, app.home.target("chip")) : app.replaceMenu(new Rectangle(0, 0, 100, 30), 0);
                            m.setSize(m.getPreferredSize());
                            layout(m);
                            BufferedImage img = new BufferedImage(m.getWidth() * 2, m.getHeight() * 2, BufferedImage.TYPE_INT_ARGB);
                            Graphics2D g = img.createGraphics();
                            g.scale(2, 2);
                            m.paint(g);
                            g.dispose();
                            try { ImageIO.write(img, "png", new File(dir, theme + (k == 0 ? "-menus-1-instances.png" : "-menus-0-replace.png"))); } catch (Exception e) { throw new RuntimeException(e); }
                          }
                        });
                        on(app::createInstance);
                        pause(1200);
                        shot(app, dir, theme + "-menus-2-new");
                        on(() -> app.dialog.pickVersion("26.3"));
                        pause(1200);
                        shot(app, dir, theme + "-menus-3-new-plain");
                        on(() -> app.dialog.close());
                        pause(500);
                    }
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.accounts")) {          // the account switcher and Settings → Account
                    for (String theme : new String[]{"Sunset", "Sunrise"}) {
                        on(() -> { app.settings.theme = theme; app.switchTheme(theme); });
                        pause(1500);
                        on(() -> {
                            JPopupMenu m = app.accountMenu();
                            m.setSize(m.getPreferredSize());
                            layout(m);
                            BufferedImage img = new BufferedImage(m.getWidth() * 2, m.getHeight() * 2, BufferedImage.TYPE_INT_ARGB);
                            Graphics2D g = img.createGraphics();
                            g.scale(2, 2);
                            m.paint(g);
                            g.dispose();
                            try { ImageIO.write(img, "png", new File(dir, theme + "-accounts-menu.png")); } catch (Exception e) { throw new RuntimeException(e); }
                        });
                        on(app::showAccount);
                        pause(1500);
                        shot(app, dir, theme + "-accounts-settings");
                    }
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.new")) {               // character, icons, first start, instance page
                    app.settings.skinName = System.getProperty("sun.shots.skin", "");
                    for (String theme : new String[]{"Sunset", "Sunrise"}) {
                        on(() -> { app.settings.theme = theme; app.switchTheme(theme); app.show("home"); app.home.testMode("instance"); });
                        pause(5000);
                        on(() -> { Progress.begin(app.selected().id); Progress.stage("Downloading sounds and languages", 0.42f, 0.86f); Progress.at(0.4f); Progress.downloading = true; });
                        pause(400);
                        shot(app, dir, theme + "-new-1-download");
                        on(() -> { app.launching = true; });
                        pause(400);
                        shot(app, dir, theme + "-new-2-launching");
                        on(() -> { app.launching = false; Progress.end(); app.show("instances"); });
                        pause(900);
                        shot(app, dir, theme + "-new-3-instances");
                        on(() -> app.show("instance"));
                        pause(900);
                        shot(app, dir, theme + "-new-4-instance");
                        final QuickPlayDialog[] d = new QuickPlayDialog[1];
                        on(() -> { app.show("home"); d[0] = QuickPlayDialog.icon(app, app.selected(), app::refresh); });
                        pause(1500);
                        shot(app, dir, theme + "-new-5-icon");
                        on(() -> d[0].close());
                        pause(600);
                    }
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.quickplay")) {         // Home's Play card, Quick Play tiles and the add popup
                    app.settings.quickPlay = "i:" + app.selected().id + ";s:mc.hypixel.net|1.8.9|Hypixel;v:1.21.11;s:play.cubecraft.net|1.21.11|CubeCraft;v:26.4";
                    app.selected().icon = "block:furnace";
                    for (String theme : new String[]{"Sunset", "Sunrise"}) {
                        on(() -> { app.settings.theme = theme; app.switchTheme(theme); app.show("home"); app.home.testMode("instance"); });
                        pause(4000);
                        shot(app, dir, theme + "-qp-1-instance");
                        on(() -> app.home.testHover("qp:1"));
                        pause(500);
                        shot(app, dir, theme + "-qp-2-hover");
                        on(() -> { app.home.testHover(""); app.home.testMode("server"); });
                        pause(3000);
                        shot(app, dir, theme + "-qp-3-server");
                        final QuickPlayDialog[] d = new QuickPlayDialog[1];
                        on(() -> d[0] = QuickPlayDialog.show(app, null, (char) 0, null));
                        pause(900);
                        shot(app, dir, theme + "-qp-4-type");
                        on(() -> { d[0].testStep(1); d[0].testAddress("mc.hypixel.net"); });
                        pause(3500);
                        shot(app, dir, theme + "-qp-5-server");
                        on(() -> d[0].testStep(2));
                        pause(1200);
                        shot(app, dir, theme + "-qp-6-instance");
                        on(() -> d[0].close());
                        on(() -> app.home.testMode("instance"));
                        pause(600);
                    }
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.friends")) {
                    for (String theme : new String[]{"Sunset", "Sunrise"}) {
                        on(() -> { app.settings.theme = theme; app.switchTheme(theme); app.show("friends"); });
                        pause(3500);
                        on(() -> app.friendsPage.rebuild());
                        pause(800);
                        shot(app, dir, "friends-" + theme);
                    }
                    System.exit(0);
                }
                if (Boolean.getBoolean("sun.shots.motion")) {           // the animated Home background over time
                    on(() -> app.show("home"));
                    pause(3000);
                    for (int i = 0; i < Integer.getInteger("sun.shots.motion.n", 8); i++) {
                        shot(app, dir, String.format("motion-%02d", i));
                        pause(Integer.getInteger("sun.shots.motion.ms", 1000));
                    }
                    app.settings.caffeinate = "no";
                    on(app::toggleFocus);                               // focus mode keeps the scene playing
                    pause(1500);
                    shot(app, dir, "motion-focus-0");
                    pause(1500);
                    shot(app, dir, "motion-focus-1");
                    System.exit(0);
                }
                app.settings.caffeinate = "no";   // focus mode would otherwise stop on the keep-awake question
                for (String theme : new String[]{"Sunset", "Sunrise"}) {
                    on(() -> { app.settings.theme = theme; app.switchTheme(theme); app.show("home"); });
                    pause(1600);
                    shot(app, dir, theme + "-01-home");
                    on(app::toggleFocus);
                    pause(1000);
                    shot(app, dir, theme + "-02-focus");
                    on(() -> {          // a mouse move brings PLAY back in focus mode
                        java.awt.Component h = app.home.hero;
                        h.dispatchEvent(new java.awt.event.MouseEvent(h, java.awt.event.MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, 40, 40, 0, false));
                    });
                    pause(700);
                    shot(app, dir, theme + "-02-focus-play");
                    on(app::toggleFocus);
                    pause(900);
                    on(() -> app.show("instances"));
                    pause(900);
                    shot(app, dir, theme + "-03-instances");
                    on(app::createInstance);
                    pause(1000);
                    shot(app, dir, theme + "-04-new");
                    on(() -> app.dialog.choose(1));
                    pause(1000);
                    shot(app, dir, theme + "-05-presets");
                    on(() -> app.dialog.close());
                    pause(500);
                    on(() -> app.show("settings"));
                    pause(900);
                    shot(app, dir, theme + "-06-settings");
                    on(() -> app.show("browse"));
                    pause(2500);
                    shot(app, dir, theme + "-07-browse");
                    on(() -> app.show("instance"));
                    pause(900);
                    shot(app, dir, theme + "-08-instance");
                    on(() -> app.show("home"));
                    pause(700);
                }
                on(() -> app.tour.start());
                pause(3200);
                shot(app, dir, "tour-01-welcome");
                int[] stops = {1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 16, 17, 22, 23};
                for (int s : stops) {
                    final int k = s;
                    if (s == 16) { on(() -> app.show("instances")); pause(500); on(app::createInstance); pause(700); }
                    if (s == 17) { on(() -> app.dialog.choose(1)); pause(600); }
                    on(() -> app.tour.jump(k));
                    if (s == 6) {   // the tug of war: mid-pull, then just after the switch snaps
                        pause(3000); shot(app, dir, "tour-07-tug");
                        pause(1650); shot(app, dir, "tour-07-snap");
                        pause(1500);
                        continue;
                    }
                    pause(2600);
                    shot(app, dir, "tour-" + String.format("%02d", k + 1));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            System.exit(0);
        }, "shots");
        t.setDaemon(true);
        t.start();
    }

    private static void layout(Container c) {
        c.doLayout();
        for (Component k : c.getComponents()) if (k instanceof Container) layout((Container) k);
    }

    private static void on(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

    private static void pause(long ms) throws InterruptedException { Thread.sleep(ms); }

    private static void shot(final LauncherWindow app, final File dir, final String name) throws Exception {
        on(() -> {
            JRootPane rp = app.frame.getRootPane();
            BufferedImage img = new BufferedImage(rp.getWidth() * 2, rp.getHeight() * 2, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.scale(2, 2);
            rp.paint(g);
            g.dispose();
            try { ImageIO.write(img, "png", new File(dir, name + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
        });
    }
}
