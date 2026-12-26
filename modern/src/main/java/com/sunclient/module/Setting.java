package com.sunclient.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.function.BooleanSupplier;

/** One option of a module, saved in config/sunclient.json under the module's id by {@link #key}. */
public abstract class Setting<T> {
    public final String key, name;
    public final T def;
    protected T value;
    public String help = "";
    public BooleanSupplier visible = () -> true;
    /** Called after the value changes (from the settings screen or a preset). */
    public Runnable onChange;

    protected Setting(String name, T def) {
        this.name = name;
        this.key = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        this.def = def;
        this.value = def;
    }

    public T get() { return value; }
    public String getName() { return name; }
    public String getId() { return key; }

    public void set(T v) {
        if (v == null || v.equals(value)) return;
        value = v;
        if (onChange != null) onChange.run();
        com.sunclient.config.Config.dirty();
        ProfileTracker.changed();
    }

    public void reset() { set(def); }
    public boolean isDefault() {
        if (def instanceof Number && get() instanceof Number) return Math.abs(((Number) (Object) def).doubleValue() - ((Number) (Object) get()).doubleValue()) < 1e-6;
        return def.equals(get());
    }

    public abstract JsonElement save();
    public abstract void load(JsonElement e);

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S help(String h) { help = h; return (S) this; }
    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S when(BooleanSupplier b) { visible = b; return (S) this; }

    // ------------------------------------------------------------------ kinds

    public static final class Bool extends Setting<Boolean> {
        public Bool(String name, boolean def) { super(name, def); }
        public boolean on() { return value; }
        public void toggle() { set(!value); }
        @Override public JsonElement save() { return new JsonPrimitive(value); }
        @Override public void load(JsonElement e) { if (e != null && e.isJsonPrimitive()) value = e.getAsBoolean(); }
    }

    public static class Num extends Setting<Double> {
        public final double min, max, step;
        public String suffix = "";
        public Num(String name, double def, double min, double max, double step) {
            super(name, def);
            this.min = min; this.max = max; this.step = step;
        }
        public Num suffix(String s) { suffix = s; return this; }
        public float getFloat() { return value.floatValue(); }
        public float f() { return value.floatValue(); }
        public double fraction() { return max == min ? 0 : (value - min) / (max - min); }
        public void setFraction(double f) { set(min + Math.max(0, Math.min(1, f)) * (max - min)); }
        public int i() { return (int) Math.round(value); }
        @Override public void set(Double v) {
            double c = Math.max(min, Math.min(max, v));
            if (step > 0) c = Math.round(c / step) * step;
            super.set(Math.round(c * 10000d) / 10000d);
        }
        public String display() {
            double v = value;
            String s = step >= 1 ? String.valueOf((long) Math.round(v)) : step >= 0.1 ? String.format(java.util.Locale.ROOT, "%.1f", v)
                    : String.format(java.util.Locale.ROOT, "%.2f", v);
            return s + suffix;
        }
        @Override public JsonElement save() { return new JsonPrimitive(value); }
        @Override public void load(JsonElement e) {
            if (e != null && e.isJsonPrimitive()) value = Math.max(min, Math.min(max, e.getAsDouble()));
        }
    }

    public static final class Choice extends Setting<String> {
        public final String[] options;
        public Choice(String name, String def, String... options) { super(name, def); this.options = options; }
        public int index() { for (int i = 0; i < options.length; i++) if (options[i].equals(value)) return i; return 0; }
        public void cycle(int dir) { set(options[(index() + dir + options.length) % options.length]); }
        public boolean is(String s) { return s.equals(value); }
        @Override public JsonElement save() { return new JsonPrimitive(value); }
        @Override public void load(JsonElement e) {
            if (e == null || !e.isJsonPrimitive()) return;
            String s = e.getAsString();
            for (String o : options) if (o.equalsIgnoreCase(s)) { value = o; return; }
        }
    }

    /** ARGB colour; "chroma" makes it cycle through the rainbow. */
    public static final class Color extends Setting<Integer> {
        public boolean chroma;
        public Color(String name, int argb) { super(name, argb); }
        public int argb() { return chroma ? com.sunclient.gui.Draw.chroma(0, value >>> 24) : value; }
        public int argb(long offset) { return chroma ? com.sunclient.gui.Draw.chroma(offset, value >>> 24) : value; }
        @Override public JsonElement save() {
            return new JsonPrimitive(String.format("#%08X", value) + (chroma ? " chroma" : ""));
        }
        @Override public void load(JsonElement e) {
            if (e == null || !e.isJsonPrimitive()) return;
            try {
                String s = e.getAsString().trim();
                chroma = s.endsWith("chroma");
                s = s.replace("chroma", "").trim().replace("#", "");
                long v = Long.parseLong(s, 16);
                value = (int) (s.length() <= 6 ? (0xFF000000L | v) : v);
            } catch (Exception ignored) {}
        }
    }

    public static final class Text extends Setting<String> {
        public Text(String name, String def) { super(name, def); }
        @Override public JsonElement save() { return new JsonPrimitive(value); }
        @Override public void load(JsonElement e) { if (e != null && e.isJsonPrimitive()) value = e.getAsString(); }
    }

    /**
     * A key binding shown in a mod's options. The key itself lives in Minecraft's Controls (options.txt), so it is the
     * same binding there and here and nothing is saved in config/sunclient.json.
     */
    public static final class Key extends Setting<String> {
        private final java.util.function.Supplier<net.minecraft.client.KeyMapping> mapping;
        public Key(String name, java.util.function.Supplier<net.minecraft.client.KeyMapping> mapping) { super(name, ""); this.mapping = mapping; }
        public net.minecraft.client.KeyMapping mapping() { return mapping.get(); }
        @Override public String get() { net.minecraft.client.KeyMapping k = mapping.get(); return k == null ? "" : k.saveString(); }
        @Override public void set(String v) { if (v != null) bind(com.mojang.blaze3d.platform.InputConstants.getKey(v)); }
        public void bind(com.mojang.blaze3d.platform.InputConstants.Key key) {
            net.minecraft.client.KeyMapping k = mapping.get();
            if (k == null) return;
            k.setKey(key);
            net.minecraft.client.KeyMapping.resetMapping();
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.options != null) mc.options.save();
        }
        public void unbind() { bind(com.mojang.blaze3d.platform.InputConstants.UNKNOWN); }
        @Override public boolean isDefault() { net.minecraft.client.KeyMapping k = mapping.get(); return k == null || k.isDefault(); }
        @Override public void reset() { net.minecraft.client.KeyMapping k = mapping.get(); if (k != null) bind(k.getDefaultKey()); }
        public boolean unbound() { net.minecraft.client.KeyMapping k = mapping.get(); return k == null || k.isUnbound(); }
        /** "C", "Right Shift", "Mouse 4", or "None". */
        public String display() {
            net.minecraft.client.KeyMapping k = mapping.get();
            return k == null || k.isUnbound() ? "None" : k.getTranslatedKeyMessage().getString();
        }
        @Override public JsonElement save() { return null; }
        @Override public void load(JsonElement e) {}
    }
}
