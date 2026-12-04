package com.vortexclient.util;

/**
 * Rethrows a checked exception unchanged. Forge's GuiScreen input methods declare IOException, Legacy Fabric's
 * don't, so Sun Client's screen overrides declare nothing and pass anything a super call throws straight through.
 */
public final class Sneaky {
    private Sneaky() {}

    public static RuntimeException rethrow(Throwable t) { return Sneaky.<RuntimeException>sneak(t); }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneak(Throwable t) throws T { throw (T) t; }
}
