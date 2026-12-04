package com.vortexclient.event;

import net.minecraft.client.renderer.RenderGlobal;

/** After the world is drawn, before the hand: draw things in the world here. */
public class RenderWorldLastEvent extends Event {
    public final RenderGlobal context;
    public final float partialTicks;

    public RenderWorldLastEvent(RenderGlobal context, float partialTicks) { this.context = context; this.partialTicks = partialTicks; }
}
