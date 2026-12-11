package com.sunclient.module.mods;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sunclient.SunClient;
import com.sunclient.event.EventBus;
import com.sunclient.event.RenderLivingEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tier Tagger: players' PvP tiers from a public tier list (MCTiers, SubTiers or PvPTiers) next to their name tag
 * and in the tab list, e.g. "HT3" (high tier 3) for Sword. Looked up by the player's UUID, so it only works on
 * online-mode servers (offline servers give made-up UUIDs). Lookups run in the background, at most two at a time,
 * and are remembered for 30 minutes.
 */
public class TierTagger extends Module {
    public static TierTagger INSTANCE;

    public final ModeSetting source = add(new ModeSetting("Tier list", "MCTiers", "SubTiers", "PvPTiers"));
    public final ModeSetting mode = add(new ModeSetting("Game mode", "Highest", "Sword", "Axe", "Vanilla", "Pot", "Neth Pot",
            "SMP", "UHC", "Mace"));
    public final BoolSetting nameTags = add(new BoolSetting("Show on name tags", true));
    public final BoolSetting tabList = add(new BoolSetting("Show in tab list", true));
    public final BoolSetting showMode = add(new BoolSetting("Show game mode", false));
    public final BoolSetting retired = add(new BoolSetting("Show retired tiers", true));
    public final BoolSetting tierColors = add(new BoolSetting("Color by tier", true));
    public final NumberSetting distance = add(new NumberSetting("Name tag distance", 32, 8, 64, 4, " blocks"));
    public final BoolSetting yourself = add(new BoolSetting("Show your own tier", true));

    /** One tier: number 1-5, high/low, retired; mode = the list's key ("sword"). */
    public static final class Tier {
        final String mode; final int tier; final boolean high, retired;
        Tier(String mode, int tier, boolean high, boolean retired) { this.mode = mode; this.tier = tier; this.high = high; this.retired = retired; }
    }

    private static final class Entry {
        final Map<String, Tier> tiers; final long at;
        Entry(Map<String, Tier> tiers, long at) { this.tiers = tiers; this.at = at; }
    }

    private final Map<String, Entry> cache = new ConcurrentHashMap<String, Entry>();
    private final Map<String, Boolean> pending = new ConcurrentHashMap<String, Boolean>();
    private final ExecutorService pool = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "sun-tiers");
        t.setDaemon(true);
        return t;
    });

    public TierTagger() {
        super("Tier Tagger", "PvP tiers (MCTiers, SubTiers, PvPTiers) next to names and in the tab list", Category.MODS, false);
        withId("tier_tagger");
        INSTANCE = this;
        EventBus.register(this);
    }

    private static String modeKey(String m) {
        switch (m) {
            case "Neth Pot": return "nethop";
            case "Highest": return null;
            default: return m.toLowerCase(java.util.Locale.ROOT);
        }
    }

    private String api() {
        if (source.is("SubTiers")) return "https://subtiers.net/api/profile/";
        if (source.is("PvPTiers")) return "https://pvptiers.com/api/profile/";
        return "https://mctiers.com/api/profile/";
    }

    /** The tier to show for this player, or null (unknown, still loading, unranked, offline server). */
    public Tier tierOf(UUID id) {
        if (id == null || id.version() != 4) return null;          // offline-mode UUIDs are version 3
        String key = source.get() + ":" + id;
        Entry e = cache.get(key);
        long now = System.currentTimeMillis();
        if (e == null || now - e.at > 30 * 60_000L) {
            if (pending.putIfAbsent(key, Boolean.TRUE) == null) {
                final String url = api() + id.toString().replace("-", "");
                pool.submit(() -> {
                    try { cache.put(key, new Entry(fetch(url), System.currentTimeMillis())); }
                    catch (Exception x) {
                        SunClient.LOG.debug("Tier lookup failed: {}", x.toString());
                        cache.put(key, new Entry(new java.util.HashMap<String, Tier>(), System.currentTimeMillis() - 25 * 60_000L));   // retry in 5 min
                    } finally { pending.remove(key); }
                });
            }
            if (e == null) return null;
        }
        String want = modeKey(mode.get());
        Tier best = null;
        for (Tier t : e.tiers.values()) {
            if (t.retired && !retired.on()) continue;
            if (want != null && !want.equals(t.mode)) continue;
            if (best == null || rank(t) < rank(best)) best = t;
        }
        return best;
    }

    private static int rank(Tier t) { return t.tier * 2 + (t.high ? 0 : 1) + (t.retired ? 20 : 0); }

    private static Map<String, Tier> fetch(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "SunClient");
        Map<String, Tier> out = new java.util.HashMap<String, Tier>();
        int code = c.getResponseCode();
        if (code == 404) return out;                                 // not ranked
        if (code != 200) throw new java.io.IOException("HTTP " + code);
        InputStream in = c.getInputStream();
        try {
            JsonObject o = new JsonParser().parse(new InputStreamReader(in, "UTF-8")).getAsJsonObject();
            JsonElement r = o.get("rankings");
            if (r == null || !r.isJsonObject()) return out;
            for (Map.Entry<String, JsonElement> m : r.getAsJsonObject().entrySet()) {
                if (!m.getValue().isJsonObject()) continue;
                JsonObject d = m.getValue().getAsJsonObject();
                if (!d.has("tier")) continue;
                int tier = d.get("tier").getAsInt();
                boolean high = d.has("pos") && d.get("pos").getAsInt() == 0;
                boolean ret = d.has("retired") && !d.get("retired").isJsonNull() && d.get("retired").getAsBoolean();
                out.put(m.getKey(), new Tier(m.getKey(), tier, high, ret));
            }
        } finally { in.close(); }
        return out;
    }

    /** "HT3", "§6HT1", "RLT2 Sword"… */
    public String label(Tier t) {
        String s = (t.retired ? "R" : "") + (t.high ? "HT" : "LT") + t.tier;
        if (showMode.on()) s += " " + Character.toUpperCase(t.mode.charAt(0)) + t.mode.substring(1);
        if (!tierColors.on()) return "§f" + s;
        String c = t.tier == 1 ? "§6" : t.tier == 2 ? "§7" : t.tier == 3 ? "§c" : t.tier == 4 ? "§a" : "§8";
        return c + s;
    }

    /** For the tab list: " HT3" after the name, or "". */
    public static String tabSuffix(UUID id) {
        TierTagger m = INSTANCE;
        if (m == null || !m.isEnabled() || !m.tabList.on()) return "";
        if (!m.yourself.on() && Minecraft.getMinecraft().thePlayer != null && Minecraft.getMinecraft().thePlayer.getUniqueID().equals(id)) return "";
        Tier t = m.tierOf(id);
        return t == null ? "" : " §r" + m.label(t);
    }

    @SubscribeEvent
    public void specials(RenderLivingEvent.Specials.Post<EntityLivingBase> e) {
        if (!isEnabled() || !nameTags.on() || !(e.entity instanceof EntityPlayer)) return;
        EntityPlayer p = (EntityPlayer) e.entity;
        if (p.isInvisible() || p.riddenByEntity != null || !Minecraft.isGuiEnabled()) return;
        boolean me = p == mc.thePlayer;
        if (me && (!yourself.on() || p == mc.getRenderViewEntity() && mc.gameSettings.thirdPersonView == 0)) return;
        if (!me && p == mc.getRenderViewEntity()) return;
        double max = distance.get();
        if (mc.getRenderViewEntity() != null && p.getDistanceSqToEntity(mc.getRenderViewEntity()) > max * max) return;
        Tier t = tierOf(p.getUniqueID());
        if (t == null) return;
        String tag = label(t);
        String name = com.sunclient.module.mods.NickHider.apply(p.getDisplayName().getFormattedText());
        int w = mc.fontRendererObj.getStringWidth(name) / 2;
        float y = (float) e.y + p.height + 0.5f - (p.isSneaking() ? 0.25f : 0f);
        float s = 0.016666668f * 1.6f;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) e.x, y, (float) e.z);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0, 1, 0);
        GlStateManager.rotate((mc.gameSettings.thirdPersonView == 2 ? -1 : 1) * mc.getRenderManager().playerViewX, 1, 0, 0);
        GlStateManager.scale(-s, -s, s);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int tw = mc.fontRendererObj.getStringWidth(tag);
        int x = w + 3;
        com.sunclient.gui.RenderUtil.rect(x - 1, -1, tw + 2, 9, 0x40000000);
        GlStateManager.enableTexture2D();
        mc.fontRendererObj.drawString(tag, x, 0, 0x7FFFFFFF);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        mc.fontRendererObj.drawString(tag, x, 0, -1);
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }
}
