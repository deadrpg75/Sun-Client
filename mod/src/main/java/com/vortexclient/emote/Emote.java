package com.vortexclient.emote;

import net.minecraft.client.model.ModelBiped;

/**
 * The emotes: each poses a biped model at time {@code t} seconds. Applied after vanilla's own pose (so legs keep
 * their idle values unless an emote moves them). Purely cosmetic: only your own model, only on your screen.
 */
public enum Emote {
    WAVE("Wave", "Say hi", 2.6f) {
        void pose(ModelBiped m, float t, float in) {
            m.bipedRightArm.rotateAngleX = 0;
            m.bipedRightArm.rotateAngleY = 0;
            m.bipedRightArm.rotateAngleZ = in * (2.55f + 0.38f * (float) Math.sin(t * 11));
            m.bipedHead.rotateAngleZ = in * 0.12f * (float) Math.sin(t * 5.5f);
        }
    },
    CLAP("Clap", "Well played", 2.6f) {
        void pose(ModelBiped m, float t, float in) {
            float c = 0.5f + 0.5f * (float) Math.sin(t * 15);
            m.bipedRightArm.rotateAngleX = -1.25f * in;
            m.bipedLeftArm.rotateAngleX = -1.25f * in;
            m.bipedRightArm.rotateAngleY = (-0.25f - 0.38f * c) * in;
            m.bipedLeftArm.rotateAngleY = (0.25f + 0.38f * c) * in;
            m.bipedRightArm.rotateAngleZ = 0;
            m.bipedLeftArm.rotateAngleZ = 0;
            m.bipedHead.rotateAngleX = 0.08f * c * in;
        }
    },
    BOW("Bow", "GG", 2.4f) {
        void pose(ModelBiped m, float t, float in) {
            float b = in * (t < 0.5f ? t / 0.5f : t > 1.7f ? Math.max(0, 1 - (t - 1.7f) / 0.5f) : 1);
            b = b * b * (3 - 2 * b);
            m.bipedBody.rotateAngleX = 0.62f * b;
            m.bipedHead.rotateAngleX = 0.75f * b;
            m.bipedHead.rotationPointZ = -3.5f * b;
            m.bipedHead.rotationPointY = 1.5f * b;
            m.bipedRightArm.rotateAngleX = 0.55f * b;
            m.bipedLeftArm.rotateAngleX = 0.3f * b;
            m.bipedRightArm.rotationPointZ = -2.5f * b;
            m.bipedLeftArm.rotationPointZ = -2.5f * b;
            m.bipedRightArm.rotationPointY = 2 + 1.2f * b;
            m.bipedLeftArm.rotationPointY = 2 + 1.2f * b;
            m.bipedRightArm.rotateAngleZ = 0;
            m.bipedLeftArm.rotateAngleZ = 0;
        }
    },
    CHEER("Cheer", "Let's go!", 2.6f) {
        void pose(ModelBiped m, float t, float in) {
            float s = (float) Math.sin(t * 13);
            m.bipedRightArm.rotateAngleX = 0;
            m.bipedLeftArm.rotateAngleX = 0;
            m.bipedRightArm.rotateAngleZ = in * (2.75f + 0.18f * s);
            m.bipedLeftArm.rotateAngleZ = -in * (2.75f - 0.18f * s);
            m.bipedHead.rotateAngleX = -0.3f * in;
        }
    },
    GROOVE("Groove", "Dance it out", 4.2f) {
        void pose(ModelBiped m, float t, float in) {
            float beat = t * 7.5f, s = (float) Math.sin(beat), c = (float) Math.cos(beat);
            m.bipedBody.rotateAngleY = 0.28f * s * in;
            m.bipedHead.rotateAngleY = 0.35f * s * in;
            m.bipedHead.rotateAngleX = 0.12f * Math.abs(c) * in;
            m.bipedRightArm.rotateAngleX = (-1.6f + 0.9f * s) * in;
            m.bipedLeftArm.rotateAngleX = (-1.6f - 0.9f * s) * in;
            m.bipedRightArm.rotateAngleZ = (0.35f + 0.25f * c) * in;
            m.bipedLeftArm.rotateAngleZ = -(0.35f - 0.25f * c) * in;
            m.bipedRightLeg.rotateAngleX = 0.35f * s * in;
            m.bipedLeftLeg.rotateAngleX = -0.35f * s * in;
            m.bipedRightLeg.rotateAngleZ = 0.06f * in;
            m.bipedLeftLeg.rotateAngleZ = -0.06f * in;
        }
    };

    public final String title, line;
    /** Seconds it plays once. */
    public final float length;

    Emote(String title, String line, float length) { this.title = title; this.line = line; this.length = length; }

    /** {@code in} 0..1 blends the emote in and out. */
    abstract void pose(ModelBiped m, float t, float in);

    /** Poses at time t with a short blend at the start and end of one play. */
    public void apply(ModelBiped m, float t, boolean loop) {
        float tt = loop ? t % length : t;
        float in = loop ? 1 : Math.min(1, Math.min(tt / 0.18f, (length - tt) / 0.25f));
        if (in <= 0) return;
        pose(m, tt, in);
    }
}
