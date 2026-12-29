package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** One instance: its mods, resource packs and settings. */
final class InstancePage extends JPanel {
    private static final int[] MEMORY = {0, 2048, 3072, 4096, 6144, 8192};
    private static final String[] MEMORY_LABELS = {"Launcher default", "2 GB", "3 GB", "4 GB", "6 GB", "8 GB"};

    private final LauncherWindow app;
    private final Ui.ScrollCol content = new Ui.ScrollCol(0, 40, 64, 56, 64);
    private final List<Ui.Button> playButtons = new ArrayList<Ui.Button>();
    private int tab;
    private boolean curse;
    /** What each content tab holds (Settings has none). */
    private static final Modrinth.Kind[] KINDS = {Modrinth.Kind.MOD, Modrinth.Kind.RESOURCEPACK, Modrinth.Kind.SHADER, Modrinth.Kind.WORLD, Modrinth.Kind.DATAPACK, null};

    private File folder(Instance in) {
        switch (tab) {
            case 0: return in.mods();
            case 1: return in.resourcePacks();
            case 2: return in.shaderPacks();
            case 3: return in.saves();
            default: return in.dir;
        }
    }

    InstancePage(LauncherWindow app) {
        super(new BorderLayout());
        this.app = app;
        setOpaque(false);
        add(Ui.scroll(content), BorderLayout.CENTER);
    }

    void refreshPlay() {
        for (Ui.Button b : playButtons) {
            b.setText(app.playLabel());
            b.setEnabled(!app.launching && !app.running && app.updateText == null);
        }
    }

    void rebuild() {
        final Instance in = app.selected();
        content.removeAll();
        playButtons.clear();
        if (in == null) return;

        JComponent back = Ui.natural(Ui.eyebrow("All instances", Icons.ARROW_LEFT.size(13).tint(Ui.TEXT_2)));
        back.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        back.addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { app.show("home"); } });
        content.add(back);
        content.add(Ui.gap(12));
        Ui.Row head = new Ui.Row(16);
        final JComponent icon = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = Ui.smooth(g);
                QuickPlayDialog.drawImg(g2, InstanceIcons.of(in, Ui.px(this, 56), this), 0, 2, 56);
                g2.dispose();
            }
        };
        icon.setPreferredSize(new Dimension(58, 60));
        icon.setToolTipText("Change the icon");
        icon.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        icon.addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { QuickPlayDialog.icon(app, in, app::refresh); } });
        head.add(icon);
        head.add(Ui.displayLabel(in.name, Ui.LIGHT_W, 44f, Ui.TEXT));
        content.add(Ui.natural(head));
        content.add(Ui.gap(6));
        int packs = in.resourcePackFiles().size();
        String line = in.game().label() + "   ·   " + in.modCount() + " mods   ·   " + packs + " resource pack" + (packs == 1 ? "" : "s");
        if (!in.packProjectId.isEmpty()) line += "   ·   Modpack " + in.packVersion;
        Ui.Row about = new Ui.Row(10);
        about.add(Ui.label(line, Ui.REGULAR, 15f, Ui.MUTED));
        Ui.Button look = new Ui.Button("Change icon", Icons.IMAGE.size(13), Ui.Button.GHOST, 30, () -> QuickPlayDialog.icon(app, in, app::refresh));
        about.add(look);
        Ui.Button desk = new Ui.Button("Add to desktop", Icons.PLUS.size(13), Ui.Button.GHOST, 30, () -> Shortcuts.add(app, in));
        desk.setToolTipText("A desktop icon that opens this instance straight away");
        about.add(desk);
        content.add(Ui.natural(about));
        content.add(Ui.gap(22));

        Ui.Row actions = new Ui.Row(10);
        Ui.Button play = new Ui.Button(app.playLabel(), Icons.PLAY.size(13), Ui.Button.PRIMARY, 38, new Runnable() { public void run() { app.play(); } });
        play.setPreferredSize(new Dimension(130, 38));
        playButtons.add(play);
        actions.add(play);
        // the instance's game folder (mods, config, saves, screenshots…), for adding your own files
        Ui.Button game = new Ui.Button("", Icons.FOLDER.size(16), Ui.Button.SECONDARY, 38, new Runnable() { public void run() { app.openFolder(in.dir); } });
        game.setToolTipText("Open the game folder: mods, config, saves, screenshots…");
        actions.add(game);
        if (tab < KINDS.length && KINDS[tab] != null && KINDS[tab].unavailable(curse) == null) {
            final Modrinth.Kind kind = KINDS[tab];
            actions.add(new Ui.Button("Add from " + (curse ? "CurseForge" : "Modrinth"), Icons.COMPASS.size(15), Ui.Button.SECONDARY, 38, new Runnable() {
                public void run() {
                    app.browse.browseFor(in, kind, curse);
                    app.show("browse");
                }
            }));
        }
        // Modrinth / CurseForge: where "Add from" looks
        actions.add(new Segmented(new String[]{"Modrinth", "CurseForge"}, curse ? 1 : 0, new IntConsumer() {
            public void accept(int i) { curse = i == 1; javax.swing.Timer t = new javax.swing.Timer(260, e -> rebuild()); t.setRepeats(false); t.start(); }
        }));
        if (tab <= 2) actions.add(new Ui.Button("Add file", Icons.PLUS.size(15), Ui.Button.SECONDARY, 38, new Runnable() { public void run() { addFile(in); } }));
        actions.add(new Ui.Button("Open folder", Icons.FOLDER.size(15), Ui.Button.GHOST, 38, new Runnable() { public void run() { app.openFolder(folder(in)); } }));
        content.add(Ui.natural(actions));
        refreshPlay();
        content.add(Ui.gap(30));

        content.add(new Ui.Tabs(new String[]{"Mods", "Resource Packs", "Shaders", "Maps", "Data Packs", "Settings"}, tab, new IntConsumer() {
            public void accept(int i) { tab = i; rebuild(); }
        }));
        content.add(Ui.gap(8));
        if (tab == 0) mods(in);
        else if (tab == 1) packs(in);
        else if (tab == 2) shaders(in);
        else if (tab == 3) maps(in);
        else if (tab == 4) content.add(Widgets.empty(Modrinth.Kind.DATAPACK.unavailable(curse)));
        else settings(in);
        content.revalidate();
        content.repaint();
    }

    // ------------------------------------------------------------------ mods

    private void mods(final Instance in) {
        content.add(new Widgets.FileRow("Sun Client", "Bundled with the launcher  ·  HUD, Solar Mods, Afterglow, Solar Flare", null, true,
                in.includeSun, new Consumer<Boolean>() {
            public void accept(Boolean on) {
                in.includeSun = on;
                in.save();
                app.refresh();
            }
        }, null));
        if (in.modern() && Addons.iris(in.mods()) == null) {
            Ui.Row hint = new Ui.Row(14);
            hint.setBorder(BorderFactory.createEmptyBorder(14, 12, 14, 12));
            hint.add(Ui.flex(Ui.label("Want shaders? Iris runs them on top of Sodium. It costs FPS while a shader pack is on, nothing while it's off.", Ui.REGULAR, 13f, Ui.MUTED)));
            hint.add(new Ui.Button("Install Iris", Icons.PLUS.size(14), Ui.Button.SECONDARY, 34, new Runnable() { public void run() { app.installIris(in); } }));
            content.add(hint);
            content.add(Ui.rule());
        }
        if (!in.modern() && !in.legacyFabric() && Addons.optifine(in.mods()) == null) {   // OptiFine is a Forge mod
            Ui.Row hint = new Ui.Row(14);
            hint.setBorder(BorderFactory.createEmptyBorder(14, 12, 14, 12));
            hint.add(Ui.flex(Ui.label("OptiFine is the biggest FPS boost for 1.8.9. Install opens its official download page and adds it here as soon as the download finishes.", Ui.REGULAR, 13f, Ui.MUTED)));
            hint.add(new Ui.Button("Install OptiFine", Icons.PLUS.size(14), Ui.Button.SECONDARY, 34, new Runnable() { public void run() { app.installOptifine(in); } }));
            content.add(hint);
            content.add(Ui.rule());
        }
        List<File> files = in.modFiles();
        for (File f : files) content.add(fileRow(in, f, "mod"));
        if (files.isEmpty()) content.add(Widgets.empty("No other mods yet. Add some from Modrinth or drop jars in with Add file."));
    }

    private void packs(Instance in) {
        List<File> files = in.resourcePackFiles();
        for (File f : files) content.add(fileRow(in, f, "pack"));
        if (files.isEmpty()) content.add(Widgets.empty("No resource packs yet. Find one on Modrinth or add a .zip."));
        else content.add(Widgets.empty("Turn packs on in game under Options → Resource Packs. Switching one off here hides it from that list."));
    }

    private void shaders(Instance in) {
        List<File> files = in.shaderFiles();
        for (File f : files) content.add(fileRow(in, f, "shader"));
        if (in.modern() && Addons.iris(in.mods()) == null)
            content.add(Widgets.empty("Shaders need Iris on 1.21.11. Install it from the Mods tab (one click), then pick a pack in game: Options → Video Settings → Shader Packs."));
        else if (in.modern() && files.isEmpty()) content.add(Widgets.empty("No shader packs yet. Complementary Reimagined, BSL or MakeUp Ultra Fast (the light one) are good picks on Modrinth."));
        else if (in.modern()) content.add(Widgets.empty("Pick one in game: Options → Video Settings → Shader Packs. Shaders cost a lot of FPS."));
        else if (Addons.optifine(in.mods()) == null)
            content.add(Widgets.empty("Shaders need OptiFine on 1.8.9. Install it from the Mods tab, then pick a pack in game: Options → Video Settings → Shaders."));
        else if (files.isEmpty()) content.add(Widgets.empty("No shader packs yet. Find one on Modrinth or CurseForge, or add a .zip."));
        else content.add(Widgets.empty("Pick one in game: Options → Video Settings → Shaders. Shaders cost a lot of FPS."));
    }

    private void maps(Instance in) {
        List<File> worlds = in.worlds();
        for (final File f : worlds) content.add(((Widgets.FileRow) fileRow(in, f, "map"))
                .with(new Ui.Button("Add to desktop", null, Ui.Button.GHOST, 30, () -> Shortcuts.addWorld(app, in, f))));
        if (worlds.isEmpty()) content.add(Widgets.empty(curse ? "No maps or worlds yet. Add one from CurseForge, or a world folder in Open folder."
                : "No maps or worlds yet. Modrinth has no maps: switch to CurseForge above to find " + in.version + " maps."));
    }

    private JComponent fileRow(final Instance in, final File f, String what) {
        Instance.Content c = in.byFile(in.relative(f));
        String name = f.getName();
        if (name.endsWith(".disabled")) name = name.substring(0, name.length() - 9);
        String title = c != null && c.title != null ? c.title : name.replaceAll("\\.(jar|zip)$", "");
        String sub = c != null
                ? (c.versionName != null ? c.versionName + "  ·  " : "") + "Modrinth  ·  " + name
                : (f.isDirectory() ? "Folder" : "Local file") + "  ·  " + name;
        final boolean directory = f.isDirectory();
        return new Widgets.FileRow(title, sub, c == null ? null : c.iconUrl, false, !Instance.isDisabled(f),
                directory ? null : new Consumer<Boolean>() {
                    public void accept(Boolean on) {
                        try { in.setEnabled(f, on); } catch (IOException e) { app.log.line("ERROR: " + e.getMessage()); }
                        app.refresh();
                    }
                },
                new Runnable() {
                    public void run() {
                        if (!Dialogs.confirm(app.frame, "Remove " + f.getName() + "?", "It will be moved to the " + Platform.trashName() + ".", "Move to the " + Platform.trashName() + "")) return;
                        try {
                            Platform.moveToTrash(f);
                            Instance.Content rec = in.byFile(in.relative(f));
                            if (rec != null) { in.content.remove(rec.projectId); in.save(); }
                            app.log.line("Moved " + f.getName() + " to the " + Platform.trashName() + ".");
                        } catch (IOException e) {
                            app.log.line("ERROR: " + e.getMessage());
                        }
                        app.refresh();
                    }
                });
    }

    private void addFile(Instance in) {
        FileDialog fd = new FileDialog(app.frame, tab == 1 ? "Add resource pack (.zip)" : tab == 2 ? "Add shader pack (.zip)" : "Add mod (.jar)", FileDialog.LOAD);
        fd.setMultipleMode(true);
        fd.setVisible(true);
        File[] chosen = fd.getFiles();
        if (chosen == null) return;
        for (File f : chosen) {
            String n = f.getName().toLowerCase();
            File dir = n.endsWith(".zip") ? (tab == 2 ? in.shaderPacks() : in.resourcePacks()) : n.endsWith(".jar") ? in.mods() : null;
            if (dir == null) { app.log.line("Skipped " + f.getName() + ": only .jar mods and .zip resource packs."); continue; }
            try {
                dir.mkdirs();
                InputStream is = new FileInputStream(f);
                OutputStream os = new FileOutputStream(new File(dir, f.getName()));
                try { Http.copy(is, os); } finally { is.close(); os.close(); }
                app.log.line("Added " + f.getName() + " to " + in.name + ".");
            } catch (IOException e) {
                app.log.line("ERROR: " + e.getMessage());
            }
        }
        app.refresh();
    }

    // ------------------------------------------------------------------ settings

    /** "Copy settings to / from": Minecraft options, key binds and Solar settings between instances of one version. */
    private void copyRows(final Instance in) {
        final java.util.List<Instance> others = new java.util.ArrayList<Instance>();
        for (Instance o : app.instances.of(in.game())) if (o != in) others.add(o);
        if (others.isEmpty()) return;
        final String[] toNames = new String[others.size() + 1];
        toNames[0] = "All other " + in.version + " instances";
        for (int i = 0; i < others.size(); i++) toNames[i + 1] = others.get(i).name;
        final int[] to = {0}, from = {0};
        Ui.Select toSel = new Ui.Select(null, toNames, 0, i -> to[0] = i);
        toSel.setPreferredSize(new Dimension(240, 36));
        Ui.Row r1 = new Ui.Row(8);
        r1.add(toSel);
        r1.add(new Ui.Button("Copy", Icons.ARROW_RIGHT.size(13), Ui.Button.SECONDARY, 34, () -> {
            java.util.List<Instance> targets = to[0] == 0 ? others : java.util.Collections.singletonList(others.get(to[0] - 1));
            String who = to[0] == 0 ? targets.size() + " instances" : targets.get(0).name;
            if (!Dialogs.confirm(app.frame, "Copy settings to " + who + "?", "Video, controls, key binds, sound and Solar settings from "
                    + in.name + " replace theirs. Worlds, mods and packs stay as they are.", "Copy")) return;
            int files = 0;
            for (Instance t : targets) files += SettingsSync.copySettings(app.paths, app.settings, in, t);
            app.setStatus("Copied " + in.name + "'s settings to " + who + " (" + files + " files)", Ui.ACCENT);
        }));
        content.add(SettingsPage.row("Copy settings to", "Share this instance's Minecraft and Solar settings with other " + in.version + " instances.", r1));
        String[] fromNames = new String[others.size()];
        for (int i = 0; i < others.size(); i++) fromNames[i] = others.get(i).name;
        Ui.Select fromSel = new Ui.Select(null, fromNames, 0, i -> from[0] = i);
        fromSel.setPreferredSize(new Dimension(240, 36));
        Ui.Row r2 = new Ui.Row(8);
        r2.add(fromSel);
        r2.add(new Ui.Button("Copy here", Icons.ARROW_LEFT.size(13), Ui.Button.SECONDARY, 34, () -> {
            Instance src = others.get(from[0]);
            if (!Dialogs.confirm(app.frame, "Use " + src.name + "'s settings?", "Video, controls, key binds, sound and Solar settings from "
                    + src.name + " replace " + in.name + "'s.", "Copy")) return;
            int files = SettingsSync.copySettings(app.paths, app.settings, src, in);
            app.setStatus("Copied " + src.name + "'s settings into " + in.name + " (" + files + " files)", Ui.ACCENT);
        }));
        content.add(SettingsPage.row("Copy settings from", "Take another " + in.version + " instance's settings.", r2));
    }

    /** One file (.sunprofile) with this instance's settings, Solar presets and mod list, to move to another computer. */
    private void profileRows(final Instance in) {
        Ui.Row r = new Ui.Row(8);
        r.add(new Ui.Button("Export", Icons.ARROW_RIGHT.size(13), Ui.Button.SECONDARY, 34, new Runnable() {
            public void run() {
                java.awt.FileDialog fd = new java.awt.FileDialog(app.frame, "Export profile", java.awt.FileDialog.SAVE);
                fd.setFile(in.name + "." + ProfileBundle.EXT);
                fd.setVisible(true);
                if (fd.getFile() == null) return;
                String n = fd.getFile().endsWith("." + ProfileBundle.EXT) ? fd.getFile() : fd.getFile() + "." + ProfileBundle.EXT;
                File out = new File(fd.getDirectory(), n);
                try {
                    int files = ProfileBundle.export(in, out);
                    app.setStatus("Exported " + in.name + " (" + files + " files) to " + out.getName(), Ui.ACCENT);
                } catch (IOException e) {
                    out.delete();
                    app.setStatus("Export failed: " + e.getMessage(), new java.awt.Color(0xD9, 0x4F, 0x4F));
                }
            }
        }));
        r.add(new Ui.Button("Import", Icons.ARROW_LEFT.size(13), Ui.Button.SECONDARY, 34, new Runnable() {
            public void run() {
                java.awt.FileDialog fd = new java.awt.FileDialog(app.frame, "Import profile", java.awt.FileDialog.LOAD);
                fd.setFilenameFilter(new java.io.FilenameFilter() {
                    public boolean accept(File d, String name) { return name.endsWith("." + ProfileBundle.EXT); }
                });
                fd.setVisible(true);
                if (fd.getFile() == null) return;
                final File zip = new File(fd.getDirectory(), fd.getFile());
                try {
                    java.util.Map<String, Object> m = ProfileBundle.readManifest(zip);
                    String game = Json.str(m.get("game"));
                    if (game == null || !game.equals(in.version)) {
                        app.setStatus("This profile is for Minecraft " + game + ". " + in.name + " is " + in.version + ".", new java.awt.Color(0xD9, 0x4F, 0x4F));
                        return;
                    }
                } catch (IOException e) {
                    app.setStatus("Import failed: " + e.getMessage(), new java.awt.Color(0xD9, 0x4F, 0x4F));
                    return;
                }
                if (!Dialogs.confirm(app.frame, "Import into " + in.name + "?", "Settings, Solar presets and HUD positions in " + in.name
                        + " are replaced by the profile's. Worlds, mods and packs stay as they are.", "Import")) return;
                try {
                    ProfileBundle.Result res = ProfileBundle.importInto(zip, in, app.paths, app.settings);
                    String mods = res.mods.isEmpty() ? "" : " The profile's mod list has " + res.mods.size() + " mods; install them from Browse if you need them.";
                    app.setStatus("Imported " + (res.name == null ? zip.getName() : res.name) + " into " + in.name + " (" + res.written + " files)." + mods, Ui.ACCENT);
                    app.refresh();
                } catch (IOException e) {
                    app.setStatus("Import failed: " + e.getMessage(), new java.awt.Color(0xD9, 0x4F, 0x4F));
                }
            }
        }));
        content.add(SettingsPage.row("Profile", "Export this instance's settings, Solar presets and HUD positions as one file, or import one from another computer.", r));
    }

    private void settings(final Instance in) {
        content.add(Ui.gap(10));
        final Ui.Field name = new Ui.Field(in.name, "Instance name", null);
        name.setPreferredSize(new Dimension(260, 36));
        Runnable rename = new Runnable() {
            public void run() {
                String n = name.getText().trim();
                if (n.isEmpty() || n.equals(in.name)) return;
                in.name = n;
                in.save();
                app.refresh();
            }
        };
        final Runnable fr = rename;
        name.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { fr.run(); } });
        name.addFocusListener(new FocusAdapter() { @Override public void focusLost(FocusEvent e) { fr.run(); } });
        content.add(SettingsPage.row("Name", "Shown in the sidebar and on Home.", name));

        if (in.game().plain() && GameVersion.fabricSupported(in.version)) {
            Segmented pl = new Segmented(new String[]{"Vanilla", "Fabric"}, in.game().plainFabric ? 1 : 0, new IntConsumer() {
                public void accept(int i) {
                    in.loader = i == 1 ? Instance.LOADER_FABRIC : Instance.LOADER_FORGE;
                    if (i == 1) in.setupPending = true;          // Fabric Loader + Fabric API download now
                    in.save();
                    app.setStatus("Next Play starts " + in.name + (i == 1 ? " with Fabric Loader." : " as plain Minecraft."), Ui.ACCENT);
                    if (i == 1) app.finishDefaultSetup();
                    app.refresh();
                }
            });
            pl.setPreferredSize(new Dimension(240, 36));
            content.add(SettingsPage.row("Mod loader", "Fabric loads Fabric mods from Browse. Vanilla ignores the mods folder.", pl));
        }
        if (!in.modern()) {
            Segmented loader = new Segmented(new String[]{"Forge", "Legacy Fabric · Best FPS"}, in.legacyFabric() ? 1 : 0, new IntConsumer() {
                public void accept(int i) {
                    in.loader = i == 1 ? Instance.LOADER_LEGACY_FABRIC : Instance.LOADER_FORGE;
                    in.save();
                    new Thread(new Runnable() { public void run() {   // mods for the other loader step aside right away
                        LoaderMods.sort(in, new Installer.Log() { public void line(String l) {} });
                    } }, "Loader switch").start();
                    app.setStatus("Next Play starts " + in.name + " on " + (i == 1 ? "Legacy Fabric, the best for FPS" : "Forge") + ".", Ui.ACCENT);
                }
            });
            loader.setPreferredSize(new Dimension(384, 36));
            content.add(SettingsPage.row("Mod loader", "Legacy Fabric is the best for FPS (the default). Forge only if you need Forge mods. "
                    + "Mods for the other loader are set aside and come back when you switch; OptiFine works on both.", loader));
        }


        int sel = 0;
        for (int i = 0; i < MEMORY.length; i++) if (MEMORY[i] == in.memoryMb) sel = i;
        Ui.Select mem = new Ui.Select(null, MEMORY_LABELS, sel, new IntConsumer() {
            public void accept(int i) { in.memoryMb = MEMORY[i]; in.save(); }
        });
        mem.setPreferredSize(new Dimension(200, 36));
        content.add(SettingsPage.row("Memory", "RAM for this instance. Big modpacks may want more.", mem));

        if (!in.modern()) content.add(SettingsPage.row("Find my best settings", "Tries video, OptiFine and Solar settings one at a time on this computer "
                + "and keeps the fastest. Takes about four minutes; the game opens and closes by itself.",
                new Ui.Button("Find", null, Ui.Button.SECONDARY, 34, new Runnable() { public void run() { app.findBestSettings(in); } })));
        if (!in.modern()) content.add(SettingsPage.row("Test all mods", "Turns every Solar mod on by itself in a test world and shows the FPS "
                + "each one costs on this computer, and any errors. About ten minutes; your settings are put back after.",
                new Ui.Button("Test", null, Ui.Button.SECONDARY, 34, new Runnable() { public void run() { app.testAllMods(in); } })));

        if (!in.game().vanilla()) {
            content.add(SettingsPage.row("Update mods", "Gets the newest version of every mod for " + in.version + ". This also happens by itself before Play.",
                    new Ui.Button("Update now", null, Ui.Button.SECONDARY, 34, () -> app.updateMods(in))));
            final Ui.Button[] move = {null};
            move[0] = new Ui.Button("Choose version", null, Ui.Button.SECONDARY, 34, () -> new Thread(() -> {
                try {
                    final java.util.List<VersionManifest.Entry> all = VersionManifest.releases(app.paths), fit = new java.util.ArrayList<VersionManifest.Entry>();
                    for (VersionManifest.Entry e : all) if (!e.id.equals(in.version) && (GameVersion.of(e.id).solar() || GameVersion.fabricSupported(e.id))) fit.add(e);
                    SwingUtilities.invokeLater(() -> Widgets.minecraftVersionMenu(move[0], fit, in.version, id -> app.moveMods(in, id)));
                } catch (IOException e) {
                    SwingUtilities.invokeLater(() -> app.setStatus("Couldn't load the version list: " + e.getMessage(), Ui.RED));
                }
            }, "Version list").start());
            content.add(SettingsPage.row("Take mods to another version", "Makes a copy of this instance on another Minecraft version and downloads "
                    + "every mod again in the version made for it.", move[0]));
        }
        copyRows(in);
        profileRows(in);

        content.add(SettingsPage.row("Folder", in.dir.getAbsolutePath(), new Ui.Button("Open", Icons.FOLDER.size(15), Ui.Button.SECONDARY, 34,
                new Runnable() { public void run() { app.openFolder(in.dir); } })));

        Ui.Button delete = new Ui.Button("Delete instance", Icons.TRASH.size(15), Ui.Button.DANGER, 34, new Runnable() {
            public void run() {
                if (app.instances.all().size() <= 1) {
                    app.setStatus("Keep at least one instance.", Ui.RED);
                    return;
                }
                if (!Dialogs.confirm(app.frame, "Delete " + in.name + "?",
                        "The whole instance folder (mods, worlds, settings) moves to the " + Platform.trashName() + ", so you can still restore it.", "Delete")) return;
                try {
                    app.instances.delete(in);
                    app.log.line("Moved instance " + in.name + " to the " + Platform.trashName() + ".");
                    if (app.settings.selectedFor.containsValue(in.id)) app.settings.selectedFor.values().remove(in.id);
                    Instance next = app.instanceFor(in.game());
                    if (next == null) next = app.instances.all().get(0);
                    app.settings.selectedInstance = next.id;
                    app.settings.gameVersion = next.version;
                    app.settings.save();
                    tab = 0;
                    app.refresh();
                    app.show("home");
                } catch (IOException e) {
                    app.setStatus(e.getMessage(), Ui.RED);
                }
            }
        });
        content.add(SettingsPage.row("Delete", "Moves the instance folder to the " + Platform.trashName() + ".", delete));
    }
}
