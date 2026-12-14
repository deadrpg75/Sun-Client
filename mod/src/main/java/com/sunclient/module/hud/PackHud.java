package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.client.resources.ResourcePackRepository;

import java.util.Collections;
import java.util.List;

/** The resource pack you're using. */
public class PackHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Pack: [pack]");
    private final BoolSetting showLabel = add(new BoolSetting("Show label", false));
    private final BoolSetting all = add(new BoolSetting("Show every pack", false));
    private final BoolSetting hideDefault = add(new BoolSetting("Hide with no pack", false));
    private final BoolSetting colors = add(new BoolSetting("Keep pack name colors", false));

    public PackHud() { super("Pack Display", "Name of your resource pack", false, 0.995f, 0.92f); }

    @Override
    protected List<String> lines(boolean editing) {
        List<ResourcePackRepository.Entry> packs = mc.getResourcePackRepository().getRepositoryEntries();
        if (packs.isEmpty() && hideDefault.on() && !editing) return Collections.emptyList();
        if (all.on() && packs.size() > 1) {
            List<String> out = new java.util.ArrayList<String>();
            if (showLabel.on()) out.add("Packs:");
            for (int i = packs.size() - 1; i >= 0; i--) out.add(clean(packs.get(i).getResourcePackName()));
            return out;
        }
        String name = packs.isEmpty() ? "Default" : clean(packs.get(packs.size() - 1).getResourcePackName());
        return Collections.singletonList(shaped(showLabel.on() ? "Pack: " + name : name, "pack", name));
    }

    private String clean(String name) {
        if (name.toLowerCase().endsWith(".zip")) name = name.substring(0, name.length() - 4);
        return colors.on() ? name + "\u00a7r" : name.replaceAll("\u00a7.", "");
    }
}
