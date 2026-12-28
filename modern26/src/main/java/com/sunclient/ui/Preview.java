package com.sunclient.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import org.joml.Quaternionf;

/**
 * The player in the Locker and Sunmarket previews: emotes and poses move the model's parts, and the cape is drawn
 * on its back by GuiSkinRendererMixin (the GUI skin renderer only draws the body).
 */
public final class Preview {
    private Preview() {}

    private static Model.Simple capeModel;
    /** What one previewed model wears; several can be on screen at once (the season pass). */
    private static final class Look {
        Identifier cape;
        com.sunclient.cosmetic.Fit fit;
        boolean slim, petAlone;
        int petEmote = -1;
        com.sunclient.cosmetic.ModelPlayer parts;
    }
    private static final java.util.Map<Object, Look> LOOKS = new java.util.WeakHashMap<>();
    private static Look posed;

    /** Poses {@code m} for an emote or pose id ("wave", "clap", "bow", "cheer", "groove", "stargazer"; null = idle) at t seconds. */
    public static void pose(Model.Simple model, String id, float t, Identifier capeTex) {
        for (ModelPart p : model.root().getAllParts()) p.resetPose();
        Parts m = new Parts(model.root());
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
        posed = LOOKS.computeIfAbsent(model, k -> new Look());
        posed.fit = com.sunclient.cosmetic.Catalog.mine();
        posed.slim = false;
        posed.cape = capeTex;
        posed.petAlone = false;
        posed.petEmote = -1;
    }


    /** The outfit (and pet) to put on the previewed player this frame; call after {@link #pose}. */
    public static void outfit(com.sunclient.cosmetic.Fit f, boolean slimArms) { posed.fit = f; posed.slim = slimArms; }

    /** Only the pet, in the player's place, doing this pet emote over and over (-1 = none); call after {@link #outfit}. */
    public static void petAlone(int emote) { posed.petAlone = true; posed.petEmote = emote; }

    /** Outfit pieces on the posed model, and the pet in front of it, in the preview's own light (full bright). */
    private static void drawOutfit(Look look, Model.Simple worn, PoseStack pose, SubmitNodeCollector out) {
        com.sunclient.cosmetic.Fit fit = look.fit;
        if (fit == null || fit.isEmpty()) return;
        if (look.parts == null) look.parts = new com.sunclient.cosmetic.ModelPlayer(worn.root());
        com.sunclient.cosmetic.GL.begin(pose, com.sunclient.cosmetic.GL.sinkOf(out), 0xF000F0, null);
        try {
            com.sunclient.cosmetic.Wardrobe.Motion mo = new com.sunclient.cosmetic.Wardrobe.Motion();
            mo.cape = look.cape != null;
            if (!look.petAlone) com.sunclient.cosmetic.Wardrobe.render(look.parts, fit, mo, look.slim);
            com.sunclient.cosmetic.Cosmetic pet = fit.get(com.sunclient.cosmetic.Slot.PET);
            if (pet != null) {
                com.sunclient.cosmetic.GL.pushMatrix();
                com.sunclient.cosmetic.GL.translate(look.petAlone ? 0 : -0.62f, 1.5f, look.petAlone ? 0 : -0.35f);
                com.sunclient.cosmetic.GL.scale(-1, -1, 1);
                com.sunclient.cosmetic.PetModel.Anim a = new com.sunclient.cosmetic.PetModel.Anim();
                a.time = (System.currentTimeMillis() % 3600000L) / 1000f;
                a.headPitch = -8;
                if (look.petEmote >= 0) { a.emote = look.petEmote; a.emoteT = a.time % (com.sunclient.cosmetic.PetModel.emoteLength(a.emote) + 0.5f); if (a.emoteT > com.sunclient.cosmetic.PetModel.emoteLength(a.emote)) a.emote = -1; }
                a.fly = pet.style == com.sunclient.cosmetic.Catalog.PET_DRAGON ? 0.4f : 0;
                com.sunclient.cosmetic.Pets.draw(pet, a, 0, a.fly > 0 ? 0.5 : 0, 0, 160);
                com.sunclient.cosmetic.GL.popMatrix();
            }
        } finally {
            com.sunclient.cosmetic.GL.end();
        }
    }

    /** The model's parts by their names (26.3 GUI skins are plain Model.Simple). */
    private static final class Parts {
        final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg;
        Parts(ModelPart root) {
            head = root.getChild("head"); body = root.getChild("body");
            rightArm = root.getChild("right_arm"); leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg"); leftLeg = root.getChild("left_leg");
        }
    }

    /** Without the pet; call after {@link #outfit}. */
    public static void noPet() { posed.fit = posed.fit.copy(); posed.fit.set(com.sunclient.cosmetic.Slot.PET, ""); }

    /** The pet beside the player does this pet emote (-1 = none); call after {@link #outfit}. */
    public static void petMove(int emote) { posed.petEmote = emote; }

    /**
     * Your player as a GUI picture, feet at {@code feet}, {@code px} pixels per block. The box around it is wide and high
     * enough for open wings: the renderer cuts off whatever sticks out of it.
     */
    public static void figure(net.minecraft.client.gui.GuiGraphicsExtractor g, Model.Simple model, net.minecraft.resources.Identifier skin, float px, float yaw, float cx, float feet) {
        float half = 1.7f * px;
        g.skin(model, skin, px, -5, yaw, -1.0625f, (int) (cx - half), (int) (feet - 3.1f * px), (int) (cx + half), (int) feet);
    }

    /** How tall a figure may be so that this outfit fits a box of this width: open wings are wider than the player is high. */
    public static float fit(com.sunclient.cosmetic.Fit outfit, float width, float height) {
        return outfit != null && outfit.get(com.sunclient.cosmetic.Slot.WINGS) != null ? Math.min(height, width * 0.8f) : height;
    }

    /** Called by the skin renderer while its pose is set up: queues the cape if {@code model} is the one being previewed. */
    public static void drawCape(Object model, PoseStack pose, SubmitNodeCollector out) {
        Look look = LOOKS.get(model);
        if (look == null || !(model instanceof Model.Simple worn)) return;
        drawOutfit(look, worn, pose, out);
        if (look.cape == null || look.petAlone) return;
        Parts m = new Parts(worn.root());
        if (capeModel == null) capeModel = new Model.Simple(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_CAPE), RenderTypes::entitySolid);
        for (ModelPart p : capeModel.root().getAllParts()) p.resetPose();
        ModelPart body = capeModel.root().getChild("body");
        body.loadPose(m.body.storePose());
        ModelPart c = body.getChild("cape");
        float lean = 6 + Math.max(0, m.body.xRot) * 40 + Math.abs(m.rightLeg.xRot) * 20;
        c.rotateBy(new Quaternionf().rotateY((float) -Math.PI).rotateX((float) Math.toRadians(lean)).rotateY((float) Math.PI));
        if (look.fit != null && look.fit.get(com.sunclient.cosmetic.Slot.WINGS) != null) pose.translate(0, 0, com.sunclient.cosmetic.Wardrobe.CAPE_OUT);
        out.submitModel(capeModel, Unit.INSTANCE, pose, look.cape, 15728880, OverlayTexture.NO_OVERLAY, 0);
    }
}
