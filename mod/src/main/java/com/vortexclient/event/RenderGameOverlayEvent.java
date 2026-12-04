package com.vortexclient.event;

import net.minecraft.client.gui.ScaledResolution;

public class RenderGameOverlayEvent extends Event {
    /** The HUD parts Sun Client cares about: the whole HUD and the crosshair. */
    public enum ElementType { ALL, CROSSHAIRS }

    public final float partialTicks;
    public final ScaledResolution resolution;
    public final ElementType type;

    public RenderGameOverlayEvent(float partialTicks, ScaledResolution resolution, ElementType type) {
        this.partialTicks = partialTicks;
        this.resolution = resolution;
        this.type = type;
    }

    /** Before the element is drawn; cancel to skip it. */
    public static class Pre extends RenderGameOverlayEvent {
        public Pre(float partialTicks, ScaledResolution resolution, ElementType type) { super(partialTicks, resolution, type); }
    }

    public static class Post extends RenderGameOverlayEvent {
        public Post(float partialTicks, ScaledResolution resolution, ElementType type) { super(partialTicks, resolution, type); }
    }
}
