package com.sunclient.minigame;

import com.sunclient.net.GameRoom;
import com.sunclient.net.SunNet;
import com.sunclient.util.Skins;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A minigame you play with your SunNet party. Everyone runs the same course (the leader's seed) on their own
 * computer and sees the others as ghosts. When you're out you watch the rest; the round ends when only one player
 * is left (or, alone, when you're out). The leader starts each round with Space.
 */
abstract class PartyGame extends GuiScreen {
    static final int LOBBY = 0, COUNTDOWN = 1, PLAYING = 2, OUT = 3, FINISHED = 4;
    private static final float COUNT = 3f;

    /** Someone else in the room, as last heard. */
    static final class Ghost {
        String uid, name = "";
        Map<String, Object> st = new HashMap<String, Object>();
        long round, heardAt, lastT;
        boolean alive;
        float score;
    }

    protected final GuiScreen parent;
    protected final GameRoom room;
    protected final String myName;
    protected final Map<String, Ghost> ghosts = new HashMap<String, Ghost>();
    protected int phase = LOBBY;
    protected long round;
    protected Random rnd = new Random();
    protected float countdown, roundTime;
    protected String winner = "";
    private long last = System.currentTimeMillis(), lastPost;

    PartyGame(GuiScreen parent) {
        this.parent = parent;
        SunNet net = SunNet.current();
        room = net != null && net.signedIn() ? net.room() : SunNet.soloRoom();
        myName = mcName();
    }

    private static String mcName() {
        try { return net.minecraft.client.Minecraft.getMinecraft().getSession().getUsername(); } catch (Exception e) { return "You"; }
    }

    // ------------------------------------------------------------------ the game's part

    abstract String gameId();

    abstract String title();

    /** The game's music (assets/sun/sounds/game). */
    abstract String track();

    /** One-line rules for the lobby panel. */
    abstract String rules();

    /** A new round starts: build the course from this seed and put yourself at the start. */
    abstract void newRound(long seed);

    /** Your own simulation while you play. Call {@link #out()} when you're knocked out. */
    abstract void step(float dt);

    /** Everything you need the others to see (position, pose...). */
    abstract void writeState(Map<String, Object> st);

    /** Draws the scene: you and every ghost. */
    abstract void drawScene(float dt);

    /** Your score in this round (ties are broken by it when everyone is out). */
    abstract float score();

    // ------------------------------------------------------------------ flow

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void onGuiClosed() {
        GameSound.close();
        if (!(mc.currentScreen instanceof PartyGame)) room.close();
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) { if (!GameSound.click(this, mx, my)) gameClick(button); }

    /** Clicks while playing. */
    void gameClick(int button) {}

    @Override
    protected void keyTyped(char c, int key) {
        if (GameSound.key(key)) return;
        if (key == Keyboard.KEY_ESCAPE) { room.close(); mc.displayGuiScreen(parent); return; }
        if (key == Keyboard.KEY_SPACE && (phase == LOBBY || phase == FINISHED) && room.leader()) room.start(gameId(), new Random().nextLong());
        else gameKey(c, key);
    }

    /** Keys while playing. */
    void gameKey(char c, int key) {}

    protected void out() {
        if (phase != PLAYING) return;
        phase = OUT;
        GameSound.play("hit", 0.8f, 1f);
        GameSound.play("fall", 0.6f, 1f);
        sendNow();
    }

    /** Shares your state right away (otherwise about 12 times a second). */
    void sendNow() {
        Map<String, Object> st = new HashMap<String, Object>();
        st.put("n", myName);
        st.put("r", round);
        st.put("alive", phase == PLAYING || phase == COUNTDOWN);
        st.put("sc", score());
        if (phase == PLAYING || phase == COUNTDOWN || phase == OUT) writeState(st);
        room.post(st);
        lastPost = System.currentTimeMillis();
    }

    private void listen() {
        long now = System.currentTimeMillis();
        Map<String, Map<String, Object>> o = room.others();
        for (String uid : new ArrayList<String>(ghosts.keySet())) if (!o.containsKey(uid)) ghosts.remove(uid);
        for (Map.Entry<String, Map<String, Object>> e : o.entrySet()) {
            Ghost g = ghosts.get(e.getKey());
            if (g == null) { g = new Ghost(); g.uid = e.getKey(); ghosts.put(g.uid, g); g.heardAt = now; }
            Map<String, Object> st = e.getValue();
            long t = GameRoom.l(st, "t");
            if (t != g.lastT) { g.lastT = t; g.heardAt = now; }
            g.st = st;
            g.name = GameRoom.s(st, "n");
            g.round = GameRoom.l(st, "r");
            boolean was = g.alive;
            g.alive = GameRoom.b(st, "alive") && now - g.heardAt < 6000;     // gone quiet for 6 s = left
            if (was && !g.alive && g.round == round && (phase == PLAYING || phase == OUT)) GameSound.play("low", 0.7f, 0.8f);
            g.score = GameRoom.f(st, "sc");
        }
        // a new round from the leader
        if (room.round() > round && gameId().equals(room.game())) {
            round = room.round();
            rnd = new Random(room.seed());
            newRound(room.seed());
            phase = COUNTDOWN;
            countdown = COUNT;
            roundTime = 0;
            winner = "";
        }
    }

    /** Ghosts playing this round. */
    protected List<Ghost> inRound() {
        List<Ghost> l = new ArrayList<Ghost>();
        for (Ghost g : ghosts.values()) if (g.round == round && round > 0) l.add(g);
        return l;
    }

    private void checkEnd() {
        if (phase != PLAYING && phase != OUT) return;
        List<Ghost> rivals = inRound();
        int alive = phase == PLAYING ? 1 : 0;
        Ghost lastGhost = null;
        for (Ghost g : rivals) if (g.alive) { alive++; lastGhost = g; }
        boolean together = !rivals.isEmpty();
        if (together && alive <= 1 && roundTime > 1.5f) {
            if (alive == 1) winner = phase == PLAYING ? myName : lastGhost.name;
            else {                                       // everyone out in the same moment: best score wins
                float best = score(); winner = myName;
                for (Ghost g : rivals) if (g.score > best) { best = g.score; winner = g.name; }
            }
            finish();
        } else if (!together && phase == OUT) { winner = ""; finish(); }
    }

    private void finish() {
        boolean wasPlaying = phase == PLAYING;
        phase = FINISHED;
        if (wasPlaying) sendNow();
        if (!winner.isEmpty()) GameSound.play(myName.equals(winner) ? "win" : "low", 0.8f, myName.equals(winner) ? 1f : 0.6f);
        onFinish(myName.equals(winner));
    }

    /** The round is over (you won it or not). */
    void onFinish(boolean won) {}

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        GameSound.music(track());
        listen();
        if (phase == COUNTDOWN) {
            int before = (int) Math.ceil(countdown);
            if (countdown == COUNT) GameSound.play("start", 0.5f, 0.8f);
            countdown -= dt;
            if (countdown <= 0) { phase = PLAYING; GameSound.play("start", 0.6f, 1.6f); }
            else if ((int) Math.ceil(countdown) < before) GameSound.play("start", 0.5f, 0.8f);
        }
        if (phase == PLAYING || phase == OUT) { roundTime += dt; step(dt); }
        checkEnd();
        if (now - lastPost > (phase == PLAYING || phase == OUT ? 80 : 700)) sendNow();
        drawScene(dt);
        drawHud();
        GameSound.draw(this, mouseX, mouseY);
    }

    private void drawHud() {
        FontRenderer fr = fontRendererObj;
        fr.drawStringWithShadow(title() + (room.shared() ? "  §7party of " + (ghosts.size() + 1) : "  §7solo"), 8, 8, 0xFFFFFF);
        // the scoreboard: who's still in
        int y = 22;
        fr.drawStringWithShadow((phase == PLAYING || phase == COUNTDOWN ? "§a● " : "§8● ") + "§f" + myName + " §7" + (int) score(), 8, y, 0xFFFFFF);
        for (Ghost g : ghosts.values()) {
            y += 11;
            boolean playing = g.round == round && round > 0;
            fr.drawStringWithShadow((playing && g.alive ? "§a● " : "§8● ") + "§7" + g.name + (playing ? " " + (int) g.score : " §8(waiting)"), 8, y, 0xFFFFFF);
        }
        if (phase == LOBBY) {
            String who = room.leader() ? "Press Space to start" : "Waiting for the party leader";
            String line = rules() + (room.shared() ? "" : SunNet.SOON ? "   §7Playing with friends: coming soon." : "   §7Party up in Constellations to play with friends.");
            Panel.center(this, who, line);
        } else if (phase == COUNTDOWN) {
            Panel.center(this, String.valueOf((int) Math.ceil(countdown)), rules());
        } else if (phase == OUT) {
            String s = "§7You're out. Watching the others...";
            fr.drawStringWithShadow(s, width / 2f - fr.getStringWidth(s) / 2f, height - 40, 0xFFFFFF);
        } else if (phase == FINISHED) {
            String head = winner.isEmpty() ? "Game over" : myName.equals(winner) ? "§6You win!" : "§e" + winner + " wins";
            String line = "Score " + (int) score() + "   §7" + (room.leader() ? "Space: play again, Esc: leave" : "Waiting for the leader, Esc: leave");
            Panel.center(this, head, line);
        }
    }

    // ------------------------------------------------------------------ helpers

    /** A skin for someone's Minecraft name. */
    static Skins.Entry skin(String name) { return Skins.get(name); }

    /** Smoothly moves {@code cur} toward {@code target}. */
    static float ease(float cur, float target, float dt, float speed) { return cur + (target - cur) * Math.min(1, dt * speed); }

    static void rect(int x0, int y0, int x1, int y1, int c) { Gui.drawRect(x0, y0, x1, y1, c); }
}
