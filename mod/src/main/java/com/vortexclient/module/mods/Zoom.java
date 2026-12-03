package com.vortexclient.module.mods;

import com.vortexclient.module.setting.KeySetting;
import com.vortexclient.VortexClient;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.NumberSetting;

/** Hold the zoom key (default C) for a smooth zoom; scroll while zooming to change strength. */
public class Zoom extends Module {
    public final KeySetting key = add(new KeySetting("Zoom key", VortexClient.ZOOM));
    private final NumberSetting factor = add(new NumberSetting("Zoom level", 4, 2, 10, 0.5, "x"));
    private final BoolSetting smoothCamera = add(new BoolSetting("Cinematic camera", true));
    private final BoolSetting scrollToZoom = add(new BoolSetting("Scroll to adjust", true));

    private float current = 1f;
    private float scrollExtra = 0f;
    private long lastNanos = System.nanoTime();
    private boolean zooming;
    private boolean savedSmoothCamera;

    public Zoom() { super("Telescope", "Zoom: hold the zoom key to zoom in, scroll to adjust", Category.MODS, true); withId("zoom"); }

    public boolean isZooming() { return zooming; }

    /** Called every frame. */
    public void update() {
        long now = System.nanoTime();
        float dt = Math.min((now - lastNanos) / 1.0e9f, 0.1f);
        lastNanos = now;

        boolean want = isEnabled() && mc.currentScreen == null && VortexClient.ZOOM.isKeyDown();
        if (want != zooming) {
            zooming = want;
            if (want) {
                scrollExtra = 0f;
                savedSmoothCamera = mc.gameSettings.smoothCamera;
                if (smoothCamera.on()) mc.gameSettings.smoothCamera = true;
            } else {
                mc.gameSettings.smoothCamera = savedSmoothCamera;
            }
        }
        float target = zooming ? Math.max(1.5f, Math.min(30f, factor.getFloat() + scrollExtra)) : 1f;
        float before = current;
        current += (target - current) * (1f - (float) Math.exp(-dt * 18f));
        if (Math.abs(current - target) < 0.001f) current = target;
        // Minecraft only re-picks which chunks to draw when the camera moves or turns. A changing FOV
        // doesn't count, so after zooming out the chunks that were outside the zoomed view stayed
        // missing until you moved. Mark the visible-chunk list stale while the zoom changes.
        if (current != before && mc.renderGlobal != null) mc.renderGlobal.setDisplayListEntitiesDirty();
    }

    /** Returns true if the scroll was used for zoom (so the hotbar shouldn't change). */
    public boolean onScroll(int wheel) {
        if (!zooming || !scrollToZoom.on() || wheel == 0) return false;
        scrollExtra += wheel > 0 ? 1f : -1f;
        return true;
    }

    public float apply(float fov) { return fov / current; }
}
