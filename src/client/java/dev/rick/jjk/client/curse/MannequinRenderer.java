package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.curse.Mannequin;
import dev.rick.jjk.curse.Mannequin.Mood;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * The Mannequin and its dummies, drawn from cubes (tools/voxel_mannequin.py). Nothing about it ever moves slowly: it has poses, and is in one
 * or in the next, and what there is between two of them is a smear of every part that went ({@link Drag}). Between those it is stock-still,
 * all but its eyes, once it has any.
 */
public class MannequinRenderer extends EntityRenderer<Mannequin, MannequinRenderer.State> {
    public static final String NAME = "mannequin";
    private static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png")), SHAPE = RenderTypes.outline(JJK.id("textures/entity/" + NAME + ".png"));
    private static final float SCALE = 0.94f / 16, LAG = 1.5f;
    private static final int EYES = 11;
    private static final BitSet ALL = new BitSet();
    private static final List<String> ARM = List.of("arm_right", "forearm_right", "hand_right");

    static {
        ALL.set(0, 4096);
    }

    public static class State extends EntityRenderState {
        float yaw;
        int seed;
        @Nullable Pose pose;
        boolean smeared;
        final Map<String, Matrix4f> half = new HashMap<>(), before = new HashMap<>();
        final Map<String, Vector3f> middle = new HashMap<>();
        @Nullable Vec3 arm;
        float armYaw;
    }

    private record Was(float t, Map<String, Matrix4f> bones, Vec3 at) {}

    private static final class Known {
        final Deque<Was> was = new ArrayDeque<>();
        Map<String, float[]> now = new HashMap<>();
        float seen = -99, turned;
        @Nullable Vec3 arm;
        float armYaw;
    }

    private static final Map<Integer, Known> KNOWN = new HashMap<>();

    public MannequinRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.4f;
    }

    @Override
    protected boolean affectedByCulling(Mannequin e) {
        // (Its arm may be in the picture when it isn't, and what it leaves behind it.)
        return e.lifeless() || !e.eyes();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    // ---------------------------------------------------------------- how it stands

    private static final class Pose implements BbModel.Posing {
        final Map<String, float[]> turned = new HashMap<>(), put = new HashMap<>(), sized = new HashMap<>();
        Predicate<String> shown = b -> true;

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
            return put.get(bone);
        }

        @Override
        public float @Nullable [] scale(String bone) {
            return sized.get(bone);
        }

        @Override
        public @Nullable BitSet gone(String bone) {
            return shown.test(bone) ? null : ALL;
        }
    }

    /** Only one part of it. */
    private record Only(BbModel.Posing all, String one) implements BbModel.Posing {
        @Override
        public float @Nullable [] rot(String bone) {
            return all.rot(bone);
        }

        @Override
        public float @Nullable [] pos(String bone) {
            return all.pos(bone);
        }

        @Override
        public float @Nullable [] scale(String bone) {
            return all.scale(bone);
        }

        @Override
        public @Nullable BitSet gone(String bone) {
            return bone.equals(one) ? all.gone(bone) : ALL;
        }
    }

    private static final class Sheet extends HashMap<String, float[]> {
        /** Degrees: forward, round to its left, and out to its left. */
        Sheet with(String bone, float x, float y, float z) {
            put(bone, new float[] {x, y, z});
            return this;
        }
    }

    /** Each of its poses; left and right are its own. */
    private static final Sheet[] STANDS = {
            new Sheet(),
            // It reaches for you with both hands.
            new Sheet().with("chest", -10, 0, 0).with("head", -6, 0, 24).with("arm_left", 86, 0, 8).with("arm_right", 74, 0, -10).with("forearm_left", 8, 0, 0).with("forearm_right", 26, 0, 0).with("hand_left", 34, 0, 0).with("hand_right", 40, 0, 0).with("thigh_right", 16, 0, 0).with("shin_right", -14, 0, 0),
            // All of it over to one side, to see you round something.
            new Sheet().with("hips", 0, 0, -6).with("waist", 0, 0, 16).with("chest", -6, 0, 22).with("head", 4, 0, 30).with("arm_left", -6, 0, 30).with("arm_right", 10, 0, 4).with("forearm_left", 20, 0, 0).with("thigh_left", 0, 0, 12).with("thigh_right", 0, 0, -2),
            // Down, hands on the floor nearly, its head up.
            new Sheet().with("hips", -24, 0, 0).with("chest", -30, 0, 0).with("head", 52, 0, -12).with("arm_left", 64, 0, 22).with("arm_right", 50, 0, -26).with("forearm_left", 10, 0, 0).with("forearm_right", 24, 0, 0).with("thigh_left", 104, 0, 24).with("shin_left", -118, 0, 0).with("thigh_right", 82, 0, -24).with("shin_right", -122, 0, 0),
            // One arm up over its head, to come down with.
            new Sheet().with("waist", 4, -14, 0).with("chest", 8, -20, -4).with("head", -10, 26, 8).with("arm_right", 176, 0, -14).with("forearm_right", 34, 0, 0).with("hand_right", 20, 0, 0).with("arm_left", 34, 0, 14).with("forearm_left", 40, 0, 0).with("thigh_left", 20, 0, 4).with("shin_left", -16, 0, 0).with("thigh_right", -12, 0, -4),
            // Its back to you, all but its head.
            new Sheet().with("hips", 0, 96, 0).with("waist", 0, 30, 0).with("chest", 0, 26, 0).with("head", 0, -150, 10).with("arm_left", -14, 0, 10).with("arm_right", -14, 0, -10).with("forearm_left", 12, 0, 0),
            // Off for a walk.
            new Sheet().with("chest", -8, 12, 0).with("head", 6, -12, -16).with("arm_left", -32, 0, 8).with("arm_right", 38, 0, -6).with("forearm_left", 22, 0, 0).with("forearm_right", 30, 0, 0).with("thigh_left", 32, 0, 0).with("shin_left", -8, 0, 0).with("thigh_right", -22, 0, 0).with("shin_right", -18, 0, 0)};
    private static final Sheet
            DOWNWARD = new Sheet().with("waist", -14, 12, 0).with("chest", -26, 28, 0).with("head", 20, -30, 12).with("arm_right", 34, 0, 20).with("forearm_right", 10, 0, 0).with("arm_left", -40, 0, 18).with("forearm_left", 30, 0, 0).with("thigh_left", 34, 0, 0).with("shin_left", -40, 0, 0).with("thigh_right", -22, 0, 0).with("shin_right", -12, 0, 0),
            DRAWN = new Sheet().with("hips", 0, 18, 0).with("waist", -6, -34, 0).with("chest", -12, -56, 6).with("head", 8, 72, -14).with("arm_right", -58, 0, -30).with("forearm_right", 104, 0, 0).with("hand_right", 30, 0, 0).with("arm_left", 84, 0, 26).with("forearm_left", 6, 0, 0).with("thigh_left", 62, 0, 4).with("shin_left", -62, 0, 0).with("thigh_right", -34, 0, -6).with("shin_right", -34, 0, 0),
            THROWN = new Sheet().with("hips", -12, -10, 0).with("waist", -12, 30, 0).with("chest", -18, 58, 0).with("head", 26, -76, 8).with("arm_right", 104, 0, 26).with("forearm_right", 2, 0, 0).with("hand_right", 10, 0, 0).with("arm_left", -66, 0, 22).with("forearm_left", 24, 0, 0).with("thigh_right", 66, 0, -4).with("shin_right", -40, 0, 0).with("thigh_left", -46, 0, 0).with("shin_left", -16, 0, 0),
            BROKEN = new Sheet().with("hips", -12, 0, -8).with("waist", -26, 0, 8).with("chest", -38, 14, 12).with("head", -30, -10, 26).with("arm_left", 62, 0, 10).with("forearm_left", 16, 0, 0).with("thigh_left", 86, 0, 14).with("shin_left", -96, 0, 0).with("thigh_right", -6, 0, -8).with("shin_right", -84, 0, 0),
            WOUND = new Sheet().with("waist", 0, -58, 0).with("chest", 0, -78, 0).with("head", 0, 92, 0).with("arm_left", 20, 0, 84).with("arm_right", 20, 0, -84).with("thigh_left", 10, 0, 16).with("thigh_right", 10, 0, -16).with("shin_left", -16, 0, 0).with("shin_right", -16, 0, 0),
            SPUN = new Sheet().with("arm_left", 8, 0, 92).with("arm_right", 8, 0, -92).with("thigh_left", 10, 0, 16).with("thigh_right", 10, 0, -16).with("shin_left", -16, 0, 0).with("shin_right", -16, 0, 0),
            HURT = new Sheet().with("waist", 14, 0, 0).with("chest", 26, 18, 0).with("head", 34, 0, -20).with("arm_left", 40, 0, 40).with("arm_right", 20, 0, -50).with("forearm_left", 30, 0, 0).with("forearm_right", 50, 0, 0).with("thigh_left", 24, 0, 0).with("shin_left", -12, 0, 0),
            OPENS = new Sheet().with("chest", 12, 0, 0).with("head", 20, 0, 0).with("arm_left", 128, 0, 26).with("arm_right", 128, 0, -26).with("forearm_left", 112, 0, 0).with("forearm_right", 112, 0, 0).with("hand_left", 30, 0, 0).with("hand_right", 30, 0, 0);

    private static Sheet sheet(Mannequin e, Mood m, float since) {
        return switch (m) {
            case STILL, HOLD -> STANDS[Mth.clamp(e.pose(), 0, STANDS.length - 1)];
            case RAISE -> since < 3 ? STANDS[0] : STANDS[Mannequin.ARMS_UP];
            case STRIKE -> DOWNWARD;
            case CRACK -> OPENS;
            case DRAW -> DRAWN;
            case LUNGE -> THROWN;
            case OPEN -> BROKEN;
            case WIND -> WOUND;
            case SPIN -> SPUN;
            case REEL -> HURT;
        };
    }

    private static float jerk(float t, int seed, int k, float every) {
        return Stretch.hash(Mth.floor(t / every) * 31 + k, seed) * 2 - 1;
    }

    @Override
    public void extractRenderState(Mannequin e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        BbModel model = BbModels.get(NAME);
        s.pose = null;
        if (model == null) return;
        s.yaw = e.getYRot();
        s.seed = e.getId();
        s.smeared = false;
        s.arm = null;
        float now = e.tickCount + partial;
        Mood m = e.mood();
        Pose p = new Pose();
        if (e.lifeless()) {
            // (As it was put down, whenever that was; its arms not quite like the next one's.)
            STANDS[Mth.clamp(e.pose(), 0, STANDS.length - 1)].forEach((b, r) -> p.add(b, r[0], r[1], r[2]));
            p.add("head", 0, 14 * jerk(0, s.seed, 1, 1), 0);
            p.add("arm_left", 5 * jerk(0, s.seed, 2, 1), 0, 3);
            p.add("arm_right", 5 * jerk(0, s.seed, 3, 1), 0, -3);
            p.shown = b -> !b.startsWith("eye");
            stands(model, p);
            s.pose = p;
            return;
        }
        if (KNOWN.size() > 48) KNOWN.clear();
        Known k = KNOWN.computeIfAbsent(e.getId(), i -> new Known());
        float dt = k.seen < 0 || now < k.seen || now - k.seen > 10 ? 99 : now - k.seen, since = now - e.began;
        k.seen = now;
        if (dt == 99) k.was.clear();
        // From one to the next in about a tick, whatever there is to go.
        Sheet to = sheet(e, m, since);
        float q = 1 - (float) Math.exp(-2.6 * dt);
        Map<String, float[]> got = new HashMap<>();
        for (String b : model.bones.keySet()) {
            float[] a = k.now.getOrDefault(b, new float[3]), c = to.getOrDefault(b, new float[3]);
            float[] r = {Mth.lerp(q, a[0], c[0]), Mth.lerp(q, a[1], c[1]), Mth.lerp(q, a[2], c[2])};
            got.put(b, r);
            p.add(b, r[0], r[1], r[2]);
        }
        k.now = got;
        boolean eyes = e.eyes();
        // What it can't keep still, once it is out.
        if (m == Mood.DRAW || m == Mood.WIND || m == Mood.RAISE) {
            float f = Math.min(1, since / m.ticks) * 3.2f;
            for (String b : List.of("chest", "head", "arm_right", "forearm_left")) p.add(b, f * jerk(now, s.seed, b.hashCode(), 0.7f), f * jerk(now, s.seed, b.hashCode() + 1, 0.7f), 0);
        }
        if (eyes) {
            p.add("head", 3.5f * jerk(now, s.seed, 5, 2.3f), 5 * jerk(now, s.seed, 6, 3.1f), 9 * jerk(now, s.seed, 7, 4.7f));
            float swell = 1.22f + 0.04f * Mth.sin(now * 0.5f) + (m == Mood.DRAW || m == Mood.WIND ? 0.1f * Math.min(1, since / 10) : m == Mood.OPEN ? -0.1f : 0);
            p.sized.put("head", new float[] {swell, swell, swell});
        }
        if (m == Mood.SPIN) {
            float turn = 78 - 136 + Math.min(1, since / 13f) * 720;
            p.add("waist", 0, turn * 0.5f - 29, 0);
            p.add("chest", 0, turn * 0.5f, 0);
        }
        float parts = m == Mood.RAISE || m == Mood.STILL && e.pose() == Mannequin.ARMS_UP ? 0.16f : m == Mood.CRACK ? 0.1f + 0.5f * Mth.clamp(since / 24, 0, 1) + 0.12f * jerk(now, s.seed, 9, 1) : 0;
        if (m == Mood.CRACK) {
            float f = 6 * Mth.clamp(since / 20, 0, 1);
            p.add("head", f * jerk(now, s.seed, 10, 0.8f), f * jerk(now, s.seed, 11, 0.8f), 0);
            p.add("chest", 0.5f * f * jerk(now, s.seed, 12, 0.9f), 0, 0.5f * f * jerk(now, s.seed, 13, 0.9f));
        }
        p.put.put("mask_left", new float[] {-parts, 0, 0});
        p.put.put("mask_right", new float[] {parts, 0, 0});
        // Each of its eyes on you; or not.
        for (int i = 1; i <= EYES; i++) {
            boolean strays = Stretch.hash(Mth.floor(now / 9 + i * 0.37f) * 31 + i, s.seed) > (m == Mood.DRAW || m == Mood.WIND ? 1 : 0.7f);
            p.add("eye_" + i, strays ? 40 * jerk(now, s.seed, 20 + i, 5) : 3 * jerk(now, s.seed, 40 + i, 2), strays ? 40 * jerk(now, s.seed, 60 + i, 5) : 3 * jerk(now, s.seed, 80 + i, 2), 0);
            // (They shut, one now and another then.)
            float shut = m != Mood.OPEN && Stretch.hash(Mth.floor(now / 3) * 31 + 100 + i, s.seed) > 0.95f ? 0.25f : 1;
            p.sized.put("eye_" + i, new float[] {1, shut, 1});
        }
        boolean off = m == Mood.OPEN;
        p.shown = b -> !(b.equals("stand")) && (eyes ? !b.startsWith("mask") : parts > 0 || !b.startsWith("eye")) && !(off && ARM.contains(b));
        stands(model, p);
        if (off && k.arm != null) {
            s.arm = k.arm.subtract(e.getPosition(partial));
            s.armYaw = k.armYaw;
        }
        s.pose = p;
        past(model, k, s, e.getPosition(partial), now);
    }

    /** Its feet are on the floor, however it stands. */
    private static void stands(BbModel model, Pose p) {
        float low = 99;
        for (String side : new String[] {"left", "right"}) {
            float[] a = p.turned.get("thigh_" + side), b = p.turned.get("shin_" + side);
            // (Flat, as near as an ankle can do it.)
            if (a != null || b != null) p.add("foot_" + side, Mth.clamp(((a == null ? 0 : a[0]) + (b == null ? 0 : b[0])) * Mth.RAD_TO_DEG, -40, 40), 0, 0);
            Vector3f ankle = model.locate("foot_" + side, p, new Vector3f()), knee = model.locate("shin_" + side, p, new Vector3f());
            if (ankle != null && knee != null) low = Math.min(low, Math.min(ankle.y - 1.9f, knee.y - 1.1f));
        }
        if (low < 90) p.put.put("hips", new float[] {0, -low, 0});
    }

    /** What of it was somewhere else a moment ago. */
    private static void past(BbModel model, Known k, State s, Vec3 at, float now) {
        Matrix4f base = new Matrix4f().rotateY((180 - s.yaw) * Mth.DEG_TO_RAD).scale(SCALE);
        Map<String, Matrix4f> bones = new HashMap<>();
        for (String b : model.bones.keySet()) bones.put(b, new Matrix4f(base).mul(model.frame(b, s.pose)));
        k.was.addLast(new Was(now, bones, at));
        while (k.was.size() > 2 && now - k.was.getFirst().t > LAG + 1.2f) k.was.removeFirst();
        if (now - k.was.getFirst().t < 0.3f) return;
        Was half = at(k, now - LAG / 2), before = at(k, now - LAG);
        s.half.clear();
        s.before.clear();
        s.middle.clear();
        bones.forEach((b, m) -> {
            Matrix4f back = new Matrix4f(m).invert();
            Vec3 h = half.at.subtract(at), f = before.at.subtract(at);
            Matrix4f x = new Matrix4f().translation((float) h.x, (float) h.y, (float) h.z).mul(half.bones.get(b)).mul(back), y = new Matrix4f().translation((float) f.x, (float) f.y, (float) f.z).mul(before.bones.get(b)).mul(back);
            // (The middle of a limb is half-way down it.)
            Vector3f c = new Vector3f(model.bones.get(b).origin);
            if (b.startsWith("arm") || b.startsWith("forearm")) c.y -= 2.5f;
            else if (b.startsWith("thigh") || b.startsWith("shin")) c.y -= 3.2f;
            else if (!b.startsWith("eye") && !b.startsWith("foot")) c.y += b.startsWith("hand") ? -1.6f : 2;
            m.transformPosition(c);
            s.half.put(b, x);
            s.before.put(b, y);
            s.middle.put(b, c);
            s.smeared |= Drag.moved(y, c);
        });
    }

    private static Was at(Known k, float t) {
        Was best = k.was.getFirst();
        for (Was w : k.was) if (Math.abs(w.t - t) < Math.abs(best.t - t)) best = w;
        return best;
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(NAME);
        Pose pose = s.pose;
        if (model == null || pose == null) return;
        int light = LightCoordsUtil.pack(Math.max(8, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        Matrix4f here = new Matrix4f(ps.last().pose());
        // (Nothing it leaves behind it is ever right in front of somebody's eye.)
        Vec3 eye = cam.pos.subtract(s.x, s.y, s.z);
        boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson(), near = false;
        if (s.smeared) for (String b : List.of("chest", "hand_right", "hand_left")) {
            Vector3f m = s.middle.get(b), h = s.half.get(b).transformPosition(new Vector3f(m)), f = s.before.get(b).transformPosition(new Vector3f(m));
            for (Vector3f v : new Vector3f[] {h, f}) near |= eye.distanceToSqr(v.x, v.y, v.z) < (first ? 1 : 2.6);
        }
        boolean smeared = s.smeared && !near;
        ps.pushPose();
        ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
        ps.scale(SCALE, SCALE, SCALE);
        draw(s, ps, c, model, pose, here, smeared, SKIN, light, -1);
        if (s.outlineColor != 0) draw(s, ps, c, model, pose, here, smeared, SHAPE, 0xF000F0, s.outlineColor);
        ps.popPose();
        if (s.arm != null) {
            // Its arm, where that fell.
            Pose arm = new Pose();
            arm.add("forearm_right", 24, 0, 0);
            arm.shown = ARM::contains;
            Vector3f o = model.bones.get("arm_right").origin;
            ps.pushPose();
            ps.translate(s.arm.x, s.arm.y + 0.07, s.arm.z);
            ps.rotate(Axis.YP.rotationDegrees(180 - s.armYaw));
            ps.rotate(Axis.XP.rotationDegrees(90));
            ps.scale(SCALE, SCALE, SCALE);
            ps.translate(-o.x, -o.y, -o.z);
            c.submitCustomGeometry(ps, SKIN, (p, b) -> model.render(p, b, arm, light, -1, OverlayTexture.NO_OVERLAY, true));
            ps.popPose();
        }
        super.submit(s, ps, c, cam);
    }

    private static void draw(State s, PoseStack ps, SubmitNodeCollector c, BbModel model, Pose pose, Matrix4f here, boolean smeared, RenderType type, int light, int color) {
        if (!smeared) {
            c.submitCustomGeometry(ps, type, (p, b) -> model.render(p, b, pose, light, color, OverlayTexture.NO_OVERLAY, true));
            return;
        }
        Matrix4f back = new Matrix4f(here).invert();
        Map<String, Matrix4f[]> ways = new HashMap<>();
        Map<String, Vector3f> mids = new HashMap<>();
        s.half.forEach((b, m) -> {
            ways.put(b, new Matrix4f[] {new Matrix4f(here).mul(m).mul(back), new Matrix4f(here).mul(s.before.get(b)).mul(back)});
            mids.put(b, here.transformPosition(new Vector3f(s.middle.get(b))));
        });
        int seed = s.seed;
        c.submitCustomGeometry(ps, type, (p, b) -> {
            for (BbModel.Group g : model.bones.values()) {
                if (g.cubes.isEmpty() || !pose.shown.test(g.name)) continue;
                Matrix4f[] w = ways.get(g.name);
                model.render(p, Drag.of(b, w[0], w[1], mids.get(g.name), seed), new Only(pose, g.name), light, color, OverlayTexture.NO_OVERLAY, true);
            }
        });
    }

    // ---------------------------------------------------------------- what comes off it

    private static final int[] GREYS = {0x94959A, 0xC9CACC, 0x6A6B70, 0x35363A, 0xAEAFB3}, FLESH = {0x34142E, 0x5C2A4A, 0xE6DCC0, 0x9A1A1E};

    private static void bits(Random r, Vec3 at, double wide, double high, Vec3 way, int n, float size, int[] of, int life) {
        for (int i = 0; i < n; i++) Voxels.chip(at.add(wide * r.nextGaussian(), high * (r.nextDouble() - 0.5), wide * r.nextGaussian()),
                way.scale(0.05 + 0.2 * r.nextDouble()).add(0.06 * r.nextGaussian(), 0.03 + 0.12 * r.nextDouble(), 0.06 * r.nextGaussian()), size * (0.5f + r.nextFloat()), of[r.nextInt(of.length)], life + r.nextInt(25));
    }

    public static void play(String id, int entity, Vec3 at, Vec3 way, float s) {
        Random r = new Random();
        switch (id) {
            case "mann_hit" -> bits(r, at, 0.1, 0.3, way.scale(-0.7), 8 + Math.round(8 * s), 0.055f, GREYS, 30);
            case "mann_crack" -> {
                // Both halves of its face, to either side.
                Vec3 side = new Vec3(-way.z, 0, way.x);
                for (int k = -1; k <= 1; k += 2) bits(r, at.add(side.scale(0.1 * k)), 0.07, 0.3, side.scale(1.1 * k).add(way.scale(0.5)), 20, 0.09f, GREYS, 50);
                for (int i = 0; i < 20; i++) {
                    double a = Math.PI * 2 * i / 20;
                    Voxels.loose(at, side.scale(Math.cos(a)).add(0, Math.sin(a), 0).scale(0.22), 0.05f, 0x9A1A1E, 0x34142E, 8, 0, null);
                }
            }
            case "mann_arm" -> {
                Known k = KNOWN.get(entity);
                if (k != null) {
                    k.arm = new Vec3(at.x, at.y - 1.3, at.z).add(way.scale(0.5));
                    k.armYaw = (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG) + 40;
                }
                bits(r, at, 0.1, 0.2, way, 10, 0.06f, GREYS, 30);
            }
            case "mann_fall", "mann_ends" -> {
                // In the order it stands in: legs, trunk, arms, head.
                for (int i = 0; i < 7; i++) bits(r, at.add(0, 0.2 + 0.25 * i, 0), i > 3 && i < 6 ? 0.2 : 0.11, 0.25, way.scale(0.3 + 0.12 * i), i == 6 ? 12 : 9, 0.11f, GREYS, 50);
                if (id.equals("mann_ends")) {
                    KNOWN.remove(entity);
                    bits(r, at.add(0, 1.75, 0), 0.1, 0.3, way.scale(0.6), 40, 0.07f, FLESH, 50);
                    for (int i = 0; i < EYES; i++) Voxels.chip(at.add(0, 1.75, 0), new Vec3(0.11 * r.nextGaussian(), 0.16 + 0.12 * r.nextDouble(), 0.11 * r.nextGaussian()), 0.09f, 0xFFFAF0, 60);
                }
            }
            default -> {}
        }
    }
}
