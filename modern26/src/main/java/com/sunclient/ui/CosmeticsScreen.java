package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.util.Cosmetics;
import com.sunclient.util.Skins;
import com.sunclient.net.SunNet;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Cosmetics, a tab of the Right Shift menu: your cape, the ☀ next to your name tag and its colour, where the Sun Client
 * button sits in your inventory, and whether you see other players' Sun Client icons and capes. Your look is published
 * through SunNet, so other signed-in Sun Client players see it.
 */
public class CosmeticsScreen extends SunSettingsScreen {
    private final ClientSettings s = ClientSettings.get();
    private static Model.Simple wide, slim;
    private final Turntable turn = new Turntable();
    private long last = System.nanoTime();

    public CosmeticsScreen(Screen parent) { super(parent, true); }

    @Override protected String menuTab() { return "Cosmetics"; }

    private static final String[] CATS = {"Capes", "Name tag", "Inventory", "Other players", "Outfit"};
    private int cat;
    private String focus;           // the cape the headline shows (hovered, else the one you wear)

    private java.util.List<String[]> owned() {
        java.util.List<String[]> list = new java.util.ArrayList<String[]>();
        list.addAll(Cosmetics.capes());
        return list;
    }

    private static final String[] BLURB = {
            "none", "Nothing on your back. Clean and quick.",
            "dawn", "Gold into coral, the first light over the hills.",
            "dusk", "Deep indigo fading to violet, for late sessions.",
            "horizon", "Sky blue meeting a peach sunset.",
            "blossom", "Cherry petals in soft pink, straight from the grove.",
            "solstice", "Black and burnished gold for the longest day.",
            "eclipse", "A dark corona with a gold rim.",
            "ember", "Hot orange cooling into deep red.",
            "tide", "Cyan surf rolling into the deep."};

    private static String blurb(String id) {
        for (int i = 0; i < BLURB.length; i += 2) if (BLURB[i].equals(id)) return BLURB[i + 1];
        return "A Sun Client cape.";
    }

    @Override
    protected void render(float pt) {
        float top = menuBar();
        float pad = 16, bottomH = 98;
        float colY = top + 6;

        // right: categories
        float catW = 104, catX = width - pad - catW;
        for (int i = 0; i < CATS.length; i++) {
            final int k = i;
            float cy = colY + i * 24;
            boolean sel = cat == i;
            boolean over = hit(catX, cy, catW, 20, new Runnable() { public void run() { cat = k; scrollTarget = 0; } });
            float f = fade("cat" + i, over);
            if (sel || f > 0.02f) Shape.box(catX, cy, catW, 20, Look.r(10), sel ? 0x24FFFFFF : Theme.alpha(0xFFFFFF, Math.round(0x12 * f)));
            Text.draw(CATS[i], catX + 10, cy + (20 - Text.height(7.5f)) / 2f, 7.5f, sel ? Text.SEMIBOLD : Text.MEDIUM, sel ? 0xFFFFF3EA : 0xFFD6C6D2);
            String n = i == 0 ? String.valueOf(owned().size()) : i == 1 ? "2" : i == 2 ? "1" : i == 3 ? "2" : String.valueOf(worn());
            if (com.sunclient.cosmetic.Catalog.SOON && (i == 0 || i == 4)) n = "Soon";
            Text.right(n, catX + catW - 10, cy + (20 - Text.height(7)) / 2f, 7, Text.MEDIUM, 0xFF9D8F9E);
        }
        SunNet n = SunNet.current();
        boolean live = n != null && n.signedIn();
        float ly = colY + CATS.length * 24 + 8;
        Shape.circle(catX + 13, ly + 5, 2.4f, live ? Theme.OK : Theme.INK_FAINT);
        Text.draw(live ? "Others see these" : "Only you see these", catX + 20, ly + 1, 6.5f, Text.SEMIBOLD, 0xFFE9DCE4);
        Text.draw(live ? "Synced through SunNet" : SunNet.SOON ? "Others: coming soon" : "Sign in to SunNet", catX + 20, ly + 10, 6, Text.REGULAR, 0xFFB4A6B4);
        float dy = ly + 24;
        boolean door = !com.sunclient.cosmetic.Catalog.SOON && hit(catX, dy, catW, 18, () -> mc.gui.setScreen(new SunmarketScreen(parent)));
        if (!com.sunclient.cosmetic.Catalog.SOON) {
            float df = fade("door", door);
            Shape.box(catX, dy, catW, 18, Look.r(9), Theme.alpha(0xFFFFFF, 0x0C + Math.round(0x14 * df)), Theme.alpha(0xFFFFFF, 0x06 + Math.round(0x10 * df)), 0.5f, 0x30FFFFFF);
            Text.centered("Sunmarket  →", catX + catW / 2f, dy + (18 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Look.soft());
        }

        // middle: the preview card
        float pw = 140, ph = height - colY - bottomH - 10, px = catX - 14 - pw;
        preview(px, colY, pw, ph);

        // left: the headline
        float hx = pad + 4, hw = px - hx - 18, hy = colY + 8;
        if (closed()) closedHeadline(hx, hy, hw);
        else if (cat == 0) headline(hx, hy, hw); else settingsHeadline(hx, hy, hw);

        // bottom: the collection or the settings of the category
        float by = height - bottomH - 4;
        if (closed()) scrollMax = 0;
        else if (cat == 0) collection(pad, by, width - pad * 2, bottomH);
        else {
            float x = pad, w = width - pad * 2;
            clip(x - 2, by, w + 4, bottomH);
            float y = by - scroll + 4;
            if (cat == 1) {
                y = row(x, y, w, "Sun Client icon", "A sun icon in front of your name, seen by Sun Client players.", toggleControl("icon", s.nametagIcon, new Runnable() {
                    public void run() { s.nametagIcon = !s.nametagIcon; s.persist(); } }));
                y = row(x, y, w, "Icon colour", "The colour of your sun icon.", new Control() {
                    public void draw(float rx, float ry, float rw) { colours(rx, ry); }
                    public float width() { return Cosmetics.ICON_COLORS.length * 19 - 3; }
                });
            } else if (cat == 2) {
                y = row(x, y, w, "Sun Client button", "The sun by your inventory opens this menu.", new Control() {
                    public void draw(float rx, float ry, float rw) { chips("inv", Cosmetics.INV_SPOTS, s.invIcon, rx, ry, new Pick() {
                        public void pick(String v) { s.invIcon = v; s.persist(); } }); }
                    public float width() { return chipsWidth(Cosmetics.INV_SPOTS); }
                });
            } else if (cat == 4) {
                for (final com.sunclient.cosmetic.Slot sl : com.sunclient.cosmetic.Slot.values()) {
                    if (sl == com.sunclient.cosmetic.Slot.CAPE) continue;
                    com.sunclient.cosmetic.Cosmetic on = com.sunclient.cosmetic.Catalog.worn(sl);
                    y = row(x, y, w, sl.plural, on == null ? "Nothing" : on.name, new Control() {
                        public void draw(float rx, float ry, float rw) { cycler(sl, rx, ry); }
                        public float width() { return 120; }
                    });
                }
            } else if (SunNet.SOON) {
                y = row(x, y, w, "Their icons", "The sun icon by other Sun Client players' names.", soon());
                y = row(x, y, w, "Their capes", "Sun Client capes on other players.", soon());
            } else {
                y = row(x, y, w, "Their icons", "The sun icon by other Sun Client players' names.", toggleControl("others", s.othersIcons, new Runnable() {
                    public void run() { s.othersIcons = !s.othersIcons; s.persist(); } }));
                y = row(x, y, w, "Their capes", "Sun Client capes on other players.", toggleControl("ocapes", s.othersCapes, new Runnable() {
                    public void run() { s.othersCapes = !s.othersCapes; s.persist(); } }));
            }
            unclip();
            scrollMax = Math.max(0, y + scroll - (by + bottomH) + 6);
        }
    }

    /** Capes and outfits aren't open yet. */
    private boolean closed() { return com.sunclient.cosmetic.Catalog.SOON && (cat == 0 || cat == 4); }

    private void closedHeadline(float x, float y, float w) {
        Text.draw(cat == 0 ? "CAPES" : "OUTFIT", x, y, 6.5f, Text.BOLD, Look.kicker());
        Text.draw("Coming soon", x, y + 11, 26, Text.DISPLAY, 0xFFFFF3EA);
        float ty = y + 13 + 26 * 1.1f;
        for (String line : Text.wrap("Capes, wings, pets and more arrive in a later update. What you already picked stays saved.", Math.min(w, 200), 8, Text.REGULAR)) {
            Text.draw(line, x, ty, 8, Text.REGULAR, 0xFFD6C6D2);
            ty += 11.5f;
        }
    }

    private void headline(float x, float y, float w) {
        String id = focus != null ? focus : com.sunclient.cosmetic.Catalog.cape();
        focus = null;
        String[] c = null;
        for (String[] k : Cosmetics.capes()) if (k[0].equals(id)) c = k;
        boolean wearing = id.equals(s.cape);
        Text.draw("none".equals(id) ? "LOCKER" : "LOCKER · CAPE", x, y, 6.5f, Text.BOLD, Look.kicker());
        float ts = 30;
        String title = c == null ? "No cape" : c[1];
        while (ts > 16 && Text.width(title, ts, Text.DISPLAY) > w) ts -= 2;
        Text.draw(title, x, y + 11, ts, Text.DISPLAY, 0xFFFFF3EA);
        float ty = y + 13 + ts * 1.1f;
        for (String line : Text.wrap(blurb(id), Math.min(w, 190), 8, Text.REGULAR)) {
            Text.draw(line, x, ty, 8, Text.REGULAR, 0xFFD6C6D2);
            ty += 11.5f;
        }
        final String pick = id;
        pill(x, ty + 8, wearing ? "Equipped" : "Equip", true, wearing ? null : new Runnable() { public void run() { s.cape = pick; s.persist(); } });
    }

    private void settingsHeadline(float x, float y, float w) {
        String[][] t = {null,
                {"NAME TAG", "Your sun", "A small sun in front of your name, in the colour you pick. Sun Client players see it in game and in the tab list."},
                {"INVENTORY", "The sun button", "Where the button that opens this menu sits when your inventory is open."},
                {"OTHER PLAYERS", "What you see", "Show or hide other Sun Client players' icons, capes and outfits."},
                {"OUTFIT", "Your look", "Wings, halos, headphones, eyewear, bandanas, scarves, gloves, shoes, auras and your pet. Get more in the Sunmarket."}};
        Text.draw(t[cat][0], x, y, 6.5f, Text.BOLD, Look.kicker());
        Text.draw(t[cat][1], x, y + 11, 26, Text.DISPLAY, 0xFFFFF3EA);
        float ty = y + 13 + 26 * 1.1f;
        for (String line : Text.wrap(t[cat][2], Math.min(w, 200), 8, Text.REGULAR)) {
            Text.draw(line, x, ty, 8, Text.REGULAR, 0xFFD6C6D2);
            ty += 11.5f;
        }
    }

    private static int worn() {
        int n = 0;
        for (com.sunclient.cosmetic.Slot sl : com.sunclient.cosmetic.Slot.values())
            if (sl != com.sunclient.cosmetic.Slot.CAPE && com.sunclient.cosmetic.Catalog.worn(sl) != null) n++;
        return n;
    }

    /** ‹ name › : steps through what you own in a slot (and nothing). */
    private void cycler(final com.sunclient.cosmetic.Slot sl, float x, float y) {
        final java.util.List<com.sunclient.cosmetic.Cosmetic> own = new java.util.ArrayList<>();
        own.add(null);
        for (com.sunclient.cosmetic.Cosmetic c : com.sunclient.cosmetic.Catalog.of(sl)) if (com.sunclient.cosmetic.Catalog.owned(c)) own.add(c);
        com.sunclient.cosmetic.Cosmetic on = com.sunclient.cosmetic.Catalog.worn(sl);
        final int at = Math.max(0, own.indexOf(on));
        for (int d = -1; d <= 1; d += 2) {
            final int dir = d;
            float bx = d < 0 ? x : x + 104;
            boolean over = hit(bx, y, 16, 16, new Runnable() { public void run() {
                com.sunclient.cosmetic.Cosmetic c = own.get((at + dir + own.size()) % own.size());
                com.sunclient.cosmetic.Catalog.wear(sl, c == null ? null : c.id);
            } });
            float f = fade("cyc" + sl.id + d, over);
            Shape.box(bx, y, 16, 16, 8, Theme.alpha(0xFFFFFF, 0x14 + Math.round(0x20 * f)));
            Text.centered(d < 0 ? "‹" : "›", bx + 8, y + (16 - Text.height(9)) / 2f, 9, Text.SEMIBOLD, 0xFFFFF3EA);
        }
        String name = on == null ? "None" : on.name;
        Text.centered(Text.trim(name, 82, 7.5f, Text.MEDIUM), x + 60, y + (16 - Text.height(7.5f)) / 2f, 7.5f, Text.MEDIUM, 0xFFFFF3EA);
    }

    /** A pill button: primary = warm gradient with a glow, else glass. */
    private void pill(float x, float y, String label, boolean primary, Runnable action) {
        float h = 20, w = Text.width(label, 8, Text.SEMIBOLD) + 30;
        boolean over = action != null && hit(x, y, w, h, action);
        float f = fade("pill" + label, over);
        if (primary) {
            Look.primary(x, y, w, h, f);
            Text.centered(label, x + w / 2f, y + (h - Text.height(8)) / 2f, 8, Text.SEMIBOLD, Look.ink());
        } else {
            Look.secondary(x, y, w, h, f);
            Text.centered(label, x + w / 2f, y + (h - Text.height(8)) / 2f, 8, Text.SEMIBOLD, 0xFFFFF3EA);
        }
    }

    /** Your capes as cards along the bottom; hovering one puts it in the headline, clicking wears it. */
    private void collection(float x, float y, float w, float h) {
        java.util.List<String[]> list = owned();
        Text.draw("Your capes", x + 2, y, 10, Text.DISPLAY, 0xFFFFF3EA);
        Text.draw(list.size() + " items", x + 6 + Text.width("Your capes", 10, Text.DISPLAY), y + 2.5f, 7, Text.REGULAR, 0xFFBFB0BF);
        float cy = y + 17, ch = h - 19, gap = 8;
        int nCards = Math.max(list.size(), 6);
        float cw = Math.min(86, (w - gap * (nCards - 1)) / nCards);
        for (int i = 0; i < list.size(); i++) {
            final String[] c = list.get(i);
            float cx = x + i * (cw + gap);
            boolean sel = c[0].equals(s.cape);
            boolean over = hit(cx, cy, cw, ch, new Runnable() { public void run() { s.cape = c[0]; s.persist(); } });
            if (over) focus = c[0];
            float f = fade("cape" + c[0], over), lift = f * 2;
            Look.card(cx, cy - lift, cw, ch, 10, sel ? 1 : 0, f);
            // art: the cape's two colours as a dusk tile with the cape on it
            float ax = cx + 4, ay = cy - lift + 4, aw = cw - 8, ah = ch - 24;
            int c1 = c[2].isEmpty() ? 0xFF2B2433 : 0xFF000000 | Integer.parseInt(c[2], 16);
            int c2 = c[3].isEmpty() ? 0xFF15111B : 0xFF000000 | Integer.parseInt(c[3], 16);
            Shape.box(ax, ay, aw, ah, Look.r(7), RenderUtil.lerpColor(c1, 0xFF000000, 0.25f), RenderUtil.lerpColor(c2, 0xFF000000, 0.45f), 0, 0);
            Identifier tex = Cosmetics.capeTexture(c[0]);
            if (tex != null) { float sh = ah - 12 + f * 2; capeSwatch(tex, ax + aw / 2f - sh * 10 / 32f, ay + (ah - sh) / 2f, sh); }
            else Icons.close(ax + aw / 2f, ay + ah / 2f, 0xFF9D8F9E);
            if (sel) {
                float bw = Text.width("ON", 5.5f, Text.BOLD) + 8;
                Shape.box(ax + 4, ay + 4, bw, 10, 5, 0xD0000000);
                Text.centered("ON", ax + 4 + bw / 2f, ay + 4 + (10 - Text.height(5.5f)) / 2f, 5.5f, Text.BOLD, 0xFFA7F3D0);
            }
            Text.draw(Text.trim(c[1], cw - 10, 7.5f, Text.SEMIBOLD), cx + 6, cy - lift + ch - 15, 7.5f, Text.SEMIBOLD, sel ? Look.soft() : 0xFFFFF3EA);
        }
    }

    private void preview(float x, float y, float w, float h) {
        Shape.shadow(x, y + 6, w, h, Look.r(16), 18, 0x60000000);
        Shape.box(x, y, w, h, Look.r(16), 0xFF2B1A3D, 0xFF0C0A14, 0.6f, 0x24FFFFFF);
        Shape.glow(x + w / 2f, y + h * 0.42f, w * 0.22f, w * 0.35f, Theme.alpha(Look.lo(), 0x48));
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float yaw = turn.frame(hover(x, y, w, h), mouseDown, mx, dt);
        Identifier cape = Cosmetics.capeTexture(focus != null ? focus : com.sunclient.cosmetic.Catalog.cape());

        String name = mc.getUser().getName();
        float tagY = y + 10;
        float nw = Text.width(name, 7.5f, Text.SEMIBOLD), iw = s.nametagIcon ? 11 : 0, tw = nw + iw + 12;
        Shape.box(x + (w - tw) / 2f, tagY, tw, 13, 6.5f, 0x66000000);
        if (s.nametagIcon) RenderUtil.icon("solar", x + (w - tw) / 2f + 5, tagY + 2.5f, 8, Cosmetics.iconColor(s.iconColor));
        Text.draw(name, x + (w - tw) / 2f + 6 + iw, tagY + (13 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, 0xFFFFFFFF);

        if (wide == null) {
            wide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
            slim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
        }
        PlayerSkin skin = Skins.mine();
        float all = h - 38, ph = Preview.fit(com.sunclient.cosmetic.Catalog.mine(), w, all), pw = ph / 2f, px = x + (w - pw) / 2f, py = tagY + 15 + all - ph;
        Shape.box(x + w / 2f - pw * 0.45f, py + ph - 2, pw * 0.9f, 4, 2, 0x40000000);
        if (skin != null) {
            Model.Simple model = skin.model() == PlayerModelType.SLIM ? slim : wide;
            Preview.pose(model, null, (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f, cape);
            RenderUtil.G.pose().pushMatrix();
            RenderUtil.G.pose().identity();
            int x0 = (int) realX(px), y0 = (int) realY(py), x1 = (int) realX(px + pw), y1 = (int) realY(py + ph);
            Preview.figure(RenderUtil.G, model, skin.body().texturePath(), 0.97f * (y1 - y0) / 2.125f, yaw, (x0 + x1) / 2f, y1);
            RenderUtil.G.pose().popMatrix();
        }
        Text.centered(turn.hint(), x + w / 2f, y + h - 12, 6, Text.MEDIUM, 0xB0E9DCCF);
    }

    /** The back of a cape texture (10 x 16 at 12, 1 in the 64 x 32 layout), drawn h tall. */
    static void capeSwatch(Identifier tex, float x, float y, float h) {
        float sc = h / 16f;
        RenderUtil.G.pose().pushMatrix();
        RenderUtil.G.pose().translate(x, y);
        RenderUtil.G.pose().scale(sc, sc);
        RenderUtil.G.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, tex, 0, 0, 12, 1, 10, 16, 64, 32, 0xFFFFFFFF);
        RenderUtil.G.pose().popMatrix();
    }

    // ------------------------------------------------------------------ pickers

    private void colours(float x, float y) {
        for (int i = 0; i < Cosmetics.ICON_COLORS.length; i++) {
            final String c = Cosmetics.ICON_COLORS[i];
            float cx = x + i * 19 + 8, cy = y + 8;
            boolean sel = c.equals(s.iconColor);
            hit(cx - 8, cy - 8, 16, 16, () -> { s.iconColor = c; s.persist(); });
            if (sel) RenderUtil.circle(cx, cy, 7.5f, Theme.ACCENT);
            RenderUtil.circle(cx, cy, sel ? 6 : 6.5f, Theme.alpha(0x000000, 0x40));
            RenderUtil.circle(cx, cy, 5.5f, Cosmetics.iconColor(c));
        }
    }

    @Override
    public void removed() { s.persist(); }
}
