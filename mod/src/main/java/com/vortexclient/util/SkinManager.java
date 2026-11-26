package com.vortexclient.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ImageBufferDownload;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.UUID;

/**
 * The skin shown on the title screen. "Online": looks the username up with Mojang (works when the
 * offline name matches a real account), cached for a day in config/vortex/skins. "Custom file":
 * config/vortex/skin.png (add "-slim" to the name for thin arms). "Default": Steve/Alex for the name.
 */
public final class SkinManager {
    private static ResourceLocation skin;
    private static boolean slim;
    private static String loadedFor = "";
    private static volatile BufferedImage pending;
    private static volatile Boolean pendingSlim;
    private static volatile boolean fetching;
    private static volatile long retryAt;
    private static int tries;
    private static boolean custom;

    /** The account whose skin you wear now (for your share code). */
    public static String wearing() { return "Online".equals(ClientSettings.get().skinSource) ? skinName() : ""; }

    /** True once a real skin (online or file) is loaded, not the Steve / Alex default. */
    public static boolean hasCustom() { update(); return custom; }

    /** Whose skin to show: the launcher's "Skin from" account (-Dsun.skin), else your username. */
    private static String skinName() {
        String locker = ClientSettings.get().skinName;
        if (locker != null && locker.matches("[A-Za-z0-9_]{3,16}")) return locker;
        String n = System.getProperty("sun.skin", "").trim();
        return n.matches("[A-Za-z0-9_]{3,16}") ? n : Minecraft.getMinecraft().getSession().getUsername();
    }

    private SkinManager() {}

    public static ResourceLocation skin() { update(); return skin; }

    public static boolean slim() { update(); return slim; }

    /** Forget the current skin so it's looked up again (after changing the setting). */
    public static void reload() { loadedFor = ""; }

    private static void update() {
        Minecraft mc = Minecraft.getMinecraft();
        String name = skinName();
        String source = ClientSettings.get().skinSource;
        String key = source + ":" + name;

        if (pending != null) {   // finished download: upload on the render thread
            BufferedImage img = pending;
            pending = null;
            use(img, pendingSlim != null && pendingSlim);
        }
        if (key.equals(loadedFor)) {
            // the lookup failed (offline, or Mojang unreachable): try again now and then
            if ("Online".equals(source) && retryAt > 0 && System.currentTimeMillis() > retryAt && !fetching && tries < 12) {
                retryAt = 0;
                fetch(name, new File(ClientSettings.dir(), "skins/" + name.toLowerCase() + ".png"),
                        new File(ClientSettings.dir(), "skins/" + name.toLowerCase() + ".slim"));
            }
            return;
        }
        loadedFor = key;
        custom = false;
        tries = 0;
        retryAt = 0;

        UUID offline = EntityPlayer.getOfflineUUID(name);
        skin = DefaultPlayerSkin.getDefaultSkin(offline);
        slim = "slim".equals(DefaultPlayerSkin.getSkinType(offline));

        if ("Custom file".equals(source)) {
            File dir = ClientSettings.dir();
            File f = new File(dir, "skin.png"), thin = new File(dir, "skin-slim.png");
            File pick = thin.isFile() ? thin : f;
            if (pick.isFile()) {
                try { use(ImageIO.read(pick), pick == thin); } catch (Exception e) { VortexClient.LOG.warn("Bad skin file {}", pick, e); }
            }
        } else if ("Online".equals(source)) {
            File cache = new File(ClientSettings.dir(), "skins/" + name.toLowerCase() + ".png");
            File slimMark = new File(ClientSettings.dir(), "skins/" + name.toLowerCase() + ".slim");
            if (cache.isFile()) {
                try { use(ImageIO.read(cache), slimMark.isFile()); } catch (Exception ignored) {}
            }
            boolean stale = !cache.isFile() || System.currentTimeMillis() - cache.lastModified() > 24L * 3600 * 1000;
            if (stale && !fetching) fetch(name, cache, slimMark);
        }
    }

    private static void use(BufferedImage img, boolean thin) {
        if (img == null) return;
        if (img.getHeight() == 32) img = new ImageBufferDownload().parseUserSkin(img); // legacy 64x32 → 64x64
        DynamicTexture tex = new DynamicTexture(img);
        skin = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("vortex_skin", tex);
        slim = thin;
        custom = true;
    }

    private static void fetch(final String name, final File cache, final File slimMark) {
        fetching = true;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    tries++;
                    JsonObject profile = json("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name);
                    if (profile == null) profile = json("https://api.mojang.com/users/profiles/minecraft/" + name);
                    if (profile == null) return; // no such account: keep the default skin
                    String id = profile.get("id").getAsString();
                    JsonObject session = json("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
                    if (session == null) return;
                    String b64 = session.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
                    String textures = new String(javax.xml.bind.DatatypeConverter.parseBase64Binary(b64), Charset.forName("UTF-8"));
                    JsonObject skinObj = new JsonParser().parse(textures).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
                    if (skinObj == null) return;
                    boolean thin = skinObj.has("metadata") && "slim".equals(skinObj.getAsJsonObject("metadata").get("model").getAsString());
                    BufferedImage img = ImageIO.read(new URL(skinObj.get("url").getAsString()));
                    if (img == null) return;
                    cache.getParentFile().mkdirs();
                    ImageIO.write(img, "png", cache);
                    if (thin) slimMark.createNewFile(); else slimMark.delete();
                    pendingSlim = thin;
                    pending = img;
                } catch (Exception e) {
                    VortexClient.LOG.info("Skin lookup for {} failed (try {}): {}", name, tries, e.toString());
                    retryAt = System.currentTimeMillis() + 20000L * tries;
                } finally {
                    fetching = false;
                }
            }
        }, "Vortex skin lookup");
        t.setDaemon(true);
        t.start();
    }

    private static JsonObject json(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setRequestProperty("User-Agent", "SunClient");
        if (c.getResponseCode() != 200) return null;
        InputStream in = c.getInputStream();
        try {
            return new JsonParser().parse(new InputStreamReader(in, Charset.forName("UTF-8"))).getAsJsonObject();
        } finally {
            in.close();
        }
    }
}
