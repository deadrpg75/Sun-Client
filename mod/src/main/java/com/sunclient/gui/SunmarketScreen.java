package com.sunclient.gui;

import com.sunclient.config.ClientSettings;
import com.sunclient.gui.lobby.Capes;
import com.sunclient.gui.lobby.Looks;
import com.sunclient.gui.lobby.Store;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * The Sunmarket in game (Right Shift → Sunmarket, or the Locker's door): a big headline for the picked item with its
 * price, a preview of you wearing it, categories on the right and the category's items as cards along the bottom.
 * Items come from assets/sun/store/shop.json, like the lobby's Sunmarket.
 */
public class SunmarketScreen extends SunScreen {
    private static final String[][] CATS = {{"featured", "Featured"}, {"bundle", "Bundles"}, {"cape", "Capes"}, {"wings", "Wings"},
            {"halo", "Halos"}, {"headphones", "Headphones"}, {"eyewear", "Eyewear"}, {"bandana", "Bandanas"}, {"scarf", "Scarves"},
            {"gloves", "Gloves"}, {"shoes", "Shoes"}, {"aura", "Auras"}, {"pet", "Pets"}, {"petemote", "Pet emotes"}};

    /** The side list's sections: indices into CATS. */
    private static final String[] GROUP_NAMES = {"Shop", "Look", "Pets"};
    private static final int[][] GROUPS = {{0, 1}, {2, 3, 4, 5, 6, 7, 8, 9, 10, 11}, {12, 13}};

    private static int groupOf(int c) {
        for (int g = 0; g < GROUPS.length; g++) for (int i : GROUPS[g]) if (i == c) return g;
        return 0;
    }

    private int groupCount(int g) {
        int n = 0;
        for (int i : GROUPS[g]) n += items(i).size();
        return n;
    }

    /** The first category in a section that has items (or the section's first one when all are empty). */
    private int firstIn(int g) {
        for (int i : GROUPS[g]) if (!items(i).isEmpty()) return i;
        return GROUPS[g][0];
    }

    private void navRow(String key, String label, int count, float x, float y, float w, float h, boolean sel, float ts, Runnable click) {
        boolean over = hit(x, y, w, h, click);
        float f = fade(key, over);
        if (sel || f > 0.02f) Shape.box(x, y, w, h, Look.r(h / 2f), sel ? 0x24FFFFFF : Theme.alpha(0xFFFFFF, Math.round(0x12 * f)));
        Text.draw(label, x + 10, y + (h - Text.height(ts)) / 2f, ts, sel ? Text.SEMIBOLD : Text.MEDIUM, sel ? 0xFFFFF3EA : 0xFFD6C6D2);
        Text.right(String.valueOf(count), x + w - 10, y + (h - Text.height(ts - 0.5f)) / 2f, ts - 0.5f, Text.MEDIUM, 0xFF9D8F9E);
    }

    private final ClientSettings s = ClientSettings.get();
    private int cat;
    private Store.Item picked, hovered;
    private float rowScroll, rowTarget, rowMax;
    private final Turntable turn = new Turntable();
    private long last = System.nanoTime();
    private String toast;
    private long toastAt;

    public SunmarketScreen(GuiScreen parent) { super(parent); }

    @Override protected boolean panel() { return true; }
    @Override protected String menuTab() { return "Cosmetics"; }

    private List<Store.Item> items(int c) {
        List<Store.Item> out = new ArrayList<Store.Item>();
        String k = CATS[c][0];
        for (Store.Item i : Store.items()) if (k.equals("featured") ? i.featured : k.equals(i.kind)) out.add(i);
        return out;
    }

    private boolean owned(Store.Item i) {
        if (s.unlocked.contains("shop:" + i.name)) return true;
        com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(i.look.trim());
        if (c != null) return com.sunclient.cosmetic.Catalog.owned(c);
        String cape = i.part("cape");
        if (!"cape".equals(i.kind) || cape.isEmpty()) return s.unlocked.contains(i.kind + ":" + i.name);
        return s.unlocked.contains("cape:" + cape);
    }

    /** Unlocks an item and everything in it (free while the Sunmarket has no payments). */
    private void unlock(Store.Item it) {
        java.util.List<String> keys = new java.util.ArrayList<String>();
        keys.add("shop:" + it.name);
        for (String part : it.look.split(",")) {
            String k = part.trim();
            if (com.sunclient.cosmetic.Catalog.get(k) != null) keys.add(k);
        }
        for (String k : keys) if (!s.unlocked.contains(k)) s.unlocked.add(k);
        s.save();
    }

    static int rarity(String r) {
        if ("Solar".equals(r)) return 0xFFFFE08A;
        if ("Legendary".equals(r)) return 0xFFFFB36B;
        if ("Epic".equals(r)) return 0xFFC4A5FF;
        if ("Rare".equals(r)) return 0xFF8CC8FF;
        return 0xFFD6C6D2;
    }

    private static String icon(String kind) {
        if ("cape".equals(kind)) return "cape";
        if ("crosshair".equals(kind)) return "crosshair";
        if ("sky".equals(kind)) return "skybeat";
        if ("spawn".equals(kind)) return "gravity";
        if ("bundle".equals(kind)) return "solar_flare";
        return "cosmetics";
    }

    private static String kindName(String kind) {
        for (String[] c : CATS) if (c[0].equals(kind)) return c[1].endsWith("s") ? c[1].substring(0, c[1].length() - 1) : c[1];
        return kind;
    }

    @Override
    protected void render(float pt) {
        float top = menuBar();
        if (com.sunclient.cosmetic.Catalog.SOON) {
            Text.draw("SUNMARKET", 20, top + 14, 6.5f, Text.BOLD, Look.kicker());
            Text.draw("Coming soon", 20, top + 25, 26, Text.DISPLAY, 0xFFFFF3EA);
            Text.draw("Capes, wings, pets and more arrive in a later update.", 20, top + 58, 8, Text.REGULAR, 0xFFD6C6D2);
            return;
        }
        float pad = 16, bottomH = 98, colY = top + 6;
        List<Store.Item> list = items(cat);
        if (picked == null || !list.contains(picked)) picked = list.isEmpty() ? null : list.get(0);
        Store.Item show = hovered != null ? hovered : picked;
        hovered = null;

        // right: three sections (Shop, Look, Pets); the open section lists its categories under it
        float catW = 104, catX = width - pad - catW, cy = colY;
        int open = groupOf(cat), rowsN = 0;
        for (int g = 0; g < GROUPS.length; g++) {
            if (groupCount(g) == 0) continue;
            rowsN++;
            if (g == open) for (int i : GROUPS[g]) if (!items(i).isEmpty()) rowsN++;
        }
        float step = Math.max(12, Math.min(20, (height - bottomH - colY - 40) / Math.max(1, rowsN))), rowH = step - 2;
        for (int g = 0; g < GROUPS.length; g++) {
            if (groupCount(g) == 0) continue;
            final int first = firstIn(g);
            navRow("grp" + g, GROUP_NAMES[g].toUpperCase(java.util.Locale.ROOT), groupCount(g), catX, cy, catW, rowH,
                    g == open, rowH < 14 ? 6.5f : 7.5f, new Runnable() { public void run() { cat = first; picked = null; rowTarget = 0; } });
            cy += step;
            if (g != open) continue;
            for (int i : GROUPS[g]) {
                final int k = i;
                int n = items(i).size();
                if (n == 0) continue;
                navRow("cat" + i, CATS[i][1], n, catX + 8, cy, catW - 8, rowH, cat == i, rowH < 14 ? 6.5f : 7.5f, new Runnable() { public void run() { cat = k; picked = null; rowTarget = 0; } });
                cy += step;
            }
        }
        float dy = cy + 6;
        boolean door = hit(catX, dy, catW, 18, new Runnable() { public void run() { mc.displayGuiScreen(new CosmeticsScreen(parent)); } });
        float df = fade("door", door);
        Shape.box(catX, dy, catW, 18, Look.r(9), Theme.alpha(0xFFFFFF, 0x0C + Math.round(0x14 * df)), Theme.alpha(0xFFFFFF, 0x06 + Math.round(0x10 * df)), 0.5f, 0x30FFFFFF);
        Text.centered("Your locker  →", catX + catW / 2f, dy + (18 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Look.soft());

        // middle: you, wearing what you look at
        float pw = 140, ph = height - colY - bottomH - 10, px = catX - 14 - pw;
        preview(px, colY, pw, ph, show);

        // left: the headline
        float hx = pad + 4, hw = px - hx - 18;
        if (show != null) headline(show, hx, colY + 8, hw);

        // bottom: the category's items
        row(list, pad, height - bottomH - 4, width - pad * 2, bottomH);

        if (toast != null && System.currentTimeMillis() - toastAt < 2600) {
            float tw = Text.width(toast, 7.5f, Text.SEMIBOLD) + 24, tx = (width - tw) / 2f, ty = height - bottomH - 30;
            Shape.shadow(tx, ty + 2, tw, 18, 9, 6, 0x60000000);
            Shape.box(tx, ty, tw, 18, 9, 0xF0201828, 0xF0181220, 0.5f, 0x40FFFFFF);
            Text.centered(toast, width / 2f, ty + (18 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, 0xFFFFF3EA);
        }
    }

    private void headline(final Store.Item it, float x, float y, float w) {
        int rc = rarity(it.rarity);
        Text.draw(("SUNMARKET · " + it.rarity + " " + kindName(it.kind)).toUpperCase(java.util.Locale.ROOT), x, y, 6.5f, Text.BOLD, rc);
        float ts = 30;
        while (ts > 14 && Text.width(it.name, ts, Text.DISPLAY) > w) ts -= 2;
        Text.draw(it.name, x, y + 11, ts, Text.DISPLAY, 0xFFFFF3EA);
        float ty = y + 13 + ts * 1.1f;
        for (String line : Text.wrap(it.about, Math.min(w, 200), 8, Text.REGULAR)) {
            Text.draw(line, x, ty, 8, Text.REGULAR, 0xFFD6C6D2);
            ty += 11.5f;
        }
        // price
        ty += 4;
        Shape.circle(x + 5, ty + 5.5f, 4.5f, 0xFFFFD98A, 0xFFE8743B, 0, 0);
        float px = x + 13 + Text.draw(String.valueOf(it.price), x + 13, ty, 10, Text.DISPLAY, 0xFFFFF3EA) + 6;
        if (it.was > it.price) {
            String was = String.valueOf(it.was);
            float ww = Text.draw(was, px, ty + 2, 7.5f, Text.MEDIUM, 0xFF9D8F9E);
            RenderUtil.rect(px, ty + 2 + Text.height(7.5f) / 2f, ww, 0.6f, 0xFF9D8F9E);
            String off = Math.round(100f * (it.was - it.price) / it.was) + "% OFF";
            float ow = Text.width(off, 6, Text.BOLD) + 10;
            Shape.box(px + ww + 6, ty + 1, ow, 11, 5.5f, 0x3034D399, 0x3034D399, 0.5f, 0x7034D399);
            Text.centered(off, px + ww + 6 + ow / 2f, ty + 1 + (11 - Text.height(6)) / 2f, 6, Text.BOLD, 0xFFA7F3D0);
        }
        ty += 20;
        boolean have = owned(it);
        pill(x, ty, have ? "Owned" : "Buy now", true, have ? null : new Runnable() { public void run() { unlock(it); say(it.name + " is yours. Wear it from the Outfit tab"); } });
        if (it.parts() > 1) Text.draw(it.parts() + " items inside", x + Text.width(have ? "Owned" : "Buy now", 8, Text.SEMIBOLD) + 40, ty + 6, 7, Text.MEDIUM, 0xFFBFB0BF);
    }

    private void say(String m) { toast = m; toastAt = System.currentTimeMillis(); }

    private void pill(float x, float y, String label, boolean primary, Runnable action) {
        float h = 20, w = Text.width(label, 8, Text.SEMIBOLD) + 30;
        boolean over = action != null && hit(x, y, w, h, action);
        float f = fade("pill" + label, over);
        if (primary && action != null) {
            Look.primary(x, y, w, h, f);
            Text.centered(label, x + w / 2f, y + (h - Text.height(8)) / 2f, 8, Text.SEMIBOLD, Look.ink());
        } else {
            Look.secondary(x, y, w, h, f);
            Text.centered(label, x + w / 2f, y + (h - Text.height(8)) / 2f, 8, Text.SEMIBOLD, 0xFFFFF3EA);
        }
    }

    private void row(List<Store.Item> list, float x, float y, float w, float h) {
        String title = CATS[cat][1];
        Text.draw(title, x + 2, y, 10, Text.DISPLAY, 0xFFFFF3EA);
        Text.draw(list.size() + " items", x + 6 + Text.width(title, 10, Text.DISPLAY), y + 2.5f, 7, Text.REGULAR, 0xFFBFB0BF);
        float cy = y + 17, ch = h - 19, gap = 8, cw = Math.min(86, (w - gap * 5) / 6);
        rowMax = Math.max(0, list.size() * (cw + gap) - gap - w);
        rowTarget = Math.max(0, Math.min(rowMax, rowTarget));
        rowScroll += (rowTarget - rowScroll) * 0.3f;
        if (rowMax > 0) Text.right("Scroll for more", x + w, y + 2.5f, 7, Text.MEDIUM, 0xFF9D8F9E);
        pushClip(x - 4, cy - 6, w + 8, ch + 12);
        for (int i = 0; i < list.size(); i++) {
            final Store.Item it = list.get(i);
            float cx = x + i * (cw + gap) - rowScroll;
            if (cx + cw < x - 4 || cx > x + w + 4) continue;
            boolean sel = it == picked;
            boolean over = hit(Math.max(cx, x), cy, Math.min(cw, x + w - cx), ch, new Runnable() { public void run() { picked = it; } });
            if (over) hovered = it;
            float f = fade("item" + it.name, over), lift = f * 2;
            int rc = rarity(it.rarity);
            Look.card(cx, cy - lift, cw, ch, 10, sel ? 1 : 0, f);
            float ax = cx + 4, ay = cy - lift + 4, aw = cw - 8, ah = ch - 24;
            Shape.box(ax, ay, aw, ah, Look.r(7), RenderUtil.lerpColor(rc, 0xFF1A1224, 0.55f), 0xFF0E0B14, 0, 0);
            String cape = it.part("cape");
            ResourceLocation tex = cape.isEmpty() ? null : Capes.texture(cape);
            if (tex != null) { float sh = ah - 12 + f * 2; CosmeticsScreen.capeSwatch(tex, ax + aw / 2f - sh * 10 / 32f, ay + (ah - sh) / 2f, sh); }
            else {
                float is = ah * 0.42f;
                Shape.glow(ax + aw / 2f, ay + ah / 2f, is * 0.4f, is * 0.6f, Theme.alpha(rc, 0x50));
                RenderUtil.icon(icon(it.kind), ax + (aw - is) / 2f, ay + (ah - is) / 2f, is, rc);
            }
            float bw = Text.width(it.rarity.toUpperCase(java.util.Locale.ROOT), 5, Text.BOLD) + 8;
            Shape.box(ax + 4, ay + 4, bw, 9, 4.5f, 0xB0000000);
            Text.centered(it.rarity.toUpperCase(java.util.Locale.ROOT), ax + 4 + bw / 2f, ay + 4 + (9 - Text.height(5)) / 2f, 5, Text.BOLD, rc);
            if (it.was > it.price) {
                String off = "-" + Math.round(100f * (it.was - it.price) / it.was) + "%";
                float ow = Text.width(off, 5, Text.BOLD) + 8;
                Shape.box(ax + aw - 4 - ow, ay + 4, ow, 9, 4.5f, 0xD034D399);
                Text.centered(off, ax + aw - 4 - ow / 2f, ay + 4 + (9 - Text.height(5)) / 2f, 5, Text.BOLD, 0xFF06281A);
            }
            String price = owned(it) ? "Owned" : String.valueOf(it.price);
            float pw = Text.width(price, 6.5f, Text.SEMIBOLD);
            Text.draw(Text.trim(it.name, cw - 16 - pw, 7, Text.SEMIBOLD), cx + 6, cy - lift + ch - 16, 7, Text.SEMIBOLD, sel ? Look.soft() : 0xFFFFF3EA);
            Text.right(price, cx + cw - 6, cy - lift + ch - 15.5f, 6.5f, Text.SEMIBOLD, owned(it) ? 0xFFA7F3D0 : Look.kicker());
        }
        popClip();
    }

    private void preview(float x, float y, float w, float h, Store.Item it) {
        Shape.shadow(x, y + 6, w, h, Look.r(16), 18, 0x60000000);
        int rc = it == null ? Look.lo() : rarity(it.rarity);
        Shape.box(x, y, w, h, Look.r(16), RenderUtil.lerpColor(0xFF2B1A3D, rc, 0.12f), 0xFF0C0A14, 0.6f, 0x24FFFFFF);
        Shape.glow(x + w / 2f, y + h * 0.42f, w * 0.22f, w * 0.35f, Theme.alpha(rc, 0x40));
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float yaw = turn.frame(hover(x, y, w, h), mouseDown, mx, dt);
        String cape = it == null || it.part("cape").isEmpty() ? s.cape : it.part("cape");
        com.sunclient.emote.Emote emote = null;
        if (it != null && !it.part("emote").isEmpty())
            try { emote = com.sunclient.emote.Emote.valueOf(it.part("emote").toUpperCase(java.util.Locale.ROOT)); } catch (IllegalArgumentException ignored) {}
        Looks.Pose pose = it != null && !it.part("pose").isEmpty() ? Looks.Pose.of(it.part("pose")) : Looks.Pose.STAND;
        float fh = h - 30, fy = y + 10;
        Shape.box(x + w / 2f - fh * 0.22f, fy + fh - 2, fh * 0.44f, 4, 2, 0x40000000);
        com.sunclient.cosmetic.Fit fit = com.sunclient.cosmetic.Catalog.mine();
        com.sunclient.cosmetic.Cosmetic pet = null;
        int petEmote = -1;
        if (it != null) for (String part : it.look.split(",")) {
            com.sunclient.cosmetic.Cosmetic c = com.sunclient.cosmetic.Catalog.get(part.trim());
            if (c == null || c.slot == com.sunclient.cosmetic.Slot.CAPE) continue;
            if (c.slot == com.sunclient.cosmetic.Slot.PET) { if (pet == null) pet = c; }
            else if (c.slot == com.sunclient.cosmetic.Slot.PET_EMOTE) { if (petEmote < 0) petEmote = c.style; }
            else fit.set(c.slot, c.id);
        }
        if (petEmote >= 0 && pet == null) pet = fit.get(com.sunclient.cosmetic.Slot.PET) != null ? fit.get(com.sunclient.cosmetic.Slot.PET) : com.sunclient.cosmetic.Catalog.of(com.sunclient.cosmetic.Slot.PET).get(0);
        if (pet != null && it != null && ("pet".equals(it.kind) || "petemote".equals(it.kind))) {
            float len = petEmote >= 0 ? com.sunclient.cosmetic.PetModel.emoteLength(petEmote) : 1;
            float pt = petEmote >= 0 ? ((System.currentTimeMillis() % (long) ((len + 0.7f) * 1000)) / 1000f) : 0;
            PlayerPreview.drawPet(x + w / 2f, fy + fh * 0.8f, fh * 0.75f, yaw, pet, petEmote, Math.min(len, pt));
        } else {
            PlayerPreview.drawLook(x + w / 2f, fy + fh, fh, yaw, pose, cape, emote, (System.currentTimeMillis() % 4000) / 1000f, null, fit);
        }
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        net.minecraft.client.renderer.GlStateManager.disableDepth();
        net.minecraft.client.renderer.GlStateManager.disableLighting();
        net.minecraft.client.renderer.GlStateManager.enableBlend();
        net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
        Text.centered(turn.hint(), x + w / 2f, y + h - 12, 6, Text.MEDIUM, 0xB0E9DCCF);
    }

    @Override
    protected void onScroll(int dir) {
        if (my > height - 110) rowTarget += dir * 60; else super.onScroll(dir);
    }
}
