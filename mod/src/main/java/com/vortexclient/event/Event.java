package com.vortexclient.event;

/** Base of Sun Client's game events. Forge (bridge) and Fabric (mixins) both post them through {@link EventBus}. */
public class Event {
    private boolean canceled;

    public void setCanceled(boolean c) { canceled = c; }
    public boolean isCanceled() { return canceled; }
}
