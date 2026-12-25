package com.sunclient.minigame;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;

/**
 * Sound effects and music of the minigames, and the two mute buttons in the bottom right corner of each game. Each
 * game has its own looping track (assets/sun/sounds/game); Minecraft's own music stays quiet while one is open.
 * Both follow the master volume only, so a muted Music slider doesn't silence a game whose music is switched on.
 */
public final class GameSound {
    private GameSound() {}

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int SIZE = 18, GAP = 4, EDGE = 6;
    private static final String[] NOTE = {"...######", "...######", "...#....#", "...#....#", "...#....#", ".###..###", ".###..###"};
    private static final String[] SPEAKER = {"....#..#.", "...##...#", "#####.#.#", "#####.#.#", "#####.#.#", "...##...#", "....#..#."};

    private static String track;                 // the open game's track (null = no game open)
    private static ISound playing;
    private static long startedAt;

    /** True while a minigame is open: Minecraft's music waits. */
    public static boolean active() { return track != null; }

    /** The game's track, looping until {@link #close()}. Call it every frame: it starts, resumes and mutes the music. */
    static void music(String name) {
        boolean on = ClientSettings.get().gameMusic;
        if (!name.equals(track)) { stop(); track = name; }
        if (!on) { stop(); return; }
        long now = System.currentTimeMillis();
        // started just now, or still running; a sound reload (F3+T, sound settings) ends it, so it's started again
        if (playing != null && (now - startedAt < 3000 || mc.getSoundHandler().isSoundPlaying(playing))) return;
        stop();
        playing = new Sound("game.music." + name, 0.55f, 1f, true);
        startedAt = now;
        mc.getSoundHandler().playSound(playing);
    }

    private static void stop() {
        if (playing != null) mc.getSoundHandler().stopSound(playing);
        playing = null;
    }

    /** The game was left. */
    static void close() { stop(); track = null; }

    static void play(String name, float volume, float pitch) {
        if (ClientSettings.get().gameSounds) mc.getSoundHandler().playSound(new Sound("game." + name, volume, pitch, false));
    }

    // ------------------------------------------------------------------ the two buttons

    private static int x(GuiScreen s, int i) { return s.width - EDGE - SIZE - (1 - i) * (SIZE + GAP); }

    private static int over(GuiScreen s, int mx, int my) {
        int y = s.height - EDGE - SIZE;
        if (my < y || my >= y + SIZE) return -1;
        for (int i = 0; i < 2; i++) if (mx >= x(s, i) && mx < x(s, i) + SIZE) return i;
        return -1;
    }

    /** Draws the music and sound buttons over the game. */
    static void draw(GuiScreen s, int mx, int my) {
        ClientSettings c = ClientSettings.get();
        int o = over(s, mx, my), y = s.height - EDGE - SIZE;
        for (int i = 0; i < 2; i++) {
            boolean on = i == 0 ? c.gameMusic : c.gameSounds;
            int x = x(s, i);
            Gui.drawRect(x, y, x + SIZE, y + SIZE, o == i ? 0xC0404040 : 0x90000000);
            Gui.drawRect(x, y, x + SIZE, y + 1, 0x60FFFFFF);
            String[] icon = i == 0 ? NOTE : SPEAKER;
            for (int r = 0; r < icon.length; r++) for (int k = 0; k < 9; k++)
                if (icon[r].charAt(k) == '#') Gui.drawRect(x + 5 + k, y + 6 + r, x + 6 + k, y + 7 + r, on ? 0xFFFFFFFF : 0xFF808080);
            if (!on) for (int k = 0; k < 12; k++) Gui.drawRect(x + 3 + k, y + 3 + k, x + 5 + k, y + 4 + k, 0xFFFF5555);
        }
        if (o >= 0) {
            boolean on = o == 0 ? c.gameMusic : c.gameSounds;
            String t = (o == 0 ? "Music " : "Sounds ") + (on ? "§aon" : "§coff") + " §7(" + (o == 0 ? "M" : "N") + ")";
            mc.fontRendererObj.drawStringWithShadow(t, s.width - EDGE - mc.fontRendererObj.getStringWidth(t), y - 12, 0xFFFFFF);
        }
    }

    /** A click on one of the buttons: true when it was used up. */
    static boolean click(GuiScreen s, int mx, int my) {
        int o = over(s, mx, my);
        if (o >= 0) toggle(o == 0);
        return o >= 0;
    }

    /** M mutes the music, N the sounds. */
    static boolean key(int key) {
        if (key != Keyboard.KEY_M && key != Keyboard.KEY_N) return false;
        toggle(key == Keyboard.KEY_M);
        return true;
    }

    private static void toggle(boolean music) {
        ClientSettings c = ClientSettings.get();
        if (music) c.gameMusic = !c.gameMusic; else c.gameSounds = !c.gameSounds;
        c.save();
        com.sunclient.util.UiSound.click();
    }

    private static final class Sound extends PositionedSound {
        Sound(String name, float volume, float pitch, boolean loop) {
            super(new ResourceLocation("sun", name));
            this.volume = volume;
            this.pitch = Math.max(0.5f, Math.min(2f, pitch));
            this.repeat = loop;
            this.repeatDelay = 0;
            this.attenuationType = ISound.AttenuationType.NONE;
        }
    }
}
