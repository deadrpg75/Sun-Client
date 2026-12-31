package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.cosmetic.Catalog;
import com.sunclient.cosmetic.Cosmetic;
import com.sunclient.cosmetic.Slot;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelType;

import java.util.ArrayList;
import java.util.List;

/** What the minigames share: Minecraft's sky, message panels, your skin and the wings you fly with. */
final class GameKit {
    private GameKit() {}

    /** The theme's sky, a square sun (or moon) and drifting blocky clouds. */
    static void sky(float w, float h, float scroll) {
        boolean day = Theme.LIGHT;
        RenderUtil.gradient(0, 0, w, h, day ? 0xFF7FA8FF : 0xFF1B2450, day ? 0xFFC6DCFF : 0xFFE0866A);
        float s = h * 0.09f, sx = w * 0.78f, sy = h * 0.16f;
        RenderUtil.rect(sx - s * 0.8f, sy - s * 0.8f, s * 1.6f, s * 1.6f, day ? 0x30FFF3B0 : 0x30FFD0A0);
        RenderUtil.rect(sx - s / 2, sy - s / 2, s, s, day ? 0xFFFFF6C8 : 0xFFF2E6D0);
        float cell = Math.max(6, h / 40);
        for (int i = 0; i < 9; i++) {
            float cx = ((i * 97 + scroll * 40 * (1 + i % 3)) % (w + 200)) - 100;
            cx = w + 100 - (cx % (w + 200));
            float cy = h * (0.08f + (i % 4) * 0.07f);
            int len = 4 + (i * 7) % 6;
            for (int k = 0; k < len; k++) {
                float bx = cx + k * cell, by = cy + ((k * 3 + i) % 3 == 0 ? -cell : 0);
                RenderUtil.rect(bx, by, cell, cell, day ? 0xE6FFFFFF : 0x80C8C0E0);
            }
        }
    }

    /** A dark message panel in the middle of the screen. */
    static void banner(SunScreen s, String title, String sub) {
        List<String> lines = Text.wrap(sub, Math.max(160, s.width - 60), 8, Text.REGULAR);
        float bw = Text.width(title, 14, Text.BOLD);
        for (String l : lines) bw = Math.max(bw, Text.width(l, 8, Text.REGULAR));
        bw += 40;
        float bh = 40 + lines.size() * (Text.height(8) + 2), bx = (s.width - bw) / 2f, by = s.height * 0.42f - bh / 2f;
        RenderUtil.roundedRect(bx, by, bw, bh, 12, 0xC0101418);
        Text.draw(title, s.width / 2f - Text.width(title, 14, Text.BOLD) / 2f, by + 12, 14, Text.BOLD, 0xFFFFFFFF);
        float y = by + 34;
        for (String l : lines) { Text.draw(l, s.width / 2f - Text.width(l, 8, Text.REGULAR) / 2f, y, 8, Text.REGULAR, 0xFFD4DAE0); y += Text.height(8) + 2; }
    }

    static ResourceLocation skin(PlayerSkin s) { return s.body().texturePath(); }

    static boolean slim(PlayerSkin s) { return s.model() == PlayerModelType.SLIM; }

    // ------------------------------------------------------------------ wings

    /** Elytra first, then every pair of wings you own. */
    static List<Cosmetic> wingChoices() {
        List<Cosmetic> l = new ArrayList<>();
        l.add(null);
        for (Cosmetic c : Catalog.of(Slot.WINGS)) if (Catalog.owned(c)) l.add(c);
        return l;
    }

    static Cosmetic wings() {
        String id = ClientSettings.get().gameWings;
        if (id == null || id.isEmpty()) return null;
        for (Cosmetic c : wingChoices()) if (c != null && c.id.equals(id)) return c;
        return null;
    }

    static String wingName() { Cosmetic c = wings(); return c == null ? "Elytra" : c.name; }

    /** Steps through the choices (-1 / +1). */
    static void nextWings(int dir) {
        List<Cosmetic> l = wingChoices();
        int i = l.indexOf(wings());
        Cosmetic c = l.get(((i + dir) % l.size() + l.size()) % l.size());
        ClientSettings s = ClientSettings.get();
        s.gameWings = c == null ? "" : c.id;
        s.persist();
    }

    static Scene3D.Back back() {
        Cosmetic c = wings();
        return c == null ? Scene3D.Back.elytra() : Scene3D.Back.wings(com.sunclient.cosmetic.Art.wingTexture(c));
    }

    /** "‹ Elytra ›" under the start panel: pick what you fly with. Q / E do the same. */
    static void wingPicker(SunScreen s, float cy) {
        if (com.sunclient.cosmetic.Catalog.SOON) return;
        String label = "Wings:  " + wingName();
        float tw = Text.width(label, 8, Text.SEMIBOLD), w = tw + 60, x = s.width / 2f - w / 2;
        RenderUtil.roundedRect(x, cy, w, 20, 10, 0xC0101418);
        Text.draw(label, s.width / 2f - tw / 2, cy + (20 - Text.height(8)) / 2f, 8, Text.SEMIBOLD, 0xFFFFFFFF);
        for (int d = -1; d <= 1; d += 2) {
            final int dir = d;
            float ax = d < 0 ? x + 4 : x + w - 22;
            boolean over = s.hit(ax, cy + 1, 18, 18, () -> nextWings(dir));
            RenderUtil.roundedRect(ax, cy + 1, 18, 18, 9, over ? 0x60FFFFFF : 0x30FFFFFF);
            String a = d < 0 ? "<" : ">";
            Text.draw(a, ax + 9 - Text.width(a, 8, Text.BOLD) / 2f, cy + 1 + (18 - Text.height(8)) / 2f, 8, Text.BOLD, 0xFFFFFFFF);
        }
        String hint = "Q / E to change. Own more wings in the Sunmarket.";
        Text.draw(hint, s.width / 2f - Text.width(hint, 6.5f, Text.REGULAR) / 2f, cy + 24, 6.5f, Text.REGULAR, 0xFFD4DAE0);
    }
}
