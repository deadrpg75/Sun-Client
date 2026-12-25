package com.sunclient.live;

import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.*;

/** The few things Mixin keeps to itself that weaving a class a second time needs. */
final class FabricLiveMixins {
    private FabricLiveMixins() {}

    static List<IMixinInfo> of(IMixinConfig c) throws ReflectiveOperationException { return new ArrayList<>(LiveMods.<List<IMixinInfo>>field(c, "mixins")); }

    private static Object info(String name) throws ReflectiveOperationException {
        return LiveMods.method(Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo", true, IMixinInfo.class.getClassLoader()), "fromCache", String.class).invoke(null, name.replace('.', '/'));
    }

    /** Mixin numbers unique names per class: start over, so the same mixins give the same names. */
    static void freshNames(String cls) throws ReflectiveOperationException {
        Object info = info(cls);
        if (info == null) return;
        LiveMods.method(LiveMods.field(info, "methodMapper").getClass(), "reset").invoke(LiveMods.<Object>field(info, "methodMapper"));
        LiveMods.setField(info, "appliedMixins", null);
    }

    static void detach(IMixinConfig c) throws ReflectiveOperationException {
        for (IMixinInfo m : of(c)) for (String t : m.getTargetClasses()) {
            Object info = info(t);
            if (info == null) continue;
            Set<Object> on = LiveMods.field(info, "mixins");
            on.remove(m);
            LiveMods.setField(info, "appliedMixins", null);
        }
    }
}
