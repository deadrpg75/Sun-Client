package com.vortexclient.fabric;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.IMetadataSerializer;
import net.minecraft.util.ResourceLocation;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * Sun Client's assets/ (textures, fonts, shaders, sounds) as a built-in resource pack. Forge does this for every
 * mod; Legacy Fabric needs its API for it, which Sun Client doesn't ship, so the client adds its own pack.
 */
public final class ModResourcePack implements IResourcePack {
    private final ModContainer mod;
    private final Set<String> domains = new HashSet<String>();

    public ModResourcePack(String modId) {
        mod = FabricLoader.getInstance().getModContainer(modId).orElseThrow(() -> new IllegalStateException("no mod " + modId));
        for (Path root : mod.getRootPaths()) {
            Path assets = root.resolve("assets");
            if (!Files.isDirectory(assets)) continue;
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(assets)) {
                for (Path d : ds) if (Files.isDirectory(d)) domains.add(d.getFileName().toString().replace("/", ""));
            } catch (IOException ignored) {}
        }
    }

    private Path path(ResourceLocation loc) {
        return mod.findPath("assets/" + loc.getResourceDomain() + "/" + loc.getResourcePath()).orElse(null);
    }

    @Override public InputStream getInputStream(ResourceLocation loc) throws IOException {
        Path p = path(loc);
        if (p == null || !Files.isRegularFile(p)) throw new FileNotFoundException(loc.toString());
        return Files.newInputStream(p);
    }

    @Override public boolean resourceExists(ResourceLocation loc) {
        Path p = path(loc);
        return p != null && Files.isRegularFile(p);
    }

    @Override public Set<String> getResourceDomains() { return domains; }

    @Override public <T extends IMetadataSection> T getPackMetadata(IMetadataSerializer s, String section) { return null; }

    @Override public BufferedImage getPackImage() throws IOException { throw new FileNotFoundException("pack.png"); }

    @Override public String getPackName() { return "Sun Client"; }
}
