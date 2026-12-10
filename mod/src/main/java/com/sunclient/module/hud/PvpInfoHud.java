package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MovingObjectPosition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The living thing under your crosshair: name, health and how far away it is. */
public class PvpInfoHud extends TextHud {
    private final BoolSetting showName = add(new BoolSetting("Show name", true));
    private final BoolSetting showHealth = add(new BoolSetting("Show health", true));
    private final BoolSetting showDistance = add(new BoolSetting("Show distance", true));
    private final BoolSetting showWhenIdle = add(new BoolSetting("Show when no target", false));

    public PvpInfoHud() { super("PvP Info", "Name, health and distance of what you're looking at", false, 0.005f, 0.70f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (editing) return sample();
        EntityLivingBase target = null;
        MovingObjectPosition hit = mc.objectMouseOver;
        if (mc.theWorld != null && mc.thePlayer != null && hit != null
                && hit.entityHit instanceof EntityLivingBase && hit.entityHit != mc.thePlayer) {
            target = (EntityLivingBase) hit.entityHit;
        }
        if (target == null) return showWhenIdle.on() ? Collections.singletonList("No target") : Collections.<String>emptyList();
        List<String> out = new ArrayList<String>();
        if (showName.on()) out.add(target.getName());
        if (showHealth.on()) out.add(String.format("HP %.1f / %.0f", target.getHealth(), target.getMaxHealth()));
        if (showDistance.on()) out.add(String.format("%.1f blocks", mc.thePlayer.getDistanceToEntity(target)));
        return out;
    }

    private List<String> sample() {
        List<String> out = new ArrayList<String>();
        if (showName.on()) out.add("Player");
        if (showHealth.on()) out.add("HP 14.0 / 20");
        if (showDistance.on()) out.add("3.2 blocks");
        return out;
    }
}
