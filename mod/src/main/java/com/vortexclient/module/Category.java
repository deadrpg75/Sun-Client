package com.vortexclient.module;

public enum Category {
    HUD("HUD"),
    MODS("Mods"),
    PERFORMANCE("Performance");

    public final String label;

    Category(String label) { this.label = label; }
}
