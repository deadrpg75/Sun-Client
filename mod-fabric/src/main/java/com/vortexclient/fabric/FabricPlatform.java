package com.vortexclient.fabric;

import com.vortexclient.platform.Platform;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

final class FabricPlatform extends Platform {
    @Override public String name() { return "Legacy Fabric"; }

    @Override public void registerKey(KeyBinding key) {
        GameSettings s = Minecraft.getMinecraft().gameSettings;
        if (Arrays.asList(s.keyBindings).contains(key)) return;
        KeyBinding[] k = Arrays.copyOf(s.keyBindings, s.keyBindings.length + 1);
        k[k.length - 1] = key;
        s.keyBindings = k;
    }

    @Override public List<ModInfo> mods() {
        List<ModInfo> out = new ArrayList<ModInfo>();
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            ModMetadata m = c.getMetadata();
            if ("java".equals(m.getId()) || m.getId().startsWith("fabric-") && m.getId().endsWith("-v1")) continue;
            StringBuilder authors = new StringBuilder();
            for (Person p : m.getAuthors()) authors.append(authors.length() == 0 ? "" : ", ").append(p.getName());
            out.add(new ModInfo(m.getId(), m.getName(), m.getVersion().getFriendlyString(), m.getDescription(), authors.toString(), null));
        }
        out.sort(new Comparator<ModInfo>() {
            public int compare(ModInfo a, ModInfo b) { return a.name.compareToIgnoreCase(b.name); }
        });
        return out;
    }
}
