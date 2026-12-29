package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;

/**
 * Sun Client video settings: Minecraft's (and Sodium's) video options in one tidy page, grouped, with quality presets
 * on top. "More video options" opens the screen it replaced. Solar Settings → Display → Sun Client video settings
 * (or the switch at the bottom of this page) turns it off.
 */
public class VideoScreen extends SunSettingsScreen {
    /** The screen this one replaced (vanilla's or Sodium's video settings), shown by "More video options". */
    private final Screen original;
    /** Set while opening {@link #original} on purpose, so it isn't replaced again. */
    public static boolean bypass;
    private String dragging;
    private final ClientSettings s = ClientSettings.get();
    private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac");

    public VideoScreen(Screen parent, Screen original) { super(parent); this.original = original; }

    /** MinecraftMixin: should this screen be replaced by ours? */
    public static boolean replaces(Screen screen) {
        if (screen == null || bypass || !ClientSettings.get().sunVideo || screen instanceof VideoScreen) return false;
        String n = screen.getClass().getName();
        if (screen instanceof net.minecraft.client.gui.screens.options.VideoSettingsScreen) return true;
        return n.contains("sodium") && (n.contains("VideoSettings") || n.contains("OptionsScreen") || n.contains("OptionsGUI"));
    }

    /** Sodium's page, kept for "More video options" while the branching menu shows Minecraft's own options. */
    private static Screen sodium;

    /** A screen opened from this page (Iris' shader packs…) and the page it came from. */
    private static Screen child;
    private static VideoScreen childOf;

    /** MinecraftMixin: every setScreen goes through here. */
    public static Screen filter(Screen screen, Screen from) {
        if (from instanceof VideoScreen && screen != null && screen != ((VideoScreen) from).parent && !replaces(screen)) {
            child = screen;
            childOf = (VideoScreen) from;
        }
        if (!replaces(screen)) return screen;
        // Back / Done from that screen: it returns to Sodium's or Minecraft's page, which would open a new copy of this
        // page with the child as its parent, and Back would then loop between the two forever
        if (from != null && from == child && childOf != null) { VideoScreen v = childOf; child = null; childOf = null; return v; }
        return instead(screen, from);
    }

    /** What opens instead of {@code screen}: this page, or with the branching Esc menu Minecraft's own options as branches. */
    public static Screen instead(Screen screen, Screen from) {
        // Back from this page to the menu it was opened from: replacing that again would never let you out
        if (from instanceof VideoScreen && ((VideoScreen) from).parent == screen) return screen;
        if (!Radial.applies(from)) return new VideoScreen(from, screen);
        if (screen instanceof net.minecraft.client.gui.screens.options.VideoSettingsScreen) return screen;
        sodium = screen;
        net.minecraft.client.Minecraft m = net.minecraft.client.Minecraft.getInstance();
        return new net.minecraft.client.gui.screens.options.VideoSettingsScreen(from, m, m.options);
    }

    /** From the branching video menu to this page and its quality presets. */
    public static Screen presetsFrom(Screen menu) { return new VideoScreen(menu, sodium); }

    // ------------------------------------------------------------------ presets

    public static final String[] PRESETS = {"Max FPS", "Balanced", "Quality", "Ultra"};
    public static final String[] PRESET_NOTE = {"Every frame you can get.", "Sharp and smooth.", "Far and detailed.", "Everything on."};

    /** Applies a quality preset to Minecraft's options and Sun Client's resolution. */
    public static void apply(String preset) {
        Options o = net.minecraft.client.Minecraft.getInstance().options;
        ClientSettings s = ClientSettings.get();
        int q = java.util.Arrays.asList(PRESETS).indexOf(preset);
        if (q < 0) return;
        pick(o.graphicsPreset(), q == 0 ? "FAST" : q == 3 ? "FABULOUS" : "FANCY");
        set(o.renderDistance(), new int[]{8, 12, 16, 24}[q]);
        set(o.simulationDistance(), new int[]{6, 8, 10, 12}[q]);
        set(o.ambientOcclusion(), q > 0);
        set(o.biomeBlendRadius(), new int[]{0, 2, 3, 5}[q]);
        set(o.mipmapLevels(), 4);
        set(o.maxAnisotropyBit(), new int[]{1, 1, 2, 3}[q]);
        pick(o.textureFiltering(), q >= 2 ? "ANISOTROPIC" : "RGSS");
        set(o.entityDistanceScaling(), new double[]{0.75, 1.0, 1.25, 1.5}[q]);
        pick(o.cloudStatus(), q == 0 ? "OFF" : q == 1 ? "FAST" : "FANCY");
        pick(o.particles(), q == 0 ? "MINIMAL" : q == 1 ? "DECREASED" : "ALL");
        set(o.entityShadows(), q > 0);
        set(o.cutoutLeaves(), q > 0);
        set(o.improvedTransparency(), q == 3);
        if (q == 0) { set(o.enableVsync(), false); set(o.framerateLimit(), 260); }
        if (MAC) {
            s.retina = true;
            s.lowResWorld = q < 1;                 // all but Max FPS keep the world at full Retina resolution
            s.syncRetina();
        }
        s.videoPreset = preset;
        o.save();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void set(OptionInstance opt, Object v) { try { opt.set(v); } catch (Throwable ignored) {} }

    /** Sets an enum option by its constant name (skipped if this version has no such value). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void pick(OptionInstance opt, String name) {
        try {
            Object cur = opt.get();
            if (!(cur instanceof Enum)) return;
            for (Object c : cur.getClass().getEnumConstants()) if (((Enum) c).name().equalsIgnoreCase(name)) { opt.set(c); return; }
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------ page

    @Override protected boolean panel() { return false; }
    @Override protected String menuTab() { return null; }

    @Override
    public void removed() { mc.options.save(); super.removed(); }

    @Override
    protected void render(float pt) {
        float top = header("Video Settings", "Saved automatically");
        float pad = pad();
        float colW = Math.min(460, width - pad * 2);
        float x = (width - colW) / 2f;
        top = categoryBar(x, top, colW);
        float viewTop = top + 4, viewH = height - viewTop - 6;
        contentTop(viewTop);
        if (!mouseDown) dragging = null;
        Options o = mc.options;

        clip(0, viewTop, width, viewH);
        float y = viewTop - scroll;

        y = section("Quality presets", "One click sets everything below. Change anything after and it becomes your own.", x, y);
        y = presets(x, y, colW) + 10;

        y = section("Display", null, x, y);
        if (MAC) {
            final String[] R = {"Off", "Menus only", "Full"};
            y = row(x, y, colW, "Resolution", "Full draws the world at Retina sharpness. Menus only: sharp menus, HUD and lyrics, world at 1x.", chipsC("res", R,
                    !s.retina ? "Off" : s.lowResWorld ? "Menus only" : "Full", v -> { s.retina = !"Off".equals(v); s.lowResWorld = "Menus only".equals(v); s.syncRetina(); custom(); }));
        }
        y = row(x, y, colW, "Fullscreen", "Fill the whole screen.", bool("fs", o.fullscreen()));
        y = row(x, y, colW, "VSync", "Matches your display. Smooth, but caps FPS.", bool("vs", o.enableVsync()));
        y = row(x, y, colW, "Max framerate", "260 = unlimited.", slider("fps", o.framerateLimit(), 10, 260, 10, v -> v >= 260 ? "Unlimited" : v + ""));
        y = row(x, y, colW, "Brightness", "Moody to bright.", sliderD("gamma", o.gamma(), 0, 1, d -> Math.round(d * 100) + "%"));
        y = row(x, y, colW, "GUI scale", "Size of menus and the HUD. 0 = auto.", slider("gui", o.guiScale(), 0, 6, 1, v -> v == 0 ? "Auto" : v + "x"));

        y = section("World", null, x, y);
        y = row(x, y, colW, "Render distance", "How far you see, in chunks. Biggest effect on FPS.", slider("rd", o.renderDistance(), 2, 32, 1, v -> v + " chunks"));
        y = row(x, y, colW, "Simulation distance", "How far mobs and crops keep working.", slider("sd", o.simulationDistance(), 5, 32, 1, v -> v + " chunks"));
        y = row(x, y, colW, "Graphics", "Fast, Fancy or Fabulous (best transparency).", enumC("gfx", o.graphicsPreset()));
        y = row(x, y, colW, "Smooth lighting", "Soft shadows in corners.", bool("ao", o.ambientOcclusion()));
        y = row(x, y, colW, "Biome blend", "Smooth colour between biomes.", slider("bb", o.biomeBlendRadius(), 0, 7, 1, v -> v == 0 ? "Off" : (v * 2 + 1) + "x" + (v * 2 + 1)));
        y = row(x, y, colW, "Entity distance", "How far mobs and players show.", sliderD("ed", o.entityDistanceScaling(), 0.5, 5, d -> Math.round(d * 100) + "%"));
        y = row(x, y, colW, "Chunk updates", "When nearby block changes show up.", enumC("cu", o.prioritizeChunkUpdates()));

        y = section("Textures", null, x, y);
        y = row(x, y, colW, "Mipmaps", "Removes shimmer on far blocks. 0 = sharp but noisy.", slider("mip", o.mipmapLevels(), 0, 4, 1, v -> v == 0 ? "Off" : v + ""));
        y = row(x, y, colW, "Texture filtering", "Anisotropic keeps the ground sharp at an angle.", enumC("tf", o.textureFiltering()));
        y = row(x, y, colW, "Anisotropy", "Strength of anisotropic filtering.", slider("an", o.maxAnisotropyBit(), 0, 3, 1, v -> (1 << v) + "x"));
        y = row(x, y, colW, "Leaves", "On: see through leaves (fancy). Off: solid, faster.", bool("lv", o.cutoutLeaves()));
        y = row(x, y, colW, "Improved transparency", "Glass and water layered right. Costs FPS.", bool("it", o.improvedTransparency()));

        y = section("Effects", null, x, y);
        y = row(x, y, colW, "Clouds", "Off, flat or 3D.", enumC("cl", o.cloudStatus()));
        y = row(x, y, colW, "Particles", "Smoke, crits, rain splashes.", enumC("pa", o.particles()));
        y = row(x, y, colW, "Entity shadows", "Round shadows under mobs.", bool("sh", o.entityShadows()));
        y = row(x, y, colW, "View bobbing", "Camera sways as you walk.", bool("bob", o.bobView()));
        y = row(x, y, colW, "Vignette", "Darker screen edges.", bool("vig", o.vignette()));
        y = row(x, y, colW, "FOV effects", "Zoom when sprinting or with speed.", sliderD("fove", o.fovEffectScale(), 0, 1, d -> Math.round(d * 100) + "%"));
        y = row(x, y, colW, "Distortion", "Nausea and portal wobble.", sliderD("dist", o.screenEffectScale(), 0, 1, d -> Math.round(d * 100) + "%"));

        y = section("More", null, x, y);
        y = row(x, y, colW, "More video options", original != null && original.getClass().getName().contains("sodium")
                ? "Sodium's full settings page." : "Minecraft's own video settings page.", button("More", () -> { bypass = true; try { mc.gui.setScreen(original != null ? original : new net.minecraft.client.gui.screens.options.VideoSettingsScreen(parent, mc, mc.options)); } finally { bypass = false; } }));
        y = row(x, y, colW, "Sun Client video settings", "Off: the Video Settings button opens Minecraft's (or Sodium's) page again.", toggleControl("sunvideo", s.sunVideo, () -> {
            s.sunVideo = false; bypass = true;
            try { mc.gui.setScreen(original != null ? original : new net.minecraft.client.gui.screens.options.VideoSettingsScreen(parent, mc, mc.options)); } finally { bypass = false; }
        }));

        unclip();
        scrollMax = Math.max(0, (y + scroll) - (viewTop + viewH) + 12);
    }

    private void custom() { s.videoPreset = ""; }

    private float presets(float x, float y, float w) {
        float gap = 6, cw = (w - gap * 3) / 4f, h = 46;
        for (int i = 0; i < PRESETS.length; i++) {
            final String p = PRESETS[i];
            float cx = x + i * (cw + gap);
            boolean sel = p.equals(s.videoPreset);
            boolean over = hit(cx, y, cw, h, () -> { apply(p); UiSound.click(); });
            float f = fade("vp" + p, over);
            Theme.card(cx, y - f, cw, h, 8, sel ? Theme.ACCENT : Theme.SURFACE);
            Text.draw(p, cx + 10, y - f + 9, 9, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK_STRONG);
            Text.draw(Text.trim(PRESET_NOTE[i], cw - 16, 7, Text.REGULAR), cx + 10, y - f + 26, 7, Text.REGULAR, sel ? 0xE0FFFFFF : Theme.INK_SOFT);
        }
        return y + h;
    }

    // ------------------------------------------------------------------ controls

    private Control bool(final String key, final OptionInstance<Boolean> opt) {
        return toggleControl(key, Boolean.TRUE.equals(opt.get()), () -> { opt.set(!Boolean.TRUE.equals(opt.get())); custom(); });
    }

    private Control button(final String label, final Runnable r) {
        return new Control() {
            public void draw(float rx, float ry, float rw) {
                boolean over = hit(rx, ry, rw, 16, r);
                RenderUtil.roundedRect(rx, ry, rw, 16, 8, RenderUtil.lerpColor(Theme.SURFACE_LO, Theme.SURFACE_HI, fade("b" + label, over)));
                Text.centered(label, rx + rw / 2f, ry + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.INK);
            }
            public float width() { return Text.width(label, 7, Text.SEMIBOLD) + 22; }
        };
    }

    private Control chipsC(final String key, final String[] opts, final String cur, final Pick pick) {
        return new Control() {
            public void draw(float rx, float ry, float rw) { chips(key, opts, cur, rx, ry, pick); }
            public float width() { return chipsWidth(opts); }
        };
    }

    /** Chips for every value of an enum option, labelled with Minecraft's own names. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Control enumC(final String key, final OptionInstance opt) {
        Object cur = opt.get();
        if (!(cur instanceof Enum)) return chipsC(key, new String[]{String.valueOf(cur)}, String.valueOf(cur), v -> {});
        final Object[] all = cur.getClass().getEnumConstants();
        final String[] names = new String[all.length];
        String now = null;
        for (int i = 0; i < all.length; i++) {
            names[i] = label(all[i]);
            if (all[i] == cur) now = names[i];
        }
        return chipsC(key, names, now, v -> {
            for (int i = 0; i < all.length; i++) if (names[i].equals(v)) { try { opt.set(all[i]); } catch (Throwable ignored) {} custom(); }
        });
    }

    private static String label(Object v) {
        try {                                  // Minecraft's own name for the value (getCaption on every version that has it)
            java.lang.reflect.Method m;
            try { m = v.getClass().getMethod("getCaption"); } catch (NoSuchMethodException e) { m = v.getClass().getMethod("caption"); }
            Object c = m.invoke(v);
            if (c instanceof net.minecraft.network.chat.Component) return ((net.minecraft.network.chat.Component) c).getString();
        } catch (Throwable ignored) {}
        String n = ((Enum<?>) v).name().replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private Control slider(final String key, final OptionInstance<Integer> opt, final int min, final int max, final int step,
                           final java.util.function.IntFunction<String> fmt) {
        return sliderBase(key, (opt.get() - min) / (float) (max - min), fmt.apply(opt.get()), f -> {
            int v = Math.round((min + f * (max - min)) / step) * step;
            v = Math.max(min, Math.min(max, v));
            if (v != opt.get()) { try { opt.set(v); } catch (Throwable ignored) {} custom(); }
        });
    }

    private Control sliderD(final String key, final OptionInstance<Double> opt, final double min, final double max,
                            final java.util.function.DoubleFunction<String> fmt) {
        return sliderBase(key, (float) ((opt.get() - min) / (max - min)), fmt.apply(opt.get()), f -> {
            double v = Math.round((min + f * (max - min)) * 100) / 100.0;
            if (Math.abs(v - opt.get()) > 1e-6) { try { opt.set(v); } catch (Throwable ignored) {} custom(); }
        });
    }

    private interface Drag { void to(float fraction); }

    private Control sliderBase(final String key, final float frac, final String text, final Drag drag) {
        return new Control() {
            public void draw(float rx, float ry, float rw) {
                float w = 110;
                hit(rx - 4, ry, w + 8, 16, () -> dragging = key);
                if (key.equals(dragging)) drag.to(Math.max(0, Math.min(1, (mx - rx) / w)));
                float f = Math.max(0, Math.min(1, frac));
                RenderUtil.roundedRect(rx, ry + 7, w, 2, 1, Theme.LINE);
                RenderUtil.roundedRect(rx, ry + 7, w * f, 2, 1, Theme.ACCENT);
                RenderUtil.circle(rx + w * f, ry + 8, 4, Theme.SURFACE_HI);
                RenderUtil.circle(rx + w * f, ry + 8, 3, Theme.ACCENT);
                Text.right(text, rx + rw, ry + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK);
            }
            public float width() { return 110 + 64; }
        };
    }
}
