package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.bearer.Alive;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.curse.Shaggy;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The shaggy curse of Roppongi, drawn from its cubes (tools/voxel_shaggy.py). Squatting there it is never quite still: all that fur goes up and
 * down with its breath, and is late for it; its eyes go where they like, each by itself, and come back to you; and it drums with its claws.
 */
public class ShaggyRenderer extends EntityRenderer<Shaggy, ShaggyRenderer.State> {
    public static final String NAME = "shaggy";
    private static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png"));
    /** (Squatting, its crown is as high as a tall man; it is as wide as it is high.) */
    private static final float SCALE = Alive.SCALE * 1.18f;

    public static class State extends EntityRenderState {
        public float yaw, look, up, seed;
    }

    public ShaggyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.9f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Shaggy e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        s.look = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - s.yaw), -60, 60);
        s.up = Mth.clamp(Mth.lerp(partial, e.xRotO, e.getXRot()), -40, 40);
        s.seed = (e.getUUID().getLeastSignificantBits() & 1023) * 1.7f;
    }

    /** A pose, in degrees on top of how each bone rests (the same way round as in the tool that made it). */
    private static final class Pose implements BbModel.Posing {
        private final Map<String, float[]> turned = new HashMap<>(), moved = new HashMap<>(), sized = new HashMap<>();

        void add(String bone, float x, float y, float z) {
            float[] r = turned.computeIfAbsent(bone, k -> new float[3]);
            r[0] -= x * Mth.DEG_TO_RAD;
            r[1] -= y * Mth.DEG_TO_RAD;
            r[2] += z * Mth.DEG_TO_RAD;
        }

        @Override
        public float @Nullable [] rot(String bone) {
            return turned.get(bone);
        }

        @Override
        public float @Nullable [] pos(String bone) {
            return moved.get(bone);
        }

        @Override
        public float @Nullable [] scale(String bone) {
            return sized.get(bone);
        }
    }

    private static float luck(float seed, int n, int k) {
        int h = (n * 73856093 ^ k * 19349663 ^ Math.round(seed * 13)) * 1274126177;
        return (h >>> 13 & 1023) / 1023f;
    }

    /** From one place to the next, held there: every {@code every} ticks somewhere else between -1 and 1, and there in {@code fast}. */
    private static float snap(float t, float seed, int k, float every, float fast) {
        int n = Mth.floor(t / every);
        float q = Mth.clamp((t - n * every) / fast, 0, 1);
        q = q * q * (3 - 2 * q);
        return Mth.lerp(q, luck(seed, n - 1, k), luck(seed, n, k)) * 2 - 1;
    }

    /** Now and then, for {@code lasts} ticks: 0, and 1 in the middle of it. */
    private static float burst(float t, float seed, int k, float every, float lasts) {
        int n = Mth.floor(t / every);
        float at = t - n * every - luck(seed, n, k) * (every - lasts);
        return at < 0 || at > lasts ? 0 : Mth.sin(at / lasts * Mth.PI);
    }

    /** In, and slower out. */
    private static float breath(float t) {
        float k = Mth.positiveModulo(t / 64f, 1);
        k = k < 0.4f ? k / 0.4f : 1 - (k - 0.4f) / 0.6f;
        return k * k * (3 - 2 * k);
    }

    private static BbModel.Posing pose(State s) {
        Pose p = new Pose();
        float t = s.ageInTicks + s.seed, in = breath(t), late = breath(t - 5), later = breath(t - 9);
        // All of it: up and out, over its feet; and it shifts its weight from one to the other.
        float rock = Mth.sin(t * 0.031f) + 0.5f * Mth.sin(t * 0.047f + 2);
        p.moved.put("body", new float[] {-0.28f * rock, 0.55f * in - 0.2f, 0});
        p.sized.put("body", new float[] {1 + 0.022f * in, 1 + 0.012f * in, 1 + 0.028f * in});
        p.add("body", 1.6f * in - s.up * 0.12f, -s.look * 0.16f, 1.3f * rock);
        // (Its fur hears of it after that; the ends of it last.)
        float chuckle = burst(t, s.seed, 7, 230, 34), shake = chuckle * Mth.sin(t * 1.9f);
        for (String n : new String[] {"fringe", "fringe_left", "fringe_right"}) p.add(n, -3.5f * late + 2.5f * Mth.sin(t * 0.06f + n.length()) + 3 * shake, 0, 1.4f * Mth.sin(t * 0.05f + n.length() * 2));
        p.add("beard", -4 * late + 2 * Mth.sin(t * 0.055f) - 4 * shake, 0, -1.6f * rock);
        p.add("hem_front", -3 * later + 1.6f * Mth.sin(t * 0.05f), 0, -1.5f * rock);
        p.add("hem_back", 3 * later - 1.6f * Mth.sin(t * 0.046f), 0, -1.5f * rock);
        p.add("hem_left", 1.2f * Mth.sin(t * 0.043f), 0, 3 * later - 1.8f * rock);
        p.add("hem_right", 1.2f * Mth.sin(t * 0.043f + 1), 0, -3 * later - 1.8f * rock);
        p.add("crown", 0.8f * late + 1.4f * shake, 0, 0);
        // (Its jaw has nothing to turn on: it comes down, and forward over its own beard.)
        float open = 0.07f * late + 0.5f * Math.max(0, shake) + 1.0f * burst(t, s.seed, 8, 200, 40);
        p.moved.put("jaw", new float[] {0, -open, -0.55f * open});
        for (int i = 0; i < 2; i++) {
            String n = i == 0 ? "left" : "right";
            float m = i == 0 ? 1 : -1, u = t + i * 29;
            // Its eyes: each goes off by itself, all at once, and is back on you; and shuts when it has to.
            boolean off = luck(s.seed, Mth.floor(u / 37), 11 + i) > 0.62f;
            float yaw = off ? 34 * snap(u, s.seed, 12 + i, 37, 1.6f) : 0, pitch = off ? 20 * snap(u, s.seed, 14 + i, 37, 1.6f) : 0;
            p.add("eyeball_" + n, Mth.clamp(-s.up * 0.8f + pitch, -24, 24), Mth.clamp(-s.look * 0.84f + yaw, -42, 42) - 10 * m * (off ? 0 : 0.6f), 0);
            float shut = burst(u, s.seed, 20 + i, 84, 7), wide = Math.max(burst(t, s.seed, 24, 190, 40), off ? 0.35f : 0), sly = 0.5f + 0.5f * snap(t, s.seed, 25, 120, 9);
            p.add("lid_" + n, -40 * shut + 30 * wide * (1 - shut) - 9 * sly, 0, 0);
            p.add("lid_low_" + n, 26 * shut - 14 * wide * (1 - shut) + 6 * sly + 10 * chuckle, 0, 0);
            p.add("stalk_" + n, 2.2f * Mth.sin(u * 0.05f) + 3 * late + 3 * shake, 0, m * (2 * Mth.sin(u * 0.041f) - 2 * in));
            p.add("arm_" + n, 2.4f * Mth.sin(u * 0.044f) - 1.5f * in, 0, m * (2.5f * late + 1.4f * Mth.sin(u * 0.037f)));
            p.add("forearm_" + n, 3 * Mth.sin(u * 0.05f - 0.8f), 0, m * 1.5f * Mth.sin(u * 0.043f));
            p.add("hand_" + n, 4 * Mth.sin(u * 0.05f - 1.7f), 0, m * 3 * Mth.sin(u * 0.039f));
            // (Drumming, one after the other.)
            float drum = burst(t, s.seed, 30 + i, 140, 54);
            for (int f = 1; f <= 4; f++) {
                float c = 5 * Mth.sin(u * 0.09f - f * 0.8f) + 24 * drum * Math.max(0, Mth.sin(t * 0.75f - f * 0.9f)) - 6 * drum;
                p.add("finger_" + n + "_" + f, c, 0, 0);
                p.add("claw_" + n + "_" + f, c * 0.8f, 0, 0);
            }
            p.add("shank_" + n, 2.5f * Mth.sin(u * 0.05f) + 2 * later, 0, m * 1.6f * Mth.sin(u * 0.044f));
        }
        return p;
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(NAME);
        if (model == null) return;
        int light = LightCoordsUtil.pack(Math.max(12, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        BbModel.Posing pose = pose(s);
        ps.pushPose();
        ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
        ps.scale(SCALE, SCALE, SCALE);
        // (Its light and shade are drawn on it, as the Finger Bearer's are.)
        c.submitCustomGeometry(ps, SKIN, (p, b) -> model.render(p, b, pose, light, -1, OverlayTexture.NO_OVERLAY, true));
        ps.popPose();
        super.submit(s, ps, c, cam);
    }
}
