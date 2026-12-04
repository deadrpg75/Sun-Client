package com.vortexclient.event;

public class TickEvent extends Event {
    public enum Phase { START, END }

    public final Phase phase;

    public TickEvent(Phase phase) { this.phase = phase; }

    /** Once per client tick (20 per second), around Minecraft.runTick. */
    public static class ClientTickEvent extends TickEvent {
        public ClientTickEvent(Phase phase) { super(phase); }
    }

    /** Once per frame, around EntityRenderer.updateCameraAndRender. */
    public static class RenderTickEvent extends TickEvent {
        public final float renderTickTime;
        public RenderTickEvent(Phase phase, float renderTickTime) { super(phase); this.renderTickTime = renderTickTime; }
    }
}
