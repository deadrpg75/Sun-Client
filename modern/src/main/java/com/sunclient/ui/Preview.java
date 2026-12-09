package com.sunclient.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;

/**
 * The player in the Locker and Sunmarket previews: emotes and poses move the model's parts, and the cape is drawn
 * on its back by GuiSkinRendererMixin (the GUI skin renderer only draws the body).
 */
public final class Preview {
    private Preview() {}

    private static PlayerCapeModel capeModel;
    /** The model being previewed this frame and the cape to put on it (null = none). */
    private static PlayerModel wearer;
    private static Identifier cape;
    private static com.sunclient.cosmetic.Fit fit;
    private static boolean slim;

    /** Poses {@code m} for an emote or pose id ("wave", "clap", "bow", "cheer", "groove", "stargazer"; null = idle) at t seconds. */
    public static void pose(PlayerModel m, String id, float t, Identifier capeTex) {
        for (ModelPart p : m.root().getAllParts()) p.resetPose();
        float in = 1;
        if (id != null) switch (id) {
            case "wave":
                m.rightArm.xRot = 0; m.rightArm.zRot = in * (2.55f + 0.38f * (float) Math.sin(t * 11));
                m.head.zRot = in * 0.12f * (float) Math.sin(t * 5.5f);
                break;
            case "clap": {
                float c = 0.5f + 0.5f * (float) Math.sin(t * 15);
                m.rightArm.xRot = m.leftArm.xRot = -1.25f;
                m.rightArm.yRot = -0.25f - 0.38f * c; m.leftArm.yRot = 0.25f + 0.38f * c;
                m.head.xRot = 0.08f * c;
                break;
            }
            case "bow": {
                float tt = t % 2.4f, b = tt < 0.5f ? tt / 0.5f : tt > 1.7f ? Math.max(0, 1 - (tt - 1.7f) / 0.5f) : 1;
                b = b * b * (3 - 2 * b);
                m.body.xRot = 0.62f * b;
                m.head.xRot = 0.75f * b; m.head.z = -3.5f * b; m.head.y = 1.5f * b;
                m.rightArm.xRot = 0.55f * b; m.leftArm.xRot = 0.3f * b;
                m.rightArm.z = m.leftArm.z = -2.5f * b;
                m.rightArm.y = m.leftArm.y = 2 + 1.2f * b;
                break;
            }
            case "cheer": {
                float s = (float) Math.sin(t * 13);
                m.rightArm.zRot = 2.75f + 0.18f * s; m.leftArm.zRot = -(2.75f - 0.18f * s);
                m.head.xRot = -0.3f;
                break;
            }
            case "groove": {
                float beat = t * 7.5f, s = (float) Math.sin(beat), c = (float) Math.cos(beat);
                m.body.yRot = 0.28f * s;
                m.head.yRot = 0.35f * s; m.head.xRot = 0.12f * Math.abs(c);
                m.rightArm.xRot = -1.6f + 0.9f * s; m.leftArm.xRot = -1.6f - 0.9f * s;
                m.rightArm.zRot = 0.35f + 0.25f * c; m.leftArm.zRot = -(0.35f - 0.25f * c);
                m.rightLeg.xRot = 0.35f * s; m.leftLeg.xRot = -0.35f * s;
                m.rightLeg.zRot = 0.06f; m.leftLeg.zRot = -0.06f;
                break;
            }
            case "stargazer": {
                float breathe = 0.03f * (float) Math.sin(t * 2);
                m.rightArm.xRot = m.leftArm.xRot = -2.75f;
                m.rightArm.zRot = 0.55f; m.leftArm.zRot = -0.55f;
                m.head.xRot = -0.45f + breathe;
                m.rightLeg.zRot = 0.12f; m.leftLeg.zRot = -0.12f;
                break;
            }
            default:
                // idle: a slow breath in the arms
                m.rightArm.zRot = 0.04f + 0.03f * (float) Math.sin(t * 1.8f);
                m.leftArm.zRot = -m.rightArm.zRot;
        }
        else { m.rightArm.zRot = 0.04f + 0.03f * (float) Math.sin(t * 1.8f); m.leftArm.zRot = -m.rightArm.zRot; }
        wearer = m;
        cape = capeTex;
        fit = com.sunclient.cosmetic.Catalog.mine();
        slim = false;
    }

    /** The outfit (and pet) to put on the previewed player this frame; call after {@link #pose}. */
    public static void outfit(com.sunclient.cosmetic.Fit f, boolean slimArms) { fit = f; slim = slimArms; }

    /** Called by the skin renderer while its pose is set up: draws the cape if {@code model} is the one being previewed. */
    public static void drawCape(Object model, PoseStack pose, MultiBufferSource buffers) {
        if (model != wearer) return;
        drawOutfit(pose, (ps, type, r) -> r.render(ps.last(), buffers.getBuffer(type)));
        if (cape == null) return;
        PlayerModel m = wearer;
        if (capeModel == null) capeModel = new PlayerCapeModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_CAPE));
        for (ModelPart p : capeModel.root().getAllParts()) p.resetPose();
        capeModel.body.loadPose(m.body.storePose());
        ModelPart c = capeModel.body.getChild("cape");
        // hang behind the body, lifted a little more when the body bends (bow) so it doesn't clip the legs
        float lean = 6 + Math.max(0, m.body.xRot) * 40 + Math.abs(m.rightLeg.xRot) * 20;
        c.rotateBy(new Quaternionf().rotateY((float) -Math.PI).rotateX((float) Math.toRadians(lean)).rotateY((float) Math.PI));
        capeModel.renderToBuffer(pose, buffers.getBuffer(RenderTypes.entitySolid(cape)), 15728880, OverlayTexture.NO_OVERLAY);
    }

    private static com.sunclient.cosmetic.ModelPlayer parts;
    private static Object partsOf;

    /** Outfit pieces on the posed model, and the pet beside it, in the preview's own light (full bright). */
    private static void drawOutfit(PoseStack pose, com.sunclient.cosmetic.GL.Sink sink) {
        if (fit == null || fit.isEmpty()) return;
        if (partsOf != wearer) { parts = new com.sunclient.cosmetic.ModelPlayer(wearer.root()); partsOf = wearer; }
        com.sunclient.cosmetic.GL.begin(pose, sink, 0xF000F0, null);
        try {
            com.sunclient.cosmetic.Wardrobe.render(parts, fit, new com.sunclient.cosmetic.Wardrobe.Motion(), slim);
            com.sunclient.cosmetic.Cosmetic pet = fit.get(com.sunclient.cosmetic.Slot.PET);
            if (pet != null) {
                // in front of the player's feet (the preview is only as wide as the player), back in up-is-up space, turned a little toward the viewer
                com.sunclient.cosmetic.GL.pushMatrix();
                com.sunclient.cosmetic.GL.translate(-0.3f, 1.5f, -0.6f);
                com.sunclient.cosmetic.GL.scale(-1, -1, 1);
                com.sunclient.cosmetic.PetModel.Anim a = new com.sunclient.cosmetic.PetModel.Anim();
                a.time = (System.currentTimeMillis() % 3600000L) / 1000f;
                a.headPitch = -8;
                a.fly = pet.style == com.sunclient.cosmetic.Catalog.PET_DRAGON ? 0.4f : 0;
                com.sunclient.cosmetic.Pets.draw(pet, a, 0, a.fly > 0 ? 0.5 : 0, 0, 160);
                com.sunclient.cosmetic.GL.popMatrix();
            }
        } finally {
            com.sunclient.cosmetic.GL.end();
        }
    }

    /** Clear after drawing so other GUI skins (the lobby) don't get a cape. */
    public static void done() { wearer = null; cape = null; fit = null; }
}
