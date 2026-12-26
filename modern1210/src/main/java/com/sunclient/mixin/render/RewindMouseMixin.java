package com.sunclient.mixin.render;

import com.sunclient.rewind.ReplayScreen;
import com.sunclient.rewind.RewindAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rewind's mouse lock: grabbed without closing the replay, and the movement turns the replay camera, not you. */
@Mixin(MouseHandler.class)
public abstract class RewindMouseMixin implements RewindAccess.Mouse {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private boolean mouseGrabbed;
    @Shadow private boolean ignoreFirstMove;
    @Shadow private double xpos, ypos, accumulatedDX, accumulatedDY;

    @Override
    public void sun$lock(boolean on) {
        mouseGrabbed = on;
        xpos = minecraft.getWindow().getScreenWidth() / 2.0;
        ypos = minecraft.getWindow().getScreenHeight() / 2.0;
        accumulatedDX = accumulatedDY = 0;
        ignoreFirstMove = true;
    }

    @Inject(method = "handleAccumulatedMovement", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$replayLook(CallbackInfo ci) {
        if (!mouseGrabbed || !ReplayScreen.mouseLocked()) return;
        ReplayScreen.lockedMove(accumulatedDX, accumulatedDY);
        accumulatedDX = accumulatedDY = 0;
        ci.cancel();
    }
}
