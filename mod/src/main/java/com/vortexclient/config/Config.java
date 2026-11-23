package com.vortexclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vortexclient.VortexClient;
import com.vortexclient.module.Module;
import com.vortexclient.module.ModuleManager;

import java.io.*;
import java.nio.charset.Charset;

/** Saves every module's state to .minecraft/config/vortex.json. */
public class Config {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private final File file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public Config(File file) { this.file = file; }

    public void load(ModuleManager modules) {
        if (file.exists()) {
            Reader reader = null;
            try {
                reader = new InputStreamReader(new FileInputStream(file), UTF8);
                JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
                for (Module m : modules.all()) {
                    JsonElement e = root.get(m.getId());
                    if (e != null && e.isJsonObject()) m.load(e.getAsJsonObject());
                }
            } catch (Exception e) {
                VortexClient.LOG.warn("Could not read {}, using defaults", file, e);
            } finally {
                closeQuietly(reader);
            }
        }
        for (Module m : modules.all()) m.initialize();
    }

    public void save(ModuleManager modules) {
        JsonObject root = new JsonObject();
        for (Module m : modules.all()) {
            JsonObject o = new JsonObject();
            m.save(o);
            root.add(m.getId(), o);
        }
        Writer writer = null;
        try {
            file.getParentFile().mkdirs();
            writer = new OutputStreamWriter(new FileOutputStream(file), UTF8);
            writer.write(gson.toJson(root));
        } catch (IOException e) {
            VortexClient.LOG.warn("Could not save {}", file, e);
        } finally {
            closeQuietly(writer);
        }
    }

    private static void closeQuietly(Closeable c) {
        if (c != null) try { c.close(); } catch (IOException ignored) {}
    }
}
