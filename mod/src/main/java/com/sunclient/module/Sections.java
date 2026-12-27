package com.sunclient.module;

import com.sunclient.module.setting.Setting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Sorts every mod's options into groups: its main options (always open) and folding groups below them. A mod can name
 * its own groups with Module.section; otherwise they come from the table here. Options nobody grouped are main ones.
 */
public final class Sections {
    private Sections() {}

    /** Mod id → groups, each "Title|option|option"; "* colour" = every option ending in that. */
    private static final Map<String, String[]> TABLE = new HashMap<String, String[]>();
    /** The options all HUD elements share. */
    private static final String[] HUD = {"Background|Background|Background color|Background opacity|Rounded corners|Border|Border color|Padding",
            "Text style|Text align|Line spacing|Brackets|Text shadow|Text color|Separate label color|Label color",
            "Size and opacity|Scale|Opacity"};

    private static void put(String id, String... groups) { TABLE.put(id, groups); }

    static {
        put("armor_hud", "Items|Low durability warning|Show held item|Durability");
        put("coordinates", "More information|Show biome|Show chunk|Show Nether / Overworld coords");
        put("music", "Keys|Play / pause key|Next song key|Previous song key", "Look|Background|Bar color");
        put("potion_effects", "Details|Potion colour names|Blink when ending|Time bar");
        put("scoreboard", "Background|Background|Background color|Background opacity|Title bar opacity|Border|Border color|Rounded corners|Padding",
                "Text|Title color|Text opacity|Text shadow|Line spacing");
        put("particle_changer", "Every hit|Particles on every hit|Crits on every hit|Sharpness on every hit|Only hits that do damage", "Particle blocker|Hide particles near your eyes|Hiding radius");
        put("stopwatch", "Behaviour|Start when you join a world|Hide while stopped at zero");
        put("recorder", "Video|Frame rate|Quality|Resolution", "Shadow rewind|Shadow rewind (keep the last seconds)|Rewind length");
        put("better_sounds", "Player|Footsteps|Item pickup and XP|Eating and drinking|Breaking and placing", "World|Rain and thunder|Mobs|Everything else");
        put("block_outline", "Overlay|Overlay color|Overlay opacity", "Outline|Outline color|Thickness|Outline opacity");
        put("boss_bar", "Size and position|Size|Move down", "Text and colours|Name color|Bar tint|Text shadow");
        put("crosshair", "Colour|Color|Opacity|Black outline|Invert like vanilla", "Size|Length|Gap|Thickness|Pixel art scale");
        put("damage_tint", "Critical health|Pulse when critical|Critical below", "Hit flash|Flash when hit|Flash opacity");
        put("target_crosshair", "Colour|Change colour|Colour|Opacity");
        put("glint_colorizer", "Animation|Rainbow|Rainbow speed|Glint speed");
        put("hitboxes", "Direction lines|Eye-height line|Eye line colour|Look direction|Look direction colour", "Colours|* colour", "Line width|* line width");
        put("item_customizer", "Position|Left / right|Up / down|Forward / back", "Rotation|Tilt|Turn|Roll");
        put("fps_boost", "Entities and blocks|Entity render distance|Apply to players|Chest/sign/skull distance", "HUD|HUD caching|HUD refresh rate");
        put("screenshot_uploader", "Upload|Upload automatically|Copy the link after uploading|Imgur client ID (for uploads)");
        put("skin_layers_3d", "Where it shows|Sleeves in first person|Other players|Detail distance");
        put("sun_coach", "Match reports|Match reports|Tell me in chat when a report is ready|Save match files");
        put("tab_editor", "Header and footer|Show header|Show footer", "Look|Background opacity|Highlight yourself|Your name colour");
        put("team_view", "Marker|Marker colour|Use team colour|Marker size", "Label|Show distance|Show name");
        put("tier_tagger", "Where it shows|Show on name tags|Show in tab list|Name tag distance|Show your own tier", "What it shows|Show game mode|Show retired tiers|Color by tier");
        put("titles", "Size and position|Title size|Subtitle size|Height on screen", "Look|Opacity|Fade in and out|Text shadow|Background|Background color");
        put("waypoints", "Labels|Labels|Label size|Edge arrows|Max distance");
    }

    static List<Section> of(Module m) {
        List<Setting<?>> left = new ArrayList<Setting<?>>(m.getSettings());
        List<Section> boxes = new ArrayList<Section>();
        Section main = null;
        for (Section s : m.sections) {
            left.removeAll(s.rows);
            left.remove(s.master);
            if (s.title == null) main = s; else boxes.add(s);
        }
        if (m.sections.isEmpty()) {
            group(TABLE.get(m.getId()), left, boxes);
            if (m instanceof HudModule) group(HUD, left, boxes);
            // a HUD element without options of its own: its size comes first
            if (left.isEmpty() && !boxes.isEmpty()) left.addAll(boxes.remove(boxes.size() - 1).rows);
        }
        if (main != null) left.addAll(0, main.rows);
        List<Section> out = new ArrayList<Section>();
        if (!left.isEmpty()) out.add(new Section(null, null, left.toArray(new Setting<?>[0])));
        out.addAll(boxes);
        return out;
    }

    private static void group(String[] groups, List<Setting<?>> left, List<Section> out) {
        if (groups != null) for (String g : groups) {
            String[] p = g.split("\\|");
            List<Setting<?>> rows = new ArrayList<Setting<?>>();
            for (int i = 1; i < p.length; i++) {
                String want = p[i].toLowerCase(Locale.ROOT);
                for (Setting<?> s : new ArrayList<Setting<?>>(left)) {
                    String n = s.getName().toLowerCase(Locale.ROOT);
                    if (want.startsWith("*") ? n.endsWith(want.substring(1)) : n.equals(want)) { rows.add(s); left.remove(s); }
                }
            }
            if (rows.size() == 1) left.addAll(rows);             // not worth a box of its own
            else if (!rows.isEmpty()) out.add(new Section(p[0], null, rows.toArray(new Setting<?>[0])));
        }
    }

    /** For the hidden test: groups in the table whose mod or options don't exist. */
    public static List<String> mistakes(Iterable<? extends Module> all) {
        List<String> bad = new ArrayList<String>();
        Map<String, Module> byId = new HashMap<String, Module>();
        for (Module m : all) byId.put(m.getId(), m);
        for (Map.Entry<String, String[]> e : TABLE.entrySet()) {
            Module m = byId.get(e.getKey());
            if (m == null) { bad.add("no mod " + e.getKey()); continue; }
            for (String g : e.getValue()) {
                String[] p = g.split("\\|");
                for (int i = 1; i < p.length; i++) {
                    boolean hit = p[i].startsWith("*");
                    for (Setting<?> s : m.getSettings()) hit |= s.getName().equalsIgnoreCase(p[i]);
                    if (!hit) bad.add(e.getKey() + ": " + p[i]);
                }
            }
        }
        return bad;
    }
}
