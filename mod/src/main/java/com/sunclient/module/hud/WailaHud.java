package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MovingObjectPosition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** "What's that?": the block or mob under your crosshair, with its id and health. */
public class WailaHud extends TextHud {
    private final BoolSetting showId = add(new BoolSetting("Show block id", true));
    private final BoolSetting showMeta = add(new BoolSetting("Show data value", false));
    private final BoolSetting showEntities = add(new BoolSetting("Show entities", true));
    private final BoolSetting showHealth = add(new BoolSetting("Show mob health", true));

    public WailaHud() { super("WAILA", "Name of the block or mob you're looking at", false, 0.5f, 0.42f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (editing) return Collections.singletonList("Oak Log");
        MovingObjectPosition hit = mc.objectMouseOver;
        if (hit == null || mc.theWorld == null) return Collections.emptyList();
        List<String> out = new ArrayList<String>();
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && hit.getBlockPos() != null) {
            IBlockState state = mc.theWorld.getBlockState(hit.getBlockPos());
            Block block = state.getBlock();
            if (block.getMaterial() == net.minecraft.block.material.Material.air) return out;
            out.add(block.getLocalizedName());
            if (showId.on() || showMeta.on()) {
                StringBuilder id = new StringBuilder(String.valueOf(Block.blockRegistry.getNameForObject(block)));
                if (showMeta.on()) id.append(':').append(block.getMetaFromState(state));
                out.add(id.toString());
            }
        } else if (showEntities.on() && hit.entityHit != null && hit.entityHit != mc.thePlayer) {
            out.add(hit.entityHit.getName());
            if (showHealth.on() && hit.entityHit instanceof EntityLivingBase) {
                EntityLivingBase e = (EntityLivingBase) hit.entityHit;
                out.add(String.format("HP %.1f / %.0f", e.getHealth(), e.getMaxHealth()));
            }
        }
        return out;
    }
}
