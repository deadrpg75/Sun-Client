package com.sunclient.module;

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
    private static final String[] HUD = {"Text and background|Style|Text colour|Background|Text shadow",
            "Size and opacity|Scale|Opacity"};

    private static void put(String id, String... groups) { TABLE.put(id, groups); }

    static {
        put("armor", "Items|Low durability warning|Show percent|Held item|Show durability");
        put("potions", "Colours|Name colour|Time colour");
        put("shield_status", "Colours|Ready colour|Disabled colour");
        put("cooldowns", "Colours|Background|Bar colour");
        put("direction", "Colours|Background|Marker");
        put("keystrokes", "Colours|Key colour|Pressed colour|Text colour|Pressed text colour");
        put("music", "Look|Background|Bar color");
        put("scoreboard", "Background|Background|Background opacity|Title background|Title bar opacity|Border|Border color|Rounded corners|Padding",
                "Text|Text opacity|Text shadow|Line spacing");
        put("recorder", "Video|Frame rate|Quality|Resolution", "Shadow rewind|Shadow rewind (keep the last seconds)|Rewind length");
        put("block_outline", "Overlay|Overlay colour|Overlay opacity", "Outline|Outline colour|Thickness");
        put("crosshair", "Size|Size|Gap|Thickness", "Colour|Colour|Outline|Outline colour", "Focal Point|Focal Point|Focal colour");
        put("damage_tint", "Critical health|Pulse when critical|Critical below", "Hit flash|Flash when hit|Flash opacity");
        put("tier_tagger", "Where it shows|Show on name tags|Show in tab list|Show your own tier", "What it shows|Show game mode|Show retired tiers|Colour by tier");
        put("zoom", "Camera|Smooth|Smooth camera|Toggle instead of hold");
        put("nick_hider", "Where it shows|In chat|In the tab list|On your name tag|On the scoreboard");
        put("skin_layers_3d", "Where it shows|Sleeves in first person|Other players|Detail distance");
        put("sun_coach", "Match reports|Match reports|Tell me in chat when a report is ready|Save match files");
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
