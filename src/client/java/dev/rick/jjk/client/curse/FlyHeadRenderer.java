package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.curse.FlyHead;
import dev.rick.jjk.curse.FlyHead.Mood;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * A Fly Head, drawn from its cubes (tools/voxel_fly_head.py), whichever of the five kinds it is. How it holds itself is worked out every frame: its wings
 * beat, its eyes go where they like, its legs hang and trail; and whenever it goes anywhere it is a smear
 * ({@link Stretch}), with its eyes in it more than once, and then it snaps together and wobbles.
 */
public class FlyHeadRenderer extends EntityRenderer<FlyHead, FlyHeadRenderer.State> {
    /** What one kind is drawn with. */
    private record Look(String name, RenderType skin, RenderType shape, RenderType thin) {
        static Look of(FlyHead.Kind k) {
            String n = "fly_head_" + k.name().toLowerCase(java.util.Locale.ROOT);
            var skin = JJK.id("textures/entity/" + n + ".png");
            return new Look(n, RenderTypes.entityCutout(skin), RenderTypes.outline(skin), RenderTypes.entityTranslucent(skin));
        }
    }

    private static final Look[] LOOKS = java.util.Arrays.stream(FlyHead.Kind.values()).map(Look::of).toArray(Look[]::new);
    private static final float SCALE = 1 / 16f, MID = 8;
    /** How long ago its back is where it was (ticks), and in how many pieces the way from there is. */
    private static final float LAG = 2.1f;
    private static final int PARTS = 8;
    private static final BitSet ALL = new BitSet();

    static {
        ALL.set(0, 4096);
    }

    public static class State extends EntityRenderState {
        float yaw, scream;
        boolean blurred;
        Look look = LOOKS[0];
        int seed;
        Vec3 off = Vec3.ZERO;
        @Nullable Pose pose;
        Stretch.@Nullable Way way;
    }

    /** One of them, as this client knows it. */
    private static final class Known {
        /** Where its middle has been drawn, and when. */
        final Vec3[] at = new Vec3[48];
        final float[] when = new float[48];
        int n;
        Mood mood = Mood.HOVER;
        FlyHead.Kind kind = FlyHead.Kind.FROG;
        float began, fast, stopped = -99, hard, seen;
        Vec3 trails = Vec3.ZERO;

        Vec3 was(float t) {
            Vec3 later = at[n - 1 & 47];
            float tl = when[n - 1 & 47];
            for (int i = 2; i <= Math.min(n, 48); i++) {
                Vec3 a = at[n - i & 47];
                float ta = when[n - i & 47];
                if (ta <= t) return a.lerp(later, tl - ta < 1e-4f ? 1 : (t - ta) / (tl - ta));
                later = a;
                tl = ta;
            }
            return later;
        }
    }

    private static final Map<Integer, Known> KNOWN = new HashMap<>();

    public FlyHeadRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.25f;
    }

    @Override
    protected boolean affectedByCulling(FlyHead e) {
        // (What it leaves behind it may be in front of you.)
        return e.getDeltaMovement().lengthSqr() < 0.04;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FlyHead e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        if (KNOWN.size() > 96) KNOWN.clear();
        Known k = KNOWN.computeIfAbsent(e.getId(), i -> new Known());
        float now = e.tickCount + partial;
        if (now < k.seen || now - k.seen > 20) k.n = 0;
        float dt = k.n == 0 ? 0 : Math.min(3, now - k.seen);
        k.seen = now;
        Mood mood = e.mood();
        if (mood != k.mood) {
            k.mood = mood;
            k.began = e.began;
        }
        s.seed = e.getId();
        k.kind = e.kind();
        s.look = LOOKS[k.kind.ordinal()];
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        Vec3 stands = e.getPosition(partial), half = new Vec3(0, e.getBbHeight() / 2, 0), mid = stands.add(half);
        // (Hanging on to somebody it is where they are, as they are drawn, and not a tick behind.)
        if (mood == Mood.CLING && e.watched() instanceof LivingEntity who) mid = who.getPosition(partial).add(FlyHead.hold(e.slot(), Mth.rotLerp(partial, who.yBodyRotO, who.yBodyRot)));
        s.off = mid.subtract(stands);
        if (k.n == 0 || dt > 0) {
            k.at[k.n & 47] = mid;
            k.when[k.n & 47] = now;
            k.n++;
        }
        Vec3 was = k.was(now - LAG);
        float length = (float) mid.distanceTo(was), much = Mth.clamp((length - 0.28f) / 0.35f, 0, 1);
        s.way = null;
        // (Riding on somebody who runs it isn't going anywhere itself.)
        if (much > 0 && !(mood == Mood.CLING && now - k.began > 3) && length < 9) {
            Vector3f[] at = new Vector3f[PARTS + 1];
            for (int i = 0; i <= PARTS; i++) at[i] = k.was(now - LAG * i / PARTS).subtract(mid).toVector3f();
            at[0].zero();
            s.way = new Stretch.Way(at, length, much);
        }
        if (k.fast > 0.75f && length < 0.55f) {
            k.stopped = now;
            k.hard = Math.min(1, k.fast / 1.6f);
            k.fast = 0;
        } else k.fast = Math.max(length, k.fast - 0.1f * dt);
        Vec3 v = mid.subtract(k.was(now - 1));
        k.trails = k.trails.lerp(v, 1 - Math.exp(-0.5 * dt));
        s.scream = mood == Mood.AIM ? Mth.clamp((now - k.began) / FlyHead.AIMS, 0, 1) : 0;
        s.blurred = k.kind == FlyHead.Kind.GRUB && mood != Mood.CLING && (mood != Mood.DAZED || luck(now, e.getId(), 77, 5) > 0.55f);
        s.pose = pose(e, k, s, now, partial, mid);
    }

    /** A pose, in degrees on top of how each bone rests (the same way round as in the tool that made it). */
    private static final class Pose implements BbModel.Posing {
        private final Map<String, float[]> turned = new HashMap<>(), sized = new HashMap<>();

        void add(String bone, float x, float y, float z) {
            float[] r = turned.computeIfAbsent(bone, k -> new float[3]);
            r[0] -= x * Mth.DEG_TO_RAD;
            r[1] -= y * Mth.DEG_TO_RAD;
            r[2] += z * Mth.DEG_TO_RAD;
        }

        void both(String bone, float x, float y, float z) {
            add(bone + "_left", x, y, z);
            add(bone + "_right", x, -y, -z);
        }

        void size(String bone, float x, float y, float z) {
            sized.put(bone, new float[] {x, y, z});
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
            return sized.get(bone);
        }
    }

    /** Only some of it. */
    private record Some(BbModel.Posing all, java.util.function.Predicate<String> which) implements BbModel.Posing {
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
            return which.test(bone) ? null : ALL;
        }
    }

    /** Between 0 and 1, another every {@code every} ticks. */
    private static float luck(float t, int seed, int k, float every) {
        return Stretch.hash(Mth.floor(t / every) * 31 + k, seed);
    }

    /** From one place to the next, held there: between -1 and 1. */
    private static float snap(float t, int seed, int k, float every, float fast) {
        int n = Mth.floor(t / every);
        float q = Mth.clamp((t - n * every) / fast, 0, 1);
        q = q * q * (3 - 2 * q);
        return Mth.lerp(q, Stretch.hash((n - 1) * 31 + k, seed), Stretch.hash(n * 31 + k, seed)) * 2 - 1;
    }

    private static Pose pose(FlyHead e, Known k, State s, float now, float partial, Vec3 mid) {
        Pose p = new Pose();
        int seed = e.getId();
        float t = now + seed * 7.3f, since = now - k.began, q = s.scream;
        Mood m = k.mood;
        // How it is going, as it sees that: forward, and to its side.
        float yaw = s.yaw * Mth.DEG_TO_RAD;
        float on = (float) (-Math.sin(yaw) * k.trails.x + Math.cos(yaw) * k.trails.z), side = (float) (Math.cos(yaw) * k.trails.x + Math.sin(yaw) * k.trails.z), rise = (float) k.trails.y;
        float pitch = -Mth.lerp(partial, e.xRotO, e.getXRot());
        boolean gone = m == Mood.DAZED, down = gone && e.onGround();
        float shake = q * q * 7;
        if (!gone) {
            p.add("body", pitch * (m == Mood.HOVER || m == Mood.SCATTER ? 0.5f : 1) + Mth.clamp(-38 * on, -35, 35) + 3 * Mth.sin(t * 0.31f) + 26 * q + shake * Mth.sin(t * 5.1f), shake * Mth.sin(t * 4.3f + 1),
                    Mth.clamp(45 * side, -40, 40) + 5 * Mth.sin(t * 0.23f) + 14 * snap(t, seed, 1, 46, 2.5f) * (1 - q));
        } else if (down) p.add("body", 10 * Mth.sin(t * 0.9f), 9 * snap(t, seed, 4, 7, 2), 180 + 9 * Mth.sin(t * 1.7f));
        else p.add("body", since * 31, 0, since * 23);
        // Its eyes: on you, mostly; each by itself, now and then.
        float swell = m == Mood.AIM ? 1 + 0.42f * q * q + 0.05f * Mth.sin(t * 4) * q : m == Mood.DIVE ? 1.16f : 1;
        for (int i = 0; i < 2; i++) {
            String n = i == 0 ? "left" : "right";
            float sign = i == 0 ? 1 : -1;
            boolean strays = m == Mood.HOVER && luck(t, seed, 9 + i, 37) > 0.62f;
            float x = gone ? 34 * Mth.sin(t * 0.55f + i * 2) : m == Mood.CLING ? 30 : strays ? 30 * snap(t, seed, 20 + i, 11, 1.6f) : 3 * snap(t, seed, 22, 9, 1);
            float y = gone ? 34 * Mth.cos(t * 0.55f + i * 2) : strays ? 38 * snap(t, seed, 24 + i, 13, 1.6f) : 4 * snap(t, seed, 26, 8, 1);
            p.add("eye_" + n, x, y, 0);
            p.size("eye_" + n, swell, swell, swell);
            // Legs, however many, which it has no use for.
            for (int j = 1; j <= 3; j++) {
                float trail = Mth.clamp(70 * on, -60, 60) + 5 * Mth.sin(t * 0.37f - j * 0.9f);
                if (m == Mood.CLING) p.add("leg_" + n + "_" + j, 62 - 20 * j + 7 * Mth.sin(t * 0.8f + j * 2 + i), 0, -20 * sign);
                else if (gone) p.add("leg_" + n + "_" + j, 26 * Mth.sin(t * 1.3f + j * 2.1f + i), 0, sign * 14 * Mth.sin(t * 1.1f + j));
                else p.add("leg_" + n + "_" + j, -trail - 34 * (m == Mood.DIVE ? 1 : 0), 0, sign * (4 * Mth.sin(t * 0.29f + j) - 26 * q - Mth.clamp(60 * rise, -30, 30)) - 30 * side);
            }
        }
        float gnaw = m == Mood.CLING ? 9 + 9 * Mth.sin(t * 1.15f) : m == Mood.AIM ? 5 + 20 * q + 5 * q * Mth.sin(t * 6) : m == Mood.DIVE ? 34 : gone ? 17 : 1.5f + 1.5f * Mth.sin(t * 0.17f) + 6 * Math.max(0, Mth.sin(t * 2.6f)) * (luck(t, seed, 3, 29) > 0.7f ? 1 : 0);
        p.add("jaw", -gnaw, 0, 0);
        p.both("feeler", -16 * q + 6 * Mth.sin(t * 0.21f) - Mth.clamp(50 * on, -40, 40) + 15 * snap(t, seed, 5, 23, 1.5f), 0, 6 * Mth.sin(t * 0.33f));
        float sways = 5 * Mth.sin(t * 0.27f), lifts = Mth.clamp(42 * on, -30, 40);
        p.add("tail_1", -sways * 0.6f - lifts - 20 * q + (m == Mood.CLING ? 24 : 0), 8 * Mth.sin(t * 0.19f) - 40 * side, 0);
        p.add("head", 7 * snap(t, seed, 30, 31, 2) + 10 * q, 12 * snap(t, seed, 31, 27, 1.8f) * (1 - q), 13 * snap(t, seed, 32, 43, 2.4f) * (1 - q));
        p.add("tail_2", -sways - lifts * 0.8f - 16 * q + (m == Mood.CLING ? 20 + 8 * Mth.sin(t * 1.15f) : 0), 10 * Mth.sin(t * 0.19f - 0.8f) - 40 * side, 0);
        // Its wings: to and fro, as fast as the kind of them goes. A grub's are never seen, only where they have been.
        boolean grub = k.kind == FlyHead.Kind.GRUB, still = m == Mood.CLING || gone && luck(now, seed, 77, 5) < 0.55f;
        float flap = Mth.sin(t * (grub ? 2.75f : k.kind == FlyHead.Kind.BALLOON ? 2.1f : 1.45f)), twitch = 22 * Math.max(0, Mth.sin(t * 2.9f)) * (luck(t, seed, 6, 17) > 0.7f ? 1 : 0);
        float beat = still ? -46 + twitch : m == Mood.DIVE ? -38 + 16 * flap : -6 + 40 * flap * (1 - 0.4f * q);
        p.both("wing", 0, beat, still ? -16 : 22 * q + 9 * Mth.cos(t * 1.45f));
        for (int i = 0; i < 2; i++) p.both("blur" + i, 0, still ? -40 : 14 * (luck(t, seed, 7 + i, 0.8f) - 0.5f), 20 * q + 16 * (luck(t, seed, 12 + i, 0.8f) - 0.5f));
        // Stopped dead, it goes flat against nothing, and wobbles back.
        float w = now - k.stopped;
        float squash = w < 0 || w > 9 ? 0 : 0.34f * k.hard * (float) Math.exp(-0.42 * w) * Mth.cos(w * 1.5f);
        float pulls = -0.10f * q + (m == Mood.AIM ? 0.03f * Mth.sin(t * 5) * q : 0);
        p.size("body", 1 + squash * 0.55f + pulls * -0.6f, 1 + squash * 0.55f + pulls * -0.6f, 1 - squash + pulls);
        return p;
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(s.look.name);
        if (model == null || s.pose == null) return;
        int light = LightCoordsUtil.pack(Math.max(11, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        Pose pose = s.pose;
        // (Right at somebody's eye it is not there, and neither is its smear: it must never be a wall.)
        float clear = Minecraft.getInstance().options.getCameraType().isFirstPerson() ? 0.85f : 1.7f;
        Vec3 from = new Vec3(s.x, s.y, s.z).add(s.off).subtract(cam.pos);
        if (from.length() < clear) return;
        ps.pushPose();
        ps.translate(s.off.x, s.off.y, s.off.z);
        Matrix4f here = new Matrix4f(ps.last().pose());
        ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
        ps.scale(SCALE, SCALE, SCALE);
        ps.translate(0, -MID, 0);
        Stretch.Way way = s.way;
        if (way != null) for (Vector3f a : way.at()) if (from.add(a.x, a.y, a.z).length() < clear + 0.5f) {
            way = null;
            break;
        }
        draw(s, ps, c, model, pose, here, way, light);
        super.submit(s, ps, c, cam);
    }

    private static void draw(State s, PoseStack ps, SubmitNodeCollector c, BbModel model, Pose pose, Matrix4f here, Stretch.@Nullable Way way, int light) {
        BbModel.Posing solid = new Some(pose, b -> !b.startsWith("blur"));
        // (Its light and shade are drawn on it, as the other curses' are.)
        c.submitCustomGeometry(ps, s.look.skin, (p, b) -> model.render(p, way == null ? b : new Stretch(b, here, way, s.seed), solid, light, -1, OverlayTexture.NO_OVERLAY, true));
        // (What it is outlined by; and in the Hush, what keeps its colour.)
        if (s.outlineColor != 0) c.submitCustomGeometry(ps, s.look.shape, (p, b) -> model.render(p, way == null ? b : new Stretch(b, here, way, s.seed), solid, 0xF000F0, s.outlineColor, OverlayTexture.NO_OVERLAY, true));
        if (s.blurred) {
            BbModel.Posing wings = new Some(pose, b -> b.startsWith("blur"));
            c.submitCustomGeometry(ps, s.look.thin, (p, b) -> model.render(p, way == null ? b : new Stretch(b, here, way, s.seed), wings, light, 0x62FFFFFF, OverlayTexture.NO_OVERLAY, true));
        }
        ps.popPose();
        // Its eyes are in the smear more than once, the way they are when this is drawn by hand.
        if (way != null && way.length() > 0.8f) for (int i = 1; i <= (way.length() > 1.5f ? 2 : 1); i++) {
            Vector3f at = way.at()[i * 3];
            float small = 1 - 0.2f * i;
            BbModel.Posing eyes = new Some(pose, b -> b.startsWith("eye"));
            ps.pushPose();
            ps.translate(s.off.x + at.x, s.off.y + at.y, s.off.z + at.z);
            ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
            ps.scale(SCALE * small, SCALE * small, SCALE * small);
            ps.translate(0, -MID, 0);
            c.submitCustomGeometry(ps, s.look.skin, (p, b) -> model.render(p, b, eyes, light, -1, OverlayTexture.NO_OVERLAY, true));
            if (s.outlineColor != 0) c.submitCustomGeometry(ps, s.look.shape, (p, b) -> model.render(p, b, eyes, 0xF000F0, s.outlineColor, OverlayTexture.NO_OVERLAY, true));
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- what comes off it

    private static final int[][] HIDE = {{0xE6A597, 0xF8D2C6, 0xC07F70, 0x8C4A40}, {0x94706B, 0xC79E96, 0x755652, 0x46302E}, {0xAD8A54, 0xC6A46A, 0x4A3119, 0xD0B07A}, {0xE8A6B2, 0xFAD2D8, 0xB87C8A, 0x66323E}, {0xC094AA, 0xDCB8C8, 0x846480, 0x644660}};
    private static final int[] WINGS = {0xDFE9EE, 0x755652, 0xD09A5C, 0x66323E, 0x846480};

    /** It was hit, or it hit something: some of it is off. */
    public static void chips(int id, Vec3 at, Vec3 way, int n, double fast) {
        Known k = KNOWN.get(id);
        int[] hide = HIDE[k == null ? 0 : k.kind.ordinal()];
        Random r = new Random();
        for (int i = 0; i < n; i++) {
            Vec3 v = way.scale(fast * (0.4 + r.nextDouble())).add(0.09 * r.nextGaussian(), 0.05 + 0.09 * r.nextDouble(), 0.09 * r.nextGaussian());
            Voxels.chip(at.add(0.1 * r.nextGaussian(), 0.1 * r.nextGaussian(), 0.1 * r.nextGaussian()), v, 0.03f + 0.03f * r.nextFloat(), hide[r.nextInt(hide.length)], 26 + r.nextInt(24));
        }
    }

    /** All of it is: its hide in lumps the way it was hit, both its eyes whole, its teeth, and bits of wing that take their time. */
    public static void pop(int id, Vec3 at, Vec3 way) {
        Random r = new Random();
        chips(id, at, way, 30, 0.26);
        Known k = KNOWN.remove(id);
        FlyHead.Kind kind = k == null ? FlyHead.Kind.FROG : k.kind;
        for (int i = 0; i < (kind == FlyHead.Kind.BALLOON ? 1 : 2); i++) {
            Vec3 v = way.scale(0.12 + 0.1 * r.nextDouble()).add(0.10 * r.nextGaussian(), 0.20 + 0.08 * r.nextDouble(), 0.10 * r.nextGaussian());
            Voxels.chip(at, v, kind == FlyHead.Kind.GRUB || kind == FlyHead.Kind.HOG ? 0.05f : 0.10f, kind == FlyHead.Kind.WAIST ? 0xA8D8C4 : kind == FlyHead.Kind.GRUB || kind == FlyHead.Kind.HOG ? 0x151014 : 0xF4F4F0, 46 + r.nextInt(12));
            Voxels.chip(at.add(v.scale(0.25)), v, 0.05f, 0x151014, 46);
        }
        for (int i = 0; i < 7; i++) Voxels.chip(at, way.scale(0.2 * r.nextDouble()).add(0.08 * r.nextGaussian(), 0.12 * r.nextDouble(), 0.08 * r.nextGaussian()), 0.03f, 0xE4D8B2, 40);
        for (int i = 0; i < 12; i++) Voxels.loose(at, new Vec3(0.12 * r.nextGaussian(), 0.10 + 0.08 * r.nextDouble(), 0.12 * r.nextGaussian()), 0.04f + 0.03f * r.nextFloat(), WINGS[kind.ordinal()], WINGS[kind.ordinal()], 24 + r.nextInt(16), 0.006f, null);
        // (And what it was made of, before it was that.)
        for (int i = 0; i < 16; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            Voxels.loose(at.add(d.scale(0.15)), d.scale(0.20 + 0.08 * r.nextDouble()), 0.05f + 0.04f * r.nextFloat(), 0x281F44, 0x7462A2, 7 + r.nextInt(5), 0, null);
        }
    }
}
