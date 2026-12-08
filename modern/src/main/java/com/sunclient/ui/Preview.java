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
    }

    /** Called by the skin renderer while its pose is set up: draws the cape if {@code model} is the one being previewed. */
    public static void drawCape(Object model, PoseStack pose, MultiBufferSource buffers) {
        if (model != wearer || cape == null) return;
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

    /** Clear after drawing so other GUI skins (the lobby) don't get a cape. */
    public static void done() { wearer = null; cape = null; }
}
