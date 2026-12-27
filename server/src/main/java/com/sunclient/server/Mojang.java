package com.sunclient.server;

import com.google.gson.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/**
 * Checks with Mojang that a player owns the account they say. The client tells Mojang "I'm joining server X" with its
 * own token (which never comes here), then Mojang tells us who joined X: the same check Minecraft servers do.
 */
final class Mojang {
    record Profile(UUID id, String name) {}

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final String base;

    Mojang(String base) { this.base = base; }

    Profile joined(String name, String serverId) {
        if (name == null || !name.matches("[A-Za-z0-9_]{1,16}")) throw new Refused("That isn't a Minecraft name.");
        HttpResponse<String> r;
        try {
            r = http.send(HttpRequest.newBuilder(URI.create(base + "/session/minecraft/hasJoined?username="
                    + URLEncoder.encode(name, StandardCharsets.UTF_8) + "&serverId=" + serverId))
                    .timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            throw new Refused("Mojang's sign-in service isn't answering. Try again in a minute.");
        }
        if (r.statusCode() == 204 || r.statusCode() == 403) throw new Refused("Mojang couldn't confirm your Minecraft account.");
        if (r.statusCode() != 200) throw new Refused("Mojang's sign-in service has a problem (" + r.statusCode() + "). Try again in a minute.");
        try {
            JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
            return new Profile(Ids.uuid(o.get("id").getAsString()), o.get("name").getAsString());
        } catch (RuntimeException e) {
            throw new Refused("Mojang sent an answer SunNet doesn't understand. Try again in a minute.");
        }
    }
}
