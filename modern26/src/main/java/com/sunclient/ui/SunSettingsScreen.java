package com.sunclient.ui;

import net.minecraft.client.gui.screens.Screen;
import com.sunclient.module.HudModule;
import com.sunclient.module.Module;
import com.sunclient.module.Modules;
import com.sunclient.module.Setting;
import com.sunclient.config.ClientSettings;


import java.io.File;

/** Sun Settings: look, title screen, skin and sounds. Changes apply immediately and save on close. */
public class SunSettingsScreen extends SunScreen {
    private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac");
    private final ClientSettings s = ClientSettings.get();
    private static final boolean STARTED_RETINA = ClientSettings.peekRetina();
    private boolean draggingVolume;
    private float volX, volW;

    private final boolean menu;

    public SunSettingsScreen(Screen parent) { this(parent, false); }

    /** inMenu: the Settings tab of the Right Shift menu (glass panel with the menu's tab bar). */
    public SunSettingsScreen(Screen parent, boolean inMenu) { super(parent); this.menu = inMenu; }

    @Override protected boolean panel() { return menu; }
    @Override protected String menuTab() { return menu ? "Settings" : null; }

    @Override
    protected void render(float pt) {
        float top = menu ? menuBar() : header("Solar Settings", "Saved automatically");
        float pad = pad();
        float colW = Math.min(420, width - pad * 2);
        float x = (width - colW) / 2f;
        top = searchBar(x, top, colW);
        top = categoryBar(x, top, colW);
        float viewTop = top + 4, viewH = height - viewTop - 6;
        contentTop(viewTop);

        if (draggingVolume) {
            if (!mouseDown) draggingVolume = false;
            else {
                s.uiVolume = Math.round(Math.max(0, Math.min(1, (mx - volX) / volW)) * 100);
            }
        }

        clip(0, viewTop, width, viewH);
        float y = viewTop - scroll;

        y = section("Theme", "Sunrise is light and energetic, Sunset calm. Auto follows " + (MAC ? "your Mac's" : "your system's") + " light or dark mode.", x, y);
        y = row(x, y, colW, "Mode", "Which theme is on. Pick a style below for each.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("mode", ClientSettings.THEMES, s.theme, rx, ry, new Pick() {
                public void pick(String v) { s.theme = v; Theme.apply(v); MenuStyle.refresh(); } }); }
            public float width() { return chipsWidth(ClientSettings.THEMES); }
        });
        if (shows("theme style colours sunrise light")) { y = heading(x, y); y = styleGrid("Sunrise", "Light", Theme.SUNRISE_STYLES, x, y, colW) + 8; }
        if (shows("theme style colours sunset dark")) { y = heading(x, y); y = styleGrid("Sunset", "Dark", Theme.SUNSET_STYLES, x, y, colW) + 14; }

        y = section("Title screen", null, x, y);
        y = row(x, y, colW, "Photo", "\"Custom file\" uses title.png in config/sun.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("photo", ClientSettings.PHOTOS, s.titlePhoto, rx, ry, new Pick() {
                public void pick(String v) { s.titlePhoto = v; } }); }
            public float width() { return chipsWidth(ClientSettings.PHOTOS); }
        });
        y = row(x, y, colW, "Show my skin", "Your character standing in the lobby.", toggleControl("showSkin", s.showSkin, new Runnable() {
            public void run() { s.showSkin = !s.showSkin; } }));
        y = row(x, y, colW, "Skin", "Also in the lobby's Solarium tab. Online looks the account up on Mojang; Custom file: skin.png in config/sun.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("skin", ClientSettings.SKIN_SOURCES, s.skinSource, rx, ry, new Pick() {
                public void pick(String v) { s.skinSource = v; com.sunclient.util.Skins.reload(); } }); }
            public float width() { return chipsWidth(ClientSettings.SKIN_SOURCES); }
        });
        if (shows("open sun client folder files config")) {
        y = heading(x, y);
        float bw = Text.width("Open Sun Client folder", 7.5f, Text.SEMIBOLD) + 24;
        button("folder", "Open Sun Client folder", x + colW - bw, y + 2, bw, 16, false, new Runnable() {
            public void run() { open(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().toFile()); } });
        y += 30;
        }

        y = section("Right Shift menu", null, x, y);
        y = row(x, y, colW, "Right Shift opens", "Last page: the page you left, exactly as it was. Logo: always the logo screen first.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("rshift", RIGHT_SHIFT, s.reopenMenu ? RIGHT_SHIFT[0] : RIGHT_SHIFT[1], rx, ry, new Pick() {
                public void pick(String v) { s.reopenMenu = RIGHT_SHIFT[0].equals(v); } }); }
            public float width() { return chipsWidth(RIGHT_SHIFT); }
        });

        y = section("Sound", null, x, y);
        y = row(x, y, colW, "Click sound", "Played by every button. Click one to hear it.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("click", ClientSettings.CLICK_SOUNDS, s.clickSound, rx, ry, new Pick() {
                public void pick(String v) { s.clickSound = v; UiSound.play(v); } }); }
            public float width() { return chipsWidth(ClientSettings.CLICK_SOUNDS); }
        });
        y = row(x, y, colW, "Menu volume", "Loudness of the click sound.", new Control() {
            public void draw(float rx, float ry, float rw) { volume(rx, ry); }
            public float width() { return 130; }
        });
        y = row(x, y, colW, "Title music", "Minecraft's music on the title screen.", toggleControl("music", s.menuMusic, new Runnable() {
            public void run() { s.menuMusic = !s.menuMusic; } }));
        y = row(x, y, colW, "Mute when unfocused", "The game goes quiet while you're in another app, and comes back when you click into it.", toggleControl("mute", s.muteUnfocused, new Runnable() {
            public void run() { s.muteUnfocused = !s.muteUnfocused; } }));

        y = section("Display", null, x, y);
        y = row(x, y, colW, "Esc menu", "Solar: our glass menu. Minecraft: the normal menu with our buttons, or your resource pack's if it has its own.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("escmenu", ESC_MENUS, s.radialPause ? "Solar" : "Minecraft", rx, ry, new Pick() {
                public void pick(String v) { s.radialPause = "Solar".equals(v); } }); }
            public float width() { return chipsWidth(ESC_MENUS); }
        });
        final String[] RETINA = {"Off", "Menus only (Recommended)", "Full"};
        if (MAC) {
        // FPS / quality colour for the current Retina mode (same view as Sun Mods)
        rowLevel = Impact.retina(!s.retina ? "Off" : s.lowResWorld ? "Menus only" : "Full", ModMenuScreen.quality());
        y = row(x, y, colW, "Retina resolution", com.sunclient.hooks.RetinaSwitch.DESCRIPTION, new Control() {
            public void draw(float rx, float ry, float rw) { chips("retina", RETINA, !s.retina ? "Off" : s.lowResWorld ? RETINA[1] : "Full", rx, ry, new Pick() {
                public void pick(String v) { s.retina = !"Off".equals(v); s.lowResWorld = RETINA[1].equals(v); s.syncRetina(); } }); }
            public float width() { return chipsWidth(RETINA); }
        });
        if (!searching() && s.retina != STARTED_RETINA) {
            Text.draw(s.retina ? "Turns on next time you start the game." : "Turns off next time you start the game.",
                    x + 12, y - 4, 7, Text.MEDIUM, Theme.ACCENT);
            y += 10;
        }
        }

        y = row(x, y, colW, "Sun Client video settings", "Video Settings opens Sun Client's tidy page with quality presets. Off: Minecraft's (or Sodium's) page.",
                toggleControl("sunvideo", s.sunVideo, new Runnable() { public void run() { s.sunVideo = !s.sunVideo; } }));
        y = row(x, y, colW, "Video settings", "Quality presets, resolution, render distance and more.", new Control() {
            public void draw(float rx, float ry, float rw) {
                boolean over = hit(rx, ry, rw, 16, new Runnable() { public void run() { mc.gui.setScreen(new VideoScreen(SunSettingsScreen.this, null)); } });
                RenderUtil.roundedRect(rx, ry, rw, 16, 8, RenderUtil.lerpColor(Theme.SURFACE_LO, Theme.SURFACE_HI, fade("openvideo", over)));
                Text.centered("Open", rx + rw / 2f, ry + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.INK);
            }
            public float width() { return 48; }
        });

        y = section("SunNet", null, x, y);
        if (com.sunclient.net.SunNet.SOON) y = row(x, y, colW, "Friends and parties", "Friends, parties and invites arrive in a later update.", soon());
        else y = row(x, y, colW, "Party invites", "Where invites pop up in game. Accept and reject keys are under Keybinds below.", new Control() {
            public void draw(float rx, float ry, float rw) { chips("invite", ClientSettings.CORNERS, s.invitePopup, rx, ry, new Pick() {
                public void pick(String v) { s.invitePopup = v; } }); }
            public float width() { return chipsWidth(ClientSettings.CORNERS); }
        });

        y = section("Keybinds", "Click a key, then press the new one (or hold one and press another). Backspace clears, right click resets.", x, y);
        for (int i = 0; i < KEYS.length - (com.sunclient.net.SunNet.SOON ? 2 : 0); i++) y = row(x, y, colW, KEYS[i].getName(), KEY_DESC[i], keyControl(KEYS[i]));

        y = section("Text", null, x, y);
        y = row(x, y, colW, "Sharp text", "Smooth Inter and Sora in Solar menus. Off uses Minecraft's pixel font.", toggleControl("sharp", s.sharpText, new Runnable() {
            public void run() { s.sharpText = !s.sharpText; } }));

        if (searching() && !hit) Text.centered("No setting matches \"" + query + "\"", x + colW / 2f, y + 24, 8, Text.MEDIUM, Theme.INK_SOFT);
        unclip();
        scrollMax = Math.max(0, (y + scroll) - (viewTop + viewH) + 12);
    }

    // ------------------------------------------------------------------ layout pieces

    private static final String[] RIGHT_SHIFT = {"Last page", "Logo"};

    // search: type anywhere on the page; only this page has it, not the pages that borrow its rows
    private String query = "", group, groupNote;
    private boolean hit;

    private boolean searchable() { return getClass() == SunSettingsScreen.class; }
    protected final boolean searching() { return !query.trim().isEmpty(); }

    private float searchBar(float x, float top, float w) {
        hit = false;
        group = groupNote = null;
        float y = top + 2, h = 18;
        MenuStyle.box(x, y, w, h, 5, menu ? 0x38000000 : Theme.SURFACE_LO, menu ? 0x28FFFFFF : Theme.LINE);
        Icons.search(x + 11, y + h / 2f, Theme.INK_SOFT);
        float ty = y + (h - Text.height(7.5f)) / 2f;
        if (query.isEmpty()) Text.draw("Search settings", x + 22, ty, 7.5f, Text.REGULAR, Theme.INK_FAINT);
        float qw = Text.draw(query, x + 22, ty, 7.5f, Text.MEDIUM, Theme.INK);
        if ((System.currentTimeMillis() / 500) % 2 == 0) RenderUtil.rect(x + 22 + qw, y + 4.5f, 0.7f, 9, Theme.INK_SOFT);
        if (!query.isEmpty()) {
            boolean over = hit(x + w - 18, y + 1, 16, 16, new Runnable() { public void run() { query = ""; scroll = scrollTarget = 0; } });
            Icons.close(x + w - 10, y + h / 2f, over ? Theme.INK_STRONG : Theme.INK_SOFT);
        }
        return y + h + 2;
    }

    /** Whether something with these words is drawn now (always, unless you're searching). */
    private boolean shows(String words) { return !searching() || ModuleSettings.has(group + " " + words, query.toLowerCase()); }

    /** While searching, a group's title is drawn only once something in it matches. */
    private float heading(float x, float y) {
        if (!searching()) return y;
        hit = true;
        if (groupNote == null) return y;
        groupNote = null;
        return title(group, null, x, y);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (searchable()) {
            if (key == Keyboard.KEY_ESCAPE && !query.isEmpty()) { query = ""; scroll = scrollTarget = 0; return; }
            if (key == Keyboard.KEY_BACK) { if (!query.isEmpty()) query = query.substring(0, query.length() - 1); scrollTarget = 0; return; }
            if (c >= 32 && c != 127 && query.length() < 40 && (c != ' ' || !query.isEmpty())) { query += c; scrollTarget = 0; return; }
        }
        super.keyTyped(c, key);
    }

    private static final String[] ESC_MENUS = {"Solar", "Minecraft"};

    /** Keys for Solar features that aren't mods (the mods' own keys are in their options). */
    private static final com.sunclient.module.Setting.Key[] KEYS = {
            new com.sunclient.module.Setting.Key("Open Solar menu", () -> com.sunclient.SunClient.MENU),
            new com.sunclient.module.Setting.Key("HUD editor", () -> com.sunclient.SunClient.HUD_EDITOR),
            new com.sunclient.module.Setting.Key("Minigames", () -> com.sunclient.SunClient.MINIGAMES),
            new com.sunclient.module.Setting.Key("Emote wheel", () -> com.sunclient.SunClient.EMOTES),
            new com.sunclient.module.Setting.Key("Accept party invite", () -> com.sunclient.SunClient.INVITE_ACCEPT),
            new com.sunclient.module.Setting.Key("Reject party invite", () -> com.sunclient.SunClient.INVITE_REJECT),
    };
    private static final String[] KEY_DESC = {
            "Opens this menu (Mods, Settings, Cosmetics, Waypoints).",
            "Goes straight to moving your HUD.",
            "Opens the minigames, in a world or in the lobby.",
            "Hold it in a world, point, let go to play.",
            "Joins the party in the invite popup.",
            "Turns the invite down.",
    };

    protected Control keyControl(final com.sunclient.module.Setting.Key k) {
        return new Control() {
            public void draw(float rx, float ry, float rw) { KeyCapture.draw(SunSettingsScreen.this, k, rx + rw, ry); }
            public float width() { return KeyCapture.width(k); }
        };
    }

    /** "Coming soon" where a control would be. */
    protected Control soon() {
        return new Control() {
            public void draw(float rx, float ry, float rw) { Text.draw("Coming soon", rx, ry + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.ACCENT); }
            public float width() { return Text.width("Coming soon", 7, Text.SEMIBOLD); }
        };
    }

    protected interface Control { void draw(float x, float y, float w); float width(); }
    protected interface Pick { void pick(String value); }

    /** Sections drawn last frame and where they start (content coordinates, without scroll): the category bar. */
    private final java.util.LinkedHashMap<String, Float> sections = new java.util.LinkedHashMap<>(), drawing = new java.util.LinkedHashMap<>();
    private float barContentTop;

    /** The category bar under the header: one chip per section, the one you're reading lit; click jumps there. */
    protected float categoryBar(float x, float top, float w) {
        sections.clear(); sections.putAll(drawing); drawing.clear();
        if (sections.size() < 3) return top;
        float y = top + 2, cx = x;
        String current = null;
        for (java.util.Map.Entry<String, Float> e : sections.entrySet()) if (e.getValue() - scroll <= barContentTop + 24) current = e.getKey();
        if (current == null) current = sections.keySet().iterator().next();
        for (final java.util.Map.Entry<String, Float> e : sections.entrySet()) {
            String n = e.getKey();
            float cw = Text.width(n, 7, Text.SEMIBOLD) + 14;
            if (cx + cw > x + w) break;
            boolean sel = n.equals(current);
            boolean over = hit(cx, y, cw, 16, new Runnable() { public void run() { scrollTarget = Math.max(0, Math.min(scrollMax, e.getValue() - barContentTop - 2)); } });
            float f = fade("cat" + n, over);
            RenderUtil.roundedRect(cx, y, cw, 16, 8, sel ? Theme.ACCENT : RenderUtil.lerpColor(Theme.SURFACE_LO, Theme.SURFACE_HI, f));
            Text.centered(n, cx + cw / 2f, y + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
            cx += cw + 4;
        }
        return y + 20;
    }

    /** Call with the content top after the bar, before drawing sections. */
    protected void contentTop(float y) { barContentTop = y; }

    protected float section(String title, String note, float x, float y) {
        if (searching()) { group = title; groupNote = title; return y; }
        return title(title, note, x, y);
    }

    private float title(String title, String note, float x, float y) {
        if (!searching()) drawing.put(title, y + scroll);
        Text.draw(title.toUpperCase(), x, y, 7, Text.BOLD, Theme.ACCENT);
        y += Text.height(7) + 3;
        if (note != null) {
            Text.draw(note, x, y, 7.5f, Text.REGULAR, Theme.INK_SOFT);
            y += Text.height(7.5f) + 6;
        }
        return y + 2;
    }

    /** Impact colour for the next row (null = none of these settings changes FPS or in-game quality: green). */
    private Impact.Level rowLevel;

    protected float row(float x, float y, float w, String label, String desc, Control c) {
        if (searching()) {
            if (!shows(label + " " + desc)) { rowLevel = null; return y; }
            y = heading(x, y);
        }
        float h = 34;
        Theme.card(x, y, w, h, 7, menu ? Theme.alpha(Theme.SURFACE, Theme.LIGHT ? 0xB0 : 0x90) : Theme.SURFACE);
        float cw = c.width();
        Impact.Level lvl = rowLevel != null ? rowLevel : Impact.Level.GOOD;
        rowLevel = null;
        RenderUtil.circle(x + 12, y + 10.5f, 2.3f, Impact.color(lvl));
        Text.draw(label, x + 19, y + 6, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw(Text.trim(desc, w - cw - 36, 7, Text.REGULAR), x + 12, y + 19, 7, Text.REGULAR, Theme.INK_SOFT);
        c.draw(x + w - 12 - cw, y + (h - 16) / 2f, cw);
        return y + h + 6;
    }

    protected Control toggleControl(final String key, final boolean on, final Runnable flip) {
        return new Control() {
            public void draw(float rx, float ry, float rw) {
                hit(rx - 4, ry - 2, 26, 20, flip);
                Theme.toggle(rx, ry + 3, on, fade("tg" + key, on));
            }
            public float width() { return 18; }
        };
    }

    protected float chipsWidth(String[] options) {
        float w = 0;
        for (String o : options) w += Text.width(o, 7, Text.SEMIBOLD) + 14 + 3;
        return w - 3;
    }

    protected void chips(String key, String[] options, String current, float x, float y, final Pick pick) {
        float cx = x;
        for (final String o : options) {
            float w = Text.width(o, 7, Text.SEMIBOLD) + 14;
            boolean sel = o.equals(current);
            boolean over = hit(cx, y, w, 16, new Runnable() { public void run() { pick.pick(o); } });
            float f = fade(key + o, over);
            int bg = sel ? Theme.ACCENT : RenderUtil.lerpColor(Theme.SURFACE_LO, Theme.SURFACE_HI, f);
            RenderUtil.roundedRect(cx, y, w, 16, 8, bg);
            Text.centered(o, cx + w / 2f, y + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
            cx += w + 3;
        }
    }

    private void volume(float x, float y) {
        float w = 100;
        volX = x;
        volW = w;
        hit(x - 4, y, w + 8, 16, new Runnable() { public void run() { draggingVolume = true; } });
        float f = s.uiVolume / 100f;
        RenderUtil.roundedRect(x, y + 7, w, 2, 1, Theme.LINE);
        RenderUtil.roundedRect(x, y + 7, w * f, 2, 1, Theme.ACCENT);
        RenderUtil.circle(x + w * f, y + 8, 4, Theme.SURFACE_HI);
        RenderUtil.circle(x + w * f, y + 8, 3, Theme.ACCENT);
        Text.right(s.uiVolume + "%", x + w + 30, y + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK);
    }

    /** One theme's styles as preview cards: sky gradient, rising sun, accent; tap to use (switches to that theme). */
    private float styleGrid(final String theme, String kind, String[] styles, float x, float y, float w) {
        boolean active = theme.equals(Theme.name);
        Text.draw(theme, x, y, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        Text.draw(kind + (active ? " · in use now" : ""), x + Text.width(theme, 8.5f, Text.SEMIBOLD) + 6, y + 1.5f, 7, Text.REGULAR, active ? Theme.ACCENT : Theme.INK_SOFT);
        y += Text.height(8.5f) + 5;
        float gap = 6, cw = (w - gap * (styles.length - 1)) / styles.length, ch = 58;
        String cur = "Sunrise".equals(theme) ? s.sunriseStyle : s.sunsetStyle;
        for (int i = 0; i < styles.length; i++) {
            final String st = styles[i];
            float cx = x + i * (cw + gap);
            boolean sel = st.equals(cur);
            boolean over = hit(cx, y, cw, ch, new Runnable() { public void run() {
                if ("Sunrise".equals(theme)) s.sunriseStyle = st; else s.sunsetStyle = st;
                if (!"Auto".equals(s.theme)) s.theme = theme;
                Theme.apply(s.theme); Theme.applySaved(); MenuStyle.refresh(); UiSound.click();
            } });
            float f = fade("st" + theme + st, over);
            int[] p = Theme.preview(theme, st);       // accent, sunA, sunB, bgTop, bgBottom
            float py = y - f;
            Theme.card(cx, py, cw, ch, 8, sel ? p[0] : Theme.SURFACE);
            float ax = cx + 3, ay = py + 3, aw = cw - 6, ah = ch - 20;
            RenderUtil.roundedRect(ax, ay, aw, ah, 6, p[4]);
            RenderUtil.gradient(ax, ay + 4, aw, ah - 8, p[3], p[4]);
            RenderUtil.roundedRect(ax, ay, aw, 6, 6, p[3]);
            RenderUtil.circle(ax + aw / 2f, ay + ah - 6, 9, p[1]);
            RenderUtil.circle(ax + aw / 2f, ay + ah - 6, 6.5f, p[2]);
            RenderUtil.rect(ax, ay + ah - 6, aw, 6, p[4]);
            RenderUtil.roundedRect(ax + 6, ay + 6, aw * 0.35f, 3, 1.5f, p[0]);
            Text.centered(st, cx + cw / 2f, py + ch - 14, 7.5f, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
        }
        return y + ch;
    }

    private float themes(float x, float y, float w) {
        String[] names = ClientSettings.THEMES;
        float gap = 6, tw = (w - gap * (names.length - 1)) / names.length, th = 54;
        String current = ClientSettings.get().theme;
        for (int i = 0; i < names.length; i++) {
            final String n = names[i];
            float tx = x + i * (tw + gap);
            boolean sel = n.equals(current);
            boolean over = hit(tx, y, tw, th, new Runnable() {
                public void run() { s.theme = n; Theme.apply(n); } });
            float f = fade("theme" + n, over);
            Theme.card(tx, y - f, tw, th, 7, sel ? Theme.ACCENT : Theme.SURFACE);
            // preview drawn with that theme's colours
            String keep = Theme.name;
            Theme.apply(n);
            int bgT = Theme.BG_TOP, bgB = Theme.BG_BOTTOM, sur = Theme.SURFACE, ink = Theme.INK, acc = Theme.ACCENT, lo = Theme.SURFACE_LO;
            Theme.apply(keep); MenuStyle.refresh();
            float px = tx + 3, py = y - f + 3, pw = tw - 6, ph = th - 20;
            RenderUtil.roundedRect(px, py, pw, ph, 5, bgB);
            RenderUtil.gradient(px, py + 3, pw, ph - 6, bgT, bgB);
            RenderUtil.roundedRect(px + 6, py + 6, pw * 0.42f, 3, 1.5f, ink);
            RenderUtil.roundedRect(px + 6, py + 13, pw - 12, ph - 26, 3, sur);
            RenderUtil.roundedRect(px + 6, py + ph - 10, (pw - 12) * 0.3f, 4, 2, acc);
            RenderUtil.roundedRect(px + 8 + (pw - 12) * 0.3f, py + ph - 10, (pw - 12) * 0.6f, 4, 2, lo);
            Text.centered(n, tx + tw / 2f, y - f + th - 14, 7.5f, Text.SEMIBOLD, sel ? 0xFFFFFFFF : Theme.INK);
        }
        return y + th;
    }

    static void open(File dir) {
        try {
            dir.mkdirs();
            if (!MAC) throw new IllegalStateException("not macOS");   // Windows / Linux: Minecraft's own opener
            new ProcessBuilder("open", dir.getAbsolutePath()).start();
        } catch (Exception e) {
            com.mojang.blaze3d.Blaze3D.openPath(dir.toPath());
        }
    }

    @Override
    public void removed() { s.persist(); }
}
