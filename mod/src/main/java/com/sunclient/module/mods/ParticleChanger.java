package com.sunclient.module.mods;

import com.sunclient.event.AttackEntityEvent;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.EnumParticleTypes;

/**
 * Particle Changer: more hit particles, crit / sharpness particles on every hit you land (only on your screen),
 * and a blocker that hides particles right in front of your eyes. See MixinParticleBlocker.
 */
public class ParticleChanger extends Module {
    public static ParticleChanger INSTANCE;

    public final NumberSetting multiplier = add(new NumberSetting("Multiplier", 2, 1, 10, 1, "x"));
    /** Turning it on turns both kinds on; turning both kinds off turns it off. */
    public final BoolSetting everyHit = add(new BoolSetting("Particles on every hit", true) {
        @Override public void set(Boolean v) {
            boolean was = on();
            super.set(v);
            if (!was && on() && alwaysCrit != null) { alwaysCrit.set(true); alwaysSharp.set(true); }
        }
    });
    public final BoolSetting alwaysCrit = add(new BoolSetting("Crits on every hit", true) {
        @Override public void set(Boolean v) { super.set(v); if (!on() && alwaysSharp != null && !alwaysSharp.on()) everyHit.set(false); }
    });
    public final BoolSetting alwaysSharp = add(new BoolSetting("Sharpness on every hit", true) {
        @Override public void set(Boolean v) { super.set(v); if (!on() && alwaysCrit != null && !alwaysCrit.on()) everyHit.set(false); }
    });
    public final BoolSetting onlyCounted = add(new BoolSetting("Only hits that do damage", true));
    public final BoolSetting blocker = add(new BoolSetting("Hide particles near your eyes", true));
    public final NumberSetting blockRadius = add(new NumberSetting("Hiding radius", 1, 0.5, 3, 0.5, " blocks"));

    public ParticleChanger() {
        super("Particle Changer", "More hit particles and crits", Category.MODS, false);
        INSTANCE = this;
        alwaysCrit.when(everyHit::on);
        alwaysSharp.when(everyHit::on);
        onlyCounted.when(everyHit::on);
        blockRadius.when(blocker::on);
        com.sunclient.event.EventBus.register(this);
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer me = mc.thePlayer;
        if (!isEnabled() || e.entityPlayer != me || !(e.target instanceof EntityLivingBase)) return;
        EntityLivingBase t = (EntityLivingBase) e.target;
        if (!t.isEntityAlive()) return;
        // a target that was hit less than half a second ago takes no damage (Minecraft's own rule), so no particles
        if (onlyCounted.on() && t.hurtResistantTime > t.maxHurtResistantTime / 2) return;
        int n = multiplier.getInt();
        // what Minecraft shows by itself already counts as one of the n, so a real crit never gets doubled
        boolean realCrit = me.fallDistance > 0 && !me.onGround && !me.isOnLadder() && !me.isInWater()
                && !me.isPotionActive(Potion.blindness) && me.ridingEntity == null;
        boolean realSharp = EnchantmentHelper.getModifierForCreature(me.getHeldItem(), t.getCreatureAttribute()) > 0;
        boolean forced = everyHit.on();
        int crits = realCrit ? n - 1 : forced && alwaysCrit.on() ? n : 0;
        int sharps = realSharp ? n - 1 : forced && alwaysSharp.on() ? n : 0;
        for (int i = 0; i < crits; i++) mc.effectRenderer.emitParticleAtEntity(t, EnumParticleTypes.CRIT);
        for (int i = 0; i < sharps; i++) mc.effectRenderer.emitParticleAtEntity(t, EnumParticleTypes.CRIT_MAGIC);
    }

    /** True if this particle sits within the hiding radius of your eyes (it is then not drawn). */
    public static boolean hides(EntityFX fx, Entity view, float partial) {
        ParticleChanger p = INSTANCE;
        if (p == null || !p.isEnabled() || !p.blocker.on() || view == null) return false;
        double ex = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double ey = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial + view.getEyeHeight();
        double ez = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        double dx = fx.prevPosX + (fx.posX - fx.prevPosX) * partial - ex;
        double dy = fx.prevPosY + (fx.posY - fx.prevPosY) * partial - ey;
        double dz = fx.prevPosZ + (fx.posZ - fx.prevPosZ) * partial - ez;
        double r = p.blockRadius.get();
        return dx * dx + dy * dy + dz * dz < r * r;
    }
}
