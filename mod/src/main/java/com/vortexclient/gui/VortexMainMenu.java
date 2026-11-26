package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import com.vortexclient.config.ClientSettings.Member;
import com.vortexclient.emote.Emote;
import com.vortexclient.gui.font.TTF;
import com.vortexclient.gui.lobby.Looks;
import com.vortexclient.gui.lobby.Petals;
import com.vortexclient.gui.lobby.Stage;
import com.vortexclient.gui.lobby.Store;
import com.vortexclient.gui.lobby.SunCode;
import com.vortexclient.util.SkinManager;
import com.vortexclient.util.Skins;
import com.vortexclient.util.UiSound;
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
public class VortexMainMenu extends GuiScreen {
    private static final ResourceLocation LAKESIDE = new ResourceLocation("vortex", "textures/gui/menu_hero.png");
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
    private float camX, passScroll, knob = -1;
    private boolean partyOpen;
    private String toast = "";
    private final Field partyField = new Field("Sun code or username"), friendField = new Field("Sun code or username"),
            skinField = new Field("Minecraft account");
    private float zoom = 1f;
    private int mx, my;

    /** Design checks (AutoShot): freeze the spawn-in at this time (seconds), or -1. */
    public static float testSpawnT = -1;

    /** Design checks: open on a tab / locker category / the party panel. */
    public VortexMainMenu scrollPass(float px) { passScroll = px; return this; }

    public VortexMainMenu show(int tab, int cat, boolean party) { this.tab = tab; this.lockerCat = cat; this.partyOpen = party; camX = tab == LOCKER ? -1.7f : 0; return this; }

    /** Your lobby character plays an emote once (from the wheel or the Emote button). */
    public void playEmote(Emote e) { preview = e; emoteAt = System.currentTimeMillis(); previewOnce = true; }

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
        for (Field f : new Field[]{partyField, friendField, skinField}) f.focused = f.visible && f.contains(x, y);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] h = hits.get(i);
            float[] r = (float[]) h[0];
            if (RenderUtil.inside(x, y, r[0], r[1], r[2], r[3])) {
                UiSound.click();
                ((Runnable) h[1]).run();
                return;
            }
        }
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && tab == PASS) passScroll = Math.max(0, passScroll - Math.signum(wheel) * 60);
    }

    @Override
    protected void keyTyped(char c, int key) {
        for (Field f : new Field[]{partyField, friendField, skinField}) {
            if (f.focused && f.visible) {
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
        if (key == VortexClient.EMOTES.getKeyCode() && key != Keyboard.KEY_NONE && !partyOpen) {
            mc.displayGuiScreen(new EmoteWheel(this, true));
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
        tab = t;
        partyOpen = false;
    }

    private void say(String s) { toast = s; toastAt = System.currentTimeMillis(); }

    // ------------------------------------------------------------------ party & friends

    private void addToParty(String text) {
        if (online()) { final String n = text.trim(); partyField.text = ""; act("Inviting " + n + "…", new NetAction() { public String run() throws Exception { net().inviteByName(n); return "Invited " + n; } }); return; }
        ClientSettings s = ClientSettings.get();
        Member m = SunCode.parse(text);
        if (m == null) { say("That's not a Sun code or a Minecraft name"); return; }
        if (m.name.equalsIgnoreCase(mc.getSession().getUsername())) { say("That's you!"); return; }
        if (s.party.size() >= 3) { say("Your party is full (4 players)"); return; }
        for (Member p : s.party) if (p.name.equalsIgnoreCase(m.name)) { say(m.name + " is already in your party"); return; }
        s.party.add(m);
        s.save();
        partyField.text = "";
        say(m.name + " joined your party");
    }

    private void addFriend(String text) {
        if (online()) { final String n = text.trim(); friendField.text = ""; act("Sending…", new NetAction() { public String run() throws Exception { return net().addFriend(n); } }); return; }
        ClientSettings s = ClientSettings.get();
        Member m = SunCode.parse(text);
        if (m == null) { say("That's not a Sun code or a Minecraft name"); return; }
        for (Member p : s.friends) if (p.name.equalsIgnoreCase(m.name)) { p.skin = m.skin; p.cape = m.cape; p.pose = m.pose; s.save(); say("Updated " + m.name); return; }
        s.friends.add(m);
        s.save();
        friendField.text = "";
        say(m.name + " added to your Constellations");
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
                    Process p = new ProcessBuilder("/usr/bin/osascript", "-e",
                            "POSIX path of (choose file of type {\"public.png\"} with prompt \"Choose a Minecraft skin (64 x 64 PNG)\")").start();
                    java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
                    String path = r.readLine();
                    p.waitFor();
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
        for (Field f : new Field[]{partyField, friendField, skinField}) f.blink++;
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
        // what the locker was hovering last frame is tried on now
        hoverPose = nextPose; hoverCape = nextCape; hoverEmote = nextEmote;
        if (nextSpawn != hoverSpawn) { hoverSpawn = nextSpawn; if (hoverSpawn != null) spawnAt = now + 120; }
        String key = nextPose + "|" + nextCape + "|" + nextEmote;
        if (!key.equals(hoverKey)) { hoverKey = key; hoverSince = now; }
        nextPose = null; nextCape = null; nextEmote = null; nextSpawn = null;

        // ---- the world: photo, 3D stage, light
        drawScene(width, height);
        float camTarget = tab == LOCKER ? -1.7f : tab == HOME ? 0 : -0.2f;
        camX += (camTarget - camX) * Math.min(1, dt * 7);
        stage.setCameraX(camX);
        List<Stage.Actor> actors = actors(mouseX, mouseY);
        float spawnT = testSpawnT >= 0 ? testSpawnT : (now - spawnAt) / 1000f;
        stage.render(actors, shownSpawn(), Math.max(0, spawnT), dt);
        grade(width, height);

        zoom = fitZoom(width, height);
        GlStateManager.pushMatrix();
        GlStateManager.scale(zoom, zoom, 1f);
        TTF.screenZoom = zoom;
        width = (int) (realW / zoom);
        height = (int) (realH / zoom);
        mx = (int) (mouseX / zoom);
        my = (int) (mouseY / zoom);
        hits.clear();
        try {
            petals.drawCanopy(width, height);
            if (tab == HOME || tab == LOCKER) tags(actors, realW, realH);
            petals.drawFalling(width, height);
            topBar();
            for (Field f : new Field[]{partyField, friendField, skinField}) f.visible = false;
            switch (tab) {
                case HOME: home(); break;
                case LOCKER: locker(); break;
                case PASS: pass(); break;
                case MARKET: market(); break;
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
            width = realW;
            height = realH;
            TTF.screenZoom = 1f;
            GlStateManager.popMatrix();
        }
    }

    /** The people on the stage: you in the middle, your party beside you. */
    private List<Stage.Actor> actors(int mouseX, int mouseY) {
        ClientSettings s = ClientSettings.get();
        List<Stage.Actor> list = new ArrayList<Stage.Actor>();
        Stage.Actor me = new Stage.Actor();
        Looks.Spawn spawn = shownSpawn();
        float spawnT = testSpawnT >= 0 ? testSpawnT : (System.currentTimeMillis() - spawnAt) / 1000f;
        Looks.Pose pose = hoverPose != null ? hoverPose : Looks.pose();
        me.pose = spawn != Looks.Spawn.NONE && spawnT < spawn.length ? Looks.Pose.STAND : pose;
        if (spawn.block && me.pose.block) me.pose = Looks.Pose.STAND;
        me.cape = hoverCape != null ? hoverCape : s.cape;
        if (hoverEmote != null) { me.emote = hoverEmote; me.emoteT = (System.currentTimeMillis() - hoverSince) / 1000f; }
        float[] head = stage.project(0, 1.6f, 0, width, height);
        if (head != null && me.pose != Looks.Pose.BED) {
            me.headYaw = Math.max(-28, Math.min(28, (mouseX - head[0]) / (width * 0.02f)));
            me.headPitch = Math.max(-18, Math.min(18, (mouseY - head[1]) / (height * 0.03f)));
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
                    .getDynamicTextureLocation("vortex_title", new DynamicTexture(img));
        } catch (Exception e) {
            VortexClient.LOG.warn("Could not read {}", f, e);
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
        for (int i = 0; i < TABS.length; i++) {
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

    private void themeSwitch(float x, float y, float w, float h) {
        final ClientSettings s = ClientSettings.get();
        float target = Theme.LIGHT ? 0 : 1;
        if (knob < 0) knob = target;
        knob += (target - knob) * 0.25f;
        RenderUtil.roundedRect(x, y, w, h, h / 2f, 0xB01E2230);
        float pad = 2, kw = w / 2f - pad;
        RenderUtil.roundedRect(x + pad + knob * (w / 2f - pad), y + pad, kw, h - pad * 2, (h - pad * 2) / 2f, RenderUtil.lerpColor(0xFFFFC85A, 0xFFFF8E6B, knob));
        String[] names = {"Sunrise", "Sunset"};
        for (int i = 0; i < 2; i++) {
            final String n = names[i];
            float hx = x + i * w / 2f;
            boolean over = hit(hx, y, w / 2f, h, new Runnable() { public void run() { s.theme = n; s.save(); Theme.apply(n); } });
            boolean on = Math.round(knob) == i;
            int ink = on ? 0xFF22150A : over ? 0xFFFFFFFF : 0xB8FFFFFF;
            Text.centered(n, hx + w / 4f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD, ink);
        }
    }

    private void sceneButton(float x, float y, float s) {
        boolean over = hit(x, y, s, s, new Runnable() { public void run() { Scenery.next(); } });
        float f = fade("scene", over);
        RenderUtil.circle(x + s / 2f, y + s / 2f, s / 2f, RenderUtil.lerpColor(0xB01E2230, Theme.alpha(Theme.SUN_A, 0xFF), f));
        int ic = RenderUtil.lerpColor(0xFFFFFFFF, 0xFF22150A, f);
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
        if (over) tooltip("Party up", cx + 16, cy - 6, false);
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
        RenderUtil.roundedRect(px, sy, pw, 18, 9, 0xA0000000);
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            float hx = px + i * pw / 2f;
            boolean over = hit(hx, sy, pw / 2f, 18, new Runnable() { public void run() { mode = idx; } });
            boolean on = mode == i;
            if (on) RenderUtil.roundedRect(hx + 2, sy + 2, pw / 2f - 4, 14, 7, 0xF2FFFFFF);
            drawTracked(modes[i], hx + pw / 4f - trackedWidth(modes[i], 7) / 2f, sy + (18 - Text.height(7)) / 2f, 7,
                    on ? 0xFF1A140E : over ? 0xFFFFFFFF : 0xC0FFFFFF);
        }
        Text.right(hints[mode], px + pw, sy - 12, 6.5f, Text.MEDIUM, 0xD0FFFFFF);
        boolean over = hit(px, py, pw, ph, new Runnable() {
            public void run() { mc.displayGuiScreen(mode == 0 ? new GuiSelectWorld(VortexMainMenu.this) : new GuiMultiplayer(VortexMainMenu.this)); } });
        float f = fade("play", over);
        RenderUtil.roundedRect(px, py + 2, pw, ph, ph / 2f, 0x50000000);
        RenderUtil.roundedRect(px, py - f, pw, ph, ph / 2f, RenderUtil.lerpColor(0xFFFFC94D, 0xFFFFD873, f));
        RenderUtil.beam(px + ph / 2f, py + ph - 2 - f, pw - ph, Theme.alpha(0xFFFFFF, 0xB0));
        float tw = trackedWidth("PLAY", 12);
        RenderUtil.triangle(px + pw / 2f - tw / 2f - 10, py + ph / 2f - 5 - f, px + pw / 2f - tw / 2f - 10, py + ph / 2f + 5 - f,
                px + pw / 2f - tw / 2f - 2, py + ph / 2f - f, 0xFF22150A);
        drawTracked("PLAY", px + pw / 2f - tw / 2f + 4, py + (ph - Text.height(12)) / 2f - f, 12, 0xFF22150A);

        // bottom left: party, mods, emote hint, quit
        float bx = m, by = height - m - 18;
        bx += chip("party", "PARTY  " + (s.party.size() + 1) + "/4", bx, by, new Runnable() { public void run() { partyOpen = !partyOpen; } }) + 6;
        bx += chip("emote", "EMOTE", bx, by, new Runnable() { public void run() { mc.displayGuiScreen(new EmoteWheel(VortexMainMenu.this, false)); } }) + 6;
        bx += chip("mods", "MODS", bx, by, new Runnable() { public void run() { mc.displayGuiScreen(HubScreen.mods(VortexMainMenu.this)); } }) + 6;
        bx += chip("quit", "QUIT", bx, by, new Runnable() { public void run() { mc.shutdown(); } }) + 10;
        Text.draw("Hold B for emotes", bx, by + (18 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, 0xC8FFFFFF);
        // greeting, top left under the tabs
        String head = Theme.LIGHT ? "First light." : "Golden hour.";
        Text.draw(head, m, 44, 20, Text.DISPLAY_LIGHT, 0xFFFFFFFF);
        Text.draw(greeting() + ", " + mc.getSession().getUsername() + ".", m + 1, 46 + Text.height(20), 7.5f, Text.MEDIUM, 0xE0FFFFFF);
    }

    private float chip(String key, String label, float x, float y, Runnable action) {
        float w = trackedWidth(label, 6.5f) + 18, h = 18;
        boolean over = hit(x, y, w, h, action);
        float f = fade(key, over);
        RenderUtil.roundedRect(x, y, w, h, h / 2f, RenderUtil.lerpColor(0x8C000000, 0xF2FFFFFF, f));
        drawTracked(label, x + 9, y + (h - Text.height(6.5f)) / 2f, 6.5f, RenderUtil.lerpColor(0xFFFFFFFF, 0xFF1A140E, f));
        return w;
    }

    private static String greeting() {
        int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return hr < 5 ? "Up late" : hr < 12 ? "Good morning" : hr < 18 ? "Good afternoon" : "Good evening";
    }

    // ------------------------------------------------------------------ panels (shared)

    private float[] panel(float x, float y, float w, float h, String eyebrow, String title) {
        RenderUtil.roundedRect(x, y + 2, w, h, 10, 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, 10, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        Text.draw(eyebrow, x + 14, y + 12, 6.5f, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        Text.draw(title, x + 14, y + 20, 15, Text.DISPLAY, Theme.INK_STRONG);
        return new float[]{x + 14, y + 26 + Text.height(15), w - 28};
    }

    private boolean button(String key, String label, float x, float y, float w, float h, boolean primary, boolean enabled, Runnable action) {
        boolean over = enabled && hit(x, y, w, h, action);
        float f = fade(key, over);
        int bg = !enabled ? Theme.alpha(Theme.INK_SOFT, 0x30) : primary ? RenderUtil.lerpColor(0xFFFFC94D, 0xFFFFD873, f)
                : RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x14), Theme.alpha(Theme.INK, 0x2C), f);
        RenderUtil.roundedRect(x, y, w, h, h / 2f, bg);
        Text.centered(label, x + w / 2f, y + (h - Text.height(7)) / 2f, 7, Text.SEMIBOLD,
                !enabled ? Theme.INK_FAINT : primary ? 0xFF22150A : Theme.INK);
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

    // ------------------------------------------------------------------ SOLARIUM (locker)

    private static final String[] LOCKER_CATS = {"Skin", "Poses", "Spawn-ins", "Capes", "Emotes", "Themes"};
    private Looks.Pose hoverPose, nextPose;
    private String hoverCape, nextCape, hoverKey = "";
    private Emote hoverEmote, nextEmote;
    private Looks.Spawn hoverSpawn, nextSpawn;
    private long hoverSince;

    private Looks.Spawn shownSpawn() { return hoverSpawn != null ? hoverSpawn : Looks.spawn(); }

    /** One locker tile: a dark stage with a live preview drawn by {@code art}, the name, a ring when selected. */
    private boolean tile(String key, float x, float y, float w, float h, String title, String sub, boolean selected, String disabled, Runnable art, Runnable action) {
        boolean ok = disabled == null;
        boolean over = hit(x, y, w, h, ok ? action : new Runnable() { public void run() { say(disabledReason); } });
        if (over && !ok) disabledReason = disabled;
        float f = fade(key, over || selected);
        float lift = over ? 1.5f : 0;
        float py = y - lift, ph = h - 24;
        RenderUtil.roundedRect(x, py + 1.5f, w, h, 8, 0x30000000);
        RenderUtil.roundedRect(x, py, w, h, 8, RenderUtil.lerpColor(Theme.alpha(Theme.INK, 0x12), Theme.alpha(Theme.ACCENT, 0x26), f));
        // preview stage: a soft spotlight on a little floor
        RenderUtil.gradient(x + 3, py + 3, w - 6, ph, Theme.alpha(Theme.SUN_A, Theme.LIGHT ? 0x40 : 0x30), Theme.alpha(Theme.SUN_B, 0x10));
        RenderUtil.cornerMasks(x + 3, py + 3, w - 6, ph, 6, RenderUtil.lerpColor(Theme.LIGHT ? 0xFFF3EEE8 : 0xFF1A2040, Theme.LIGHT ? 0xFFF3E4D8 : 0xFF2A2640, f));
        RenderUtil.roundedRect(x + w / 2f - 16, py + ph - 4, 32, 3.5f, 1.75f, 0x26000000);
        if (art != null) { GlStateManager.pushMatrix(); art.run(); GlStateManager.popMatrix(); GlStateManager.color(1, 1, 1, 1); }
        if (!ok) RenderUtil.roundedRect(x + 3, py + 3, w - 6, ph, 6, Theme.LIGHT ? 0x90FFFFFF : 0x90101420);
        Text.draw(Text.trim(title, w - 12, 7.5f, Text.SEMIBOLD), x + 7, py + ph + 6, 7.5f, Text.SEMIBOLD, ok ? Theme.INK_STRONG : Theme.INK_FAINT);
        if (sub != null) Text.draw(Text.trim(ok ? sub : disabled, w - 12, 5.8f, Text.MEDIUM), x + 7, py + ph + 15, 5.8f, Text.MEDIUM, ok ? Theme.INK_SOFT : Theme.DANGER);
        if (selected) {
            RenderUtil.outline(x, py, w, h, 1.3f, Theme.ACCENT);
            RenderUtil.circle(x + w - 10, py + 10, 5.5f, Theme.ACCENT);
            Icons.check(x + w - 10, py + 10, 0xFFFFFFFF);
        }
        return over && ok;
    }

    private String disabledReason = "";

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

    private void locker() {
        final ClientSettings s = ClientSettings.get();
        float x = 16, y = 40, w = Math.min(372, width * 0.5f), h = height - y - 16;
        float[] c = panel(x, y, w, h, "SOLARIUM", "Your locker");
        Text.right("Hover to try it on", x + w - 14, y + 26, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
        float cx = c[0], cy = c[1], cw = c[2];
        float bx = cx;
        for (int i = 0; i < LOCKER_CATS.length; i++) {
            final int idx = i;
            float tw = Text.width(LOCKER_CATS[i], 7, Text.SEMIBOLD) + 14;
            boolean over = hit(bx, cy, tw, 15, new Runnable() { public void run() { lockerCat = idx; } });
            float f = fade("cat" + i, over);
            boolean on = lockerCat == i;
            RenderUtil.roundedRect(bx, cy, tw, 15, 7.5f, on ? Theme.ACCENT : Theme.alpha(Theme.INK, (int) (0x10 + 0x18 * f)));
            Text.centered(LOCKER_CATS[i], bx + tw / 2f, cy + (15 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, on ? 0xFFFFFFFF : Theme.INK);
            bx += tw + 4;
        }
        cy += 24;
        final int cols = 3;
        final float gap = 6, tw = (cw - gap * (cols - 1)) / cols, th = Math.min(96, Math.max(78, (y + h - cy - 40) / 2.2f));
        final long now = System.currentTimeMillis();
        final float t = (now % 3600000L) / 1000f;
        switch (lockerCat) {
            case 0: {   // skin
                final String me = mc.getSession().getUsername();
                String[][] opts = {{"own", "Your account", me}, {"classic", "Classic", "Steve or Alex"}, {"file", "Custom file", "A PNG from your Mac"}};
                for (int i = 0; i < 3; i++) {
                    final int k = i;
                    final float tx = cx + i * (tw + gap), ty = cy;
                    boolean sel = i == 0 ? "Online".equals(s.skinSource) && s.skinName.isEmpty() : i == 1 ? "Default".equals(s.skinSource) : "Custom file".equals(s.skinSource);
                    tile("sk" + i, tx, ty, tw, th, opts[i][1], opts[i][2], sel, null, new Runnable() { public void run() {
                        if (k == 2 && !"Custom file".equals(s.skinSource)) { RenderUtil.roundedRect(tx + tw / 2f - 12, ty + 18, 24, 24, 6, Theme.alpha(Theme.INK, 0x20)); Icons.plus(tx + tw / 2f, ty + 30, Theme.INK); return; }
                        PlayerPreview.drawLook(tx + tw / 2f, ty + th - 30, th - 38, -18, Looks.Pose.STAND, null, null, 0, k == 0 ? me : k == 1 ? "Steve" : null);
                    } }, new Runnable() { public void run() {
                        if (k == 0) { wearAccount(""); skinField.text = ""; }
                        else if (k == 1) { s.skinSource = "Default"; s.save(); SkinManager.reload(); }
                        else chooseSkinFile();
                    } });
                }
                float fy = cy + th + 12;
                Text.draw("Wear another account's skin", cx, fy, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
                fy += 12;
                final String typed = skinField.text.trim();
                if (typed.matches("[A-Za-z0-9_]{3,16}")) {          // live preview of the typed account
                    float px = cx + cw - 40;
                    RenderUtil.roundedRect(px, fy - 14, 40, 54, 7, Theme.alpha(Theme.INK, 0x10));
                    PlayerPreview.drawLook(px + 20, fy + 36, 46, -18, Looks.Pose.STAND, null, null, 0, typed);
                }
                skinField.place(cx, fy, cw - 106, 18);
                skinField.draw();
                button("wear", "Wear", cx + cw - 100, fy, 52, 18, true, true, new Runnable() { public void run() { wearAccount(skinField.text); } });
                fy += 30;
                for (String l : Text.wrap("Only Sun Client players see your Sun Client skin: friends who add your Sun code see it on you in game.", cw - 50, 6.5f, Text.REGULAR)) {
                    Text.draw(l, cx, fy, 6.5f, Text.REGULAR, Theme.INK_SOFT); fy += 8.5f;
                }
                break;
            }
            case 1: {   // poses
                Looks.Spawn sp = Looks.spawn();
                Looks.Pose[] all = Looks.Pose.values();
                for (int i = 0; i < all.length; i++) {
                    final Looks.Pose p = all[i];
                    final float tx = cx + (i % cols) * (tw + gap), ty = cy + (i / cols) * (th + gap);
                    String why = p.block && sp.block ? "Your spawn-in uses a block" : null;
                    boolean over = tile("pose" + i, tx, ty, tw, th, p.title, p.block ? "With a block" : "Player only", Looks.pose() == p, why, new Runnable() { public void run() {
                        if (p == Looks.Pose.BED) itemIcon(net.minecraft.init.Items.bed, tx + tw / 2f - 16, ty + th - 58, 2f);
                        else PlayerPreview.drawLook(tx + tw / 2f, ty + th - 30, th - 40, -20, p, null, null, 0, null);
                        if (p == Looks.Pose.LOG) itemIcon(net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.log), tx + tw / 2f - 8, ty + th - 42, 1f);
                    } }, new Runnable() { public void run() { s.pose = p.id; s.save(); } });
                    if (over) nextPose = p;
                }
                break;
            }
            case 2: {   // spawn-ins
                Looks.Pose po = Looks.pose();
                Looks.Spawn[] all = Looks.Spawn.values();
                final net.minecraft.item.Item[] icons = {net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.grass), net.minecraft.init.Items.water_bucket,
                        net.minecraft.init.Items.bed, net.minecraft.init.Items.ender_eye};
                for (int i = 0; i < all.length; i++) {
                    final Looks.Spawn p = all[i];
                    final int k = i;
                    final float tx = cx + (i % cols) * (tw + gap), ty = cy + (i / cols) * (th + gap);
                    String why = p.block && po.block ? "Pick a player-only pose first" : null;
                    boolean over = tile("spawn" + i, tx, ty, tw, th, p.title, p.block ? "With a block  ·  hover to watch" : "Hover to watch", Looks.spawn() == p, why, new Runnable() { public void run() {
                        float bob = (float) Math.sin(t * 2 + k) * 2;
                        itemIcon(icons[k], tx + tw / 2f - 16, ty + (th - 24) / 2f - 16 + bob, 2f);
                    } }, new Runnable() { public void run() { s.spawnStyle = p.id; s.save(); spawnAt = System.currentTimeMillis() + 150; } });
                    if (over && p != Looks.Spawn.NONE) nextSpawn = p;
                }
                break;
            }
            case 3: {   // capes (seen from behind)
                int n = 0;
                for (int i = 0; i < Looks.CAPES.length; i++) {
                    final String[] cp = Looks.CAPES[i];
                    if (cp[0].equals("wings") && !s.unlocked.contains("wings")) continue;
                    final float tx = cx + (n % cols) * (tw + gap), ty = cy + (n / cols) * (th + gap);
                    n++;
                    boolean over = tile("cape" + i, tx, ty, tw, th, cp[1], i == 0 ? "Nothing on your back" : cp[0].equals("wings") ? "Won in Flappy Blocks" : "Sun Client cape",
                            cp[0].equals(s.cape), null, new Runnable() { public void run() {
                        PlayerPreview.drawLook(tx + tw / 2f, ty + th - 30, th - 40, 160 + (float) Math.sin(t * 0.8f) * 18, Looks.Pose.STAND, cp[0], null, 0, null);
                    } }, new Runnable() { public void run() { s.cape = cp[0]; s.save(); } });
                    if (over) nextCape = cp[0];
                }
                break;
            }
            case 4: {   // emotes, playing
                Emote[] all = Emote.values();
                for (int i = 0; i < all.length; i++) {
                    final Emote e = all[i];
                    final float tx = cx + (i % cols) * (tw + gap), ty = cy + (i / cols) * (th + gap);
                    final float et = ((now + i * 600L) % (long) (e.length * 1000 + 500)) / 1000f;
                    boolean over = tile("emote" + i, tx, ty, tw, th, e.title, e.line + "  ·  hold B", false, null, new Runnable() { public void run() {
                        PlayerPreview.drawLook(tx + tw / 2f, ty + th - 30, th - 40, -18, Looks.Pose.STAND, null, e, Math.min(et, e.length), null);
                    } }, new Runnable() { public void run() { playEmote(e); } });
                    if (over) nextEmote = e;
                }
                break;
            }
            default: {  // themes and their styles: a little view of the scene in that style
                String[][] sets = {Theme.SUNRISE_STYLES, Theme.SUNSET_STYLES};
                int n = 0;
                for (int k = 0; k < 2; k++) {
                    final String theme = k == 0 ? "Sunrise" : "Sunset";
                    for (final String st : sets[k]) {
                        final float tw4 = (cw - gap * 3) / 4, tx = cx + (n % 4) * (tw4 + gap), ty = cy + (n / 4) * (th * 0.8f + gap);
                        n++;
                        final int[] pv = Theme.preview(theme, st);
                        boolean sel = theme.equals(Theme.name) && st.equals(k == 0 ? s.sunriseStyle : s.sunsetStyle);
                        tile("theme" + theme + st, tx, ty, tw4, th * 0.8f, st, theme, sel, null, new Runnable() { public void run() {
                            float ph = th * 0.8f - 30;
                            Scenery.draw(new ResourceLocation("vortex", "textures/gui/" + (theme.equals("Sunrise") ? "cherry_1" : "cherry_5") + ".jpg"),
                                    Scenery.W, Scenery.H, tx + 3, ty + 3, tw4 - 6, ph, 0.5f);
                            RenderUtil.gradient(tx + 3, ty + 3, tw4 - 6, ph, Theme.alpha(pv[3], 0x50), Theme.alpha(pv[4], 0x60));
                            RenderUtil.cornerMasks(tx + 3, ty + 3, tw4 - 6, ph, 6, Theme.LIGHT ? 0xFFF3EEE8 : 0xFF1A2040);
                            RenderUtil.halfDisc(tx + tw4 - 18, ty + ph - 2, 8, pv[2]);
                            RenderUtil.halfDisc(tx + tw4 - 18, ty + ph - 2.4f, 6.5f, pv[1]);
                            RenderUtil.roundedRect(tx + 9, ty + ph - 8, 22, 4, 2, pv[0]);
                        } }, new Runnable() { public void run() {
                            if (theme.equals("Sunrise")) s.sunriseStyle = st; else s.sunsetStyle = st;
                            s.theme = theme;
                            s.save();
                            Theme.apply(theme);
                        } });
                    }
                }
                break;
            }
        }
    }

    // ------------------------------------------------------------------ SOLSTICE PASS

    private void pass() {
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        float[] c = panel(x, y, w, h, "SOLSTICE PASS", Store.season);
        float cx = c[0], cy = c[1], cw = c[2];
        // level + unlock
        Text.draw("Level 0 / 30  ·  play to earn stars (coming soon)", cx, cy - 2, 7, Text.MEDIUM, Theme.INK_SOFT);
        RenderUtil.roundedRect(cx, cy + 9, 160, 4, 2, Theme.alpha(Theme.INK, 0x18));
        button("unlock", "Unlock Premium  ·  " + Store.passPrice + " " + Store.currency, cx + cw - 150, cy - 6, 150, 18, true, true,
                new Runnable() { public void run() { say("The Solstice Pass opens with the Sun Client servers"); } });
        float top = cy + 26, tileW = 50, gap = 6, rowH = 66;
        float viewW = cw - 46, maxScroll = Math.max(0, 30 * (tileW + gap) + 24 - viewW);
        passScroll = Math.max(0, Math.min(passScroll, maxScroll));
        Text.draw("FREE", cx, top + rowH / 2f - 4, 7, Text.BOLD, Theme.INK);
        Text.draw("PREMIUM", cx, top + rowH + 22 + rowH / 2f - 4, 7, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
        float lx = cx + 46;
        RenderUtil.scissor(lx * zoom, 0, viewW * zoom, height * zoom);
        java.util.Map<Integer, Store.Item> free = new java.util.HashMap<Integer, Store.Item>(), prem = new java.util.HashMap<Integer, Store.Item>();
        for (Store.Item it : Store.free()) free.put(it.tier, it);
        for (Store.Item it : Store.premium()) prem.put(it.tier, it);
        for (int t = 1; t <= 30; t++) {
            float tx = lx + (t - 1) * (tileW + gap) - passScroll + (t == 30 ? 4 : 0);
            float tw = t == 30 ? tileW + 18 : tileW;
            if (tx > lx + viewW || tx + tw < lx) continue;
            tile(tx, top, tw, rowH, t, free.get(t), false);
            Text.centered(String.valueOf(t), tx + tw / 2f, top + rowH + 6, 7, Text.BOLD, t % 10 == 0 ? Theme.alpha(Theme.ACCENT, 0xFF) : Theme.INK_SOFT);
            tile(tx, top + rowH + 22, tw, rowH, t, prem.get(t), true);
        }
        RenderUtil.endScissor();
        // scroll arrows
        if (passScroll > 0) button("pl", "<", lx - 2, top + rowH + 4, 16, 16, false, true, new Runnable() { public void run() { passScroll -= 240; } });
        if (passScroll < maxScroll) button("pr", ">", lx + viewW - 14, top + rowH + 4, 16, 16, false, true, new Runnable() { public void run() { passScroll += 240; } });
        Text.draw("Scroll to see all 30 tiers. Bronze at 10, silver at 20, the golden grand prize at 30.", cx, y + h - 16, 6.5f, Text.REGULAR, Theme.INK_SOFT);
    }

    private void tile(float x, float y, float w, float h, int tier, Store.Item it, boolean premium) {
        int metal = tier == 10 ? 0xFFB87333 : tier == 20 ? 0xFFC0C6CF : tier == 30 ? 0xFFFFC83A : 0;
        if (it == null) {
            RenderUtil.roundedRect(x, y, w, h, 6, Theme.alpha(Theme.INK, 0x0A));
            RenderUtil.outline(x + 0.5f, y + 0.5f, w - 1, h - 1, 0.6f, Theme.alpha(Theme.INK, 0x22));
            return;
        }
        boolean over = hit(x, y, w, h, new Runnable() { public void run() {} });
        if (metal != 0) {
            int light = RenderUtil.lerpColor(metal, 0xFFFFFFFF, 0.35f), dark = RenderUtil.lerpColor(metal, 0xFF000000, 0.35f);
            if (tier == 30) for (int i = 3; i >= 1; i--) RenderUtil.roundedRect(x - i * 1.5f, y - i * 1.5f, w + i * 3, h + i * 3, 7 + i, Theme.alpha(0xFFC83A, 0x22 / i));
            RenderUtil.gradient(x, y, w, h, light, dark);
            RenderUtil.cornerMasks(x, y, w, h, 6, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
        } else {
            RenderUtil.roundedRect(x, y, w, h, 6, premium ? Theme.alpha(Theme.ACCENT, 0x2A) : Theme.alpha(Theme.INK, 0x16));
        }
        int ink = metal != 0 ? 0xFF1A140E : Theme.INK_STRONG;
        kindIcon(it.kind, x + w / 2f, y + 18, metal != 0 ? 0xFF1A140E : premium ? Theme.ACCENT : Theme.INK);
        List<String> lines = Text.wrap(it.name, w - 6, 5.8f, Text.SEMIBOLD);
        for (int i = 0; i < lines.size() && i < 3; i++) Text.centered(lines.get(i), x + w / 2f, y + 32 + i * 7.5f, 5.8f, Text.SEMIBOLD, ink);
        if (tier == 30) Text.centered("GRAND PRIZE", x + w / 2f, y + 4, 5, Text.BOLD, 0xFF5A3A08);
        else if (tier == 10 || tier == 20) Text.centered(tier == 10 ? "BRONZE" : "SILVER", x + w / 2f, y + 4, 5, Text.BOLD, 0xFF2A1E12);
        if (over) tooltip(it.name + "  ·  " + it.kind, x + w / 2f - 10, y + h + 4, false);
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

    // ------------------------------------------------------------------ SUNMARKET

    private void market() {
        float x = 16, y = 40, w = width - 32, h = height - y - 16;
        float[] c = panel(x, y, w, h, "SUNMARKET", "Shop");
        float cx = c[0], cy = c[1] - 4, cw = c[2];
        sunCoin(cx + cw - 64, c[1] - 30);
        Text.draw("0 " + Store.currency, cx + cw - 56, c[1] - 34, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        for (Store.Section sec : Store.shop()) {
            Text.draw(sec.title.toUpperCase(), cx, cy, 7, Text.BOLD, Theme.alpha(Theme.ACCENT, 0xFF));
            cy += 11;
            boolean emotes = false;
            for (Store.Item it : sec.items) if (emoteOf(it) != null) emotes = true;
            int cols = emotes ? Math.max(3, Math.min(sec.items.size(), (int) (cw / 84))) : Math.max(2, (int) (cw / 104));
            float iw = (cw - (cols - 1) * 6) / cols, ih = emotes ? 98 : 58;
            for (int i = 0; i < sec.items.size(); i++) {
                final Store.Item it = sec.items.get(i);
                float ix = cx + (i % cols) * (iw + 6), iy = cy + (i / cols) * (ih + 6);
                if (iy + ih > y + h - 22) break;
                boolean over = hit(ix, iy, iw, ih, new Runnable() { public void run() { say(it.name + " arrives when the Sunmarket opens"); } });
                float f = fade("shop" + sec.title + i, over);
                int rc = Store.rarityColor(it.rarity);
                Emote em = emoteOf(it);
                RenderUtil.roundedRect(ix, iy - f, iw, ih, 7, Theme.alpha(Theme.INK, 0x10));
                float band = em != null ? 62 : 22;
                RenderUtil.gradient(ix, iy - f, iw, band, Theme.alpha(rc, em != null ? 0x70 : 0x90), Theme.alpha(rc, 0x10));
                RenderUtil.cornerMasks(ix, iy - f, iw, band, 7, Theme.LIGHT ? 0xE6FBF7F2 : 0xE8141A33);
                if (em != null) {
                    // a live preview: your character doing the emote, on a little floor
                    RenderUtil.roundedRect(ix + iw / 2f - 16, iy + band - 9 - f, 32, 4, 2, 0x30000000);
                    float t = ((System.currentTimeMillis() + i * 700L) % (long) (em.length * 1000 + 600)) / 1000f;
                    PlayerPreview.draw(ix + iw / 2f, iy + band - 7 - f, 48, -14 + (over ? (float) Math.sin(System.currentTimeMillis() / 500.0) * 20 : 0), 0, 0, em, Math.min(t, em.length));
                    Text.draw(it.rarity.toUpperCase(), ix + 7, iy + 6 - f, 5.5f, Text.BOLD, 0xFFFFFFFF);
                } else {
                    kindIcon(it.kind, ix + 14, iy + 11 - f, 0xFFFFFFFF);
                    Text.draw(it.rarity.toUpperCase(), ix + 26, iy + 8 - f, 5.5f, Text.BOLD, 0xFFFFFFFF);
                }
                float ty = iy + band + 4 - f;
                Text.draw(Text.trim(it.name, iw - 14, 8, Text.SEMIBOLD), ix + 8, ty, 8, Text.SEMIBOLD, Theme.INK_STRONG);
                Text.draw(Text.trim(it.about, iw - 14, 6, Text.REGULAR), ix + 8, ty + 11, 6, Text.REGULAR, Theme.INK_SOFT);
                sunCoin(ix + 12, iy + ih - 9 - f);
                Text.draw(String.valueOf(it.price), ix + 19, iy + ih - 13 - f, 7, Text.SEMIBOLD, Theme.INK_STRONG);
            }
            cy += ((sec.items.size() + cols - 1) / cols) * (ih + 6) + 8;
        }
        Text.draw("Items live in assets/vortex/store/shop.json: one line each, with its price.", cx, y + h - 14, 6.5f, Text.REGULAR, Theme.INK_SOFT);
    }

    private static Emote emoteOf(Store.Item it) {
        if (!"emote".equals(it.kind) || it.emote == null || it.emote.isEmpty()) return null;
        try { return Emote.valueOf(it.emote.toUpperCase()); } catch (Exception e) { return null; }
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
        float cx = c[0], cy = c[1], cw = c[2];
        float left = Math.min(220, cw * 0.42f);
        // your code + add
        Text.draw("Your Sun code", cx, cy, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        final String code = SunCode.mine();
        RenderUtil.roundedRect(cx, cy + 11, left, 20, 6, Theme.alpha(Theme.INK, 0x12));
        Text.draw(Text.trim(code, left - 54, 7, Text.SEMIBOLD), cx + 8, cy + 11 + (20 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.INK);
        button("copy", "Copy", cx + left - 44, cy + 13, 40, 16, true, true, new Runnable() { public void run() { setClipboardString(code); say("Sun code copied"); } });
        List<String> help = Text.wrap("Share it with a friend. When they add it, their Sun Client shows your skin and cape on you, and you can party up.", left, 6.5f, Text.REGULAR);
        float hy = cy + 38;
        for (String l : help) { Text.draw(l, cx, hy, 6.5f, Text.REGULAR, Theme.INK_SOFT); hy += 8.5f; }
        hy += 8;
        Text.draw("Add a friend", cx, hy, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        friendField.place(cx, hy + 11, left - 50, 18);
        friendField.draw();
        button("addf", "Add", cx + left - 44, hy + 11, 44, 18, true, true, new Runnable() { public void run() { addFriend(friendField.text); } });
        // list
        float lx = cx + left + 16, lw = cw - left - 16, ly = cy;
        Text.draw(s.friends.size() + (s.friends.size() == 1 ? " friend" : " friends"), lx, ly, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        ly += 12;
        if (s.friends.isEmpty()) Text.draw("No one here yet. Add a friend with their Sun code or Minecraft name.", lx, ly + 4, 7, Text.REGULAR, Theme.INK_SOFT);
        for (int i = 0; i < s.friends.size(); i++) {
            final Member f = s.friends.get(i);
            float ry = ly + i * 30;
            if (ry > y + h - 34) break;
            RenderUtil.roundedRect(lx, ry, lw, 26, 6, Theme.alpha(Theme.INK, 0x0E));
            head(f.skin.isEmpty() ? f.name : f.skin, lx + 5, ry + 5, 16);
            Text.draw(f.name, lx + 27, ry + 4, 8, Text.SEMIBOLD, Theme.INK_STRONG);
            Text.draw("Offline  ·  " + Looks.capeName(f.cape) + "  ·  " + Looks.Pose.of(f.pose).title, lx + 27, ry + 14, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            button("inv" + i, "Party up", lx + lw - 112, ry + 5, 58, 16, true, s.party.size() < 3, new Runnable() {
                public void run() { addToParty(f.name); for (Member p : ClientSettings.get().party) if (p.name.equals(f.name)) { p.skin = f.skin; p.cape = f.cape; p.pose = f.pose; } ClientSettings.get().save(); } });
            button("rmf" + i, "Remove", lx + lw - 50, ry + 5, 46, 16, false, true, new Runnable() {
                public void run() { ClientSettings.get().friends.remove(f); ClientSettings.get().save(); } });
        }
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
        final ClientSettings s = ClientSettings.get();
        float w = 260, h = 196, x = (width - w) / 2f, y = (height - h) / 2f + 10;
        hit(0, 0, width, height, new Runnable() { public void run() {} });          // modal
        RenderUtil.rect(0, 0, width, height, 0x60000000);
        float[] c = panel(x, y, w, h, "PARTY UP", "Your party  " + (s.party.size() + 1) + "/4");
        float cx = c[0], cy = c[1], cw = c[2];
        button("pclose", "Done", x + w - 54, y + 12, 42, 16, false, true, new Runnable() { public void run() { partyOpen = false; } });
        // you
        row(cx, cy, cw, mc.getSession().getUsername() + "  (you)", s.youLead, -1, true);
        for (int i = 0; i < s.party.size(); i++) row(cx, cy + 24 * (i + 1), cw, s.party.get(i).name, s.party.get(i).leader, i, s.youLead);
        float ay = cy + 24 * 4 + 2;
        if (s.party.size() < 3) {
            partyField.place(cx, ay, cw - 50, 18);
            partyField.draw();
            button("padd", "Add", cx + cw - 44, ay, 44, 18, true, true, new Runnable() { public void run() { addToParty(partyField.text); } });
            Text.draw("Paste a friend's Sun code, or type their Minecraft name.", cx, ay + 22, 6.5f, Text.REGULAR, Theme.INK_SOFT);
        } else Text.draw("Party full: 4 of 4.", cx, ay + 4, 7, Text.MEDIUM, Theme.INK_SOFT);
    }

    private void row(float x, float y, float w, String name, boolean leader, final int index, boolean canManage) {
        final ClientSettings s = ClientSettings.get();
        RenderUtil.roundedRect(x, y, w, 20, 6, Theme.alpha(Theme.INK, 0x0E));
        String skin = index < 0 ? null : (s.party.get(index).skin.isEmpty() ? s.party.get(index).name : s.party.get(index).skin);
        if (skin == null) {
            mc.getTextureManager().bindTexture(SkinManager.skin());
            GlStateManager.color(1, 1, 1, 1);
            Gui.drawScaledCustomSizeModalRect((int) x + 4, (int) y + 3, 8, 8, 8, 8, 14, 14, 64, 64);
            Gui.drawScaledCustomSizeModalRect((int) x + 4, (int) y + 3, 40, 8, 8, 8, 14, 14, 64, 64);
        } else head(skin, x + 4, y + 3, 14);
        float tx = x + 24;
        if (leader) { crown(tx + 3, y + 10); tx += 10; }
        Text.draw(name, tx, y + (20 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
        if (index < 0) {
            if (!leader) Text.right("Member", x + w - 8, y + (20 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.INK_SOFT);
            else Text.right("Leader", x + w - 8, y + (20 - Text.height(6.5f)) / 2f, 6.5f, Text.MEDIUM, Theme.alpha(Theme.ACCENT, 0xFF));
            return;
        }
        if (!canManage) return;
        final Member m = s.party.get(index);
        button("lead" + index, m.leader ? "Unpromote" : "Promote", x + w - 104, y + 2, 56, 16, !m.leader, true, new Runnable() {
            public void run() { m.leader = !m.leader; s.save(); say(m.leader ? m.name + " is now a party leader" : m.name + " is a member again"); } });
        button("kick" + index, "Remove", x + w - 46, y + 2, 44, 16, false, true, new Runnable() {
            public void run() { s.party.remove(m); s.save(); } });
    }

    // ------------------------------------------------------------------ SunNet (signed in with a Sun Client account)

    private static com.vortexclient.net.SunNet net() { return com.vortexclient.net.SunNet.current(); }

    /** Signed in, connected and with a Sun Client username: party and friends come from SunNet. */
    private static boolean online() {
        com.vortexclient.net.SunNet n = net();
        return n != null && n.signedIn() && n.live() && !n.sunName().isEmpty();
    }

    private final java.util.Map<String, String> uidOfName = new java.util.HashMap<String, String>();

    /** The other people in your party, as lobby members (SunNet when signed in, Sun codes otherwise). */
    private List<Member> party() {
        if (!online()) return ClientSettings.get().party;
        List<Member> out = new ArrayList<Member>();
        com.vortexclient.net.SunNet.Party p = net().party();
        for (com.vortexclient.net.SunNet.Person m : p.members) {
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
        final com.vortexclient.net.SunNet n = net();
        final com.vortexclient.net.SunNet.Party p = n.party();
        float w = 280, h = 214, x = (width - w) / 2f, y = (height - h) / 2f + 10;
        hit(0, 0, width, height, new Runnable() { public void run() { memberMenu = -1; } });
        RenderUtil.rect(0, 0, width, height, 0x60000000);
        float[] c = panel(x, y, w, h, "PARTY UP", "Your party  " + p.members.size() + "/" + com.vortexclient.net.SunNet.PARTY_MAX);
        float cx = c[0], cy = c[1], cw = c[2];
        button("pclose", "Done", x + w - 54, y + 12, 42, 16, false, true, new Runnable() { public void run() { partyOpen = false; memberMenu = -1; } });
        for (int i = 0; i < p.members.size(); i++) {
            final com.vortexclient.net.SunNet.Person m = p.members.get(i);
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
        if (p.members.size() < com.vortexclient.net.SunNet.PARTY_MAX) {
            partyField.place(cx, ay, cw - 56, 18);
            partyField.draw();
            button("padd", "Invite", cx + cw - 50, ay, 50, 18, true, true, new Runnable() { public void run() {
                final String name = partyField.text.trim(); partyField.text = "";
                act("Inviting " + name + "…", new NetAction() { public String run() throws Exception { n.inviteByName(name); return "Invited " + name; } }); } });
            Text.draw("Invite by Sun Client username. Click a member for options.", cx, ay + 22, 6.5f, Text.REGULAR, Theme.INK_SOFT);
        } else Text.draw("Party full.", cx, ay + 4, 7, Text.MEDIUM, Theme.INK_SOFT);
        if (!p.id.isEmpty()) button("pleave", "Leave", x + 14, y + h - 22, 44, 14, false, true, new Runnable() { public void run() {
            act("Leaving…", new NetAction() { public String run() throws Exception { n.leaveParty(); return "You left the party"; } }); } });
        // the options of the member you clicked
        if (memberMenu >= 0 && memberMenu < p.members.size()) {
            final com.vortexclient.net.SunNet.Person m = p.members.get(memberMenu);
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
        final com.vortexclient.net.SunNet n = net();
        float[] c = panel(x, y, w, h, "FRIENDS", "Friends");
        float cx = c[0], cy = c[1], cw = c[2];
        final String st = n.status();
        String[] ids = {"online", "idle", "dnd", "offline"}, names = {"Online", "Idle", "Do not disturb", "Appear offline"};
        Text.draw("You: " + n.sunName(), cx, cy, 8, Text.SEMIBOLD, Theme.INK_STRONG);
        float sx = cx + 110;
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
            final String name = friendField.text.trim(); friendField.text = "";
            act("Sending…", new NetAction() { public String run() throws Exception { return n.addFriend(name); } }); } });
        cy += 26;
        for (final com.vortexclient.net.SunNet.Request q : n.requests()) {
            RenderUtil.roundedRect(cx, cy, cw, 22, 6, Theme.alpha(Theme.ACCENT, 0x18));
            Text.draw(q.name + " wants to be friends", cx + 8, cy + (22 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            button("acc" + q.uid, "Accept", cx + cw - 104, cy + 3, 52, 16, true, true, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.acceptRequest(q.uid); return "You're friends with " + q.name; } }); } });
            button("dec" + q.uid, "Decline", cx + cw - 48, cy + 3, 46, 16, false, true, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.declineRequest(q.uid); return null; } }); } });
            cy += 26;
        }
        for (final com.vortexclient.net.SunNet.Invite iv : n.invites()) {
            RenderUtil.roundedRect(cx, cy, cw, 22, 6, Theme.alpha(Theme.SUN_A, 0x26));
            Text.draw(iv.fromName + " invited you to their party", cx + 8, cy + (22 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, Theme.INK_STRONG);
            button("join" + iv.party, "Join", cx + cw - 104, cy + 3, 52, 16, true, true, new Runnable() { public void run() {
                act("Joining…", new NetAction() { public String run() throws Exception { n.acceptInvite(iv.party); return "You joined " + iv.fromName + "'s party"; } }); } });
            button("nojoin" + iv.party, "Decline", cx + cw - 48, cy + 3, 46, 16, false, true, new Runnable() { public void run() {
                act("…", new NetAction() { public String run() throws Exception { n.declineInvite(iv.party); return null; } }); } });
            cy += 26;
        }
        List<com.vortexclient.net.SunNet.Person> fs = n.friends();
        if (fs.isEmpty()) Text.draw("No friends yet. Add someone by their Sun Client username.", cx, cy + 4, 7, Text.REGULAR, Theme.INK_SOFT);
        for (int i = 0; i < fs.size(); i++) {
            final com.vortexclient.net.SunNet.Person f = fs.get(i);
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

        Field(String placeholder) { this.placeholder = placeholder; }

        void place(float x, float y, float w, float h) { this.x = x; this.y = y; this.w = w; this.h = h; visible = true; }

        boolean contains(int mx, int my) { return mx >= x && mx < x + w && my >= y && my < y + h; }

        void type(char c, int key) {
            if (key == Keyboard.KEY_BACK) { if (!text.isEmpty()) text = text.substring(0, text.length() - 1); return; }
            if (GuiScreen.isKeyComboCtrlV(key)) { text = (text + GuiScreen.getClipboardString().trim()); if (text.length() > 120) text = text.substring(0, 120); return; }
            if (GuiScreen.isKeyComboCtrlA(key)) { text = ""; return; }
            if ((Character.isLetterOrDigit(c) || c == '_' || c == '-') && text.length() < 120) text += c;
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
