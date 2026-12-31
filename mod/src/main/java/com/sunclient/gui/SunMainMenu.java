package com.sunclient.gui;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import com.sunclient.config.ClientSettings.Member;
import com.sunclient.emote.Emote;
import com.sunclient.gui.font.TTF;
import com.sunclient.gui.lobby.Looks;
import com.sunclient.gui.lobby.Petals;
import com.sunclient.gui.lobby.Stage;
import com.sunclient.gui.lobby.Store;
import com.sunclient.util.SkinManager;
import com.sunclient.util.Skins;
import com.sunclient.util.UiSound;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The Sun Client lobby (title screen). A real little world: the Cherry Grove scene of your theme behind a 3D stage
 * of grass blocks where you stand (with your pose, cape and spawn-in), your party next to you, blossoms falling
 * over it all. Tabs along the top: Horizon (play), Solarium (locker), Solstice Pass, Sunmarket (shop),
 * Constellations (friends) and Solar Settings. Party, friends, pass and shop are prototypes for now: no server yet,
 * so people find each other with Sun codes.
 */
public class SunMainMenu extends GuiScreen {
    private static final ResourceLocation LAKESIDE = new ResourceLocation("sun", "textures/gui/menu_hero.png");
    private long idCopiedUntil;
    private static final ResourceLocation PANORAMA = new ResourceLocation("textures/gui/title/background/panorama_0.png");
    private static ResourceLocation customPhoto;
    private static float customW, customH;
    private static boolean photoChecked;

    private static final String[] TABS = {"HORIZON", "SOLARIUM", "SOLSTICE PASS", "SUNMARKET", "FRIENDS", "SOLAR SETTINGS"};
    private static final int HOME = 0, LOCKER = 1, PASS = 2, MARKET = 3, FRIENDS = 4;
    private static final float[][] SLOTS = {{-1.8f, -0.85f, 16}, {1.8f, -0.85f, -16}, {3.45f, -1.9f, -24}};

    private final List<Object[]> hits = new ArrayList<Object[]>();
    private final java.util.Map<String, Float> fades = new java.util.HashMap<String, Float>();
    private final Stage stage = new Stage();
    private final Petals petals = new Petals();
    private final long opened = System.currentTimeMillis();
    private long spawnAt = opened + 350, lastFrame = opened, emoteAt, toastAt;
    private Emote preview;
    private int tab = HOME, lockerCat, mode = 1;

    private Looks.Spawn shownSpawn() { return Looks.spawn(); }
    private float camX, passScroll, knob = -1;
    private boolean partyOpen;
    private String toast = "";
    private final Field partyField = new Field("Minecraft name, username or Sun ID"), friendField = new Field("Minecraft name, username or Sun ID"),
            skinField = new Field("Minecraft account");
    private float zoom = 1f;
    private int mx, my;

    /** Design checks (AutoShot): freeze the spawn-in at this time (seconds), or -1. */
    public static float testSpawnT = -1;

    /** Design checks: open on a tab / locker category / the party panel. */
    public SunMainMenu scrollPass(float px) { passScroll = px; return this; }

    public SunMainMenu show(int tab, int cat, boolean party) {
        this.tab = tab; this.partyOpen = party; camX = 0;
        if (tab == MARKET) marketCat = cat; else lockerCat = Math.min(cat, LOCKER_CATS.length - 1);
        return this;
    }

    /** Your lobby character plays an emote once (from the wheel or the Emote button). */
    public void playEmote(Emote e) { preview = e; emoteAt = System.currentTimeMillis(); previewOnce = true; }

    private int petEmote = -1;
    private long petEmoteAt;

    /** The pet emote bar (B) in the lobby: your pet plays it next to you. */
    public void playPetEmote(int style) { petEmote = style; petEmoteAt = System.currentTimeMillis(); }

    private boolean previewOnce;

    /** Called when the photo setting changes. */
    public static void reloadPhoto() {
        photoChecked = false;
        customPhoto = null;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        Theme.applySaved();
        // Minigames moved from G to M: once, and only where it was still on the old key
        ClientSettings cs = ClientSettings.get();
        if (!cs.minigamesOnM) {
            cs.minigamesOnM = true;
            cs.save();
            if (SunClient.MINIGAMES.getKeyCode() == Keyboard.KEY_G) com.sunclient.util.Chords.single(SunClient.MINIGAMES, Keyboard.KEY_M);
        }
        Keyboard.enableRepeatEvents(true);
        skinField.text = ClientSettings.get().skinName;
    }

    @Override
    public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    // ------------------------------------------------------------------ input

    private boolean hit(float x, float y, float w, float h, Runnable action) {
        hits.add(new Object[]{new float[]{x, y, w, h}, action});
        return RenderUtil.inside(mx, my, x, y, w, h);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;
        int x = (int) (mouseX / zoom), y = (int) (mouseY / zoom);
        for (Field f : fields()) f.focused = f.visible && f.contains(x, y);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] h = hits.get(i);
            float[] r = (float[]) h[0];
            if (RenderUtil.inside(x, y, r[0], r[1], r[2], r[3])) {
                UiSound.click();
                ((Runnable) h[1]).run();
                return;
            }
        }
        // drag the preview to turn yourself around
        float[] p = previewRect;
        if ((tab == LOCKER || tab == MARKET && !com.sunclient.cosmetic.Catalog.SOON) && p != null && RenderUtil.inside(x, y, p[0], p[1], p[2], p[3])) { dragging = true; dragX = x; }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long held) {
        if (!dragging) return;
        int x = (int) (mouseX / zoom);
        viewYaw += (x - dragX) * 1.6f;
        shownYaw += (x - dragX) * 1.6f;
        dragX = x;
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        dragging = false;
    }

    /** Design checks: the middle of every button that another button covers, or that lies outside the window. */
    public String unreachable() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < hits.size(); i++) {
            float[] r = (float[]) hits.get(i)[0];
            float x = r[0] + r[2] / 2f, y = r[1] + r[3] / 2f;
            boolean bad = x < 0 || y < 0 || x * zoom > width || y * zoom > height;
            for (int k = i + 1; k < hits.size() && !bad; k++) {
                float[] o = (float[]) hits.get(k)[0];
                bad = RenderUtil.inside((int) x, (int) y, o[0], o[1], o[2], o[3]);
            }
            if (bad) out.append(' ').append(i).append('@').append((int) x).append(',').append((int) y);
        }
        return hits.size() + " buttons, zoom " + zoom + ", unreachable:" + (out.length() == 0 ? " none" : out);
    }

    private Field[] fields() { return new Field[]{partyField, friendField, skinField, searchField}; }

    @Override
    public void handleMouseInput() {
        try { super.handleMouseInput(); } catch (Exception e) { throw com.sunclient.util.Sneaky.rethrow(e); }
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && tab == PASS) passScroll = Math.max(0, passScroll - Math.signum(wheel) * 60);
        if (wheel != 0 && (tab == LOCKER || tab == MARKET && !com.sunclient.cosmetic.Catalog.SOON)) gridScroll = Math.max(0, Math.min(gridMax, gridScroll - Math.signum(wheel) * 48));
    }

    @Override
    protected void keyTyped(char c, int key) {
        for (Field f : fields()) {
            if (f.focused && f.visible) {
                if (key == Keyboard.KEY_ESCAPE) { f.focused = false; return; }
                if (f == searchField) { f.type(c, key); gridScroll = 0; return; }
                if (key == Keyboard.KEY_RETURN) {
                    if (f == partyField) addToParty(f.text);
                    else if (f == friendField) addFriend(f.text);
                    else wearAccount(f.text);
                    return;
                }
                f.type(c, key);
                return;
            }
        }
        if (key == com.sunclient.util.Chords.now(SunClient.EMOTES) && key != Keyboard.KEY_NONE && !partyOpen) {
            mc.displayGuiScreen(new EmoteWheel(this, true));
            return;
        }
        if (key == com.sunclient.util.Chords.now(SunClient.MINIGAMES) && !partyOpen) {
            mc.displayGuiScreen(new com.sunclient.minigame.MinigamesScreen(this));
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            if (partyOpen) { partyOpen = false; return; }
            if (tab != HOME) { setTab(HOME); return; }
        }
        // the lobby ignores Esc otherwise (it is the title screen)
    }

    private void setTab(int t) {
        if (t == 5) { mc.displayGuiScreen(HubScreen.settings(this)); return; }
        if (t != tab) switched();
        tab = t;
        partyOpen = false;
    }

    private void say(String s) { toast = s; toastAt = System.currentTimeMillis(); }

    // ------------------------------------------------------------------ party & friends

    private void addToParty(String text) {
        if (!online()) { say(signInHint()); return; }
        final String n = text.trim();
        if (n.isEmpty()) return;
        partyField.text = "";
        act("Inviting " + n + "…", new NetAction() { public String run() throws Exception { return "Invited " + net().inviteByName(n); } });
    }

    private void addFriend(String text) {
        if (!online()) { say(signInHint()); return; }
        final String n = text.trim();
        if (n.isEmpty()) return;
        friendField.text = "";
        act("Sending…", new NetAction() { public String run() throws Exception { return net().addFriend(n); } });
    }

    /** Parties and friends need a Sun Client account (Microsoft sign-in in the launcher). */
    private static String signInHint() {
        if (com.sunclient.net.SunNet.SOON) return "Friends and parties are coming soon";
        com.sunclient.net.SunNet n = net();
        if (n == null || !n.configured() || !n.signedIn()) return "Sign in with Microsoft in the launcher (Friends) to party up";
        if (!n.live()) return "Connecting to SunNet…";
        return "Pick your Sun Client username in the launcher (Friends) first";
    }

    private void wearAccount(String name) {
        ClientSettings s = ClientSettings.get();
        String n = name.trim();
        if (!n.isEmpty() && !n.matches("[A-Za-z0-9_]{3,16}")) { say("Minecraft names are 3-16 letters, numbers or _"); return; }
        s.skinSource = "Online";
        s.skinName = n;
        s.save();
        SkinManager.reload();
        say(n.isEmpty() ? "Wearing your own account's skin" : "Wearing " + n + "'s skin");
    }

    private void chooseSkinFile() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String path;
                    if (com.sunclient.util.OS.isWindows()) {
                        File f = com.sunclient.util.OS.pickPngWindows("Choose a Minecraft skin (64 x 64 PNG)");
                        path = f == null ? null : f.getAbsolutePath();
                    } else {
                        Process p = new ProcessBuilder("/usr/bin/osascript", "-e",
                                "POSIX path of (choose file of type {\"public.png\"} with prompt \"Choose a Minecraft skin (64 x 64 PNG)\")").start();
                        java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
                        path = r.readLine();
                        p.waitFor();
                    }
                    if (path == null || path.trim().isEmpty()) return;
                    BufferedImage img = ImageIO.read(new File(path.trim()));
                    if (img == null || img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32)) { say("That PNG isn't a 64 x 64 skin"); return; }
                    ImageIO.write(img, "png", new File(ClientSettings.dir(), "skin.png"));
                    new File(ClientSettings.dir(), "skin-slim.png").delete();
                    ClientSettings.get().skinSource = "Custom file";
                    ClientSettings.get().save();
                    SkinManager.reload();
                    say("Wearing your custom skin");
                } catch (Exception e) {
                    say("Couldn't open that file");
                }
            }
        }, "Sun skin picker").start();
    }

    // ------------------------------------------------------------------ frame

    private static float fitZoom(int w, int h) {
        // small windows: the whole lobby gets smaller, so the tabs and buttons never cover each other
        float small = Math.min(w / 640f, h / 360f);
        if (small < 1f) return Math.max(0.5f, small);
        float k = Math.min(w / 760f, h / 430f);
        return k <= 1f ? 1f : Math.round(k * 4f) / 4f;
    }

    private float fade(String key, boolean on) {
        Float f = fades.get(key);
        float v = f == null ? 0 : f;
        v += ((on ? 1f : 0f) - v) * 0.3f;
        fades.put(key, v);
        return v;
    }

    @Override
    public void updateScreen() {
        for (Field f : fields()) f.blink++;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.color(1f, 1f, 1f, 1f);
        int realW = width, realH = height;
        frameDt = dt;
        boolean wardrobe = tab == LOCKER || tab == MARKET && !com.sunclient.cosmetic.Catalog.SOON;

        // ---- the world: photo, 3D stage, light. Other tabs: Daybreak paper over the photo.
        boolean day = tab != HOME;
        drawScene(width, height);
        if (day) {
            Theme.daybreak();
            RenderUtil.hGradient(0, 0, width * 0.55f, height, 0xF5FFF7EE, 0xE6FFF7EE);
            RenderUtil.hGradient(width * 0.55f, 0, width * 0.45f + 1, height, 0xE6FFF7EE, 0x59FFF7EE);
        }
        float camTarget = tab == HOME || wardrobe ? 0 : -0.2f;
        camX += (camTarget - camX) * Math.min(1, dt * 7);
        stage.setCameraX(camX);
        // in the Solarium and the Sunmarket you stand in the preview on the left instead
        List<Stage.Actor> actors = day ? new ArrayList<Stage.Actor>() : actors(mouseX, mouseY);
        float spawnT = testSpawnT >= 0 ? testSpawnT : (now - spawnAt) / 1000f;
        if (!day) {
            stage.render(actors, shownSpawn(), Math.max(0, spawnT), dt);
            grade(width, height);
        }

        zoom = fitZoom(width, height);
        pxPerUnit = mc.displayWidth / (float) Math.max(1, realW) * zoom;
        GlStateManager.pushMatrix();
        GlStateManager.scale(zoom, zoom, 1f);
        TTF.screenZoom = zoom;
        width = (int) (realW / zoom);
        height = (int) (realH / zoom);
        mx = (int) (mouseX / zoom);
        my = (int) (mouseY / zoom);
        hits.clear();
        try {
            if (!day) petals.drawCanopy(width, height);
            if (tab == HOME) tags(actors, realW, realH);
            if (!day) petals.drawFalling(width, height);
            topBar();
            for (Field f : fields()) f.visible = false;
            switch (tab) {
                case HOME: home(); break;
                case LOCKER: wardrobe(false); break;
                case PASS: pass(); break;
                case MARKET:
                    if (com.sunclient.cosmetic.Catalog.SOON) soonPage("SUNMARKET", "Sunmarket", "Capes, wings, pets and more arrive in a later update. What you already picked stays saved.");
                    else wardrobe(true);
                    break;
                case FRIENDS: friends(); break;
                default: break;
            }
            if (partyOpen) partyPanel();
            if (!toast.isEmpty() && now - toastAt < 2600) {
                float a = Math.min(1, (2600 - (now - toastAt)) / 300f);
                float tw = Text.width(toast, 8, Text.SEMIBOLD) + 24;
                RenderUtil.roundedRect(width / 2f - tw / 2, height - 46, tw, 18, 9, Theme.alpha(0x14100C, (int) (0xE0 * a)));
                Text.centered(toast, width / 2f, height - 46 + (18 - Text.height(8)) / 2f, 8, Text.SEMIBOLD, Theme.alpha(0xFFFFFF, (int) (0xFF * a)));
            }
        } finally {
            Theme.endDaybreak();
            width = realW;
            height = realH;
            TTF.screenZoom = 1f;
            GlStateManager.popMatrix();
        }
    }

    /** The lobby without its buttons and without you, for the emote wheel (you stand in the wheel's middle). */
    void drawBehind(int w, int h) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        width = w;
        height = h;
        GlStateManager.color(1f, 1f, 1f, 1f);
        drawScene(w, h);
        stage.setCameraX(0);
        List<Stage.Actor> others = actors(w / 2, h / 2);
        others.remove(0);
        stage.render(others, Looks.Spawn.NONE, 0, dt);
        petals.drawCanopy(w, h);
        petals.drawFalling(w, h);
    }

    /** The people on the stage: you in the middle, your party beside you. */
    private List<Stage.Actor> actors(int mouseX, int mouseY) {
        ClientSettings s = ClientSettings.get();
        List<Stage.Actor> list = new ArrayList<Stage.Actor>();
        Stage.Actor me = new Stage.Actor();
        Looks.Spawn spawn = shownSpawn();
        float spawnT = testSpawnT >= 0 ? testSpawnT : (System.currentTimeMillis() - spawnAt) / 1000f;
        Looks.Pose pose = Looks.pose();
        me.pose = spawn != Looks.Spawn.NONE && spawnT < spawn.length ? Looks.Pose.STAND : pose;
        if (spawn.block && me.pose.block) me.pose = Looks.Pose.STAND;
        me.cape = com.sunclient.cosmetic.Catalog.cape();
        me.fit = com.sunclient.cosmetic.Catalog.mine();
        me.pet = me.pose == Looks.Pose.BED ? null : me.fit.get(com.sunclient.cosmetic.Slot.PET);
        if (petEmote >= 0) {
            float pt = (System.currentTimeMillis() - petEmoteAt) / 1000f;
            if (pt < com.sunclient.cosmetic.PetModel.emoteLength(petEmote)) { me.petEmote = petEmote; me.petEmoteT = pt; } else petEmote = -1;
        }
        float[] head = stage.project(0, 1.6f, 0, width, height);
        if (head != null && me.pose != Looks.Pose.BED) {
            me.headYaw = Math.max(-45, Math.min(45, (mouseX - head[0]) / (width * 0.011f)));
            me.headPitch = Math.max(-30, Math.min(30, (mouseY - head[1]) / (height * 0.02f)));
        }
        if (preview != null) {
            float t = (System.currentTimeMillis() - emoteAt) / 1000f;
            if (t < preview.length * (previewOnce ? 1 : 2)) { me.emote = preview; me.emoteT = t; } else { preview = null; previewOnce = false; }
        }
        list.add(me);
        List<Member> party = party();
        for (int i = 0; i < party.size() && i < SLOTS.length; i++) {
            Member m = party.get(i);
            Stage.Actor a = new Stage.Actor();
            a.skin = m.skin.isEmpty() ? m.name : m.skin;
            a.x = SLOTS[i][0]; a.z = SLOTS[i][1]; a.yaw = SLOTS[i][2];
            a.pose = Looks.Pose.of(m.pose);
            a.cape = m.cape;
            list.add(a);
        }
        return list;
    }

    private void drawScene(int w, int h) {
        String photo = ClientSettings.get().titlePhoto;
        // sharp: a slightly negative LOD bias so the downscaled photo keeps its detail
        GL11.glTexEnvf(GL14.GL_TEXTURE_FILTER_CONTROL, GL14.GL_TEXTURE_LOD_BIAS, -0.35f);
        try {
            if ("Custom file".equals(photo)) {
                loadCustomPhoto();
                if (customPhoto != null) { Scenery.draw(customPhoto, customW, customH, 0, 0, w, h, 0.45f); return; }
            } else if ("Lakeside".equals(photo)) { Scenery.draw(LAKESIDE, 778, 464, 0, 0, w, h, 0.45f); return; }
            else if ("Game panorama".equals(photo)) { Scenery.draw(PANORAMA, 256, 256, 0, 0, w, h, 0.45f); return; }
            Scenery.draw(0, 0, w, h, 0.42f);
        } finally {
            GL11.glTexEnvf(GL14.GL_TEXTURE_FILTER_CONTROL, GL14.GL_TEXTURE_LOD_BIAS, 0f);
        }
    }

    /** Light over the whole frame so photo and stage share one colour grade; darker top and bottom for the UI. */
    private void grade(int w, int h) {
        // only a little shade behind the tabs and the bottom buttons; no haze over the world
        RenderUtil.gradient(0, 0, w, h * 0.14f, 0x66000000, 0x00000000);
        RenderUtil.gradient(0, h * 0.82f, w, h * 0.18f, 0x00000000, 0x60000000);
    }

    private static void loadCustomPhoto() {
        if (photoChecked) return;
        photoChecked = true;
        File f = new File(ClientSettings.dir(), "title.png");
        if (!f.isFile()) f = new File(ClientSettings.dir(), "title.jpg");
        if (!f.isFile()) return;
        try {
            BufferedImage img = ImageIO.read(f);
            if (img == null) return;
            customW = img.getWidth();
            customH = img.getHeight();
            customPhoto = net.minecraft.client.Minecraft.getMinecraft().getTextureManager()
                    .getDynamicTextureLocation("sun_title", new DynamicTexture(img));
        } catch (Exception e) {
            SunClient.LOG.warn("Could not read {}", f, e);
        }
    }

    // ------------------------------------------------------------------ top bar

    private void topBar() {
        float m = 16, y = 12, h = 20;
        drawMark(m, y - 1, 18);
        float x = m + 24;
        // tabs shrink to fit between the mark and the switches
        float room = width - x - m - 108 - 32, size = 7.5f, pad = 18;
        for (int k = 0; k < 8; k++) {
            float total = 0;
            for (String t : TABS) total += trackedWidth(t, size) + pad + 4;
            if (total <= room) break;
            size -= 0.4f; pad -= 1.5f;
        }
        if (true) { dayTabs(x + 6, y, h); }
        else for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            float tw = trackedWidth(TABS[i], size) + pad;
            boolean over = hit(x, y, tw, h, new Runnable() { public void run() { setTab(idx); } });
            float f = fade("tab" + i, over);
            boolean on = i == tab;
            if (on) RenderUtil.roundedRect(x, y, tw, h, h / 2f, 0xF2FFFFFF);
            else if (f > 0.01f) RenderUtil.roundedRect(x, y, tw, h, h / 2f, Theme.alpha(0xFFFFFF, (int) (0x38 * f)));
            drawTracked(TABS[i], x + pad / 2f, y + (h - Text.height(size)) / 2f, size, on ? 0xFF1A140E : 0xF2FFFFFF);
            x += tw + 4;
        }
        // right: scene and Sunrise | Sunset
        float sw = 108, sx = width - m - sw;
        themeSwitch(sx, y, sw, h);
        if ("Cherry Grove".equals(ClientSettings.get().titlePhoto)) sceneButton(sx - 6 - h, y, h);
    }

    private static final String[] DAY_TABS = {"Play", "Solarium", "Solstice Pass", "Sunmarket", "Friends", "Settings"};

    /** Daybreak tabs: plain words, the current one in ink with an underline. */
    private void dayTabs(float x, float y, float h) {
        float size = 7.5f, gap = 15;
        if (!Theme.isDaybreak()) backdropTabs(x, y, h, size, gap);
        for (int i = 0; i < DAY_TABS.length; i++) {
            final int idx = i;
            boolean on = i == tab;
            String face = on ? Text.SEMIBOLD : Text.MEDIUM;
            float tw = Text.width(DAY_TABS[i], size, face);
            boolean over = hit(x - 3, y, tw + 6, h, new Runnable() { public void run() { setTab(idx); } });
            float f = fade("tab" + i, over || on);
            float ty = y + (h - Text.height(size)) / 2f;
            boolean paper = Theme.isDaybreak();
            int ink = 0xFF24170F;
            Text.draw(DAY_TABS[i], x, ty, size, face, RenderUtil.lerpColor(0xFF8A7262, ink, f));
            if (on) { lineTo = x; lineW = tw; lineY = ty + Text.height(size) + 3; }
            x += tw + gap;
        }
        // the underline slides to the tab you picked
        long now = System.nanoTime();
        float dt = lineAt == 0 ? 1 : Math.min(0.1f, (now - lineAt) / 1e9f);
        lineAt = now;
        if (lineX < 0) { lineX = lineTo; lineWNow = lineW; }
        float k = Math.min(1, dt * 14);
        lineX += (lineTo - lineX) * k;
        lineWNow += (lineW - lineWNow) * k;
        RenderUtil.roundedRect(lineX, lineY, lineWNow, 1.2f, 0.6f, 0xFF24170F);
    }

    private float lineX = -1, lineTo, lineW, lineWNow, lineY;
    private long lineAt;

    /** Over the scene: an off-white pill behind the tab words so they stay readable on any photo. */
    private void backdropTabs(float x, float y, float h, float size, float gap) {
        float w = -gap;
        for (String t : DAY_TABS) w += Text.width(t, size, Text.SEMIBOLD) + gap;
        RenderUtil.roundedRect(x - 12, y + 1.5f, w + 24, h, h / 2f, 0x30000000);
        RenderUtil.roundedRect(x - 12, y, w + 24, h, h / 2f, 0xF2FFF7EE);
    }

    private void themeSwitch(float x, float y, float w, float h) {
        final ClientSettings s = ClientSettings.get();
        float target = Theme.LIGHT ? 0 : 1;
        if (knob < 0) knob = target;
        knob += (target - knob) * 0.25f;
        boolean day = Theme.isDaybreak();
        RenderUtil.roundedRect(x, y + 1.5f, w, h, h / 2f, 0x1E783C14);
        RenderUtil.roundedRect(x, y, w, h, h / 2f, 0xFFFFFFFF);
        float pad = 2, kw = w / 2f - pad;
        RenderUtil.roundedRect(x + pad + knob * (w / 2f - pad), y + pad, kw, h - pad * 2, (h - pad * 2) / 2f, 0xFF24170F);
        String[] names = {"Sunrise", "Sunset"};
        for (int i = 0; i < 2; i++) {
            final String n = names[i];
            float hx = x + i * w / 2f;
            boolean over = hit(hx, y, w / 2f, h, new Runnable() { public void run() { s.theme = n; s.save(); Theme.apply(n); } });
            boolean on = Math.round(knob) == i;
            int ink = on ? 0xFFFFF7EE : over ? 0xFF24170F : 0xFF8A7262;
            Text.centered(n, hx + w / 4f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD, ink);
        }
    }

    private void sceneButton(float x, float y, float s) {
        boolean over = hit(x, y, s, s, new Runnable() { public void run() { Scenery.next(); } });
        float f = fade("scene", over);
        RenderUtil.circle(x + s / 2f, y + s / 2f + 1.2f, s / 2f, 0x1E783C14);
        RenderUtil.circle(x + s / 2f, y + s / 2f, s / 2f, RenderUtil.lerpColor(0xFFFFFFFF, 0xFF24170F, f));
        int ic = RenderUtil.lerpColor(0xFF24170F, 0xFFFFF7EE, f);
        RenderUtil.arc(x + s / 2f, y + s / 2f, 4.2f, 1.2f, 40, 280, ic);
        Icons.chevronRight(x + s / 2f + 3.4f, y + s / 2f - 3.2f, ic);
        if (over) tooltip(Scenery.name(Scenery.index()) + "  ·  next: " + Scenery.name(Scenery.index() + 1), x + s, y + s + 5, true);
    }

    private void tooltip(String text, float x, float y, boolean right) {
        float lw = Text.width(text, 6.5f, Text.MEDIUM) + 12;
        float lx = right ? x - lw : x;
        RenderUtil.roundedRect(lx, y, lw, 11, 5.5f, 0xE81E2230);
        Text.draw(text, lx + 6, y + (11 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------------ name tags, party slots

    private void tags(List<Stage.Actor> actors, int realW, int realH) {
        ClientSettings s = ClientSettings.get();
        float spawnT = testSpawnT >= 0 ? testSpawnT : (System.currentTimeMillis() - spawnAt) / 1000f;
        boolean spawning = shownSpawn() != Looks.Spawn.NONE && spawnT < shownSpawn().length;
        for (int i = 0; i < actors.size(); i++) {
            Stage.Actor a = actors.get(i);
            if (i == 0 && spawning) continue;
            float[] p = stage.project(a.x, Stage.headTop(a) + 0.28f, a.z, width, height);
            if (p == null) continue;
            List<Member> party = party();
            if (i - 1 >= party.size()) continue;
            String name = i == 0 ? (online() ? net().sunName() : mc.getSession().getUsername()) : party.get(i - 1).name;
            boolean leader = i == 0 ? youLead() : party.get(i - 1).leader;
            float tw = Text.width(name, 7, Text.SEMIBOLD) + 14 + (leader ? 10 : 0);
            RenderUtil.roundedRect(p[0] - tw / 2, p[1] - 12, tw, 12, 6, 0x9A000000);
            float tx = p[0] - tw / 2 + 7;
            if (leader) { crown(tx + 3, p[1] - 6); tx += 10; }
            Text.draw(name, tx, p[1] - 12 + (12 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, 0xFFFFFFFF);
        }
        if (tab != HOME) return;
        // empty party slots: a blocky "+" badge, like a Minecraft button with a sun-gold face
        int shown = 0;
        int size = party().size();
        for (int i = 0; i < SLOTS.length; i++) {
            if (i < size) continue;
            if (i == 2 && size < 2) continue;
            if (shown++ >= 2) break;
            float[] p = stage.project(SLOTS[i][0], 1.0f, SLOTS[i][1], width, height);
            if (p == null) continue;
            plusBadge("slot" + i, p[0], p[1]);
        }
    }

    private void crown(float cx, float cy) {
        int g = 0xFFFFC83A;
        RenderUtil.rect(cx - 3.5f, cy - 0.5f, 7, 2.5f, g);
        RenderUtil.rect(cx - 3.5f, cy - 3, 1.5f, 3, g);
        RenderUtil.rect(cx - 0.75f, cy - 3.5f, 1.5f, 3.5f, g);
        RenderUtil.rect(cx + 2, cy - 3, 1.5f, 3, g);
    }

    private void plusBadge(String key, float cx, float cy) {
        float s = 22;
        boolean over = hit(cx - s / 2, cy - s / 2, s, s, new Runnable() { public void run() { partyOpen = true; partyField.focused = true; } });
        float f = fade(key, over);
        float bob = (float) Math.sin(System.currentTimeMillis() / 600.0 + cx) * 1.2f;
        float x = cx - s / 2, y = cy - s / 2 + bob - f * 1.5f;
        // stone-button bevel
        RenderUtil.rect(x - 1, y - 1, s + 2, s + 2, 0xFF1A1410);
        RenderUtil.rect(x, y, s, s, RenderUtil.lerpColor(0xFFC88A2E, 0xFFE8A83A, f));
        RenderUtil.rect(x, y, s, 2, 0xFFFFE08A);
        RenderUtil.rect(x, y, 2, s, 0xFFFFD06A);
        RenderUtil.rect(x, y + s - 2, s, 2, 0xFF8A5418);
        RenderUtil.rect(x + s - 2, y, 2, s, 0xFF9A6020);
        // pixel plus
        RenderUtil.rect(cx - 1.5f, y + 5, 3, s - 10, 0xFFFFFFFF);
        RenderUtil.rect(x + 5, cy - 1.5f + bob - f * 1.5f, s - 10, 3, 0xFFFFFFFF);
        if (over) tooltip(com.sunclient.net.SunNet.SOON ? "Parties: coming soon" : "Party up", cx + 16, cy - 6, false);
    }

    // ------------------------------------------------------------------ HORIZON (home)

    private void home() {
        ClientSettings s = ClientSettings.get();
        float m = 16;
        // bottom right: mode and PLAY
        float pw = 168, ph = 30, px = width - m - pw, py = height - m - ph;
        String[] modes = {"LONER", "ARENA"};
        String[] hints = {"Singleplayer worlds", "Servers and multiplayer"};
        float sy = py - 24;
        RenderUtil.roundedRect(px, sy + 1.5f, pw, 18, 9, 0x30000000);
        RenderUtil.roundedRect(px, sy, pw, 18, 9, 0xF2FFF7EE);
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            float hx = px + i * pw / 2f;
            boolean over = hit(hx, sy, pw / 2f, 18, new Runnable() { public void run() { mode = idx; } });
            boolean on = mode == i;
            if (on) RenderUtil.roundedRect(hx + 2, sy + 2, pw / 2f - 4, 14, 7, 0xFF24170F);
            String ml = i == 0 ? "Loner" : "Arena";
            Text.centered(ml, hx + pw / 4f, sy + (18 - Text.height(7)) / 2f, 7, Text.SEMIBOLD,
                    on ? 0xFFFFF7EE : over ? 0xFF24170F : 0xFF8A7262);
        }
        Text.right(hints[mode], px + pw, sy - 12, 6.5f, Text.MEDIUM, 0xD0FFFFFF);
        boolean over = hit(px, py, pw, ph, new Runnable() {
            public void run() { mc.displayGuiScreen(mode == 0 ? new GuiSelectWorld(SunMainMenu.this) : new GuiMultiplayer(SunMainMenu.this)); } });
        float f = fade("play", over);
        dayPlay(px, py, pw, ph, 10, f);

        // bottom left: party, mods, emote hint, quit
        float bx = m, by = height - m - 18;
        bx += chip("party", com.sunclient.net.SunNet.SOON ? "PARTY  SOON" : "PARTY  " + (party().size() + 1) + "/4", bx, by, new Runnable() { public void run() { partyOpen = !partyOpen; } }) + 6;
        bx += chip("emote", "EMOTE", bx, by, new Runnable() { public void run() { mc.displayGuiScreen(new EmoteWheel(SunMainMenu.this, false)); } }) + 6;
        bx += chip("mods", "MODS", bx, by, new Runnable() { public void run() { mc.displayGuiScreen(HubScreen.mods(SunMainMenu.this)); } }) + 6;
        bx += chip("minigames", "MINIGAMES", bx, by, new Runnable() { public void run() { mc.displayGuiScreen(new com.sunclient.minigame.MinigamesScreen(SunMainMenu.this)); } }) + 6;
        bx += chip("quit", "QUIT", bx, by, new Runnable() { public void run() { mc.shutdown(); } }) + 10;
        if (com.sunclient.util.Chords.of(SunClient.EMOTES) != null || SunClient.EMOTES.getKeyCode() != 0) Text.draw("Hold " + com.sunclient.util.Chords.name(SunClient.EMOTES) + " for emotes", bx, by + (18 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, 0xC8FFFFFF);
        // greeting, top left under the tabs
        String head = Theme.LIGHT ? "First light." : "Golden hour.";
        Text.draw(greeting().toUpperCase() + ", " + mc.getSession().getUsername().toUpperCase(), m + 1, 46, 6.5f, Text.BOLD, 0xFFFFC49A);
        for (int k = 3; k >= 1; k--) Text.draw(head, m, 55 + k * 0.6f, 30, Text.DISPLAY, 0x26000000);
        Text.draw(head, m, 55, 30, Text.DISPLAY, 0xFFFFFFFF);
    }

    /** The Play button: Daybreak orange, off-white words, soft drop. */
    private void dayPlay(float x, float y, float w, float h, float size, float f) {
        RenderUtil.roundedRect(x, y + 3, w, h, 8, 0x40A0400F);
        RenderUtil.roundedRect(x, y - f, w, h, 8, RenderUtil.lerpColor(0xFFE8743B, 0xFFF08A4E, f));
        float tw = Text.width("Play", size, Text.SEMIBOLD);
        float cx = x + w / 2f + 4, cy = y + h / 2f - f;
        RenderUtil.triangle(cx - tw / 2f - 9, cy - size * 0.38f, cx - tw / 2f - 9, cy + size * 0.38f, cx - tw / 2f - 2.5f, cy, 0xFFFFF7EE);
        Text.draw("Play", cx - tw / 2f, cy - Text.height(size) / 2f, size, Text.SEMIBOLD, 0xFFFFF7EE);
    }

    private float chip(String key, String label, float x, float y, Runnable action) {
        float w = trackedWidth(label, 6.5f) + 18, h = 18;
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        RenderUtil.roundedRect(x, y + 1.5f, w, h, 6, 0x30000000);
        RenderUtil.roundedRect(x, y, w, h, 6, RenderUtil.lerpColor(0xF2FFF7EE, 0xFFFFFFFF, f));
        drawTracked(label, x + 9, y + (h - Text.height(6.5f)) / 2f, 6.5f, 0xFF24170F);
        return w;
    }

    private static String greeting() {
        int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return hr < 5 ? "Up late" : hr < 12 ? "Good morning" : hr < 18 ? "Good afternoon" : "Good evening";
    }

    // ------------------------------------------------------------------ panels (shared)

    private float[] panel(float x, float y, float w, float h, String eyebrow, String title) {
        if (Theme.isDaybreak()) {
            // Daybreak: the page is the paper, so no box; big Sora title, orange kicker
            Text.draw(eyebrow, x + 4, y + 8, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            Text.draw(title, x + 4, y + 17, 24, Text.DISPLAY, Theme.INK_STRONG);
            return new float[]{x + 4, y + 26 + Text.height(24), w - 8};
        }
        RenderUtil.roundedRect(x, y + 2, w, h, 10, 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, 10, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        Text.draw(eyebrow, x + 14, y + 12, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        Text.draw(title, x + 14, y + 20, 15, Text.DISPLAY, Theme.INK_STRONG);
        return new float[]{x + 14, y + 26 + Text.height(15), w - 28};
    }

    private boolean button(String key, String label, float x, float y, float w, float h, boolean primary, boolean enabled, Runnable action) {
        boolean over = enabled && hit(x, y, w, h, action);
        float f = fade(key, over);
        boolean day = Theme.isDaybreak();
        int bg = !enabled ? Theme.alpha(Theme.INK_SOFT, 0x30)
                : primary ? (day ? RenderUtil.lerpColor(0xFF24170F, 0xFF3C281A, f) : RenderUtil.lerpColor(0xFFFFC94D, 0xFFFFD873, f))
                : day ? RenderUtil.lerpColor(0xFFFFFFFF, 0xFFFBF2E8, f)
                : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x14), Theme.alpha(Theme.INK, 0x2C), f);
        float r = day ? Math.min(h / 2f, 6) : h / 2f;
        if (day && enabled) RenderUtil.roundedRect(x, y + 1.5f, w, h, r, primary ? 0x30241710 : 0x14783C14);
        RenderUtil.roundedRect(x, y, w, h, r, bg);
        Text.centered(label, x + w / 2f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD,
                !enabled ? Theme.INK_FAINT : primary ? (day ? 0xFFFFF7EE : 0xFF22150A) : Theme.INK);
        return over;
    }

    /** A selectable card: title, line, selected ring, or greyed out with a reason. */
    private void card(String key, float x, float y, float w, float h, String title, String about, boolean selected, String disabled, int swatch, Runnable action) {
        boolean ok = disabled == null;
        boolean over = ok && hit(x, y, w, h, action);
        if (!ok) hit(x, y, w, h, new Runnable() { public void run() {} });
        float f = fade(key, over || selected);
        RenderUtil.roundedRect(x, y, w, h, 7, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x0E), Theme.alpha(Theme.ACCENT, 0x22), f));
        if (selected) RenderUtil.outline(x, y, w, h, 1.2f, Theme.ACCENT);
        float tx = x + 9;
        if (swatch != 0) { RenderUtil.roundedRect(x + 8, y + 8, 12, h - 16, 3, swatch); tx += 18; }
        Text.draw(title, tx, y + 7, 8, Text.SEMIBOLD, ok ? Theme.INK_STRONG : Theme.INK_FAINT);
        List<String> lines = Text.wrap(ok ? about : disabled, x + w - tx - 8, 6.5f, Text.REGULAR);
        for (int i = 0; i < lines.size() && i < 2; i++)
            Text.draw(lines.get(i), tx, y + 18 + i * 8.5f, 6.5f, Text.REGULAR, ok ? Theme.INK_SOFT : Theme.alpha(Theme.DANGER, 0xFF));
        if (selected) Icons.check(x + w - 10, y + 9, Theme.ACCENT);
    }

    // ------------------------------------------------------------------ SOLARIUM + SUNMARKET (one layout)
    //
    // Left: a live preview (a little piece of the lobby with you on it, wearing what you hover or picked) and the
    // picked item's card. Middle: search, filter, and the items in sections. Right: Browse with counts and Play.
    // Each one has a door to the other (the gold / dusk pill top right of the middle panel).

    private static final String[] LOCKER_CATS = open(true, new String[]{"Skin", "Poses", "Spawn-ins", "Capes", "Wings", "Halos", "Headphones", "Eyewear",
            "Bandanas", "Scarves", "Gloves", "Shoes", "Auras", "Pets", "Pet emotes", "Emotes", "Themes"});
    private static final String[] LOCKER_KIND = open(false, new String[]{"skin", "pose", "spawn", "cape", "wings", "halo", "headphones", "eyewear",
            "bandana", "scarf", "gloves", "shoes", "aura", "pet", "petemote", "emote", "theme"});

    /** Without the cosmetic categories while cosmetics are "coming soon" (titles: the names, else the kinds). */
    private static String[] open(boolean titles, String[] all) {
        if (!com.sunclient.cosmetic.Catalog.SOON) return all;
        return titles ? new String[]{"Skin", "Poses", "Spawn-ins", "Emotes", "Themes"} : new String[]{"skin", "pose", "spawn", "emote", "theme"};
    }

    private static final String[] MARKET_CATS = {"All", "Featured", "On sale", "Bundles", "Capes", "Wings", "Halos", "Headphones", "Eyewear",
            "Bandanas", "Scarves", "Gloves", "Shoes", "Auras", "Pets", "Pet emotes"};
    private static final String[] MARKET_KIND = {null, null, null, "bundle", "cape", "wings", "halo", "headphones", "eyewear",
            "bandana", "scarf", "gloves", "shoes", "aura", "pet", "petemote"};
    private static final String[] RARITIES = {"All", "Common", "Rare", "Epic", "Legendary", "Solar"};

    private static String kindTitle(String k) {
        com.sunclient.cosmetic.Slot sl = com.sunclient.cosmetic.Slot.of(k);
        if (sl != null) return sl.plural;
        if ("bundle".equals(k)) return "Bundles";
        if ("cape".equals(k)) return "Capes";
        if ("emote".equals(k)) return "Emotes";
        if ("pose".equals(k)) return "Poses";
        if ("spawn".equals(k)) return "Spawn-ins";
        if ("crosshair".equals(k)) return "Crosshairs";
        if ("sky".equals(k)) return "Skies";
        if ("skin".equals(k)) return "Skins";
        if ("theme".equals(k)) return "Themes";
        return "More";
    }

    private static String kindName(String k) {
        com.sunclient.cosmetic.Slot sl = com.sunclient.cosmetic.Slot.of(k);
        if (sl != null) return sl.single;
        String t = kindTitle(k);
        if (t.equals("Skies")) return "Sky";
        if (t.equals("Spawn-ins")) return "Spawn-in";
        return t.endsWith("s") ? t.substring(0, t.length() - 1) : t;
    }

    private static int indexOf(String[] a, String v) {
        for (int i = 0; i < a.length; i++) if (v != null && v.equals(a[i])) return i;
        return -1;
    }

    private interface Art { void draw(float x, float y, float w, float h, boolean over); }

    /** One thing you can wear or buy, as the shared layout sees it. */
    private static final class Entry {
        String id = "", name = "", kind = "", rarity = "", about = "", sub = "", done = "Equipped";
        int price, was, parts = 1;
        boolean equipped, owned, noPreview;
        String disabled;
        Looks.Pose pose;
        String cape, skin;
        Emote emote;
        Looks.Spawn spawn;
        Art art;
        Runnable equip;
        /** Cosmetics: what the card shows (just the item), the slot it changes and to what (null = take it off). */
        com.sunclient.cosmetic.Fit fit;
        com.sunclient.cosmetic.Slot slot;
        String slotId;
        com.sunclient.cosmetic.Cosmetic pet;
        int petEmote = -1;
        /** In the catalog but not yours yet: the Sunmarket sells it. */
        boolean locked;
        /** What "Get it" unlocks: "shop:<name>" and every part ("wings:seraph", "cape:koi"...). */
        List<String> unlocks = new ArrayList<String>();
    }

    private int marketCat, rarityFilter;
    private String selLocker = "", selMarket = "", hoverId = "", nextHoverId = "", previewKey = "";
    private float gridScroll, gridMax, viewYaw, shownYaw;
    private boolean dragging, cartOnly;
    private int dragX;
    private float[] previewRect;
    private float pxPerUnit = 1, frameDt, pvDist = 5.5f, pvY = 1;
    private long previewSince;
    private final Field searchField = new Field("Search").spaces();
    private final java.util.Set<String> cart = new java.util.LinkedHashSet<String>();
    private final Stage previewStage = new Stage();
    private String disabledReason = "";

    /** Design checks: pick an item (its id) on the open tab. */
    public SunMainMenu select(String id) { if (tab == MARKET) selMarket = id; else selLocker = id; return this; }

    /** Design checks: type into the search field. */
    public SunMainMenu search(String q) { searchField.text = q; return this; }

    private void goLocker(String kind, String select) {
        tab = LOCKER;
        int c = indexOf(LOCKER_KIND, kind);
        if (c >= 0) lockerCat = c;
        if (select != null) selLocker = select;
        switched();
    }

    private void goMarket(String kind) {
        tab = MARKET;
        int c = indexOf(MARKET_KIND, kind);
        marketCat = c >= 0 ? c : 0;
        cartOnly = false;
        switched();
    }

    private void switched() {
        gridScroll = 0;
        searchField.text = "";
        searchField.focused = false;
        partyOpen = false;
    }

    // ---- the entries

    private List<Entry> marketEntries() {
        List<Entry> out = new ArrayList<Entry>();
        for (Store.Item it : Store.items()) out.add(entry(it));
        return out;
    }

    /** A Sunmarket item or pass reward with its 3D card art and whether it's yours. */
    private Entry entry(final Store.Item it) {
        ClientSettings s = ClientSettings.get();
        final Entry e = new Entry();
        {
            e.id = "shop:" + it.name;
            e.name = it.name; e.kind = it.kind; e.rarity = it.rarity; e.about = it.about;
            e.price = it.price; e.was = it.was; e.parts = it.parts();
            e.owned = s.unlocked.contains(e.id);
            if (!it.part("cape").isEmpty()) e.cape = it.part("cape");
            if (!it.part("pose").isEmpty()) e.pose = Looks.Pose.of(it.part("pose"));
            if (!it.part("spawn").isEmpty()) e.spawn = Looks.Spawn.of(it.part("spawn"));
            if (!it.part("emote").isEmpty()) {
                try { e.emote = Emote.valueOf(it.part("emote").toUpperCase()); } catch (Exception ignored) {}
            }
            e.unlocks.add(e.id);
            boolean allOwned = !it.look.trim().isEmpty();
            for (String part : it.look.split(",")) {
                int c = part.indexOf(':');
                if (c <= 0) continue;
                String k = part.substring(0, c).trim(), v = part.substring(c + 1).trim();
                com.sunclient.cosmetic.Slot sl = com.sunclient.cosmetic.Slot.of(k);
                if (sl == null) { if (!"emote".equals(k) && !"pose".equals(k) && !"spawn".equals(k)) allOwned = false; continue; }
                com.sunclient.cosmetic.Cosmetic cos = com.sunclient.cosmetic.Catalog.get(sl, v);
                if (cos == null) continue;
                e.unlocks.add(cos.key());
                if (!com.sunclient.cosmetic.Catalog.owned(cos)) allOwned = false;
                if (sl == com.sunclient.cosmetic.Slot.PET) { if (e.pet == null) e.pet = cos; }
                else if (sl == com.sunclient.cosmetic.Slot.PET_EMOTE) { if (e.petEmote < 0) e.petEmote = cos.style; }
                else if (sl != com.sunclient.cosmetic.Slot.CAPE) { if (e.fit == null) e.fit = new com.sunclient.cosmetic.Fit(); if (e.fit.id(sl) == null) e.fit.set(sl, v); }
            }
            if (allOwned) e.owned = true;
            if (e.petEmote >= 0 && e.pet == null) e.pet = petForPreview();
            e.noPreview = e.cape == null && e.pose == null && e.spawn == null && e.emote == null && e.fit == null && e.pet == null;
            e.sub = kindName(it.kind) + (e.parts > 1 ? "  ·  " + e.parts + " items" : "");
            e.art = lookArt(e, true);
        }
        return e;
    }

    private boolean marketMatches(Entry e, int cat) {
        Store.Item it = null;
        for (Store.Item i : Store.items()) if (("shop:" + i.name).equals(e.id)) it = i;
        if (cat == 1 && (it == null || !it.featured)) return false;
        if (cat == 2 && e.was <= e.price) return false;
        if (MARKET_KIND[cat] != null && !MARKET_KIND[cat].equals(e.kind)) return false;
        return true;
    }

    private List<Entry> lockerEntries(int cat) {
        final ClientSettings s = ClientSettings.get();
        List<Entry> out = new ArrayList<Entry>();
        switch (LOCKER_KIND[cat]) {
            case "skin": {
                final String me = mc.getSession().getUsername();
                String[][] opts = {{"own", "Your account", me}, {"classic", "Classic", "Steve or Alex"},
                        {"file", "Custom file", com.sunclient.util.OS.isMac() ? "A PNG from your Mac" : "A PNG from your PC"}};
                for (int i = 0; i < 3; i++) {
                    final int k = i;
                    Entry e = new Entry();
                    e.id = "skin:" + opts[i][0]; e.kind = "skin"; e.name = opts[i][1]; e.sub = opts[i][2];
                    e.about = k == 0 ? "The skin of the account you play on." : k == 1 ? "The classic default skin."
                            : "Any 64 x 64 skin PNG. Only Sun Client players see it.";
                    e.equipped = k == 0 ? "Online".equals(s.skinSource) && s.skinName.isEmpty() : k == 1 ? "Default".equals(s.skinSource) : "Custom file".equals(s.skinSource);
                    e.skin = k == 0 ? me : k == 1 ? "Steve" : null;
                    e.noPreview = k == 2 && !"Custom file".equals(s.skinSource);
                    e.done = "Wearing";
                    e.equip = new Runnable() { public void run() {
                        if (k == 0) { wearAccount(""); skinField.text = ""; }
                        else if (k == 1) { s.skinSource = "Default"; s.save(); SkinManager.reload(); }
                        else chooseSkinFile();
                    } };
                    e.art = lookArt(e, false);
                    out.add(e);
                }
                break;
            }
            case "pose": {
                Looks.Spawn sp = Looks.spawn();
                for (final Looks.Pose p : Looks.Pose.values()) {
                    Entry e = new Entry();
                    e.id = "pose:" + p.id; e.kind = "pose"; e.name = p.title; e.about = p.about;
                    e.sub = p.block ? "With a block" : "Player only";
                    e.pose = p;
                    e.equipped = Looks.pose() == p;
                    e.disabled = p.block && sp.block ? "Your spawn-in uses a block" : null;
                    e.equip = new Runnable() { public void run() { s.pose = p.id; s.save(); } };
                    e.art = lookArt(e, false);
                    out.add(e);
                }
                break;
            }
            case "spawn": {
                Looks.Pose po = Looks.pose();
                for (final Looks.Spawn p : Looks.Spawn.values()) {
                    Entry e = new Entry();
                    e.id = "spawn:" + p.id; e.kind = "spawn"; e.name = p.title; e.about = p.about;
                    e.sub = p.block ? "With a block" : "Player only";
                    e.spawn = p == Looks.Spawn.NONE ? null : p;
                    e.equipped = Looks.spawn() == p;
                    e.disabled = p.block && po.block ? "Pick a player-only pose first" : null;
                    e.equip = new Runnable() { public void run() { s.spawnStyle = p.id; s.save(); spawnAt = System.currentTimeMillis() + 150; } };
                    e.art = spawnArt(p.ordinal());
                    out.add(e);
                }
                break;
            }
            case "cape": {
                List<String[]> capes = new ArrayList<String[]>();
                for (String[] c : Looks.CAPES) if (!c[0].equals("wings") || s.unlocked.contains("wings")) capes.add(c);
                for (String[] c : Looks.SHOP_CAPES) if (s.unlocked.contains("cape:" + c[0])) capes.add(c);
                for (String[] c : Looks.SHOP_CAPES) if (!s.unlocked.contains("cape:" + c[0])) capes.add(c);
                for (final String[] cp : capes) {
                    Entry e = new Entry();
                    e.id = "cape:" + cp[0]; e.kind = "cape"; e.name = cp[1];
                    e.sub = cp[0].equals("none") ? "Nothing on your back" : cp[0].equals("wings") ? "Won in Flappy Blocks" : "Sun Client cape";
                    e.about = cp[0].equals("none") ? "Nothing on your back." : cp[0].equals("wings") ? "Elytra wings, won in Flappy Blocks on Insane."
                            : "Shows on your back in the lobby and in game, for other Sun Client players too.";
                    e.cape = cp[0];
                    e.equipped = cp[0].equals(s.cape);
                    e.equip = new Runnable() { public void run() { s.cape = cp[0]; s.save(); } };
                    com.sunclient.cosmetic.Cosmetic cos = com.sunclient.cosmetic.Catalog.get(com.sunclient.cosmetic.Slot.CAPE, cp[0]);
                    if (cos != null) {
                        e.rarity = cos.rarity;
                        e.about = cos.about + (com.sunclient.net.SunNet.SOON ? "" : " Others see it on your back in the lobby and in game.");
                        if (!com.sunclient.cosmetic.Catalog.owned(cos)) lock(e);
                    }
                    e.art = lookArt(e, false);
                    out.add(e);
                }
                break;
            }
            case "emote": {
                for (final Emote em : Emote.values()) {
                    Entry e = new Entry();
                    e.id = "emote:" + em.name(); e.kind = "emote"; e.name = em.title; e.sub = em.line;
                    e.about = em.line + " Hold B in game or here for the emote wheel.";
                    e.emote = em;
                    e.equipped = true;
                    e.done = "On your wheel";
                    e.art = lookArt(e, false);
                    out.add(e);
                }
                break;
            }
            case "theme": {
                String[][] sets = {Theme.SUNRISE_STYLES, Theme.SUNSET_STYLES};
                for (int k = 0; k < 2; k++) {
                    final String theme = k == 0 ? "Sunrise" : "Sunset";
                    for (final String st : sets[k]) {
                        Entry e = new Entry();
                        e.id = "theme:" + theme + ":" + st; e.kind = "theme"; e.name = st; e.sub = theme;
                        e.about = "The " + theme + " theme in its " + st + " style: menus, colours and the lobby light.";
                        e.equipped = theme.equals(Theme.name) && st.equals(k == 0 ? s.sunriseStyle : s.sunsetStyle);
                        e.done = "In use";
                        e.equip = new Runnable() { public void run() {
                            if (theme.equals("Sunrise")) s.sunriseStyle = st; else s.sunsetStyle = st;
                            s.theme = theme;
                            s.save();
                            Theme.apply(theme);
                        } };
                        e.art = themeArt(theme, st);
                        out.add(e);
                    }
                }
                break;
            }
            default: slotEntries(com.sunclient.cosmetic.Slot.of(LOCKER_KIND[cat]), out); break;
        }
        return out;
    }

    /** The pet the previews use: the one you wear, else the first one. */
    private static com.sunclient.cosmetic.Cosmetic petForPreview() {
        com.sunclient.cosmetic.Cosmetic p = com.sunclient.cosmetic.Catalog.worn(com.sunclient.cosmetic.Slot.PET);
        return p != null ? p : com.sunclient.cosmetic.Catalog.of(com.sunclient.cosmetic.Slot.PET).get(0);
    }

    private void lock(Entry e) {
        e.locked = true;
        e.disabled = "In the Sunmarket";
    }

    /** Locker entries for a cosmetic slot: "None", what you own, then the rest (locked, sold in the Sunmarket). */
    private void slotEntries(final com.sunclient.cosmetic.Slot slot, List<Entry> out) {
        if (slot == null) return;
        final boolean petEmotes = slot == com.sunclient.cosmetic.Slot.PET_EMOTE;
        com.sunclient.cosmetic.Cosmetic worn = com.sunclient.cosmetic.Catalog.worn(slot);
        if (!petEmotes) {
            Entry e = new Entry();
            e.id = slot.id + ":none"; e.kind = slot.id; e.name = "No " + slot.single.toLowerCase(); e.sub = "Nothing";
            e.about = "Take your " + slot.single.toLowerCase() + " off.";
            e.slot = slot; e.slotId = null;
            e.equipped = worn == null;
            e.done = "Wearing";
            e.equip = new Runnable() { public void run() { com.sunclient.cosmetic.Catalog.wear(slot, null); } };
            e.noPreview = slot == com.sunclient.cosmetic.Slot.PET;
            e.art = lookArt(e, false);
            out.add(e);
        }
        List<Entry> locked = new ArrayList<Entry>();
        for (final com.sunclient.cosmetic.Cosmetic c : com.sunclient.cosmetic.Catalog.of(slot)) {
            Entry e = new Entry();
            e.id = c.key(); e.kind = slot.id; e.name = c.name; e.rarity = c.rarity;
            e.sub = c.rarity + (c.animated ? "  ·  Animated" : "");
            e.about = c.about;
            e.slot = slot; e.slotId = c.id;
            if (slot == com.sunclient.cosmetic.Slot.PET) e.pet = c;
            else if (petEmotes) { e.pet = petForPreview(); e.petEmote = c.style; }
            else e.fit = new com.sunclient.cosmetic.Fit().set(slot, c.id);
            if (petEmotes) {
                e.equipped = true;
                e.done = "On your pet bar";
                e.about = c.about + " Hold B and pick Pet emotes.";
            } else {
                e.equipped = c == worn;
                e.done = "Wearing";
                e.equip = new Runnable() { public void run() { com.sunclient.cosmetic.Catalog.wear(slot, c.id); } };
            }
            e.art = lookArt(e, false);
            if (!com.sunclient.cosmetic.Catalog.owned(c)) { lock(e); e.equipped = false; locked.add(e); }
            else out.add(e);
        }
        out.addAll(locked);
    }

    /** Unlocks a Sunmarket item and everything in it (free while the Sunmarket has no payments). */
    private void unlock(Entry e) {
        ClientSettings s = ClientSettings.get();
        for (String k : e.unlocks) if (!s.unlocked.contains(k)) s.unlocked.add(k);
        if (e.cape != null && !s.unlocked.contains("cape:" + e.cape)) s.unlocked.add("cape:" + e.cape);
        s.save();
    }

    /** From the Sunmarket to the Solarium, on the item's category (a bundle: its first cosmetic). */
    private void wearIt(Entry p) {
        if (p.cape != null && ("cape".equals(p.kind) || "bundle".equals(p.kind))) { goLocker("cape", "cape:" + p.cape); return; }
        for (String k : p.unlocks) {
            com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(k);
            if (c != null) { goLocker(c.slot.id, c.key()); return; }
        }
        goLocker(p.kind, null);
    }

    // ---- card art

    private Art lookArt(final Entry e, final boolean market) {
        return new Art() { public void draw(float x, float y, float w, float h, boolean over) {
            long now = System.currentTimeMillis();
            float t = (now % 3600000L) / 1000f;
            if (e.noPreview) { glyph(e, x + w / 2f, y + h / 2f, Math.min(w, h) * 0.32f); return; }
            if (e.pet != null && (e.fit == null || "pet".equals(e.kind) || "petemote".equals(e.kind))) {
                float pt = 0;
                if (e.petEmote >= 0) {
                    float len = com.sunclient.cosmetic.PetModel.emoteLength(e.petEmote);
                    pt = ((now + Math.abs(e.id.hashCode() % 1000)) % (long) (len * 1000 + 700)) / 1000f;
                    pt = Math.min(len, pt);
                }
                com.sunclient.cosmetic.HiTex.thumbs = true;
                PlayerPreview.drawPet(x + w / 2f, y + h * 0.86f, Math.min(w, h) * 1.05f, -30 + (over ? (float) Math.sin(now / 500.0) * 25 : 0), e.pet, e.petEmote, pt);
                com.sunclient.cosmetic.HiTex.thumbs = false;
                return;
            }
            if (e.fit != null && e.cape == null && e.emote == null && e.pose == null && !"bundle".equals(e.kind)) {
                // one cosmetic: frame the part of you it goes on
                com.sunclient.cosmetic.Slot sl = e.slot != null ? e.slot : null;
                for (com.sunclient.cosmetic.Slot k : com.sunclient.cosmetic.Slot.values()) if (sl == null && e.fit.id(k) != null) sl = k;
                float ph = h * 1.12f, feet = y + h + h * 0.22f, yaw = -24 + (over ? (float) Math.sin(now / 500.0) * 20 : 0);
                if (sl == com.sunclient.cosmetic.Slot.HALO || sl == com.sunclient.cosmetic.Slot.HEADPHONES || sl == com.sunclient.cosmetic.Slot.EYEWEAR
                        || sl == com.sunclient.cosmetic.Slot.BANDANA) { ph = h * 2.3f; feet = y + h * 2.25f; }
                else if (sl == com.sunclient.cosmetic.Slot.SCARF) { ph = h * 2.0f; feet = y + h * 1.75f; }
                else if (sl == com.sunclient.cosmetic.Slot.GLOVES) { ph = h * 2.0f; feet = y + h * 1.4f; yaw = -50; }
                else if (sl == com.sunclient.cosmetic.Slot.SHOES) { ph = h * 2.4f; feet = y + h * 0.82f; yaw = -35; }
                else if (sl == com.sunclient.cosmetic.Slot.WINGS) { ph = h * 0.95f; feet = y + h * 0.97f; yaw = 160 + (float) Math.sin(t * 0.8f) * 18; }
                else if (sl == com.sunclient.cosmetic.Slot.AURA) { ph = h * 0.82f; feet = y + h * 0.9f; }
                ph = Math.min(ph, w * (sl == com.sunclient.cosmetic.Slot.WINGS ? 1.5f : 3.2f));
                com.sunclient.cosmetic.HiTex.thumbs = true;
                PlayerPreview.drawLook(x + w / 2f, feet, ph, yaw, Looks.Pose.STAND, null, null, 0, e.skin, e.fit);
                com.sunclient.cosmetic.HiTex.thumbs = false;
                return;
            }
            if (e.pose == Looks.Pose.BED) { float k = Math.min(w, h) * 0.6f / 16f; itemIcon(net.minecraft.init.Items.bed, x + w / 2f - 8 * k, y + h / 2f - 8 * k, k); return; }
            boolean back = e.cape != null && e.emote == null && !"none".equals(e.cape);
            float yaw = back ? 160 + (float) Math.sin(t * 0.8f) * 18 : -18 + (over ? (float) Math.sin(now / 500.0) * 20 : 0);
            float et = 0;
            if (e.emote != null) et = Math.min(e.emote.length, ((now + Math.abs(e.id.hashCode() % 1000)) % (long) (e.emote.length * 1000 + 600)) / 1000f);
            Looks.Pose pose = e.pose != null ? e.pose : Looks.Pose.STAND;
            boolean seated = pose == Looks.Pose.SIT || pose == Looks.Pose.LOG;
            float ph = seated ? h * 1.0f : e.emote != null ? h * 1.0f : h * 1.12f;
            float feet = seated ? y + h - 3 : e.emote != null ? y + h + h * 0.04f : y + h + h * 0.22f;
            ph = Math.min(ph, w * 1.9f);
            com.sunclient.cosmetic.HiTex.thumbs = true;
            PlayerPreview.drawLook(x + w / 2f, feet, ph, yaw, pose, e.cape, e.emote, et, e.skin, e.fit);
            com.sunclient.cosmetic.HiTex.thumbs = false;
            if (pose == Looks.Pose.LOG) itemIcon(net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.log), x + w / 2f - 8, y + h - 18, 1f);
        } };
    }

    private Art spawnArt(final int k) {
        final net.minecraft.item.Item[] icons = {net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.grass), net.minecraft.init.Items.water_bucket,
                net.minecraft.init.Items.bed, net.minecraft.init.Items.ender_eye};
        return new Art() { public void draw(float x, float y, float w, float h, boolean over) {
            float bob = (float) Math.sin(System.currentTimeMillis() / 500.0 + k) * 2;
            float s = Math.min(w, h) * 0.58f / 16f;
            itemIcon(icons[Math.min(k, icons.length - 1)], x + w / 2f - 8 * s, y + h / 2f - 8 * s + bob, s);
        } };
    }

    private Art themeArt(final String theme, final String st) {
        final int[] pv = Theme.preview(theme, st);
        return new Art() { public void draw(float x, float y, float w, float h, boolean over) {
            Scenery.draw(new ResourceLocation("sun", "textures/gui/" + (theme.equals("Sunrise") ? "cherry_1" : "cherry_5") + ".jpg"),
                    Scenery.W, Scenery.H, x, y, w, h, 0.5f);
            RenderUtil.gradient(x, y, w, h, Theme.alpha(pv[3], 0x50), Theme.alpha(pv[4], 0x60));
            RenderUtil.halfDisc(x + w - 18, y + h - 4, 10, pv[2]);
            RenderUtil.halfDisc(x + w - 18, y + h - 4.4f, 8, pv[1]);
            RenderUtil.roundedRect(x + 8, y + h - 10, 22, 4, 2, pv[0]);
        } };
    }

    /** Items without a 3D preview yet: a drawn symbol of the kind. */
    private void glyph(Entry e, float cx, float cy, float r) {
        int c = 0xFFFFFFFF;
        if ("crosshair".equals(e.kind)) {
            if (e.name.toLowerCase().contains("ring")) RenderUtil.ring(cx, cy, r * 0.62f, r * 0.72f, c, c);
            else RenderUtil.circle(cx, cy, r * 0.16f, c);
            RenderUtil.rect(cx - r, cy - 0.6f, r * 0.3f, 1.2f, 0x90FFFFFF);
            RenderUtil.rect(cx + r * 0.7f, cy - 0.6f, r * 0.3f, 1.2f, 0x90FFFFFF);
        } else if ("sky".equals(e.kind)) {
            RenderUtil.roundedRect(cx - r, cy - r * 0.7f, r * 2, r * 1.4f, 4, 0x30FFFFFF);
            RenderUtil.halfDisc(cx, cy + r * 0.4f, r * 0.5f, 0xFFFFE2A0);
            RenderUtil.rect(cx - r, cy + r * 0.4f, r * 2, 1, 0xFFFFFFFF);
        } else if ("spawn".equals(e.kind)) {
            RenderUtil.triangle(cx - r, cy - r * 0.8f, cx + r * 0.25f, cy - r * 0.05f, cx - r * 0.1f, cy + r * 0.3f, 0x90FFFFFF);
            RenderUtil.circle(cx + r * 0.25f, cy + r * 0.2f, r * 0.32f, c);
        } else if ("pose".equals(e.kind)) {
            RenderUtil.circle(cx - r * 0.5f, cy - r * 0.1f, r * 0.22f, c);
            RenderUtil.roundedRect(cx - r * 0.3f, cy - r * 0.2f, r * 1.2f, r * 0.24f, r * 0.12f, c);
            for (int i = 0; i < 3; i++) RenderUtil.circle(cx - r * 0.6f + i * r * 0.7f, cy - r * 0.75f + (i % 2) * r * 0.2f, 1.3f, 0xD0FFFFFF);
        } else if ("skin".equals(e.kind)) {
            RenderUtil.roundedRect(cx - 12, cy - 12, 24, 24, 6, Theme.alpha(Theme.INK, 0x20));
            Icons.plus(cx, cy, Theme.INK);
        } else {
            kindIcon(e.kind, cx, cy, c);
        }
    }

    // ---- the layout

    private void wardrobe(final boolean market) {
        final ClientSettings s = ClientSettings.get();
        float m = 16, top = 40, bottom = height - 16, H = bottom - top, gap = 8;
        float lw = Math.max(150, Math.min(210, width * 0.25f));
        float rw = Math.max(108, Math.min(150, width * 0.17f));
        float lx = m, cx = m + lw + gap, rx = width - m - rw, cw = rx - gap - cx;

        // entries: everything of this tab for the counts, the shown ones for the grid
        List<Entry> all = new ArrayList<Entry>();
        int[] counts;
        if (market) {
            all = marketEntries();
            counts = new int[MARKET_CATS.length];
            for (Entry e : all) for (int c = 0; c < counts.length; c++) if (marketMatches(e, c)) counts[c]++;
        } else {
            counts = new int[LOCKER_CATS.length];
            for (int c = 0; c < counts.length; c++) {
                List<Entry> l = lockerEntries(c);
                counts[c] = l.size();
                if (c == lockerCat) all = l;
            }
        }
        String q = searchField.text.trim().toLowerCase();
        List<Entry> shown = new ArrayList<Entry>();
        for (Entry e : all) {
            if (market && !cartOnly && !marketMatches(e, marketCat)) continue;
            if (market && cartOnly && !cart.contains(e.id)) continue;
            if (market && rarityFilter > 0 && !RARITIES[rarityFilter].equalsIgnoreCase(e.rarity)) continue;
            if (!q.isEmpty() && !e.name.toLowerCase().contains(q) && !kindTitle(e.kind).toLowerCase().contains(q)) continue;
            shown.add(e);
        }
        // picked: the one you clicked, else what you wear, else the first
        String sel = market ? selMarket : selLocker;
        Entry picked = find(all, sel);
        if (picked == null) { for (Entry e : all) if (e.equipped) { picked = e; break; } }
        if (picked == null && !shown.isEmpty()) picked = shown.get(0);
        Entry hovered = find(all, hoverId);
        Entry preview = hovered != null ? hovered : picked;

        previewPanel(lx, top, lw, H, preview, picked, market);
        centrePanel(cx, top, cw, H, shown, picked, market);
        rightPanel(rx, top, rw, H, counts, market);
        hoverId = nextHoverId;
        nextHoverId = "";
    }

    private static Entry find(List<Entry> list, String id) {
        if (id == null || id.isEmpty()) return null;
        for (Entry e : list) if (e.id.equals(id)) return e;
        return null;
    }

    private int panelColor() { return Theme.isDaybreak() ? 0xFFFFFFFF : Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33; }

    private void glass(float x, float y, float w, float h) {
        if (Theme.isDaybreak()) {
            // white card with a soft warm drop shadow
            for (int i = 3; i >= 1; i--) RenderUtil.roundedRect(x - i, y + i * 1.6f - i, w + i * 2, h + i * 2, 14 + i, 0x0C783C14);
            RenderUtil.roundedRect(x, y, w, h, 14, 0xFFFFFFFF);
            return;
        }
        RenderUtil.roundedRect(x, y + 2, w, h, 10, 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, 10, panelColor());
    }

    // left: preview + item card
    private void previewPanel(float x, float y, float w, float h, final Entry preview, final Entry picked, final boolean market) {
        float infoH = Math.max(118, Math.min(150, h * 0.4f)), ph = h - infoH - 8;
        glass(x, y, w, ph);
        final float vx = x + 4, vy = y + 4, vw = w - 8, vh = ph - 8;
        previewRect = new float[]{vx, vy, vw, vh};
        Scenery.draw(vx, vy, vw, vh, 0.5f);
        RenderUtil.gradient(vx, vy + vh * 0.55f, vw, vh * 0.45f, 0x00000000, 0x55000000);
        renderPreview(preview, vx, vy, vw, vh);
        // what you see
        String label = preview == null ? "YOUR LOOK" : preview == picked ? "PREVIEW" : "TRYING ON";
        float lw = Text.width(label, 5.8f, Text.BOLD) + 12;
        RenderUtil.roundedRect(vx + 6, vy + 6, lw, 11, 5.5f, 0x90000000);
        Text.draw(label, vx + 12, vy + 6 + (11 - Text.height(5.8f)) / 2f, 5.8f, Text.BOLD, 0xFFFFFFFF);
        if (preview != null && preview.noPreview) {
            Text.centered("3D preview arrives with the item", vx + vw / 2f, vy + 22, 6, Text.MEDIUM, 0xE0FFFFFF);
        }
        // turn: drag the view, or reset it
        boolean turned = Math.abs(viewYaw) > 0.5f;
        String rl = turned ? "Reset view" : "Drag to turn";
        float rwid = Text.width(rl, 6.5f, Text.SEMIBOLD) + 18;
        float rx = vx + (vw - rwid) / 2f, ry = vy + vh - 20;
        boolean over = turned && hit(rx, ry, rwid, 14, new Runnable() { public void run() { viewYaw = 0; } });
        float f = fade("resetview", over);
        RenderUtil.roundedRect(rx, ry, rwid, 14, 7, turned ? RenderUtil.lerpColor(0xB0000000, 0xF2FFFFFF, f) : 0x60000000);
        Text.centered(rl, rx + rwid / 2f, ry + (14 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD,
                turned ? RenderUtil.lerpColor(0xFFFFFFFF, 0xFF1A140E, f) : 0xC0FFFFFF);

        // the item card
        float iy = y + ph + 8;
        glass(x, iy, w, infoH);
        float tx = x + 12, tw = w - 24, ty = iy + 10;
        if (picked == null) {
            Text.draw(cartOnly ? "Your cart is empty" : "Nothing here", tx, ty, 11, Text.DISPLAY, Theme.INK_STRONG);
            return;
        }
        Text.draw(Text.trim(picked.name, tw, 12, Text.DISPLAY), tx, ty, 12, Text.DISPLAY, Theme.INK_STRONG);
        ty += Text.height(12) + 4;
        float kx = tx;
        if (market) {
            int rc = Store.rarityColor(picked.rarity);
            RenderUtil.circle(kx + 2.5f, ty + Text.height(6.5f) / 2f, 2.5f, rc);
            kx += 8;
            kx += Text.draw(picked.rarity.toUpperCase(), kx, ty, 6.5f, Text.BOLD, rc) + 6;
        }
        Text.draw(picked.kind.isEmpty() ? "" : kindName(picked.kind) + (picked.parts > 1 ? "  ·  " + picked.parts + " items" : ""), kx, ty, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
        ty += 12;
        if (market) {
            if (picked.owned) Text.draw("OWNED", tx, ty, 8, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            else price(picked, tx, ty, 9);
            ty += 14;
        }
        List<String> lines = Text.wrap(picked.about, tw, 6.5f, Text.REGULAR);
        float btnY = iy + infoH - 26;
        for (int i = 0; i < lines.size() && ty + 8 < btnY; i++) { Text.draw(lines.get(i), tx, ty, 6.5f, Text.REGULAR, Theme.INK_SOFT); ty += 8.5f; }
        float bw = (tw - 6) / 2f;
        if (market) {
            final Entry p = picked;
            if (p.owned) {
                button("wearit", "Wear it in Solarium", tx, btnY, tw, 18, true, true, new Runnable() { public void run() { wearIt(p); } });
            } else {
                final boolean inCart = cart.contains(p.id);
                button("addcart", inCart ? "In cart  ✓" : "Add to cart", tx, btnY, bw, 18, false, true, new Runnable() { public void run() {
                    if (inCart) cart.remove(p.id); else cart.add(p.id);
                } });
                button("buynow", "Buy now", tx + bw + 6, btnY, bw, 18, true, true, new Runnable() { public void run() {
                    unlock(p);
                    cart.remove(p.id);
                    say(p.name + " is yours. Wear it in the Solarium");
                } });
            }
        } else {
            final Entry p = picked;
            boolean ok = p.disabled == null && !p.equipped && p.equip != null;
            String main = p.locked ? "Locked" : p.disabled != null ? "Not with this look" : p.equipped ? p.done + "  ✓" : "Equip";
            button("equip", main, tx, btnY, bw, 18, true, ok, new Runnable() { public void run() { p.equip.run(); } });
            if (p.disabled != null) Text.draw(Text.trim(p.disabled, tw, 6, Text.MEDIUM), tx, btnY - 9, 6, Text.MEDIUM, Theme.DANGER);
            if (!com.sunclient.cosmetic.Catalog.SOON) button("more", p.locked ? "Get it in Sunmarket" : "More in Sunmarket", tx + bw + 6, btnY, bw, 18, p.locked, !"skin".equals(p.kind) && !"theme".equals(p.kind),
                    new Runnable() { public void run() {
                        goMarket(p.kind);
                        if (p.locked) for (Store.Item it : Store.items()) if (!"bundle".equals(it.kind) && it.look.trim().equals(p.id)) selMarket = "shop:" + it.name;
                    } });
        }
    }

    /** Coin, price, and the old price struck through with the discount when it's on sale. */
    private float price(Entry e, float x, float y, float size) {
        sunCoin(x + 4.5f, y + Text.height(size) / 2f);
        float px = x + 11;
        px += Text.draw(String.valueOf(e.price), px, y, size, Text.SEMIBOLD, Theme.INK_STRONG) + 5;
        if (e.was > e.price) {
            float ws = size * 0.78f, wy = y + (Text.height(size) - Text.height(ws)) / 2f;
            float ww = Text.draw(String.valueOf(e.was), px, wy, ws, Text.MEDIUM, Theme.INK_FAINT);
            RenderUtil.rect(px - 0.5f, wy + Text.height(ws) / 2f, ww + 1, 0.8f, Theme.INK_FAINT);
            px += ww + 5;
        }
        return px - x;
    }

    private static int percentOff(Entry e) { return e.was > e.price ? Math.round(100f * (e.was - e.price) / e.was) : 0; }

    /** The lobby stage, small: you on a patch of grass under the scene, wearing the preview. */
    private void renderPreview(Entry e, float x, float y, float w, float h) {
        ClientSettings s = ClientSettings.get();
        long now = System.currentTimeMillis();
        String key = e == null ? "" : e.id;
        if (!key.equals(previewKey)) { previewKey = key; previewSince = now; }
        float t = (now - previewSince) / 1000f;
        Stage.Actor a = new Stage.Actor();
        a.pose = e != null && e.pose != null ? e.pose : Looks.pose();
        a.cape = e != null && e.cape != null ? e.cape : com.sunclient.cosmetic.Catalog.cape();
        // your outfit, with what you're looking at put on (or taken off)
        a.fit = com.sunclient.cosmetic.Catalog.mine();
        if (e != null && e.fit != null) a.fit = a.fit.with(e.fit);
        if (e != null && e.slot != null && e.slot != com.sunclient.cosmetic.Slot.PET_EMOTE) a.fit.set(e.slot, e.slotId);
        a.pet = a.fit.get(com.sunclient.cosmetic.Slot.PET);
        if (e != null && e.pet != null) a.pet = e.pet;
        if (e != null && e.petEmote >= 0) {
            float len = com.sunclient.cosmetic.PetModel.emoteLength(e.petEmote);
            a.petEmote = e.petEmote;
            a.petEmoteT = Math.min(len, t % (len + 0.8f));
        }
        if (e != null && e.skin != null) a.skin = e.skin;
        Looks.Spawn spawn = e != null && e.spawn != null ? e.spawn : Looks.Spawn.NONE;
        Emote emote = e != null ? e.emote : null;
        // a loop: the spawn-in first (if any), then the emote (if any)
        float spawnLen = spawn == Looks.Spawn.NONE ? 0 : spawn.length + 0.4f, emoteLen = emote == null ? 0 : emote.length + 0.7f;
        float loop = Math.max(1, spawnLen + emoteLen + (emote == null ? 1.4f : 0));
        float lt = t % loop, spawnT = Math.min(lt, spawnLen + 9);
        if (spawn != Looks.Spawn.NONE && (lt < spawnLen || spawn.block)) a.pose = Looks.Pose.STAND;
        if (emote != null && lt >= spawnLen) { a.emote = emote; a.emoteT = Math.min(emote.length, lt - spawnLen); }
        boolean back = e != null && (e.cape != null && !"none".equals(e.cape) || e.slot == com.sunclient.cosmetic.Slot.WINGS) && e.emote == null;
        if (e != null && (e.slot == com.sunclient.cosmetic.Slot.PET || e.slot == com.sunclient.cosmetic.Slot.PET_EMOTE)) back = false;
        float target = viewYaw + (back ? 180 : 0);
        shownYaw += (target - shownYaw) * Math.min(1, frameDt * 8);
        a.yaw = shownYaw;
        if (a.pose != Looks.Pose.BED && !dragging) {
            a.headYaw = Math.max(-28, Math.min(28, (mx - (x + w / 2f)) / (w * 0.04f)));
            a.headPitch = Math.max(-18, Math.min(18, (my - (y + h * 0.3f)) / (h * 0.05f)));
        }
        List<Stage.Actor> list = new ArrayList<Stage.Actor>();
        list.add(a);
        float k = pxPerUnit;
        int[] vp = {Math.round(x * k), Math.round(mc.displayHeight - (y + h) * k), Math.round(w * k), Math.round(h * k)};
        // frame the whole character (and the block it sits on); spawn-ins need the sky above too
        float top = Stage.headTop(a), aspect = w / Math.max(1, h), tan = (float) Math.tan(Math.toRadians(16));
        // room above the head for the badge and below the feet for "Drag to turn"
        float needH = top + 1.3f, needW = a.pose == Looks.Pose.BED ? 2.6f : a.pose == Looks.Pose.LOG ? 2.4f : 1.6f;
        if (a.fit != null && a.fit.get(com.sunclient.cosmetic.Slot.WINGS) != null) needW = Math.max(needW, 2.9f);       // open wings
        float dist = Math.max(needH / (2 * tan), needW / (2 * tan * aspect));
        float camY = top * 0.5f + 0.35f;
        if (spawn != Looks.Spawn.NONE && lt < spawnLen) { dist = Math.max(dist, 9f); camY = 3f; }
        pvDist += (dist - pvDist) * Math.min(1, frameDt * 5);
        pvY += (camY - pvY) * Math.min(1, frameDt * 5);
        previewStage.setView(vp, pvY, pvDist, 32f, 2f);
        previewStage.setCameraX(0);
        RenderUtil.scissor(x * zoom, y * zoom, w * zoom, h * zoom);
        previewStage.render(list, spawn, spawnT, frameDt);
        RenderUtil.endScissor();
        GlStateManager.disableDepth();
        GlStateManager.color(1, 1, 1, 1);
    }

    // middle: header, search, the grid
    private void centrePanel(final float x, float y, final float w, float h, List<Entry> shown, Entry picked, final boolean market) {
        glass(x, y, w, h);
        // back + title
        boolean bo = hit(x + 10, y + 10, 18, 18, new Runnable() { public void run() { setTab(HOME); } });
        float bf = fade("wback", bo);
        RenderUtil.circle(x + 19, y + 19, 9, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.INK, 0x2A), bf));
        Icons.arrowLeft(x + 19, y + 19, Theme.INK_STRONG);
        String title = market ? (cartOnly ? "Your cart" : "Sunmarket") : "Solarium";
        float titleW = Text.draw(title, x + 34, y + 11, 15, Text.DISPLAY, Theme.INK_STRONG);
        float doorX = door(x + w - 12, y + 9, market);
        float sx = x + 34 + titleW + 10, sy = y + 13 + (Text.height(15) - Text.height(7)) / 2f;
        String side = market ? "0 " + Store.currency : "Your locker";
        float sideW = Text.width(side, 7, Text.SEMIBOLD) + (market ? 11 : 0);
        if (sx + sideW < doorX - 8) {
            if (market) { sunCoin(sx + 4.5f, sy + Text.height(7) / 2f); Text.draw(side, sx + 11, sy, 7, Text.SEMIBOLD, Theme.INK_SOFT); }
            else Text.draw(side, sx, sy, 7, Text.SEMIBOLD, Theme.INK_SOFT);
        }

        // search, filter, cart
        float ry = y + 36, rh = 18, right = x + w - 12;
        if (market) {
            String cl = "Cart (" + cart.size() + ")";
            float cwid = Text.width(cl, 7, Text.SEMIBOLD) + 22;
            right -= cwid;
            pill("cart", cl, right, ry, cwid, rh, cartOnly, new Runnable() { public void run() { cartOnly = !cartOnly; gridScroll = 0; } });
            String fl = rarityFilter == 0 ? "Filter" : RARITIES[rarityFilter];
            float fw = Text.width(fl, 7, Text.SEMIBOLD) + 22;
            right -= fw + 5;
            pill("filter", fl, right, ry, fw, rh, rarityFilter > 0, new Runnable() { public void run() { rarityFilter = (rarityFilter + 1) % RARITIES.length; gridScroll = 0; } });
            right -= 5;
        } else {
            String hl = "Hover to try it on";
            right -= Text.width(hl, 6.5f, Text.MEDIUM);
            Text.draw(hl, right, ry + (rh - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
            right -= 10;
        }
        searchField.place(x + 12, ry, right - x - 12, rh);
        searchField.draw();
        if (searchField.text.isEmpty() && !searchField.focused) Icons.search(right - 10, ry + rh / 2f, Theme.INK_FAINT);

        // grid
        final float gx = x + 12, gw = w - 24, gy0 = ry + rh + 8, gy1 = y + h - 8;
        int cols = Math.max(2, (int) ((gw + 6) / (market ? 92 : 86)));
        float cardW = (gw - (cols - 1) * 6) / cols, cardH = Math.min(128, cardW * (market ? 1.22f : 1.14f));
        gridScroll = Math.max(0, Math.min(gridScroll, gridMax));
        float cy = gy0 - gridScroll;
        gridClip = new float[]{gx, gy0, gw, gy1 - gy0};
        RenderUtil.scissor(gx * zoom, gy0 * zoom, gw * zoom, (gy1 - gy0) * zoom);
        // sections by kind, in the order they first appear
        List<String> kinds = new ArrayList<String>();
        for (Entry e : shown) if (!kinds.contains(e.kind)) kinds.add(e.kind);
        if (shown.isEmpty()) {
            Text.centered(cartOnly ? "Nothing in your cart yet" : "Nothing matches", gx + gw / 2f, gy0 + 30, 8, Text.SEMIBOLD, Theme.INK_SOFT);
        }
        if (market && cartOnly && !shown.isEmpty()) {
            int total = 0;
            for (Entry e : shown) total += e.price;
            final int sum = total;
            Text.draw("Total", gx, cy + 4, 7.5f, Text.SEMIBOLD, Theme.INK_SOFT);
            sunCoin(gx + 30, cy + 4 + Text.height(7.5f) / 2f);
            Text.draw(String.valueOf(total), gx + 37, cy + 4, 7.5f, Text.BOLD, Theme.INK_STRONG);
            if (cy + 18 > gy0) button("checkout", "Check out", gx + gw - 70, cy, 70, 16, true, true,
                    new Runnable() { public void run() {
                        List<Entry> all = marketEntries();
                        int n = 0;
                        for (String id : new ArrayList<String>(cart)) { Entry it = find(all, id); if (it != null) { unlock(it); n++; } }
                        cart.clear();
                        cartOnly = false;
                        say(n == 1 ? "1 item is yours. Wear it in the Solarium" : n + " items are yours. Wear them in the Solarium");
                    } });
            cy += 24;
        }
        for (String kind : kinds) {
            int n = 0;
            for (Entry e : shown) if (e.kind.equals(kind)) n++;
            float hw = Text.draw(kindTitle(kind).toUpperCase(), gx, cy, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            Text.draw(String.valueOf(n), gx + hw + 5, cy, 6.5f, Text.BOLD, Theme.INK_FAINT);
            RenderUtil.rect(gx + hw + 14 + Text.width(String.valueOf(n), 6.5f, Text.BOLD), cy + Text.height(6.5f) / 2f, gw, 0.6f, Theme.alpha(Theme.INK, 0x18));
            cy += 12;
            int i = 0;
            for (Entry e : shown) {
                if (!e.kind.equals(kind)) continue;
                float ix = gx + (i % cols) * (cardW + 6), iy = cy + (i / cols) * (cardH + 6);
                if (iy + cardH > gy0 - 4 && iy < gy1 + 4) card(e, ix, iy, cardW, cardH, gy0, gy1, picked != null && picked.id.equals(e.id), market);
                i++;
            }
            cy += ((i + cols - 1) / cols) * (cardH + 6) + 6;
        }
        if (!market && lockerCat == 0) cy = skinRow(gx, cy + 2, gw);
        RenderUtil.endScissor();
        gridMax = Math.max(0, cy + gridScroll - gy1 + 6);
        // scroll bar
        if (gridMax > 0) {
            float vh = gy1 - gy0, bh = Math.max(20, vh * vh / (vh + gridMax));
            float by = gy0 + (vh - bh) * (gridScroll / gridMax);
            RenderUtil.roundedRect(x + w - 6, by, 2.5f, bh, 1.25f, Theme.alpha(Theme.INK, 0x30));
        }
    }

    /** The door to the other half: Solarium in the Sunmarket, Sunmarket in the Solarium. Right edge at {@code right}. */
    private float door(float right, float y, final boolean market) {
        if (com.sunclient.cosmetic.Catalog.SOON) return right;
        String label = market ? "SOLARIUM" : "SUNMARKET", sub = market ? "Wear what you own" : "Find something new";
        float w = Math.max(trackedWidth(label, 7), Text.width(sub, 5.8f, Text.MEDIUM)) + 40, h = 22, x = right - w;
        final String kind = market ? MARKET_KIND[marketCat] : LOCKER_KIND[lockerCat];
        boolean over = hit(x, y, w, h, new Runnable() { public void run() { if (market) goLocker(kind, null); else goMarket(kind); } });
        float f = fade("door", over);
        int a = market ? 0xFF6A5ACD : 0xFFFFC94D, b = market ? 0xFFE0709A : 0xFFFF8E6B;
        RenderUtil.roundedRect(x, y + 1.5f, w, h, h / 2f, 0x40000000);
        RenderUtil.hGradient(x + h / 2f, y - f, w - h, h, a, b);
        RenderUtil.circle(x + h / 2f, y - f + h / 2f, h / 2f, a);
        RenderUtil.circle(x + w - h / 2f, y - f + h / 2f, h / 2f, b);
        // a slow shine runs across it
        float shine = (System.currentTimeMillis() % 3200L) / 3200f;
        if (shine < 0.4f) {
            float sx = x + h / 2f + (w - h) * (shine / 0.4f);
            RenderUtil.hGradient(sx - 8, y - f + 2, 8, h - 4, 0x00FFFFFF, 0x50FFFFFF);
            RenderUtil.hGradient(sx, y - f + 2, 8, h - 4, 0x50FFFFFF, 0x00FFFFFF);
        }
        int ink = market ? 0xFFFFFFFF : 0xFF22150A;
        // icon: a coat hanger shape for the locker, a coin for the shop
        float ix = x + 12, iy = y - f + h / 2f;
        if (market) {
            RenderUtil.circle(ix, iy - 3.5f, 1.6f, ink);
            RenderUtil.triangle(ix, iy - 2, ix - 6, iy + 3.5f, ix + 6, iy + 3.5f, ink);
            RenderUtil.triangle(ix, iy, ix - 3.8f, iy + 2.6f, ix + 3.8f, iy + 2.6f, a);
        } else {
            RenderUtil.circle(ix, iy, 5, 0xFFE8A33D);
            RenderUtil.circle(ix, iy, 3.7f, 0xFFFFE0A0);
            RenderUtil.halfDisc(ix, iy + 0.9f, 2.2f, 0xFFE8A33D);
        }
        drawTracked(label, x + 22, y - f + 3.5f, 7, ink);
        Text.draw(sub, x + 22, y - f + 12.5f, 5.8f, Text.MEDIUM, Theme.alpha(ink, 0xC8));
        Icons.chevronRight(x + w - 9 + f * 1.5f, y - f + h / 2f, ink);
        return x;
    }

    private void pill(String key, String label, float x, float y, float w, float h, boolean on, Runnable action) {
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        boolean day = Theme.isDaybreak();
        RenderUtil.roundedRect(x, y, w, h, h / 2f, on ? (day ? 0xFF24170F : Theme.alpha(Theme.ACCENT, 0xFF))
                : day ? RenderUtil.lerpColor(0xFFFFFFFF, 0xFFF6EDE3, f)
                : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x10), Theme.alpha(Theme.INK, 0x26), f));
        Text.centered(label, x + w / 2f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD, on ? (day ? 0xFFFFF7EE : 0xFFFFFFFF) : Theme.INK);
    }

    private float[] gridClip = new float[4];

    /** Scissor to a box, cut to the scrolled grid's rows (y0..y1). */
    private void clipTo(float x, float y, float w, float h, float y0, float y1) {
        float a = Math.max(y, y0), b = Math.min(y + h, y1);
        RenderUtil.scissor(x * zoom, a * zoom, w * zoom, Math.max(0, b - a) * zoom);
    }

    /** A hit target that only counts inside the scrolled grid (y0..y1). */
    private boolean clippedHit(float x, float y, float w, float h, float y0, float y1, Runnable action) {
        float a = Math.max(y, y0), b = Math.min(y + h, y1);
        if (b <= a) return false;
        return hit(x, a, w, b - a, action);
    }

    private void card(final Entry e, float x, float y, float w, float h, float y0, float y1, boolean picked, final boolean market) {
        final boolean ok = e.disabled == null;
        boolean over = clippedHit(x, y, w, h, y0, y1, new Runnable() { public void run() { if (market) selMarket = e.id; else selLocker = e.id; } });
        if (over) nextHoverId = e.id;
        float f = fade("card" + e.id, over || picked);
        float lift = over ? 1.2f : 0;
        y -= lift;
        if (Theme.isDaybreak()) {
            if (picked) RenderUtil.roundedRect(x - 1.2f, y - 1.2f, w + 2.4f, h + 2.4f, 10.2f, 0xFF24170F);
            RenderUtil.roundedRect(x, y + 2 + f, w, h, 9, Theme.alpha(0x783C14, 0x16 + (int) (0x10 * f)));
            RenderUtil.roundedRect(x, y, w, h, 9, 0xFFFFFFFF);
        } else {
            RenderUtil.roundedRect(x, y + 1.5f, w, h, 8, 0x28000000);
            RenderUtil.roundedRect(x, y, w, h, 8, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x0E), Theme.alpha(Theme.ACCENT, 0x1E), f));
        }
        float artH = h - (market ? 52 : 44);
        // the art box: a piece of the scene (themes draw their own), tinted by rarity in the shop, clipped to the box
        float ax = x + 3, ay = y + 3, aw = w - 6;
        clipTo(ax, ay, aw, artH, y0, y1);
        if (!"theme".equals(e.kind)) {
            Scenery.draw(ax, ay, aw, artH, 0.55f);
            int tint = market ? Store.rarityColor(e.rarity) : Theme.SUN_A;
            RenderUtil.gradient(ax, ay, aw, artH, Theme.alpha(tint, market ? 0x70 : 0x38), Theme.alpha(tint, 0x10));
            RenderUtil.gradient(ax, ay + artH * 0.55f, aw, artH * 0.45f, 0x00000000, 0x70000000);
            RenderUtil.roundedRect(ax + aw / 2f - aw * 0.22f, ay + artH - 6, aw * 0.44f, 4, 2, 0x40000000);
        }
        if (e.art != null) { GlStateManager.pushMatrix(); e.art.draw(ax, ay, aw, artH, over); GlStateManager.popMatrix(); GlStateManager.color(1, 1, 1, 1); }
        if (!ok) RenderUtil.rect(ax, ay, aw, artH, Theme.LIGHT ? 0x90FFFFFF : 0x90101420);
        RenderUtil.outline(ax, ay, aw, artH, 0.6f, 0x30FFFFFF);
        clipTo(gridClip[0], gridClip[1], gridClip[2], gridClip[3], y0, y1);
        // badges
        int off = percentOff(e);
        if (market && off > 0) {
            String bl = off + "% OFF";
            float bw = Text.width(bl, 5.5f, Text.BOLD) + 8;
            RenderUtil.roundedRect(x + 6, y + 6, bw, 10, 5, 0xFFFF6A4D);
            Text.draw(bl, x + 10, y + 6 + (10 - Text.height(5.5f)) / 2f, 5.5f, Text.BOLD, 0xFFFFFFFF);
        }
        if (e.equipped && !market) {
            RenderUtil.circle(x + w - 11, y + 11, 5.5f, Theme.ACCENT);
            Icons.check(x + w - 11, y + 11, 0xFFFFFFFF);
        }
        if (picked) RenderUtil.roundedOutline(x, y, w, h, 8, 1.2f, Theme.ACCENT);
        // name and the line under it
        float ty = y + 3 + artH + 5;
        Text.draw(Text.trim(e.name, w - 12, 7.5f, Text.SEMIBOLD), x + 7, ty, 7.5f, Text.SEMIBOLD, ok ? Theme.INK_STRONG : Theme.INK_FAINT);
        ty += 10;
        if (market) {
            if (e.owned) Text.draw("Owned", x + 7, ty, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            else price(e, x + 7, ty, 7);
            if (e.parts > 1) Text.right(e.parts + " bundled", x + w - 7, ty + 1, 5.8f, Text.MEDIUM, Theme.INK_SOFT);
            // + Add to cart
            final boolean inCart = cart.contains(e.id);
            float by = y + h - 17, bw = w - 12;
            boolean bo = !e.owned && clippedHit(x + 6, by, bw, 12, y0, y1, new Runnable() { public void run() {
                if (inCart) cart.remove(e.id); else { cart.add(e.id); say(e.name + " is in your cart"); }
            } });
            float bf = fade("cartbtn" + e.id, bo);
            RenderUtil.roundedRect(x + 6, by, bw, 12, 6, inCart ? Theme.alpha(Theme.ACCENT, 0xFF)
                    : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.INK, 0x2C), bf));
            String bl = e.owned ? "Owned" : inCart ? "In cart  ✓" : "+  Add to cart";
            Text.centered(bl, x + w / 2f, by + (12 - Text.height(6.2f)) / 2f, 6.2f, Text.SEMIBOLD, inCart ? 0xFFFFFFFF : Theme.INK);
        } else {
            Text.draw(Text.trim(ok ? e.sub : e.disabled, w - 14, 5.8f, Text.MEDIUM), x + 7, ty, 5.8f, Text.MEDIUM, ok ? Theme.INK_SOFT : Theme.DANGER);
            // equip right on the card
            float by = y + h - 15, bw = w - 12;
            boolean can = ok && !e.equipped && e.equip != null;
            boolean bo = can && clippedHit(x + 6, by, bw, 11, y0, y1, new Runnable() { public void run() { e.equip.run(); selLocker = e.id; } });
            float bf = fade("eqbtn" + e.id, bo);
            RenderUtil.roundedRect(x + 6, by, bw, 11, 5.5f, e.equipped ? Theme.alpha(Theme.ACCENT, 0x30)
                    : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.ACCENT, 0xFF), bf));
            String bl = e.equipped ? e.done : ok ? "Equip" : "Locked";
            Text.centered(bl, x + w / 2f, by + (11 - Text.height(6)) / 2f, 6, Text.SEMIBOLD,
                    e.equipped ? Theme.alpha(Theme.ACCENT, 0xFF) : bf > 0.5f ? 0xFFFFFFFF : ok ? Theme.INK : Theme.INK_FAINT);
        }
    }

    /** Skin tab extra: wear another account's skin by name. Returns the y under it. */
    private float skinRow(float x, float y, float w) {
        Text.draw("Wear another account's skin", x, y, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        y += 12;
        skinField.place(x, y, w - 60, 18);
        skinField.draw();
        button("wear", "Wear", x + w - 54, y, 54, 18, true, true, new Runnable() { public void run() { wearAccount(skinField.text); } });
        y += 26;
        for (String l : Text.wrap("Type a Minecraft name to preview it on the left, then Wear. Only Sun Client players see your Sun Client skin.", w, 6.5f, Text.REGULAR)) {
            Text.draw(l, x, y, 6.5f, Text.REGULAR, Theme.INK_SOFT); y += 8.5f;
        }
        return y + 6;
    }

    // right: browse + play
    private void rightPanel(float x, float y, float w, float h, int[] counts, final boolean market) {
        String[] cats = market ? MARKET_CATS : LOCKER_CATS;
        float rowH = 15, playH = 74;
        float bh = 30 + cats.length * (rowH + 1) + 6;
        boolean play = bh + 8 + playH <= h;
        if (!play) {
            bh = h;
            // many categories: shrink the rows until they all fit
            rowH = Math.max(9.5f, Math.min(15, (h - 36) / cats.length - 1));
        }
        float ts = rowH < 12.5f ? 6.2f : 7;
        glass(x, y, w, bh);
        Text.draw("BROWSE", x + 12, y + 12, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        float ry = y + 26;
        int cur = market ? (cartOnly ? -1 : marketCat) : lockerCat;
        for (int i = 0; i < cats.length && ry + rowH <= y + bh - 4; i++) {
            final int idx = i;
            boolean over = hit(x + 6, ry, w - 12, rowH, new Runnable() { public void run() {
                if (market) { marketCat = idx; cartOnly = false; } else lockerCat = idx;
                gridScroll = 0;
            } });
            float f = fade("browse" + i, over);
            boolean on = i == cur;
            if (on) {
                RenderUtil.roundedRect(x + 6, ry, w - 12, rowH, 5, Theme.alpha(Theme.ACCENT, 0x2C));
                RenderUtil.roundedRect(x + 6, ry + 3, 2, rowH - 6, 1, Theme.alpha(Theme.ACCENT, 0xFF));
            } else if (f > 0.01f) RenderUtil.roundedRect(x + 6, ry, w - 12, rowH, 5, Theme.alpha(Theme.INK, (int) (0x12 * f)));
            float ty = ry + (rowH - Text.height(ts)) / 2f;
            Text.draw(cats[i], x + 14, ty, ts, on ? Text.SEMIBOLD : Text.MEDIUM, on ? Theme.INK_STRONG : Theme.INK);
            Text.right(String.valueOf(counts[i]), x + w - 13, ty, ts - 0.5f, Text.SEMIBOLD, on ? Theme.alpha(Theme.ACCENT, 0xFF) : Theme.INK_FAINT);
            ry += rowH + 1;
        }
        if (!play) return;
        float py = y + h - playH;
        glass(x, py, w, playH);
        Text.draw("PLAY", x + 12, py + 10, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        String[] modes = {"LONER", "ARENA"};
        float sx = x + 10, sw = w - 20, sy = py + 22;
        RenderUtil.roundedRect(sx, sy, sw, 16, 8, Theme.alpha(Theme.INK, 0x14));
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            float hx = sx + i * sw / 2f;
            boolean over = hit(hx, sy, sw / 2f, 16, new Runnable() { public void run() { mode = idx; } });
            boolean on = mode == i;
            if (on) RenderUtil.roundedRect(hx + 2, sy + 2, sw / 2f - 4, 12, 6, Theme.LIGHT ? 0xFF1A140E : 0xF2FFFFFF);
            drawTracked(modes[i], hx + sw / 4f - trackedWidth(modes[i], 6.2f) / 2f, sy + (16 - Text.height(6.2f)) / 2f, 6.2f,
                    on ? (Theme.LIGHT ? 0xFFFFFFFF : 0xFF1A140E) : over ? Theme.INK_STRONG : Theme.INK_SOFT);
        }
        float bx = sx, by = sy + 22, bw = sw, bhh = 24;
        boolean over = hit(bx, by, bw, bhh, new Runnable() {
            public void run() { mc.displayGuiScreen(mode == 0 ? new GuiSelectWorld(SunMainMenu.this) : new GuiMultiplayer(SunMainMenu.this)); } });
        float f = fade("wplay", over);
        dayPlay(bx, by, bw, bhh, 8.5f, f);
    }

    private void itemIcon(net.minecraft.item.Item item, float x, float y, float scale) {
        if (item == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 200);
        GlStateManager.scale(scale, scale, 1);
        net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(new net.minecraft.item.ItemStack(item), 0, 0);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GlStateManager.disableDepth();
    }

    // ------------------------------------------------------------------ SOLSTICE PASS

    private List<Entry> passFree, passPremium;

    private static boolean allOwned(List<Entry> l) {
        for (Entry e : l) for (String k : e.unlocks) {
            com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(k);
            if (c != null && !com.sunclient.cosmetic.Catalog.owned(c)) return false;
        }
        return true;
    }

    /** The Solstice Pass and the Sunmarket until cosmetics open. */
    private void soonPage(String eyebrow, String title, String text) {
        float[] c = panel(16, 40, width - 32, height - 56, eyebrow, title);
        Text.draw("Coming soon", c[0], c[1] + 2, 11, Text.SEMIBOLD, Theme.INK_STRONG);
        float y = c[1] + 20;
        for (String l : Text.wrap(text, Math.min(300, c[2]), 8, Text.REGULAR)) {
            Text.draw(l, c[0], y, 8, Text.REGULAR, Theme.INK_SOFT);
            y += 11.5f;
        }
    }

    private void pass() {
        if (com.sunclient.cosmetic.Catalog.SOON) {
            soonPage("SOLSTICE PASS", "Solstice Pass", "Levels and rewards arrive in a later update, together with capes, wings and pets.");
            return;
        }
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        float[] c = panel(x, y, w, h, "SOLSTICE PASS", Store.season);
        float cx = c[0], cy = c[1], cw = c[2];
        if (passFree == null) {
            passFree = new ArrayList<Entry>(); passPremium = new ArrayList<Entry>();
            for (Store.Item it : Store.free()) { Entry e = entry(it); e.price = it.tier; passFree.add(e); }
            for (Store.Item it : Store.premium()) { Entry e = entry(it); e.price = it.tier; passPremium.add(e); }
        }
        // level + unlock
        boolean all = allOwned(passPremium) && allOwned(passFree);
        Text.draw(all ? "Every reward is yours" : "Level 0 / 30  ·  play to earn stars (coming soon)", cx, cy - 2, 7, Text.MEDIUM, Theme.INK_SOFT);
        RenderUtil.roundedRect(cx, cy + 9, 160, 4, 2, Theme.alpha(Theme.INK, 0x18));
        if (all) RenderUtil.roundedRect(cx, cy + 9, 160, 4, 2, Theme.alpha(Theme.ACCENT, 0xFF));
        if (!all) button("unlock", "Unlock Premium  ·  " + Store.passPrice + " " + Store.currency, cx + cw - 150, cy - 6, 150, 18, true, true,
                new Runnable() { public void run() { say("The Solstice Pass opens with the Sun Client servers"); } });
        float top = cy + 22, rowH = Math.max(66, Math.min(124, (y + h - 22 - top - 20) / 2f)), tileW = Math.max(54, Math.min(84, rowH * 0.74f)), gap = 6;
        float viewW = cw - 46, maxScroll = Math.max(0, 30 * (tileW + gap) + 24 - viewW);
        passScroll = Math.max(0, Math.min(passScroll, maxScroll));
        Text.draw("FREE", cx, top + rowH / 2f - 4, 7, Text.BOLD, Theme.INK);
        Text.draw("PREMIUM", cx, top + rowH + 20 + rowH / 2f - 4, 7, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        float lx = cx + 46;
        RenderUtil.scissor(lx * zoom, 0, viewW * zoom, height * zoom);
        Entry[] free = new Entry[31], prem = new Entry[31];
        for (Entry e : passFree) free[e.price] = e;
        for (Entry e : passPremium) prem[e.price] = e;
        for (int t = 1; t <= 30; t++) {
            float tx = lx + (t - 1) * (tileW + gap) - passScroll + (t == 30 ? 4 : 0);
            float tw = t == 30 ? tileW + 18 : tileW;
            if (tx > lx + viewW || tx + tw < lx) continue;
            tile(tx, top, tw, rowH, t, free[t], false, lx, viewW);
            Text.centered(String.valueOf(t), tx + tw / 2f, top + rowH + 5, 7, Text.BOLD, t % 10 == 0 ? Theme.alpha(Theme.ACCENT, 0xFF) : Theme.INK_SOFT);
            tile(tx, top + rowH + 20, tw, rowH, t, prem[t], true, lx, viewW);
        }
        RenderUtil.endScissor();
        // scroll arrows
        if (passScroll > 0) button("pl", "<", lx - 2, top + rowH + 2, 16, 16, false, true, new Runnable() { public void run() { passScroll -= 240; } });
        if (passScroll < maxScroll) button("pr", ">", lx + viewW - 14, top + rowH + 2, 16, 16, false, true, new Runnable() { public void run() { passScroll += 240; } });
        Text.draw("Season 1 is just the start: 30 tiers now, new rewards every season.", cx, y + h - 14, 6.5f, Text.REGULAR, Theme.INK_SOFT);
    }

    private void tile(float x, float y, float w, float h, int tier, final Entry e, boolean premium, float clipL, float clipW) {
        int metal = tier == 10 ? 0xFFB87333 : tier == 20 ? 0xFFC0C6CF : tier == 30 ? 0xFFFFC83A : 0;
        if (!premium) metal = 0;
        if (e == null) {
            RenderUtil.roundedRect(x, y, w, h, 6, Theme.alpha(Theme.INK, 0x0A));
            RenderUtil.outline(x + 0.5f, y + 0.5f, w - 1, h - 1, 0.6f, Theme.alpha(Theme.INK, 0x22));
            return;
        }
        boolean over = hit(x, y, w, h, new Runnable() { public void run() {} });
        if (metal != 0) {
            int light = RenderUtil.lerpColor(metal, 0xFFFFFFFF, 0.35f), dark = RenderUtil.lerpColor(metal, 0xFF000000, 0.35f);
            if (tier == 30) for (int i = 3; i >= 1; i--) RenderUtil.roundedRect(x - i * 1.5f, y - i * 1.5f, w + i * 3, h + i * 3, 7 + i, Theme.alpha(0xFFC83A, 0x22 / i));
            RenderUtil.gradient(x, y, w, h, light, dark);
            RenderUtil.cornerMasks(x, y, w, h, 6, Theme.isDaybreak() ? 0xFFFFF7EE : Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        } else {
            RenderUtil.roundedRect(x, y, w, h, 6, premium ? Theme.alpha(Theme.ACCENT, 0x2A) : Theme.alpha(Theme.INK, 0x16));
        }
        // the reward itself on a piece of the scene, clipped to its box and to the scrolling strip
        float head = metal != 0 ? 11 : 3, ax = x + 3, ay = y + head, aw = w - 6, ah = h - head - 21;
        float l = Math.max(ax, clipL), r = Math.min(ax + aw, clipL + clipW);
        if (r > l) {
            RenderUtil.scissor(l * zoom, ay * zoom, (r - l) * zoom, ah * zoom);
            int tint = metal != 0 ? metal : premium ? Theme.ACCENT : Theme.SUN_A;
            Scenery.draw(ax, ay, aw, ah, 0.55f);
            RenderUtil.gradient(ax, ay, aw, ah, Theme.alpha(tint, 0x70), Theme.alpha(tint, 0x18));
            RenderUtil.gradient(ax, ay + ah * 0.55f, aw, ah * 0.45f, 0x00000000, 0x70000000);
            GlStateManager.pushMatrix(); e.art.draw(ax, ay, aw, ah, over); GlStateManager.popMatrix(); GlStateManager.color(1, 1, 1, 1);
            RenderUtil.outline(ax, ay, aw, ah, 0.6f, 0x30FFFFFF);
        }
        RenderUtil.scissor(clipL * zoom, 0, clipW * zoom, height * zoom);
        int ink = metal != 0 ? 0xFF1A140E : Theme.INK_STRONG;
        List<String> lines = Text.wrap(e.name, w - 6, 5.8f, Text.SEMIBOLD);
        int n = Math.min(2, lines.size());
        for (int i = 0; i < n; i++) Text.centered(lines.get(i), x + w / 2f, y + h - 18 + (n == 1 ? 3.5f : 0) + i * 7.5f, 5.8f, Text.SEMIBOLD, ink);
        if (metal != 0) Text.centered(tier == 30 ? "GRAND PRIZE" : tier == 20 ? "SILVER" : "BRONZE", x + w / 2f, y + 3.5f, 5, Text.BOLD, 0xFF2A1E12);
        boolean mine = true;
        for (String k : e.unlocks) { com.sunclient.cosmetic.Cosmetic cs = com.sunclient.cosmetic.Catalog.get(k); if (cs != null && !com.sunclient.cosmetic.Catalog.owned(cs)) mine = false; }
        if (mine) { RenderUtil.circle(x + w - 9, ay + 6, 4.5f, Theme.alpha(Theme.ACCENT, 0xFF)); Icons.check(x + w - 9, ay + 6, 0xFFFFFFFF); }
        if (over) tooltip(e.name + "  ·  " + e.about, x + w / 2f - 10, y + h + 4, false);
    }

    /** A little glyph per reward kind. */
    private void kindIcon(String kind, float cx, float cy, int c) {
        if ("cape".equals(kind)) { RenderUtil.roundedRect(cx - 5, cy - 7, 10, 13, 1.5f, c); RenderUtil.rect(cx - 6, cy - 8, 12, 2, c); }
        else if ("emote".equals(kind)) { RenderUtil.circle(cx, cy - 4, 3, c); RenderUtil.rect(cx - 1, cy - 1, 2, 7, c); RenderUtil.rect(cx - 5, cy - 3, 3, 1.5f, c); RenderUtil.rect(cx + 2, cy - 6, 3, 1.5f, c); }
        else if ("pose".equals(kind)) { RenderUtil.circle(cx, cy - 5, 2.6f, c); RenderUtil.rect(cx - 2, cy - 2, 4, 6, c); RenderUtil.rect(cx - 3, cy + 4, 6, 2, c); }
        else if ("currency".equals(kind)) { RenderUtil.circle(cx, cy, 6, c); RenderUtil.circle(cx, cy, 3.5f, 0x40FFFFFF); }
        else if ("spawn".equals(kind) || "grand".equals(kind)) { RenderUtil.halfDisc(cx, cy + 3, 7, c); RenderUtil.rect(cx - 8, cy + 3, 16, 1.5f, c); }
        else if ("crosshair".equals(kind)) { RenderUtil.rect(cx - 6, cy - 0.75f, 12, 1.5f, c); RenderUtil.rect(cx - 0.75f, cy - 6, 1.5f, 12, c); }
        else { RenderUtil.roundedRect(cx - 5, cy - 6, 10, 12, 2, c); }
    }

    private void sunCoin(float cx, float cy) {
        RenderUtil.circle(cx, cy, 4.5f, 0xFFE8A33D);
        RenderUtil.circle(cx, cy, 3.3f, 0xFFFFD27A);
        RenderUtil.halfDisc(cx, cy + 0.8f, 2f, 0xFFE8A33D);
    }

    // ------------------------------------------------------------------ CONSTELLATIONS (friends)

    private void friends() {
        final ClientSettings s = ClientSettings.get();
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        if (online()) { netFriends(x, y, w, h); return; }
        float[] c = panel(x, y, w, h, "FRIENDS", "Friends");
        signInCard(c[0], c[1], Math.min(320, c[2]));
    }

    /** Shown instead of friends and parties until you're signed in to Sun Client. */
    private void signInCard(float cx, float cy, float cw) {
        if (com.sunclient.net.SunNet.SOON) {
            Text.draw("Coming soon", cx, cy, 9, Text.SEMIBOLD, Theme.INK_STRONG);
            float sy = cy + 16;
            for (String l : Text.wrap("Friends, parties and invites arrive in a later update.", cw, 7, Text.REGULAR)) {
                Text.draw(l, cx, sy, 7, Text.REGULAR, Theme.INK_SOFT);
                sy += 9.5f;
            }
            return;
        }
        Text.draw("Sign in to party up", cx, cy, 9, Text.SEMIBOLD, Theme.INK_STRONG);
        float ly = cy + 16;
        for (String l : Text.wrap("Parties and friends are for Sun Client accounts. Open the launcher, go to Friends and continue "
                + "with your Microsoft account. Add people by their Minecraft name, Sun Client username or Sun ID.", cw, 7, Text.REGULAR)) {
            Text.draw(l, cx, ly, 7, Text.REGULAR, Theme.INK_SOFT);
            ly += 9.5f;
        }
        Text.draw(signInHint(), cx, ly + 6, 7, Text.MEDIUM, Theme.alpha(Theme.ACCENT, 0xFF));
    }

    private void head(String skin, float x, float y, float size) {
        Skins.Entry e = Skins.get(skin);
        mc.getTextureManager().bindTexture(e.texture);
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        Gui.drawScaledCustomSizeModalRect((int) x, (int) y, 8, 8, 8, 8, (int) size, (int) size, 64, 64);
        Gui.drawScaledCustomSizeModalRect((int) x, (int) y, 40, 8, 8, 8, (int) size, (int) size, 64, 64);
    }

    // ------------------------------------------------------------------ party panel

    private void partyPanel() {
        if (online()) { netPartyPanel(); return; }
        float w = 280, h = 120, x = (width - w) / 2f, y = (height - h) / 2f + 10;
        hit(0, 0, width, height, new Runnable() { public void run() {} });          // modal
        RenderUtil.rect(0, 0, width, height, 0x60000000);
        float[] c = panel(x, y, w, h, "PARTY UP", "Your party");
        button("pclose", "Done", x + w - 54, y + 12, 42, 16, false, true, new Runnable() { public void run() { partyOpen = false; } });
        signInCard(c[0], c[1], c[2]);
    }

    // ------------------------------------------------------------------ SunNet (signed in with a Sun Client account)

    private static com.sunclient.net.SunNet net() { return com.sunclient.net.SunNet.current(); }

    /** Signed in, connected and with a Sun Client username: party and friends come from SunNet. */
    private static boolean online() {
        com.sunclient.net.SunNet n = net();
        return n != null && n.signedIn() && n.live() && !n.sunName().isEmpty();
    }

    private final java.util.Map<String, String> uidOfName = new java.util.HashMap<String, String>();

    /** The other people in your party, as lobby members (SunNet when signed in, Sun codes otherwise). */
    private List<Member> party() {
        if (!online()) return new ArrayList<Member>();
        List<Member> out = new ArrayList<Member>();
        com.sunclient.net.SunNet.Party p = net().party();
        for (com.sunclient.net.SunNet.Person m : p.members) {
            if (m.uid.equals(net().uid())) continue;
            Member x = new Member(m.sunName);
            x.skin = !m.skin.isEmpty() ? m.skin : m.mcName;
            x.cape = m.cape; x.pose = m.pose; x.leader = m.uid.equals(p.leader);
            uidOfName.put(m.sunName, m.uid);
            out.add(x);
        }
        return out;
    }

    private boolean youLead() { return online() ? net().isLeader() : ClientSettings.get().youLead; }

    /** A SunNet action off the render thread; the result shows as a toast. */
    private void act(final String doing, final NetAction a) {
        say(doing);
        new Thread(new Runnable() { public void run() {
            try { String m = a.run(); if (m != null) say(m); } catch (Exception e) { say(e.getMessage() == null ? "Something went wrong" : e.getMessage()); }
        } }, "sunnet-action").start();
    }

    private interface NetAction { String run() throws Exception; }

    private int memberMenu = -1;

    private void netPartyPanel() {
        final com.sunclient.net.SunNet n = net();
        final com.sunclient.net.SunNet.Party p = n.party();
        float w = 280, h = 214, x = (width - w) / 2f, y = (height - h) / 2f + 10;
        hit(0, 0, width, height, new Runnable() { public void run() { memberMenu = -1; } });
        RenderUtil.rect(0, 0, width, height, 0x60000000);
        float[] c = panel(x, y, w, h, "PARTY UP", "Your party  " + p.members.size() + "/" + com.sunclient.net.SunNet.PARTY_MAX);
        float cx = c[0], cy = c[1], cw = c[2];
        button("pclose", "Done", x + w - 54, y + 12, 42, 16, false, true, new Runnable() { public void run() { partyOpen = false; memberMenu = -1; } });
        for (int i = 0; i < p.members.size(); i++) {
            final com.sunclient.net.SunNet.Person m = p.members.get(i);
            final int idx = i;
            float ry = cy + i * 24;
            boolean mine = m.uid.equals(n.uid());
            boolean over = hit(cx, ry, cw, 20, new Runnable() { public void run() { memberMenu = memberMenu == idx ? -1 : idx; } });
            RenderUtil.roundedRect(cx, ry, cw, 20, 6, Theme.alpha(Theme.INK, over ? 0x1C : 0x0E));
            head(!m.skin.isEmpty() ? m.skin : m.mcName.isEmpty() ? "Steve" : m.mcName, cx + 4, ry + 3, 14);
            float tx = cx + 24;
            if (m.uid.equals(p.leader)) { crown(tx + 3, ry + 10); tx += 10; }
            Text.draw(m.sunName + (mine ? "  (you)" : ""), tx, ry + (20 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            RenderUtil.circle(cx + cw - 10, ry + 10, 2.6f, "online".equals(m.state) ? 0xFF34C759 : "idle".equals(m.state) ? 0xFFFFC83A : "dnd".equals(m.state) ? 0xFFFF453A : 0xFF8A8F9C);
        }
        float ay = cy + 24 * 4 + 4;
        if (p.members.size() < com.sunclient.net.SunNet.PARTY_MAX) {
            partyField.place(cx, ay, cw - 56, 18);
            partyField.draw();
            button("padd", "Invite", cx + cw - 50, ay, 50, 18, true, true, new Runnable() { public void run() {
                addToParty(partyField.text); } });
            Text.draw("Invite by Sun Client username or Sun ID. Click a member for options.", cx, ay + 22, 6.5f, Text.REGULAR, Theme.INK_SOFT);
        } else Text.draw("Party full.", cx, ay + 4, 7, Text.MEDIUM, Theme.INK_SOFT);
        if (!p.id.isEmpty()) button("pleave", "Leave", x + 14, y + h - 22, 44, 14, false, true, new Runnable() { public void run() {
            act("Leaving…", new NetAction() { public String run() throws Exception { n.leaveParty(); return "You left the party"; } }); } });
        // the options of the member you clicked
        if (memberMenu >= 0 && memberMenu < p.members.size()) {
            final com.sunclient.net.SunNet.Person m = p.members.get(memberMenu);
            boolean iLead = n.uid().equals(p.leader), mine = m.uid.equals(n.uid());
            float mx0 = x + w + 6, my0 = cy + memberMenu * 24, mw = 150;
            float mh = 96 + (iLead && !mine ? 36 : 0);
            RenderUtil.roundedRect(mx0, my0, mw, mh, 8, Theme.LIGHT ? 0xF2FBF7F2 : 0xF2141A33);
            Text.draw(m.sunName, mx0 + 10, my0 + 8, 8.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(m.statusText(), mx0 + 10, my0 + 20, 6, Text.REGULAR, Theme.INK_SOFT);
            Text.draw("Minecraft: " + (m.mcName.isEmpty() ? "?" : m.mcName), mx0 + 10, my0 + 32, 6.5f, Text.MEDIUM, Theme.INK);
            Text.draw("Cape: " + Looks.capeName(m.cape) + "  ·  " + Looks.Pose.of(m.pose).title, mx0 + 10, my0 + 42, 6, Text.REGULAR, Theme.INK_SOFT);
            Text.draw("Skin: " + (m.skin.isEmpty() ? "their own" : m.skin), mx0 + 10, my0 + 51, 6, Text.REGULAR, Theme.INK_SOFT);
            // little 3D preview of their look
            PlayerPreview.drawLook(mx0 + mw - 22, my0 + 62, 46, -18, Looks.Pose.of(m.pose), m.cape, null, 0, !m.skin.isEmpty() ? m.skin : m.mcName.isEmpty() ? "Steve" : m.mcName);
            float by = my0 + 68;
            if (iLead && !mine) {
                button("mpromote", "Promote to leader", mx0 + 8, by, mw - 16, 15, true, true, new Runnable() { public void run() {
                    memberMenu = -1;
                    act("Promoting…", new NetAction() { public String run() throws Exception { n.promote(m.uid); return m.sunName + " leads the party now (you're a member)"; } }); } });
                button("mkick", "Remove from party", mx0 + 8, by + 18, mw - 16, 15, false, true, new Runnable() { public void run() {
                    memberMenu = -1;
                    act("Removing…", new NetAction() { public String run() throws Exception { n.kick(m.uid); return m.sunName + " was removed"; } }); } });
                by += 36;
            }
            button("mclose", "Close", mx0 + 8, by, mw - 16, 15, false, true, new Runnable() { public void run() { memberMenu = -1; } });
        }
    }

    private void netFriends(float x, float y, float w, float h) {
        final com.sunclient.net.SunNet n = net();
        float[] c = panel(x, y, w, h, "FRIENDS", "Friends");
        float cx = c[0], cy = c[1], cw = c[2];
        final String st = n.status();
        String[] ids = {"online", "idle", "dnd", "offline"}, names = {"Online", "Idle", "Do not disturb", "Appear offline"};
        Text.draw("You: " + n.sunName(), cx, cy, 8, Text.SEMIBOLD, Theme.INK_STRONG);
        final String myId = n.sunId();
        float idx = cx + Text.width("You: " + n.sunName(), 8, Text.SEMIBOLD) + 8;
        String idLabel = System.currentTimeMillis() < idCopiedUntil ? "Copied!" : "ID " + myId;
        if (!myId.isEmpty()) {
            boolean over = hit(idx, cy - 3, Text.width(idLabel, 6.5f, Text.SEMIBOLD) + 14, 14, new Runnable() { public void run() {
                setClipboardString(myId); idCopiedUntil = System.currentTimeMillis() + 1500; say("Copied your Sun ID " + myId); } });
            RenderUtil.roundedRect(idx, cy - 3, Text.width(idLabel, 6.5f, Text.SEMIBOLD) + 14, 14, 7, Theme.alpha(Theme.INK, over ? 0x22 : 0x10));
            Text.draw(idLabel, idx + 7, cy - 3 + (14 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, Theme.INK);
            if (over) tooltip("Click to copy. Friends can add you by it.", idx, cy + 14, false);
            idx += Text.width(idLabel, 6.5f, Text.SEMIBOLD) + 20;
        }
        float sx = Math.max(cx + 110, idx);
        for (int i = 0; i < 4; i++) {
            final String id = ids[i], nm = names[i];
            float bw = Text.width(nm, 6.5f, Text.SEMIBOLD) + 14;
            boolean on = id.equals(st);
            boolean over = hit(sx, cy - 3, bw, 14, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.setStatus(id); return "You're " + nm.toLowerCase(); } }); } });
            RenderUtil.roundedRect(sx, cy - 3, bw, 14, 7, on ? Theme.ACCENT : Theme.alpha(Theme.INK, over ? 0x22 : 0x10));
            Text.centered(nm, sx + bw / 2f, cy - 3 + (14 - Text.height(6.5f)) / 2f, 6.5f, Text.SEMIBOLD, on ? 0xFFFFFFFF : Theme.INK);
            sx += bw + 4;
        }
        cy += 18;
        friendField.place(cx, cy, Math.min(220, cw - 60), 18);
        friendField.draw();
        button("addf", "Add", cx + Math.min(220, cw - 60) + 6, cy, 44, 18, true, true, new Runnable() { public void run() {
            addFriend(friendField.text); } });
        cy += 26;
        for (final com.sunclient.net.SunNet.Request q : n.requests()) {
            RenderUtil.roundedRect(cx, cy, cw, 22, 6, Theme.alpha(Theme.ACCENT, 0x18));
            Text.draw(q.name + " wants to be friends", cx + 8, cy + (22 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            button("acc" + q.uid, "Accept", cx + cw - 104, cy + 3, 52, 16, true, true, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.acceptRequest(q.uid); return "You're friends with " + q.name; } }); } });
            button("dec" + q.uid, "Decline", cx + cw - 48, cy + 3, 46, 16, false, true, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.declineRequest(q.uid); return null; } }); } });
            cy += 26;
        }
        for (final com.sunclient.net.SunNet.Invite iv : n.invites()) {
            RenderUtil.roundedRect(cx, cy, cw, 22, 6, Theme.alpha(Theme.SUN_A, 0x26));
            Text.draw(iv.fromName + " invited you to their party", cx + 8, cy + (22 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            button("join" + iv.party, "Join", cx + cw - 104, cy + 3, 52, 16, true, true, new Runnable() { public void run() {
                act("Joining…", new NetAction() { public String run() throws Exception { n.acceptInvite(iv.party); return "You joined " + iv.fromName + "'s party"; } }); } });
            button("nojoin" + iv.party, "Decline", cx + cw - 48, cy + 3, 46, 16, false, true, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.declineInvite(iv.party); return null; } }); } });
            cy += 26;
        }
        List<com.sunclient.net.SunNet.Person> fs = n.friends();
        if (fs.isEmpty()) Text.draw("No friends yet. Add someone by their Sun Client username or Sun ID.", cx, cy + 4, 7, Text.REGULAR, Theme.INK_SOFT);
        for (int i = 0; i < fs.size(); i++) {
            final com.sunclient.net.SunNet.Person f = fs.get(i);
            float ry = cy + i * 30;
            if (ry > y + h - 34) break;
            RenderUtil.roundedRect(cx, ry, cw, 26, 6, Theme.alpha(Theme.INK, 0x0E));
            head(!f.skin.isEmpty() ? f.skin : f.mcName.isEmpty() ? "Steve" : f.mcName, cx + 5, ry + 5, 16);
            RenderUtil.circle(cx + 20, ry + 20, 3, "online".equals(f.state) ? 0xFF34C759 : "idle".equals(f.state) ? 0xFFFFC83A : "dnd".equals(f.state) ? 0xFFFF453A : 0xFF8A8F9C);
            Text.draw(f.sunName, cx + 27, ry + 4, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw(f.statusText() + (f.mcName.isEmpty() ? "" : "  ·  Minecraft: " + f.mcName), cx + 27, ry + 14, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            button("inv" + f.uid, "Party up", cx + cw - 112, ry + 5, 58, 16, true, true, new Runnable() { public void run() {
                act("Inviting…", new NetAction() { public String run() throws Exception { n.invite(f.uid); return "Invited " + f.sunName; } }); } });
            button("rmf" + f.uid, "Remove", cx + cw - 50, ry + 5, 46, 16, false, true, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.removeFriend(f.uid); return f.sunName + " removed"; } }); } });
        }
    }

    // ------------------------------------------------------------------ brand bits

    /** The Sun Client mark: the sun half risen over the horizon, with its reflection. */
    private static void drawMark(float x, float y, float s) {
        float cx = x + s / 2f, hy = y + s * 0.6f, r = s * 0.3f;
        RenderUtil.halfDisc(cx, hy, r, Theme.SUN_B);
        RenderUtil.halfDisc(cx, hy - r * 0.06f, r * 0.88f, RenderUtil.lerpColor(Theme.SUN_B, Theme.SUN_A, 0.6f));
        RenderUtil.roundedRect(x + s * 0.06f, hy + s * 0.02f, s * 0.88f, s * 0.08f, s * 0.04f, 0xFFFFFFFF);
        RenderUtil.roundedRect(x + s * 0.25f, hy + s * 0.17f, s * 0.5f, s * 0.06f, s * 0.03f, 0x99FFFFFF);
        RenderUtil.roundedRect(x + s * 0.37f, hy + s * 0.29f, s * 0.26f, s * 0.055f, s * 0.03f, 0x55FFFFFF);
    }

    private static String tabFace() { return ClientSettings.get().sharpText ? Text.DISPLAY : Text.BOLD; }

    private static float trackedWidth(String s, float size) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += Text.width(String.valueOf(s.charAt(i)), size, tabFace()) + size * 0.16f;
        return w - size * 0.16f;
    }

    private static void drawTracked(String s, float x, float y, float size, int color) {
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            Text.draw(ch, x, y, size, tabFace(), color);
            x += Text.width(ch, size, tabFace()) + size * 0.16f;
        }
    }

    // ------------------------------------------------------------------ a small text field in the Sun Client style

    private static final class Field {
        final String placeholder;
        String text = "";
        boolean focused, visible;
        int blink;
        float x, y, w, h;

        boolean spaces;

        Field(String placeholder) { this.placeholder = placeholder; }

        Field spaces() { spaces = true; return this; }

        void place(float x, float y, float w, float h) { this.x = x; this.y = y; this.w = w; this.h = h; visible = true; }

        boolean contains(int mx, int my) { return mx >= x && mx < x + w && my >= y && my < y + h; }

        void type(char c, int key) {
            if (key == Keyboard.KEY_BACK) { if (!text.isEmpty()) text = text.substring(0, text.length() - 1); return; }
            if (GuiScreen.isKeyComboCtrlV(key)) { text = (text + GuiScreen.getClipboardString().trim()); if (text.length() > 120) text = text.substring(0, 120); return; }
            if (GuiScreen.isKeyComboCtrlA(key)) { text = ""; return; }
            if ((Character.isLetterOrDigit(c) || c == '_' || c == '-' || (spaces && c == ' ')) && text.length() < 120) text += c;
        }

        void draw() {
            RenderUtil.roundedRect(x, y, w, h, 6, Theme.alpha(Theme.INK, focused ? 0x1C : 0x10));
            if (focused) RenderUtil.outline(x, y, w, h, 0.8f, Theme.alpha(Theme.ACCENT, 0xFF));
            boolean empty = text.isEmpty();
            String shown = empty ? placeholder : Text.trim(text, w - 16, 7.5f, Text.MEDIUM);
            float ty = y + (h - Text.height(7.5f)) / 2f;
            float tw = Text.draw(shown, x + 7, ty, 7.5f, Text.MEDIUM, empty ? Theme.INK_FAINT : Theme.INK_STRONG);
            if (focused && (blink / 6) % 2 == 0) RenderUtil.rect(x + 7 + (empty ? 0 : Text.width(shown, 7.5f, Text.MEDIUM)) + 0.5f, ty, 0.75f, Text.height(7.5f), Theme.INK_STRONG);
        }
    }
}
