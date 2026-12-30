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
        /** Menus that show the world behind them: inventories, chests, the pause wheel and Sun Client's own (not chat, not the HUD editor). */
        public boolean wants(net.minecraft.client.gui.screens.Screen s) {
            if (!on() || strength.get() < 1 || Minecraft.getInstance().level == null) return false;
            if (s instanceof com.sunclient.ui.HudEditorScreen || s instanceof com.sunclient.rewind.ReplayScreen) return false;   // a replay is the world itself
            return s instanceof com.sunclient.ui.SunScreen || s instanceof com.sunclient.ui.PauseRadial || com.sunclient.ui.Radial.applies(s)
                    || com.sunclient.hooks.MenuTheme.themed(s) && !(s instanceof net.minecraft.client.gui.screens.DeathScreen)
                    || s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
        }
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

    /** Minecraft's entity hitboxes (F3 + B), switched on while this mod is on. */
    public static final class Hitboxes extends Module {
        public Hitboxes() { super("hitboxes", "Halo", "Shows entity hitboxes", Category.VISUAL, false); }
        private void set(boolean want) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.debugEntries == null) return;
            if (mc.debugEntries.isCurrentlyEnabled(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES) != want)
                mc.debugEntries.toggleStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES);
        }
        @Override protected void onEnable() { set(true); }
        @Override protected void onDisable() { set(false); }
    }

    /** Turns the camera bob off while walking (the hand still moves). */
    public static final class ViewBobbing extends Module {
        public ViewBobbing() { super("view_bobbing", "View Bobbing", "Steady camera while walking", Category.VISUAL, false); }
    }

    /** Potions always shine like enchanted items. */
    public static final class ShinyPots extends Module {
        public ShinyPots() { super("shiny_pots", "Shiny Pots", "Glowing potions", Category.VISUAL, false); }
        public boolean shiny(net.minecraft.world.item.ItemStack s) {
            return on() && s.has(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        }
    }

    /** Boss bar size and position, or no boss bar. */
    public static final class BossBar extends Module {
        public final Setting.Num size = add(new Setting.Num("Size", 100, 50, 150, 5).suffix("%"));
        public final Setting.Num offset = add(new Setting.Num("Move down", 0, 0, 100, 2));
        public final Setting.Bool hide = add(new Setting.Bool("Hide boss bar", false));
        public BossBar() { super("boss_bar", "Boss Bar", "Resize or hide boss bars", Category.VISUAL, false); }
    }

    /** Dropped items lie flat on the ground and stop bobbing. */
    public static final class Gravity extends Module {
        public Gravity() { super("item_physics", "Gravity", "Items lie on the ground", Category.VISUAL, false); }
    }

    /** Recolours the enchantment glint on items and armour. */
    public static final class GlintColorizer extends Module {
        public final Setting.Color color = add(new Setting.Color("Glint colour", 0xFFFF55FF));
        public GlintColorizer() {
            super("glint_colorizer", "Glint Colorizer", "Custom enchantment glint colour", Category.VISUAL, false);
            color.onChange = () -> com.sunclient.hooks.GlintTint.apply();
        }
        @Override protected void onEnable() { com.sunclient.hooks.GlintTint.apply(); }
        @Override protected void onDisable() { com.sunclient.hooks.GlintTint.apply(); }
    }

    /** Volume per kind of sound, on top of Minecraft's own sliders. */
    public static final class BetterSounds extends Module {
        public final Setting.Num hits = add(new Setting.Num("Hits and hurt", 100, 0, 200, 5).suffix("%"));
        public final Setting.Num steps = add(new Setting.Num("Footsteps", 100, 0, 200, 5).suffix("%"));
        public final Setting.Num explosions = add(new Setting.Num("Explosions", 100, 0, 200, 5).suffix("%"));
        public final Setting.Num bows = add(new Setting.Num("Bows and arrows", 100, 0, 200, 5).suffix("%"));
        public final Setting.Num xp = add(new Setting.Num("XP and level up", 100, 0, 200, 5).suffix("%"));
        public final Setting.Num eating = add(new Setting.Num("Eating and drinking", 100, 0, 200, 5).suffix("%"));
        public BetterSounds() { super("better_sounds", "Better Sounds", "Volume per sound kind", Category.UTILITY, false); }
        public float factor(String path) {
            if (!on() || path == null) return 1f;
            Setting.Num n = path.contains("attack") || path.contains("hurt") || path.contains("shield") ? hits
                    : path.contains(".step") ? steps
                    : path.contains("explode") || path.contains("explosion") ? explosions
                    : path.contains("arrow") || path.contains("bow") || path.contains("crossbow") ? bows
                    : path.contains("experience") || path.contains("levelup") ? xp
                    : path.contains("eat") || path.contains("drink") || path.contains("burp") ? eating : null;
            return n == null ? 1f : n.get().floatValue() / 100f;
        }
    }

    /** The camera leans into strafes (looks only). */
    public static final class Momentum extends Module {
        public final Setting.Num lean = add(new Setting.Num("Lean", 3, 0, 10, 0.5).suffix("°"));
        public final Setting.Num speed = add(new Setting.Num("Smoothness", 60, 0, 95, 5).suffix("%"));
        public float current;
        private long last;
        public Momentum() { super("momentum", "Momentum", "Camera leans when strafing", Category.VISUAL, false); }
        public float roll() {
            if (!on()) return 0;
            LocalPlayer p = Minecraft.getInstance().player;
            float want = 0;
            if (p != null) {
                net.minecraft.client.KeyMapping l = Minecraft.getInstance().options.keyLeft, r = Minecraft.getInstance().options.keyRight;
                want = ((l.isDown() ? 1 : 0) - (r.isDown() ? 1 : 0)) * -lean.get().floatValue();
            }
            float k = 1f - speed.get().floatValue() / 100f;
            long now = System.nanoTime();                       // by time, so it feels the same at any frame rate
            float dt = Math.min(0.1f, (now - last) / 1e9f);
            last = now;
            current += (want - current) * (1f - (float) Math.exp(-dt * (2f + k * 28f)));
            if (want == 0 && Math.abs(current) < 0.01f) current = 0;
            return current;
        }
    }

    /** Tab list: ping as a number instead of bars. */
    public static final class TabEditor extends Module {
        public final Setting.Choice ping = add(new Setting.Choice("Ping", "Number", "Number", "Coloured number", "Bars", "Hidden"));
        public TabEditor() { super("tab_editor", "Tab Editor", "Customise the tab list", Category.UTILITY, false); }
        /** True when vanilla's bars should not be drawn. */
        public boolean replaces() { return on() && !ping.is("Bars"); }
        public String text(int ms) {
            if (ping.is("Hidden")) return null;
            String c = !ping.is("Coloured number") ? "§f" : ms < 80 ? "§a" : ms < 150 ? "§e" : ms < 250 ? "§6" : "§c";
            return c + ms;
        }
    }

    /** A marker over teammates (same scoreboard team) so you find them in a crowd. */
    public static final class TeamView extends Module {
        public final Setting.Color color = add(new Setting.Color("Marker colour", 0xFF5CE65C));
        public final Setting.Num range = add(new Setting.Num("Range", 64, 8, 128, 8).suffix(" blocks"));
        public TeamView() { super("team_view", "Team View", "Markers over teammates", Category.PVP, false); }

        public void draw(GuiGraphicsExtractor g) {
            Minecraft mc = Minecraft.getInstance();
            if (!on() || mc.player == null || mc.level == null || mc.gui.hud.isHidden()) return;
            net.minecraft.world.scores.PlayerTeam mine = mc.player.getTeam();
            if (mine == null) return;
            RenderUtil.G = g;
            net.minecraft.client.Camera cam = mc.gameRenderer.mainCamera();
            net.minecraft.world.phys.Vec3 cp = cam.position();
            org.joml.Vector3fc fwd = cam.forwardVector();
            float W = g.guiWidth(), H = g.guiHeight();
            for (net.minecraft.world.entity.player.Player p : mc.level.players()) {
                if (p == mc.player || p.getTeam() != mine) continue;
                net.minecraft.world.phys.Vec3 at = p.position().add(0, p.getBbHeight() + 0.9, 0);
                double dist = at.distanceTo(cp);
                if (dist > range.get()) continue;
                net.minecraft.world.phys.Vec3 d = at.subtract(cp);
                if (d.x * fwd.x() + d.y * fwd.y() + d.z * fwd.z() < 0.05) continue;
                net.minecraft.world.phys.Vec3 ndc = mc.gameRenderer.projectPointToScreen(at);
                float sx = (float) (ndc.x + 1) / 2f * W, sy = (float) (1 - ndc.y) / 2f * H;
                int c = color.get();
                RenderUtil.triangle(sx - 5, sy - 6, sx + 5, sy - 6, sx, sy + 1, c);
            }
        }
    }

    /** After F2: copy the screenshot, and chat buttons to open it or its folder. */
    public static final class ScreenshotUploader extends Module {
        public final Setting.Bool copy = add(new Setting.Bool("Copy to clipboard", true));
        private long lastSeen = System.currentTimeMillis();
        private int tickCount;
        public ScreenshotUploader() { super("screenshot_uploader", "Screenshot Uploader", "Copy and share screenshots", Category.UTILITY, false); }

        @Override public void tick() {
            if (++tickCount % 10 != 0) return;
            Minecraft mc = Minecraft.getInstance();
            java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots");
            java.io.File[] files = dir.listFiles((f, n) -> n.endsWith(".png") && !n.startsWith("sunclient-") && !n.startsWith("sweep-"));
            if (files == null) return;
            java.io.File newest = null;
            for (java.io.File f : files) if (f.lastModified() > lastSeen && (newest == null || f.lastModified() > newest.lastModified())) newest = f;
            if (newest == null) return;
            lastSeen = newest.lastModified();
            final java.io.File shot = newest;
            if (copy.on()) new Thread(() -> copyImage(shot), "sun-shot-copy").start();
            net.minecraft.network.chat.MutableComponent msg = net.minecraft.network.chat.Component.literal("☀ Screenshot " + (copy.on() ? "copied  " : "saved  "))
                    .withStyle(net.minecraft.ChatFormatting.GOLD)
                    .append(net.minecraft.network.chat.Component.literal("[Open]").withStyle(s -> s.withColor(net.minecraft.ChatFormatting.AQUA)
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenFile(shot.getAbsolutePath()))))
                    .append(net.minecraft.network.chat.Component.literal("  "))
                    .append(net.minecraft.network.chat.Component.literal("[Folder]").withStyle(s -> s.withColor(net.minecraft.ChatFormatting.AQUA)
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenFile(dir.getAbsolutePath()))));
            mc.gui.hud.getChat().addClientSystemMessage(msg);
        }

        private static void copyImage(java.io.File f) {
            try {
                String os = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT);
                if (os.contains("mac")) new ProcessBuilder("osascript", "-e", "set the clipboard to (read (POSIX file \"" + f.getAbsolutePath() + "\") as «class PNGf»)").start();
                else if (os.contains("win")) new ProcessBuilder("powershell", "-NoProfile", "-Command",
                        "Add-Type -AssemblyName System.Windows.Forms; [System.Windows.Forms.Clipboard]::SetImage([System.Drawing.Image]::FromFile('" + f.getAbsolutePath().replace("'", "''") + "'))").start();
            } catch (Exception ignored) {}
        }
    }

    /** Sorts your hotbar with one key: weapons, tools, bow, golden apples, food, blocks. */
    public static final class Sundial extends Module {
        public final Setting.Key key = add(new Setting.Key("Sort key", () -> com.sunclient.SunClient.SUNDIAL));
        public Sundial() { super("hotbar_sorter", "Sundial", "Sort your hotbar", Category.UTILITY, false); }

        private static int rank(net.minecraft.world.item.ItemStack s) {
            if (s.isEmpty()) return 99;
            if (s.is(net.minecraft.tags.ItemTags.SWORDS)) return 0;
            if (s.is(net.minecraft.tags.ItemTags.AXES)) return 1;
            if (s.is(net.minecraft.world.item.Items.MACE) || s.is(net.minecraft.world.item.Items.TRIDENT)) return 2;
            if (s.is(net.minecraft.tags.ItemTags.PICKAXES)) return 3;
            if (s.is(net.minecraft.world.item.Items.BOW) || s.is(net.minecraft.world.item.Items.CROSSBOW)) return 4;
            if (s.is(net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE) || s.is(net.minecraft.world.item.Items.GOLDEN_APPLE)) return 5;
            if (s.is(net.minecraft.world.item.Items.ENDER_PEARL)) return 6;
            if (s.has(net.minecraft.core.component.DataComponents.FOOD)) return 7;
            if (s.getItem() instanceof net.minecraft.world.item.BlockItem) return 8;
            return 50;
        }

        public void sort() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (!on() || p == null || mc.gameMode == null || p.isCreative()) return;
            net.minecraft.world.entity.player.Inventory inv = p.getInventory();
            int id = p.inventoryMenu.containerId;
            for (int h = 0; h < 9; h++) {
                int best = -1, bestRank = rank(inv.getItem(h));
                for (int i = h + 1; i < 36; i++) {
                    int r = rank(inv.getItem(i));
                    if (r < bestRank) { bestRank = r; best = i; }
                }
                if (best < 0) continue;
                // swap via the inventory menu: main slots 9..35 keep their index, hotbar slot n is menu slot 36 + n
                int menuSlot = best < 9 ? 36 + best : best;
                mc.gameMode.handleContainerInput(id, menuSlot, h, net.minecraft.world.inventory.ContainerInput.SWAP, p);
            }
        }
    }

    /** Fog distance, or no fog at all. */
    public static final class Fog extends Module {
        public final Setting.Bool none = add(new Setting.Bool("No fog", false));
        public final Setting.Num distance = add(new Setting.Num("Fog distance", 100, 25, 300, 5).suffix("%"));
        public final Setting.Bool liquids = add(new Setting.Bool("Also in water and lava", false));
        public Fog() { super("fog", "Fog Customizer", "Change or remove fog", Category.VISUAL, false); }
        /** Changes the fog in place; inLiquid = the camera is in water, lava or snow. */
        public void apply(net.minecraft.client.renderer.fog.FogData f, boolean inLiquid) {
            if (!on() || (inLiquid && !liquids.on())) return;
            float k = none.on() ? 1000f : distance.get().floatValue() / 100f;
            f.renderDistanceStart *= k; f.renderDistanceEnd *= k;
            f.environmentalStart *= k; f.environmentalEnd *= k;
            if (none.on()) { f.skyEnd *= k; f.cloudEnd *= k; }
        }
    }

    /** Dropped items always face you, like flat sprites. */
    public static final class Items2D extends Module {
        public Items2D() { super("items_2d", "2D Items", "Dropped items face you", Category.VISUAL, false); }
    }

    /** Scroll long tooltips with the mouse wheel (Shift = sideways). */
    public static final class ScrollTooltips extends Module {
        public int dx, dy;
        public long lastDrawn;
        public ScrollTooltips() { super("scroll_tooltips", "Scrollable Tooltips", "Scroll long tooltips", Category.UTILITY, false); }
        public org.joml.Vector2ic shift(org.joml.Vector2ic p) {
            if (!on()) return p;
            long now = System.currentTimeMillis();
            if (now - lastDrawn > 250) { dx = 0; dy = 0; }
            lastDrawn = now;
            return new org.joml.Vector2i(p.x() + dx, p.y() + dy);
        }
        public boolean scroll(double amount) {
            if (!on() || System.currentTimeMillis() - lastDrawn > 250) return false;
            int step = (int) Math.signum(amount) * 12;
            if (net.minecraft.client.Minecraft.getInstance().hasShiftDown()) dx += step; else dy += step;
            return true;
        }
    }

    /** Capes drawn as bending strips that ripple while you move. */
    public static final class WavyCapes extends Module {
        public final Setting.Num segments = add(new Setting.Num("Smoothness", 16, 4, 32, 1));
        public final Setting.Num wave = add(new Setting.Num("Wave strength", 100, 0, 200, 10).suffix("%"));
        public final Setting.Num speed = add(new Setting.Num("Wave speed", 100, 25, 200, 5).suffix("%"));
        public WavyCapes() { super("wavy_capes", "Wavy Capes", "Capes that flow and ripple", Category.VISUAL, false); }

        /**
         * Draws the cape in the cape part's space (vanilla's rotations already applied): box x -5..5, y 0..16, z -1..0 pixels.
         * The bend is worked out first, as rings of corners down the cape; neighbouring pieces share a ring, so nothing opens.
         */
        public void draw(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out,
                         net.minecraft.client.renderer.rendertype.RenderType type, int light, float age, float flap, float lean) {
            int n = Math.max(4, segments.get().intValue());
            float time = age * 0.18f * speed.get().floatValue() / 100f;
            float motion = Math.min(1f, Math.max(0f, lean) / 40f + Math.abs(flap) / 20f);
            float amp = (1.2f + motion * 5.5f) * wave.get().floatValue() / 100f;
            final float[][] rings = rings(n, time, motion, amp);
            out.submitCustomGeometry(pose, type, (p, vc) -> mesh(p, vc, rings, light));
        }

        /** Per ring: y and z of the inside edge, y and z of the outside edge, y and z of the outward direction (blocks). */
        private static float[][] rings(int n, float time, float motion, float amp) {
            float s = 0.0625f, seg = 16f / n * s, y = 0, z = 0, angle = 0;
            float[][] r = new float[n + 1][];
            for (int i = 0; i <= n; i++) {
                float next = angle;
                if (i > 0 && i < n) next += (float) Math.toRadians(Math.sin(time - (i - 1) * 0.55f) * amp * i / n * 0.6f + motion * 1.2f);
                float mid = (angle + next) / 2, oy = (float) Math.sin(mid), oz = -(float) Math.cos(mid);
                r[i] = new float[]{y, z, y + oy * s, z + oz * s, oy, oz};
                y += (float) Math.cos(next) * seg;
                z += (float) Math.sin(next) * seg;
                angle = next;
            }
            return r;
        }

        private static void mesh(com.mojang.blaze3d.vertex.PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer vc, float[][] r, int light) {
            float x0 = -5 / 16f, x1 = 5 / 16f, u = 1 / 64f;
            int n = r.length - 1;
            for (int i = 0; i < n; i++) {
                float[] a = r[i], b = r[i + 1];
                float v0 = (1 + 16f * i / n) / 32f, v1 = (1 + 16f * (i + 1) / n) / 32f;
                // the outside: u 1..11; the inside: u 12..22; the edges: u 0..1 and 11..12
                q(p, vc, light, 0, a[4], a[5], x1, a[2], a[3], u, v0, x0, a[2], a[3], 11 * u, v0, 0, b[4], b[5], x0, b[2], b[3], 11 * u, v1, x1, b[2], b[3], u, v1);
                q(p, vc, light, 0, -a[4], -a[5], x0, a[0], a[1], 12 * u, v0, x1, a[0], a[1], 22 * u, v0, 0, -b[4], -b[5], x1, b[0], b[1], 22 * u, v1, x0, b[0], b[1], 12 * u, v1);
                q(p, vc, light, 1, 0, 0, x1, a[0], a[1], 0, v0, x1, a[2], a[3], u, v0, 1, 0, 0, x1, b[2], b[3], u, v1, x1, b[0], b[1], 0, v1);
                q(p, vc, light, -1, 0, 0, x0, a[2], a[3], 11 * u, v0, x0, a[0], a[1], 12 * u, v0, -1, 0, 0, x0, b[0], b[1], 12 * u, v1, x0, b[2], b[3], 11 * u, v1);
            }
            // the top and the bottom edge: the texture's top row, u 1..11 and 11..21
            float[] t = r[0], e = r[n];
            q(p, vc, light, 0, -1, 0, x1, t[0], t[1], u, 0, x0, t[0], t[1], 11 * u, 0, 0, -1, 0, x0, t[2], t[3], 11 * u, 1 / 32f, x1, t[2], t[3], u, 1 / 32f);
            float dy = -e[5], dz = e[4];
            q(p, vc, light, 0, dy, dz, x1, e[2], e[3], 11 * u, 0, x0, e[2], e[3], 21 * u, 0, 0, dy, dz, x0, e[0], e[1], 21 * u, 1 / 32f, x1, e[0], e[1], 11 * u, 1 / 32f);
        }

        /** One four-sided piece: a direction and two corners (x y z u v), then the same again for the other end. */
        private static void q(com.mojang.blaze3d.vertex.PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer vc, int light, float... v) {
            org.joml.Matrix4f m = p.pose();
            org.joml.Vector3f pos = new org.joml.Vector3f(), nv = new org.joml.Vector3f();
            for (int half = 0; half < 26; half += 13) {
                p.normal().transform(v[half], v[half + 1], v[half + 2], nv).normalize();
                for (int o = half + 3; o < half + 13; o += 5) {
                    m.transformPosition(v[o], v[o + 1], v[o + 2], pos);
                    vc.addVertex(pos.x, pos.y, pos.z, 0xFFFFFFFF, v[o + 3], v[o + 4],
                            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, light, nv.x, nv.y, nv.z);
                }
            }
        }
    }

    /** Records the game to .mp4; shadow rewind keeps the last seconds. */
    public static final class Afterglow extends Module {
        public final Setting.Key key = add(new Setting.Key("Record key", () -> com.sunclient.SunClient.AFTERGLOW_RECORD));
        public final Setting.Key key1 = add(new Setting.Key("Save last seconds key", () -> com.sunclient.SunClient.AFTERGLOW_SAVE));
        public final Setting.Bool shadow = add(new Setting.Bool("Shadow rewind (keep the last seconds)", true));
        public final Setting.Num length = add(new Setting.Num("Rewind length", 30, 10, 300, 10).suffix(" s"));
        public final Setting.Choice fps = add(new Setting.Choice("Frame rate", "60 fps", "60 fps", "30 fps"));
        public final Setting.Choice quality = add(new Setting.Choice("Quality", "High", "High", "Medium", "Low"));
        public final Setting.Choice resolution = add(new Setting.Choice("Resolution", "Native", "Native", "1080p", "720p", "Retina"));
        public Afterglow() { super("recorder", "Afterglow", "Record clips, save last 30s", Category.UTILITY, false); }
        public int fpsValue() { return fps.is("30 fps") ? 30 : 60; }
        public int kbps() { return quality.is("Low") ? 12000 : quality.is("Medium") ? 25000 : 50000; }
        @Override protected void onDisable() { com.sunclient.util.Afterglow.stopAll(); }
    }

    /** FOV without the in-game slider's limits, and how much sprinting / speed widens it. */
    public static final class FovChanger extends Module {
        public static final float MAX = 110;
        public final Setting.Num fov = add(new Setting.Num("FOV", 90, 30, MAX, 1));
        public final Setting.Bool dynamic = add(new Setting.Bool("Sprint FOV change", true));
        public final Setting.Num sprint = add(new Setting.Num("FOV while sprinting (0 = game)", 0, 0, MAX, 1));
        public final Setting.Num speed1 = add(new Setting.Num("FOV with Speed I (0 = game)", 0, 0, MAX, 1));
        public final Setting.Num speed2 = add(new Setting.Num("FOV with Speed II+ (0 = game)", 0, 0, MAX, 1));
        public final Setting.Num slow = add(new Setting.Num("FOV with Slowness (0 = game)", 0, 0, MAX, 1));
        public final Setting.Num flying = add(new Setting.Num("FOV while flying (0 = game)", 0, 0, MAX, 1));
        public FovChanger() { super("fov_changer", "FOV Changer", "Wider or narrower view", Category.VISUAL, false); }

        /** Applied to the base FOV (before zoom); returns the new value, never above 110. */
        public float apply(float vanilla, float setting) {
            if (!on()) return vanilla;
            float effect = setting <= 0 ? 1 : vanilla / setting;                // what sprinting/speed did
            net.minecraft.world.entity.player.Player p = net.minecraft.client.Minecraft.getInstance().player;
            float own = 0;
            if (p != null && !p.isInWater() && !p.isUsingItem()) {
                if (p.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS)) own = slow.getFloat();
                else if (p.hasEffect(net.minecraft.world.effect.MobEffects.SPEED))
                    own = (p.getEffect(net.minecraft.world.effect.MobEffects.SPEED).getAmplifier() >= 1 ? speed2 : speed1).getFloat();
                if (own <= 0 && p.getAbilities().flying) own = flying.getFloat();
                if (own <= 0 && p.isSprinting()) own = sprint.getFloat();
            }
            float out = own > 0 ? own : fov.get().floatValue() * (dynamic.on() ? effect : 1);
            return Math.max(1, Math.min(MAX, out));
        }
    }
}
