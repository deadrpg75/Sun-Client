package com.sunclient.ui;

import com.sunclient.net.GameRoom;
import com.sunclient.net.SunNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A minigame for your SunNet party, as on 1.8.9. Everyone runs the same course (the leader's seed) on their own
 * computer and sees the others as ghosts; the round ends when one player is left (or, alone, when you're out).
 * Parties are coming soon, so for now you play solo; the leader (you) starts each round with Space.
 */
public abstract class PartyGame extends SunScreen {
    static final int LOBBY = 0, COUNTDOWN = 1, PLAYING = 2, OUT = 3, FINISHED = 4;
    private static final float COUNT = 3f;

    /** Someone else in the room, as last heard. */
    static final class Ghost {
        String uid, name = "";
        Map<String, Object> st = new HashMap<>();
        long round, heardAt, lastT;
        boolean alive;
        float score;
    }

    protected final GameRoom room;
    protected final String myName;
    protected final Map<String, Ghost> ghosts = new HashMap<>();
    protected final Scene3D scene = new Scene3D();
    protected int phase = LOBBY;
    protected long round;
    protected Random rnd = new Random();
    protected float countdown, roundTime;
    protected String winner = "";
    private long last = System.currentTimeMillis(), lastPost;

    PartyGame(Screen parent) {
        super(parent);
        SunNet net = SunNet.current();
        room = net != null && net.signedIn() ? net.room() : SunNet.soloRoom();
        String n;
        try { n = Minecraft.getInstance().getUser().getName(); } catch (Exception e) { n = "You"; }
        myName = n;
    }

    abstract String gameId();
    abstract String title();
    /** The game's music (assets/sunclient/sounds/game). */
    abstract String track();
    abstract String rules();
    /** A new round starts: build the course from this seed and put yourself at the start. */
    abstract void newRound(long seed);
    /** Your own simulation while you play. Call {@link #out()} when you're knocked out. */
    abstract void step(float dt);
    abstract void writeState(Map<String, Object> st);
    abstract void drawScene(float dt);
    abstract float score();

    @Override protected void drawBackdrop() {}

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void removed() { GameSound.close(); room.close(); super.removed(); }

    @Override
    protected void onEmptyClick(int mouseX, int mouseY, int button) { gameClick(button); }

    void gameClick(int button) {}

    @Override
    protected void keyTyped(char c, int key) {
        if (GameSound.key(key)) return;
        if (key == Keyboard.KEY_ESCAPE) { back(); return; }
        if (key == Keyboard.KEY_SPACE && (phase == LOBBY || phase == FINISHED) && room.leader()) room.start(gameId(), new Random().nextLong());
        else gameKey(c, key);
    }

    void gameKey(char c, int key) {}

    /** Test hook (AutoTest): starts a round as Space would. */
    public void testStart() { if (room.leader()) room.start(gameId(), 12345L); }

    /** Test hook (AutoTest): a key press. */
    public void testKey(int key) { keyTyped((char) 0, key); }

    protected void out() {
        if (phase != PLAYING) return;
        phase = OUT;
        GameSound.play("hit", 0.8f, 1f);
        GameSound.play("fall", 0.6f, 1f);
        sendNow();
    }

    void sendNow() {
        Map<String, Object> st = new HashMap<>();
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
        for (String uid : new ArrayList<>(ghosts.keySet())) if (!o.containsKey(uid)) ghosts.remove(uid);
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
            g.alive = GameRoom.b(st, "alive") && now - g.heardAt < 6000;
            if (was && !g.alive && g.round == round && (phase == PLAYING || phase == OUT)) GameSound.play("low", 0.7f, 0.8f);
            g.score = GameRoom.f(st, "sc");
        }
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

    protected List<Ghost> inRound() {
        List<Ghost> l = new ArrayList<>();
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
            else {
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
    }

    @Override
    protected void render(float pt) {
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
        GameSound.buttons(this);
    }

    private void drawHud() {
        Text.draw(title() + (room.shared() ? "  ·  party of " + (ghosts.size() + 1) : "  ·  solo"), 14, 12, 8, Text.SEMIBOLD, 0xFFFFFFFF);
        float y = 26;
        dot(14, y, phase == PLAYING || phase == COUNTDOWN);
        Text.draw(myName + "  " + (int) score(), 22, y, 7, Text.MEDIUM, 0xFFFFFFFF);
        for (Ghost g : ghosts.values()) {
            y += 11;
            boolean playing = g.round == round && round > 0;
            dot(14, y, playing && g.alive);
            Text.draw(g.name + (playing ? "  " + (int) g.score : "  (waiting)"), 22, y, 7, Text.REGULAR, 0xFFD4DAE0);
        }
        if (phase == LOBBY) {
            String who = room.leader() ? "Press Space to start" : "Waiting for the party leader";
            GameKit.banner(this, who, rules() + (room.shared() ? "" : "  Playing with friends: coming soon."));
        } else if (phase == COUNTDOWN) {
            GameKit.banner(this, String.valueOf((int) Math.ceil(countdown)), rules());
        } else if (phase == OUT) {
            String s = "You're out. Watching the others...";
            Text.draw(s, width / 2f - Text.width(s, 8, Text.REGULAR) / 2f, height - 40, 8, Text.REGULAR, 0xFFD4DAE0);
        } else if (phase == FINISHED) {
            String head = winner.isEmpty() ? "Game over" : myName.equals(winner) ? "You win!" : winner + " wins";
            GameKit.banner(this, head, "Score " + (int) score() + "   ·   " + (room.leader() ? "Space: play again, Esc: leave" : "Waiting for the leader, Esc: leave"));
        }
    }

    private static void dot(float x, float y, boolean on) {
        RenderUtil.roundedRect(x, y + 1.5f, 5, 5, 2.5f, on ? 0xFF55DD66 : 0xFF555A60);
    }

    static PlayerSkin skin(String name) { return com.sunclient.util.Skins.of(name); }

    static float ease(float cur, float target, float dt, float speed) { return cur + (target - cur) * Math.min(1, dt * speed); }
}
