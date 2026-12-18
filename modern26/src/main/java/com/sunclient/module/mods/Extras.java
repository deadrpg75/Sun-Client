package com.sunclient.module.mods;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import com.sunclient.ui.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Solar mods that came from 1.8.9: same ids, names and settings. */
public final class Extras {
    private Extras() {}

    /** Red screen edges at low health, a pulse when critical, a flash when hit. */
    public static final class DamageTint extends Module {
        public final Setting.Num startBelow = add(new Setting.Num("Start below", 6, 1, 10, 0.5).suffix(" hearts"));
        public final Setting.Color color = add(new Setting.Color("Tint colour", 0xFFE0242B));
        public final Setting.Num maxOpacity = add(new Setting.Num("Max opacity", 60, 5, 100, 5).suffix("%"));
        public final Setting.Choice style = add(new Setting.Choice("Style", "Vignette", "Vignette", "Edges", "Full screen"));
        public final Setting.Num size = add(new Setting.Num("Vignette size", 35, 10, 60, 5).suffix("%"));
        public final Setting.Bool pulse = add(new Setting.Bool("Pulse when critical", true));
        public final Setting.Num critical = add(new Setting.Num("Critical below", 3, 0.5, 10, 0.5).suffix(" hearts"));
        public final Setting.Bool hitFlash = add(new Setting.Bool("Flash when hit", true));
        public final Setting.Num flashOpacity = add(new Setting.Num("Flash opacity", 35, 5, 100, 5).suffix("%"));
        public DamageTint() { super("damage_tint", "Damage Tint", "Red edges at low health", Category.VISUAL, false); }

        float amount(LocalPlayer p, float pt) {
            float hp = p.getHealth() / 2f, a = 0;
            float start = startBelow.get().floatValue();
            if (hp < start && hp > 0) a = Math.min(1f, (start - hp) / Math.max(0.5f, start));
            if (pulse.on() && hp > 0 && hp <= critical.get()) {
                float t = (p.tickCount + pt) / 20f;
                a = Math.max(a, 0.55f + 0.45f * (float) Math.sin(t * Math.PI * 2 * 1.2));
            }
            a *= maxOpacity.get().floatValue() / 100f;
            if (hitFlash.on() && p.hurtTime > 0 && p.hurtDuration > 0) {
                float f = (p.hurtTime - pt) / p.hurtDuration;
                a = Math.max(a, Math.max(0, f) * flashOpacity.get().floatValue() / 100f);
            }
            return Math.max(0, Math.min(1, a));
        }

        public void draw(GuiGraphicsExtractor g, float pt) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (!on() || p == null || p.isCreative() || p.isSpectator()) return;
            float a = amount(p, pt);
            if (a <= 0.003f) return;
            int w = g.guiWidth(), h = g.guiHeight();
            int c = color.get() & 0xFFFFFF;
            int solid = ((int) (a * 255) << 24) | c, clear = c;
            if (style.is("Full screen")) { RenderUtil.rect(0, 0, w, h, ((int) (a * 0.6f * 255) << 24) | c); return; }
            float d = Math.min(w, h) * (style.is("Edges") ? size.get().floatValue() / 300f : size.get().floatValue() / 100f);
            RenderUtil.gradient(0, 0, w, d, solid, clear);
            RenderUtil.gradient(0, h - d, w, d, clear, solid);
            RenderUtil.hGradient(0, 0, d, h, solid, clear);
            RenderUtil.hGradient(w - d, 0, d, h, clear, solid);
        }
    }

    /** PvP tiers from a public tier list next to name tags and in the tab list. */
    public static final class TierTagger extends Module {
        public final Setting.Choice source = add(new Setting.Choice("Tier list", "MCTiers", "MCTiers", "SubTiers", "PvPTiers"));
        public final Setting.Choice mode = add(new Setting.Choice("Game mode", "Highest", "Highest", "Sword", "Axe", "Vanilla", "Pot", "Neth Pot", "SMP", "UHC", "Mace"));
        public final Setting.Bool nameTags = add(new Setting.Bool("Show on name tags", true));
        public final Setting.Bool tabList = add(new Setting.Bool("Show in tab list", true));
        public final Setting.Bool showMode = add(new Setting.Bool("Show game mode", false));
        public final Setting.Bool retired = add(new Setting.Bool("Show retired tiers", true));
        public final Setting.Bool tierColors = add(new Setting.Bool("Colour by tier", true));
        public final Setting.Bool yourself = add(new Setting.Bool("Show your own tier", true));
        public TierTagger() { super("tier_tagger", "Tier Tagger", "PvP tiers next to names", Category.PVP, false); }

        private record Tier(String mode, int tier, boolean high, boolean retired) {}
        private record Entry(Map<String, Tier> tiers, long at) {}
        private final Map<String, Entry> cache = new ConcurrentHashMap<>();
        private final Map<String, Boolean> pending = new ConcurrentHashMap<>();
        private final ExecutorService pool = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "sun-tiers"); t.setDaemon(true); return t; });

        private String api() {
            if (source.is("SubTiers")) return "https://subtiers.net/api/profile/";
            if (source.is("PvPTiers")) return "https://pvptiers.com/api/profile/";
            return "https://mctiers.com/api/profile/";
        }

        private Tier tierOf(UUID id) {
            if (id == null || id.version() != 4) return null;
            String key = source.get() + ":" + id;
            Entry e = cache.get(key);
            if (e == null || System.currentTimeMillis() - e.at() > 30 * 60_000L) {
                if (pending.putIfAbsent(key, Boolean.TRUE) == null) {
                    String url = api() + id.toString().replace("-", "");
                    pool.submit(() -> {
                        try { cache.put(key, new Entry(fetch(url), System.currentTimeMillis())); }
                        catch (Exception x) { cache.put(key, new Entry(new HashMap<>(), System.currentTimeMillis() - 25 * 60_000L)); }
                        finally { pending.remove(key); }
                    });
                }
                if (e == null) return null;
            }
            String want = mode.is("Highest") ? null : mode.is("Neth Pot") ? "nethop" : mode.get().toLowerCase(java.util.Locale.ROOT);
            Tier best = null;
            for (Tier t : e.tiers().values()) {
                if (t.retired() && !retired.on()) continue;
                if (want != null && !want.equals(t.mode())) continue;
                if (best == null || rank(t) < rank(best)) best = t;
            }
            return best;
        }

        private static int rank(Tier t) { return t.tier() * 2 + (t.high() ? 0 : 1) + (t.retired() ? 20 : 0); }

        private static Map<String, Tier> fetch(String url) throws Exception {
            HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "SunClient");
            Map<String, Tier> out = new HashMap<>();
            int code = c.getResponseCode();
            if (code == 404) return out;
            if (code != 200) throw new java.io.IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                JsonObject o = JsonParser.parseReader(new InputStreamReader(in, "UTF-8")).getAsJsonObject();
                JsonElement r = o.get("rankings");
                if (r == null || !r.isJsonObject()) return out;
                for (Map.Entry<String, JsonElement> m : r.getAsJsonObject().entrySet()) {
                    if (!m.getValue().isJsonObject()) continue;
                    JsonObject d = m.getValue().getAsJsonObject();
                    if (!d.has("tier")) continue;
                    boolean ret = d.has("retired") && !d.get("retired").isJsonNull() && d.get("retired").getAsBoolean();
                    out.put(m.getKey(), new Tier(m.getKey(), d.get("tier").getAsInt(), d.has("pos") && d.get("pos").getAsInt() == 0, ret));
                }
            }
            return out;
        }

        private String label(Tier t) {
            String s = (t.retired() ? "R" : "") + (t.high() ? "HT" : "LT") + t.tier();
            if (showMode.on()) s += " " + Character.toUpperCase(t.mode().charAt(0)) + t.mode().substring(1);
            if (!tierColors.on()) return "§f" + s;
            String col = t.tier() == 1 ? "§6" : t.tier() == 2 ? "§7" : t.tier() == 3 ? "§c" : t.tier() == 4 ? "§a" : "§8";
            return col + s;
        }

        /** The name (tag or tab list) with " HT3" after it, or the name unchanged. */
        public net.minecraft.network.chat.Component decorate(UUID id, net.minecraft.network.chat.Component name, boolean tab) {
            if (!on() || name == null || (tab ? !tabList.on() : !nameTags.on())) return name;
            LocalPlayer me = Minecraft.getInstance().player;
            if (!yourself.on() && me != null && me.getUUID().equals(id)) return name;
            Tier t = tierOf(id);
            if (t == null) return name;
            return name.copy().append(net.minecraft.network.chat.Component.literal(" " + label(t)));
        }
    }

    /** Hypixel chat channels: All / Party / Guild / DMs tabs above the chat box. */
    public static final class ChatChannels extends Module {
        public final Setting.Bool everywhere = add(new Setting.Bool("Show on every server", false));
        public String channel = "All", lastDm = "";
        public ChatChannels() { super("chat_channels", "Chat Channels", "Hypixel chat channel tabs", Category.UTILITY, true); }

        public boolean applies() {
            Minecraft mc = Minecraft.getInstance();
            if (!on() || mc.getConnection() == null) return false;
            if (everywhere.on()) return true;
            net.minecraft.client.multiplayer.ServerData s = mc.getCurrentServer();
            return s != null && s.ip != null && s.ip.toLowerCase(java.util.Locale.ROOT).contains("hypixel");
        }

        /** Hypixel's own messages tell us when the channel changes, and who last messaged you. */
        public void onMessage(String text) {
            if (!on()) return;
            String t = text.replaceAll("§.", "");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("You are now in the (ALL|PARTY|GUILD|OFFICER) channel").matcher(t);
            if (m.find()) channel = m.group(1).equals("ALL") ? "All" : m.group(1).equals("PARTY") ? "Party" : "Guild";
            m = java.util.regex.Pattern.compile("^From (?:\\[[^\\]]+\\] )?(\\w{2,16}):").matcher(t);
            if (m.find()) lastDm = m.group(1);
        }

        public void pick(String c, net.minecraft.client.gui.components.EditBox input) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() == null) return;
            if (c.equals("DMs")) {
                if (input != null) { input.setValue(lastDm.isEmpty() ? "/msg " : "/msg " + lastDm + " "); input.setFocused(true); }
                return;
            }
            mc.getConnection().sendCommand("chat " + (c.equals("All") ? "a" : c.equals("Party") ? "p" : "g"));
            channel = c;
        }
    }

    /** A ☺ button in chat with a grid of emoji to click. */
    public static final class EmojiPicker extends Module {
        public static final String[] EMOJI = {"☺", "☹", "♥", "★", "☀", "☁", "☂", "☃", "⚡", "✔", "✖", "✦", "❤", "➜", "♪", "♫",
                "⚔", "🗡", "🏹", "🛡", "🔥", "💀", "👍", "👎", "😂", "😎", "😭", "😡", "🙂", "😉", "🎉", "💎", "⭐", "🌙", "🍀", "👀"};
        public EmojiPicker() { super("emoji_picker", "Chat Emoji Picker", "Emoji button in chat", Category.UTILITY, true); }
    }

    /** How strongly menus blur the world behind them (Minecraft's own blur). */
    public static final class MenuBlur extends Module {
        public final Setting.Num strength = add(new Setting.Num("Strength", 5, 0, 10, 1));
        public MenuBlur() {
            super("menu_blur", "Menu Blur", "Blur behind menus", Category.VISUAL, true);
            strength.onChange = this::apply;
        }
        public void apply() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.options == null) return;
            mc.options.menuBackgroundBlurriness().set(on() ? strength.get().intValue() : 0);
        }
        @Override protected void onEnable() { apply(); }
        @Override protected void onDisable() { apply(); }
    }

    /** Title and subtitle size, or no titles at all. */
    public static final class Titles extends Module {
        public final Setting.Num titleSize = add(new Setting.Num("Title size", 100, 25, 150, 5).suffix("%"));
        public final Setting.Num subtitleSize = add(new Setting.Num("Subtitle size", 100, 25, 150, 5).suffix("%"));
        public final Setting.Bool hide = add(new Setting.Bool("Hide titles", false));
        public Titles() { super("titles", "Titles", "Resize or hide titles", Category.VISUAL, false); }
        public float title(float vanilla) { return on() ? vanilla * titleSize.get().floatValue() / 100f : vanilla; }
        public float subtitle(float vanilla) { return on() ? vanilla * subtitleSize.get().floatValue() / 100f : vanilla; }
        public boolean hidden() { return on() && hide.on(); }
    }

    /** Minecraft's chunk borders (F3 + G), switched on while this mod is on. */
    public static final class ChunkBorders extends Module {
        public ChunkBorders() { super("chunk_borders", "Chunk Borders", "Shows chunk edges", Category.UTILITY, false); }
        private void set(boolean want) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.debugEntries == null) return;
            if (mc.debugEntries.isCurrentlyEnabled(net.minecraft.client.gui.components.debug.DebugScreenEntries.CHUNK_BORDERS) != want)
                mc.debugEntries.toggleStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.CHUNK_BORDERS);
        }
        @Override protected void onEnable() { set(true); }
        @Override protected void onDisable() { set(false); }
    }

    /** FOV without the in-game slider's limits, and how much sprinting / speed widens it. */
    public static final class FovChanger extends Module {
        public final Setting.Num fov = add(new Setting.Num("FOV", 90, 30, 140, 1));
        public final Setting.Bool dynamic = add(new Setting.Bool("Sprint FOV change", true));
        public FovChanger() { super("fov_changer", "FOV Changer", "Wider or narrower view", Category.VISUAL, false); }

        /** Applied to the base FOV (before zoom); returns the new value. */
        public float apply(float vanilla, float setting) {
            if (!on()) return vanilla;
            float effect = setting <= 0 ? 1 : vanilla / setting;                // what sprinting/speed did
            return fov.get().floatValue() * (dynamic.on() ? effect : 1);
        }
    }
}
