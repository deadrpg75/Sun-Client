package com.vortexclient.util;

import com.vortexclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.util.ResourceLocation;

/** Menu click sound picked in Vortex Settings (used by Vortex screens and every vanilla button). */
public final class UiSound {
    private UiSound() {}

    public static void click() { play(ClientSettings.get().clickSound); }

    /** Plays the sound for {@code style}, e.g. as a preview in settings. */
    public static void play(String style) {
        float vol = ClientSettings.get().uiVolume / 100f;
        if (vol <= 0) return;
        String id; float pitch, volume;
        if ("Soft".equals(style)) { id = "random.click"; pitch = 1.6f; volume = 0.35f; }
        else if ("Pop".equals(style)) { id = "random.pop"; pitch = 1.3f; volume = 0.5f; }
        else if ("Chime".equals(style)) { id = "note.pling"; pitch = 1.6f; volume = 0.4f; }
        else if ("Off".equals(style)) return;
        else { id = "gui.button.press"; pitch = 1f; volume = 0.25f; }
        Minecraft.getMinecraft().getSoundHandler().playSound(new Click(new ResourceLocation(id), volume * vol, pitch));
    }

    private static final class Click extends PositionedSound {
        Click(ResourceLocation sound, float volume, float pitch) {
            super(sound);
            this.volume = volume;
            this.pitch = pitch;
            this.attenuationType = ISound.AttenuationType.NONE;
        }
    }
}
