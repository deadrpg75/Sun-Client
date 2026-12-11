package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.ActionSetting;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Sticky notes: every line of config/sun/notes.txt is shown on screen. Edit the file with "Open notes"; the HUD
 * picks up changes as soon as the file is saved.
 */
public class StickyNotesHud extends TextHud {
    private final NumberSetting maxLines = add(new NumberSetting("Max lines", 8, 1, 20, 1, ""));
    private final BoolSetting bullets = add(new BoolSetting("Bullet points", false));
    private final BoolSetting colorCodes = add(new BoolSetting("Allow & color codes", true));
    private final ActionSetting open = add(new ActionSetting("Notes file", "Open", new Runnable() {
        public void run() { openNotes(); }
    }));

    private List<String> cache = Collections.emptyList();
    private long cachedStamp = -1;

    public StickyNotesHud() { super("Sticky Notes", "Your own on-screen notes, from config/sun/notes.txt", false, 0.005f, 0.80f); }

    private static File file() { return new File(Minecraft.getMinecraft().mcDataDir, "config/sun/notes.txt"); }

    private void openNotes() {
        File f = file();
        try {
            f.getParentFile().mkdirs();
            if (!f.exists()) {
                Writer w = new FileWriter(f);
                try { w.write("Write one note per line.\n"); } finally { w.close(); }
            }
            String path = f.getAbsolutePath();
            String[] cmd = com.sunclient.util.OS.isMac() ? new String[]{"open", "-t", path}
                    : com.sunclient.util.OS.isWindows() ? new String[]{"notepad.exe", path}
                    : new String[]{"xdg-open", path};
            new ProcessBuilder(cmd).start();
        } catch (Exception e) {
            com.sunclient.util.OS.openFolder(f.getParentFile());
        }
        cachedStamp = -1;
    }

    private boolean lastBullets, lastCodes;

    private List<String> notes() {
        File f = file();
        long stamp = f.lastModified();
        if (lastBullets != bullets.on() || lastCodes != colorCodes.on()) { cachedStamp = -1; lastBullets = bullets.on(); lastCodes = colorCodes.on(); }
        if (stamp == cachedStamp) return cache;
        List<String> out = new ArrayList<String>();
        if (f.isFile()) {
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
                try {
                    String line;
                    while ((line = r.readLine()) != null && out.size() < maxLines.getInt()) {
                        if (!line.trim().isEmpty()) {
                            String t = line.replaceAll("\u00a7.", "");
                            if (colorCodes.on()) t = t.replaceAll("&([0-9a-fk-orA-FK-OR])", "\u00a7$1") + "\u00a7r";
                            out.add(bullets.on() ? "\u2022 " + t : t);
                        }
                    }
                } finally { r.close(); }
            } catch (Exception ignored) {
                out.clear();
            }
        }
        cache = out;
        cachedStamp = stamp;
        return cache;
    }

    @Override
    protected List<String> lines(boolean editing) {
        if (editing && notes().isEmpty()) return Collections.singletonList("Your note");
        return notes();
    }
}
