package com.vortexclient.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Skins of other people (party members, friends): looked up from Mojang by account name in the background, cached
 * in config/vortex/skins for a day. Until one arrives, the default Steve / Alex skin for that name is used.
 */
public final class Skins {
    private Skins() {}

    public static final class Entry {
        public ResourceLocation texture;
        public boolean slim, real;
        volatile BufferedImage pending;
        volatile boolean pendingSlim, fetching;
        long retryAt;
        int tries;
    }

    private static final Map<String, Entry> CACHE = new HashMap<String, Entry>();

    /** The skin for an account name (never null). Call on the render thread. */
    public static Entry get(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_]{3,16}")) name = "Steve";
        String key = name.toLowerCase();
        Entry e = CACHE.get(key);
        if (e == null) {
            e = new Entry();
            UUID offline = EntityPlayer.getOfflineUUID(name);
            e.texture = DefaultPlayerSkin.getDefaultSkin(offline);
            e.slim = "slim".equals(DefaultPlayerSkin.getSkinType(offline));
            CACHE.put(key, e);
            File png = new File(ClientSettings.dir(), "skins/" + key + ".png"), thin = new File(ClientSettings.dir(), "skins/" + key + ".slim");
            if (png.isFile()) {
                try { use(e, ImageIO.read(png), thin.isFile(), key); } catch (Exception ignored) {}
            }
            if (!png.isFile() || System.currentTimeMillis() - png.lastModified() > 24L * 3600 * 1000) fetch(e, name, png, thin);
        }
        if (e.pending != null) { BufferedImage img = e.pending; e.pending = null; use(e, img, e.pendingSlim, key); }
        if (!e.real && !e.fetching && e.retryAt > 0 && System.currentTimeMillis() > e.retryAt && e.tries < 8) {
            e.retryAt = 0;
            fetch(e, name, new File(ClientSettings.dir(), "skins/" + key + ".png"), new File(ClientSettings.dir(), "skins/" + key + ".slim"));
        }
        return e;
    }

    private static void use(Entry e, BufferedImage img, boolean slim, String key) {
        if (img == null) return;
        if (img.getHeight() == 32) img = new ImageBufferDownload().parseUserSkin(img);
        e.texture = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("sun_skin_" + key, new DynamicTexture(img));
        e.slim = slim;
        e.real = true;
    }

    private static void fetch(final Entry e, final String name, final File png, final File thin) {
        e.fetching = true;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    e.tries++;
                    JsonObject profile = json("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name);
                    if (profile == null) profile = json("https://api.mojang.com/users/profiles/minecraft/" + name);
                    if (profile == null) return;
                    JsonObject session = json("https://sessionserver.mojang.com/session/minecraft/profile/" + profile.get("id").getAsString());
                    if (session == null) { e.retryAt = System.currentTimeMillis() + 30000L * e.tries; return; }
                    String b64 = session.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
                    String textures = new String(javax.xml.bind.DatatypeConverter.parseBase64Binary(b64), Charset.forName("UTF-8"));
                    JsonObject skin = new JsonParser().parse(textures).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
                    if (skin == null) return;
                    boolean slim = skin.has("metadata") && "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());
                    BufferedImage img = ImageIO.read(new URL(skin.get("url").getAsString()));
                    if (img == null) return;
                    png.getParentFile().mkdirs();
                    ImageIO.write(img, "png", png);
                    if (slim) thin.createNewFile(); else thin.delete();
                    e.pendingSlim = slim;
                    e.pending = img;
                } catch (Exception ex) {
                    e.retryAt = System.currentTimeMillis() + 30000L * e.tries;
                } finally {
                    e.fetching = false;
                }
            }
        }, "Sun skin " + name);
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
        try { return new JsonParser().parse(new InputStreamReader(in, Charset.forName("UTF-8"))).getAsJsonObject(); }
        finally { in.close(); }
    }
}
