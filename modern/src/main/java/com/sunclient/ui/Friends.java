package com.sunclient.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Your party and friends in the lobby (config/sunclient-friends.json), as on 1.8.9. */
public final class Friends {
    private Friends() {}

    public static final class Member {
        public String name = "", skin = "", pose = "stand", cape = "none";
        public boolean leader;
        public Member() {}
        public Member(String name) { this.name = name; }
    }

    private static final class Data { List<Member> party = new ArrayList<>(), friends = new ArrayList<>(); boolean youLead = true; }

    private static Data data;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("sunclient-friends.json"); }

    private static Data d() {
        if (data == null) {
            try { data = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), new TypeToken<Data>() {}.getType()); } catch (Exception ignored) {}
            if (data == null) data = new Data();
            if (data.party == null) data.party = new ArrayList<>();
            if (data.friends == null) data.friends = new ArrayList<>();
        }
        return data;
    }

    public static List<Member> party() { return d().party; }
    public static List<Member> friends() { return d().friends; }
    public static boolean youLead() { return d().youLead; }

    public static void save() {
        try { Files.writeString(file(), GSON.toJson(d()), StandardCharsets.UTF_8); } catch (Exception ignored) {}
    }
}
