package com.sunclient.module.hud;

import com.sunclient.module.Setting;
import com.sunclient.module.TextHud;
import com.sunclient.util.Stats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The one-line HUD elements. */
public final class BasicHuds {
    private BasicHuds() {}

    private static Minecraft mc() { return Minecraft.getInstance(); }

    public static final class Fps extends TextHud {
        public Fps() { super("fps", "FPS", "Frames per second.", true, 0.006, 0.01, 0, 0); }
        @Override protected long refreshMs() { return 250; }
        @Override protected String value(boolean preview) { return mc().getFps() + " FPS"; }
    }

    public static final class Ping extends TextHud {
        final Setting.Bool hideSingleplayer = add(new Setting.Bool("Hide in singleplayer", false));
        public Ping() { super("ping", "Ping", "Your latency to the server.", true, 0.006, 0.045, 0, 0); }
        @Override protected long refreshMs() { return 500; }
        @Override protected String value(boolean preview) {
            Minecraft mc = mc();
            if (mc.player == null || mc.getConnection() == null) return preview ? "24 ms" : "";
            if (mc.hasSingleplayerServer() && hideSingleplayer.on() && !preview) return "";
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            return (info == null ? 0 : info.getLatency()) + " ms";
        }
    }

    public static final class Cps extends TextHud {
        final Setting.Bool right = add(new Setting.Bool("Show right click", true));
        public Cps() { super("cps", "CPS", "Clicks per second (left | right).", false, 0.006, 0.08, 0, 0); }
        @Override protected String value(boolean preview) {
            return right.on() ? Stats.cps(0) + " | " + Stats.cps(1) + " CPS" : Stats.cps(0) + " CPS";
        }
    }

    public static final class Clock extends TextHud {
        final Setting.Bool twelve = add(new Setting.Bool("12-hour", false));
        final Setting.Bool seconds = add(new Setting.Bool("Seconds", false));
        public Clock() { super("clock", "Clock", "The time where you are.", false, 0.994, 0.01, 1, 0); }
        @Override protected long refreshMs() { return 500; }
        @Override protected String value(boolean preview) {
            String f = (twelve.on() ? "h:mm" : "HH:mm") + (seconds.on() ? ":ss" : "") + (twelve.on() ? " a" : "");
            return LocalTime.now().format(DateTimeFormatter.ofPattern(f, Locale.ENGLISH));
        }
    }

    public static final class Combo extends TextHud {
        public Combo() { super("combo", "Combo", "Hits in a row before you get hit (resets after 3 s).", false, 0.5, 0.62, 0.5, 0); }
        @Override protected String value(boolean preview) {
            int c = Stats.combo();
            if (c == 0) return preview ? "3 Combo" : "No combo";
            return c + (c == 1 ? " Hit" : " Combo");
        }
    }

    public static final class Reach extends TextHud {
        public Reach() { super("reach", "Reach", "How far away your last hit landed.", false, 0.5, 0.66, 0.5, 0); }
        @Override protected String value(boolean preview) {
            if (Stats.reach < 0 || System.currentTimeMillis() - Stats.reachAt > 4000) return preview ? "2.84 blocks" : "Hasn't attacked";
            return String.format(Locale.ROOT, "%.2f blocks", Stats.reach);
        }
    }

    public static final class Coords extends TextHud {
        final Setting.Bool biome = add(new Setting.Bool("Show biome", false));
        final Setting.Bool direction = add(new Setting.Bool("Show direction", false));
        final Setting.Bool onlyHeight = add(new Setting.Bool("Only height", false));
        public Coords() { super("coords", "Coordinates", "Where you are (X Y Z), with biome and facing.", false, 0.006, 0.01, 0, 0); }
        @Override protected long refreshMs() { return 100; }
        @Override protected String value(boolean preview) {
            Player p = mc().player;
            if (p == null) return "X 128  Y 64  Z -256";
            BlockPos b = p.blockPosition();
            if (onlyHeight.on()) return "Y " + b.getY();
            StringBuilder sb = new StringBuilder("X ").append(b.getX()).append("  Y ").append(b.getY()).append("  Z ").append(b.getZ());
            if (direction.on()) sb.append("  ").append(cap(p.getDirection().getName()));
            if (biome.on() && mc().level != null) {
                Holder<Biome> h = mc().level.getBiome(b);
                h.unwrapKey().ifPresent(k -> sb.append("  ").append(pretty(k.identifier().getPath())));
            }
            return sb.toString();
        }
    }

    public static final class Speed extends TextHud {
        final Setting.Bool vertical = add(new Setting.Bool("Vertical", false).help("Fall / rise speed instead of ground speed (mace)"));
        private double lastX, lastY, lastZ, speed;
        private long lastTick = -1;
        public Speed() { super("speed", "Speed", "Blocks per second.", false, 0.006, 0.12, 0, 0); }
        @Override public void tick() {
            Player p = mc().player;
            if (p == null) return;
            if (lastTick >= 0) {
                double dx = p.getX() - lastX, dy = p.getY() - lastY, dz = p.getZ() - lastZ;
                double v = vertical.on() ? dy * 20 : Math.sqrt(dx * dx + dz * dz) * 20;
                speed = speed * 0.6 + v * 0.4;
            }
            lastX = p.getX(); lastY = p.getY(); lastZ = p.getZ(); lastTick = 0;
        }
        @Override protected long refreshMs() { return 100; }
        @Override protected String value(boolean preview) {
            if (vertical.on()) return String.format(Locale.ROOT, "%+.1f m/s", speed);
            return String.format(Locale.ROOT, "%.2f m/s", Math.abs(speed));
        }
    }

    public static final class Memory extends TextHud {
        public Memory() { super("memory", "Memory", "Java memory in use.", false, 0.994, 0.08, 1, 0); }
        @Override protected long refreshMs() { return 1000; }
        @Override protected String value(boolean preview) {
            Runtime r = Runtime.getRuntime();
            long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
            return used + " / " + max + " MB";
        }
    }

    public static final class Server extends TextHud {
        public Server() { super("server", "Server", "The server address you're on.", false, 0.5, 0.005, 0.5, 0); }
        @Override protected long refreshMs() { return 1000; }
        @Override protected String value(boolean preview) {
            Minecraft mc = mc();
            if (mc.hasSingleplayerServer()) return "Singleplayer";
            ServerData d = mc.getCurrentServer();
            return d == null ? (preview ? "play.example.net" : "") : d.ip;
        }
    }

    public static final class Day extends TextHud {
        public Day() { super("day", "Day counter", "Which in-game day it is.", false, 0.994, 0.045, 1, 0); }
        @Override protected long refreshMs() { return 1000; }
        @Override protected String value(boolean preview) {
            if (mc().level == null) return "Day 12";
            return "Day " + (mc().level.getOverworldClockTime() / 24000L + 1);
        }
    }

    public static final class PackDisplay extends TextHud {
        public PackDisplay() { super("pack", "Pack display", "The resource pack on top.", false, 0.994, 0.12, 1, 0); }
        @Override protected long refreshMs() { return 2000; }
        @Override protected String value(boolean preview) {
            String top = "Default";
            for (Pack p : mc().getResourcePackRepository().getSelectedPacks()) {
                if (!p.getId().equals("vanilla") && !p.getId().startsWith("fabric") && !p.isRequired()) top = p.getTitle().getString();
            }
            return top;
        }
    }

    public static final class Session extends TextHud {
        public Session() { super("session", "Session time", "How long you've been in this world or server.", false, 0.994, 0.155, 1, 0); }
        @Override protected long refreshMs() { return 1000; }
        @Override protected String value(boolean preview) {
            long s = (System.currentTimeMillis() - Stats.joinedAt) / 1000;
            return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                    : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
        }
    }

    public static final class SprintStatus extends TextHud {
        public SprintStatus() { super("sprint_status", "Sprint status", "Shows when you sprint or sneak (and if it's toggled).", false, 0.006, 0.97, 0, 1); }
        @Override protected String value(boolean preview) {
            Minecraft mc = mc();
            Player p = mc.player;
            if (p == null) return preview ? "Sprinting (Toggled)" : "";
            if (p.isShiftKeyDown()) return mc.options.toggleCrouch().get() && mc.options.keyShift.isDown() ? "Sneaking (Toggled)" : "Sneaking";
            if (p.isSprinting()) return mc.options.toggleSprint().get() ? "Sprinting (Toggled)" : "Sprinting";
            return preview ? "Sprinting (Toggled)" : "";
        }
    }

    public static final class BiomeHud extends TextHud {
        public BiomeHud() { super("biome", "Biome", "The biome you're standing in.", false, 0.994, 0.19, 1, 0); }
        @Override protected long refreshMs() { return 500; }
        @Override protected String value(boolean preview) {
            Player p = mc().player;
            if (p == null || mc().level == null) return "Cherry Grove";
            Holder<Biome> h = mc().level.getBiome(p.blockPosition());
            return h.unwrapKey().map(k -> pretty(k.identifier().getPath())).orElse("");
        }
    }

    /** How far you are from the build limit (top, or a limit you set for a server's map); red when close. */
    public static final class HeightLimit extends TextHud {
        final Setting.Num warn = add(new Setting.Num("Warn within", 5, 1, 30, 1).suffix(" blocks"));
        final Setting.Num custom = add(new Setting.Num("Custom limit", 0, 0, 320, 1).help("0 = the world's build limit; set it for maps with a lower one (e.g. Bed Wars)"));
        final Setting.Bool onlyNear = add(new Setting.Bool("Only when close", false));
        final Setting.Color warnColor = add(new Setting.Color("Warning colour", 0xFFFF5555));
        private boolean close;
        public HeightLimit() { super("height_limit", "Height limit", "Blocks left before the build limit.", false, 0.5, 0.18, 0.5, 0); }
        @Override protected long refreshMs() { return 100; }
        @Override protected int textColor() { return close ? warnColor.argb() : super.textColor(); }
        @Override protected String value(boolean preview) {
            Player p = mc().player;
            if (p == null || mc().level == null) { close = false; return "Height limit: 12 blocks"; }
            int top = custom.get() > 0 ? (int) Math.round(custom.get()) : mc().level.getMaxY();
            int left = top - p.blockPosition().getY();
            close = left <= warn.get();
            if (onlyNear.on() && !close) return preview ? "Height limit: " + left + " blocks" : "";
            return left <= 0 ? "At the height limit" : "Height limit: " + left + (left == 1 ? " block" : " blocks");
        }
    }

    /** Splash healing potions you carry (Pot PvP). */
    public static final class PotionCounter extends TextHud {
        final Setting.Choice count = add(new Setting.Choice("Count", "Healing", "Healing", "All splash", "All potions"));
        public PotionCounter() { super("potion_counter", "Potion counter", "How many healing potions you have left.", false, 0.994, 0.23, 1, 0); }
        @Override protected long refreshMs() { return 200; }
        @Override protected String value(boolean preview) {
            Player p = mc().player;
            if (p == null) return "14 pots";
            int n = 0;
            net.minecraft.world.entity.player.Inventory inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                net.minecraft.world.item.ItemStack st = inv.getItem(i);
                if (st.isEmpty()) continue;
                boolean splash = st.is(net.minecraft.world.item.Items.SPLASH_POTION);
                boolean potion = splash || st.is(net.minecraft.world.item.Items.POTION) || st.is(net.minecraft.world.item.Items.LINGERING_POTION);
                if (!potion) continue;
                if (count.is("All potions")) { n += st.getCount(); continue; }
                if (!splash) continue;
                if (count.is("All splash")) { n += st.getCount(); continue; }
                net.minecraft.world.item.alchemy.PotionContents c = st.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
                if (c == null) continue;
                boolean heal = false;
                for (net.minecraft.world.effect.MobEffectInstance e : c.getAllEffects())
                    if (e.getEffect().is(net.minecraft.world.effect.MobEffects.INSTANT_HEALTH)) heal = true;
                if (heal) n += st.getCount();
            }
            return n + (n == 1 ? " pot" : " pots");
        }
    }

    static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    static String pretty(String path) {
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("_")) { if (sb.length() > 0) sb.append(' '); sb.append(cap(w)); }
        return sb.toString();
    }
}
