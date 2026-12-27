package com.sunclient.emote;

import net.minecraft.client.model.HumanoidModel;

/**
 * The emotes: each poses a biped model at time {@code t} seconds. Applied after vanilla's own pose (so legs keep
 * their idle values unless an emote moves them). Purely cosmetic: only your own model, only on your screen.
 */
public enum Emote {
    WAVE("Wave", "Say hi", 2.6f) {
        void pose(HumanoidModel<?> m, float t, float in) {
            m.rightArm.xRot = 0;
            m.rightArm.yRot = 0;
            m.rightArm.zRot = in * (2.55f + 0.38f * (float) Math.sin(t * 11));
            m.head.zRot = in * 0.12f * (float) Math.sin(t * 5.5f);
        }
    },
    CLAP("Clap", "Well played", 2.6f) {
        void pose(HumanoidModel<?> m, float t, float in) {
            float c = 0.5f + 0.5f * (float) Math.sin(t * 15);
            m.rightArm.xRot = -1.25f * in;
            m.leftArm.xRot = -1.25f * in;
            m.rightArm.yRot = (-0.25f - 0.38f * c) * in;
            m.leftArm.yRot = (0.25f + 0.38f * c) * in;
            m.rightArm.zRot = 0;
            m.leftArm.zRot = 0;
            m.head.xRot = 0.08f * c * in;
        }
    },
    BOW("Bow", "GG", 2.4f) {
        void pose(HumanoidModel<?> m, float t, float in) {
            float b = in * (t < 0.5f ? t / 0.5f : t > 1.7f ? Math.max(0, 1 - (t - 1.7f) / 0.5f) : 1);
            b = b * b * (3 - 2 * b);
            m.body.xRot = 0.62f * b;
            m.head.xRot = 0.75f * b;
            m.head.z = -3.5f * b;
            m.head.y = 1.5f * b;
            m.rightArm.xRot = 0.55f * b;
            m.leftArm.xRot = 0.3f * b;
            m.rightArm.z = -2.5f * b;
            m.leftArm.z = -2.5f * b;
            m.rightArm.y = 2 + 1.2f * b;
            m.leftArm.y = 2 + 1.2f * b;
            m.rightArm.zRot = 0;
            m.leftArm.zRot = 0;
        }
    },
    CHEER("Cheer", "Let's go!", 2.6f) {
        void pose(HumanoidModel<?> m, float t, float in) {
            float s = (float) Math.sin(t * 13);
            m.rightArm.xRot = 0;
            m.leftArm.xRot = 0;
            m.rightArm.zRot = in * (2.75f + 0.18f * s);
            m.leftArm.zRot = -in * (2.75f - 0.18f * s);
            m.head.xRot = -0.3f * in;
        }
    },
    GROOVE("Groove", "Dance it out", 4.2f) {
        void pose(HumanoidModel<?> m, float t, float in) {
            float beat = t * 7.5f, s = (float) Math.sin(beat), c = (float) Math.cos(beat);
            m.body.yRot = 0.28f * s * in;
            m.head.yRot = 0.35f * s * in;
            m.head.xRot = 0.12f * Math.abs(c) * in;
            m.rightArm.xRot = (-1.6f + 0.9f * s) * in;
            m.leftArm.xRot = (-1.6f - 0.9f * s) * in;
            m.rightArm.zRot = (0.35f + 0.25f * c) * in;
            m.leftArm.zRot = -(0.35f - 0.25f * c) * in;
            m.rightLeg.xRot = 0.35f * s * in;
            m.leftLeg.xRot = -0.35f * s * in;
            m.rightLeg.zRot = 0.06f * in;
            m.leftLeg.zRot = -0.06f * in;
        }
    };

    public final String title, line;
    /** Seconds it plays once. */
    public final float length;

    Emote(String title, String line, float length) { this.title = title; this.line = line; this.length = length; }

    /** {@code in} 0..1 blends the emote in and out. */
    abstract void pose(HumanoidModel<?> m, float t, float in);

    /** Poses at time t with a short blend at the start and end of one play. */
    public void apply(HumanoidModel<?> m, float t, boolean loop) {
        float tt = loop ? t % length : t;
        float in = loop ? 1 : Math.min(1, Math.min(tt / 0.18f, (length - tt) / 0.25f));
        if (in <= 0) return;
        pose(m, tt, in);
    }
}
