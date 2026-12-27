package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LessonLayer;
import dev.rick.jjk.client.render.PurpleMass;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.LastLesson;
import dev.rick.jjk.sanctum.Script;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.LastLesson.*;

/**
 * What moves in "The Last Lesson": the leaves, that stop; the two forces and what they make; the clearing as it was before that
 * went through it (on this screen only); and, years on, a room with the sun in it and what is under a blindfold.
 */
final class LastLessonScene extends Scene {
    static final Scene IT = new LastLessonScene();
    private static final RenderType LEAF = RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/lesson_leaf.png"));
    /** Trees that stood where the scar is now. */
    private static final int[][] GONE = {{10, 4}, {13, -4}, {18, 4}, {19, -4}, {25, 4}, {26, -3}, {29, 2}};
    private static final int LEAVES = 90;

    private LastLessonScene() {}

    // ---------------------------------------------------------------- them

    @Override
    LessonLayer.Marks marks(float t) {
        if (t >= DARK) return null;
        float mend = Mth.clamp((t - HEAL) / 80, 0, 1), shut = blink(t);
        // (Their left opens first, and for a while alone.)
        return new LessonLayer.Marks(1 - mend, 0.95f * Mth.sin(Mth.PI * Mth.clamp((t - HEAL + 12) / 100, 0, 1)), Math.max(shut, 1 - Mth.clamp((t - EYE) / 10, 0, 1)),
                Math.max(shut, 1 - Mth.clamp((t - EYE - 40) / 8, 0, 1)), false);
    }

    private static float blink(float t) {
        for (int b : new int[] {EYE + 22, SIT + 74, SPEAK - 20}) if (t >= b && t < b + 6) return 1 - Math.abs(t - b - 3) / 3;
        return 0;
    }

    @Override
    int worn(float t) {
        if (t < DARK) return t >= RISE + 70 ? PoseKeys.AWAKENED : 0;
        return t < BARE + 4 ? PoseKeys.BLINDFOLD | (t >= BARE - 8 ? PoseKeys.AWAKENED : 0) : PoseKeys.AWAKENED;
    }

    @Override
    float off(float t) {
        return t < DARK ? 0 : Mth.clamp((t - BARE + 12) / 14, 0, 1);
    }

    @Override
    ItemStack holding(float t) {
        return t >= BARE + 4 ? new ItemStack(Keepsakes.of(Thought.GOJO)) : ItemStack.EMPTY;
    }

    @Override
    List<Person> people() {
        return List.of(new Person("lesson_rival", false, t -> t < WHITE ? RIVAL : new Vec3(0, -40, 0), t -> 90f,
                List.of(new Script.Cue(0, "lesson_rival"), new Script.Cue(SPEAK + 40, "lesson_brace")), t -> ItemStack.EMPTY));
    }

    // ---------------------------------------------------------------- the light

    @Override
    long hour(float t) {
        return t < DARK + 10 ? 12700 : 1200;
    }

    @Override
    Sky sky(float t) {
        if (t < RISE) return new Sky(0x8A96A8, 0x4A5872, 0xC4CEDC, 0.46f);
        if (t < SILENT) return new Sky(0x7C86B4, 0x363E70, 0xC0C8F0, 0.44f);
        return t < DARK + 10 ? new Sky(0x9A88B4, 0x40406C, 0xD0C4E8, 0.46f) : new Sky(0xF6DDB4, 0x8FB8E0, 0xFFEAC8, 0.72f);
    }

    // ---------------------------------------------------------------- drawn

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t < DARK) {
            leaves(c, ps, cam, level, s, t);
            stones(c, ps, cam, level, s, t);
            motes(c, ps, cam, s, t);
            forces(c, ps, cam, s, t);
        } else if (t >= ROOM - 6) {
            sun(c, ps, cam, s);
            eyes(c, ps, cam, s, t);
        }
    }

    private static Quaternionf facing() {
        return new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
    }

    private static void at(PoseStack ps, Vec3 cam, Stage s, Vec3 where) {
        Vec3 w = s.at(where);
        ps.pushPose();
        ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
    }

    private static Vector3f toCam(Vec3 cam, Stage s, Vec3 where) {
        return cam.subtract(s.at(where)).toVector3f();
    }

    /** They come down slowly; when somebody leaves the ground they stop where they are; and at the end they are only in the way. */
    private static void leaves(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t >= WHITE) return;
        Random r = new Random(19);
        // Time for them: it runs out over a second.
        float stop = RISE + 20, k = Math.max(0, t - RISE + 10), fall = t < RISE - 10 ? t : RISE - 10 + (k < 30 ? k - k * k / 60 : 15);
        float pull = Mth.clamp((t - BLUE - 6) / 90, 0, 1);
        Vec3 blue = blue(t);
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.at(0, 3, 0)));
        for (int i = 0; i < LEAVES; i++) {
            double x = -9 + 22 * r.nextDouble(), z = -8 + 16 * r.nextDouble(), top = 9 * r.nextDouble(), speed = 0.018 + 0.014 * r.nextDouble(), ph = r.nextDouble() * 6.28;
            double y = ((top - speed * fall) % 9 + 9) % 9;
            Vec3 p = new Vec3(x + 0.5 * Math.sin(fall * 0.045 + ph), y, z + 0.4 * Math.cos(fall * 0.038 + ph));
            float size = 0.09f + 0.05f * r.nextFloat(), turn = (float) (ph + fall * (0.03 + 0.03 * r.nextDouble()));
            if (pull > 0) {
                // Drawn in, round and round, those near it first.
                double d = p.distanceTo(blue), e = Mth.clamp(pull * 2.2 - d / 12, 0, 1);
                e *= e;
                if (e >= 0.98) continue;
                Vec3 off = p.subtract(blue).scale(1 - e);
                double a = e * 4;
                p = blue.add(off.x * Math.cos(a) - off.z * Math.sin(a), off.y, off.x * Math.sin(a) + off.z * Math.cos(a));
                turn += (float) e * 9;
            }
            at(ps, cam, s, p);
            ps.rotate(new Quaternionf().rotationYXZ(turn, (float) Math.sin(turn * 0.7) * 1.1f, (float) ph));
            c.submitCustomGeometry(ps, LEAF, (pose, b) -> {
                for (int j = 0; j < 8; j++) {
                    int q = j < 4 ? j : 7 - j;
                    float u = q == 0 || q == 3 ? 0 : 1, v = q < 2 ? 0 : 1;
                    b.addVertex(pose, (u - 0.5f) * 2 * size, 0, (v - 0.5f) * 2 * size).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
                }
            });
            ps.popPose();
        }
    }

    /** Small stones and clods, that come up off the ground with them. */
    private static void stones(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t < RISE + 10 || t >= WHITE) return;
        Random r = new Random(5);
        BlockState[] of = {Blocks.COBBLESTONE.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState()};
        BlockPos lit = BlockPos.containing(s.at(0, 2, 0));
        for (int i = 0; i < 22; i++) {
            double a = i * 2.4, d = 1.6 + 5.2 * r.nextDouble();
            float up = Mth.clamp((t - RISE - 10 - 40 * r.nextFloat()) / 130, 0, 1), size = 0.07f + 0.16f * r.nextFloat();
            up = up * up * (3 - 2 * up);
            Vec3 p = new Vec3(d * Math.cos(a), -0.15 + up * (0.6 + 2.6 * r.nextDouble()), d * Math.sin(a));
            float spin = t * (0.01f + 0.02f * r.nextFloat()) * up;
            float pull = Mth.clamp((t - BLUE - 30) / 70 - (float) d / 16, 0, 1);
            if (pull >= 1) continue;
            p = p.lerp(blue(t), pull * pull);
            size *= 1 - 0.8f * pull;
            BlockState st = of[i % 3];
            Vec3 w = s.at(p);
            var m = new net.minecraft.client.renderer.block.MovingBlockRenderState();
            m.randomSeedPos = BlockPos.ZERO;
            m.blockPos = lit;
            m.blockState = st;
            m.biome = level.getBiome(lit);
            m.cardinalLighting = level.cardinalLighting();
            m.lightEngine = level.getLightEngine();
            ps.pushPose();
            ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
            ps.rotate(new Quaternionf().rotationXYZ(spin, (float) a + spin, spin * 0.6f));
            ps.scale(size, size, size);
            ps.translate(-0.5, -0.5, -0.5);
            c.submitMovingBlock(ps, m, 0);
            ps.popPose();
        }
    }

    /** What it mends with, going up off them in small lights. */
    private static void motes(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        if (t < HEAL || t >= SIT + 40) return;
        Quaternionf face = facing();
        for (int i = 0; i < 26; i++) {
            Random r = new Random(i * 71L);
            float k = (t - HEAL - i * 3.6f) / 40;
            if (k <= 0 || k >= 1) continue;
            Vec3 p = new Vec3(-0.15 - 1.6 * r.nextDouble(), 0.22 + 1.1 * k * (0.5 + r.nextDouble()), 0.5 * (r.nextDouble() - 0.5) + 0.06 * Math.sin(t * 0.1 + i));
            at(ps, cam, s, p);
            Glow.halo(c, ps, face, 0.05f, 0.75f, 0.95f, 1f, 1.5f * Mth.sin(Mth.PI * k));
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- the two, and what they are together

    private static Vec3 palm(float t) {
        return SCRIPT_AT(t).add(1.5, 1.42, 0.1);
    }

    private static Vec3 SCRIPT_AT(float t) {
        return SCRIPT.hero(Math.min(t, FIRE));
    }

    private static float together(float t) {
        float k = Mth.clamp((t - MERGE) / 36, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static Vec3 blue(float t) {
        double a = t * 0.09, r = 1.25 * (1 - together(t));
        return palm(t).add(0.15 * Math.sin(a), r * 0.35, -r);
    }

    private static Vec3 red(float t) {
        double r = 1.25 * (1 - together(t));
        return palm(t).add(0, -r * 0.1, r);
    }

    private static void forces(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        Quaternionf face = facing();
        float join = together(t), shrink = 1 - 0.45f * join;
        if (t >= BLUE && t < MERGE + 38) {
            Vec3 p = blue(t);
            float k = Mth.clamp((t - BLUE) / 14, 0, 1), r = 0.3f * k * shrink * (1 + 0.05f * Mth.sin(t * 1.1f));
            Vector3f to = toCam(cam, s, p);
            at(ps, cam, s, p);
            Glow.orb(c, ps, face, to, r, ClientFx.BLUE, 1.1f);
            Glow.sphere(c, ps, r * 0.35f, 0.05f, 0.1f, 0.35f, 0.7f, to, false);
            Glow.sphere(c, ps, r * 1.9f, 0.45f, 0.7f, 1f, 0.3f, to, true);
            for (int i = 0; i < 2; i++) {
                ps.pushPose();
                ps.rotate(Axis.XP.rotationDegrees(i == 0 ? 70 : -35));
                ps.rotate(Axis.ZP.rotationDegrees(i * 50));
                Glow.spiral(c, ps, 3, r * 6.5f * (2 - k), r * 0.6f, 0.9f, r * 0.3f, 0.5f, 0.75f, 1f, 0.5f, t * 0.35f + i);
                ps.popPose();
            }
            ps.popPose();
        }
        if (t >= RED && t < MERGE + 38) {
            Vec3 p = red(t);
            Random j = new Random((long) t * 31);
            float k = Mth.clamp((t - RED) / 10, 0, 1), r = 0.24f * k * shrink * (0.88f + 0.24f * j.nextFloat());
            Vector3f to = toCam(cam, s, p);
            at(ps, cam, s, p);
            Glow.orb(c, ps, face, to, r, ClientFx.RED, 1.2f);
            Glow.spikes(c, ps, 8, r * 0.5f, r * 3.6f, r * 0.18f, 1f, 0.35f, 0.2f, 0.9f, (long) t * 7919L);
            // (It pushes: a ring goes out of it now and again.)
            float wave = (t - RED) % 14 / 14;
            ps.rotate(face);
            ps.rotate(Axis.XP.rotationDegrees(90));
            Glow.ring(c, ps, r * (2 + 7 * wave), r * 0.4f, 1f, 0.35f, 0.25f, 0.5f * (1 - wave) * k);
            ps.popPose();
        }
        if (t >= MERGE + 22 && t < WHITE + 10) {
            Vec3 p = t < FIRE ? palm(t) : mass(t);
            float grow = Mth.clamp((t - MERGE - 22) / 26, 0, 1), core = t < FIRE ? 0.26f * grow * PurpleMass.pulse(t) : 0.26f + (t - FIRE) * 0.13f;
            if (core <= 0) return;
            at(ps, cam, s, p);
            PurpleMass.draw(c, ps, face, toCam(cam, s, p), core, t, 77, 10, 6);
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- years on

    /** The morning through the tall windows on +x, lying across the floor. */
    private static void sun(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s) {
        at(ps, cam, s, Vec3.ZERO);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        c.order(2).submitCustomGeometry(ps, Glow.ADDITIVE, (p, b) -> {
            for (double[] w : new double[][] {{15, 17}, {18, 20}, {21, 23}, {24, 26}}) for (int i = 0; i < 6; i++) {
                double z = w[0] - 0.4 + (w[1] - w[0] - 0.2) * i / 5.0, fall = 2.2;
                // From its sill and its head, in and down to the floor.
                float a = 0.13f;
                double x0 = 6.4, lo = 1, hi = 4;
                double[][] q = {{x0, hi, z, a}, {x0, lo, z, a}, {x0 - lo * fall, 0.02, z + 0.4, a * 0.4}, {x0 - hi * fall, 0.02, z + 1.6, 0}};
                for (int k = 0; k < 8; k++) {
                    double[] v = q[k < 4 ? k : 7 - k];
                    b.addVertex(p, (float) v[0], (float) v[1], (float) v[2]).setColor(1f, 0.86f, 0.6f, (float) v[3]);
                }
            }
        });
        ps.popPose();
    }

    /** What was under it: a breath of light, and it goes out through the room. */
    private static void eyes(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        float k = t - BARE;
        if (k < 0) return;
        Vec3 head = SCRIPT.hero(t).add(0, 1.62, 0);
        double a = Math.toRadians(SCRIPT.yaw(t));
        Vec3 front = head.add(-Math.sin(a) * 0.32, 0, Math.cos(a) * 0.32);
        Quaternionf face = facing();
        at(ps, cam, s, front);
        float flash = (float) Math.exp(-k / 7);
        Glow.halo(c, ps, face, 0.5f + 1.8f * flash, 0.55f, 0.85f, 1f, 0.16f + 0.6f * flash);
        ps.popPose();
        if (k < 34) for (int i = 0; i < 3; i++) {
            float g = Mth.clamp((k - i * 5) / 22, 0, 1);
            if (g <= 0 || g >= 1) continue;
            at(ps, cam, s, SCRIPT.hero(t).add(0, 0.06 + 0.02 * i, 0));
            Glow.ring(c, ps, 0.4f + 5.4f * (1 - (1 - g) * (1 - g)), 0.16f, 0.5f, 0.8f, 1f, 0.55f * (1 - g));
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- tick by tick

    /** The clearing before it: the ground whole, trees where there are none. */
    private static void whole(ClientLevel level, Stage s, boolean on) {
        for (int x = 3; x <= 31; x++) for (int z = -7; z <= 7; z++) {
            int n = scar(x, z);
            boolean edge = n > 0 || scar(x, z + 1) > 0 || scar(x, z - 1) > 0 || scar(x + 1, z) > 0;
            if (edge) for (int y = 1; y <= Math.max(1, n); y++) {
                SanctumClient.set(level, s, x, -y, z, !on ? null : y > 1 ? Blocks.DIRT.defaultBlockState() : (x * 7 + z * 13) % 5 == 0 ? Blocks.PODZOL.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState(), leaf = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int[] g : GONE) {
            int h = 11 + (g[0] * 5) % 4;
            for (int y = 0; y < h; y++) SanctumClient.set(level, s, g[0], y, g[1], on ? log : null);
            for (int y = 5; y <= h; y++) {
                double r = (h + 1 - y) * 0.33 + (y % 2 == 1 ? 0.9 : 0.1);
                for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                    if (a == 0 && b == 0 && y < h || Math.hypot(a, b) > r || g[0] + a > 31) continue;
                    if (!on || SanctumClient.there(level, s, g[0] + a, y, g[1] + b).isAir()) SanctumClient.set(level, s, g[0] + a, y, g[1] + b, on ? leaf : null);
                }
            }
        }
    }

    private static void glow(ClientLevel level, Stage s, int n) {
        for (int[] p : new int[][] {{1, 3, -2}, {1, 3, 2}, {4, 2, 0}, {-3, 2, 0}}) {
            if (SanctumClient.there(level, s, p[0], p[1], p[2]).isAir()) SanctumClient.set(level, s, p[0], p[1], p[2], n == 0 ? null : Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, n));
        }
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        if (was < 0 && t < SILENT - 6) whole(level, s, true);
        if (at(was, t, SILENT - 6)) whole(level, s, false);
        if (at(was, t, HEAL)) glow(level, s, 5);
        if (at(was, t, SIT)) glow(level, s, 0);
        for (int i = 0; i < 6; i++) if (at(was, t, BLUE + i * 3)) glow(level, s, 3 + 2 * i);
        if (at(was, t, MERGE + 24)) glow(level, s, 15);
        if (at(was, t, SILENT - 6)) glow(level, s, 0);
        var rnd = level.getRandom();
        // What is left, smoking.
        if (t >= SILENT - 6 && t < DARK) for (int i = 0; i < 3; i++) {
            int x = 5 + rnd.nextInt(24), z = rnd.nextInt(5) - 2;
            Vec3 p = s.at(x, 0.3 - scar(x, z), z);
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y, p.z, 0, 0.03, 0);
        }
        if (t >= ROOM - 10 && t % 3 == 0) {
            Vec3 p = s.at(rnd.nextFloat() * 6 - 1, 0.5 + rnd.nextFloat() * 2.6, 16 + rnd.nextFloat() * 8);
            level.addParticle(ParticleTypes.WHITE_ASH, p.x, p.y, p.z, 0, t >= BARE ? 0.05 : 0, 0);
        }
        sounds(level, s, was, t);
    }

    /** Four slow chords, each fuller than the last, under all of the middle of it. */
    private static final int[][] CHORDS = {{3, 10, 15}, {8, 12, 15}, {10, 14, 17}, {5, 12, 20}};

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y, at.z, ModSounds.get(name), volume, pitch);
    }

    private static void sounds(ClientLevel level, Stage s, int was, int t) {
        Vec3 me = LastLesson.SCRIPT.hero(t), ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        // A heart, slow, and not to be counted on; then steady.
        if (t < HEAL && t >= 20 && (t % 46 == 0 || t % 46 == 6)) ScenePieces.play(level, s, 0, 0.4, 0, SoundEvents.WARDEN_HEARTBEAT, 0.6f, t % 46 == 0 ? 0.8f : 0.7f);
        if (t >= HEAL && t < SIT && (t % 28 == 0 || t % 28 == 5)) ScenePieces.play(level, s, 0, 0.4, 0, SoundEvents.WARDEN_HEARTBEAT, 0.8f, 0.95f);
        if (t < RISE - 30 && t % 90 == 30) ScenePieces.play(level, s, 3, 4, -4, SoundEvents.CHERRY_LEAVES_FALL, 0.6f, 0.7f);
        if (at(was, t, 93)) ScenePieces.play(level, s, -0.6, 0.1, 0.5, SoundEvents.GRASS_STEP, 0.5f, 1.3f);
        if (at(was, t, EYE)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), 15, 0.35f);
        if (at(was, t, HEAL)) ScenePieces.play(level, s, 0, 0.5, 0, SoundEvents.BEACON_ACTIVATE, 0.5f, 1.5f);
        if (at(was, t, HEAL + 50)) ScenePieces.play(level, s, 0, 0.5, 0, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.8f);
        if (at(was, t, SIT + 8)) ScenePieces.play(level, s, 0, 0.2, 0, SoundEvents.GRASS_STEP, 0.7f, 0.8f);
        if (at(was, t, RISE)) mod(level, s, me, "infinity_on", 0.8f, 0.8f);
        if (at(was, t, RISE + 60)) mod(level, s, me, "infinity_hold", 0.5f, 0.8f);
        if (t >= RISE && t < FIRE - 8) {
            int n = t - RISE, every = n < 170 ? 40 : 20;
            float v = 0.22f + 0.5f * n / (FIRE - RISE);
            if (n % every == 0) for (int k : CHORDS[n / 80 % 4]) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_HARP.value(), k, v);
            if (n % 80 == 0) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), CHORDS[n / 80 % 4][0], v);
            if (n >= 260 && n % 10 == 0) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BELL.value(), CHORDS[n / 80 % 4][n / 10 % 3], v * 0.6f);
        }
        if (at(was, t, BLUE)) mod(level, s, blue(t), "blue_spawn", 1f, 0.9f);
        if (at(was, t, BLUE + 14)) mod(level, s, blue(t), "blue_hum", 0.7f, 0.9f);
        if (at(was, t, RED)) mod(level, s, red(t), "red_charge", 0.9f, 1f);
        if (at(was, t, MERGE)) mod(level, s, palm(t), "purple_form", 1f, 1f);
        if (at(was, t, MERGE + 26)) mod(level, s, palm(t), "purple_fusion", 1f, 1f);
        if (at(was, t, FIRE)) mod(level, s, palm(t), "purple_fire", 1.4f, 0.95f);
        // (And then not a sound, for as long as one can stand it.)
        if (at(was, t, SILENT + 12)) ScenePieces.play(level, s, 9, 0, 1, SoundEvents.GRAVEL_FALL, 0.4f, 0.7f);
        if (at(was, t, ROOM)) ScenePieces.play(level, s, 1, 4, 12, SoundEvents.BELL_BLOCK, 0.35f, 0.8f);
        if (t >= ROOM && t < BARE - 8 && (t - ROOM) % 34 == 10) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_HARP.value(), new int[] {15, 10, 12}[(t - ROOM) / 34 % 3], 0.25f);
        if (at(was, t, LIFT + 12)) ScenePieces.play(level, s, 0, 1.6, 19, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.7f, 1.2f);
        if (at(was, t, BARE - 8)) ScenePieces.play(level, s, 0, 1.6, 19, SoundEvents.WOOL_BREAK, 0.6f, 1.3f);
        if (at(was, t, BARE)) {
            mod(level, s, me, "infinity_on", 1f, 1.1f);
            for (int k : CHORDS[3]) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), k, 0.5f);
            ScenePieces.play(level, s, 0, 1, 19, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9f, 0.7f);
        }
    }

    // ---------------------------------------------------------------- the shots

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // Down through the leaves to the face; the hand; the face again, and one eye.
        cut.to(90, 52, k -> cut.f(v(-1.1 - 0.35 * k, 5.6 - 3.9 * ease(k), 2.7 - 1.7 * ease(k)), v(-0.9 - 0.6 * ease(k), 0.2, 0)));
        cut.to(126, 38, k -> cut.f(v(-0.45, 0.85, 1.75 - 0.15 * k), v(-0.98, 0.2, 0.62)));
        cut.to(HEAL, 34, k -> cut.f(v(-1.05, 1.25 - 0.3 * ease(k), 0.55 - 0.1 * k), v(-1.63, 0.36, 0)));
        // It mends, all along them.
        cut.to(SIT, 46, k -> cut.f(v(0.9 - 0.9 * k, 1.35, 1.9), v(-0.75 - 0.2 * k, 0.2, 0)));
        // Up; the hands; and what they make of it.
        cut.to(SIT + 34, 46, k -> cut.f(v(1.75, 0.95 + 0.15 * k, 1.35), v(-0.7, 0.62, 0)));
        cut.to(SMILE + 6, 40, k -> cut.f(v(0.25, 1.3, 1.45 - 0.15 * k), v(-0.45, 0.82, 0)));
        cut.to(RISE, 34, k -> cut.f(v(0.75 - 0.15 * k, 1.05, 0.55), v(-0.72, 1.02, 0)));
        // Off the ground, and all the way round.
        cut.to(SPEAK - 6, 54, k -> {
            double a = Math.toRadians(150 - 235 * ease(k)), r = 5.6 - 2.3 * ease(k);
            Vec3 me = cut.me();
            return cut.f(me.add(r * Math.cos(a), 0.4 + 0.9 * k, r * Math.sin(a)), me.add(0, 1.0 + 0.2 * k, 0));
        });
        cut.to(SPEAK + 46, 32, k -> cut.f(cut.me().add(1.85 - 0.25 * k, 1.5, 0.75), cut.me().add(0, 1.62, 0)));
        // Who it is said to; and the rest of it.
        cut.to(SPEAK + 72, 40, k -> cut.f(v(-2.1, HIGH + 2.0, 1.15 - 0.2 * k), v(20, 1.4, 0)));
        cut.to(BLUE - 4, 28, k -> cut.f(cut.me().add(1.6 - 0.2 * k, 1.68, -0.55), cut.me().add(0, 1.63, 0)));
        // One hand; the one; the other.
        cut.to(MERGE - 6, 50, k -> cut.f(cut.me().add(4.6 - 0.7 * k, 1.0 + 0.4 * k, -2.0 + 1.3 * k), cut.me().add(0.7, 1.25, 0)));
        cut.to(FIRE - 16, 40, k -> cut.f(cut.me().add(3.1 - 0.5 * k, 1.7, 1.7), cut.me().add(1.1, 1.4, 0.05)));
        // From behind them, down the whole length of it.
        cut.to(SILENT, 58, k -> cut.f(v(-3.6 - 0.8 * k, HIGH + 2.5, -2.2), v(9, 1.6, 0.3)));
        cut.to(DARK + 10, 56, k -> cut.f(v(-6.0, 9.0 + 0.5 * k, -4.5), v(11, 0, 0.5)));
        // Years on. Behind them, and slowly round.
        cut.to(LIFT + 4, 46, k -> {
            double a = Math.toRadians(188 - 150 * ease(k)), r = 3.1 - 0.7 * k;
            return cut.f(v(r * Math.cos(a), 1.75, 19 + r * Math.sin(a)), v(0, 1.5 + 0.05 * k, 19));
        });
        cut.to(BARE - 14, 32, k -> cut.f(v(1.75 - 0.15 * k, 1.72, 19.95), v(0, 1.6, 19)));
        cut.to(TURN - 6, 26, k -> cut.f(v(1.45 - 0.1 * k, 1.66, 19.42), v(0, 1.63, 19)));
        cut.to(END, 40, k -> cut.f(v(1.7 - 0.14 * k, 1.62, 20.33 - 0.1 * k), v(0, 1.45, 19)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    List<Line> lines() {
        return List.of(new Line(SPEAK, SPEAK + 44, "Throughout heaven and earth,", YOU), new Line(SPEAK + 50, SPEAK + 108, "I alone am the honored one.", YOU),
                new Line(TURN + 14, END - 14, "Don't worry. I've got this.", YOU));
    }

    @Override
    float black(float t) {
        if (t >= DARK && t < ROOM) return Mth.clamp((t - DARK) / 5, 0, 1);
        if (t >= ROOM && t < ROOM + 24) return 1 - (t - ROOM) / 24;
        return Mth.clamp((t - END + 9) / 5, 0, 1);
    }

    /** White, from the middle of it; and it is slow to go. */
    @Override
    void hud(GuiGraphicsExtractor g, Font font, float t, int w, int h) {
        if (t < FIRE + 9 || t >= SILENT + 14) return;
        float k = t < WHITE + 6 ? (t - FIRE - 9) / (WHITE - 3 - FIRE) : t < SILENT - 4 ? 1 : 1 - (t - SILENT + 4) / 18;
        k = Mth.clamp(k, 0, 1);
        g.fill(0, 0, w, h, SanctumHud.tint(k, t < WHITE + 2 ? 0xE9C8FF : 0xFDF6FF));
    }
}
