package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

/**
 * Sound effects and music of the minigames, and the two mute buttons in the bottom right corner of the game. The music
 * loops until the game is left; Minecraft's own music stays quiet meanwhile. Both follow the master and UI volume.
 */
final class GameSound {
    private GameSound() {}

    private static final String[] NOTE = {"...######", "...######", "...#....#", "...#....#", "...#....#", ".###..###", ".###..###"};
    private static final String[] SPEAKER = {"....#..#.", "...##...#", "#####.#.#", "#####.#.#", "#####.#.#", "...##...#", "....#..#."};
    private static SoundInstance playing;
    private static long startedAt, hushedAt;

    private static SoundInstance sound(String name, float volume, float pitch, boolean loop) {
        return new SimpleSoundInstance(ResourceLocation.fromNamespaceAndPath("sunclient", "game." + name), SoundSource.UI, volume,
                Math.max(0.5f, Math.min(2f, pitch)), SoundInstance.createUnseededRandom(), loop, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
    }

    /** Keeps the game's track going (or silent, when it's muted). Call it every frame. */
    static void music(String name) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (now - hushedAt > 1500) { hushedAt = now; mc.getMusicManager().stopPlaying(); }
        if (!ClientSettings.get().gameMusic) { close(); return; }
        if (playing != null && (now - startedAt < 3000 || mc.getSoundManager().isActive(playing))) return;
        close();
        playing = sound("music." + name, 0.55f, 1f, true);
        startedAt = now;
        mc.getSoundManager().play(playing);
    }

    /** The game was left (or its music muted). */
    static void close() {
        if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
        playing = null;
    }

    static void play(String name, float volume, float pitch) {
        if (ClientSettings.get().gameSounds) Minecraft.getInstance().getSoundManager().play(sound(name, volume, pitch, false));
    }

    static void toggle(boolean music) {
        ClientSettings c = ClientSettings.get();
        if (music) c.gameMusic = !c.gameMusic; else c.gameSounds = !c.gameSounds;
        c.persist();
    }

    /** M mutes the music, N the sounds. */
    static boolean key(int key) {
        if (key != Keyboard.KEY_M && key != Keyboard.KEY_N) return false;
        toggle(key == Keyboard.KEY_M);
        return true;
    }

    /** The music and sound buttons, bottom right. */
    static void buttons(SunScreen s) {
        ClientSettings c = ClientSettings.get();
        float size = 22, y = s.height - 10 - size;
        for (int i = 0; i < 2; i++) {
            final boolean music = i == 0;
            boolean on = music ? c.gameMusic : c.gameSounds;
            float x = s.width - 10 - size - (1 - i) * (size + 5);
            boolean over = s.hit(x, y, size, size, () -> toggle(music));
            RenderUtil.roundedRect(x, y, size, size, 6, over ? 0xC0303840 : 0x90101418);
            RenderUtil.roundedOutline(x, y, size, size, 6, 1, 0x40FFFFFF);
            String[] icon = music ? NOTE : SPEAKER;
            for (int r = 0; r < icon.length; r++) for (int k = 0, e; k < 9; k = e + 1) {
                for (e = k; e < 9 && icon[r].charAt(e) == '#'; e++) {}
                if (e > k) RenderUtil.rect(x + 6.5f + k, y + 7.5f + r, e - k, 1, on ? 0xFFFFFFFF : 0xFF808890);
            }
            if (!on) for (int k = 0; k < 13; k++) RenderUtil.rect(x + 4 + k, y + 4.5f + k, 2, 1, 0xFFFF5555);
            if (over) {
                String t = (music ? "Music " : "Sounds ") + (on ? "on" : "off") + " (" + (music ? "M" : "N") + ")";
                Text.draw(t, s.width - 10 - Text.width(t, 8, Text.SEMIBOLD), y - 14, 8, Text.SEMIBOLD, 0xFFFFFFFF);
            }
        }
    }
}
