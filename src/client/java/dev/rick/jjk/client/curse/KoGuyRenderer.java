package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.bearer.Alive;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.curse.KoGuy;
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
 * Ko-Guy, drawn from his cubes (tools/voxel_ko_guy.py). How he holds himself is worked out every frame, from nothing but the time and
 * where you are: he breathes, his fingers and feelers are never quite still, his head goes over on one side all at once, as an insect's
 * does, his wings shiver, his teeth chatter, and his tail moves as if it weren't his.
 */
public class KoGuyRenderer extends EntityRenderer<KoGuy, KoGuyRenderer.State> {
    public static final String NAME = "ko_guy";
    private static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png"));

    /** (A head taller than the Finger Bearer, bent over as he is.) */
    private static final float SCALE = Alive.SCALE * 1.18f;

    public static class State extends EntityRenderState {
        public float yaw, look, up, seed;
    }

    public KoGuyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.7f;
    }

    /** (His wings reach a long way out of his box.) */
    @Override
    protected boolean affectedByCulling(KoGuy e) {
        return false;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(KoGuy e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        s.look = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - s.yaw), -60, 60);
        s.up = Mth.clamp(Mth.lerp(partial, e.xRotO, e.getXRot()), -40, 40);
        s.seed = (e.getUUID().getLeastSignificantBits() & 1023) * 1.7f;
    }

    /** A pose, in degrees on top of how each bone rests (the same way round as in the tool that made him). */
    private static final class Pose implements BbModel.Posing {
        private final Map<String, float[]> turned = new HashMap<>();

        void add(String bone, float x, float y, float z) {
            float[] r = turned.computeIfAbsent(bone, k -> new float[3]);
            r[0] -= x * Mth.DEG_TO_RAD;
            r[1] -= y * Mth.DEG_TO_RAD;
            r[2] += z * Mth.DEG_TO_RAD;
        }

        /** The same on both sides of him. */
        void both(String bone, float x, float y, float z) {
            add(bone.replace("#", "left"), x, y, z);
            add(bone.replace("#", "right"), x, -y, -z);
        }

        @Override
        public float @Nullable [] rot(String bone) {
            return turned.get(bone);
        }

        @Override
        public float @Nullable [] pos(String bone) {
            return null;
        }

        @Override
        public float @Nullable [] scale(String bone) {
            return null;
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

    private static BbModel.Posing pose(State s) {
        Pose p = new Pose();
        float t = s.ageInTicks + s.seed, breath = Mth.sin(t * 0.085f);
        p.add("torso", 1.6f * breath, 3 * Mth.sin(t * 0.021f) + s.look * 0.12f, 1.2f * Mth.sin(t * 0.033f));
        // Looking at you, and then suddenly looking at you with its head on one side.
        float tilt = snap(t, s.seed, 1, 58, 3.2f), nod = snap(t, s.seed, 2, 41, 2.6f);
        p.add("neck", -0.9f * breath - s.up * 0.3f, -s.look * 0.35f, 0);
        p.add("head", -s.up * 0.6f + 5 * nod, -s.look * 0.5f + 4 * snap(t, s.seed, 3, 73, 2.5f), 15 * tilt * Math.abs(tilt));
        p.add("hood", 1.5f * breath, 0, 0);
        float chatter = burst(t, s.seed, 4, 90, 22);
        p.add("jaw", -2 * (0.5f + 0.5f * breath) - 9 * chatter * (0.5f + 0.5f * Mth.sin(t * 2.3f)) - 13 * burst(t, s.seed, 5, 210, 26), 0, 0);
        p.add("tongue", 6 * Mth.sin(t * 0.4f), 5 * Mth.sin(t * 0.27f), 0);
        for (int side = 0; side < 2; side++) {
            String n = side == 0 ? "left" : "right";
            float m = side == 0 ? 1 : -1, flick = burst(t, s.seed, 10 + side, 47, 9), q = t + side * 31;
            for (int i = 1; i <= 3; i++) p.add("feeler_" + n + "_" + i, i * (3 * Mth.sin(q * 0.11f - i * 0.7f) + 7 * flick), 0, m * i * (2.5f * Mth.sin(q * 0.083f - i * 0.6f) - 5 * flick));
            for (String low : new String[] {"", "_low"}) {
                float u = q + (low.isEmpty() ? 0 : 17), grip = burst(t, s.seed, 20 + side + (low.isEmpty() ? 0 : 2), 120, 30);
                p.add("arm" + low + "_" + n, 2.5f * Mth.sin(u * 0.047f), 0, m * (1.8f * breath + 2 * Mth.sin(u * 0.039f)));
                p.add("forearm" + low + "_" + n, 4 * Mth.sin(u * 0.055f + 1) + 8 * grip, 0, 0);
                p.add("hand" + low + "_" + n, 5 * Mth.sin(u * 0.061f + 2), 4 * m * Mth.sin(u * 0.043f), 0);
                // His fingers go one after another, as if he were counting on them.
                for (int i = 1; i <= 5; i++) {
                    float f = 7 * Mth.sin(u * 0.13f - i * 0.8f) + 26 * grip;
                    p.add("finger" + low + "_" + n + "_" + i, f, 0, 0);
                    p.add("claw" + low + "_" + n + "_" + i, f * 1.1f, 0, 0);
                }
            }
        }
        float buzz = burst(t, s.seed, 30, 110, 16), shiver = buzz * Mth.sin(t * 3.1f);
        p.both("wing_#", 4 * breath + 4 * shiver, 0, 4 * Mth.sin(t * 0.05f) + 13 * shiver);
        p.both("wing_low_#", -3 * breath - 4 * shiver, 0, 4 * Mth.sin(t * 0.05f - 0.9f) - 12 * shiver);
        p.both("wing_tip_#", 5 * Mth.sin(t * 0.05f - 0.8f) + 8 * shiver, 0, 0);
        p.both("wing_low_tip_#", 5 * Mth.sin(t * 0.05f - 1.6f) - 8 * shiver, 0, 0);
        for (int i = 1; i <= 5; i++) p.add("tail_" + i, 2.2f * Mth.sin(t * 0.06f - i * 0.5f), 0, 4.5f * Mth.sin(t * 0.045f - i * 0.65f));
        float stab = burst(t, s.seed, 40, 150, 12);
        p.add("stinger", 5 * Mth.sin(t * 0.09f) + 24 * stab, 0, 6 * Mth.sin(t * 0.045f - 3.9f));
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
