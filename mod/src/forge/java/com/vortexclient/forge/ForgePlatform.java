package com.vortexclient.forge;

import com.vortexclient.platform.Platform;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import java.util.ArrayList;
import java.util.List;

final class ForgePlatform extends Platform {
    @Override public String name() { return "Forge"; }

    @Override public void registerKey(KeyBinding key) { ClientRegistry.registerKeyBinding(key); }

    @Override public List<ModInfo> mods() {
        List<ModInfo> out = new ArrayList<ModInfo>();
        for (final ModContainer m : Loader.instance().getModList()) {
            String desc = m.getMetadata() != null ? m.getMetadata().description : null;
            StringBuilder authors = new StringBuilder();
            if (m.getMetadata() != null && m.getMetadata().authorList != null)
                for (String a : m.getMetadata().authorList) authors.append(authors.length() == 0 ? "" : ", ").append(a);
            ConfigFactory config = null;
            IModGuiFactory f = null;
            try { f = FMLClientHandler.instance().getGuiFactoryFor(m); } catch (Throwable ignored) {}
            if (f != null && f.mainConfigGuiClass() != null) {
                final Class<? extends GuiScreen> gui = f.mainConfigGuiClass();
                config = new ConfigFactory() {
                    public GuiScreen create(GuiScreen parent) throws Exception { return gui.getConstructor(GuiScreen.class).newInstance(parent); }
                };
            }
            out.add(new ModInfo(m.getModId(), m.getName(), m.getVersion(), desc, authors.toString(), config));
        }
        return out;
    }
}
