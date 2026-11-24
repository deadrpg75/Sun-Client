package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.Collections;
import java.util.List;

/** Distance of your last hit (display only, like Lunar's reach display). */
public class ReachHud extends TextHud {
    public static ReachHud INSTANCE;
    private double reach = -1;
    private long when;

    public ReachHud() {
        super("Reach Display", "Distance of your last hit", false, 0.005f, 0.455f);
        INSTANCE = this;
    }

    public void onHit() {
        MovingObjectPosition hit = mc.objectMouseOver;
        if (hit == null || hit.hitVec == null || mc.thePlayer == null) return;
        Vec3 eyes = mc.thePlayer.getPositionEyes(1f);
        reach = eyes.distanceTo(hit.hitVec);
        when = System.currentTimeMillis();
    }

    @Override
    protected List<String> lines(boolean editing) {
        if (editing) return Collections.singletonList("2.87 blocks");
        if (reach < 0 || System.currentTimeMillis() - when > 3000) return Collections.singletonList("Hasn't attacked");
        return Collections.singletonList(String.format("%.2f blocks", reach));
    }
}
