package com.sunclient.hooks;

import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shield Colours: which shields are disabled. Your own comes from your item cooldowns; other players' from the
 * "shield disabled" entity event the server sends when an axe (or mace) knocks their shield down.
 */
public final class ShieldTint {
    private ShieldTint() {}

    /** entity id → when their shield works again (ms). Vanilla disables for 5 s; we don't know other values. */
    private static final Map<Integer, Long> DISABLED = new ConcurrentHashMap<>();

    public static void entityEvent(Entity e, byte id) {
        if (id == 30 && e instanceof LivingEntity) DISABLED.put(e.getId(), System.currentTimeMillis() + 5000);
    }

    /** The tint for this shield stack (ARGB), or -1 to leave it alone. */
    public static int tint(ItemStack stack) {
        if (stack == null || !Modules.SHIELD_COLORS.on()) return -1;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return -1;
        Player me = mc.player;
        if (holds(me, stack)) return color(me.getCooldowns().isOnCooldown(stack));
        if (!Modules.SHIELD_COLORS.others.on()) return -1;
        long now = System.currentTimeMillis();
        for (Player p : mc.level.players()) {
            if (p == me || !holds(p, stack)) continue;
            Long until = DISABLED.get(p.getId());
            return color(until != null && until > now);
        }
        return -1;   // inventories, item frames, the GUI: no holder, so no colour
    }

    private static boolean holds(LivingEntity e, ItemStack s) { return e.getMainHandItem() == s || e.getOffhandItem() == s; }

    private static int color(boolean disabled) {
        return disabled ? Modules.SHIELD_COLORS.disabled.argb() : Modules.SHIELD_COLORS.ready.argb();
    }
}
