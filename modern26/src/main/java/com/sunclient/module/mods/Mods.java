package com.sunclient.module.mods;

import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;

/**
 * The non-HUD Solar mods. Most work through mixins (com.sunclient.mixin) that read these modules' settings,
 * so a switched-off mod costs nothing but a boolean check.
 */
public final class Mods {
    private Mods() {}

    /** Lowers your shield (and optionally its blocking pose) so it covers less of the screen. */
    public static final class LowShield extends Module {
        public final Setting.Num height = add(new Setting.Num("Height", 0.2, 0.0, 0.6, 0.02));
        public final Setting.Bool whileBlocking = add(new Setting.Bool("Also while blocking", true));
        public final Setting.Num scale = add(new Setting.Num("Size", 1.0, 0.5, 1.0, 0.05));
        public LowShield() { super("low_shield", "Low Shield", "Lowers your shield", Category.PVP, false); tag = "Axe · Sword"; }
    }

    /** Every shield (yours and other players') is tinted green while it works and red while it's disabled. */
    public static final class ShieldColors extends Module {
        public final Setting.Color ready = add(new Setting.Color("Ready colour", 0xFF5CE65C));
        public final Setting.Color disabled = add(new Setting.Color("Disabled colour", 0xFFFF4D4D));
        public final Setting.Bool others = add(new Setting.Bool("Other players' shields", true));
        public ShieldColors() { super("shield_colors", "Shield Colours", "Green ready, red disabled shields.", Category.PVP, true); tag = "Axe · Sword"; }
    }

    /** Moves the burning overlay down and makes it see-through. */
    public static final class LowFire extends Module {
        public final Setting.Num height = add(new Setting.Num("Height", 0.3, 0.0, 0.5, 0.02));
        public final Setting.Num opacity = add(new Setting.Num("Opacity", 0.6, 0.1, 1.0, 0.05));
        public LowFire() { super("low_fire", "Low Fire", "Lower fire overlay", Category.PVP, true); tag = "Every kit"; }
    }

    /** Shrinks the totem pop animation that fills the screen. */
    public static final class SmallTotem extends Module {
        public final Setting.Num scale = add(new Setting.Num("Size", 0.4, 0.1, 1.0, 0.05));
        public final Setting.Bool hide = add(new Setting.Bool("Hide completely", false));
        public SmallTotem() { super("small_totem", "Small Totem", "Smaller totem pop animation", Category.PVP, false); tag = "Crystal · Mace"; }
    }

    /** Recolours the red hurt flash on entities. */
    public static final class HitColor extends Module {
        public final Setting.Color color = add(new Setting.Color("Colour", 0x9AFF5A3C));
        public HitColor() {
            super("hit_color", "Sunburn", "Custom hit colour", Category.PVP, false);
            color.onChange = com.sunclient.hooks.OverlayTextureHook::repaint;
        }
        @Override protected void onEnable() { com.sunclient.hooks.OverlayTextureHook.repaint(); }
        @Override protected void onDisable() { com.sunclient.hooks.OverlayTextureHook.repaint(); }
    }

    /**
     * More hit particles, crit / sharpness particles on every hit you land (the server's damage event confirms the
     * hit, so misses and hits that do no damage show nothing), and a blocker for particles right at the camera.
     */
    public static final class Particles extends Module {
        public final Setting.Num crit = add(new Setting.Num("Multiplier", 2, 1, 10, 1).suffix("x"));
        public final Setting.Bool everyHit = add(new Setting.Bool("Particles on every hit", true));
        public final Setting.Bool alwaysCrit = add(new Setting.Bool("Crits on every hit", true).when(everyHit::on));
        public final Setting.Bool alwaysSharp = add(new Setting.Bool("Sharpness on every hit", true).when(everyHit::on));
        public final Setting.Bool blocker = add(new Setting.Bool("Hide particles near your eyes", true));
        public final Setting.Num blockRadius = add(new Setting.Num("Hiding radius", 1, 0.5, 3, 0.5).suffix(" blocks").when(blocker::on));

        /** Targets you hit this tick, and which kinds Minecraft already showed on them (1 crit, 2 sharpness). */
        private final java.util.Set<Integer> hits = new java.util.LinkedHashSet<>();
        private final java.util.Map<Integer, Integer> shown = new java.util.HashMap<>();

        public Particles() {
            super("particles", "Particles", "More hit particles", Category.PVP, false);
            // turning "every hit" on turns both kinds on; turning both kinds off turns it off
            everyHit.onChange = () -> { if (everyHit.on()) { alwaysCrit.set(true); alwaysSharp.set(true); } };
            alwaysCrit.onChange = () -> { if (!alwaysCrit.on() && !alwaysSharp.on()) everyHit.set(false); };
            alwaysSharp.onChange = () -> { if (!alwaysCrit.on() && !alwaysSharp.on()) everyHit.set(false); };
        }

        /** The server says you damaged this entity. */
        public void hit(int entityId) { if (on() && everyHit.on()) hits.add(entityId); }

        /** Minecraft shows a crit (action 4) or sharpness (5) on this entity. */
        public void vanilla(int entityId, int action) { if (on()) shown.merge(entityId, action == 4 ? 1 : 2, (a, b) -> a | b); }

        /** Every client tick while on (after the packets): every hit gets the kinds Minecraft didn't show already, so real crits are never doubled. */
        @Override public void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (!hits.isEmpty() && mc.level != null) {
                int n = crit.i();
                for (int id : hits) {
                    net.minecraft.world.entity.Entity e = mc.level.getEntity(id);
                    if (e == null) continue;
                    int bits = shown.getOrDefault(id, 0);
                    if (alwaysCrit.on() && (bits & 1) == 0) for (int i = 0; i < n; i++) mc.particleEngine.createTrackingEmitter(e, net.minecraft.core.particles.ParticleTypes.CRIT);
                    if (alwaysSharp.on() && (bits & 2) == 0) for (int i = 0; i < n; i++) mc.particleEngine.createTrackingEmitter(e, net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT);
                }
            }
            hits.clear();
            shown.clear();
        }

        /** True if a particle at x, y, z is within the hiding radius of the camera (it is then not drawn). */
        public boolean hides(double x, double y, double z, net.minecraft.world.phys.Vec3 cam) {
            if (!on() || !blocker.on()) return false;
            double dx = x - cam.x, dy = y - cam.y, dz = z - cam.z, r = blockRadius.get();
            return dx * dx + dy * dy + dz * dz < r * r;
        }
    }

    /** Zoom: hold the key, scroll to zoom further. */
    public static final class Telescope extends Module {
        public final Setting.Key key = add(new Setting.Key("Zoom key", () -> com.sunclient.SunClient.ZOOM));
        public final Setting.Num factor = add(new Setting.Num("Zoom", 4, 2, 16, 0.5).suffix("x"));
        public final Setting.Bool scroll = add(new Setting.Bool("Scroll to zoom", true));
        public final Setting.Bool smooth = add(new Setting.Bool("Smooth", true));
        public final Setting.Bool cinematic = add(new Setting.Bool("Smooth camera", false));
        public final Setting.Bool toggle = add(new Setting.Bool("Toggle instead of hold", false));
        public double extra = 1, current = 1;
        public boolean active;
        private boolean cinematicBefore;
        public Telescope() { super("zoom", "Telescope", "Hold a key to zoom", Category.UTILITY, true); }

        /** Called every frame with the key state; eases the zoom in and out. */
        public double fovMultiplier(boolean keyDown) {
            Minecraft mc = Minecraft.getInstance();
            boolean want = on() && keyDown && mc.gui.screen() == null;
            if (want != active) {
                active = want;
                if (cinematic.on()) {
                    if (want) { cinematicBefore = mc.options.smoothCamera; mc.options.smoothCamera = true; }
                    else mc.options.smoothCamera = cinematicBefore;
                }
                if (!want) extra = 1;
            }
            double target = active ? 1.0 / (factor.get() * extra) : 1.0;
            if (smooth.on()) current += (target - current) * 0.35;
            else current = target;
            if (Math.abs(current - target) < 0.0005) current = target;
            return current;
        }
    }

    /** Full brightness everywhere (works like night vision, without the effect). */
    public static final class Daylight extends Module {
        public Daylight() { super("fullbright", "Daylight", "See clearly in the dark", Category.VISUAL, false); }
    }

    /** Your own time of day. */
    public static final class GoldenHour extends Module {
        public final Setting.Choice time = add(new Setting.Choice("Time", "Sunset", "Sunrise", "Day", "Noon", "Sunset", "Night", "Midnight", "Exact"));
        public final Setting.Num exact = add(new Setting.Num("Exact time", 12500, 0, 24000, 100) {
            @Override public void setFraction(double f) { super.setFraction(f); time.set("Exact"); }     // moving it picks Exact
        });
        public GoldenHour() {
            super("time_changer", "Golden Hour", "Your own time of day", Category.VISUAL, false);
        }
        public long dayTime() {
            switch (time.get()) {
                case "Sunrise": return 23200;
                case "Day": return 1000;
                case "Noon": return 6000;
                case "Night": return 14500;
                case "Midnight": return 18000;
                case "Exact": return (long) exact.get().doubleValue();
                default: return 12400;
            }
        }
    }

    /** No rain or thunder for you. */
    public static final class ClearSkies extends Module {
        public ClearSkies() { super("clear_weather", "Clear Skies", "Hides rain and snow", Category.VISUAL, false); }
    }

    /** Chat timestamps, longer history, stacked repeats. */
    public static final class ChatTweaks extends Module {
        public final Setting.Bool stack = add(new Setting.Bool("Stack repeated messages", true));
        public final Setting.Num history = add(new Setting.Num("History", 500, 100, 2000, 50).suffix(" lines"));
        public ChatTweaks() { super("chat", "Chat Tweaks", "Stacked repeats, longer history", Category.UTILITY, false); }
    }

    /** Your own name tag in third person. */
    public static final class OwnNametag extends Module {
        public OwnNametag() { super("own_nametag", "Own Name Tag", "Your name tag in F5", Category.VISUAL, false); }
    }

    /** Custom block outline. */
    public static final class Highlight extends Module {
        public final Setting.Color color = add(new Setting.Color("Outline colour", 0xCCFFB347));
        public final Setting.Num width = add(new Setting.Num("Thickness", 2.5, 1, 8, 0.5));
        public final Setting.Bool fill = add(new Setting.Bool("Block overlay", true));
        public final Setting.Color fillColor = add(new Setting.Color("Overlay colour", 0xFFFFFFFF));
        public final Setting.Num fillOpacity = add(new Setting.Num("Overlay opacity", 25, 5, 80, 5).suffix("%"));
        public Highlight() {
            super("block_outline", "Highlight", "Outline and overlay on blocks", Category.VISUAL, false);
            fillColor.when(fill::on);
            fillOpacity.when(fill::on);
        }
        public boolean overlay() { return on() && fill.on(); }

        /** Every box of the block's shape as six see-through faces, a hair larger than the block. */
        public void draw(com.mojang.blaze3d.vertex.PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer vc,
                         net.minecraft.world.phys.shapes.VoxelShape shape, double ox, double oy, double oz) {
            int c = ((int) Math.round(fillOpacity.get() * 2.55) << 24) | (fillColor.argb() & 0xFFFFFF);
            shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
                float e = 0.002f;
                float a = (float) (x1 + ox) - e, b = (float) (y1 + oy) - e, d = (float) (z1 + oz) - e;
                float A = (float) (x2 + ox) + e, B = (float) (y2 + oy) + e, D = (float) (z2 + oz) + e;
                float[][] q = {{a, b, d, A, b, d, A, b, D, a, b, D}, {a, B, d, a, B, D, A, B, D, A, B, d}, {a, b, d, a, B, d, A, B, d, A, b, d},
                        {a, b, D, A, b, D, A, B, D, a, B, D}, {a, b, d, a, b, D, a, B, D, a, B, d}, {A, b, d, A, B, d, A, B, D, A, b, D}};
                for (float[] f : q) for (int i = 0; i < 12; i += 3) vc.addVertex(pose, f[i], f[i + 1], f[i + 2]).setColor(c);
            });
        }
    }

    /** Sends a message when a game ends. */
    public static final class AutoGG extends Module {
        public final Setting.Text message = add(new Setting.Text("Message", "gg"));
        public final Setting.Text triggers = add(new Setting.Text("Triggers", "won the match,Winner:,1st Killer,has won,Victory!,You won"));
        public final Setting.Num delay = add(new Setting.Num("Delay", 1.0, 0, 5, 0.5).suffix(" s"));
        public long sendAt = -1;
        public AutoGG() { super("auto_gg", "Auto GG", "Says gg after games", Category.UTILITY, false); }
        @Override public void tick() {
            if (sendAt > 0 && System.currentTimeMillis() >= sendAt) {
                sendAt = -1;
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.getConnection() != null) mc.getConnection().sendChat(message.get());
            }
        }
        public void onMessage(String s) {
            if (!on() || sendAt > 0) return;
            for (String t : triggers.get().split(",")) {
                t = t.trim();
                if (!t.isEmpty() && s.contains(t)) { sendAt = System.currentTimeMillis() + (long) (delay.get() * 1000); return; }
            }
        }
    }

    /** Hand and item view tweaks (cosmetic). */
    public static final class HandView extends Module {
        public final Setting.Num scale = add(new Setting.Num("Item size", 1.0, 0.4, 1.4, 0.05));
        public final Setting.Num offsetX = add(new Setting.Num("Sideways", 0, -0.5, 0.5, 0.02));
        public final Setting.Num offsetY = add(new Setting.Num("Height", 0, -0.5, 0.5, 0.02));
        public final Setting.Bool noBob = add(new Setting.Bool("No hand bobbing", false));
        public HandView() { super("hand_view", "Hand View", "Held item size and position", Category.VISUAL, false); }
    }


    /** Tap sprint once to keep sprinting (Minecraft's own toggle sprint, switched for you). */
    /** Menu Pause: the Right Shift menu (every tab) pauses a singleplayer world; servers and open LAN worlds never pause. */
    public static final class MenuPause extends Module {
        public MenuPause() { super("menu_pause", "Menu Pause", "Right Shift pauses singleplayer", Category.UTILITY, true); }

        /** True if the Solar menu should pause the game right now. */
        public static boolean pauses() {
            Minecraft mc = Minecraft.getInstance();
            return com.sunclient.module.Modules.MENU_PAUSE.on() && mc.level != null && mc.hasSingleplayerServer();
        }
    }

    public static final class ToggleSprint extends Module {
        public final Setting.Bool sneak = add(new Setting.Bool("Toggle sneak too", false));
        private Boolean beforeSprint, beforeSneak;
        public ToggleSprint() { super("toggle_sprint", "Toggle Sprint", "Tap once to keep sprinting", Category.UTILITY, true); }
        @Override public void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (beforeSprint == null) { beforeSprint = mc.options.toggleSprint().get(); beforeSneak = mc.options.toggleCrouch().get(); }
            if (!mc.options.toggleSprint().get()) mc.options.toggleSprint().set(true);
            if (mc.options.toggleCrouch().get() != sneak.on()) mc.options.toggleCrouch().set(sneak.on());
        }
        @Override protected void onDisable() {
            Minecraft mc = Minecraft.getInstance();
            if (beforeSprint != null) { mc.options.toggleSprint().set(beforeSprint); mc.options.toggleCrouch().set(beforeSneak); }
            beforeSprint = beforeSneak = null;
        }
    }

    /** Less or no camera shake when you get hit. */
    public static final class NoHurtCam extends Module {
        public final Setting.Num shake = add(new Setting.Num("Shake", 0, 0, 100, 5).suffix("%"));
        private Double before;
        public NoHurtCam() {
            super("no_hurt_cam", "No Hurt Cam", "Less camera shake when hit", Category.PVP, false);
            shake.onChange = this::apply;
        }
        private void apply() {
            if (!on()) return;
            Minecraft mc = Minecraft.getInstance();
            if (before == null) before = mc.options.damageTiltStrength().get();
            mc.options.damageTiltStrength().set(shake.get() / 100.0);
        }
        @Override protected void onEnable() { apply(); }
        @Override public void tick() { if (Math.abs(Minecraft.getInstance().options.damageTiltStrength().get() - shake.get() / 100.0) > 0.001) apply(); }
        @Override protected void onDisable() { if (before != null) Minecraft.getInstance().options.damageTiltStrength().set(before); before = null; }
    }

    /** Time stamps on chat messages. */
    public static final class ChatTimestamps extends Module {
        public final Setting.Bool seconds = add(new Setting.Bool("Seconds", false));
        public final Setting.Bool twelve = add(new Setting.Bool("12-hour", false));
        public ChatTimestamps() { super("chat_timestamps", "Chat Timestamps", "Times on chat messages", Category.UTILITY, false); }
    }

    /** Fuse time above lit TNT. */
    public static final class TntCountdown extends Module {
        public final Setting.Bool decimals = add(new Setting.Bool("Decimals", true));
        public TntCountdown() { super("tnt_countdown", "TNT Countdown", "Time left above lit TNT", Category.VISUAL, true); }
    }

    /** FPS boost: a cap while the window is in the background, and lighter particles. */
    public static final class SolarFlare extends Module {
        public final Setting.Num background = add(new Setting.Num("FPS when tabbed out", 30, 5, 120, 5).suffix(" FPS"));
        public final Setting.Bool fewerParticles = add(new Setting.Bool("Fewer particles", false));
        /** The world's resolution while a shader pack is on (WorldScale); the HUD always stays sharp. */
        public final Setting.Choice shaderResolution = add(new Setting.Choice("Shader resolution", "Auto", "Auto", "100%", "90%", "80%", "70%", "60%", "50%"));
        public final Setting.Num shaderFps = add(new Setting.Num("Auto holds", 60, 30, 120, 5).suffix(" FPS"));
        /** Minimap mods draw their map into a texture every frame; more often than the screen shows is wasted (PipRate). */
        public final Setting.Num minimapRate = add(new Setting.Num("Minimap refresh rate", 60, 20, 250, 10).suffix(" FPS"));
        private Integer limitBefore;
        public SolarFlare() { super("fps_boost", "Solar Flare", "Extra FPS savings", Category.UTILITY, true); }
        @Override public void tick() {
            Minecraft mc = Minecraft.getInstance();
            boolean focused = mc.isWindowActive() || Boolean.getBoolean("sun.hidden");   // unattended tests run unfocused
            if (!focused && limitBefore == null) { limitBefore = mc.options.framerateLimit().get(); mc.options.framerateLimit().set(background.i()); }
            else if (focused && limitBefore != null) { mc.options.framerateLimit().set(limitBefore); limitBefore = null; }
            if (fewerParticles.on() && mc.options.particles().get() == net.minecraft.server.level.ParticleStatus.ALL)
                mc.options.particles().set(net.minecraft.server.level.ParticleStatus.DECREASED);
        }
        @Override protected void onDisable() {
            if (limitBefore != null) { Minecraft.getInstance().options.framerateLimit().set(limitBefore); limitBefore = null; }
        }
        @Override public String tab() { return "Performance"; }
    }
}
