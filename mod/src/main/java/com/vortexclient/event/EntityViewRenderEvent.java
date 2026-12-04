package com.vortexclient.event;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;

public class EntityViewRenderEvent extends Event {
    public final EntityRenderer renderer;
    public final Entity entity;
    public final Block block;
    public final double renderPartialTicks;

    public EntityViewRenderEvent(EntityRenderer renderer, Entity entity, Block block, double renderPartialTicks) {
        this.renderer = renderer; this.entity = entity; this.block = block; this.renderPartialTicks = renderPartialTicks;
    }

    /** The fog / sky clear colour; change red, green, blue. */
    public static class FogColors extends EntityViewRenderEvent {
        public float red, green, blue;

        public FogColors(EntityRenderer r, Entity e, Block b, double t, float red, float green, float blue) {
            super(r, e, b, t);
            this.red = red; this.green = green; this.blue = blue;
        }
    }

    /** The field of view in degrees. */
    public static class FOVModifier extends EntityViewRenderEvent {
        private float fov;

        public FOVModifier(EntityRenderer r, Entity e, Block b, double t, float fov) { super(r, e, b, t); this.fov = fov; }

        public float getFOV() { return fov; }
        public void setFOV(float fov) { this.fov = fov; }
    }
}
