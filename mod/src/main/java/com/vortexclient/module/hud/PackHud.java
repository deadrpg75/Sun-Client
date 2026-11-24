package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import net.minecraft.client.resources.ResourcePackRepository;

import java.util.Collections;
import java.util.List;

/** The resource pack you're using. */
public class PackHud extends TextHud {
    public PackHud() { super("Pack Display", "Name of your resource pack", false, 0.995f, 0.92f); }

    @Override
    protected List<String> lines(boolean editing) {
        List<ResourcePackRepository.Entry> packs = mc.getResourcePackRepository().getRepositoryEntries();
        String name = packs.isEmpty() ? "Default" : packs.get(packs.size() - 1).getResourcePackName();
        if (name.toLowerCase().endsWith(".zip")) name = name.substring(0, name.length() - 4);
        return Collections.singletonList(name.replaceAll("§.", ""));
    }
}
