package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumParticleTypes;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Particle Changer: more hit particles, and crit / sharpness particles on every hit you land (only on your screen). */
public class ParticleChanger extends Module {
    public final NumberSetting multiplier = add(new NumberSetting("Multiplier", 2, 1, 10, 1, "x"));
    public final BoolSetting alwaysCrit = add(new BoolSetting("Crits on every hit", true));
    public final BoolSetting alwaysSharp = add(new BoolSetting("Sharpness on every hit", false));

    public ParticleChanger() {
        super("Particle Changer", "More hit particles, and crits on every hit you land", Category.MODS, false);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!isEnabled() || e.entityPlayer != mc.thePlayer || !(e.target instanceof EntityLivingBase)) return;
        int n = multiplier.getInt();
        boolean crit = mc.thePlayer.fallDistance > 0 && !mc.thePlayer.onGround && !mc.thePlayer.isOnLadder() && !mc.thePlayer.isInWater();
        for (int i = 0; i < n; i++) {
            if (alwaysCrit.on() || crit) mc.effectRenderer.emitParticleAtEntity(e.target, EnumParticleTypes.CRIT);
            if (alwaysSharp.on()) mc.effectRenderer.emitParticleAtEntity(e.target, EnumParticleTypes.CRIT_MAGIC);
        }
    }
}
