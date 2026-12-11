package com.sunclient.module.mods;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sunclient.SunClient;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.TextSetting;
import com.sunclient.util.OS;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.file.Files;

/**
 * Screenshot Uploader: after F2, the screenshot is copied to your clipboard (as a picture) and chat gets buttons:
 * Open, Folder, Copy, Upload (to Imgur, with your own client ID) and Delete. The buttons run "/sunshot …", which
 * never reaches the server (MixinCoachChat).
 */
public class ScreenshotUploader extends Module {
    public static ScreenshotUploader INSTANCE;

    public final BoolSetting autoCopy = add(new BoolSetting("Copy to clipboard", true));
    public final BoolSetting buttons = add(new BoolSetting("Buttons in chat", true));
    public final BoolSetting autoUpload = add(new BoolSetting("Upload automatically", false));
    public final BoolSetting copyLink = add(new BoolSetting("Copy the link after uploading", true));
    public final TextSetting imgurId = add(new TextSetting("Imgur client ID (for uploads)", ""));

    private long watchUntil;
    private long newest;

    public ScreenshotUploader() {
        super("Screenshot Uploader", "Copies screenshots to the clipboard, with open / upload / delete buttons", Category.MODS, false);
        withId("screenshot_uploader");
        INSTANCE = this;
    }

    private File dir() { return new File(mc.mcDataDir, "screenshots"); }

    @Override
    protected void onEnable() { newest = latest() == null ? System.currentTimeMillis() : latest().lastModified(); }

    private File latest() {
        File[] fs = dir().listFiles();
        if (fs == null) return null;
        File best = null;
        for (File f : fs) if (f.getName().endsWith(".png") && (best == null || f.lastModified() > best.lastModified())) best = f;
        return best;
    }

    @Override
    public void onTick() {
        if (mc.gameSettings == null) return;
        long now = System.currentTimeMillis();
        if (mc.gameSettings.keyBindScreenshot.isKeyDown()) watchUntil = now + 4000;
        if (now > watchUntil || mc.thePlayer == null || mc.thePlayer.ticksExisted % 5 != 0) return;
        File f = latest();
        if (f == null || f.lastModified() <= newest) return;
        newest = f.lastModified();
        watchUntil = 0;
        taken(f);
    }

    private void taken(final File f) {
        if (autoCopy.on()) async(() -> copyImage(f));
        if (buttons.on()) {
            IChatComponent c = new ChatComponentText("§6☀ §7Screenshot ");
            c.appendSibling(button("Open", "open", f, "Open the picture"));
            c.appendSibling(button("Folder", "folder", f, "Open the screenshots folder"));
            c.appendSibling(button("Copy", "copy", f, "Copy the picture"));
            if (!imgurId.get().trim().isEmpty()) c.appendSibling(button("Upload", "upload", f, "Upload to Imgur and copy the link"));
            c.appendSibling(button("Delete", "delete", f, "Delete this screenshot"));
            mc.thePlayer.addChatMessage(c);
        }
        if (autoUpload.on() && !imgurId.get().trim().isEmpty()) upload(f);
    }

    private static IChatComponent button(String label, String action, File f, String hover) {
        ChatComponentText b = new ChatComponentText("[" + label + "] ");
        ChatStyle s = new ChatStyle().setColor(action.equals("delete") ? EnumChatFormatting.RED : EnumChatFormatting.YELLOW);
        s.setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sunshot " + action + " " + f.getName()));
        s.setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText(hover)));
        b.setChatStyle(s);
        return b;
    }

    /** "/sunshot open|folder|copy|upload|delete <file>": true if handled (never sent to the server). */
    public static boolean onSend(String message) {
        if (!message.startsWith("/sunshot ")) return false;
        ScreenshotUploader m = INSTANCE;
        if (m == null) return true;
        String[] p = message.substring(9).split(" ", 2);
        if (p.length < 2 || p[1].contains("/") || p[1].contains("\\") || p[1].contains("..")) return true;
        File f = new File(m.dir(), p[1]);
        if (!f.isFile()) { m.say("§cThat screenshot is gone."); return true; }
        switch (p[0]) {
            case "open": m.async(() -> open(f)); break;
            case "folder": OS.openFolder(m.dir()); break;
            case "copy": m.async(() -> { if (m.copyImage(f)) m.say("§7Copied the picture."); }); break;
            case "upload": m.upload(f); break;
            case "delete": m.say(f.delete() ? "§7Deleted " + f.getName() + "." : "§cCouldn't delete it."); break;
            default: break;
        }
        return true;
    }

    private void say(final String s) {
        mc.addScheduledTask(() -> { if (mc.thePlayer != null) mc.thePlayer.addChatMessage(new ChatComponentText(s)); });
    }

    private void async(Runnable r) {
        Thread t = new Thread(r, "sun-screenshot");
        t.setDaemon(true);
        t.start();
    }

    private static void open(File f) {
        try {
            if (OS.isMac()) new ProcessBuilder("open", f.getAbsolutePath()).start();
            else if (OS.isWindows()) new ProcessBuilder("cmd", "/c", "start", "", f.getAbsolutePath()).start();
            else new ProcessBuilder("xdg-open", f.getAbsolutePath()).start();
        } catch (Exception e) { SunClient.LOG.warn("Couldn't open {}: {}", f, e.toString()); }
    }

    /** Puts the PNG on the clipboard as a picture (AWT is headless in game, so through the system's own tools). */
    private boolean copyImage(File f) {
        try {
            Process p;
            if (OS.isMac()) {
                String path = f.getAbsolutePath().replace("\\", "\\\\").replace("\"", "\\\"");
                p = new ProcessBuilder("osascript", "-e", "set the clipboard to (read (POSIX file \"" + path + "\") as «class PNGf»)").start();
            } else if (OS.isWindows()) {
                String path = f.getAbsolutePath().replace("'", "''");
                p = new ProcessBuilder("powershell", "-NoProfile", "-STA", "-Command",
                        "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; $i=[System.Drawing.Image]::FromFile('" + path + "'); [System.Windows.Forms.Clipboard]::SetImage($i); $i.Dispose()").start();
            } else return false;
            return p.waitFor() == 0;
        } catch (Exception e) {
            SunClient.LOG.warn("Couldn't copy the screenshot: {}", e.toString());
            return false;
        }
    }

    private static void copyText(String s) {
        try {
            Process p = new ProcessBuilder(OS.isWindows() ? new String[]{"clip"} : new String[]{"pbcopy"}).start();
            OutputStream o = p.getOutputStream();
            o.write(s.getBytes("UTF-8"));
            o.close();
            p.waitFor();
        } catch (Exception ignored) {}
    }

    private void upload(final File f) {
        final String id = imgurId.get().trim();
        if (id.isEmpty()) { say("§cAdd your Imgur client ID in Screenshot Uploader's options first."); return; }
        say("§7Uploading " + f.getName() + "...");
        async(() -> {
            try {
                byte[] img = Files.readAllBytes(f.toPath());
                String body = "type=base64&image=" + URLEncoder.encode(java.util.Base64.getEncoder().encodeToString(img), "UTF-8");
                HttpURLConnection c = (HttpURLConnection) new URL("https://api.imgur.com/3/image").openConnection();
                c.setDoOutput(true);
                c.setConnectTimeout(8000);
                c.setReadTimeout(30000);
                c.setRequestProperty("Authorization", "Client-ID " + id);
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                c.getOutputStream().write(body.getBytes("UTF-8"));
                int code = c.getResponseCode();
                if (code != 200) { say("§cUpload failed (HTTP " + code + ")."); return; }
                JsonObject o = new JsonParser().parse(new InputStreamReader(c.getInputStream(), "UTF-8")).getAsJsonObject();
                final String link = o.getAsJsonObject("data").get("link").getAsString();
                if (copyLink.on()) copyText(link);
                mc.addScheduledTask(() -> {
                    if (mc.thePlayer == null) return;
                    ChatComponentText t = new ChatComponentText("§7Uploaded: ");
                    ChatComponentText l = new ChatComponentText(link + (copyLink.on() ? " §8(copied)" : ""));
                    l.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.AQUA).setUnderlined(true)
                            .setChatClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, link)));
                    t.appendSibling(l);
                    mc.thePlayer.addChatMessage(t);
                });
            } catch (Exception e) {
                say("§cUpload failed: " + e.getMessage());
            }
        });
    }
}
