package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.anim.rig.Bone;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;

/**
 * The hands a domain is opened with, in its cut-in: how the arms are held, and block fingers on them (a pixel thick, the colour of
 * the skin's own hands). Nobody has fingers anywhere else.
 */
public class SignHands<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    public static final RenderStateDataKey<Sign> SIGN = RenderStateDataKey.create(() -> "jjk:sign");

    /** What a hand is doing with its fingers: index, middle, ring and little, then the thumb. */
    enum Hand {
        /** Index and middle up, the middle one crossed over; the others down. */
        CROSSED,
        /** Flat, fingers together. */
        FLAT,
        /** Middle and ring up, to meet the other hand's; index and little folded. */
        STEEPLE,
        /** Index and thumb closed in a ring, the rest up. */
        RING,
        /** Shut, with the thumb left out. */
        THUMB,
        FIST
    }

    /** One sorcerer's sign, as in the show. */
    public enum Sign {
        /** Infinite Void (Taishakuten's seal): one hand up, the middle finger crossed over the index. */
        VOID(Hand.CROSSED, Hand.FIST),
        /** Malevolent Shrine (Enmaten's): index and little fingers folded, middle and ring raised and meeting in a triangle. */
        SHRINE(Hand.STEEPLE, Hand.STEEPLE),
        /** Authentic Mutual Love (Dakiniten's): the left a fist before the face, its thumb out; the right open and pushed forward, under it. */
        LOVE(Hand.FLAT, Hand.THUMB),
        /** Idle Death Gamble (Benzaiten's): the right hand flat, the left's thumb and index finger in a ring. */
        GAMBLE(Hand.FLAT, Hand.RING),
        /** Moon on Still Water (hers alone): both on the sword. */
        MOON(Hand.FIST, Hand.FIST);

        final Hand right, left;

        Sign(Hand right, Hand left) {
            this.right = right;
            this.left = left;
        }

        /** The arms, head and chest of it. */
        public PoseFrame pose() {
            PoseFrame f = new PoseFrame();
            switch (this) {
                case VOID -> {
                    f.rot(Bone.CHEST, 2, 0, 0).rot(Bone.HEAD, 6, 0, 0);
                    f.rot(Bone.RIGHT_ARM, -66, -34, 0).rot(Bone.RIGHT_FOREARM, -98, 0, 0).rot(Bone.RIGHT_HAND, 0, -60, 0);
                    f.rot(Bone.LEFT_ARM, 4, 0, -6).rot(Bone.LEFT_FOREARM, -10, 0, 0).rot(Bone.LEFT_HAND, 0, 0, 0);
                }
                case SHRINE -> {
                    f.rot(Bone.CHEST, 4, 0, 0).rot(Bone.HEAD, 6, 0, 0);
                    f.rot(Bone.RIGHT_ARM, -34, -38, 0).rot(Bone.RIGHT_FOREARM, -84, 0, 0).rot(Bone.RIGHT_HAND, -40, 0, 0);
                    f.rot(Bone.LEFT_ARM, -34, 38, 0).rot(Bone.LEFT_FOREARM, -84, 0, 0).rot(Bone.LEFT_HAND, -40, 0, 0);
                }
                case LOVE -> {
                    f.rot(Bone.CHEST, 3, 0, 0).rot(Bone.HEAD, 6, 0, 0);
                    f.rot(Bone.LEFT_ARM, -64, 36, 0).rot(Bone.LEFT_FOREARM, -96, 0, 0).rot(Bone.LEFT_HAND, 0, 60, 0);
                    f.rot(Bone.RIGHT_ARM, -20, -56, 0).rot(Bone.RIGHT_FOREARM, -78, 0, 0).rot(Bone.RIGHT_HAND, 0, 40, 0);
                }
                case GAMBLE -> {
                    f.rot(Bone.CHEST, 2, 0, 0).rot(Bone.HEAD, 2, 0, 0);
                    f.rot(Bone.LEFT_ARM, -60, 28, 0).rot(Bone.LEFT_FOREARM, -98, 0, 0).rot(Bone.LEFT_HAND, 0, 60, 0);
                    f.rot(Bone.RIGHT_ARM, -20, -56, 0).rot(Bone.RIGHT_FOREARM, -78, 0, 0).rot(Bone.RIGHT_HAND, 0, 40, 0);
                }
                case MOON -> {
                    f.rot(Bone.CHEST, 8, 14, 0).rot(Bone.HEAD, 4, -12, 0);
                    f.rot(Bone.RIGHT_ARM, -28, -44, 0).rot(Bone.RIGHT_FOREARM, -52, 0, 0).rot(Bone.RIGHT_HAND, 0, 0, 0);
                    f.rot(Bone.LEFT_ARM, -12, 20, 0).rot(Bone.LEFT_FOREARM, -58, 0, 0).rot(Bone.LEFT_HAND, 0, 0, 0);
                }
            }
            return f;
        }
    }

    public SignHands(RenderLayerParent<S, M> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector c, int light, S state, float yRot, float xRot) {
        Sign sign = state.getData(SIGN);
        if (sign == null || !(state instanceof AvatarRenderState them)) return;
        var skin = RenderTypes.entityCutout(them.skin.body().texturePath());
        for (HumanoidArm arm : HumanoidArm.values()) {
            boolean right = arm == HumanoidArm.RIGHT;
            ps.pushPose();
            getParentModel().translateToHand(state, arm, ps);
            // (The pixel where each arm of the skin ends; and over it the sleeve's, if it has a glove on there.)
            hand(ps, c, skin, right ? sign.right : sign.left, right ? 1 : -1, right ? 45.5f : 37.5f, right ? 30.5f : 62.5f, 0, light);
            if (right ? them.showRightSleeve : them.showLeftSleeve) hand(ps, c, skin, right ? sign.right : sign.left, right ? 1 : -1, right ? 45.5f : 53.5f, right ? 46.5f : 62.5f, 0.12f, light);
            ps.popPose();
        }
    }

    /**
     * In the arm's own pixels: the fist ends at y 10, the palm is toward the body (x up for the right hand, {@code in} 1), the index
     * finger at the front (z down).
     */
    private static void hand(PoseStack ps, SubmitNodeCollector c, net.minecraft.client.renderer.rendertype.RenderType skin, Hand hand, int in, float u, float v, float thick, int light) {
        // For each finger: how long it is past the knuckle, how far it is bent over (degrees), and how far it leans to the next.
        float[][] f = switch (hand) {
            case CROSSED -> new float[][] {{4.2f, 0, 17}, {4.6f, 0, -17}, {1.6f, 100, 0}, {1.5f, 100, 0}};
            case FLAT -> new float[][] {{3.4f, 0, 0}, {3.8f, 0, 0}, {3.5f, 0, 0}, {2.8f, 0, 0}};
            case STEEPLE -> new float[][] {{1.6f, 100, 0}, {4.4f, 12, 0}, {4.2f, 12, 0}, {1.5f, 100, 0}};
            case RING -> new float[][] {{2.6f, 52, 0}, {4, 6, 0}, {3.8f, 2, 4}, {3.2f, 0, 9}};
            case FIST, THUMB -> new float[][] {{1.6f, 100, 0}, {1.7f, 100, 0}, {1.6f, 100, 0}, {1.5f, 100, 0}};
        };
        for (int i = 0; i < 4; i++) finger(ps, c, skin, -0.5f * in, 9.7f, -1.5f + i, in, f[i][0], f[i][1], f[i][2], i % 2 == 0 ? 1 : 0.86f, u, v, thick, light);
        boolean out = hand == Hand.FLAT || hand == Hand.THUMB, ring = hand == Hand.RING;
        finger(ps, c, skin, 0.6f * in, 7.6f, -2.1f, in, ring ? 2.9f : 2.3f, ring ? 18 : out ? 0 : 55, out ? -35 : ring ? -6 : 0, 0.94f, u, v, thick, light);
    }

    private static void finger(PoseStack ps, SubmitNodeCollector c, net.minecraft.client.renderer.rendertype.RenderType skin, float x, float y, float z, int in, float length, float bend,
                               float lean, float tone, float u, float v, float thick, int light) {
        ps.pushPose();
        ps.translate(x / 16, y / 16, z / 16);
        ps.rotate(new Quaternionf().rotationZ((float) Math.toRadians(-bend * in)).rotateX((float) Math.toRadians(lean)));
        c.submitCustomGeometry(ps, skin, (pose, b) -> box(pose, b, length, tone, u, v, thick, light));
        ps.popPose();
    }

    /** A pixel thick, hanging from the origin; all of it the one colour a skin has where its hand ends. */
    private static void box(PoseStack.Pose p, VertexConsumer b, float length, float tone, float u, float v, float thick, int light) {
        float r = 0.48f + thick, y0 = -0.3f, y1 = length + thick;
        float[][][] sides = {
                {{-r, y0, -r}, {-r, y1, -r}, {r, y1, -r}, {r, y0, -r}, {0, 0, -1}}, {{r, y0, r}, {r, y1, r}, {-r, y1, r}, {-r, y0, r}, {0, 0, 1}},
                {{-r, y0, r}, {-r, y1, r}, {-r, y1, -r}, {-r, y0, -r}, {-1, 0, 0}}, {{r, y0, -r}, {r, y1, -r}, {r, y1, r}, {r, y0, r}, {1, 0, 0}},
                {{-r, y1, -r}, {-r, y1, r}, {r, y1, r}, {r, y1, -r}, {0, 1, 0}}};
        for (float[][] s : sides) {
            float shade = tone * (s[4][1] > 0 ? 1 : s[4][0] != 0 ? 0.9f : 1);
            int k = Mth.clamp(Math.round(255 * shade), 0, 255), color = 0xFF000000 | k << 16 | k << 8 | k;
            for (int i = 0; i < 4; i++) {
                b.addVertex(p, s[i][0] / 16, s[i][1] / 16, s[i][2] / 16).setColor(color).setUv(u / 64, v / 64).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(p, s[4][0], s[4][1], s[4][2]);
            }
        }
    }
}
