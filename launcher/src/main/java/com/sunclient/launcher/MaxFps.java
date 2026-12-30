package com.sunclient.launcher;

import java.io.File;
import java.util.*;

/**
 * "Max FPS" on a Mac means Retina off: the whole game, menus too, is drawn at 1x. (On Windows the same setting is
 * "High resolution", where off only makes the picture blurry, so it stays as it is there.)
 */
final class MaxFps {
    private MaxFps() {}

    static final String NAME = "Max FPS";

    /** Retina on or off in an instance's (or a shared copy's) Sun Client settings. */
    static void retina(File dir, boolean modern, boolean on) {
        Map<String, Map<String, Object>> c = new LinkedHashMap<String, Map<String, Object>>();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("retina", on);
        c.put(modern ? "client" : "", m);
        SolarPresets.patchJson(file(dir, modern), c);
    }

    /**
     * Once, for instances made before this was the default: turns Retina off where Max FPS is in use. A second pass
     * (0.1.8) catches Max FPS instances that Sun Client's own Max FPS video preset had set to "Menus only".
     */
    static void updateOld(Paths paths, Instances instances, Settings s) {
        if (s.maxFpsRetina && s.maxFpsRetina2) return;
        if (Platform.isMac()) {
            Set<File> done = new HashSet<File>();
            for (Instance in : instances.all()) {
                if (!in.game().solar()) continue;
                if (done.add(in.dir)) old(in.dir, in.modern(), in.recommended);
                if (!in.ownSettings) old(SettingsSync.dir(paths, in), in.modern(), in.recommended);   // what Play copies in
            }
        }
        s.maxFpsRetina = true;
        s.maxFpsRetina2 = true;
        s.save();
    }

    private static void old(File dir, boolean modern, boolean maxFpsInstance) {
        File f = file(dir, modern);
        if (!f.isFile()) return;
        try {
            Map<String, Object> root = Json.obj(Json.parse(SolarPresets.read(f)));
            if (root == null) return;
            Map<String, Object> c = modern ? Json.obj(root.get("client")) : root;
            String preset = String.valueOf(c == null ? "" : c.get("preset"));
            boolean chosen = NAME.equals(preset) || modern && (NAME.equals(root.get("preset")) || NAME.equals(root.get("pendingPreset")));
            // another preset picked in the Max FPS instance (Balanced, Max quality) or Retina "Full": left alone
            boolean other = "Balanced".equals(preset) || "Max quality".equals(preset);
            boolean full = c != null && Boolean.FALSE.equals(c.get("lowResWorld"));
            if (!other && (chosen || maxFpsInstance && !full)) retina(dir, modern, false);
        } catch (Exception ignored) {}
    }

    private static File file(File dir, boolean modern) { return new File(dir, modern ? "config/sunclient.json" : "config/sun-client.json"); }
}
