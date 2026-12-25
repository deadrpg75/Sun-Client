package com.sunclient.ui;

import com.sunclient.cosmetic.Catalog;
import com.sunclient.cosmetic.Cosmetic;
import com.sunclient.cosmetic.Fit;
import com.sunclient.cosmetic.Slot;
import com.sunclient.util.Cosmetics;
import com.sunclient.util.Skins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.Model;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.List;

/** The reward itself on its card: your skin wearing it, framed on what it is, or the pet on its own. */
final class RewardArt {
    private RewardArt() {}

    /** Every card needs its own model: they are all drawn at the end of the frame. */
    private static final class Doll {
        Model.Simple wide, slim;
    }
    private static final List<Doll> DOLLS = new ArrayList<>();
    private static int used;

    /** Before the first card of a frame. */
    static void begin() { used = 0; }

    /** Draws {@code it} in this box (real GUI units, already clipped to what shows). */
    static void draw(Store.Item it, float x, float y, float w, float h, boolean over) {
        List<Cosmetic> all = Store.cosmetics(it);
        PlayerSkin skin = Skins.mine();
        if (all.isEmpty() || skin == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (used == DOLLS.size()) DOLLS.add(new Doll());
        Doll d = DOLLS.get(used++);
        boolean thin = skin.model() == PlayerModelType.SLIM;
        if (d.wide == null) {
            d.wide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
            d.slim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent);
        }
        Model.Simple model = thin ? d.slim : d.wide;
        Fit fit = new Fit();
        Cosmetic pet = null, first = all.get(0);
        int emote = -1;
        Identifier cape = null;
        for (Cosmetic c : all) {
            if (c.slot == Slot.PET) pet = c;
            else if (c.slot == Slot.PET_EMOTE) { emote = c.style; pet = Catalog.get("pet:fox"); }
            else if (c.slot == Slot.CAPE) cape = Cosmetics.capeTexture(c.id);
            if (c.slot != Slot.PET_EMOTE) fit.set(c.slot, c.id);
        }
        boolean alone = pet != null && cape == null;
        if (pet != null) fit.set(Slot.PET, pet.id);
        // how many blocks fit in the box, the height it looks at (blocks above the feet) and which way it faces
        float blocks = 2.3f, focus = 1.0f, turn = -24;
        if (alone) { blocks = pet.style == Catalog.PET_DRAGON ? 1.5f : 1.05f; focus = pet.style == Catalog.PET_DRAGON ? 0.85f : 0.4f; turn = 24; }
        else switch (first.slot) {
            case HALO: case HEADPHONES: case EYEWEAR: case BANDANA: blocks = 1.05f; focus = 1.72f; break;
            case SCARF: blocks = 1.25f; focus = 1.42f; break;
            case GLOVES: blocks = 1.3f; focus = 0.95f; break;
            case SHOES: blocks = 0.85f; focus = 0.25f; turn = -38; break;
            case CAPE: blocks = 1.75f; focus = 1.0f; turn = 152; break;
            case WINGS: blocks = 2.1f; focus = 1.25f; turn = 165; break;
            default: break;
        }
        float t = (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f;
        float yaw = turn + (over ? t * 120 % 360 : (float) Math.sin(t * 0.9f + used) * 12);
        for (ModelPart p : model.root().getAllParts()) p.visible = true;
        Preview.pose(model, null, t + used, cape);
        Preview.outfit(fit, thin);
        if (alone) { Preview.petAlone(emote); for (ModelPart p : model.root().getAllParts()) p.visible = false; }
        float px = h / blocks, cx = x + w / 2f, feet = y + h / 2f + (focus + 0.1f) * px, half = 1.35f * px;
        RenderUtil.G.pose().pushMatrix();
        RenderUtil.G.pose().identity();
        RenderUtil.G.skin(model, skin.body().texturePath(), px, -5, yaw, -1.0625f,
                (int) (cx - half), (int) (feet - 2.5f * px), (int) (cx + half), (int) feet);
        RenderUtil.G.pose().popMatrix();
    }
}
