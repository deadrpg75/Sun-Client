package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.gui.SunMainMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * FPS benchmark, only with -Dsun.bench=true: makes (or reuses) a superflat creative world, unlocks the
 * frame rate, then records every frame's time for a few seconds each looking ahead, straight down and straight up
 * (or at a crowd of armoured players with .crowd). Per view: average FPS, 1% and 0.1% lows, frame-time percentiles,
 * GC collections and pause time, heap and the client thread's allocation rate. -Dsun.bench.rounds=N repeats the
 * views and adds the median of the rounds. Results go to the log and bench.txt in the instance, then the game quits.
 */
public final class Bench {
    public static boolean enabled() { return Boolean.getBoolean("sun.bench"); }

    /** Server-like load: armored, enchanted, name-tagged player-sized mobs all around (like a duel lobby). */
    private static final boolean CROWD = Boolean.getBoolean("sun.bench.crowd");
    /**
     * Crowded PvP with real player entities: 30 client-side players (Steve/Alex skins, name tags, enchanted diamond
     * armour and swords, swinging) in rings in front of you, so everything Sun Client adds to players renders too.
     */
    private static final boolean PLAYERS = Boolean.getBoolean("sun.bench.players");
    private final List<net.minecraft.client.entity.EntityOtherPlayerMP> fakes = new ArrayList<net.minecraft.client.entity.EntityOtherPlayerMP>();
    private long lastSwing;

    /** -Dsun.bench.fullscreen=N: in the bench world, switch fullscreen N times (3 s apart) and quit. */
    private static final int FS_TEST = Integer.getInteger("sun.bench.fullscreen", 0);
    private int toggles;
    /** "Forward with some elements in sight": houses, trees, walls, water and a few armored players in front. */
    private static final boolean SCENE = Boolean.getBoolean("sun.bench.scene");
    /** -Dsun.bench.bedwars=true: a void Bedwars map (team islands, bridges, generators with holograms and items, mid),
     *  16 players in team armour fighting and moving, a sidebar scoreboard and chat; views "bw" (looking at mid) and
     *  "bw-turn" (turning like in a fight). */
    private static final boolean BEDWARS = Boolean.getBoolean("sun.bench.bedwars");
    /**
     * -Dsun.bench.ab=id,id: A/B inside one run, so both sides see the same machine load and temperature. Rounds
     * alternate between the Solar mods as configured ("A") and these module ids switched off ("B"); the report has a
     * median per side. Example: -Dsun.bench.ab=hitboxes,waypoints measures what those two cost.
     */
    private static final String AB = System.getProperty("sun.bench.ab", "");
    private static final int ROUNDS = Math.max(AB.isEmpty() ? 1 : 2, Integer.getInteger("sun.bench.rounds", AB.isEmpty() ? 1 : 6));
    private static String side(int round) { return AB.isEmpty() ? "" : round % 2 == 0 ? "A" : "B"; }
    private final java.util.Map<com.sunclient.module.Module, Boolean> abWas = new java.util.HashMap<com.sunclient.module.Module, Boolean>();
    private final java.util.Map<com.sunclient.module.setting.BoolSetting, Boolean> abSettingWas = new java.util.HashMap<com.sunclient.module.setting.BoolSetting, Boolean>();
    private void applySide(int round) {
        if (AB.isEmpty()) return;
        for (String id : AB.split(",")) {
            id = id.trim();
            if (id.equals("@spread_occlusion")) { EntityOcclusion.spread = round % 2 == 0; continue; }
            // "module.setting" switches one on/off setting of a module instead of the whole module
            String setting = id.indexOf('.') > 0 ? id.substring(id.indexOf('.') + 1) : null;
            String mod = setting != null ? id.substring(0, id.indexOf('.')) : id;
            for (com.sunclient.module.Module m : SunClient.modules.all()) {
                if (!m.getId().equals(mod)) continue;
                if (setting == null) {
                    if (!abWas.containsKey(m)) abWas.put(m, m.isEnabled());
                    m.setEnabled(round % 2 == 0 && abWas.get(m));
                    continue;
                }
                for (com.sunclient.module.setting.Setting<?> s : m.getSettings()) {
                    if (!(s instanceof com.sunclient.module.setting.BoolSetting) || !s.getId().equals(setting)) continue;
                    com.sunclient.module.setting.BoolSetting b = (com.sunclient.module.setting.BoolSetting) s;
                    if (!abSettingWas.containsKey(b)) abSettingWas.put(b, b.on());
                    b.set(round % 2 == 0 && abSettingWas.get(b));
                }
            }
        }
    }
    /** Seconds of settling per view before frames count (chunk rebuilds after turning, JIT). */
    private static final long SETTLE_MS = Long.getLong("sun.bench.settleMs", 2500L);

    private void buildScene() {
        for (String cmd : sceneCommands()) mc.thePlayer.sendChatMessage(cmd);
    }

    /** The bench scene as commands, relative to the player (also used by FpsFinder). */
    static java.util.List<String> sceneCommands() {
        java.util.List<String> c = new java.util.ArrayList<String>();
        for (int i = 0; i < 6; i++) {                                // houses: planks shell, glass windows, roof
            int x = -30 + i * 11, z = 14 + (i % 2) * 8;
            c.add(String.format("/fill ~%d ~ ~%d ~%d ~4 ~%d planks 0 hollow", x, z, x + 6, z + 6));
            c.add(String.format("/fill ~%d ~1 ~%d ~%d ~2 ~%d glass", x + 2, z, x + 4, z));
            c.add(String.format("/fill ~%d ~5 ~%d ~%d ~5 ~%d stonebrick", x - 1, z - 1, x + 7, z + 7));
        }
        for (int i = 0; i < 8; i++) {                                // trees
            int x = -26 + i * 8, z = 32 + (i % 3) * 3;
            c.add(String.format("/fill ~%d ~3 ~%d ~%d ~6 ~%d leaves", x - 2, z - 2, x + 2, z + 2));
            c.add(String.format("/fill ~%d ~ ~%d ~%d ~5 ~%d log", x, z, x, z));
        }
        c.add("/fill ~-20 ~ ~44 ~20 ~6 ~44 cobblestone");               // wall far back
        c.add("/fill ~-6 ~-1 ~6 ~6 ~-1 ~10 water");                     // pool in front (animated)
        String armor = "Equipment:[{id:diamond_sword},{id:diamond_boots},{id:iron_leggings},{id:diamond_chestplate},{id:diamond_helmet}]";
        for (int i = 0; i < 8; i++) {
            c.add(String.format(java.util.Locale.ROOT, "/summon Zombie ~%d ~ ~%d {NoAI:1,PersistenceRequired:1,CustomName:\"Player%d\",CustomNameVisible:1,%s}",
                    -14 + i * 4, 4 + (i % 2) * 3, i, armor));
        }
        return c;
    }

    private boolean built;

    private void holdPlayer() {
        mc.thePlayer.capabilities.isFlying = false;
        if (mc.thePlayer.posY < 60 || mc.thePlayer.posZ < 3) mc.thePlayer.setPosition(0.5, 69, 4.5);
    }

    private void buildBedwars() {
        mc.thePlayer.capabilities.isFlying = true;
        mc.thePlayer.setPosition(0.5, 69, 4.5);
        for (String cmd : bedwarsCommands()) mc.thePlayer.sendChatMessage(cmd);
    }

    /** Island at (x, z): team wool, a clay rim, bed, generator with an item pile and a hologram. */
    private static void island(java.util.List<String> c, int x, int z, int wool) {
        c.add(String.format("/fill %d 67 %d %d 68 %d stained_hardened_clay %d", x - 5, z - 5, x + 5, z + 5, wool));
        c.add(String.format("/fill %d 68 %d %d 68 %d wool %d", x - 4, z - 4, x + 4, z + 4, wool));
        c.add(String.format("/fill %d 66 %d %d 66 %d end_stone", x - 3, z - 3, x + 3, z + 3));
        c.add(String.format("/setblock %d 69 %d bed 2", x, z - 1));            // bed behind, defended with obsidian
        c.add(String.format("/setblock %d 69 %d bed 10", x, z - 2));
        c.add(String.format("/fill %d 69 %d %d 70 %d obsidian", x - 1, z - 3, x + 1, z - 3));
        c.add(String.format("/setblock %d 69 %d chest", x + 3, z - 2));
        c.add(String.format("/setblock %d 69 %d ender_chest", x - 3, z - 2));
        for (int i = 0; i < 4; i++)
            c.add(String.format(java.util.Locale.ROOT, "/summon Item %.1f 69.2 %.1f {Item:{id:%s,Count:%d},Age:-32768,PickupDelay:32767}",
                    x + 3.5 + (i % 2) * 0.4, z + 3.5 + (i / 2) * 0.4, i < 3 ? "iron_ingot" : "gold_ingot", 8 + i));
    }

    static java.util.List<String> bedwarsCommands() {
        java.util.List<String> c = new java.util.ArrayList<String>();
        int[][] islands = {{0, 0, 14}, {-42, 42, 11}, {42, 42, 5}, {-42, 84, 4}, {42, 84, 10}, {0, 104, 1}, {-80, 84, 2}, {80, 42, 6}};
        for (int[] i : islands) island(c, i[0], i[1], i[2]);
        c.add("/fill -7 66 40 7 68 54 end_stone");                    // mid
        c.add("/fill -3 69 44 3 72 50 stone 0 hollow");
        c.add("/fill -2 73 45 2 73 49 glowstone");
        c.add("/fill -1 69 52 1 69 52 emerald_block");
        for (int sx = -1; sx <= 1; sx += 2) {                         // diamond islands
            c.add(String.format("/fill %d 66 %d %d 68 %d stone 6", sx * 24 - 3, 20, sx * 24 + 3, 26));
            c.add(String.format("/setblock %d 69 %d diamond_block", sx * 24, 23));
            c.add(String.format(java.util.Locale.ROOT, "/summon ArmorStand %d.5 70.8 23.5 {Invisible:1,NoGravity:1,Marker:1,CustomName:\"Diamond II\",CustomNameVisible:1}", sx * 24));
            c.add(String.format(java.util.Locale.ROOT, "/summon ArmorStand %d.5 70.5 23.5 {Invisible:1,NoGravity:1,Marker:1,CustomName:\"Spawns in 23 seconds\",CustomNameVisible:1}", sx * 24));
        }
        c.add("/summon ArmorStand 0.5 71.3 52.5 {Invisible:1,NoGravity:1,Marker:1,CustomName:\"Emerald II\",CustomNameVisible:1}");
        c.add("/summon ArmorStand 0.5 71.0 52.5 {Invisible:1,NoGravity:1,Marker:1,CustomName:\"Spawns in 41 seconds\",CustomNameVisible:1}");
        c.add("/fill 0 68 6 0 68 39 wool 14");                         // bridges
        c.add("/fill -36 68 42 -8 68 42 wool 11");
        c.add("/fill 8 68 46 36 68 46 wool 5");
        c.add("/fill -1 68 55 -1 68 98 wool 4");
        c.add("/fill 2 68 8 9 68 8 wool 14");
        c.add("/scoreboard objectives add bw dummy BED WARS");
        c.add("/scoreboard objectives setdisplay sidebar bw");
        String[] lines = {"Red", "Blue", "Green", "Yellow", "Aqua", "White", "Pink", "Gray", "Diamond_II_4:12", "Kills_7", "Final_Kills_3", "Beds_Broken_1"};
        for (int i = 0; i < lines.length; i++) c.add("/scoreboard players set " + lines[i] + " bw " + (lines.length - i));
        c.add("/gamerule doDaylightCycle false");
        c.add("/time set 6000");
        c.add("/gamerule doMobSpawning false");                     // a Bedwars map has no wild mobs
        c.add("/difficulty peaceful");
        return c;
    }

    private static final int[] TEAM_RGB = {0xB02E26, 0x3C44AA, 0x5E7C16, 0xFED83D};
    private final List<double[]> paths = new ArrayList<double[]>();

    private void spawnBedwarsPlayers() {
        net.minecraft.client.multiplayer.WorldClient w = mc.theWorld;
        // x, z, team, move kind (0 = still, 1 = strafe, 2 = walk along the bridge)
        double[][] spots = {{-2, 44, 0, 1}, {2, 45, 1, 1}, {-4, 48, 2, 1}, {4, 49, 3, 1}, {0, 42, 1, 1}, {1, 51, 0, 1},
                {0.5, 20, 0, 2}, {0.5, 30, 1, 2}, {1.5, 10, 1, 1}, {-0.5, 12, 0, 1}, {-20, 42.5, 2, 2}, {22, 46.5, 3, 2},
                {-42, 42, 2, 0}, {42, 42, 3, 0}, {-24, 23, 1, 1}, {24, 23, 3, 1}, {-1, 70, 0, 2}, {-42, 92, 1, 0}};
        int n = 0;
        int limit = Integer.getInteger("sun.bench.bwPlayers", spots.length);
        for (double[] sp : spots) {
            if (n >= limit) break;
            com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                    java.util.UUID.nameUUIDFromBytes(("SunBedwars" + n).getBytes()), "Bedwars" + n);
            net.minecraft.client.entity.EntityOtherPlayerMP p = new net.minecraft.client.entity.EntityOtherPlayerMP(w, gp);
            p.setPositionAndRotation(sp[0], 69, sp[1], 180, 0);
            int team = (int) sp[2];
            p.setCurrentItemOrArmor(0, n % 3 == 0 ? ench(net.minecraft.init.Items.diamond_sword, net.minecraft.enchantment.Enchantment.sharpness, 1)
                    : new net.minecraft.item.ItemStack(n % 3 == 1 ? net.minecraft.init.Items.iron_sword : net.minecraft.init.Items.stone_sword));
            p.setCurrentItemOrArmor(1, n % 2 == 0 ? new net.minecraft.item.ItemStack(net.minecraft.init.Items.iron_boots) : leather(net.minecraft.init.Items.leather_boots, team));
            p.setCurrentItemOrArmor(2, n % 2 == 0 ? new net.minecraft.item.ItemStack(net.minecraft.init.Items.iron_leggings) : leather(net.minecraft.init.Items.leather_leggings, team));
            p.setCurrentItemOrArmor(3, leather(net.minecraft.init.Items.leather_chestplate, team));
            p.setCurrentItemOrArmor(4, leather(net.minecraft.init.Items.leather_helmet, team));
            if (Boolean.getBoolean("sun.bench.bwEnchanted") && team % 2 == 1)   // a team with the armour upgrade
                for (int slot = 1; slot <= 4; slot++) p.getEquipmentInSlot(slot).addEnchantment(net.minecraft.enchantment.Enchantment.protection, 1);
            w.addEntityToWorld(-2000 - n, p);
            fakes.add(p);
            paths.add(sp);
            n++;
        }
    }

    private static net.minecraft.item.ItemStack leather(net.minecraft.item.Item item, int team) {
        net.minecraft.item.ItemStack s = new net.minecraft.item.ItemStack(item);
        ((net.minecraft.item.ItemArmor) item).setColor(s, TEAM_RGB[team]);
        return s;
    }

    private long lastMove;
    /** Server-like movement updates (every 50 ms, interpolated by the client) and swings, like a fight. */
    private void moveBedwars(long now) {
        if (now - lastMove < 50 || fakes.isEmpty()) return;
        lastMove = now;
        double t = now / 1000.0;
        for (int i = 0; i < fakes.size(); i++) {
            net.minecraft.client.entity.EntityOtherPlayerMP p = fakes.get(i);
            double[] sp = paths.get(i);
            double x = sp[0], z = sp[1];
            if (sp[3] == 1) { x += Math.sin(t * 2.1 + i) * 1.6; z += Math.cos(t * 1.7 + i) * 1.2; }
            if (sp[3] == 2) { if (sp[0] == 0.5 || sp[0] == -1) z += Math.sin(t * 0.6 + i) * 8; else x += Math.sin(t * 0.6 + i) * 8; }
            float yaw = (float) ((t * 90 + i * 40) % 360) - 180;
            p.setPositionAndRotation2(x, 69, z, yaw, 0, 3, false);
            p.rotationYawHead = yaw;
            if ((i + (int) (t * 4)) % 3 == 0 && sp[3] == 1) p.swingItem();
        }
    }

    private void spawnCrowd() {
        String armor = "Equipment:[{id:diamond_sword,tag:{ench:[{id:16,lvl:5}]}},{id:diamond_boots,tag:{ench:[{id:0,lvl:4}]}},"
                + "{id:diamond_leggings,tag:{ench:[{id:0,lvl:4}]}},{id:diamond_chestplate,tag:{ench:[{id:0,lvl:4}]}},{id:diamond_helmet,tag:{ench:[{id:0,lvl:4}]}}]";
        int n = 0;
        for (int ring = 0; ring < 3; ring++) {
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * 2 * i / 10 + ring * 0.3, r = 4 + ring * 5;
                String cmd = String.format(java.util.Locale.ROOT, "/summon Zombie ~%.1f ~ ~%.1f {NoAI:1,PersistenceRequired:1,CustomName:\"Player%d\",CustomNameVisible:1,%s}",
                        Math.sin(a) * r, Math.cos(a) * r + 8, n++, armor);
                mc.thePlayer.sendChatMessage(cmd);
            }
        }
    }

    /**
     * -Dsun.bench.lobby=N: a server lobby around you: N armoured players walking about, N/2 floating text lines
     * (armour stands), dropped items and a coloured scoreboard that changes. Works with every view.
     */
    private static final int LOBBY = Integer.getInteger("sun.bench.lobby", 0);
    private final java.util.Random rnd = new java.util.Random(7);
    private double lobbyX, lobbyZ;

    private void spawnLobby() {
        net.minecraft.client.multiplayer.WorldClient w = mc.theWorld;
        lobbyX = mc.thePlayer.posX; lobbyZ = mc.thePlayer.posZ;
        net.minecraft.item.Item[] held = {net.minecraft.init.Items.diamond_sword, net.minecraft.init.Items.bow, net.minecraft.init.Items.compass, net.minecraft.init.Items.name_tag};
        for (int i = 0; i < LOBBY; i++) {
            com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("SunLobby" + i).getBytes()), "Lobby" + i);
            net.minecraft.client.entity.EntityOtherPlayerMP p = new net.minecraft.client.entity.EntityOtherPlayerMP(w, gp);
            double px = lobbyX + rnd.nextInt(41) - 20, pz = lobbyZ + rnd.nextInt(41) - 20;
            p.setPositionAndRotation(px, w.getHeight(new net.minecraft.util.BlockPos(px, 0, pz)).getY(), pz, rnd.nextInt(360), 0);
            p.setCurrentItemOrArmor(0, ench(held[i % held.length], net.minecraft.enchantment.Enchantment.sharpness, 1));
            if (i % 3 == 0) p.setCurrentItemOrArmor(3, ench(net.minecraft.init.Items.diamond_chestplate, net.minecraft.enchantment.Enchantment.protection, 4));
            w.addEntityToWorld(-5000 - i, p);
            if (Boolean.getBoolean("sun.bench.still")) {
                p.setPositionAndRotation(lobbyX + i % 10 * 1.3 - 6, mc.thePlayer.posY + i / 10 * 2.6, lobbyZ + 5 + i / 10 * 1.5, i * 37 % 360, i % 5 * 10 - 20);
                p.rotationYawHead = p.rotationYaw + 20; p.renderYawOffset = p.rotationYaw; p.prevRenderYawOffset = p.rotationYaw; p.prevRotationYawHead = p.rotationYawHead;
                if (i % 4 == 1) p.setSneaking(true);
                p.setCurrentItemOrArmor(1 + i % 4, ench(new net.minecraft.item.Item[]{net.minecraft.init.Items.iron_boots, net.minecraft.init.Items.leather_leggings, net.minecraft.init.Items.diamond_chestplate, net.minecraft.init.Items.golden_helmet}[i % 4], net.minecraft.enchantment.Enchantment.protection, 1));
            }
            fakes.add(p);
            net.minecraft.scoreboard.Scoreboard sb = w.getScoreboard();
            net.minecraft.scoreboard.ScorePlayerTeam t = sb.getTeam("lob" + i % 12) != null ? sb.getTeam("lob" + i % 12) : sb.createTeam("lob" + i % 12);
            t.setNamePrefix("\u00a77[\u00a7bPro" + i % 12 + "\u00a77] \u00a7a");
            sb.addPlayerToTeam("Lobby" + i, t.getRegisteredName());
        }
        if (Boolean.getBoolean("sun.bench.wall"))            // a stone wall (client only) hiding half the crowd, with a window
            for (int x = -9; x <= 0; x++) for (int y = 0; y < 7; y++) if (x != -4 || y != 1)
                w.setBlockState(new net.minecraft.util.BlockPos(lobbyX + x, mc.thePlayer.posY + y, lobbyZ + 3.5), net.minecraft.init.Blocks.stone.getDefaultState());
        for (int i = 0; i < LOBBY / 2; i++) {
            net.minecraft.entity.item.EntityArmorStand a = new net.minecraft.entity.item.EntityArmorStand(w,
                    lobbyX + (i / 6 * 5) % 40 - 20, mc.thePlayer.posY + i % 6 * 0.3, lobbyZ + 6 + i / 6);
            a.setInvisible(true);
            a.setCustomNameTag("\u00a7e\u00a7lDUELS \u00a77Line \u00a7f" + i);
            a.setAlwaysRenderNameTag(true);
            w.addEntityToWorld(-7000 - i, a);
        }
        net.minecraft.scoreboard.Scoreboard sb = w.getScoreboard();
        net.minecraft.scoreboard.ScoreObjective o = sb.addScoreObjective("sunlobby", net.minecraft.scoreboard.IScoreObjectiveCriteria.DUMMY);
        o.setDisplayName("\u00a7b\u00a7lPractice");
        sb.setObjectiveInDisplaySlot(1, o);
        SunClient.LOG.info("BENCH lobby at {} {} {}: {} players", lobbyX, mc.thePlayer.posY, lobbyZ, fakes.size());
        for (int i = 0; i < 13; i++) sb.getValueFromObjective("\u00a7" + Integer.toHexString(i) + "\u00a7fOnline: \u00a7b" + i * 37, o).setScorePoints(i);
    }

    /** Every tick the lobby players take a step, as position packets would make them. */
    private void walkLobby() {
        for (int i = 0; i < fakes.size() && LOBBY > 0; i++) {
            net.minecraft.client.entity.EntityOtherPlayerMP p = fakes.get(i);
            float yaw = p.rotationYaw + rnd.nextInt(21) - 10;
            if (Math.abs(p.posX - lobbyX) > 22 || Math.abs(p.posZ - lobbyZ) > 22)
                yaw = (float) Math.toDegrees(Math.atan2(-(lobbyX - p.posX), lobbyZ - p.posZ));
            double s = i % 4 == 0 ? 0 : 0.25;
            p.setPositionAndRotation2(p.posX - Math.sin(Math.toRadians(yaw)) * s, p.posY, p.posZ + Math.cos(Math.toRadians(yaw)) * s, yaw, 0, 3, false);
            p.setRotationYawHead(yaw);
            if (rnd.nextInt(20) == 0) p.swingItem();
        }
    }

    private void spawnPlayers() {
        net.minecraft.client.multiplayer.WorldClient w = mc.theWorld;
        int n = 0;
        for (int ring = 0; ring < 3; ring++) {
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * 2 * i / 10 + ring * 0.3, r = 4 + ring * 5;
                com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                        java.util.UUID.nameUUIDFromBytes(("SunBench" + n).getBytes()), "Player" + n);
                net.minecraft.client.entity.EntityOtherPlayerMP p = new net.minecraft.client.entity.EntityOtherPlayerMP(w, gp);
                double x = mc.thePlayer.posX + Math.sin(a) * r, z = mc.thePlayer.posZ + Math.cos(a) * r + 8;
                float yaw = (float) Math.toDegrees(Math.atan2(-(mc.thePlayer.posX - x), mc.thePlayer.posZ - z));
                p.setPositionAndRotation(x, mc.thePlayer.posY, z, yaw, 0);
                p.rotationYawHead = yaw;
                p.renderYawOffset = yaw;
                p.setCurrentItemOrArmor(0, ench(net.minecraft.init.Items.diamond_sword, net.minecraft.enchantment.Enchantment.sharpness, 5));
                p.setCurrentItemOrArmor(1, ench(net.minecraft.init.Items.diamond_boots, net.minecraft.enchantment.Enchantment.protection, 4));
                p.setCurrentItemOrArmor(2, ench(net.minecraft.init.Items.diamond_leggings, net.minecraft.enchantment.Enchantment.protection, 4));
                p.setCurrentItemOrArmor(3, ench(net.minecraft.init.Items.diamond_chestplate, net.minecraft.enchantment.Enchantment.protection, 4));
                p.setCurrentItemOrArmor(4, ench(net.minecraft.init.Items.diamond_helmet, net.minecraft.enchantment.Enchantment.protection, 4));
                w.addEntityToWorld(-1000 - n, p);
                fakes.add(p);
                n++;
            }
        }
    }

    private static net.minecraft.item.ItemStack ench(net.minecraft.item.Item item, net.minecraft.enchantment.Enchantment e, int level) {
        net.minecraft.item.ItemStack s = new net.minecraft.item.ItemStack(item);
        s.addEnchantment(e, level);
        return s;
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private int phase = -1;
    private long phaseStart;
    private final StringBuilder report = new StringBuilder();
    private int lastFps = -1;
    private final List<Integer> samples = new ArrayList<Integer>();
    private static final long VIEW_MS = Long.getLong("sun.bench.viewMs", 11000L);
    private static final long CROWD_MS = Long.getLong("sun.bench.crowdMs", 30000L);
    private long lastSample;
    private static final String[] VIEWS = BEDWARS ? System.getProperty("sun.bench.views", "bw,bw-turn").split(",") : PLAYERS ? new String[]{"players"} : CROWD ? new String[]{"crowd"}
            : System.getProperty("sun.bench.views", "forward,ground,sky").split(",");
    private static float pitch(String view) { return "ground".equals(view) ? 90 : "sky".equals(view) ? -90 : view.startsWith("bw") ? 8 : 0; }

    /**
     * Views that move like a player does: "turn" stands still and sweeps the camera, "move" sprints and jumps
     * while turning (a wide circle). Standing still hides everything the game only does when the camera moves.
     */
    private void steer(String view, long nowNs) {
        net.minecraft.client.entity.EntityPlayerSP p = mc.thePlayer;
        boolean move = "move".equals(view), turn = move || "turn".equals(view);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), move);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), move && nowNs / 1_000_000_000L % 3 == 0);
        if (move && p.onGround) p.setSprinting(true);
        float step = turn && lastSteerNs != 0 ? (float) Math.min(0.1, (nowNs - lastSteerNs) / 1e9) * 60f : 0f;   // 60 degrees a second
        lastSteerNs = nowNs;
        if (turn) { p.rotationYaw += step; p.prevRotationYaw += step; }
        else p.rotationYaw = "bw-turn".equals(view) ? (float) (Math.sin(nowNs / 9e8) * 75) : 0;
        p.rotationPitch = p.prevRotationPitch = turn ? 5 : pitch(view);
    }
    private long lastSteerNs;

    /** Every frame's time in ms while a view is measured. */
    private float[] frames = new float[1 << 16];
    /** Per frame: bit 1 = a client tick ran in it, bit 2 = the HUD cache redrew. */
    private byte[] kinds = new byte[1 << 16];
    private int ticksSinceFrame, lastRedraws;
    private int frameCount;
    private long lastFrameNs, measureStartNs;
    private boolean measuring;
    private final GcWatch gc = new GcWatch();
    private long allocStart = -1;
    /** results[view][round] */
    private final List<List<Result>> results = new ArrayList<List<Result>>();

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase == TickEvent.Phase.START) ticksSinceFrame++;
        if (e.phase == TickEvent.Phase.START && phase >= 1 && !Boolean.getBoolean("sun.bench.still")) walkLobby();
        // -Dsun.bench.chat=N: N chat lines a second (colour codes, capitals) while measuring, like a busy server
        if (e.phase == TickEvent.Phase.START && CHAT > 0 && measuring && mc.ingameGUI != null) {
            chatDebt += CHAT / 20.0;
            for (; chatDebt >= 1; chatDebt--)
                mc.ingameGUI.getChatGUI().printChatMessage(new net.minecraft.util.ChatComponentText(
                        "\u00a77[\u00a7bVIP\u00a77] \u00a7aPlayer" + (chatLine % 97) + "\u00a7f: \u00a7eGG \u00a7cWP \u00a76Line " + (chatLine++)));
        }
    }
    private static final int CHAT = Integer.getInteger("sun.bench.chat", BEDWARS ? 3 : 0);
    private double chatDebt;
    private int chatLine;

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        long nowNs = System.nanoTime();
        if (measuring) {
            if (frameCount == frames.length) { frames = Arrays.copyOf(frames, frames.length * 2); kinds = Arrays.copyOf(kinds, kinds.length * 2); }
            kinds[frameCount] = (byte) ((ticksSinceFrame > 0 ? 1 : 0) | (HudCache.redraws != lastRedraws ? 2 : 0));
            frames[frameCount++] = (nowNs - lastFrameNs) / 1e6f;
        }
        ticksSinceFrame = 0;
        lastRedraws = HudCache.redraws;
        lastFrameNs = nowNs;
        long now = System.currentTimeMillis();
        if (phase == -1) {
            if (!(mc.currentScreen instanceof SunMainMenu)) return;
            phase = 0;
            mc.gameSettings.limitFramerate = 260;          // unlimited
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            mc.gameSettings.pauseOnLostFocus = false;
            com.sunclient.module.mods.Performance perf = com.sunclient.module.mods.Performance.INSTANCE;
            if (perf != null) perf.unfocusedFps.set(0.0);      // the test window isn't in front
            mc.displayGuiScreen(null);
            net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(4242L,
                    net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
            ws.enableCommands();
            if (BEDWARS) ws.setWorldName("2;0;1;");          // void superflat, like a Bedwars map
            mc.launchIntegratedServer(BEDWARS ? "sun-bench-bedwars" : PLAYERS ? "sun-bench-players" : CROWD ? "sun-bench-crowd" : SCENE ? "sun-bench-scene" : "sun-bench", "Sun Bench", ws);
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (phase == 0) {                                            // world just loaded
            phase = 1;
            phaseStart = now;
            if (CROWD) spawnCrowd();
            if (PLAYERS) spawnPlayers();
            if (SCENE) buildScene();
            if (BEDWARS) { mc.thePlayer.capabilities.isFlying = true; mc.thePlayer.sendChatMessage("/tp @p 0.5 69 0.5"); mc.thePlayer.sendChatMessage("/setworldspawn 0 69 0"); }
            for (int v = 0; v < VIEWS.length; v++) results.add(new ArrayList<Result>());
            return;
        }
        if (phase == 1 && FS_TEST > 0) {                             // fullscreen stress test: toggle, then quit
            if (now - phaseStart > 3000) {
                phaseStart = now;
                if (toggles++ >= FS_TEST) { SunClient.LOG.info("FSTEST done, {} toggles", FS_TEST); mc.shutdown(); return; }
                SunClient.LOG.info("FSTEST toggle {}", toggles);
                mc.toggleFullscreen();
            }
            return;
        }
        if (phase == 1) {                                            // warm up: let chunks build
            mc.thePlayer.rotationPitch = 0;
            if (BEDWARS) {
                if (!built && now - phaseStart > 2500) { built = true; buildBedwars(); }     // chunks around 0,0 have loaded by now
                if (built) holdPlayer();
                if (fakes.isEmpty() && now - phaseStart > 4000) spawnBedwarsPlayers();
            }
            // the server places the player a moment after the world appears: spawn the lobby round where they really are
            if (LOBBY > 0 && fakes.isEmpty() && now - phaseStart > 4000) spawnLobby();
            if (now - phaseStart > Long.getLong("sun.bench.warmMs", 12000L)) { phase = 2; phaseStart = now; reset(); applySide(0); }
            return;
        }
        int step = phase - 2, view = step % VIEWS.length, round = step / VIEWS.length;
        if (round >= ROUNDS) return;
        steer(VIEWS[view], nowNs);
        if (!measuring && now - phaseStart > SETTLE_MS) {           // settle per view, then count every frame
            measuring = true;
            measureStartNs = nowNs;
            gc.start();
            if (Boolean.getBoolean("sun.bench.sample")) StackSampler.start(VIEWS[view] + side(round));
            allocStart = allocatedBytes();
        }
        if (BEDWARS) { holdPlayer(); moveBedwars(now); }
        if (PLAYERS && now - lastSwing > 250) {                     // PvP: a few of them swing every 250 ms
            lastSwing = now;
            for (int i = (int) (now / 250 % 3); i < fakes.size(); i += 3) fakes.get(i).swingItem();
        }
        int fps = Minecraft.getDebugFPS();
        if (measuring && now - lastSample >= 1000 && fps != lastFps) {
            lastSample = now;
            lastFps = fps;
            samples.add(fps);
        }
        if (now - phaseStart > (CROWD || PLAYERS ? CROWD_MS : VIEW_MS)) {
            if (Boolean.getBoolean("sun.bench.shot"))         // a picture per view and side (needs fboEnable in a hidden window)
                net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.mcDataDir, "bench-" + VIEWS[view] + "-r" + (round + 1) + side(round) + ".png",
                        mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            Result r = summarise(VIEWS[view], round, nowNs);
            StackSampler.stop();
            if (LOBBY > 0) SunClient.LOG.info("BENCH hidden behind walls{}: {} of {}", side(round), EntityOcclusion.hiddenCount(), mc.theWorld.loadedEntityList.size());
            if (Boolean.getBoolean("sun.bench.shots"))
                net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.mcDataDir, "bench-" + VIEWS[view] + "-" + round + side(round) + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            results.get(view).add(r);
            String line = r.line();
            SunClient.LOG.info(line);
            report.append(line).append('\n');
            phase++;
            phaseStart = now;
            reset();
            applySide((phase - 2) / VIEWS.length);
            if (phase - 2 >= VIEWS.length * ROUNDS) finish();
        }
    }

    private Result summarise(String view, int round, long nowNs) {
        Result r = new Result();
        r.view = view;
        r.round = round;
        r.side = side(round);
        int n = frameCount;
        double[] sum = new double[4];
        int[] cnt = new int[4];
        for (int i = 0; i < n; i++) { sum[kinds[i]] += frames[i]; cnt[kinds[i]]++; }
        StringBuilder split = new StringBuilder();
        String[] names = {"plain", "tick", "hud", "tick+hud"};
        for (int k = 0; k < 4; k++) if (cnt[k] > 0)
            split.append(String.format(Locale.ROOT, "%s%s %.1f%% %.2f ms", split.length() > 0 ? ", " : "", names[k], 100.0 * cnt[k] / Math.max(1, n), sum[k] / cnt[k]));
        r.split = split.toString();
        if (Boolean.getBoolean("sun.bench.dump")) dump(view, round, n);
        float[] f = Arrays.copyOf(frames, n);
        Arrays.sort(f);
        double seconds = (nowNs - measureStartNs) / 1e9;
        r.frames = n;
        r.avg = seconds > 0 ? n / seconds : 0;
        r.low1 = lowFps(f, 0.01);
        r.low01 = lowFps(f, 0.001);
        r.p50 = pct(f, 0.50);
        r.p95 = pct(f, 0.95);
        r.p99 = pct(f, 0.99);
        r.p999 = pct(f, 0.999);
        r.maxMs = n == 0 ? 0 : f[n - 1];
        java.util.Collections.sort(samples);
        r.median = samples.isEmpty() ? 0 : samples.get(samples.size() / 2);
        r.gcCount = gc.count();
        r.gcMs = gc.totalMs();
        r.gcMaxMs = gc.maxMs();
        long alloc = allocatedBytes();
        r.allocMBs = allocStart >= 0 && alloc >= 0 && seconds > 0 ? (alloc - allocStart) / 1048576.0 / seconds : -1;
        java.lang.management.MemoryUsage heap = java.lang.management.ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        r.heapUsedMB = heap.getUsed() / 1048576;
        r.heapCommittedMB = heap.getCommitted() / 1048576;
        r.entities = mc.theWorld == null ? 0 : mc.theWorld.loadedEntityList.size();
        return r;
    }

    /** -Dsun.bench.dump=true: every frame's time (ms) and kind to bench-frames-<view>-<round>.tsv (analysis). */
    private void dump(String view, int round, int n) {
        try {
            java.io.Writer w = new java.io.BufferedWriter(new FileWriter(new File(mc.mcDataDir, "bench-frames-" + view + "-" + (round + 1) + ".tsv")));
            for (int i = 0; i < n; i++) w.write(frames[i] + "\t" + kinds[i] + "\n");
            w.close();
        } catch (Exception ignored) {}
    }

    /** "x% low": the FPS of the average of the slowest x% of frames (the usual definition in frame-time tools). */
    private static double lowFps(float[] sorted, double fraction) {
        int n = sorted.length;
        if (n == 0) return 0;
        int k = Math.max(1, (int) Math.round(n * fraction));
        double sum = 0;
        for (int i = n - k; i < n; i++) sum += sorted[i];
        return 1000.0 / (sum / k);
    }

    private static double pct(float[] sorted, double p) {
        if (sorted.length == 0) return 0;
        return sorted[Math.min(sorted.length - 1, (int) Math.floor(p * sorted.length))];
    }

    private void reset() {
        lastFps = -1; lastSample = 0; samples.clear();
        measuring = false; frameCount = 0;
    }

    /** Bytes the client thread has allocated so far (HotSpot), or -1. */
    private static long allocatedBytes() {
        try {
            Object bean = java.lang.management.ManagementFactory.getThreadMXBean();
            Class<?> c = Class.forName("com.sun.management.ThreadMXBean");
            return (Long) c.getMethod("getThreadAllocatedBytes", long.class).invoke(bean, Thread.currentThread().getId());
        } catch (Throwable t) {
            return -1;
        }
    }

    private void finish() {
        StringBuilder head = new StringBuilder();
        head.append(Hardware.summary()).append('\n');
        head.append("display ").append(mc.displayWidth).append('x').append(mc.displayHeight)
                .append(", render distance ").append(mc.gameSettings.renderDistanceChunks)
                .append(", vbo ").append(mc.gameSettings.useVbo).append(", fbo ").append(mc.gameSettings.fboEnable)
                .append(", retina ").append(Retina.enabled()).append(", scale ").append(Retina.scale())
                .append(SCENE ? ", scene" : "").append(CROWD ? ", crowd" : "").append(PLAYERS ? ", players" : "").append(", rounds ").append(ROUNDS).append('\n');
        head.append("columns: avg FPS, 1% / 0.1% low FPS (mean of the slowest frames), frame time p50/p95/p99/p99.9/max ms, GC count / total ms / longest ms, client-thread allocation MB/s, heap used/committed MB\n");
        if (ROUNDS > 1) {
            report.append("MEDIAN OF ").append(ROUNDS).append(" ROUNDS")
                    .append(AB.isEmpty() ? "" : ", A = as configured, B = without " + AB).append("\n");
            for (String sd : AB.isEmpty() ? new String[]{""} : new String[]{"A", "B"}) {
                for (int v = 0; v < VIEWS.length; v++) {
                    List<Result> pick = new ArrayList<Result>();
                    for (Result r : results.get(v)) if (r.side.equals(sd)) pick.add(r);
                    Result m = Result.median(pick);
                    if (m == null) continue;
                    m.side = sd;
                    String line = m.line().replaceFirst("^BENCH", "MEDIAN");
                    SunClient.LOG.info(line);
                    report.append(line).append('\n');
                }
            }
        }
        report.insert(0, head);
        try {
            FileWriter w = new FileWriter(new File(mc.mcDataDir, "bench.txt"));
            w.write(report.toString());
            w.close();
        } catch (Exception ignored) {}
        gc.close();
        mc.shutdown();
    }

    static final class Result {
        String view, split = "", side = "";
        int round, frames, median, entities;
        double avg, low1, low01, p50, p95, p99, p999, maxMs, gcMs, gcMaxMs, allocMBs;
        long gcCount, heapUsedMB, heapCommittedMB;

        String line() {
            return String.format(Locale.ROOT,
                    "BENCH %-7s r%d%s  avg %5.0f  1%% %5.0f  0.1%% %5.0f  | ms p50 %.2f p95 %.2f p99 %.2f p99.9 %.2f max %.1f"
                            + "  | gc %d / %.0f ms / max %.0f ms  | alloc %.0f MB/s  heap %d/%d MB  | median %d  frames %d  entities %d",
                    view, round + 1, side.isEmpty() ? "" : " " + side, avg, low1, low01, p50, p95, p99, p999, maxMs, gcCount, gcMs, gcMaxMs, allocMBs,
                    heapUsedMB, heapCommittedMB, median, frames, entities) + (split.isEmpty() ? "" : "  | frames by kind: " + split);
        }

        /** Per-field median over the rounds (each column on its own). */
        static Result median(List<Result> rs) {
            if (rs.isEmpty()) return null;
            Result m = new Result();
            m.view = rs.get(0).view;
            m.round = -1;
            m.avg = med(rs, 0); m.low1 = med(rs, 1); m.low01 = med(rs, 2); m.p50 = med(rs, 3); m.p95 = med(rs, 4);
            m.p99 = med(rs, 5); m.p999 = med(rs, 6); m.maxMs = med(rs, 7); m.gcMs = med(rs, 8); m.gcMaxMs = med(rs, 9);
            m.allocMBs = med(rs, 10); m.gcCount = (long) med(rs, 11); m.heapUsedMB = (long) med(rs, 12);
            m.heapCommittedMB = (long) med(rs, 13); m.median = (int) med(rs, 14); m.frames = (int) med(rs, 15);
            m.entities = rs.get(rs.size() - 1).entities;
            m.split = rs.get(rs.size() / 2).split;               // one round's split, for a feel of where time goes
            return m;
        }

        private static double med(List<Result> rs, int field) {
            double[] v = new double[rs.size()];
            for (int i = 0; i < v.length; i++) v[i] = rs.get(i).field(field);
            Arrays.sort(v);
            return v.length % 2 == 1 ? v[v.length / 2] : (v[v.length / 2 - 1] + v[v.length / 2]) / 2;
        }

        private double field(int i) {
            switch (i) {
                case 0: return avg; case 1: return low1; case 2: return low01; case 3: return p50; case 4: return p95;
                case 5: return p99; case 6: return p999; case 7: return maxMs; case 8: return gcMs; case 9: return gcMaxMs;
                case 10: return allocMBs; case 11: return gcCount; case 12: return heapUsedMB; case 13: return heapCommittedMB;
                case 14: return median; default: return frames;
            }
        }
    }

    /**
     * Counts collections and pause time through the GC MXBeans, plus the longest single collection through their
     * notifications (read as plain CompositeData, so no com.sun classes are needed). For CMS the "ConcurrentMarkSweep"
     * duration is the whole concurrent cycle, not a pause.
     */
    static final class GcWatch implements javax.management.NotificationListener {
        private long count0, time0;
        private volatile double maxMs;
        private final List<javax.management.NotificationEmitter> emitters = new ArrayList<javax.management.NotificationEmitter>();

        GcWatch() {
            for (java.lang.management.GarbageCollectorMXBean b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
                if (b instanceof javax.management.NotificationEmitter) {
                    javax.management.NotificationEmitter em = (javax.management.NotificationEmitter) b;
                    em.addNotificationListener(this, null, null);
                    emitters.add(em);
                }
            }
        }

        void start() { count0 = rawCount(); time0 = rawTime(); maxMs = 0; }
        long count() { return rawCount() - count0; }
        double totalMs() { return rawTime() - time0; }
        double maxMs() { return maxMs; }

        private static long rawCount() {
            long c = 0;
            for (java.lang.management.GarbageCollectorMXBean b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) c += Math.max(0, b.getCollectionCount());
            return c;
        }

        private static long rawTime() {
            long t = 0;
            for (java.lang.management.GarbageCollectorMXBean b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) t += Math.max(0, b.getCollectionTime());
            return t;
        }

        @Override
        public void handleNotification(javax.management.Notification n, Object handback) {
            if (!"com.sun.management.gc.notification".equals(n.getType())) return;
            try {
                javax.management.openmbean.CompositeData d = (javax.management.openmbean.CompositeData) n.getUserData();
                javax.management.openmbean.CompositeData info = (javax.management.openmbean.CompositeData) d.get("gcInfo");
                long ms = ((Number) info.get("duration")).longValue();
                if (ms > maxMs) maxMs = ms;
            } catch (Throwable ignored) {}
        }

        void close() {
            for (javax.management.NotificationEmitter em : emitters) {
                try { em.removeNotificationListener(this); } catch (Throwable ignored) {}
            }
        }
    }
}
