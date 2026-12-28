package com.sunclient.fabric.mixin.perf;

import com.sunclient.module.mods.SolarCore;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Every tick the game lists the chunks around every player it can see (289 each at 8 chunks), so a full lobby adds
 * tens of thousands of entries 20 times a second. A client only has the chunks around you: list those, and only
 * again when you enter another chunk. The world of a singleplayer server is left alone.
 */
@Mixin(World.class)
public abstract class MixinPerfChunkList {
    @Shadow @Final public boolean isRemote;
    @Shadow @Final public List<EntityPlayer> playerEntities;
    @Shadow @Final public Random rand;
    @Shadow protected Set<ChunkCoordIntPair> activeChunkSet;
    @Shadow private int ambientTickCountdown;
    @Shadow protected abstract int getRenderDistanceChunks();
    @Shadow public abstract boolean checkLight(BlockPos pos);

    @Unique private int sun$cx, sun$cz, sun$radius = -1;

    @Inject(method = "setActivePlayerChunksAndCheckLight", at = @At("HEAD"), cancellable = true)
    private void sun$ownChunksOnly(CallbackInfo ci) {
        if (!isRemote || !SolarCore.chunkList()) { sun$radius = -1; return; }
        Entity me = Minecraft.getMinecraft().thePlayer;
        if (me == null || me.worldObj != (Object) this) { sun$radius = -1; return; }
        ci.cancel();
        int cx = MathHelper.floor_double(me.posX / 16), cz = MathHelper.floor_double(me.posZ / 16), r = getRenderDistanceChunks();
        if (cx != sun$cx || cz != sun$cz || r != sun$radius) {
            sun$cx = cx; sun$cz = cz; sun$radius = r;
            activeChunkSet.clear();
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) activeChunkSet.add(new ChunkCoordIntPair(cx + x, cz + z));
        }
        // the rest as the game does it
        if (ambientTickCountdown > 0) ambientTickCountdown--;
        if (playerEntities.isEmpty()) return;
        EntityPlayer p = playerEntities.get(rand.nextInt(playerEntities.size()));
        int x = MathHelper.floor_double(p.posX) + rand.nextInt(11) - 5;
        int y = MathHelper.floor_double(p.posY) + rand.nextInt(11) - 5;
        int z = MathHelper.floor_double(p.posZ) + rand.nextInt(11) - 5;
        checkLight(new BlockPos(x, y, z));
    }
}
