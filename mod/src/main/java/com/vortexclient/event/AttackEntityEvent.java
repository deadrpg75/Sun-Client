package com.vortexclient.event;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

/** The local player attacks an entity; cancel to stop the attack. */
public class AttackEntityEvent extends Event {
    public final EntityPlayer entityPlayer;
    public final Entity target;

    public AttackEntityEvent(EntityPlayer player, Entity target) { this.entityPlayer = player; this.target = target; }
}
