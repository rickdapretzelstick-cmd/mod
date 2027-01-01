package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.AnimLibrary;
import dev.rick.jjk.client.anim.AnimPlayer;
import dev.rick.jjk.client.anim.Clip;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.bearer.Alive;
import dev.rick.jjk.client.bearer.Phasing;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LessonLayer;
import dev.rick.jjk.client.render.RikaRenderer;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.KingTakesOver.*;

/** What moves in "The King Takes Over": lamps that can't make up their minds; the curse of the place, there and then in slices; two walls. */
final class KingTakesOverScene extends Scene {
    /** What it looks like: its model (its clips go by the same name), and the model's pixels to blocks. It only just fits. */
    private record Look(String name, RenderType whole, RenderType thin, float size) {
        static Look of(String name, float size) {
            var skin = JJK.id("textures/entity/" + name + ".png");
            return new Look(name, RenderTypes.entityCutout(skin), RenderTypes.entityTranslucent(skin), size / 16);
        }
    }

    private static final Look CUBES = Look.of("finger_bearer_voxel", Alive.SCALE * 16), PLAIN = Look.of("finger_bearer", 1.2f);
    private static final int KING = 0xFFFF5A48;
    private static final int[] LAMPS = {-14, -8, -2, 4, 10, 16};
    private static final BlockState[] BITS = {Blocks.CONCRETE.pick(DyeColor.LIGHT_GRAY).defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState()};
    /** The cuts, from the lowest up: how high on it (blocks), and how they lean (radians). */
    private static final float[][] CUTS = {{0.48f, 0.42f}, {0.84f, -0.30f}, {1.17f, 0.52f}, {1.45f, -0.44f}, {1.78f, 0.24f}};
    // (After what it is made with.)
    static final Scene IT = new KingTakesOverScene();
    private final boolean[] lit = new boolean[LAMPS.length];

    private KingTakesOverScene() {}

    // ---------------------------------------------------------------- them

    @Override
    LessonLayer.Marks marks(float t) {
        return new LessonLayer.Marks(0.85f, 0, false);
    }

    /** (His marks, and nothing drawn on for a face: what he thinks of it all is in how he stands, as it is under any mask.) */
    @Override
    float possessed(float t) {
        return ramp(t, MARKS, 56);
    }

    private static float ramp(float t, float from, float over) {
        float k = Mth.clamp((t - from) / over, 0, 1);
        return k * k * (3 - 2 * k);
    }

    @Override
    ItemStack holding(float t) {
        return ItemStack.EMPTY;
    }

    @Override
    List<Person> people() {
        return List.of();
    }

    @Override
    long hour(float t) {
        return 18000;
    }

    @Override
    Sky sky(float t) {
        return new Sky(0x3A4458, 0x10141F, 0xB8C4DC, 0.5f);
    }

    // ---------------------------------------------------------------- drawn

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        dust(c, ps, cam, level, s, t);
        if (t < APART + 90) curse(c, ps, cam, level, s, t);
        for (int[] w : new int[][] {{NEAR, WALL_1}, {NEXT, WALL_2}}) if (t >= w[1]) wreck(c, ps, cam, level, s, w[0], t - w[1]);
        if (t >= HITS && t < HITS + 16) blow(c, ps, cam, s, t);
        if (t >= CUT && t < CUT + 14) Glow.over(() -> lines(c, ps, cam, s, t));
        if (t >= FINGER) finger(c, ps, cam, t);
        if (t >= MARKS - 10 && t < SHOULDERS + 20) aura(c, ps, cam, s, t);
    }

    /** One finger: a player's hand has none, so here is one, of the same skin as the hand it comes out of. */
    private static void finger(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float t) {
        var me = Minecraft.getInstance().player;
        Matrix4f m = me == null ? null : HandPos.handWorld(me, 1, true);
        float out = Mth.clamp((t - FINGER - 14) / 7, 0, 1);
        if (m == null || out <= 0) return;
        int light = LightCoordsUtil.getLightCoords(me.level(), BlockPos.containing(me.getEyePosition()));
        RenderType skin = RenderTypes.entityCutout(me.getSkin().body().texturePath());
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        ps.mulPose(m);
        c.submitCustomGeometry(ps, skin, (pose, b) -> {
            float x0 = -0.5f, x1 = 0.6f, y0 = 0.8f, y1 = 1.9f + 3 * out, z0 = -1.7f, z1 = -0.6f;
            float[][][] q = {{{x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}, {0, 0, -1}}, {{x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}, {x0, y0, z1}, {0, 0, 1}},
                    {{x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}, {x0, y0, z0}, {-1, 0, 0}}, {{x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}, {1, 0, 0}},
                    {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {0, 1, 0}}};
            // (The hand's last row of pixels, on its front.)
            for (float[][] f : q) for (int i = 0; i < 4; i++) {
                float[] p = f[i], n = f[4];
                b.addVertex(pose, p[0], p[1], p[2]).setColor(-1).setUv(45.5f / 64, 31.5f / 64).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n[0], n[1], n[2]);
            }
        });
        ps.popPose();
    }

    private static void at(PoseStack ps, Vec3 cam, Stage s, Vec3 where) {
        Vec3 w = s.at(where);
        ps.pushPose();
        ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
    }

    /** Everything that hangs in the air of the place stops when they go quiet, and goes on when they are gone. */
    private static float air(float t) {
        if (t < QUIET) return t;
        if (t < WAKES) return QUIET;
        return QUIET + t - WAKES;
    }

    private static void dust(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Random r = new Random(15);
        float go = air(t);
        for (int i = 0; i < 90; i++) {
            double x = -2.9 + 5.8 * r.nextDouble(), z = -6 + 24 * r.nextDouble(), top = 5.4 * r.nextDouble(), v = 0.004 + 0.008 * r.nextDouble(), ph = r.nextDouble() * 6.28;
            Vec3 p = new Vec3(x + 0.2 * Math.sin(go * 0.02 + ph), ((top - v * go) % 5.4 + 5.4) % 5.4, z);
            int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.at(p)));
            ScenePieces.leaf(c, ps, cam, s, p, new Quaternionf().rotationYXZ((float) (ph + go * 0.02), (float) ph, go * 0.03f), 0.010f + 0.012f * r.nextFloat(), light, 0xFFB8B4AC);
        }
    }

    private static final Object[][] ACTS = {{0, "walk"}, {REARS, "rear"}, {MARKS + 26, "doubt"}, {HANDS - 40, "back"}, {COMES, "stand"}, {CAUGHT - 6, "seize"}, {PULLED, "pulled"}, {HITS, "flung"}, {STANDS, "rise"}, {RAISE + 8, "stand"}, {CUT - 4, "swipe"}};

    private static Look look() {
        return Voxels.on() && BbModels.get(CUBES.name) != null ? CUBES : PLAIN;
    }

    /** It stops with everything else, both fists up; and where it is cut. */
    private static float its(float t) {
        return Math.min(t < QUIET ? t : t < WAKES + 20 ? QUIET : t, CUT);
    }

    private static Alive alive = new Alive(7);
    private static Phasing phasing = new Phasing();
    private static BbModel.Posing last;
    private static int hopped;
    private static float aliveAt;

    /** Where it only walks, backs away or comes running, it does that itself; what happens to it, or what it means to do, is a clip over that. */
    private static BbModel.Posing live(ClientLevel level, Stage s, BbModel model, Vec3 where, float t) {
        // (The world's clock is put right now and then, a tick or two back: that is not the scene beginning again.)
        if (t < aliveAt - 10) {
            alive = new Alive(7);
            phasing = new Phasing();
            last = null;
            hopped = 0;
            aliveAt = t;
        }
        aliveAt = Math.max(t, aliveAt);
        PoseFrame f = clips(t, CUBES);
        String act = null;
        for (Object[] a : ACTS) if (its(t) >= (int) a[0]) act = (String) a[1];
        boolean own = act == null || act.equals("walk") || act.equals("back") || act.equals("stand");
        Alive.World w = new Alive.World();
        w.at = s.at(where);
        Vec3 to = SCRIPT.hero(t).subtract(where);
        w.yaw = s.yaw() + (t >= HITS && t < CUT - 21 || t < COMES ? 180 : (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG));
        w.look = s.at(SCRIPT.hero(t)).add(0, 1.6, 0);
        w.ground = v -> new Vec3(v.x, w.at.y, v.z);
        // (It knows, now, that this isn't who it was playing with.)
        w.fear = ramp(t, MARKS + 20, 60) * 0.85f;
        // (And then it thinks: but I am faster than he is.)
        if (t > COMES - 16) w.fear = t < CAUGHT + 6 ? 0.85f * (1 - ramp(t, COMES - 16, 12)) : t < STANDS + 50 ? 1 : 0.25f;
        w.glee = t > FISTS - 20 && t < REARS || t > REARS + 46 && t < MARKS || t > COMES - 8 && t < CAUGHT + 1 ? 0.85f : 0;
        w.step = (at, hard) -> {
            if (own) ScenePieces.play(level, s, where.x, 0, where.z, SoundEvents.RAVAGER_STEP, 0.5f + 0.5f * hard, 0.5f);
        };
        for (; hopped < HOPS.size() && HOPS.get(hopped).at() <= aliveAt; hopped++) {
            Hop h = HOPS.get(hopped);
            // (Seen from there on only: then it was never anywhere else.)
            if (last == null || aliveAt - h.at() > 3) continue;
            Vec3 him = s.at(SCRIPT.hero(t));
            phasing.went(level, last, s.at(dev.rick.jjk.sanctum.KingTakesOver.curse(h.at() - 0.01f)), w.at, alive.facing(), List.of(new net.minecraft.world.phys.AABB(him, him).inflate(0.3, 0, 0.3).expandTowards(0, 1.8, 0)), h.at(), hopped + 1);
            alive.arrived(w, phasing.way());
        }
        if (t >= PULLED && t < HITS) alive.turned(s.yaw() + 180 * ramp(t, PULLED, 6));
        w.cold = t > HITS || going(t) > 0 ? 1 : 0;
        return last = alive.live(w, model, its(aliveAt), f, !own, true);
    }

    /** How near it is to not being there any more: 1 and it is gone. */
    private static float going(float t) {
        float k = 0;
        for (Hop h : HOPS) if (t < h.at()) k = Math.max(k, 1 - (h.at() - t) / 4);
        return k;
    }

    /** He has it by the wrist: its arm comes down to where that hand of his is. The rest of it stays as tall as it was. */
    private static BbModel.Posing reached(BbModel model, BbModel.Posing p, Vec3 at, float t) {
        float k = ramp(t, CAUGHT - 2, 2) * (1 - ramp(t, PULLED + 1, 4));
        var me = Minecraft.getInstance().player;
        if (k <= 0 || me == null) return p;
        double high = (HandPos.of(me, 1, false, 0).y - at.y) / Alive.SCALE;
        float best = 0;
        double miss = Double.MAX_VALUE;
        float[] was = p.rot("arm_left");
        if (was == null) return p;
        // (In front of it, somewhere between its hip and its eyes; never round the back.)
        for (int to = -112; to <= -40; to += 2) {
            float d = (float) Math.toRadians(to) - was[0];
            Vector3f wrist = model.locate("hand_left", arm(p, d), new Vector3f());
            if (wrist == null) return p;
            double off = Math.abs(wrist.y - high) + 0.2 * Math.abs(d);
            if (off < miss) {
                miss = off;
                best = d;
            }
        }
        return arm(p, best * k);
    }

    private static BbModel.Posing arm(BbModel.Posing p, float more) {
        return new BbModel.Posing() {
            @Override
            public float[] rot(String bone) {
                float[] r = p.rot(bone);
                return bone.equals("arm_left") && r != null ? new float[] {r[0] + more, r[1], r[2]} : r;
            }

            @Override
            public float[] pos(String bone) {
                return p.pos(bone);
            }

            @Override
            public float[] scale(String bone) {
                return p.scale(bone);
            }

            @Override
            public BbModel.Warp warp(String bone) {
                return p.warp(bone);
            }
        };
    }

    /** And it stands where that is its wrist. */
    private static Vec3 held(BbModel model, BbModel.Posing pose, Vec3 at, float t) {
        float k = ramp(t, CAUGHT - 2, 2) * (1 - ramp(t, PULLED + 1, 4));
        var me = Minecraft.getInstance().player;
        if (k <= 0 || me == null) return Vec3.ZERO;
        Vector3f wrist = model.locate("hand_left", pose, new Vector3f());
        if (wrist == null) return Vec3.ZERO;
        wrist.mul(Alive.SCALE).rotateY((float) Math.toRadians(180 - alive.facing()));
        Vec3 off = HandPos.of(me, 1, false, 0).subtract(at.add(wrist.x, wrist.y, wrist.z)).multiply(1, 0, 1);
        return off.length() > 1.2 ? off.normalize().scale(1.2 * k) : off.scale(k);
    }

    /** What its clips make of it by now; null without them. */
    private static PoseFrame clips(float t, Look look) {
        AnimPlayer clips = new AnimPlayer();
        float now = its(t);
        for (int i = 0; i < ACTS.length && now >= (int) ACTS[i][0]; i++) {
            Clip clip = AnimLibrary.get(look.name + "_" + (look == PLAIN ? plain((String) ACTS[i][1]) : ACTS[i][1]));
            if (clip == null) {
                if (ACTS[i][1].equals("stand")) continue;
                return null;
            }
            clips.play(clip, 1);
            float to = i + 1 < ACTS.length ? Math.min(now, (int) ACTS[i + 1][0]) : now;
            if (i == 1 && now >= WAKES) to -= WAKES + 20 - QUIET;
            clips.advance((to - (int) ACTS[i][0]) * 50);
        }
        return clips.sample(new PoseFrame());
    }

    /** (The old model has fewer moves.) */
    private static String plain(String act) {
        return switch (act) {
            case "back", "stand" -> "walk";
            case "seize", "pulled" -> "swipe";
            default -> act;
        };
    }

    private static void curse(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Look look = look();
        BbModel model = BbModels.get(look.name);
        Vec3 where = dev.rick.jjk.sanctum.KingTakesOver.curse(t);
        PoseFrame f = look == PLAIN ? clips(t, look) : null;
        if (model == null || look == PLAIN && f == null) return;
        BbModel.Posing pose = look == PLAIN ? RikaRenderer.posing(f) : reached(model, live(level, s, model, where, t), s.at(where), t);
        if (look == PLAIN && (t >= COMES - 40 && t < COMES || t < REARS)) where = where.add(0, 0.03 * Math.abs(Math.sin(t * 0.3)), 0);
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.at(where.x, 1.5, where.z - 1.5)));
        at(ps, cam, s, where);
        if (look == CUBES) {
            Vec3 by = held(model, pose, s.at(where), t);
            ps.translate(by.x, by.y, by.z);
        }
        // (The planes of the cuts are the place's own, about where it stands: they don't turn with it.)
        Matrix4f here = new Matrix4f(ps.last().pose()).rotateY((float) Math.toRadians(-s.yaw())), back = new Matrix4f(here).invert();
        if (look == CUBES && t < CUT) {
            Phasing.draw(ps, c, model, pose, alive.facing(), phasing.now(s.at(where), its(aliveAt), going(t)), look.whole, look.thin, light);
            ps.popPose();
            return;
        }
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(look == PLAIN ? -s.yaw() : 180 - alive.facing())));
        ps.scale(look.size, look.size, look.size);
        // (The cubes have their light and shade drawn on them.)
        boolean drawn = look == CUBES;
        if (t < CUT) c.submitCustomGeometry(ps, look.whole, (p, b) -> model.render(p, b, pose, light, -1, OverlayTexture.NO_OVERLAY, drawn));
        else {
            float k = Math.max(0, t - APART), away = 1 - Mth.clamp((k - 24) / 50, 0, 1), first = Math.min(1, (t - CUT) / (APART - CUT));
            int color = Math.round(255 * away) << 24 | 0xFFFFFF, inside = Math.round(255 * away) << 24 | 0x16060C;
            if (away > 0.02f) for (int i = 0; i <= CUTS.length; i++) {
                Slabs.Plane under = i == 0 ? null : plane(CUTS[i - 1], here), over = i == CUTS.length ? null : plane(CUTS[i], here);
                float lean = i == 0 ? 0 : CUTS[i - 1][1], side = lean > 0 ? -1 : 1;
                // Each slides off the one under it, a hair's breadth first; and then all of it goes.
                float out = i == 0 ? 0 : 0.025f * i * first, slide = i == 0 ? 0 : (0.06f * first + 0.012f * k * k * (0.5f + 0.14f * i));
                float x = slide * side * Mth.cos(lean) * (1 + 0.1f * i), y = -Math.min(slide * Math.abs(Mth.sin(lean)) + 0.004f * k * k * i * 0.45f, 0.31f * i) + out * 0.4f, z = i % 2 == 0 ? 0.01f * k : -0.012f * k;
                x = Mth.clamp(x, -1.5f, 1.5f);
                Matrix4f to = new Matrix4f(here).translate(x, y, z).rotateZ(-side * Math.min(0.9f, 0.0009f * k * k) * (i > 0 ? 1 : 0)).mul(back);
                c.submitCustomGeometry(ps, away < 0.99f ? look.thin : look.whole, (p, b) -> model.render(p, new Slabs(b, under, over, to, inside), pose, light, color, OverlayTexture.NO_OVERLAY, drawn));
            }
        }
        ps.popPose();
        if (t < APART) return;
        // What it was made of: black, going up, with a little red in it.
        Quaternionf face = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        Random r = new Random(33);
        for (int i = 0; i < 22; i++) {
            float from = 40 * r.nextFloat(), q = (t - APART - from) / (34 + 24 * r.nextFloat());
            double x = -1 + 2 * r.nextDouble(), y = 0.2 + 1.7 * r.nextDouble(), z = -0.7 + 1.4 * r.nextDouble();
            if (q <= 0 || q >= 1) continue;
            at(ps, cam, s, where.add(x * (1 + 0.5 * q), y * (1 - 0.3 * q) + 2.4 * q, z * (1 + 0.6 * q)));
            Glow.inkBlob(c, ps, face, (0.06f + 0.13f * r.nextFloat()) * Mth.sin(3.14f * Math.min(1, q * 1.2f + 0.1f)), 0.03f, 0.0f, 0.02f, 0.9f * (1 - q), i, t);
            if (i % 3 == 0) Glow.halo(c, ps, face, 0.12f * (1 - q), 1f, 0.12f, 0.16f, 0.8f * (1 - q));
            ps.popPose();
        }
    }

    private static Slabs.Plane plane(float[] cut, Matrix4f here) {
        Vector3f n = here.transformDirection(new Vector3f(Mth.sin(cut[1]), Mth.cos(cut[1]), 0.12f).normalize()), on = here.transformPosition(new Vector3f(0, cut[0], 0));
        return new Slabs.Plane(n, n.dot(on));
    }

    /** One wall, on its way out of the way. */
    private static void wreck(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, int z0, float k) {
        Random r = new Random(z0);
        BlockPos lamp = BlockPos.containing(s.at(0, 3, z0 - 2));
        for (int i = 0; i < 80; i++) {
            double x = -2.8 + 5.6 * r.nextDouble(), y = 0.2 + 4.8 * r.nextDouble(), vz = 0.12 + 0.55 * r.nextDouble(), vx = x * 0.05 * r.nextDouble(), vy = 0.10 + 0.16 * r.nextDouble();
            float size = 0.16f + 0.62f * r.nextFloat() * r.nextFloat();
            // Up, over, down, one small bounce; and there it stays.
            double lands = (vy + Math.sqrt(vy * vy + 4 * 0.018 * (y - size / 2))) / 0.036, n = Math.min(k, lands), after = Mth.clamp((k - lands) / 14, 0, 1);
            double h = Math.max(size / 2, y + vy * n - 0.018 * n * n) + 0.25 * Math.sin(Math.PI * after) * (1 - after);
            // (None of it comes to lie where somebody gets up.)
            if (Math.hypot(x + vx * (lands + 5), z0 + 0.5 + vz * (lands + 5) - 34) < 1 && k > lands - 4) continue;
            double gone = n + 5 * after * (2 - after);
            float turn = (float) (gone * (0.08 + 0.2 * r.nextDouble()));
            Vec3 p = new Vec3(Mth.clamp(x + vx * gone, -3.2, 3.2), h, z0 + 0.5 + vz * gone);
            ScenePieces.bit(c, ps, cam, level, s, BITS[i % 4], p, new Quaternionf().rotationXYZ(turn + i, turn * 0.7f, i), size, lamp);
        }
    }

    /** The fist: rings of air off it, and the light of it. */
    private static void blow(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        float k = (t - HITS) / 16;
        Vec3 fist = new Vec3(-0.35, 1.35, 2.2);
        at(ps, cam, s, fist);
        Quaternionf face = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        Glow.halo(c, ps, face, 1.4f + 2.4f * k, 1f, 0.35f, 0.3f, 0.9f * (1 - k) * (1 - k));
        Glow.halo(c, ps, face, 0.8f * (1 - k), 1, 1, 1, 1 - k);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())).rotateX((float) Math.PI / 2));
        for (int i = 0; i < 3; i++) {
            ps.pushPose();
            ps.translate(0, 0.5f + i * (0.6f + 4 * k), 0);
            Glow.ring(c, ps, 0.4f + (2.4f - 0.4f * i) * (1 - (1 - k) * (1 - k)), 0.22f, 1f, 0.8f, 0.78f, 0.8f * (1 - k));
            ps.popPose();
        }
        ps.popPose();
    }

    /** The cuts, for as long as one sees them: there, all at once, through it and the walls. */
    private static void lines(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        float k = (t - CUT) / 14, a = (1 - k) * (1 - k);
        Vec3 o = dev.rick.jjk.sanctum.KingTakesOver.curse(CUT);
        at(ps, cam, s, o);
        Vector3f eye = cam.subtract(s.at(o)).toVector3f();
        float yaw = (float) Math.toRadians(-s.yaw());
        for (float[] cut : CUTS) {
            Vector3f[] p = new Vector3f[16];
            for (int j = 0; j < p.length; j++) {
                float x = -3.9f + 7.8f * j / (p.length - 1);
                p[j] = new Vector3f(x, cut[0] - x * (float) Math.tan(cut[1]), -1.7f).rotateY(yaw);
            }
            Glow.strip(c, ps, p, 0.14f * a + 0.01f, 1f, 0.25f, 0.28f, 0.7f * a, eye);
            Glow.strip(c, ps, p, 0.045f * a + 0.006f, 1, 1, 1, a, eye);
        }
        ps.popPose();
    }

    /** What comes off them as he settles in: black, close to the ground. */
    private static void aura(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        float a = Mth.clamp((t - MARKS + 10) / 20, 0, 1) * (1 - Mth.clamp((t - SHOULDERS) / 20, 0, 1));
        Quaternionf face = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        Random r = new Random(6);
        for (int i = 0; i < 26; i++) {
            float q = (t * 0.022f + r.nextFloat()) % 1;
            double turn = r.nextDouble() * 6.283 + q * 1.4, d = 0.45 + 0.5 * r.nextDouble() + 0.3 * q;
            at(ps, cam, s, SCRIPT.hero(t).add(d * Math.cos(turn), 0.05 + 1.7 * q * q, d * Math.sin(turn)));
            Glow.inkBlob(c, ps, face, 0.17f * (1 - q), 0.04f, 0.0f, 0.01f, 0.8f * a * (1 - q), i, t);
            if (i % 3 == 0) Glow.halo(c, ps, face, 0.09f * (1 - q), 1, 0.1f, 0.12f, 0.8f * a * (1 - q));
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- tick by tick

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y + 1, at.z, ModSounds.get(name), volume, pitch);
    }

    /** Whether a lamp is on: they never all are, and once only one is. */
    private static boolean on(int i, int t) {
        if (t >= CUT && t < CUT + 3 || t >= HITS && t < HITS + 2) return false;
        if (t >= QUIET && t < WAKES) return i == 2;
        if (t >= END - 26) return i == 3 && t < END - 14;
        if (t > HITS && i >= 4) return new Random(i * 31L + t / 4).nextInt(5) == 0;
        if (i == 0) return false;
        Random r = new Random(i * 77L + t / 3);
        boolean bad = t < QUIET && (t / 26 + i) % 4 == 0;
        return bad ? r.nextInt(3) == 0 : r.nextInt(16) != 0;
    }

    private void lamps(ClientLevel level, Stage s, int t, int was) {
        for (int i = 0; i < LAMPS.length; i++) {
            boolean now = on(i, t);
            if (was >= 0 && now == lit[i]) continue;
            lit[i] = now;
            SanctumClient.set(level, s, 0, 6, LAMPS[i], Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT, now));
            if (was >= 0 && t % 2 == 0) ScenePieces.play(level, s, 0, 5, LAMPS[i], SoundEvents.REDSTONE_TORCH_BURNOUT, 0.08f, 1.7f);
        }
    }

    private static void hole(ClientLevel level, Stage s, int z) {
        Random r = new Random(z * 3L);
        for (int x = -3; x <= 3; x++) for (int y = 0; y <= 5; y++) {
            if (Math.hypot(x * 0.95, y - 2.1) < 3.1 + 0.6 * r.nextDouble()) SanctumClient.set(level, s, x, y, z, Blocks.AIR.defaultBlockState());
        }
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        var r = level.getRandom();
        Vec3 ear = Minecraft.getInstance().gameRenderer.mainCamera().position(), me = SCRIPT.hero(t), it = dev.rick.jjk.sanctum.KingTakesOver.curse(t);
        lamps(level, s, t, was);
        boolean still = t >= QUIET && t < WAKES, irons = look() == PLAIN;
        // It drags itself; the irons drag after it. (The one in cubes wears none, and its steps are its own.)
        if (t < REARS && t % 20 == 10 || t > HANDS - 40 && t < COMES - 8 && t % 20 == 0) {
            if (irons) ScenePieces.play(level, s, 0, 0, it.z, SoundEvents.RAVAGER_STEP, 1f, 0.5f);
            if (irons) ScenePieces.play(level, s, 0, 0, it.z, SoundEvents.CHAIN_STEP, 0.9f, 0.6f);
            for (int i = 0; i < 6; i++) {
                Vec3 p = s.at(-2.5 + 5 * r.nextDouble(), 5.6, it.z - 3 + 5 * r.nextDouble());
                level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, BITS[0]), p.x, p.y, p.z, 0, 0, 0);
            }
        }
        if (t < QUIET && t % 30 == 14) ScenePieces.play(level, s, me.x, 1.5, me.z, SoundEvents.PLAYER_BREATH, 0.4f, 1.1f);
        if (t < QUIET && t % 70 == 40) ScenePieces.play(level, s, 0, 3, it.z, SoundEvents.WARDEN_AMBIENT, 0.8f, 0.6f);
        if (at(was, t, FISTS + 24)) ScenePieces.play(level, s, 0, 1, 0, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.6f, 0.8f);
        if (at(was, t, REARS + 14)) ScenePieces.play(level, s, 0, 3, it.z, SoundEvents.RAVAGER_ROAR, 1f, 0.55f);
        if (at(was, t, QUIET)) ScenePieces.play(level, s, 0, 2, 0, SoundEvents.BEACON_DEACTIVATE, 0.25f, 0.5f);
        if (still && (t - QUIET) % 24 == 4 && t < LIMP) ScenePieces.play(level, s, 0, 1, 0, SoundEvents.WARDEN_HEARTBEAT, 0.8f - 0.012f * (t - QUIET), 0.8f);
        if (at(was, t, LIMP + 6)) ScenePieces.play(level, s, 0, 1, 0, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.5f, 0.6f);
        if (at(was, t, WAKES)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), 0, 0.9f);
        if (at(was, t, MARKS)) mod(level, s, me, "sukuna_awaken", 0.9f, 0.9f);
        if (at(was, t, TILTS)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), 1, 1f);
        if (t >= MARKS && t < SHOULDERS && t % 26 == 0) ScenePieces.play(level, s, 0, 1, 0, SoundEvents.WARDEN_HEARTBEAT, 0.9f, 0.55f);
        if (at(was, t, SHOULDERS + 12) || at(was, t, SHOULDERS + 24)) ScenePieces.play(level, s, 0, 1.6, 0, SoundEvents.BONE_BLOCK_BREAK, 0.4f, 1.2f);
        if (at(was, t, SHOULDERS + 36) || at(was, t, SHOULDERS + 43)) ScenePieces.play(level, s, 0, 1.7, 0, SoundEvents.BONE_BLOCK_BREAK, 0.5f, 1.5f);
        for (Hop h : HOPS) if (at(was, t, h.at())) {
            mod(level, s, dev.rick.jjk.sanctum.KingTakesOver.curse(h.at() - 1), "open_clap", 1.1f, 1.7f);
            mod(level, s, dev.rick.jjk.sanctum.KingTakesOver.curse(h.at() - 1), "surge_dash", 1.2f, 1.5f);
            mod(level, s, new Vec3(h.x(), 0, h.z()), "side_dash", 1.2f, 0.8f);
            mod(level, s, new Vec3(h.x(), 0, h.z()), "ground_impact", 0.55f, 1.5f);
        }
        if (at(was, t, CAUGHT)) {
            mod(level, s, new Vec3(0.3, 0.6, -0.3), "crushing_impact", 0.7f, 1.35f);
            ScenePieces.play(level, s, 0.3, 1.6, -0.3, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.6f);
            // All that it put into that goes on without it: past him on both sides, and up off the floor.
            for (int i = 0; i < 46; i++) {
                double a = Math.PI * 2 * i / 46;
                boolean low = i % 2 == 0;
                Vec3 p = s.at(0.3 + 0.5 * Math.cos(a), low ? 0.08 : 1.6 + 0.5 * Math.sin(a), low ? -0.2 + 0.5 * Math.sin(a) : -0.3), v = s.at(new Vec3(0.3 * Math.cos(a), low ? 0.05 : 0.3 * Math.sin(a), low ? 0.3 * Math.sin(a) : 0.12)).subtract(s.at(Vec3.ZERO));
                Voxels.loose(p, v, 0.04f + 0.05f * r.nextFloat(), low ? 0x9A9A9E : 0xF2F6F8, low ? 0x3A3A42 : 0x54607C, 9 + r.nextInt(7), low ? 0.02f : 0, null);
            }
        }
        // (It pulls. He doesn't notice.)
        if (at(was, t, CAUGHT + 16) || at(was, t, CAUGHT + 27)) ScenePieces.play(level, s, 0.3, 1.5, -0.5, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8f, 0.5f);
        if (at(was, t, PULLED)) ScenePieces.play(level, s, 0, 1.5, 0, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.5f);
        if (at(was, t, PULLED + 8)) {
            ScenePieces.play(level, s, 0, 0, 2, SoundEvents.DEEPSLATE_BREAK, 1f, 0.6f);
            for (int i = 0; i < 24; i++) {
                Vec3 p = s.at(-0.5 + r.nextDouble(), 0.1, 1.7 + r.nextDouble());
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, BITS[i % 4]), p.x, p.y, p.z, r.nextGaussian() * 0.2, 0.3, r.nextGaussian() * 0.2);
            }
        }
        if (at(was, t, HITS)) {
            mod(level, s, new Vec3(0, 0, 2), "crushing_impact", 1f, 0.8f);
            mod(level, s, new Vec3(0, 0, 2), "divergent_hit", 1f, 0.7f);
            ScenePieces.play(level, s, 0, 2, 2, SoundEvents.GENERIC_EXPLODE.value(), 0.8f, 0.7f);
        }
        for (int[] w : new int[][] {{NEAR, WALL_1}, {NEXT, WALL_2}}) if (at(was, t, w[1])) {
            hole(level, s, w[0]);
            mod(level, s, new Vec3(0, 0, w[0]), "rush_break", 1f, 0.8f);
            ScenePieces.play(level, s, 0, 2, w[0], SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.6f);
            for (int i = 0; i < 26; i++) {
                Vec3 p = s.at(-3 + 6 * r.nextDouble(), 5 * r.nextDouble(), w[0] + 0.5);
                level.addParticle(i % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y, p.z, 0.06 * (r.nextDouble() - 0.5), 0.02, 0.06 * (r.nextDouble() - 0.5));
            }
        }
        if (at(was, t, LIES)) {
            ScenePieces.play(level, s, 0, 0, 33, SoundEvents.ANVIL_LAND, 0.7f, 0.5f);
            ScenePieces.play(level, s, 0, 0, 33, SoundEvents.DEEPSLATE_BREAK, 1f, 0.5f);
        }
        if (t >= LIES + 45 && t < RAISE - 30 && (t - LIES) % 13 == 6) ScenePieces.play(level, s, me.x, 0, me.z, SoundEvents.STONE_STEP, 0.7f, 0.7f);
        if (irons && at(was, t, STANDS + 10)) ScenePieces.play(level, s, 0, 1, 33, SoundEvents.CHAIN_STEP, 1f, 0.5f);
        if (at(was, t, STANDS + 62)) ScenePieces.play(level, s, 0, 3, 33, SoundEvents.RAVAGER_ROAR, 1f, 0.6f);
        if (at(was, t, CUT)) {
            mod(level, s, me, "dismantle_slash", 1f, 1f);
            mod(level, s, it, "dismantle_finish", 0.8f, 1.1f);
        }
        if (at(was, t, CUT + 4)) for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 40; i++) {
            float[] cut = CUTS[i % CUTS.length];
            Vec3 p = s.at(side * 2.95, cut[0] - side * 2.9 * Math.tan(cut[1]) + 0.1 * r.nextDouble(), it.z - 4 + 6 * r.nextDouble());
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, BITS[i % 4]), p.x, p.y, p.z, 0, 0.5, 0);
        }
        if (at(was, t, APART)) {
            ScenePieces.play(level, s, 0, 2, it.z, SoundEvents.WARDEN_DEATH, 0.8f, 0.7f);
            ScenePieces.play(level, s, 0, 2, it.z, SoundEvents.SOUL_ESCAPE.value(), 1f, 0.5f);
        }
        if (irons && at(was, t, APART + 16)) ScenePieces.play(level, s, 0, 0, it.z, SoundEvents.CHAIN_FALL, 1f, 0.5f);
        if (t > APART && t < APART + 70) for (int i = 0; i < 2; i++) {
            Vec3 p = s.at(-1 + 2 * r.nextDouble(), 0.2 + 1.5 * r.nextDouble(), it.z - 1.2 + 2.4 * r.nextDouble());
            Voxels.loose(p, new Vec3(0, 0.03 + 0.03 * r.nextDouble(), 0), 0.03f + 0.04f * r.nextFloat(), i == 0 && t % 2 == 0 ? 0x8A1018 : 0x0C0A10, 0x020204, 16 + r.nextInt(14), 0, null);
        }
        if (at(was, t, TURN + 34)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), 1, 1f);
        if (at(was, t, FINGER + 20)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), 0, 1f);
        if (t > TURN && t < END - 14 && t % 30 == 0) ScenePieces.play(level, s, me.x, 1, me.z, SoundEvents.WARDEN_HEARTBEAT, 0.7f, 0.55f);
    }

    // ---------------------------------------------------------------- the shots

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    private static Vec3 shook(Vec3 p, double k, double by) {
        double t = k * 90;
        return p.add(by * Math.sin(t * 1.7), by * Math.sin(t * 2.3 + 1), by * Math.sin(t * 1.9 + 2));
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // Down the corridor, past them, to what is coming; them; its face; fists that won't stay up; how large it is.
        cut.to(50, 60, k -> cut.f(v(-1.9, 1.9 - 0.2 * k, -4.6 + 0.8 * ease(k)), v(0.2, 1.7, 8)));
        cut.to(86, 38, k -> cut.f(v(0.75, 1.15, 2.1 - 0.15 * k), v(0, 1.25, 0)));
        cut.to(FISTS, 40, k -> cut.f(v(-1.1, 0.6, 7.4 - 2 * k), v(0.1, 1.75 + 0.1 * k, 11.2 - 2.8 * k)));
        cut.to(REARS + 2, 34, k -> cut.f(v(-0.9 + 0.1 * k, 1.4, 1.75), v(0, 1.35, 0.1)));
        cut.to(LOOK, 66, k -> cut.f(shook(v(1.7, 0.5, -2.2 + 0.2 * k), k, 0.02), v(-0.2, 1.5 + 0.25 * k, 5)));
        // A hand; a face; and nothing moves.
        cut.to(LOOK + 46, 26, k -> cut.f(v(1.05 - 0.05 * k, 1.75, 1.35), v(-0.15, 1.22, 0.3)));
        cut.to(QUIET + 8, 26, k -> cut.f(v(0.35 - 0.15 * k, 1.45, 1.75 - 0.15 * k), v(0, 1.48, 0.08)));
        cut.to(LIMP, 50, k -> cut.f(v(1.9, 1.5, -2.7 + 0.2 * k), v(-0.4, 1.55, 3.2)));
        cut.to(WAKES + 6, 40, k -> cut.f(v(-1.3 + 0.1 * k, 1.0, 2.0 - 0.1 * k), v(0, 1.12, 0.05)));
        // He comes up; the marks; a head on one side; how he stands.
        cut.to(TILTS + 4, 26, k -> cut.f(v(0.25 - 0.2 * k, 1.12 + 0.18 * k, 1.7 - 0.1 * k), v(0, 1.42 + 0.06 * k, 0.12)));
        cut.to(SHOULDERS, 20, k -> cut.f(v(0.7 - 0.25 * k, 1.2, 2.3), v(0, 1.35, 0.05)));
        cut.to(HANDS - 4, 42, k -> cut.f(v(1.5 - 0.2 * k, 0.7, 2.1), v(0, 1.25, 0)));
        cut.to(LAUGH - 2, 32, k -> cut.f(v(-0.75, 1.75, 1.45), v(0.02, 1.3, 0.35)));
        cut.to(COMES - 4, 34, k -> cut.f(v(0.9 - 0.2 * k, 0.75, 2.7 - 0.15 * k), v(0, 1.3, 0)));
        // It comes. It misses. It is hit.
        cut.to(CAUGHT - 7, 62, k -> cut.f(v(-1.3, 1.45, -2.6 + 0.15 * k), v(0.1, 1.45, 6)));
        // It is behind him; and that is as far as it gets. It looks at its hand.
        cut.to(CAUGHT + 12, 50, k -> cut.f(shook(v(2.7 - 0.15 * k, 1.35, 0.15), k, 0.012), v(0.2, 1.45, -0.65)));
        cut.to(CAUGHT + 27, 36, k -> cut.f(v(1.35 - 0.1 * k, 1.75, 0.75), v(0.38, 1.85, -1.0)));
        cut.to(PULLED + 1, 42, k -> cut.f(v(1.15 - 0.1 * k, 1.7, 1.9 - 0.1 * k), v(0.3, 1.65, -0.5)));
        cut.to(HITS - 1, 58, k -> cut.f(shook(v(-2.75, 1.2, 0.5 + 0.3 * k), k, 0.02), v(0.1, 1.1, 0.7 + 0.4 * ease(k))));
        cut.to(HITS + 6, 58, k -> cut.f(shook(v(-2.8, 1.0, -0.6), k, 0.08), v(0.2, 1.4, 4)));
        cut.to(LIES + 14, 66, k -> cut.f(shook(v(-2.2, 2.6 + 0.2 * k, 13 + 6 * ease(k)), k, 0.09 * (1 - k)), v(0, 1.5, 28)));
        cut.to(LIES + 48, 30, k -> cut.f(v(0.6, 1.1, 3.9 - 0.15 * k), v(-0.5, 1.3, 1.2)));
        cut.to(STANDS + 42, 44, k -> cut.f(v(1.3 - 0.4 * k, 0.8, 9.4 + 2.2 * k), v(-0.1, 1.35, 3 + 4 * k)));
        cut.to(RAISE - 14, 50, k -> cut.f(shook(v(-2.2, 1.75, 30.9 + 0.3 * k), k, 0.01 + 0.03 * k), v(0, 1.0 + 0.6 * ease(k), 34)));
        // One hand. That is all.
        cut.to(RAISE + 14, 32, k -> cut.f(v(1.15 - 0.1 * k, 1.45, 11.4), v(-0.1, 1.45, 9.5)));
        cut.to(CUT - 3, 50, k -> cut.f(shook(v(-1.6, 1.9, 7.2), k, 0.04), v(0.3, 1.4, 20)));
        cut.to(CUT + 3, 28, k -> cut.f(v(0.9, 1.5, 11.6), v(-0.1, 1.5, 9.7)));
        cut.to(APART + 2, 50, k -> cut.f(v(1.5, 1.2, 14.4 - 0.1 * k), v(-0.1, 1.2, 18.6)));
        cut.to(APART + 48, 56, k -> cut.f(v(-2.2 + 0.2 * k, 1.2, 15 - 0.6 * k), v(0.1, 0.95, 18.4)));
        cut.to(TURN - 34, 50, k -> cut.f(v(0.9 - 0.2 * k, 1.9 + 0.1 * k, 5.6 - 0.4 * k), v(0, 1.4, 16)));
        cut.to(TURN, 34, k -> cut.f(v(-1.5 + 0.3 * k, 0.8, 12.5), v(0, 1.3, 9.4)));
        // And then he sees who else is here.
        cut.to(FINGER + 2, 30, k -> cut.f(v(0.5 - 0.15 * k, 1.25, 6.2 + 0.4 * k), v(0, 1.3, 9.4)));
        cut.to(END, 24, k -> cut.f(v(0.15 - 0.05 * k, 1.4, 6.75 + 0.45 * ease(k)), v(-0.08, 1.42, 9.4)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    List<Line> lines() {
        return List.of(new Line(LAUGH + 2, COMES - 8, "Heh. Heh heh heh...", KING), new Line(CAUGHT + 9, PULLED - 2, "Was that you being fast?", KING), new Line(STANDS + 6, STANDS + 44, "Oh? You can still stand.", KING));
    }

    /** His: low, and in no hurry. */
    @Override
    Voice voice(int color) {
        return color == KING ? new Voice("rough", 0.62f, 0.1f) : super.voice(color);
    }

    @Override
    float black(float t) {
        return t < 12 ? 1 - t / 12 : Mth.clamp((t - END + 14) / 3, 0, 1);
    }
}
