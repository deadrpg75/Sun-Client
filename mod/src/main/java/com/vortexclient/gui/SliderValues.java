package com.vortexclient.gui;

import com.vortexclient.mixin.GuiOptionSliderAccessor;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionSlider;

import java.lang.reflect.Field;

/** Reads the 0..1 position of the vanilla sliders so the themed button can draw its own knob. */
public final class SliderValues {
    private static Class<?> soundButton;
    private static Field soundValue;
    static {
        try {
            soundButton = Class.forName("net.minecraft.client.gui.GuiScreenOptionsSounds$Button");
            soundValue = soundButton.getDeclaredField("field_146156_o"); // same name in dev and production
            soundValue.setAccessible(true);
        } catch (Throwable ignored) {
            soundButton = null;
        }
    }

    private SliderValues() {}

    public static boolean isKnown(GuiButton b) {
        return b instanceof GuiOptionSlider || (soundButton != null && soundButton.isInstance(b));
    }

    public static float get(GuiButton b) {
        if (b instanceof GuiOptionSlider) return ((GuiOptionSliderAccessor) b).vortex$getSliderValue();
        try {
            return soundValue.getFloat(b);
        } catch (Throwable e) {
            return 0f;
        }
    }
}
