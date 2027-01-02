package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.fx.Puffs;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.AnimLibrary;
import dev.rick.jjk.client.anim.AnimPlayer;
import dev.rick.jjk.client.anim.Clip;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.fx.VoxelBeams;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.render.ClientBeam;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LoveBeams;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Script.Cue;
import dev.rick.jjk.sanctum.Stage;
import dev.rick.jjk.sanctum.SweetestSatisfaction;
import dev.rick.jjk.client.render.RikaScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.SweetestSatisfaction.*;

/** What moves in "The Sweetest Satisfaction": Rika; what he fires, and what it does to a street. */
final class SweetestSatisfactionScene extends Scene {
    static final Scene IT = new SweetestSatisfactionScene();
    private static final RenderType HER = RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/rika_dark.png"));
    /** How much larger than she is in a fight. */
    private static final float SIZE = 1.7f;
    private static final float[] BLUE = {0.10f, 0.42f, 1f}, PALE = {0.62f, 0.86f, 1f}, ROSE = {1f, 0.55f, 0.86f};
    private static final int HIS = 0xFFB4C8FF;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState[] BITS = {Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIGHT_GRAY).defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Blocks.STONE.defaultBlockState()};
    /** Half the width of his last one and of theirs, and of each once it has nowhere to go but aside; how far that is from straight across. */
    private static final double WIDE = 1.6, PART = 1.25, LEAN = Math.toRadians(28);

    private SweetestSatisfactionScene() {}

    // ---------------------------------------------------------------- them

    @Override
    ItemStack holding(float t) {
        return ItemStack.EMPTY;
    }

    @Override
    float hair(float t) {
        return 1;
    }

    @Override
    int gear(String look, float t) {
        return PoseKeys.CURSED_PARTNERS | PoseKeys.KATANA;
    }

    @Override
    List<Person> people() {
        List<Cue> does = List.of(new Cue(0, "yto_wait"), new Cue(234, "yto_brace"), new Cue(CHARGE, "yto_cuts"), new Cue(562, "yto_ready"), new Cue(786, "yto_raise"), new Cue(DUST, "yto_after"));
        return List.of(new Person("yuta_okkotsu", false, SweetestSatisfaction::yuta, SweetestSatisfaction::yutaYaw, does, t -> ItemStack.EMPTY));
    }

    @Override
    long hour(float t) {
        return 10400;
    }

    /** A low sun through what hangs over the city; blue, while there is nothing else to see by; and brown, for a while. */
    @Override
    Sky sky(float t) {
        float k = t < POWER ? 0.35f * step(t, 640, POWER) : t < LOOSE ? 0.35f + 0.4f * step(t, POWER, LOOSE) : 1 - step(t, DUST - 30, DUST + 10), d = dust(t);
        int low = mix(mix(0xF6D6A2, 0x4C8CF0, k), 0xC6A67C, d), high = mix(mix(0x5E93C4, 0x0E2464, k), 0x8E7C66, d);
        return new Sky(low, high, mix(0xFFE2B8, 0x9CC8FF, k), 0.72f);
    }

    private static int mix(int a, int b, float k) {
        int out = 0;
        for (int s = 0; s <= 16; s += 8) out |= Math.round(Mth.lerp(k, a >> s & 255, b >> s & 255)) << s;
        return out;
    }

    private static float step(float t, float from, float to) {
        float k = Mth.clamp((t - from) / (to - from), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** How thick the dust is. */
    private static float dust(float t) {
        return step(t, DUST - 34, DUST) * (1 - 0.8f * step(t, CLEARS - 14, CLEARS + 46)) * (1 - step(t, CLEARS + 40, END - 60));
    }

    // ---------------------------------------------------------------- what comes loose

    /** Something thrown: from where, how fast, what of, how big, since when. It lies where it lands. */
    private record Bit(Vec3 from, Vec3 way, BlockState of, float size, int born, float spin) {}

    private static final List<Bit> BITS_OUT = new ArrayList<>();
    private static final double FALL = 0.028;

    private static void fling(Vec3 from, Vec3 way, BlockState of, float size, int born, Random r) {
        if (BITS_OUT.size() < 520) BITS_OUT.add(new Bit(from, way, of, size, born, (r.nextFloat() - 0.5f) * 0.5f));
    }

    private static void bits(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        for (Bit b : BITS_OUT) {
            float k = t - b.born;
            if (k < 0) continue;
            double floor = b.size * 0.42, up = b.from.y - floor, lands = (b.way.y + Math.sqrt(Math.max(0, b.way.y * b.way.y + 2 * FALL * Math.max(0, up)))) / FALL, n = Math.min(k, lands), after = Mth.clamp((k - lands) / 9, 0, 1);
            double run = n + 4 * after * (2 - after);
            // (Whatever is small and has come down is gone after a while; the street keeps the rest.)
            if (b.size < 0.3f && k > lands + 70) continue;
            Vec3 p = new Vec3(b.from.x + b.way.x * run, Math.max(floor, b.from.y + b.way.y * n - FALL / 2 * n * n) + 0.25 * Math.abs(b.way.y) * Math.sin(Math.PI * after), b.from.z + b.way.z * run);
            float turn = (float) (run * b.spin);
            ScenePieces.bit(c, ps, cam, level, s, b.of, p, new Quaternionf().rotationXYZ(turn, turn * 0.7f + b.born, turn * 0.4f), b.size, BlockPos.containing(s.at(p.x, p.y + 1, p.z)));
        }
    }

    /** Takes a block out of the place, on this screen; some of them fly. */
    private static void smash(ClientLevel level, Stage s, int x, int y, int z, Vec3 way, float some, int t, Random r) {
        BlockState is = SanctumClient.now(level, s, x, y, z);
        if (is.isAir() || is.is(Blocks.LIGHT)) return;
        SanctumClient.set(level, s, x, y, z, AIR);
        if (r.nextFloat() < some) fling(new Vec3(x, y + 0.5, z), way.add((r.nextDouble() - 0.5) * 0.25, r.nextDouble() * 0.25, (r.nextDouble() - 0.5) * 0.25), is, 0.3f + 0.6f * r.nextFloat(), t, r);
    }

    /** A bowl in the road, with its edge standing up. */
    private static void bowl(ClientLevel level, Stage s, double x0, double z0, double wide, int deep, int t) {
        Random r = new Random((long) (z0 * 31 + x0));
        int w = (int) Math.ceil(wide) + 1;
        for (int x = -w; x <= w; x++) for (int z = -w; z <= w; z++) {
            double d = Math.hypot(x, z) + 0.5 * (r.nextDouble() - 0.5);
            int px = (int) Math.round(x0) + x, pz = (int) Math.round(z0) + z;
            if (d < wide) {
                for (int y = 0; y > -deep * (1 - d / wide) - 0.4; y--) smash(level, s, px, y - 1, pz, new Vec3(x * 0.05, 0.3, z * 0.05), 0.5f, t, r);
                SanctumClient.set(level, s, px, (int) Math.floor(-1 - deep * (1 - d / wide)) - 1, pz, (r.nextBoolean() ? Blocks.COBBLED_DEEPSLATE : Blocks.GRAVEL).defaultBlockState());
            } else if (d < wide + 1 && r.nextFloat() < 0.6f && SanctumClient.now(level, s, px, 0, pz).isAir()) {
                SanctumClient.set(level, s, px, 0, pz, (r.nextBoolean() ? Blocks.ANDESITE_SLAB : Blocks.COBBLED_DEEPSLATE_SLAB).defaultBlockState());
            }
        }
    }

    /** Every window for a way along both fronts. */
    private static void panes(ClientLevel level, Stage s, int z, double push, int t) {
        Random r = new Random(z * 17L);
        for (int side = -1; side <= 1; side += 2) for (int y = 0; y < 22; y++) {
            BlockState is = SanctumClient.now(level, s, side * 10, y, z);
            String of = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(is.getBlock()).getPath();
            if (!of.contains("glass") || r.nextFloat() < 0.15f) continue;
            SanctumClient.set(level, s, side * 10, y, z, AIR);
            Vec3 p = s.at(side * 9.6, y + 0.5, z);
            Vec3 v = s.at(-side * 0.8, 0, push).subtract(s.at(0, 0, 0));
            for (int i = 0; i < 4; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, is), p.x, p.y, p.z, v.x * 3, 1, v.z * 3);
            if (r.nextFloat() < 0.12f) fling(new Vec3(side * 9.4, y + 0.5, z), new Vec3(-side * 0.12, 0.1, push * 0.2), is, 0.35f, t, r);
        }
    }

    // ---------------------------------------------------------------- drawn

    private static void at(PoseStack ps, Vec3 cam, Stage s, Vec3 where) {
        Vec3 w = s.at(where);
        ps.pushPose();
        ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
    }

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Quaternionf face = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        her(c, ps, cam, s, t);
        bits(c, ps, cam, level, s, t);
        if (t >= DRAWS && t < BURSTS + 24) Glow.over(() -> first(c, ps, cam, s, face, t));
        if (t >= CLASH && t < SLAM + 16) Glow.over(() -> blows(c, ps, cam, s, face, t));
        if (t >= LANDS && t < LOOSE + 6) {
            up(c, ps, cam, level, s, t);
            Glow.over(() -> power(c, ps, cam, s, face, t));
        }
        if (t >= LOOSE - 6 && t <= MEETS - 4) Glow.over(() -> {
            // (She takes a breath of it.)
            Vec3 in = point(t);
            float g = step(t, LOOSE - 6, MEETS - 4);
            at(ps, cam, s, in);
            Glow.halo(c, ps, face, 0.6f + 2.2f * g, ROSE[0], ROSE[1], ROSE[2], 0.8f * g);
            if (Voxels.on()) Voxels.mass(c, ps, 0.1f + 0.45f * g, t, true);
            ps.popPose();
        });
        if (t >= LOOSE && t < DUST) beam(c, ps, cam, s, face, t);
        if (t >= BURSTS && t < ROARS + 40) cloud(c, ps, cam, s, face, t);
        if (dust(t) > 0.01f) haze(c, ps, cam, s, face, t);
    }

    private static final Object[][] DOES = {{0, "loom"}, {230, "shield"}, {ROARS - 10, "roar"}, {CHARGE, "rush"}, {SWEEP - 10, "sweep"}, {SLAM - 20, "slam"}, {SLAM + 14, "rush"}, {574, "loom"}, {790, "brace"}, {DUST, "after"}};

    private static void her(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        AnimPlayer clips = new AnimPlayer();
        for (int i = 0; i < DOES.length && t >= (int) DOES[i][0]; i++) {
            Clip clip = AnimLibrary.get("sws_rika_" + DOES[i][1]);
            if (clip == null) return;
            int from = (int) DOES[i][0];
            clips.play(clip, 1);
            clips.advance(((i + 1 < DOES.length ? Math.min(t, (int) DOES[i + 1][0]) : t) - from) * 50);
        }
        float shake = t > SHIELD && t < BURSTS || t > MEETS && t < DUST - 10 ? 0.05f : 0;
        Vec3 where = s.at(rika(t).add(shake * Math.sin(t * 2.3), 0.15 + 0.12 * Math.sin(t * 0.09) + shake * Math.sin(t * 3.1), 0));
        RikaScene.draw(c, ps, cam, -102, clips.sample(new PoseFrame()), where, s.yaw() + rikaYaw(t), SIZE, 1, t, HER, HER, LightCoordsUtil.pack(12, 13), 0xFFFFFFFF);
    }

    /** What it gathers to: the end of the hair. */
    private static Vec3 tip(float t) {
        Vec3 off = t < FIRES - 1 ? new Vec3(0.1, 1.76, 0.9) : t < CHARGE ? new Vec3(0, 1.98, 0.4) : t < LOOSE - 12 ? new Vec3(0, 1.62, 0.9) : new Vec3(0, 1.62, 0.9).lerp(LEVEL, step(t, LOOSE - 1, LOOSE + 2));
        return SCRIPT.hero(t).add(off);
    }

    private static final Vec3 LEVEL = new Vec3(0, 1.57, 1.05);

    private static Vector3f eye(Vec3 cam, Stage s, Vec3 where) {
        return cam.subtract(s.at(where)).toVector3f();
    }

    /** Streaks of light coming in to a point from all round. */
    private static void draw(SubmitNodeCollector c, PoseStack ps, Vector3f eye, float t, float r, float reach, int n, float a) {
        for (int i = 0; i < n; i++) {
            float ph = (t * 0.035f + i * 0.618f) % 1, lean = i * 2.4f;
            Vector3f[] p = new Vector3f[14];
            for (int j = 0; j < p.length; j++) {
                float k = Mth.clamp(ph - 0.22f + 0.22f * j / (p.length - 1), 0, 1), turn = i + k * 3.4f, d = r + reach * (1 - k) * (1 - k);
                p[j] = new Vector3f(d * Mth.cos(turn), d * Mth.sin(turn) * Mth.cos(lean), d * Mth.sin(turn) * Mth.sin(lean));
            }
            Glow.strip(c, ps, p, 0.05f, BLUE[0], BLUE[1], BLUE[2], 0.7f * a * Mth.sin(3.14f * ph), eye);
            Glow.strip(c, ps, p, 0.016f, 0.9f, 0.97f, 1, 0.9f * a * Mth.sin(3.14f * ph), eye);
        }
    }

    private static void ball(SubmitNodeCollector c, PoseStack ps, Quaternionf face, Vector3f eye, float r, float t) {
        Glow.halo(c, ps, face, r * 3.4f, BLUE[0], BLUE[1], BLUE[2], 0.5f);
        if (Voxels.on()) Voxels.mass(c, ps, r, t, false);
        else {
            Glow.sphere(c, ps, r * 1.2f, BLUE[0], BLUE[1], BLUE[2], 0.8f, eye, true);
            Glow.solidCore(c, ps, r * 0.8f, 0.86f, 0.95f, 1f, 1f, eye);
        }
        Random q = new Random((long) (t / 2) * 17);
        for (int i = 0; i < 6; i++) {
            Vector3f d = new Vector3f(q.nextFloat() - 0.5f, q.nextFloat() - 0.5f, q.nextFloat() - 0.5f).normalize();
            Glow.bolt(c, ps, new Vector3f(d).mul(r), new Vector3f(d).mul(r * (1.5f + 1.3f * q.nextFloat())), 0.02f + 0.03f * r, PALE[0], PALE[1], PALE[2], 0.9f, q.nextLong());
        }
    }

    private static final double HERE = 4.35;

    /** The first: out of the hair, at him; and she is there. */
    private static void first(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        Vec3 from = tip(t);
        if (t < FIRES) {
            float g = step(t, DRAWS + 6, FIRES - 4);
            at(ps, cam, s, from);
            Vector3f eye = eye(cam, s, from);
            draw(c, ps, eye, t, 0.1f, 0.6f + 1.2f * g, 10, g);
            ball(c, ps, face, eye, 0.03f + 0.27f * g, t);
            ps.popPose();
            return;
        }
        Vec3 end = new Vec3(0.15, 1.75, HERE);
        float k = t - FIRES, gone = Mth.clamp((t - BURSTS + 3) / 8, 0, 1);
        if (gone < 1) {
            Vec3 a = s.at(from), dir = s.at(end).subtract(a);
            ClientBeam b = new ClientBeam(a, dir, dir.length() * Math.min(1, (k + 1) / 5), 0.8, 1, 8, 100000, 0, false);
            LoveBeams.sceneBare(c, ps, cam, face, b, k + 4, t, 1 - gone, false);
            at(ps, cam, s, from);
            Glow.halo(c, ps, face, 1.1f + 2.5f * Math.max(0, 1 - k / 8), PALE[0], PALE[1], PALE[2], 0.9f * (1 - gone));
            ps.popPose();
        }
        if (t < SHIELD) return;
        // It breaks on her, and goes round her: sheets of it, away to every side and back.
        at(ps, cam, s, end);
        Vector3f eye = eye(cam, s, end);
        float yaw = (float) Math.toRadians(-s.yaw());
        if (t < BURSTS + 2) {
            Glow.halo(c, ps, face, 2.4f, PALE[0], PALE[1], PALE[2], 0.8f);
            Random q = new Random((long) (t / 1.5f) * 29);
            for (int i = 0; i < 22; i++) {
                double a = q.nextDouble() * 6.283, l = 2 + 3.2 * q.nextDouble();
                Vector3f[] p = new Vector3f[14];
                for (int j = 0; j < p.length; j++) {
                    float u = j / 13f;
                    p[j] = new Vector3f((float) (Math.cos(a) * l * Math.sqrt(u)), (float) (Math.max(-1.6, Math.sin(a) * l * Math.sqrt(u))), (float) (l * 0.9 * u * u)).rotateY(yaw);
                }
                Glow.strip(c, ps, p, 0.08f, BLUE[0], BLUE[1], BLUE[2], 0.8f, eye);
                Glow.strip(c, ps, p, 0.025f, 1, 1, 1, 0.8f, eye);
            }
        }
        float b = t - BURSTS;
        if (b >= 0) {
            float grow = 1 - (float) Math.exp(-b / 5), a = 1 - Mth.clamp(b / 22, 0, 1);
            Glow.sphere(c, ps, 1 + 6 * grow, BLUE[0], BLUE[1], BLUE[2], 0.8f * a, eye, true);
            Glow.halo(c, ps, face, 3 + 9 * grow, PALE[0], PALE[1], PALE[2], a);
            Glow.ring(c, ps, 1 + 10 * grow, 0.8f, PALE[0], PALE[1], PALE[2], 0.8f * a);
        }
        ps.popPose();
    }

    private static void burst(SubmitNodeCollector c, PoseStack ps, Quaternionf face, float k, float size, float r, float g, float b) {
        if (k < 0 || k > 9) return;
        float a = 1 - k / 9;
        Glow.halo(c, ps, face, size * (0.6f + k * 0.12f), r, g, b, 0.9f * a);
        Random q = new Random((long) (size * 100));
        for (int i = 0; i < 9; i++) {
            Vector3f d = new Vector3f(q.nextFloat() - 0.5f, q.nextFloat() - 0.4f, q.nextFloat() - 0.5f).normalize();
            Glow.bolt(c, ps, new Vector3f(d).mul(size * 0.2f * k / 3), new Vector3f(d).mul(size * (0.4f + 0.16f * k)), 0.03f, r, g, b, a, q.nextLong());
        }
    }

    private static final int[] STOPPED = {JAB, CROSS, BACKHAND, RIBS, RIBS2}, LANDED = {BOOT, UPPER, BUTT};

    /** One cut of his, gone before it is seen: {@code way} 1 from his left, -1 from his right; {@code tip} how far over on its side it goes. */
    private static void arc(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t, int hit, float high, int way, float tip) {
        float k = t - hit + 1;
        if (k <= 0 || k >= 7) return;
        at(ps, cam, s, yuta(hit).add(0, high, 0));
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        ps.rotate(new Quaternionf().rotationZ(tip));
        // (He faces down the street, which is at -90 degrees of this.)
        float round = Mth.clamp(k / 2.4f, 0, 1), a = 1 - Mth.clamp((k - 2.4f) / 4.6f, 0, 1), head = -1.57f + way * Mth.lerp(round, -1.7f, 1.7f), back = way * Math.max(0.05f, 2.9f * round);
        Glow.swirl(c, ps, 1.75f, head, back, 0.16f, 1f, 0.55f, 0.88f, a, 0);
        Glow.swirl(c, ps, 1.8f, head, back * 0.9f, 0.05f, 1, 1, 1, a, 0);
        ps.popPose();
    }

    /** Steel on arms with everything behind them; a cut that finds nobody; the road, under her hands. */
    private static void blows(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        if (t < OFF + 2 || t >= OVER && t < BUTT) {
            at(ps, cam, s, SCRIPT.hero(t).add(0, 1.72, 0.55));
            burst(c, ps, face, t - (t < OVER ? CLASH : OVER), 1.1f, PALE[0], PALE[1], PALE[2]);
            Random q = new Random((long) (t / 2) * 7);
            Glow.halo(c, ps, face, 0.35f + 0.15f * q.nextFloat(), PALE[0], PALE[1], PALE[2], 0.55f);
            for (int i = 0; i < 4; i++) {
                Vector3f d = new Vector3f(q.nextFloat() - 0.5f, q.nextFloat() - 0.5f, q.nextFloat() - 0.5f).normalize();
                Glow.bolt(c, ps, new Vector3f(), d.mul(0.3f + 0.6f * q.nextFloat()), 0.018f, 1, 0.92f, 0.7f, 0.9f, q.nextLong());
            }
            ps.popPose();
        }
        // What his edge draws: across, back, at the throat, up, and round at the legs.
        arc(c, ps, cam, s, t, CUT, 1.05f, -1, 0);
        arc(c, ps, cam, s, t, BACKCUT, 1.25f, 1, 0);
        arc(c, ps, cam, s, t, SLASH, 1.1f, -1, 0);
        arc(c, ps, cam, s, t, RISE, 1.1f, 1, 1.25f);
        arc(c, ps, cam, s, t, REAP, 0.35f, -1, 0);
        // And what is stopped, and what isn't.
        for (int hit : STOPPED) if (t >= hit && t < hit + 8) {
            at(ps, cam, s, hit == BACKHAND ? SCRIPT.hero(hit).add(0.45, 1.4, 0) : SCRIPT.hero(hit).lerp(yuta(hit), 0.55).add(0, hit == JAB || hit == CROSS ? 1.35 : 1.05, 0));
            burst(c, ps, face, (t - hit) * 1.3f, hit == BACKHAND ? 1f : 0.6f, PALE[0], PALE[1], PALE[2]);
            ps.popPose();
        }
        for (int hit : LANDED) if (t >= hit && t < hit + 9) {
            at(ps, cam, s, SCRIPT.hero(hit).lerp(yuta(hit), 0.6).add(0, hit == BOOT ? 1.0 : 1.55, 0));
            burst(c, ps, face, t - hit, 1.3f, 1f, 0.86f, 0.6f);
            // (Across the way he goes.)
            ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())).rotateX(hit == UPPER ? 0.9f : 1.57f));
            Glow.airRing(c, ps, 0.2f + 1.3f * (1 - (float) Math.exp(-(t - hit) / 3)), 0.14f, 0.95f, 0.95f, 1f, 0.7f * (1 - (t - hit) / 9), hit);
            ps.popPose();
        }
        for (int hit : new int[] {SWEEP, HOOK}) {
            float w = t - hit + 2;
            if (w <= 0 || w >= 9) continue;
            at(ps, cam, s, rika(hit).add(0, 1.62, 0));
            ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
            float round = Mth.clamp(w / 3, 0, 1), a = 0.55f * (1 - Mth.clamp((w - 3) / 6, 0, 1));
            for (int i = 0; i < 3; i++) {
                Glow.swirl(c, ps, 1.9f + 0.25f * i, Mth.lerp(round, 0.1f, 3.2f), Math.max(0.05f, 2.4f * round), 0.2f, 0.9f, 0.92f, 1f, a, 0);
                ps.translate(0, 0.14, 0);
            }
            ps.popPose();
        }
        float d = t - SLAM;
        if (d >= 0 && d < 16) {
            at(ps, cam, s, new Vec3(0, 0.1, -8.9));
            Glow.airRing(c, ps, 0.8f + 6.5f * (1 - (float) Math.exp(-d / 5)), 0.9f, 0.86f, 0.82f, 0.76f, 0.6f * (1 - d / 16), 5);
            ps.popPose();
        }
    }

    private static float grown(float t) {
        float k = step(t, SPHERE, LOOSE - 22), in = step(t, LOOSE - 12, LOOSE - 3);
        return t < SPHERE ? 0 : (0.10f + 0.72f * k) * (1 - 0.5f * in);
    }

    /** All there is, coming off him; and then going into the one place. */
    private static void power(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        Vec3 me = SCRIPT.hero(t);
        float a = step(t, STAMP2 - 4, STAMP2 + 26), big = 1 + 1.5f * Math.max(0, 1 - Math.abs(t - POWER - 6) / 16) + 0.5f * step(t, POWER, LOOSE), beat = 0.9f + 0.1f * Mth.sin(t * 0.9f);
        if (a > 0) {
            at(ps, cam, s, me.add(0, 1, 0));
            Vector3f eye = eye(cam, s, me.add(0, 1, 0));
            Glow.halo(c, ps, face, 2.2f * big * beat, BLUE[0], BLUE[1], BLUE[2], 0.42f * a);
            // Tongues of it, up off the shoulders and the road; a column, once it all comes at once.
            Random r = new Random(8);
            for (int i = 0; i < 34; i++) {
                float ph = (t * (0.035f + 0.025f * r.nextFloat()) + r.nextFloat()) % 1, turn = r.nextFloat() * 6.28f, d = 0.35f + 0.8f * r.nextFloat() * big, tall = (1.6f + 2.2f * r.nextFloat()) * big;
                Vector3f[] p = new Vector3f[9];
                for (int j = 0; j < p.length; j++) {
                    float k = Mth.clamp(ph - 0.2f + 0.2f * j / 8, 0, 1), q = d * (1 - 0.45f * k);
                    p[j] = new Vector3f(q * Mth.cos(turn + 0.7f * k), -1 + tall * k, q * Mth.sin(turn + 0.7f * k));
                }
                Glow.strip(c, ps, p, 0.11f * big, BLUE[0], BLUE[1], BLUE[2], 0.55f * a * Mth.sin(3.14f * ph), eye);
                if (i % 3 == 0) Glow.strip(c, ps, p, 0.03f, 0.85f, 0.95f, 1, 0.8f * a * Mth.sin(3.14f * ph), eye);
            }
            ps.popPose();
            at(ps, cam, s, me.add(0, 0.06, 0));
            for (int i = 0; i < 3; i++) {
                float ph = (t * 0.03f + i / 3f) % 1;
                Glow.ring(c, ps, 0.7f + 5.5f * ph * big, 0.16f, BLUE[0], BLUE[1], BLUE[2], 0.6f * a * (1 - ph));
            }
            ps.popPose();
        }
        float up = step(t, POWER - 2, POWER + 8) * (1 - 0.75f * step(t, POWER + 16, SPHERE + 20));
        if (up > 0) {
            at(ps, cam, s, me);
            ps.rotate(new Quaternionf().rotationX((float) -Math.PI / 2));
            for (int i = 0; i < 2; i++) Glow.beam(c, ps, 60, (i == 0 ? 1.5f : 0.5f) * up * beat, i == 0 ? BLUE[0] : 0.8f, i == 0 ? BLUE[1] : 0.93f, 1, 0.5f * up);
            ps.popPose();
        }
        if (t < SPHERE) return;
        float r = grown(t);
        Vec3 where = tip(t).add(0, 0, r * 0.85);
        at(ps, cam, s, where);
        Vector3f eye = eye(cam, s, where);
        draw(c, ps, eye, t, r, 1.2f + 4 * r, 24, 1);
        ball(c, ps, face, eye, r, t);
        Glow.halo(c, ps, face, r * 1.6f, 1, 1, 1, 0.35f + 0.6f * step(t, LOOSE - 12, LOOSE - 3));
        ps.popPose();
    }

    /** What lay in the road comes up off it. */
    private static void up(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Random r = new Random(33);
        for (int i = 0; i < 80; i++) {
            double a = r.nextDouble() * 6.283, d = 1.7 + 8 * Math.sqrt(r.nextDouble()), h = 0.5 + 5 * r.nextDouble() * r.nextDouble() + 0.6 * r.nextDouble();
            float size = 0.1f + 0.4f * r.nextFloat() * r.nextFloat(), up = step(t, STAMP2 + 10 + 60 * r.nextFloat(), STAMP2 + 100 + 40 * r.nextFloat());
            if (up <= 0) continue;
            float go = Math.max(0, t - LOOSE);
            double x = d * Math.cos(a), z = BACK + d * Math.sin(a);
            if (z > BACK + 0.5 && Math.abs(x) < 1.6) continue;
            float turn = (t - LANDS) * 0.02f * (i % 2 == 0 ? 1 : -1);
            ScenePieces.bit(c, ps, cam, level, s, BITS[i % BITS.length], new Vec3(x * (1 + 0.1 * go), size / 2 + h * up + 0.06 * Math.sin(t * 0.08 + a) + 0.05 * go, z), new Quaternionf().rotationXYZ(turn + i, turn * 1.3f, i), size, BlockPos.containing(s.at(0, 2, BACK)));
        }
    }

    /** Her mouth, over his shoulder: theirs leaves from there. (Where sws_rika_brace has it.) */
    private static Vec3 point(float t) {
        return rika(t).add(0, 3.12, -1.95);
    }

    /** Where the two of them go once it gives: his to the one side and on, theirs to the other and back. */
    private static Vec3 way(int side) {
        return new Vec3(side * Math.cos(LEAN), 0.13, -side * Math.sin(LEAN)).normalize();
    }

    /** What the last shove left, dying away. */
    private static float shove(float t) {
        float most = 0;
        for (int at : new int[] {MEETS, 818, 844, 860, BREAKS}) if (t >= at) most = Math.max(most, 1 - (t - at) / 9);
        return most;
    }

    private static void stream(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, Vec3 from, Vec3 to, double half, float k, float t, float scale, boolean love) {
        Vec3 a = s.at(from), dir = s.at(to).subtract(a);
        if (dir.length() < 0.5 || scale <= 0) return;
        ClientBeam b = new ClientBeam(a, dir, dir.length(), half, 1, 8, 100000, 0, false);
        b.surgeAt = (long) (LOOSE + 14 * Math.floor((t - LOOSE) / 14));
        LoveBeams.sceneBare(c, ps, cam, face, b, k + 4, t, scale, love);
    }

    /** His against theirs; and, when neither will have it, both of them into the city. */
    private static void beam(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float k = t - LOOSE, gone = Mth.clamp((t - DUST + 14) / 12, 0, 1), kick = Math.max(0, 1 - k / 10), kick2 = Math.max(0, 1 - (t - MEETS + 4) / 10);
        Vec3 from = tip(t), out = point(t), meet = meeting(t);
        float far = Mth.clamp((k + 1) / (MEETS - LOOSE), 0, 1), far2 = Mth.clamp((t - MEETS + 5) / 4, 0, 1);
        stream(c, ps, cam, s, face, from, from.lerp(meet, far), WIDE, k, t, 1 - gone, false);
        if (t > MEETS - 4) stream(c, ps, cam, s, face, out, out.lerp(meet, far2), WIDE, t - MEETS + 4, t, 1 - gone, true);
        // (Out of the very end of the hair: as thin as that is where it starts, and as wide as the street a stride on.)
        Glow.over(() -> {
            for (int who = 0; who < 2; who++) {
                if (who == 1 && t <= MEETS - 4) break;
                Vec3 root = who == 0 ? from : out;
                int on = who == 0 ? 1 : -1;
                if (gone < 1 && Voxels.on()) for (int i = 0; i < 5; i++) {
                    at(ps, cam, s, root.add(0, 0, on * (-0.12 + 0.12 * i + 0.13 * i * i)));
                    Voxels.mass(c, ps, (0.15f + 0.05f * i + 0.055f * i * i) * (1 - gone), t + i * 3, who == 1);
                    ps.popPose();
                }
                at(ps, cam, s, root);
                float[] of = who == 0 ? PALE : ROSE;
                Glow.halo(c, ps, face, 1.5f + 7 * (who == 0 ? kick : 0.6f * kick2), of[0], of[1], of[2], 0.9f * (1 - gone));
                ps.popPose();
            }
        });
        if (t < MEETS) return;
        float past = t - BREAKS;
        if (past >= 0) for (int side = -1; side <= 1; side += 2) stream(c, ps, cam, s, face, meet, meet.add(way(side).scale(Math.min(60, 3 + past * 3.4))), PART, past, t + side, 1 - gone, side > 0);
        // The two of them, up against each other.
        double lead = (meet.z + 8) / 5;
        float push = shove(t), size = (2.5f + 0.6f * push + (past >= 0 ? 0.8f : 0.012f * (t - MEETS))) * (1 - gone);
        Vec3 w = s.at(meet), axis = s.at(meet.add(0, 0, 1)).subtract(w);
        Vector3f eye = eye(cam, s, meet);
        Glow.over(() -> {
            if (size > 0.1f) {
                at(ps, cam, s, meet.add(0.07 * Math.sin(t * 2.9), 0.07 * Math.sin(t * 3.7), 0));
                Glow.halo(c, ps, face, size * 2f, 0.8f, 0.7f, 1f, 0.45f);
                if (Voxels.on()) {
                    Vec3[] fr = dev.rick.jjk.yuta.TrueLoveBeamProfile.frame(axis);
                    VoxelBeams.clash(c, ps, axis.toVector3f(), fr[0].toVector3f(), fr[1].toVector3f(), "eld", "love", size, (float) Mth.clamp(lead, -1, 1), push, t, eye);
                } else {
                    Glow.sphere(c, ps, size * 0.8f, BLUE[0], BLUE[1], BLUE[2], 0.7f, eye, true);
                    Glow.sphere(c, ps, size * 0.7f, ROSE[0], ROSE[1], ROSE[2], 0.6f, eye, true);
                    Glow.solidCore(c, ps, size * 0.4f, 1, 1, 1, 1, eye);
                }
                Random q = new Random((long) (t / 1.5f) * 13);
                for (int i = 0; i < 9; i++) {
                    Vector3f d = new Vector3f(q.nextFloat() - 0.5f, q.nextFloat() - 0.3f, q.nextFloat() - 0.5f).normalize();
                    float[] of = i % 2 == 0 ? PALE : ROSE;
                    Glow.bolt(c, ps, new Vector3f(d).mul(size * 0.8f), new Vector3f(d).mul(size * (1.5f + 1.5f * q.nextFloat())), 0.05f, of[0], of[1], of[2], 0.9f, q.nextLong());
                }
                ps.popPose();
            }
            // Air, thrown off every shove; and all of it, when it gives and when it goes.
            at(ps, cam, s, meet);
            if (push > 0) Glow.airRing(c, ps, 2 + 9 * (1 - push), 1.2f, 0.9f, 0.88f, 1f, 0.5f * push, 9);
            for (int when : new int[] {BREAKS, DUST - 14}) {
                float b = t - when;
                if (b < 0 || b > 16) continue;
                float grow = 1 - (float) Math.exp(-b / 5), a = 1 - b / 16;
                Glow.sphere(c, ps, 2 + 8 * grow, BLUE[0], BLUE[1], BLUE[2], 0.7f * a, eye, true);
                Glow.sphere(c, ps, 1.5f + 6 * grow, ROSE[0], ROSE[1], ROSE[2], 0.6f * a, eye, true);
                Glow.halo(c, ps, face, 4 + 9 * grow, 1, 0.95f, 1, 0.9f * a);
            }
            ps.popPose();
        });
    }

    /** What is left of the first one: smoke, and she is in it. */
    private static void cloud(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float k = t - BURSTS, a = Math.min(1, k / 5) * (1 - step(t, ROARS - 26, ROARS + 26));
        if (a <= 0.01f) return;
        Random r = new Random(77);
        for (int i = 0; i < 26; i++) {
            double turn = r.nextDouble() * 6.283, d = (1 + 5 * r.nextDouble()) * (1 - Math.exp(-k / 9)), y = 0.6 + 3.2 * r.nextDouble() + 0.02 * k;
            Vec3 w = new Vec3(d * Math.cos(turn), y, 4.6 + d * Math.sin(turn));
            float g = 0.36f + 0.22f * r.nextFloat();
            puff(c, ps, cam, s, face, w, 1.1f + 1.3f * r.nextFloat() + 0.012f * k, g * 1.05f, g, g * 0.94f, 0.62f * a, i, t);
        }
    }

    private static void puff(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, Vec3 where, float size, float r, float g, float b, float a, int seed, float t) {
        double far = s.at(where).distanceTo(cam);
        // (Never a wall in front of the eye.)
        a *= (float) Mth.clamp((far - size) / 3, 0, 1);
        if (a <= 0.01f) return;
        at(ps, cam, s, where);
        Glow.inkBlob(c, ps, face, size, r, g, b, a, seed, t * 0.25f);
        ps.popPose();
    }

    /** Half a street, in the air; it thins from the middle, where they are. */
    private static void haze(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float a = dust(t);
        Random r = new Random(5);
        for (int i = 0; i < 110; i++) {
            double x = -11 + 22 * r.nextDouble(), z = -14 + 50 * r.nextDouble(), y = 0.4 + 7 * r.nextDouble() * r.nextDouble(), drift = 0.012 * (t - DUST) * (0.5 + r.nextDouble());
            float first = Mth.clamp((float) (1.3 - Math.hypot(x, z - 3) / 26 - 0.012 * Math.max(0, t - CLEARS + 20)), 0, 1), g = 0.5f + 0.2f * r.nextFloat(), near = Math.hypot(x, z - 3) < 7 ? 1 - step(t, CLEARS - 10, CLEARS + 22) : 1;
            puff(c, ps, cam, s, face, new Vec3(x + Math.signum(x) * drift, y + 0.3 * drift, z), 1.6f + 2.2f * r.nextFloat(), g * 1.08f, g * 0.95f, g * 0.78f, 0.55f * a * near * (0.4f + 0.6f * first), i, t);
        }
    }

    // ---------------------------------------------------------------- tick by tick

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y + 1, at.z, ModSounds.get(name), volume, pitch);
    }

    private static void lamp(ClientLevel level, Stage s, int x, int y, int z, int bright) {
        BlockState there = SanctumClient.there(level, s, x, y, z);
        if (there.isAir() || there.is(Blocks.LIGHT)) SanctumClient.set(level, s, x, y, z, bright == 0 ? null : Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, bright));
    }

    @Override
    void over() {
        BITS_OUT.clear();
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        if (was < 0 || t < was) BITS_OUT.clear();
        var r = level.getRandom();
        Random q = new Random(t * 91L);
        Vec3 me = SCRIPT.hero(t), him = yuta(t), her = rika(t);
        // A city with nobody in it.
        if (t < DRAWS && t % 50 == 6) ScenePieces.play(level, s, 0, 8, 10, ModSounds.get("real_wind"), 0.10f, 0.5f);
        if (at(was, t, 20)) mod(level, s, her, "rika_voice", 0.5f, 0.75f);
        if (at(was, t, 80)) mod(level, s, me, "ryu_comb", 0.9f, 1f);
        if (at(was, t, 183)) ScenePieces.play(level, s, him.x, 1, him.z, ModSounds.get("miwa_draw"), 0.7f, 1.1f);
        // The first.
        if (at(was, t, DRAWS + 4)) mod(level, s, me, "ryu_granite_charge", 1f, 1f);
        if (at(was, t, FIRES)) {
            mod(level, s, me, "ryu_granite_fire_hard", 1f, 0.95f);
            for (int z = -6; z <= 4; z += 5) lamp(level, s, 0, 3, z, 14);
        }
        if (at(was, t, SHIELD - 8)) mod(level, s, her, "rika_move", 1f, 0.9f);
        if (at(was, t, SHIELD)) mod(level, s, her, "ryu_granite_hit", 1f, 0.8f);
        if (t >= SHIELD && t < BURSTS) {
            if (t % 9 == 0) ScenePieces.play(level, s, 0, 2, 5, ModSounds.get("real_thunder"), 0.35f, 1.6f);
            for (int i = 0; i < 2; i++) fling(new Vec3(3 * (q.nextDouble() - 0.5), 0.2, 4 + 2 * q.nextDouble()), new Vec3((q.nextBoolean() ? 1 : -1) * (0.12 + 0.2 * q.nextDouble()), 0.2 + 0.2 * q.nextDouble(), 0.1 + 0.25 * q.nextDouble()), BITS[q.nextInt(BITS.length)], 0.14f + 0.2f * q.nextFloat(), t, q);
        }
        if (at(was, t, BURSTS)) {
            ScenePieces.play(level, s, 0, 1, 5, ModSounds.get("real_boom"), 1f, 0.7f);
            mod(level, s, her, "ryu_ult_hit", 0.9f, 1.1f);
            for (int side = -1; side <= 1; side += 2) bowl(level, s, side * 3.4, 4.6, 2.1, 1, t);
            for (int i = 0; i < 46; i++) {
                double a = q.nextDouble() * 6.283, v = 0.15 + 0.35 * q.nextDouble();
                fling(new Vec3(2 * Math.cos(a), 0.4, 4.4 + 2 * Math.sin(a)), new Vec3(v * Math.cos(a), 0.25 + 0.4 * q.nextDouble(), v * Math.sin(a)), BITS[q.nextInt(BITS.length)], 0.2f + 0.45f * q.nextFloat(), t, q);
            }
            for (int z = -6; z <= 4; z += 5) lamp(level, s, 0, 3, z, 0);
            for (int z = -3; z <= 13; z++) panes(level, s, z, 0.1, t);
        }
        if (at(was, t, BURSTS + 12)) ScenePieces.play(level, s, 4, 0, 6, ModSounds.get("real_gravel"), 1f, 0.6f);
        if (at(was, t, ROARS + 6)) mod(level, s, her, "rika_voice", 1.3f, 0.7f);
        // Both of them.
        if (at(was, t, CHARGE)) mod(level, s, her, "rika_move", 1f, 1.1f);
        for (int go : new int[] {DASH, SLASH - 5, REAP - 4}) if (at(was, t, go)) {
            mod(level, s, him, "surge_dash", 0.9f, 1.2f);
            ScenePieces.play(level, s, him.x, 0, him.z, ModSounds.get("real_gravel"), 0.7f, 1.3f);
            for (int i = 0; i < 10; i++) fling(him.add(q.nextDouble() - 0.5, 0.1, q.nextDouble() - 0.5), new Vec3(0.12 * (q.nextDouble() - 0.5), 0.1 + 0.15 * q.nextDouble(), 0.1 + 0.2 * q.nextDouble()), BITS[q.nextInt(BITS.length)], 0.08f + 0.14f * q.nextFloat(), t, q);
        }
        for (int met : new int[] {CLASH, OVER}) if (at(was, t, met)) {
            mod(level, s, me, "clash_hit", 1f, met == CLASH ? 1f : 1.15f);
            ScenePieces.play(level, s, 0, 1, -8, ModSounds.get("real_metal_heavy"), 0.6f, 1.5f);
        }
        if (at(was, t, CLASH + 2)) ScenePieces.play(level, s, 0, 1, -8, ModSounds.get("real_slide_stone"), 0.4f, 1.6f);
        for (int cut : new int[] {CUT, BACKCUT, THRUST, SLASH, RISE, REAP}) if (at(was, t, cut - 1)) {
            mod(level, s, me, "resolute_slash", 0.7f, 1.05f + 0.06f * (cut % 4));
            mod(level, s, me, cut % 8 == 0 ? "ryu_dodge" : "ryu_weave", 0.8f, 1.15f);
        }
        for (int hit : STOPPED) if (at(was, t, hit)) {
            mod(level, s, me, hit == BACKHAND ? "kit_hit_heavy" : "kit_hit_light", 1f, 1f + 0.05f * (hit % 3));
            ScenePieces.play(level, s, 0, 1, -7, ModSounds.get(hit == BACKHAND ? "real_slide_stone" : "real_metal"), 0.5f, 1.5f);
        }
        for (int hit : LANDED) if (at(was, t, hit)) {
            mod(level, s, me, hit == UPPER ? "kit_uppercut" : "kit_crush", 1f, 0.95f);
            mod(level, s, me, "kit_hit_heavy", 0.9f, 0.85f);
        }
        for (int down : new int[] {BOOT + 6, UPPER + 7, BUTT + 5}) if (at(was, t, down)) ScenePieces.play(level, s, him.x, 0, him.z, ModSounds.get("real_gravel"), 0.8f, 0.9f);
        for (int arm : new int[] {SWEEP, BACKHAND, HOOK}) if (at(was, t, arm - 2)) mod(level, s, me, "rika_haymaker", 0.9f, arm == HOOK ? 1.15f : 1f);
        if (at(was, t, SWEEP) || at(was, t, HOOK) || at(was, t, SLAM - 6)) mod(level, s, me, "ryu_dodge", 1f, 1f);
        if (at(was, t, SLAM)) {
            ScenePieces.play(level, s, 0, 0, -9, ModSounds.get("real_boom"), 0.8f, 0.9f);
            mod(level, s, new Vec3(0, 0, -9), "ryu_after_slam", 1f, 0.8f);
            bowl(level, s, 0, -9, 2.4, 2, t);
            for (int i = 0; i < 26; i++) {
                double a = q.nextDouble() * 6.283, v = 0.08 + 0.2 * q.nextDouble();
                fling(new Vec3(1.8 * Math.cos(a), 0.3, -9 + 1.8 * Math.sin(a)), new Vec3(v * Math.cos(a), 0.2 + 0.3 * q.nextDouble(), v * Math.sin(a)), BITS[q.nextInt(BITS.length)], 0.18f + 0.35f * q.nextFloat(), t, q);
            }
        }
        if (at(was, t, SLAM + 14)) mod(level, s, her, "rika_move", 0.8f, 0.95f);
        // Back; down; and in.
        if (at(was, t, LEAP)) mod(level, s, me, "ryu_after_dash", 1f, 1f);
        for (int hit : new int[] {LANDS, STAMP, STAMP2}) if (at(was, t, hit)) {
            ScenePieces.play(level, s, 0, 0, BACK, ModSounds.get("real_stone_break"), 1f, 0.5f);
            mod(level, s, me, "ryu_after_slam", hit == LANDS ? 1f : 0.7f, hit == LANDS ? 0.9f : 1.1f);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                double d = Math.hypot(x, z);
                if (d < (hit == LANDS ? 1.6 : hit == STAMP ? 2.4 : 3.3) && q.nextFloat() < 0.7f) SanctumClient.set(level, s, x, -1, (int) BACK + z, (q.nextInt(3) == 0 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.COBBLED_DEEPSLATE).defaultBlockState());
            }
            for (int i = 0; i < 24; i++) {
                double a = r.nextDouble() * 6.283;
                Vec3 p = s.at(1.2 * Math.cos(a), 0.1, BACK + 1.2 * Math.sin(a));
                Puffs.add(level, ParticleTypes.CLOUD, p.x, p.y, p.z, 0.16 * Math.cos(a), 0.03, 0.16 * Math.sin(a));
            }
        }
        if (at(was, t, STAMP2 + 6)) mod(level, s, me, "ryu_ult_start", 1f, 1f);
        if (at(was, t, POWER)) {
            mod(level, s, me, "ryu_invited_full_charge", 1f, 0.7f);
            ScenePieces.play(level, s, 0, 2, BACK, ModSounds.get("real_thunder"), 0.8f, 0.7f);
            for (int z = (int) BACK - 8; z <= BACK + 12; z++) panes(level, s, z, 0, t);
        }
        if (t >= STAMP2 && t < LOOSE) {
            if ((t - STAMP2) % 20 == 0) lamp(level, s, 0, 3, (int) BACK + 2, 8 + Math.min(7, (t - STAMP2) / 18));
            if (Voxels.on()) for (int i = 0; i < 3; i++) {
                double a = r.nextDouble() * 6.283, d = 0.6 + 2.6 * r.nextDouble();
                boolean in = t >= SPHERE;
                Vec3 p = s.at(me.x + d * Math.cos(a) * (in ? 2 : 1), 0.1 + (in ? 3 * r.nextDouble() : 0), me.z + d * Math.sin(a) * (in ? 2 : 1));
                Voxels.loose(p, new Vec3(0, in ? 0.02 : 0.12 + 0.1 * r.nextDouble(), 0), 0.06f + 0.08f * r.nextFloat(), 0xB4E4FF, 0x1450D0, 24, 0, in ? s.at(tip(t).add(0, 0, grown(t))) : null);
            }
        }
        if (at(was, t, SPHERE)) mod(level, s, me, "tlb_charge", 1f, 0.85f);
        if (t >= SPHERE && t < LOOSE - 10 && (t - SPHERE) % 14 == 0) ScenePieces.play(level, s, 0, 1, BACK, ModSounds.get("real_heart"), 0.9f, 0.8f + 0.005f * (t - SPHERE));
        // The last of it.
        if (at(was, t, MEETS - 4)) {
            mod(level, s, him, "true_love_start", 1.1f, 1f);
            mod(level, s, her, "rika_voice", 1.2f, 0.7f);
        }
        for (int hit : new int[] {818, 844, 860}) if (at(was, t, hit)) {
            mod(level, s, meeting(t), "clash_hit", 1f, 0.8f);
            mod(level, s, meeting(t), "tlb_power", 1f, hit == 844 ? 0.8f : 1f);
        }
        if (at(was, t, BREAKS)) {
            mod(level, s, meeting(t), "ryu_ult_hit", 1.3f, 0.7f);
            mod(level, s, meeting(t), "ripple_bomb", 1.2f, 0.5f);
            bowl(level, s, 0, -8, 3.6, 2, t);
            for (int z = -22; z <= 12; z++) panes(level, s, z, 0.1, t);
        }
        if (at(was, t, LOOSE)) {
            mod(level, s, me, "ryu_ult_fire", 1.2f, 1f);
            mod(level, s, me, "ripple_bomb", 1f, 0.6f);
            ScenePieces.play(level, s, 0, 2, BACK, ModSounds.get("real_thunder"), 1f, 0.6f);
            for (int z = -16; z <= 1; z += 4) lamp(level, s, 0, 4, z, 15);
        }
        if (t >= LOOSE && t <= MEETS) for (int n = (t - LOOSE) * 4; n < (t - LOOSE) * 4 + 4 && n < 19; n++) {
            int z = n < 14 ? (int) BACK + 2 + n : 14 - n;
            for (int x = -3; x <= 3; x++) {
                if (Math.abs(x) < 3 || q.nextBoolean()) smash(level, s, x, 0, z, new Vec3(0.2 * Math.signum(x), 0.2, 0.2), 0.4f, t, q);
                if (Math.abs(x) < 2 || q.nextInt(3) == 0) {
                    SanctumClient.set(level, s, x, -1, z, AIR);
                    SanctumClient.set(level, s, x, -2, z, (q.nextInt(4) == 0 ? Blocks.CRYING_OBSIDIAN : q.nextBoolean() ? Blocks.BLACKSTONE : Blocks.COBBLED_DEEPSLATE).defaultBlockState());
                }
            }
            panes(level, s, z, 0.5, t);
        }
        if (at(was, t, MEETS)) {
            mod(level, s, meeting(t), "clash_start", 1f, 0.9f);
            mod(level, s, meeting(t), "ryu_granite_hit", 1.2f, 0.7f);
        }
        if (t >= MEETS && t < DUST) {
            if (t > BREAKS && (t - BREAKS) % 9 == 0) ScenePieces.play(level, s, (t / 9 % 2 * 2 - 1) * 12, 4, -10 + q.nextInt(8), ModSounds.get("real_boom"), 0.9f, 0.5f + 0.3f * q.nextFloat());
            through(level, s, t, q);
            // What their heels do to the road.
            for (int x : new int[] {-1, 0, 2}) SanctumClient.set(level, s, x, -1, (int) Math.round(him.z + 0.4), Blocks.COBBLED_DEEPSLATE.defaultBlockState());
            for (int i = 0; i < 4; i++) {
                double z = -16 + 17 * r.nextDouble(), side = r.nextBoolean() ? 1 : -1;
                Vec3 p = s.at(side * 3, 0.2, z), v = s.at(new Vec3(side, 0, 0.6)).subtract(s.at(Vec3.ZERO));
                Puffs.add(level, ParticleTypes.CLOUD, p.x, p.y, p.z, v.x * 0.3, 0.1, v.z * 0.3);
            }
        }
        if (at(was, t, DUST - 14)) {
            ScenePieces.play(level, s, 0, 1, BACK, ModSounds.get("real_fall"), 0.8f, 0.6f);
            for (int z = -16; z <= 1; z += 4) lamp(level, s, 0, 4, z, 0);
            lamp(level, s, 0, 3, (int) BACK + 2, 0);
        }
        if (t > DUST - 10 && t < CLEARS + 40 && t % 13 == 0) ScenePieces.play(level, s, q.nextInt(20) - 10, 2, 5 + q.nextInt(24), q.nextBoolean() ? ModSounds.get("real_gravel") : ModSounds.get("real_stone_break"), 0.6f, 0.5f + 0.3f * q.nextFloat());
        if (t >= DUST && t < END - 30 && t % 2 == 0) {
            Vec3 p = s.at(-8 + 16 * r.nextDouble(), 0.2 + r.nextDouble(), -10 + 40 * r.nextDouble());
            Puffs.add(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y, p.z, 0.01, 0.02, 0);
            // (And the hair smokes, a little.)
            Vec3 h = s.at(me.add(0, 2.0, 0.35));
            if (t < SECONDS && t % 6 == 0) Puffs.add(level, ParticleTypes.SMOKE, h.x, h.y, h.z, 0, 0.03, 0.01);
        }
        if (at(was, t, 1040)) ScenePieces.play(level, s, him.x, 1, him.z, ModSounds.get("resolute_slash"), 0.3f, 1.4f);
        if (at(was, t, HIPS + 4)) mod(level, s, me, "ryu_sweet", 0.9f, 1f);
        if (at(was, t, SECONDS + 30)) mod(level, s, her, "rika_voice", 0.6f, 0.75f);
    }

    /** Both of them, through the fronts on either side; and what stood on those comes down after. */
    private static void through(ClientLevel level, Stage s, int t, Random q) {
        if (t < BREAKS) return;
        for (int side = -1; side <= 1; side += 2) {
            Vec3 root = meeting(BREAKS), way = way(side);
            double from = 2 + (t - BREAKS) * 3.4;
            for (double d = from; d < from + 3.4 && d < 40; d += 1) {
                Vec3 p = root.add(way.scale(d));
                int cx = (int) Math.round(p.x), cy = (int) Math.round(p.y), cz = (int) Math.round(p.z);
                if (Math.abs(cx) > 22) break;
                for (int z = cz - 3; z <= cz + 3; z++) for (int y = Math.max(-1, cy - 3); y <= cy + 3; y++) {
                    if (Math.hypot(z - p.z, y + 0.5 - p.y) < PART + 0.9 + 0.5 * q.nextDouble()) smash(level, s, cx, y, z, way.scale(0.35).add(side * -0.1, 0.1, 0), 0.10f, t, q);
                }
            }
            // From the front of it, inward: what was over the hole has nothing under it. (A floor or two at a time, the lowest first.)
            int row = t - BREAKS - 7;
            if (row < 0 || row >= 39) continue;
            int x = 10 + row % 13, lap = row / 13;
            double d = x / Math.abs(way.x), z0 = root.z + way.z * d;
            int low = (int) (root.y + way.y * d + 1) + lap * 7;
            for (int z = (int) z0 - 6; z <= z0 + 6; z++) {
                if (Math.abs(z - z0) > 3.4 + 0.9 * lap + 1.4 * q.nextDouble()) continue;
                for (int y = low; y < Math.min(27, low + (lap == 2 ? 16 : 8 + q.nextInt(4))); y++) smash(level, s, side * x, y, z, new Vec3(-side * (0.05 + 0.15 * q.nextDouble()), -0.05, 0), 0.10f, t, q);
            }
            Vec3 p = s.at(side * x, 2 + 8 * q.nextDouble(), z0);
            for (int i = 0; i < 3; i++) Puffs.add(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x + q.nextGaussian(), p.y + q.nextGaussian(), p.z + q.nextGaussian(), 0, 0.01, 0);
            if (t % 3 == 0) Puffs.add(level, ParticleTypes.EXPLOSION, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    // ---------------------------------------------------------------- the shots

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    /** A shaking, {@code by} blocks, that is never the same twice. */
    private static Vec3 shook(Vec3 p, double k, double by) {
        double t = k * 90;
        return p.add(by * Math.sin(t * 1.7), by * Math.sin(t * 2.3 + 1), by * Math.sin(t * 1.9 + 2));
    }

    /** Always from the same side of the street: he is on the right, they are on the left. Far back, and a great deal of sky. */
    @Override
    void shots(SanctumCamera.Cut cut) {
        cut.to(54, 62, k -> cut.f(v(4.2, 0.7 + 0.5 * ease(k), -21 + 1.6 * k), v(-0.8, 5.2 - 1.2 * ease(k), 8)));
        cut.to(74, 36, k -> cut.f(v(2.2 - 0.15 * k, 1.15, -3.9), v(0, 1.45, -8)));
        cut.to(107, 26, k -> cut.f(v(2.1 - 0.15 * k, 1.75, -4.9), v(0.05, 1.7, -8)));
        cut.to(142, 34, k -> cut.f(v(1.3, 2.0, -11.6 + 0.2 * k), v(-0.1, 1.9, 6)));
        cut.to(178, 44, k -> cut.f(v(2.6 - 0.2 * k, 0.75, 4.2), v(-0.1, 2.35 + 0.2 * k, 9.6)));
        cut.to(DRAWS, 72, k -> cut.f(v(9.3, 3.6 - 0.3 * k, 0.6), v(0, 2.2, 0.6)));
        cut.to(FIRES - 2, 36, k -> cut.f(v(2.2 - 0.3 * k, 1.25, -4.4), v(0, 1.55, -8)));
        cut.to(SHIELD + 7, 58, k -> cut.f(v(2.3, 1.5, 12.2 - 0.3 * k), v(-0.2, 1.9, -1)));
        cut.to(BURSTS - 6, 54, k -> cut.f(shook(v(6.4 - 0.5 * k, 1.3, 6.4), k, 0.06), v(0, 1.9, 4.3)));
        cut.to(BURSTS + 26, 62, k -> cut.f(shook(v(7.2 + 0.6 * k, 5.6 + 0.8 * k, -5.2), k, 0.16 * (1 - k)), v(0, 2.1, 5)));
        cut.to(ROARS, 36, k -> cut.f(v(1.9, 1.35, -4.6 + 0.1 * k), v(-0.05, 1.4, -8.2)));
        cut.to(ROARS + 32, 58, k -> cut.f(shook(v(2.8, 0.6, -0.4), k, k > 0.3 ? 0.04 : 0), v(0.1, 2.8 + 0.3 * k, 5.6)));
        cut.to(CHARGE, 30, k -> cut.f(v(1.7 - 0.2 * k, 1.45, -5.0), v(0, 1.5, -8.2)));
        // The run, beside him; onto the arms; what is behind; under; back; out.
        cut.to(DASH, 46, k -> cut.f(v(2.0 - 0.2 * k, 0.8, 5.4), v(0.2, 1.0, 8.5)));
        cut.to(OFF + 1, 58, k -> cut.f(shook(v(5.4 - 0.9 * k, 1.35, -4.4 - 1.5 * k), k, k > 0.36 ? 0.10 * (1.36 - k) : 0), v(-0.2, 1.35, -2.4 - 5.0 * ease(Math.min(1, k * 2.2)))));
        cut.to(BOOT - 1, 54, k -> cut.f(shook(v(3.7 + 0.2 * k, 1.35, -6.7), k, 0.02 + 0.03 * k), v(-0.1, 1.25, -7.7)));
        cut.to(SWEEP - 5, 62, k -> cut.f(shook(v(4.6, 1.2, -5.0 + 0.8 * k), k, 0.12 * (1 - k)), v(-0.2, 1.25, -7.0 + 3.4 * ease(k))));
        cut.to(SLASH - 4, 60, k -> cut.f(shook(v(4.7 - 0.3 * k, 1.15, -7.8), k, k > 0.3 ? 0.06 : 0), v(-0.1, 1.45, -9.3)));
        cut.to(UPPER - 1, 54, k -> cut.f(shook(v(3.8 - 0.2 * k, 1.2, -6.9), k, 0.02 + 0.03 * k), v(-0.1, 1.2, -7.7)));
        cut.to(REAP - 5, 62, k -> cut.f(shook(v(4.6, 0.8, -5.2), k, 0.14 * (1 - k)), v(-0.1, 1.5 + 0.8 * Math.sin(3 * k), -7.0 + 3.2 * ease(k))));
        cut.to(BUTT + 5, 58, k -> cut.f(shook(v(4.5 - 0.3 * k, 1.25, -6.6), k, 0.04), v(-0.1, 1.3, -8.3)));
        cut.to(SLAM + 8, 60, k -> cut.f(shook(v(4.4, 1.3, -4.6), k, k > 0.72 ? 0.14 : 0), v(-0.9, 1.9, -9.6)));
        cut.to(LAUGH + 26, 40, k -> cut.f(v(0.4, 1.75, -5.0), v(-2.5, 1.2 + 0.15 * k, -8.4)));
        cut.to(LEAP - 4, 46, k -> cut.f(v(1.6 + 0.8 * k, 1.3 + 0.3 * k, -11.8 - 1.0 * k), v(-1.6, 1.6, -5)));
        cut.to(LANDS + 8, 62, k -> cut.f(shook(v(5.6, 1.5, -12.6 - 1.6 * k), k, k > 0.7 ? 0.10 : 0), v(-1.8 + 1.8 * k, 1.4 + 2.6 * Math.sin(Math.PI * Math.min(1, k * 1.15)), -9 - 10.5 * k)));
        // Everything there is.
        cut.to(STAMP2 + 6, 54, k -> cut.f(shook(v(2.5, 0.35, -16.9), k, 0.02), v(0, 1.05, BACK)));
        cut.to(POWER - 3, 48, k -> cut.f(shook(v(2.7 - 0.4 * k, 0.7, -16.2), k, 0.02), v(0, 1.5, BACK)));
        cut.to(POWER + 26, 66, k -> cut.f(shook(v(3.2, 7.5 + 1.0 * k, -32 - 1.0 * k), k, 0.05 * (1 - k)), v(-0.5, 5, -8)));
        cut.to(SPHERE + 38, 44, k -> cut.f(v(3.6 - 0.3 * k, 1.3, -18.2), v(0, 1.55, BACK + 0.75)));
        cut.to(SPHERE + 56, 46, k -> cut.f(v(2.9 - 0.2 * k, 0.95, -3.6), v(0.5, 2.1, 2.6)));
        cut.to(LOOSE - 2, 50, k -> cut.f(shook(v(2.1, 1.9, -23.4 + 0.2 * k), k, 0.01 + 0.03 * k), v(-0.2, 1.6, -8)));
        cut.to(LOOSE + 5, 58, k -> cut.f(shook(v(4.0, 1.35, -19.6), k, 0.08), v(0, 1.55, -18.9 + 1.0 * k)));
        // His from the right, theirs from the left; behind the sword; behind the hair; in the middle of it; from up where the birds were.
        cut.to(MEETS + 24, 76, k -> cut.f(shook(v(9.2, 3.4 - 0.5 * k, -8.6), k, k > 0.1 ? 0.07 : 0), v(0, 2.1, -8.6)));
        cut.to(MEETS + 38, 62, k -> cut.f(shook(v(4.0 - 0.3 * k, 1.1, -2.6), k, 0.05), v(0.1, 2.35, 2.6)));
        cut.to(MEETS + 53, 54, k -> cut.f(shook(v(3.3 - 0.3 * k, 1.75, -22.6), k, 0.05), v(0, 1.5, -17.5)));
        cut.to(BREAKS + 5, 66, k -> cut.f(shook(v(7.4, 3.3, -4.4 - 0.6 * k), k, 0.06 + 0.10 * k), v(0, 2.0, -7.6)));
        cut.to(BREAKS + 27, 66, k -> cut.f(shook(v(5 + 1.5 * k, 25 + 2 * k, -31 - 2 * k), k, 0.06), v(0, 1, -6)));
        cut.to(DUST - 2, 66, k -> cut.f(shook(v(7.2, 5.4, 1.6), k, 0.08), v(-10, 5.4, -4)));
        // And?
        cut.to(CLEARS + 44, 52, k -> cut.f(v(3.4 - 0.6 * ease(k), 1.5, -4.6 + 1.0 * ease(k)), v(1.2, 2.55, 4)));
        cut.to(HIPS + 12, 42, k -> cut.f(v(2.0, 0.95, -17.6 - 0.1 * k), v(0, 1.35, BACK - 0.9)));
        cut.to(SECONDS + 32, 30, k -> cut.f(v(1.25 - 0.15 * k, 1.35, -17.7), v(0.02, 1.45, BACK - 0.9)));
        cut.to(SECONDS + 48, 54, k -> cut.f(v(2.4, 1.3, -2.8), v(1.1, 2.6, 4)));
        cut.to(END, 52, k -> cut.f(v(2.2 + 0.7 * ease(k), 2.0 + 4.4 * ease(k), -24.0 - 3.8 * ease(k)), v(0.3, 1.6 + 0.4 * k, -9 + 3 * k)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    List<Line> lines() {
        return List.of(new Line(112, 144, "Now you two look filling.", YOU), new Line(148, 192, "Rika. Stay close to me.", HIS), new Line(BURSTS + 42, ROARS + 2, "Oh, I like her.", YOU),
                new Line(LAUGH + 26, LEAP - 6, "HA! More! Give me more!", YOU), new Line(SPHERE + 6, SPHERE + 48, "Main course. Don't leave any.", YOU), new Line(SECONDS, SECONDS + 32, "...Got room for seconds?", YOU));
    }

    @Override
    Voice voice(int color) {
        return color == HIS ? voiceOf(dev.rick.jjk.firstdeath.Thought.YUTA) : super.voice(color);
    }

    @Override
    float black(float t) {
        return t < 14 ? 1 - t / 14 : t >= LAST ? 1 : 0;
    }
}
