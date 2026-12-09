package com.vortexclient.gui.lobby;

import com.vortexclient.cosmetic.CapeArt;
import com.vortexclient.cosmetic.Catalog;
import com.vortexclient.cosmetic.Cosmetic;
import com.vortexclient.cosmetic.HiTex;
import com.vortexclient.cosmetic.Slot;
import net.minecraft.util.ResourceLocation;

/**
 * The Sun Client capes in the vanilla cape layout, painted at 4096 x 2048 by {@link CapeArt}: the design sits on the
 * outside face (what others see), the lining on the inside.
 */
public final class Capes {
    private Capes() {}

    /** The cape's texture, or null for "none" / unknown / the Elytra Wings. */
    public static ResourceLocation texture(String id) {
        if (id == null || id.equals("none")) return null;
        Cosmetic c = Catalog.get(Slot.CAPE, id);
        if (c == null) return null;
        return HiTex.location("cape_" + c.id, CapeArt.W, CapeArt.H, CapeArt.painter(c));
    }
}
