package com.sunclient.cosmetic;

import net.minecraft.client.model.geom.ModelPart;

/** The player model's parts under their 1.8.9 names, so {@link Wardrobe} reads like the original. */
public final class ModelPlayer {
    public final ModelPart bipedHead, bipedBody, bipedRightArm, bipedLeftArm, bipedRightLeg, bipedLeftLeg;

    public ModelPlayer(ModelPart root) {
        bipedHead = root.getChild("head"); bipedBody = root.getChild("body");
        bipedRightArm = root.getChild("right_arm"); bipedLeftArm = root.getChild("left_arm");
        bipedRightLeg = root.getChild("right_leg"); bipedLeftLeg = root.getChild("left_leg");
    }
}
