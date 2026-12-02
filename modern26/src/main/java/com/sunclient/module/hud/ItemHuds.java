package com.sunclient.module.hud;

import com.sunclient.gui.Draw;
import com.sunclient.module.HudModule;
import com.sunclient.module.Setting;
import com.sunclient.util.Stats;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** HUD elements that show items: armour, potion effects, item counts, cooldowns, totem pops. */
public final class ItemHuds {
    /** An item to draw (empty in menus before a world has loaded: 26.x has no item components then). */
    static ItemStack stack(net.minecraft.world.item.Item item) {
        try { return new ItemStack(item); } catch (RuntimeException notYet) { return ItemStack.EMPTY; }
    }

    private ItemHuds() {}

    private static Minecraft mc() { return Minecraft.getInstance(); }

    private static int durabilityColor(float left) {
        return left > 0.6f ? 0xFF5AD58F : left > 0.3f ? 0xFFFFC857 : 0xFFFF6B6B;
    }

    // ------------------------------------------------------------------ armour

    public static final class Armor extends HudModule {
        // "Hotbar" is uku's Armor HUD (MIT, github.com/uku3lig/armor-hud, after BerdinskiyBear's): vanilla hotbar
        // slots by the hotbar with durability bars and a bobbing warning when a piece is low. "Classic" is the old one.
        final Setting.Choice style = add(new Setting.Choice("Style", "Hotbar", "Hotbar", "Classic"));
        final Setting.Bool attach = add(new Setting.Bool("Next to the hotbar", true));
        final Setting.Choice orient = add(new Setting.Choice("Orientation", "Horizontal", "Horizontal", "Vertical"));
        final Setting.Bool warn = add(new Setting.Bool("Low durability warning", true));
        final Setting.Choice layout = add(new Setting.Choice("Layout", "Vertical", "Vertical", "Horizontal"));
        final Setting.Bool percent = add(new Setting.Bool("Show percent", false));
        final Setting.Bool held = add(new Setting.Bool("Held item", true));
        final Setting.Bool numbers = add(new Setting.Bool("Show durability", true));

        private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        private static final Identifier HOTBAR = Identifier.withDefaultNamespace("hud/hotbar");
        private static final Identifier WARNING = Identifier.fromNamespaceAndPath("sunclient", "textures/gui/armor_warn.png");
        private static final int SIZE = 22, STEP = 20;
        // made on first use: 26.x can't build item stacks before the registries are bound (mod init is too early)
        private static ItemStack[] sample;
        private static ItemStack[] SAMPLE() {
            if (sample == null) {
                try {
                    sample = new ItemStack[]{new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_CHESTPLATE),
                            new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_BOOTS), new ItemStack(Items.NETHERITE_SWORD)};
                } catch (RuntimeException notYet) {         // 26.x: no item components before a world has loaded
                    return new ItemStack[]{ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
                }
            }
            return sample;
        }

        public Armor() { super("armor", "Armour status", "Your armour by the hotbar with durability bars, warned when low.", true, 0.994, 0.5, 1, 0.5); }

        private boolean hotbar() { return style.is("Hotbar"); }
        private boolean upright() { return orient.is("Vertical"); }

        /** Dragging it in the HUD editor unpins it from the hotbar; Reset pins it back. */
        @Override public void moveTo(int px, int py, int sw, int sh) {
            if (hotbar() && attach.on()) attach.set(false);
            super.moveTo(px, py, sw, sh);
        }
        @Override public void resetPosition() { attach.set(true); super.resetPosition(); }

        private List<ItemStack> items(boolean preview) {
            List<ItemStack> out = new ArrayList<>();
            Player p = mc().player;
            int extra = !hotbar() && held.on() ? 1 : 0;
            if (p == null) {
                for (int i = 0; i < 4 + extra; i++) out.add(SAMPLE()[i]);
                return out;
            }
            for (EquipmentSlot s : SLOTS) { ItemStack st = p.getItemBySlot(s); if (!st.isEmpty()) out.add(st); }
            if (extra > 0 && !p.getMainHandItem().isEmpty()) out.add(p.getMainHandItem());
            if (out.isEmpty() && preview) for (int i = 0; i < 4; i++) out.add(SAMPLE()[i]);
            return out;
        }

        private int label() { return numbers.on() ? (percent.on() ? 26 : 24) : 0; }

        @Override public boolean empty() { return items(false).isEmpty(); }
        @Override public int width() {
            int n = Math.max(1, items(true).size());
            if (hotbar()) return upright() ? SIZE : SIZE + (n - 1) * STEP;
            return layout.is("Vertical") ? 18 + label() : n * (18 + label()) ;
        }
        @Override public int height() {
            int n = Math.max(1, items(true).size());
            if (hotbar()) return upright() ? SIZE + (n - 1) * STEP : SIZE;
            return layout.is("Vertical") ? n * 18 : 18;
        }

        /** Hotbar style next to the hotbar: left of it, past the offhand slot when that's showing (like uku's). */
        @Override public int[] rect(int sw, int sh) {
            if (!hotbar() || !attach.on()) return super.rect(sw, sh);
            float s = scale.f();
            int w = Math.round(width() * s), h = Math.round(height() * s), extra = 0;
            Player p = mc().player;
            if (p != null && p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT && !p.getOffhandItem().isEmpty()) extra = 29;
            return new int[]{sw / 2 - 98 - extra - w, sh - h, w, h};
        }

        /** Low: 10% or less left, or 20 uses or fewer (uku's defaults). */
        static boolean low(ItemStack st) {
            if (st.isEmpty() || !st.isDamageableItem()) return false;
            int max = st.getMaxDamage(), left = max - st.getDamageValue();
            return left <= max * 0.1 || left <= 20;
        }

        @Override public void render(GuiGraphicsExtractor g, boolean preview) {
            if (hotbar()) { renderHotbar(g, preview); return; }
            List<ItemStack> list = items(preview);
            boolean right = ax > 0.66 && layout.is("Vertical");
            for (int i = 0; i < list.size(); i++) {
                ItemStack st = list.get(i);
                int x = layout.is("Vertical") ? (right ? label() : 0) : i * (18 + label());
                int y = layout.is("Vertical") ? i * 18 : 0;
                g.item(st, x + 1, y + 1);
                if (!numbers.on() || !st.isDamageableItem()) {
                    if (st.getCount() > 1) drawText(g, String.valueOf(st.getCount()), right ? x - textWidth(st.getCount() + "") - 3 : x + 19, y + 5, 0xFFFFFFFF, true);
                    continue;
                }
                int max = st.getMaxDamage(), left = max - st.getDamageValue();
                float f = max == 0 ? 1 : left / (float) max;
                String s = percent.on() ? Math.round(f * 100) + "%" : String.valueOf(left);
                int tx = right ? x - textWidth(s) - 3 : x + 19;
                drawText(g, s, tx, y + 5, durabilityColor(f), true);
            }
        }

        private final java.util.Random bob = new java.util.Random();

        private void renderHotbar(GuiGraphicsExtractor g, boolean preview) {
            List<ItemStack> list = items(preview);
            boolean up = upright();
            if (up) {
                // one slot box per piece, stacked (each 22 px box overlaps the next by its 2 px frame, as in the hotbar)
                for (int i = 0; i < list.size(); i++) {
                    g.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 0, 0, 0, i * STEP, SIZE - 3, SIZE, -1);
                    g.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 182 - 3, 0, SIZE - 3, i * STEP, 3, SIZE, -1);
                }
            } else {
                int w = SIZE + (list.size() - 1) * STEP;
                // the hotbar texture: its left part, then its 3 px right edge
                g.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 0, 0, 0, 0, w - 3, SIZE, -1);
                g.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 182 - 3, 0, w - 3, 0, 3, SIZE, -1);
            }
            for (int i = 0; i < list.size(); i++) {
                ItemStack st = list.get(i);
                int x = up ? 0 : i * STEP, y = up ? i * STEP : 0;
                g.item(st, x + 3, y + 3);
                g.itemDecorations(mc().font, st, x + 3, y + 3);
                if (warn.on() && low(st)) {
                    int jig = bob.nextInt(3) - 1;
                    // above the slot when horizontal, beside it (on the screen's inner side) when vertical
                    int wx = up ? (ax > 0.66 ? -10 + jig : SIZE + 2 + jig) : x + (SIZE - 8) / 2;
                    int wy = up ? y + (SIZE - 8) / 2 : -(8 + 2) + jig + 1;
                    g.blit(RenderPipelines.GUI_TEXTURED, WARNING, wx, wy, 0, 0, 8, 8, 8, 8);
                }
            }
        }
    }

    // ------------------------------------------------------------------ shield status

    /** Your shield on a green tile while it works, red with the seconds left while an axe has disabled it. */
    public static final class ShieldStatus extends HudModule {
        final Setting.Bool onlyHolding = add(new Setting.Bool("Only while holding a shield", true));
        final Setting.Bool seconds = add(new Setting.Bool("Seconds left", true));
        final Setting.Color ready = add(new Setting.Color("Ready colour", 0xFF34C759));
        final Setting.Color disabled = add(new Setting.Color("Disabled colour", 0xFFFF3B30));

        public ShieldStatus() { super("shield_status", "Shield status", "Red while your shield is disabled, green when it's ready.", false, 0.5, 0.62, 0.5, 0); }

        private ItemStack shield() {
            Player p = mc().player;
            if (p == null) return ItemStack.EMPTY;
            if (p.getOffhandItem().is(Items.SHIELD)) return p.getOffhandItem();
            if (p.getMainHandItem().is(Items.SHIELD)) return p.getMainHandItem();
            if (onlyHolding.on()) return ItemStack.EMPTY;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.SHIELD)) return p.getInventory().getItem(i);
            return ItemStack.EMPTY;
        }

        private int ticksLeft(ItemStack st) {
            Player p = mc().player;
            if (p == null || st.isEmpty()) return 0;
            return com.sunclient.hooks.ItemCooldownsAccess.remaining(p.getCooldowns(), st, 0);
        }

        @Override public boolean empty() { return shield().isEmpty(); }
        @Override public int width() { return seconds.on() ? 46 : 22; }
        @Override public int height() { return 22; }

        @Override public void render(GuiGraphicsExtractor g, boolean preview) {
            ItemStack st = shield();
            boolean sample = st.isEmpty();
            if (sample) st = stack(Items.SHIELD);
            int left = sample ? (System.currentTimeMillis() / 2000 % 2 == 0 ? 0 : 63) : ticksLeft(st);
            boolean off = left > 0;
            int c = off ? disabled.argb() : ready.argb();
            Draw.round(g, 0, 0, 22, 22, 5, 0x70000000 | (c & 0xFFFFFF));
            Draw.outline(g, 0, 0, 22, 22, 5, 0xD0000000 | (c & 0xFFFFFF));
            g.item(st, 3, 3);
            // the shield itself takes the colour too
            g.fill(3, 3, 19, 19, ((off ? 0x70 : 0x38) << 24) | (c & 0xFFFFFF));
            if (seconds.on()) {
                String t = off ? String.format(Locale.ROOT, "%.1fs", left / 20f) : "Ready";
                drawText(g, t, 25, 7, off ? c : 0xFFFFFFFF, true);
            }
        }
    }

    // ------------------------------------------------------------------ potions

    public static final class Potions extends HudModule {
        final Setting.Bool names = add(new Setting.Bool("Names", true));
        final Setting.Bool blink = add(new Setting.Bool("Blink when ending", true));
        final Setting.Bool hideVanilla = add(new Setting.Bool("Hide vanilla icons", true));
        final Setting.Color nameColor = add(new Setting.Color("Name colour", 0xFFFFFFFF));
        final Setting.Color timeColor = add(new Setting.Color("Time colour", 0xFFB8C0D0));

        public Potions() { super("potions", "Potion effects", "Your effects with time left; blinks in the last seconds.", true, 0.994, 0.01, 1, 0); }

        public boolean hidesVanilla() { return on() && hideVanilla.on(); }

        private List<MobEffectInstance> effects() {
            Player p = mc().player;
            List<MobEffectInstance> out = new ArrayList<>();
            if (p != null) for (MobEffectInstance e : p.getActiveEffects()) if (e.showIcon()) out.add(e);
            return out;
        }

        @Override public boolean empty() { return effects().isEmpty(); }

        private int rowWidth(MobEffectInstance e, boolean sample) {
            if (!names.on()) return 20 + textWidth("0:00");
            String n = sample ? "Strength II" : name(e);
            return 22 + Math.max(textWidth(n), textWidth("8:00"));
        }

        private static String name(MobEffectInstance e) {
            String n = e.getEffect().value().getDisplayName().getString();
            int a = e.getAmplifier();
            return a <= 0 ? n : n + " " + roman(a + 1);
        }

        private static String roman(int n) {
            String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
            return n < r.length ? r[n] : String.valueOf(n);
        }

        @Override public int width() {
            List<MobEffectInstance> l = effects();
            if (l.isEmpty()) return rowWidth(null, true) + 4;
            int w = 0;
            for (MobEffectInstance e : l) w = Math.max(w, rowWidth(e, false));
            return w + 4;
        }

        @Override public int height() { return Math.max(1, effects().isEmpty() ? 2 : effects().size()) * 22; }

        @Override public void render(GuiGraphicsExtractor g, boolean preview) {
            List<MobEffectInstance> l = effects();
            if (l.isEmpty()) {
                sample(g, 0, "Strength II", "1:24", "strength");
                sample(g, 22, "Speed II", "0:42", "speed");
                return;
            }
            boolean right = ax > 0.66;
            int w = width();
            float tickRate = mc().level == null ? 20f : mc().level.tickRateManager().tickrate();
            for (int i = 0; i < l.size(); i++) {
                MobEffectInstance e = l.get(i);
                int y = i * 22;
                boolean ending = e.endsWithin(200) && blink.on();
                float alpha = ending ? 0.45f + 0.55f * (float) Math.abs(Math.sin(System.currentTimeMillis() / 250.0)) : 1f;
                Identifier sprite = net.minecraft.client.gui.Hud.getMobEffectSprite(e.getEffect());
                int ix = right ? w - 18 : 0;
                g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, ix, y + 2, 18, 18, Draw.alpha(0xFFFFFFFF, alpha));
                String time = e.isInfiniteDuration() ? "**:**" : MobEffectUtil.formatDuration(e, 1.0f, tickRate).getString();
                if (names.on()) {
                    String n = name(e);
                    int tx = right ? w - 22 - textWidth(n) : 22;
                    drawText(g, n, tx, y + 2, Draw.alpha(nameColor.argb(), alpha), true);
                    int ttx = right ? w - 22 - textWidth(time) : 22;
                    drawText(g, time, ttx, y + 12, Draw.alpha(timeColor.argb(), alpha), true);
                } else {
                    int tx = right ? w - 21 - textWidth(time) : 21;
                    drawText(g, time, tx, y + 7, Draw.alpha(timeColor.argb(), alpha), true);
                }
            }
        }

        /** Editor preview row with the real vanilla effect icon (sprite mob_effect/<effect>). */
        private void sample(GuiGraphicsExtractor g, int y, String name, String time, String effect) {
            boolean right = ax > 0.66;
            int w = width();
            int ix = right ? w - 18 : 0;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("mob_effect/" + effect), ix, y + 2, 18, 18, -1);
            if (names.on()) {
                drawText(g, name, right ? w - 22 - textWidth(name) : 22, y + 2, nameColor.argb(), true);
                drawText(g, time, right ? w - 22 - textWidth(time) : 22, y + 12, timeColor.argb(), true);
            } else drawText(g, time, right ? w - 21 - textWidth(time) : 21, y + 7, timeColor.argb(), true);
        }
    }

    // ------------------------------------------------------------------ item counter

    public static final class ItemCounter extends HudModule {
        final Setting.Text items = add(new Setting.Text("Items", "totem_of_undying,golden_apple,ender_pearl"));
        final Setting.Choice layout = add(new Setting.Choice("Layout", "Vertical", "Vertical", "Horizontal"));
        final Setting.Bool hideZero = add(new Setting.Bool("Hide when none", false));
        final Setting.Color background = add(new Setting.Color("Background", 0x50000000));

        private List<Item> cachedList = new ArrayList<>();
        private String cachedFor = null;
        private final Map<Item, Integer> counts = new LinkedHashMap<>();
        private long countedAt;

        public ItemCounter() {
            super("item_counter", "Item counter", "How many totems, pearls, gapples, crystals, wind charges… you carry.", false, 0.006, 0.62, 0, 0);
            items.help("Item ids, comma separated (e.g. end_crystal, wind_charge, splash_potion)");
        }

        private List<Item> list() {
            String s = items.get();
            if (!s.equals(cachedFor)) {
                cachedFor = s;
                cachedList = new ArrayList<>();
                for (String id : s.split(",")) {
                    id = id.trim().toLowerCase(Locale.ROOT);
                    if (id.isEmpty()) continue;
                    Identifier key = id.contains(":") ? Identifier.tryParse(id) : Identifier.withDefaultNamespace(id);
                    if (key == null) continue;
                    Item it = BuiltInRegistries.ITEM.getValue(key);
                    if (it != Items.AIR) cachedList.add(it);
                }
            }
            return cachedList;
        }

        private Map<Item, Integer> counts() {
            long now = System.currentTimeMillis();
            if (now - countedAt < 100) return counts;
            countedAt = now;
            counts.clear();
            Player p = mc().player;
            for (Item it : list()) counts.put(it, 0);
            if (p == null) return counts;
            Inventory inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty() && counts.containsKey(st.getItem())) counts.put(st.getItem(), counts.get(st.getItem()) + st.getCount());
            }
            return counts;
        }

        private List<Item> shown(boolean preview) {
            List<Item> out = new ArrayList<>();
            Map<Item, Integer> c = counts();
            for (Item it : list()) if (preview || !hideZero.on() || c.getOrDefault(it, 0) > 0) out.add(it);
            return out;
        }

        @Override public boolean empty() { return shown(false).isEmpty(); }
        @Override public int width() { return layout.is("Vertical") ? 40 : Math.max(1, shown(true).size()) * 38; }
        @Override public int height() { return layout.is("Vertical") ? Math.max(1, shown(true).size()) * 18 + 2 : 20; }

        @Override public void render(GuiGraphicsExtractor g, boolean preview) {
            List<Item> l = shown(preview);
            Map<Item, Integer> c = counts();
            box(g, width(), height(), background.argb());
            for (int i = 0; i < l.size(); i++) {
                Item it = l.get(i);
                int x = layout.is("Vertical") ? 2 : 2 + i * 38, y = layout.is("Vertical") ? 1 + i * 18 : 2;
                g.item(stack(it), x, y);
                int n = c.getOrDefault(it, 0);
                if (preview && mc().player == null) n = 1 + (i * 7) % 16;
                drawText(g, String.valueOf(n), x + 19, y + 5, n == 0 ? 0xFFFF6B6B : 0xFFFFFFFF, true);
            }
        }
    }

    // ------------------------------------------------------------------ cooldowns

    public static final class Cooldowns extends HudModule {
        final Setting.Bool bars = add(new Setting.Bool("Progress bars", true));
        final Setting.Color background = add(new Setting.Color("Background", 0x50000000));
        final Setting.Color bar = add(new Setting.Color("Bar colour", 0xFFFFB347));
        private static ItemStack[] sample;
        private static ItemStack[] SAMPLE() {
            if (sample == null) {
                try { sample = new ItemStack[]{new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.WIND_CHARGE)}; }
                catch (RuntimeException notYet) { return new ItemStack[0]; }   // 26.x: no item components before a world has loaded
            }
            return sample;
        }

        public Cooldowns() { super("cooldowns", "Cooldowns", "Ender pearl, wind charge, shield, chorus fruit… with time left.", false, 0.5, 0.58, 0.5, 0); }

        private List<ItemStack> active() {
            List<ItemStack> out = new ArrayList<>();
            Player p = mc().player;
            if (p == null) return out;
            List<Identifier> seen = new ArrayList<>();
            Inventory inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.isEmpty() || !p.getCooldowns().isOnCooldown(st)) continue;
                Identifier group = p.getCooldowns().getCooldownGroup(st);
                if (seen.contains(group)) continue;
                seen.add(group);
                out.add(st);
            }
            return out;
        }

        @Override public boolean empty() { return active().isEmpty(); }
        @Override public int width() { return Math.max(1, Math.max(active().size(), active().isEmpty() ? 2 : 0)) * 24; }
        @Override public int height() { return 26; }

        @Override public void render(GuiGraphicsExtractor g, boolean preview) {
            List<ItemStack> l = active();
            boolean sample = l.isEmpty();
            if (sample) { l = new ArrayList<>(); for (ItemStack s : SAMPLE()) l.add(s); }
            Player p = mc().player;
            float pt = mc().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            for (int i = 0; i < l.size(); i++) {
                ItemStack st = l.get(i);
                int x = i * 24;
                g.pose().pushMatrix();
                g.pose().translate(x, 0);
                box(g, 22, 26, background.argb());
                g.pose().popMatrix();
                g.item(st, x + 3, 2);
                float left = sample ? (i == 0 ? 0.6f : 0.3f) : p.getCooldowns().getCooldownPercent(st, pt);
                if (bars.on()) {
                    g.fill(x + 2, 21, x + 20, 23, 0x60000000);
                    g.fill(x + 2, 21, x + 2 + Math.round(18 * (1 - left)), 23, bar.argb());
                }
                int ticks = sample ? (i == 0 ? 12 : 6) : remainingTicks(p, st, pt);
                String s = ticks >= 20 ? String.format(Locale.ROOT, "%.0f", Math.ceil(ticks / 20.0)) : String.format(Locale.ROOT, "%.1f", ticks / 20.0);
                g.pose().pushMatrix();
                g.pose().translate(x + 11, 13);
                g.pose().scale(0.75f, 0.75f);
                drawText(g, s, -textWidth(s) / 2, 0, 0xFFFFFFFF, true);
                g.pose().popMatrix();
            }
        }

        private static int remainingTicks(Player p, ItemStack st, float pt) {
            return com.sunclient.hooks.ItemCooldownsAccess.remaining(p.getCooldowns(), st, pt);
        }
    }

    // ------------------------------------------------------------------ totem tracker

    public static final class TotemTracker extends HudModule {
        final Setting.Bool chat = add(new Setting.Bool("Chat messages", true));
        final Setting.Bool own = add(new Setting.Bool("Count your own", true));
        final Setting.Num keep = add(new Setting.Num("Show for", 30, 5, 120, 5).suffix(" s"));
        final Setting.Color background = add(new Setting.Color("Background", 0x50000000));

        public TotemTracker() { super("totem_tracker", "Totem tracker", "Counts totem pops per player and says so in chat.", false, 0.994, 0.30, 1, 0); }

        public void popped(net.minecraft.world.entity.Entity e, int count) {
            if (!on()) return;
            Minecraft mc = mc();
            if (e == mc.player && !own.on()) return;
            if (chat.on() && mc.gui != null) {
                String who = e == mc.player ? "You" : e.getName().getString();
                mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("")
                        .append(net.minecraft.network.chat.Component.literal("☀ ").withStyle(ChatFormatting.GOLD))
                        .append(net.minecraft.network.chat.Component.literal(who).withStyle(ChatFormatting.WHITE))
                        .append(net.minecraft.network.chat.Component.literal(" popped " + count + (count == 1 ? " totem" : " totems")).withStyle(ChatFormatting.GRAY)));
            }
        }

        private List<Stats.Pop> pops() { return Stats.recentPops((long) (keep.f() * 1000)); }

        @Override public boolean empty() { return pops().isEmpty(); }
        @Override public int width() {
            int w = textWidth("Totems");
            List<Stats.Pop> l = pops();
            if (l.isEmpty()) w = Math.max(w, textWidth("Steve  3"));
            for (Stats.Pop p : l) w = Math.max(w, textWidth(p.name + "  " + p.count));
            return w + 26;
        }
        @Override public int height() { return 14 + Math.max(1, pops().isEmpty() ? 2 : pops().size()) * 11; }

        @Override public void render(GuiGraphicsExtractor g, boolean preview) {
            box(g, width(), height(), background.argb());
            g.item(stack(Items.TOTEM_OF_UNDYING), 2, -2);
            drawText(g, "Totems", 20, 3, 0xFFFFD27A, true);
            List<Stats.Pop> l = pops();
            if (l.isEmpty()) {
                drawText(g, "Steve  3", 6, 16, 0xFFFFFFFF, true);
                drawText(g, "Alex  1", 6, 27, 0xFFFFFFFF, true);
                return;
            }
            for (int i = 0; i < l.size(); i++) {
                Stats.Pop p = l.get(i);
                drawText(g, p.name, 6, 16 + i * 11, 0xFFFFFFFF, true);
                String n = String.valueOf(p.count);
                drawText(g, n, width() - 6 - textWidth(n), 16 + i * 11, p.count >= 5 ? 0xFFFF6B6B : 0xFFFFD27A, true);
            }
        }
    }
}
