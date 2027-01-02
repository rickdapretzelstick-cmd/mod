package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.fx.Puffs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.firstdeath.Gore;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.client.render.GambleDomainRenderer;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LessonLayer;
import dev.rick.jjk.core.domain.structure.DomainFormation;
import dev.rick.jjk.firstdeath.Staging;
import dev.rick.jjk.hakari.IdleDeathGamble;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.registry.ModBlocks;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Stage;
import dev.rick.jjk.sanctum.TheFever;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static dev.rick.jjk.sanctum.TheFever.*;

/** What moves in "The Fever": three containers with a man through them; a door; lightning, and where it goes; the parlour; the sea, and what is done to it. */
final class TheFeverScene extends Scene {
    private static final float[] VOLT = {0.45f, 0.78f, 1f}, WHITE = {1, 1, 1}, JADE = {0.36f, 1f, 0.66f}, JADE_LIGHT = {0.8f, 1f, 0.9f}, COIN = {1f, 0.8f, 0.25f}, GASES = {0.74f, 0.86f, 0.22f}, MIST = {0.93f, 0.95f, 0.97f};
    private static final int KASHIMO = 0xFF9ADCFF;
    private static final BlockState RED = Blocks.CONCRETE.pick(DyeColor.RED).defaultBlockState(), BLUE = Blocks.CONCRETE.pick(DyeColor.BLUE).defaultBlockState(), ORANGE = Blocks.CONCRETE.pick(DyeColor.ORANGE).defaultBlockState(),
            GREY = Blocks.CONCRETE.pick(DyeColor.GRAY).defaultBlockState(), IRON = Blocks.IRON_BLOCK.defaultBlockState(), DARK = Blocks.CONCRETE.pick(DyeColor.BLACK).defaultBlockState(), GOLD = Blocks.GOLD_BLOCK.defaultBlockState(),
            AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState();
    /** The walls he goes through: where they are, what they are made of, and when (about). */
    private static final Object[][] WALLS = {{8, RED}, {10, RED}, {12, BLUE}, {14, BLUE}, {16, ORANGE}, {18, ORANGE}};
    private static final int SEA = -3, NUMBER = 7;
    private static final Vec3 PANDA = new Vec3(-5.7, 0, 6);
    // (After what it is made with.)
    static final Scene IT = new TheFeverScene();
    private int carved = -1;
    /** What stood where his room is just now. */
    private final Map<BlockPos, BlockState> cleared = new LinkedHashMap<>();

    private TheFeverScene() {}

    private static int through(int x) {
        return STRIKES + 7 + (x - 8);
    }

    // ---------------------------------------------------------------- them

    private static float ramp(float t, float from, float over) {
        float k = Mth.clamp((t - from) / over, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** Whether the song is on: while it is, nothing stays broken. */
    private static boolean hot(float t) {
        return t >= JACKPOT && t < STOPS || t >= ALIGNS && t < BLAST;
    }

    @Override
    LessonLayer.Marks marks(float t) {
        float hurt = t < STOPS ? 0.15f : t < ALIGNS ? 0.2f + 0.8f * ramp(t, SNAPS, 6) : t < BLAST ? 0 : 1;
        float mend = 0;
        // (Where he mends, it lights up, and goes out.)
        for (int at : new int[] {ELBOW + 2, DOOR + 6, HEALS, GROWS + 8, ALIGNS, UP - 18}) if (t >= at) mend = Math.max(mend, 1 - (t - at) / 20);
        return new LessonLayer.Marks(hurt, Math.max(0, mend), false);
    }

    @Override
    float arm(float t) {
        if (t >= TORN && t < GROWS) return Math.min(t - TORN + 1, Staging.REGROW - 2);
        if (t >= GROWS && t < GROWS + 40) return Staging.REGROW + t - GROWS;
        return t >= BLAST ? Math.min(t - BLAST + 1, Staging.REGROW - 2) : -1;
    }

    /** How much of a hole there is: at once, and it closes from {@code from} on, in {@code over} ticks. */
    private static float open(float t, float at, float from, float over) {
        return t < at ? 0 : 1 - ramp(t, from, over);
    }

    @Override
    Gore.Wounds wounds(float t) {
        if (t < DOOR || t >= UP && t < BLAST) return null;
        if (t >= BLAST) return new Gore.Wounds(1, 0.55f, 0.75f, 0, 0);
        float mend = 0;
        for (int at : new int[] {DOOR + 13, HEALS, GROWS, ALIGNS}) if (t >= at) mend = Math.max(mend, Mth.clamp((t - at) / 3, 0, 1) * (1 - ramp(t, at + 14, 14)));
        return new Gore.Wounds(open(t, TORN, GROWS + 2, 26), open(t, SNAPS, ALIGNS + 1, 22), open(t, DOOR, DOOR + 13, 13), open(t, BOLT + 6, HEALS, 16), mend);
    }

    @Override
    Vec3 torn() {
        return new Vec3(0.8, 0.3, -1.6);
    }

    @Override
    ItemStack holding(float t) {
        return ItemStack.EMPTY;
    }

    @Override
    List<Person> people() {
        return List.of(new Person("kashimo", false, TheFever::foe, TheFever::foeYaw, FOES, t -> ItemStack.EMPTY),
                new Person("minecraft:panda", false, t -> PANDA, t -> -90f, List.of(), t -> ItemStack.EMPTY));
    }

    /** The last of the light, and it goes. */
    @Override
    long hour(float t) {
        return 12900;
    }

    @Override
    Sky sky(float t) {
        if (t >= GATHERS && t < TORN + 8) return new Sky(0x4A5878, 0x141A30, 0xA8C0F0, 0.55f);
        return new Sky(0xF09058, 0x36386E, 0xFFD0A8, 0.62f);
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
        staff(c, ps, cam, level, s, t);
        for (Object[] w : WALLS) if (t >= through((int) w[0])) wreck(c, ps, cam, level, s, (int) w[0], (BlockState) w[1], t - through((int) w[0]));
        if (t >= DOOR - 14 && t < GATHERS) door(c, ps, cam, level, s, t);
        parlour(c, ps, cam, level, s, face, t, SIGN + 2, JACKPOT + 16);
        parlour(c, ps, cam, level, s, face, t, EXPANDS - 4, ALIGNS + 18);
        if (hot(t)) heat(c, ps, cam, s, face, t);
        Hush.sea = t >= SPLASH && t < BLAST;
        if (t >= RUNS - 10) sea(c, ps, cam, s, t);
        blood(c, ps, cam, level, s, t);
        if (t >= SNAPS && t < ALIGNS) wound(c, ps, cam, s, face, t);
        if (t >= GATHERS + 6 && t < TORN + 4) gathered(c, ps, cam, s, face, t);
        if (t >= GAS && t < UP + 30) gas(c, ps, cam, s, face, t);
        if (t >= GRIPS + 4 && t < BLAST) boil(c, ps, cam, s, face, t);
        if (t >= BLAST) steam(c, ps, cam, s, face, t);
    }

    /** One box of {@code state}, {@code w} by {@code h} by {@code d}, about the pose's origin. */
    private static void slab(SubmitNodeCollector c, PoseStack ps, ClientLevel level, BlockPos lit, BlockState state, double x, double y, double z, double w, double h, double d) {
        MovingBlockRenderState m = new MovingBlockRenderState();
        m.randomSeedPos = BlockPos.ZERO;
        m.blockPos = lit;
        m.blockState = state;
        m.biome = level.getBiome(lit);
        m.cardinalLighting = level.cardinalLighting();
        m.lightEngine = level.getLightEngine();
        ps.pushPose();
        ps.translate(x - w / 2, y - h / 2, z - d / 2);
        ps.scale((float) w, (float) h, (float) d);
        c.submitMovingBlock(ps, m, 0);
        ps.popPose();
    }

    /** His staff: in his hand, until he hasn't got it. */
    private static void staff(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t >= WALL + 60) return;
        BlockPos lit = BlockPos.containing(s.at(0, 2, 6));
        ps.pushPose();
        if (t < STRIKES) {
            LivingEntity k = SanctumClient.actor(0);
            Matrix4f m = k == null ? null : HandPos.handWorld(k, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false), true);
            if (m == null) {
                ps.popPose();
                return;
            }
            ps.translate(-cam.x, -cam.y, -cam.z);
            ps.mulPose(m);
            ps.translate(0, 1.6, -5);
            ps.scale(16, 16, 16);
        } else {
            // It goes up, turning over and over, and comes down by itself; and rolls.
            float k = t - STRIKES, lands = 30, n = Math.min(k, lands), after = Mth.clamp((k - lands) / 14, 0, 1);
            Vec3 w = s.at(0.2 + 0.05 * n + 0.6 * after, Math.max(0.08, 1.9 + 0.42 * n - 0.0162 * n * n) + 0.3 * Math.sin(Math.PI * after) * (1 - after), 6.8 + 0.07 * n + 0.5 * after);
            ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
            ps.rotate(new Quaternionf().rotationY(0.8f + 0.1f * n + 0.4f * after).rotateX(k < lands ? 0.62f * n * 1.013f : 0));
        }
        slab(c, ps, level, lit, RED, 0, 0, 0, 0.075, 0.075, 2.3);
        for (int i = -1; i <= 1; i += 2) {
            slab(c, ps, level, lit, GOLD, 0, 0, i * 1.15, 0.12, 0.12, 0.3);
            slab(c, ps, level, lit, GOLD, 0, 0, i * 0.82, 0.1, 0.1, 0.06);
        }
        ps.popPose();
    }

    /** One wall of a container, on its way out of the way: torn sheets of it. */
    private static void wreck(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, int x0, BlockState state, float k) {
        Random r = new Random(x0 * 7L);
        for (int i = 0; i < 22; i++) {
            double y = 0.2 + 2.2 * r.nextDouble(), z = 4.9 + 3.2 * r.nextDouble(), vx = 0.05 + 0.3 * r.nextDouble(), vy = 0.05 + 0.12 * r.nextDouble(), vz = (z - 6.5) * 0.05;
            double lands = (vy + Math.sqrt(vy * vy + 4 * 0.02 * y)) / 0.04, n = Math.min(k, lands), after = Mth.clamp((k - lands) / 10, 0, 1);
            double gone = n + 4 * after * (2 - after), px = x0 + 0.5 + vx * gone, stop = x0 == 18 ? 23 : x0 % 4 == 0 ? x0 + 1.9 : x0 + 2.6;
            float turn = (float) (gone * (0.1 + 0.25 * r.nextDouble()));
            Vec3 p = new Vec3(Math.min(px, stop), Math.max(0.06, y + vy * n - 0.02 * n * n), z + vz * gone);
            at(ps, cam, s, p);
            ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw()) + turn * 0.6f + i).rotateX((float) (after > 0 ? Mth.lerp(after, turn % Math.PI, Math.PI / 2) : turn)));
            slab(c, ps, level, BlockPos.containing(s.at(x0 - (x0 % 4 == 0 ? 1 : -1), 1, 6)), state, 0, 0, 0, 0.3 + 0.7 * r.nextDouble(), 0.25 + 0.6 * r.nextDouble(), 0.06);
            ps.popPose();
        }
    }

    /** The door of the red one: on it, off it, round, and in two. */
    private static void door(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        BlockPos lit = BlockPos.containing(s.at(6, 2, -5));
        float off = DOOR - 7;
        for (int half = 0; half < 2; half++) {
            float side = half == 0 ? -1 : 1;
            Vec3 at;
            Quaternionf turn;
            if (t < off) {
                at = new Vec3(8.0, 1.35, -4.5);
                turn = new Quaternionf().rotationY((float) Math.PI / 2);
            } else if (t < DOOR) {
                // Off the end of the box and round his far side, edge first, into a head.
                float k = (t - off) / 7, e = k * k * (3 - 2 * k);
                double a = Mth.lerp(e, -0.35, 2.55), d = Mth.lerp(Math.min(1, k * 3), 1.7, 1.55);
                at = new Vec3(6.4 + d * Math.cos(a), 1.35 + 0.25 * e, -4.9 - d * Math.sin(a) * 0.95);
                turn = new Quaternionf().rotationY((float) (Math.PI / 2 + a * 0.9 + 0.35)).rotateX(-0.25f * e);
            } else {
                float k = t - DOOR, lands = 17, n = Math.min(k, lands), after = Mth.clamp((k - lands) / 8, 0, 1);
                at = new Vec3(5.6 - (0.09 + 0.05 * half) * n - 0.4 * after, Math.max(0.08, 1.6 + (0.10 + 0.05 * half) * n - 0.0125 * n * n), -7.1 - (0.07 + 0.05 * half) * n - 0.4 * after);
                at = new Vec3(Math.max(at.x, 5.25 - 0.4 * half), at.y, at.z);
                turn = new Quaternionf().rotationY(2.4f + side * 0.16f * n).rotateX(after > 0 || k >= lands ? Mth.lerp(after, 0.23f * lands, (float) Math.PI * 1.5f) : 0.23f * n);
            }
            at(ps, cam, s, at);
            ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())).mul(turn));
            // (It bends where his head was, and that is where it comes apart.)
            double y = side * 0.65;
            slab(c, ps, level, lit, RED, 0, y, 0, 1.3, 1.3, 0.09);
            for (int i = -2; i <= 2; i++) slab(c, ps, level, lit, RED, i * 0.26, y, 0.06, 0.1, 1.24, 0.07);
            slab(c, ps, level, lit, IRON, 0.4, y, 0.12, 0.06, 1.3, 0.06);
            slab(c, ps, level, lit, IRON, -0.4, y, 0.12, 0.06, 1.3, 0.06);
            ps.popPose();
        }
    }

    /** What comes off him while the song is on. */
    private static void heat(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float since = t < STOPS ? t - JACKPOT : t - ALIGNS, big = 1 + 1.6f * Mth.clamp(1 - (since - 6) / 30, 0, 1), a = Mth.clamp(since / 6, 0, 1);
        if (t < STOPS) a *= Mth.clamp((STOPS - t) / 5, 0, 1);
        if (t >= UNDER - 10 && t < UP) a *= 0.7f;
        float beat = 1 + 0.12f * Mth.sin(t * 0.628f);
        Vec3 me = SCRIPT.hero(t);
        at(ps, cam, s, me.add(0, 1, 0));
        Glow.halo(c, ps, face, 1.7f * big * beat, JADE[0], JADE[1], JADE[2], 0.30f * a);
        ps.popPose();
        Random r = new Random(8);
        for (int i = 0; i < 34; i++) {
            float q = (t * (0.03f + 0.02f * r.nextFloat()) + r.nextFloat()) % 1;
            double turn = r.nextDouble() * 6.283 + q * 2, d = (0.35 + 0.35 * r.nextDouble()) * (1 + 0.3 * (big - 1));
            float h = (0.10f + 0.16f * r.nextFloat()) * big * (1 - q);
            boolean gold = i % 5 == 0;
            at(ps, cam, s, me.add(d * Math.cos(turn), 0.05 + 2.3 * q * (0.7 + 0.3 * big), d * Math.sin(turn)));
            Glow.halo(c, ps, face, h, gold ? COIN[0] : JADE[0], gold ? COIN[1] : JADE[1], gold ? COIN[2] : JADE[2], 0.75f * a * (1 - q));
            ps.popPose();
        }
        at(ps, cam, s, me.add(0, t >= SPLASH && t < UP ? 0.95 : 0.03, 0));
        float ring = (t % 10) / 10;
        if (t < UNDER || t > HITS) Glow.ring(c, ps, 0.5f + 1.3f * ring * big, 0.10f, JADE[0], JADE[1], JADE[2], 0.6f * a * (1 - ring));
        ps.popPose();
    }

    /** Where his side was: only light in it, his and the other one's, and bits of it going. */
    private static void wound(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        var me = Minecraft.getInstance().player;
        Vec3[] bones = me == null ? null : HandPos.bones(me, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        if (bones == null) return;
        Vec3 hip = bones[dev.rick.jjk.client.anim.rig.Bone.LEFT_THIGH.ordinal()].add(0, 0.16, 0);
        float k = t - SNAPS, heal = t < ALIGNS - 4 ? 1 : 0, flicker = 0.75f + 0.25f * Mth.sin(t * 2.1f);
        ps.pushPose();
        ps.translate(hip.x - cam.x, hip.y - cam.y, hip.z - cam.z);
        Glow.over(() -> {
            Glow.halo(c, ps, face, 0.30f + 1.8f * Math.max(0, 1 - k / 7), VOLT[0], VOLT[1], VOLT[2], (k < 7 ? 0.85f : 0.16f) * flicker * heal);
            if (k < 6) Glow.halo(c, ps, face, 0.9f * (1 - k / 6), 1, 1, 1, 0.9f * flicker);
        });
        Random r = new Random((long) (t / 2) * 31);
        for (int i = 0; i < 2; i++) Glow.bolt(c, ps, new Vector3f(), new Vector3f(r.nextFloat() - 0.5f, r.nextFloat() - 0.4f, r.nextFloat() - 0.5f).mul(0.9f), 0.025f, VOLT[0], VOLT[1], VOLT[2], 0.8f * heal, r.nextLong());
        ps.popPose();
        Random q = new Random(5);
        for (int i = 0; i < 40; i++) {
            float life = 16 + 22 * q.nextFloat(), u = k / life;
            Vec3 v = new Vec3(q.nextDouble() - 0.5, 0.3 * q.nextDouble(), q.nextDouble() - 0.5).scale(0.16);
            if (u >= 1) continue;
            Vec3 w = s.at(SCRIPT.hero(SNAPS)).add(s.at(new Vec3(0.2, 0.85, 0)).subtract(s.at(Vec3.ZERO))).add(v.x * k, v.y * k - 0.0035 * k * k, v.z * k);
            ps.pushPose();
            ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
            Glow.halo(c, ps, face, 0.07f * (1 - u), i % 3 == 0 ? 1 : VOLT[0], i % 3 == 0 ? 1 : VOLT[1], 1, 1 - u);
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- what comes out of him

    /** One lot of it: when, out of where, which way, how much and how hard; it spreads; what it is lying on; until when. */
    private record Spill(float at, Vec3 from, Vec3 way, int n, double hard, double wide, double floor, float until, boolean bits) {}

    private static final List<Spill> SPILLS = spills();

    private static List<Spill> spills() {
        List<Spill> out = new ArrayList<>();
        // (He faces +z then: his left is +x.)
        out.add(new Spill(DOOR, v(6.1, 1.75, -6.5), v(-0.4, 0.25, -0.7), 70, 0.17, 0.13, 0, GATHERS, false));
        out.add(new Spill(BOLT + 6, v(6.4, 1.75, -6.4), v(0, 0.4, -0.8), 34, 0.13, 0.12, 0, GATHERS + 20, false));
        Vec3 shoulder = v(-0.5, 1.3, -4), side = v(-0.65, 0.95, -4.4);
        out.add(new Spill(TORN, shoulder, v(0.35, 0.3, -1), 150, 0.24, 0.22, 0, RUNS, true));
        out.add(new Spill(TORN, shoulder, v(0.9, 0.5, -0.1), 60, 0.14, 0.20, 0, RUNS, true));
        // (It comes in beats, and there is less of it each time.)
        for (int i = 0; i < 6; i++) out.add(new Spill(TORN + 8 + i * 6, SCRIPT.hero(TORN + 8 + i * 6).add(0.3, 1.3, 0), v(0.9, 0.5 - 0.05 * i, 0.3), 16 - i, 0.10, 0.05, 0, RUNS, false));
        out.add(new Spill(SNAPS, side, v(0.9, 0.35, 0.25), 130, 0.18, 0.20, 0, RUNS + 20, true));
        out.add(new Spill(SNAPS, side, v(0.3, 0.3, -1), 60, 0.16, 0.18, 0, RUNS + 20, true));
        for (int i = 0; i < 17; i++) out.add(new Spill(SNAPS + 8 + i * 9, SCRIPT.hero(SNAPS + 8 + i * 9).add(0.2, i < 1 ? 0.9 : 0.5, 0.05), v(0.7, 0.15, 0.3), 9, 0.045, 0.05, 0, RUNS + 20, false));
        // The last: into the water, and out of him all the way to it.
        for (int i = 0; i < 15; i++) {
            Vec3 h = SCRIPT.hero(QUIET + 6 + i * 6);
            out.add(new Spill(QUIET + 6 + i * 6, h.add(-0.35, 1.35, 0), v(-0.6, 0.1, -0.1), 8, 0.04, 0.05, SEA + 0.985, QUIET + 40 + i * 6, false));
        }
        return out;
    }

    private static final int[] REDS = {0x8E0F0C, 0x6E0A0A, 0xA81812, 0x540606};

    private void blood(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t < DOOR || t >= RUNS + 20 && t < QUIET) return;
        float lit = 0.62f + (t >= GATHERS && t < TORN + 8 ? -0.1f : 0);
        ps.pushPose();
        Vec3 o = s.at(Vec3.ZERO);
        ps.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        c.submitCustomGeometry(ps, Glow.SOLID, (p, b) -> {
            int id = 0;
            for (Spill l : SPILLS) {
                id++;
                float k = t - l.at;
                if (k < 0 || t >= l.until) continue;
                Random r = new Random(id * 77L);
                Vec3 way = l.way.normalize();
                float fade = Mth.clamp((l.until - t) / 10, 0, 1);
                for (int i = 0; i < l.n; i++) {
                    double go = l.hard * (0.25 + 0.95 * r.nextDouble());
                    double vx = way.x * go + l.wide * (r.nextDouble() - 0.5), vy = way.y * go + l.wide * (r.nextDouble() - 0.35), vz = way.z * go + l.wide * (r.nextDouble() - 0.5);
                    double h = l.from.y - l.floor, g = 0.026, land = (vy + Math.sqrt(vy * vy + 2 * g * h)) / g;
                    int kind = l.bits && i % 7 == 0 ? 1 : l.bits && i % 11 == 1 ? 2 : 0;
                    int col = kind == 2 ? 0xE8DCC4 : kind == 1 ? 0xA83A30 : REDS[r.nextInt(4)];
                    double size = (kind == 0 ? 0.010 + 0.018 * r.nextDouble() * r.nextDouble() : 0.018 + 0.018 * r.nextDouble()), turn = r.nextDouble() * 6, blot = 0.05 + 0.17 * r.nextDouble() * r.nextDouble();
                    if (k < land) {
                        double x = l.from.x + vx * k, y = l.from.y + vy * k - g * k * k / 2, z = l.from.z + vz * k;
                        // (Long the way it is going, as drops are.)
                        box(p, b, x, y, z, size, size * (kind == 0 ? 1 + 5 * Math.abs(vy - g * k) : 1), size, col, lit);
                        continue;
                    }
                    double x = l.from.x + vx * land, z = l.from.z + vz * land, y = l.floor + 0.008 + 0.00006 * ((id * 13 + i) % 150);
                    if (kind != 0) box(p, b, x, y + size, z, size, size, size, col, lit * 0.9f);
                    // A blot of it, in squares.
                    double grown = blot * Math.min(1, 0.5 + (k - land) / 8) * fade, q = 1 / 16.0;
                    int n = (int) Math.ceil(grown / q);
                    for (int u = -n; u <= n; u++) for (int w = -n; w <= n; w++) {
                        if (Math.hypot(u, w) * q > grown * (0.75 + 0.5 * hash(u + i * 31, w + id * 17))) continue;
                        flat(p, b, (Math.floor(x / q) + u) * q, y, (Math.floor(z / q) + w) * q, q, tint(REDS[(i + u + w & 1) + 1], lit * 0.8f));
                    }
                }
            }
            if (t < QUIET) {
                pool(p, b, v(-0.35, 0, -4.4), 0.95 * ramp(t, TORN + 4, 40), lit, 3);
                pool(p, b, SCRIPT.hero(KNEES + 20).add(0.35, 0, 0.1), 1.9 * ramp(t, SNAPS + 12, 130), lit, 9);
            }
        });
        ps.popPose();
    }

    /** What has run together under him. */
    private static void pool(PoseStack.Pose p, VertexConsumer b, Vec3 at, double wide, float lit, int seed) {
        double q = 1 / 16.0;
        int n = (int) Math.ceil(1.4 * wide / q);
        for (int u = -n; u <= n; u++) for (int w = -n; w <= n; w++) {
            double turn = Math.atan2(w, u), d = Math.hypot(u, w) * q;
            double edge = wide * (0.78 + 0.16 * Math.sin(turn * 3 + seed) + 0.12 * Math.sin(turn * 7 + seed * 2) + 0.08 * hash(u + seed, w));
            if (d > edge) continue;
            boolean shine = Math.sin(u * 0.33 + w * 0.21 + seed) + 0.7 * hash(u / 3, w / 2 + seed) > 1.32;
            flat(p, b, (Math.floor(at.x / q) + u) * q, 0.018, (Math.floor(at.z / q) + w) * q, q, tint(shine ? 0xC8504A : d > edge - 0.10 ? 0x5A0808 : 0x7C0C0A, lit * 0.95f));
        }
    }

    private static float hash(int a, int b) {
        int h = a * 0x9E3779B1 + b * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }

    private static int tint(int c, float k) {
        return 0xFF000000 | Math.min(255, (int) ((c >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((c >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((c & 255) * k));
    }

    private static void flat(PoseStack.Pose p, VertexConsumer b, double x, double y, double z, double w, int col) {
        both(p, b, new float[][] {{(float) x, (float) y, (float) z}, {(float) (x + w), (float) y, (float) z}, {(float) (x + w), (float) y, (float) (z + w)}, {(float) x, (float) y, (float) (z + w)}}, col);
    }

    private static void box(PoseStack.Pose p, VertexConsumer b, double x, double y, double z, double w, double h, double d, int c, float lit) {
        float x0 = (float) (x - w), x1 = (float) (x + w), y0 = (float) (y - h), y1 = (float) (y + h), z0 = (float) (z - d), z1 = (float) (z + d);
        both(p, b, new float[][] {{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}}, tint(c, lit * 1.15f));
        both(p, b, new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}}, tint(c, lit * 0.6f));
        both(p, b, new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}}, tint(c, lit * 0.9f));
        both(p, b, new float[][] {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}}, tint(c, lit * 0.9f));
        both(p, b, new float[][] {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}}, tint(c, lit * 0.78f));
        both(p, b, new float[][] {{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}}, tint(c, lit * 0.78f));
    }

    private static double wave(double x, double z, float t) {
        return Math.sin(x * 0.9 + t * 0.09) * Math.cos(z * 0.7 - t * 0.06) + 0.6 * Math.sin(x * 0.35 - z * 0.5 + t * 0.05);
    }

    private static float lift(double x, double z, float t) {
        return (float) (SEA + 0.945 + 0.03 * wave(x, z, t));
    }

    /** The harbour, over the black of what is really there: small waves in squares, the last of the sun along them; what has been done to it goes round out over it; and red, at the end. */
    private void sea(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        ps.pushPose();
        Vec3 o = s.at(Vec3.ZERO);
        ps.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        Vec3 me = SCRIPT.hero(t);
        c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> {
            double q = 0.5;
            for (double x = -24; x < 25; x += q) for (double z = 20.5; z < 47; z += q) {
                double mx = x + q / 2, mz = z + q / 2, d = Math.hypot(mx + 0.5, mz - 26.6);
                if (carved > 0 && d < carved + 0.3) continue;
                double w = wave(mx, mz, t);
                float foam = 0;
                for (int from : new int[] {SPLASH, BLAST, UP + 3}) {
                    double k = t - from, far = from == UP + 3 ? Math.hypot(mx - 6.5, mz - 25.9) : d;
                    if (k > 0 && k < 60) foam = Math.max(foam, (float) (Math.max(0, 1 - Math.abs(far - 0.35 * k - 0.6) / 0.8) * (1 - k / 60)));
                }
                if (carved > 0) foam = Math.max(foam, (float) Math.max(0, 1 - (d - carved) / 1.6));
                int col = mixed(0x0C3440, 0x2A6A74, (float) Mth.clamp(0.42 + 0.26 * w + 0.12 * (hash((int) (mx * 2), (int) (mz * 2)) - 0.5), 0, 1));
                if (w > 1.05 && hash((int) (mx * 2) + (int) (t / 9), (int) (mz * 2)) > 0.84) col = mixed(col, 0xF0A070, 0.22f);
                if (t >= SHORTED && t < UNDER) col = mixed(col, 0x9CB83C, 0.55f * ramp(t, GAS, 20) * (float) Mth.clamp(1.3 - d / 7, 0, 1));
                if (t >= QUIET) col = mixed(col, 0x6E1410, 0.8f * (float) Mth.clamp(1.25 - Math.hypot(mx - me.x, mz - me.z - 0.5) / 1.7 + 0.3 * (hash((int) (mx * 2), (int) (mz * 2) + 5) - 0.5), 0, 1));
                col = mixed(col, 0xE8F2F4, 0.85f * foam);
                                both(p, b, new float[][] {{(float) x, lift(x, z, t), (float) z}, {(float) (x + q), lift(x + q, z, t), (float) z}, {(float) (x + q), lift(x + q, z + q, t), (float) (z + q)}, {(float) x, lift(x, z + q, t), (float) (z + q)}}, 0xFF000000 | col);
            }
        });
        ps.popPose();
    }

    /** All of it, over his head, and then between his hands. */
    private static void gathered(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float in = ramp(t, GATHERS + 6, 24);
        Vec3 up = foe(t).add(0, 2.75, 0), front = foe(t).add(0, 1.35, -0.75);
        Vec3 where = up.lerp(front, ramp(t, TORN - 6, 5));
        at(ps, cam, s, where);
        Glow.over(() -> {
            Glow.halo(c, ps, face, 1.7f * in, VOLT[0], VOLT[1], VOLT[2], 0.75f);
            Glow.halo(c, ps, face, 0.55f * in * (1 + 0.15f * Mth.sin(t * 2.4f)), 1, 1, 1, 1);
        });
        Random r = new Random((long) (t / 1.5f) * 17);
        for (int i = 0; i < 6; i++) Glow.bolt(c, ps, new Vector3f(), new Vector3f(r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() - 0.5f).normalize().mul(0.7f + 1.6f * r.nextFloat() * in), 0.04f, VOLT[0], VOLT[1], VOLT[2], 0.9f, r.nextLong());
        ps.popPose();
    }

    // ---------------------------------------------------------------- the parlour

    /** Which number a counter shows; {@code out[1]}: whether it has stopped. */
    private static int reel(int i, float t, boolean second) {
        int[] stops = second ? new int[] {FIRST, SECOND, ALIGNS} : new int[] {SIGN + 14, SIGN + 19, JACKPOT};
        if (t >= stops[i]) return NUMBER;
        float slow = second && i == 2 ? Mth.clamp((t - SECOND) / (ALIGNS - SECOND), 0, 1) : 0;
        // (The last one takes its time over it: six, and it all but stops there.)
        float turned = second && i == 2 && t > SECOND ? 14.99f * (1 - (1 - slow) * (1 - slow)) : (t - SIGN) * 0.6f + i * 2;
        return 1 + Math.floorMod((int) turned + (second && i == 2 ? 6 : 0), NUMBER);
    }

    private static final int WIDE = 14, FORMS = 11;

    /** His domain (the kit's own), as far as anything here needs to know it. */
    private static ClientState.Domain domain(Stage s, float t) {
        ClientState.Domain d = new ClientState.Domain();
        d.id = -7420;
        d.definition = IdleDeathGamble.ID;
        d.center = s.at(SCRIPT.hero(t).add(0, 0.5, 0));
        d.radius = WIDE - 1;
        d.thickness = 1;
        return d;
    }

    /** Idle Death Gamble, over everything, for as long as it takes: its own blocks ({@link #room}), counters, train. */
    private static void parlour(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, Quaternionf face, float t, int from, int to) {
        if (t < from + FORMS || t >= to) return;
        boolean second = from > STOPS;
        int won = second ? ALIGNS : JACKPOT;
        ClientState.Domain d = domain(s, t);
        ps.pushPose();
        ps.translate(d.center.x - cam.x, d.center.y - cam.y, d.center.z - cam.z);
        if (t < won + OPENS) {
            int[] stops = second ? new int[] {FIRST, SECOND, ALIGNS} : new int[] {SIGN + 14, SIGN + 19, JACKPOT}, digits = new int[3];
            boolean[] spins = new boolean[3];
            for (int i = 0; i < 3; i++) {
                digits[i] = reel(i, t, second);
                spins[i] = t < stops[i];
            }
            Vec3 behind = s.at(second ? v(0, 0, -1) : v(-1, 0, 0)).subtract(s.at(Vec3.ZERO));
            GambleDomainRenderer.scene(c, ps, cam, face, level, d, behind, digits, spins, t >= won, t);
        } else {
            // It goes out from him, and off over the yard.
            float out = ramp(t, won + OPENS, to - won - OPENS);
            Glow.sphere(c, ps, WIDE + 20 * out, JADE_LIGHT[0], JADE_LIGHT[1], JADE_LIGHT[2], 0.5f * (1 - out), cam.subtract(d.center).toVector3f(), true);
        }
        ps.popPose();
    }

    private static int mixed(int a, int b, float k) {
        int out = 0;
        for (int i = 0; i < 24; i += 8) out |= Math.round(Mth.lerp(k, a >> i & 255, b >> i & 255)) << i;
        return out;
    }

    private static void both(PoseStack.Pose p, VertexConsumer b, float[][] q, int color) {
        for (int i = 0; i < 8; i++) {
            float[] v = q[i < 4 ? i : 7 - i];
            b.addVertex(p, v[0], v[1], v[2]).setColor(color);
        }
    }

    // ---------------------------------------------------------------- the water

    /** Off the water, low and heavy; round his head; and what there is of it under, going clear. */
    private static void gas(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        Random r = new Random(21);
        float in = ramp(t, GAS, 26), out = 1 - ramp(t, UP - 4, 30);
        for (int i = 0; i < 90; i++) {
            float from = 30 * r.nextFloat(), k = t - GAS - from, size = 0.5f + 0.9f * r.nextFloat(), ph = r.nextFloat() * 6.28f;
            double turn = r.nextDouble() * 6.283, d = 5.2 * Math.sqrt(r.nextDouble());
            if (k <= 0) continue;
            float rise = Math.min(1, k / 40);
            Vec3 p = new Vec3(-0.4 + d * Math.cos(turn) * (0.4 + 0.6 * rise) + 0.3 * Math.sin(t * 0.05 + ph), -2.0 + (0.2 + 1.9 * (i % 7) / 7.0) * rise + 0.12 * Math.sin(t * 0.07 + ph), 26.4 + d * Math.sin(turn) * (0.4 + 0.6 * rise));
            at(ps, cam, s, p);
            Glow.inkBlob(c, ps, face, size * (0.4f + 0.6f * rise), GASES[0] * 0.85f, GASES[1] * 0.85f, GASES[2], 0.19f * in * out, i, t * 0.4f);
            ps.popPose();
        }
        if (t < UNDER || t >= UP) return;
        // What he breathed, leaving him: sick yellow close to, and by the time it is a hand away, only air.
        Vec3 head = SCRIPT.hero(t).add(0, 1.4, 0);
        for (int i = 0; i < 46; i++) {
            float q = (t * 0.045f + r.nextFloat()) % 1;
            double turn = r.nextDouble() * 6.283, d = 0.2 + 0.6 * q + 0.2 * r.nextDouble();
            at(ps, cam, s, head.add(d * Math.cos(turn), -0.5 + 2.4 * q, d * Math.sin(turn)));
            float clean = Mth.clamp(q * 1.4f + (t - UNDER) / 60f - 0.2f, 0, 1);
            Glow.halo(c, ps, face, 0.07f + 0.07f * r.nextFloat(), Mth.lerp(clean, GASES[0], JADE_LIGHT[0]), Mth.lerp(clean, GASES[1], 1), Mth.lerp(clean, GASES[2], JADE_LIGHT[2]), 0.8f * (1 - q));
            ps.popPose();
        }
    }

    /** Between the four hands: white, whiter; the water round them getting up. */
    private static void boil(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float k = (t - GRIPS - 4) / (BLAST - GRIPS - 4);
        Vec3 hands = new Vec3(-0.55, -1.75, 26.6);
        at(ps, cam, s, hands);
        Glow.over(() -> {
            Glow.halo(c, ps, face, 0.4f + 2.4f * k * k, VOLT[0], VOLT[1], 1, 0.8f);
            Glow.halo(c, ps, face, 0.15f + 0.9f * k * k, 1, 1, 1, 1);
        });
        Random r = new Random((long) (t / 1.5f) * 13);
        for (int i = 0; i < 2 + (int) (6 * k); i++) Glow.bolt(c, ps, new Vector3f(), new Vector3f(r.nextFloat() - 0.5f, -0.5f * r.nextFloat(), r.nextFloat() - 0.5f).normalize().mul(1 + 2.4f * k), 0.035f, VOLT[0], VOLT[1], VOLT[2], 0.9f, r.nextLong());
        ps.popPose();
        Random q = new Random(4);
        for (int i = 0; i < 50; i++) {
            float u = (t * (0.03f + 0.03f * q.nextFloat()) + q.nextFloat()) % 1;
            double turn = q.nextDouble() * 6.283, d = 0.6 + 3.4 * q.nextDouble() * (0.4 + k);
            at(ps, cam, s, new Vec3(-0.5 + d * Math.cos(turn), SEA + 0.95 + 1.8 * u, 26.6 + d * Math.sin(turn)));
            Glow.inkBlob(c, ps, face, (0.25f + 0.4f * u) * (0.5f + k), MIST[0], MIST[1], MIST[2], 0.34f * (1 - u) * Math.min(1, 2 * k), i, t);
            ps.popPose();
        }
    }

    /** The blast, as steam: a ball of it, a column, a skirt running out over the water; and later only a mist that somebody comes out of. */
    private static void steam(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float k = t - BLAST;
        Vec3 o = new Vec3(-0.5, SEA + 0.6, 26.6);
        Random r = new Random(12);
        if (k < 16) {
            at(ps, cam, s, o.add(0, 1.5, 0));
            Glow.over(() -> {
                Glow.halo(c, ps, face, 4 + 16 * ramp(t, BLAST, 6), 1, 1, 1, 1 - k / 16);
                Glow.halo(c, ps, face, 9 + 20 * ramp(t, BLAST, 10), VOLT[0], VOLT[1], 1, 0.7f * (1 - k / 16));
            });
            ps.popPose();
        }
        if (t < QUIET) for (int i = 0; i < 150; i++) {
            boolean column = i % 3 != 0;
            double turn = r.nextDouble() * 6.283, u = r.nextDouble();
            float grow = 1 - (float) Math.exp(-k * (0.10f + 0.10f * r.nextFloat()));
            double d = column ? (1.0 + 3.4 * u * u) * (0.5 + grow) : (4 + 9 * u) * grow, h = column ? (17 * u + 2) * grow : 1.0 + 1.6 * r.nextDouble() * grow;
            at(ps, cam, s, o.add(d * Math.cos(turn), h, d * Math.sin(turn)));
            float shade = 0.80f + 0.2f * r.nextFloat();
            Glow.inkBlob(c, ps, face, (column ? 1.2f + 2.2f * (float) u : 1.4f) * (0.3f + grow), MIST[0] * shade, MIST[1] * shade, MIST[2], 0.62f * Math.min(1, k / 3), i, t * 0.5f);
            ps.popPose();
        }
        else {
            // (Between the quay and where it was: he walks through it, and it lets him.)
            float thin = 1 - 0.75f * ramp(t, OUT, 34);
            for (int i = 0; i < 90; i++) {
                double x = -7 + 14 * r.nextDouble(), z = 27 + 7 * r.nextDouble(), y = SEA + 0.9 + 3.0 * r.nextDouble() * r.nextDouble();
                double me = Math.hypot(x - SCRIPT.hero(t).x, z - SCRIPT.hero(t).z);
                float a = 0.5f * thin * (float) Mth.clamp(me / 1.4 - 0.1 + (t < OUT + 4 ? 1 : 0), 0, 1);
                at(ps, cam, s, new Vec3(x + 0.015 * (t - QUIET) * (i % 2 == 0 ? 1 : -1), y + 0.004 * (t - QUIET), z));
                Glow.inkBlob(c, ps, face, 0.9f + 1.1f * r.nextFloat(), 0.86f, 0.86f, 0.9f, a, i, t * 0.25f);
                ps.popPose();
            }
        }
    }

    // ---------------------------------------------------------------- tick by tick

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y + 1, at.z, ModSounds.get(name), volume, pitch);
    }

    /** One of his blows, there: a crack, a fork or two of it into them and the ground. */
    private static void volt(ClientLevel level, Stage s, Vec3 from, Vec3 to, float size, long now) {
        Vec3 a = s.at(from), b = s.at(to);
        Flashes.bolt(a, b, 0.07f * size, VOLT, 1, 4, now);
        Flashes.flash(b, 0.9f * size, VOLT, 5, now);
        Flashes.flash(b, 0.4f * size, WHITE, 3, now);
        Random r = new Random(now);
        for (int i = 0; i < 3; i++) Flashes.bolt(b, b.add((r.nextDouble() - 0.5) * 2 * size, (r.nextDouble() - 0.6) * 1.6 * size, (r.nextDouble() - 0.5) * 2 * size), 0.035f * size, VOLT, 0.9f, 4, now + i);
        ClientFx.burst(level, b, 5, 0.16, Sprite.SPARK, VOLT, 0.09f, 7);
    }

    /** A blow of anybody's with weight behind it. */
    private static void blow(ClientLevel level, Stage s, Vec3 at, Vec3 way, float size, float[] c, long now) {
        Vec3 p = s.at(at), d = s.at(way).subtract(s.at(Vec3.ZERO));
        Flashes.flash(p, 1.7f * size, 0.3f, WHITE, 1f, 5, now);
        Flashes.flash(p, 1.3f * size, 0.3f, c, 0.9f, 8, now);
        Flashes.airRing(p, d, 0.3f, 2.2f * size, 0.16f, MIST, 0.8f, 0.12f, 9, now);
        Flashes.airRing(p, d, 0.2f, 1.3f * size, 0.12f, c, 0.8f, 0.3f, 9, now + 1);
        ClientFx.burst(level, p, (int) (14 * size), 0.35, Sprite.SPARK, c, 0.13f, 9);
    }

    private static void dust(ClientLevel level, Stage s, Vec3 at, int n, double out) {
        var r = level.getRandom();
        Vec3 p = s.at(at);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * 6.283, v = out * (0.5 + 0.5 * r.nextDouble());
            Puffs.add(level, i % 3 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.CLOUD, p.x + 0.4 * Math.cos(a), p.y + 0.15, p.z + 0.4 * Math.sin(a), v * Math.cos(a), 0.03, v * Math.sin(a));
        }
    }

    private static void spray(ClientLevel level, Stage s, Vec3 at, int n, double up, double wide) {
        var r = level.getRandom();
        for (int i = 0; i < n; i++) {
            Vec3 p = s.at(at.x + wide * (r.nextDouble() - 0.5), at.y + 0.2 * r.nextDouble(), at.z + wide * (r.nextDouble() - 0.5));
            ClientFx.add(level, p, new Vec3(0.24 * wide * (r.nextDouble() - 0.5), up * (0.3 + 0.7 * r.nextDouble()), 0.24 * wide * (r.nextDouble() - 0.5)), Sprite.GLOW, i % 3 == 0 ? WHITE : MIST, 0.8f, 0.09f + 0.08f * r.nextFloat(), 0.03f, 26).gravity(0.045f);
            if (i % 2 == 0) Puffs.add(level, ParticleTypes.SPLASH, p.x, p.y, p.z, 0, up * 0.4, 0);
        }
    }

    private static void hole(ClientLevel level, Stage s, int x) {
        for (int y = 0; y <= 2; y++) for (int z = 4; z <= 8; z++) {
            if (Math.abs(z - 6) + (y == 2 ? 1 : 0) <= 1) SanctumClient.set(level, s, x, y, z, AIR);
        }
    }

    /** The water within {@code r} of the middle of it: gone. (Anything lower than {@code r} says comes back.) */
    private void bowl(ClientLevel level, Stage s, int r) {
        if (r == carved) return;
        for (int x = -9; x <= 8; x++) for (int z = 21; z <= 35; z++) for (int y = -9; y <= SEA; y++) {
            double d = Math.sqrt(Math.pow(x + 0.5, 2) + Math.pow(z - 26.6, 2) + Math.pow((y - SEA) * 1.6, 2));
            if (d > Math.max(r, carved) + 0.5) continue;
            BlockState there = SanctumClient.there(level, s, x, y, z);
            if (there.getBlock() == Blocks.WATER) SanctumClient.set(level, s, x, y, z, d < r ? AIR : there);
        }
        carved = r;
    }

    @Override
    void over() {
        ClientFx.stopSound("jackpot_music");
        ClientFx.stopSound("idg_music");
        carved = -1;
        Hush.sea = false;
        cleared.clear();
    }

    /** How long the walls stay up once it has come up. */
    private static final int OPENS = 5;

    /** The blocks of his domain, laid the way the domain lays them (the ground from his feet out, the wall up from it and shut): {@code k} of it. */
    private void room(ClientLevel level, Stage s, Vec3 mid, float k, float before) {
        BlockState wall = ModBlocks.IDG_BARRIER.defaultBlockState(), floor = ModBlocks.IDG_FLOOR.defaultBlockState();
        for (int x = -WIDE - 1; x <= WIDE + 1; x++) for (int y = -1; y <= WIDE + 1; y++) for (int z = -WIDE - 1; z <= WIDE + 1; z++) {
            double d = Math.sqrt(x * x + y * y + z * z);
            if (d > WIDE + 0.5) continue;
            float when = DomainFormation.time(x, y, z, WIDE, 1);
            if (when > k || when <= before) continue;
            BlockPos at = new BlockPos((int) Math.round(mid.x) + x, y, (int) Math.round(mid.z) + z);
            BlockState is = d > WIDE - 0.5 ? wall : y < 0 ? floor : AIR, was = SanctumClient.now(level, s, at.getX(), y, at.getZ());
            if (was == is) continue;
            cleared.putIfAbsent(at, was);
            SanctumClient.set(level, s, at.getX(), y, at.getZ(), is);
        }
    }

    /** Before its walls come down, everything is where it was. */
    private void unroom(ClientLevel level, Stage s) {
        cleared.forEach((p, was) -> SanctumClient.set(level, s, p.getX(), p.getY(), p.getZ(), was));
        cleared.clear();
    }

    private static void music(String name) {
        var me = Minecraft.getInstance().player;
        if (me != null) ClientFx.follow(name, me.getId(), 3f);
    }

    /** Three of a kind. */
    private static void jackpot(ClientLevel level, Stage s, Vec3 me, long now) {
        Vec3 p = s.at(me.add(0, 1, 0)), floor = s.at(me.add(0, 0.06, 0)), up = new Vec3(0, 1, 0);
        mod(level, s, me, "jackpot", 1f, 1f);
        music("jackpot_music");
        Flashes.flash(p, 6f, 0.8f, WHITE, 1f, 12, now);
        Flashes.lens(p, 1f, 9f, JADE, 0.9f, 22, now);
        Flashes.beam(floor, p.add(0, 24, 0), 1.7f, JADE, 1f, 30, now);
        for (int i = 0; i < 4; i++) Flashes.ground(floor, 1f, 5f + i * 2.5f, i % 2 == 0 ? JADE : COIN, 0.9f - i * 0.15f, 18 + i * 4, now + i * 3L);
        for (int i = 0; i < 6; i++) Flashes.swirl(p.add(0, -0.8 + i * 0.6, 0), up, 1.2f + i * 0.3f, 2.8f + i * 0.4f, 3.6f, 0.45f, 0.16f, i % 2 == 0 ? JADE : JADE_LIGHT, 0.9f, 18, now + i);
        ClientFx.burst(level, p, 40, 0.5, Sprite.SPARK, JADE, 0.2f, 18);
        var r = level.getRandom();
        for (int i = 0; i < 70; i++) {
            Vec3 at = p.add(7 * (r.nextDouble() - 0.5), 4 + 5 * r.nextDouble(), 7 * (r.nextDouble() - 0.5));
            ClientFx.add(level, at, new Vec3(0, -0.2, 0), Sprite.CORE, i % 2 == 0 ? COIN : WHITE, 1f, 0.12f, 0.12f, 50).gravity(0.03f);
        }
    }

    /** A place on him closing up. */
    private static void mends(ClientLevel level, Stage s, Vec3 at, long now) {
        Vec3 p = s.at(at);
        mod(level, s, at.add(0, -1, 0), "jackpot_heal", 0.7f, 1.15f);
        Flashes.lens(p, 1.1f, 0.2f, JADE, 0.9f, 10, now);
        Flashes.flash(p, 0.9f, 0.1f, JADE_LIGHT, 1f, 10, now);
        ClientFx.implode(level, p, 1.2, 16, JADE_LIGHT, 0.09f, 10);
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        var r = level.getRandom();
        long now = level.getGameTime();
        Vec3 me = SCRIPT.hero(t), it = foe(t), ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        if (SanctumClient.actor(1) instanceof Panda p) {
            // (Beaten: down on his behind against a box, and that is where he stays.)
            p.setMainGene(Panda.Gene.WEAK);
            p.setHiddenGene(Panda.Gene.WEAK);
            p.sit(true);
            p.setSneezeCounter(0);
            p.sneeze(false);
        }
        if (t < 60 && t % 14 == 3 || t > 200 && t % 50 == 0) {
            Vec3 p = s.at(PANDA.add(0.3 * (r.nextDouble() - 0.5), 0.9, 0.8 * (r.nextDouble() - 0.5)));
            Puffs.add(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y, p.z, 0, 0.02, 0);
        }
        // What he is full of doesn't keep still in him either.
        if (t % 7 == 0 && !(t >= EXPANDS && t < ALIGNS) && t < QUIET) {
            Vec3 a = s.at(it.add(0.4 * (r.nextDouble() - 0.5), 0.4 + 1.3 * r.nextDouble(), 0.4 * (r.nextDouble() - 0.5)));
            Flashes.bolt(a, a.add(0.9 * (r.nextDouble() - 0.5), 0.9 * (r.nextDouble() - 0.5), 0.9 * (r.nextDouble() - 0.5)), 0.025f, VOLT, 0.8f, 3, now);
        }
        if ((t < 44 || t >= 700 && t < AGAIN - 4) && t % 12 == 5) ScenePieces.play(level, s, it.x, 0, it.z, ModSounds.get("real_step_stone"), 0.7f, 0.8f);
        if (at(was, t, 30)) ScenePieces.play(level, s, -5.7, 0.5, 6, SoundEvents.PANDA_WORRIED_AMBIENT, 1f, 0.8f);
        if (at(was, t, 46)) mod(level, s, it, "rough_charge", 0.6f, 1.3f);
        if (t >= 46 && t < LANDS && t % 3 == 0) volt(level, s, it.add(0.3, 2.9, 0.4 * (r.nextDouble() - 0.5)), it.add(1.6 * (r.nextDouble() - 0.5), 2.2 + r.nextDouble(), 1.6 * (r.nextDouble() - 0.5)), 0.6f, now);

        // --- down, and one to begin with
        if (at(was, t, DROPS)) ScenePieces.play(level, s, 0, 6, 6, ModSounds.get("real_whoosh"), 0.8f, 0.5f);
        if (at(was, t, LANDS)) {
            mod(level, s, me, "kit_slam", 1f, 0.9f);
            ScenePieces.play(level, s, me.x, 0, me.z, ModSounds.get("real_stone_break"), 1f, 0.6f);
            Flashes.ground(s.at(me.add(0, 0.05, 0)), 0.4f, 4.5f, MIST, 0.8f, 12, now);
            dust(level, s, me, 34, 0.28);
            for (int i = 0; i < 40; i++) {
                Vec3 p = s.at(me.add(1.6 * (r.nextDouble() - 0.5), 0.1, 1.6 * (r.nextDouble() - 0.5)));
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, GREY), p.x, p.y, p.z, 0, 3 * r.nextDouble(), 0);
            }
        }
        if (at(was, t, STRIKES - 5)) mod(level, s, me, "fever_rush", 0.9f, 1.1f);
        if (at(was, t, STRIKES)) {
            mod(level, s, me, "kit_hit_heavy", 1f, 0.8f);
            mod(level, s, me, "rough_impact", 1f, 0.9f);
            blow(level, s, v(0.1, 1.35, 6), v(1, 0, 0), 1.5f, JADE, now);
        }
        for (Object[] w : WALLS) if (at(was, t, through((int) w[0]))) {
            int x = (int) w[0];
            hole(level, s, x);
            ScenePieces.play(level, s, x, 1, 6, ModSounds.get("real_metal_heavy"), 0.8f, 0.5f + 0.03f * (x - 8));
            mod(level, s, v(x, 0, 6), "shutter_slam", 0.9f, 0.7f + 0.02f * (x - 8));
            Vec3 p = s.at(x + 0.5, 1.2, 6);
            Flashes.airRing(p, s.at(v(1, 0, 0)).subtract(s.at(Vec3.ZERO)), 0.3f, 2.2f, 0.16f, MIST, 0.8f, 0.1f, 9, now);
            ClientFx.burst(level, p, 14, 0.3, Sprite.SPARK, COIN, 0.10f, 12);
            for (int i = 0; i < 16; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, (BlockState) w[1]), p.x, p.y + r.nextDouble() - 0.5, p.z + 2 * (r.nextDouble() - 0.5), 0, 1, 0);
        }
        if (at(was, t, WALL)) {
            mod(level, s, it, "crushing_impact", 0.9f, 0.7f);
            dust(level, s, v(19.6, 0.5, 6), 26, 0.16);
        }
        if (at(was, t, STRIKES + 30) || at(was, t, STRIKES + 37)) ScenePieces.play(level, s, 2, 0, 9, ModSounds.get("real_metal"), 0.8f, 1.3f);

        // --- the parlour; the song
        for (int from : new int[] {SIGN + 6, EXPANDS}) if (at(was, t, from)) {
            mod(level, s, me, "idg_voice", 1f, 1f);
            Vec3 p = s.at(me.add(0, 1, 0));
            Flashes.flash(p, 0.5f, 7f, WHITE, 1f, 9, now);
            Flashes.ground(s.at(me.add(0, 0.06, 0)), 0.5f, 14f, JADE, 0.9f, 12, now);
        }
        if (t >= SIGN + 8 && t < JACKPOT && t % 5 == 0) mod(level, s, me, "gamble_spin", 0.6f, 1f);
        if (at(was, t, SIGN + 14) || at(was, t, SIGN + 19)) mod(level, s, me, "gamble_stop", 1f, 1f);
        for (int from : new int[] {SIGN + 2, EXPANDS - 4}) if (t > from && was < from + FORMS) {
            float k = Math.min(1, (t - from) / (float) FORMS);
            room(level, s, me, k, was <= from ? -1 : (was - from) / (float) FORMS);
            GambleDomainRenderer.forming(domain(s, t), k, now);
        }
        if (at(was, t, JACKPOT + OPENS) || at(was, t, ALIGNS + OPENS)) unroom(level, s);
        if (at(was, t, JACKPOT)) jackpot(level, s, me, now);
        if (hot(t) && t % 9 == 0 && (t < UNDER - 6 || t > UP)) {
            Vec3 p = s.at(me.add(r.nextDouble() - 0.5, 1.6 + 0.6 * r.nextDouble(), r.nextDouble() - 0.5));
            Puffs.add(level, ParticleTypes.NOTE, p.x, p.y, p.z, r.nextInt(3) / 24.0, 0, 0);
        }

        // --- eight blows, and he has the song to think about
        if (at(was, t, BACK + 6)) {
            mod(level, s, it, "surge_dash", 0.9f, 1.2f);
            ScenePieces.play(level, s, 18, 1, 6, ModSounds.get("real_thunder"), 0.5f, 1.6f);
        }
        if (t >= BACK + 7 && t < BLOWS - 1 || t >= RUSH + 7 && t < RUSH + 13) {
            Vec3 a = s.at(it.add(0, 1, 0)), b = s.at(foe(t - 1).add(0, 1, 0));
            Flashes.bolt(b, a, 0.09f, VOLT, 0.9f, 5, now);
            Flashes.flash(a, 1.1f, VOLT, 4, now);
        }
        for (int n = 0; n < FLURRY.length; n++) if (at(was, t, BLOWS + FLURRY[n][0])) {
            int how = FLURRY[n][1];
            Vec3 on = v(-0.5, how == 2 && n % 2 == 0 ? 1.0 : 1.4, 6 + 0.2 * (n % 2 * 2 - 1));
            if (how == 0) {
                mod(level, s, me, n % 2 == 0 ? "ryu_dodge" : "ryu_weave", 0.8f, 1.1f + 0.03f * n);
                ScenePieces.play(level, s, 0, 1, 6, ModSounds.get("real_whoosh"), 0.6f, 1.4f);
            } else if (how == 1) {
                mod(level, s, me, "kit_hit_light", 0.9f, 1.1f);
                volt(level, s, on.add(0.5, 0.05, 0), on.add(0.15, 0, 0), 0.6f, now);
            } else {
                mod(level, s, me, "kit_hit_heavy", 0.9f, 0.95f + 0.02f * n);
                volt(level, s, on.add(0.7, 0.1, 0), on, 1.1f, now);
                ScenePieces.play(level, s, 0, 1, 6, ModSounds.get("real_thunder"), 0.25f, 1.8f);
            }
        }
        if (at(was, t, SMILES + 15)) {
            Vec3 a = s.at(v(1.6, 1, 6)), b = s.at(v(-0.9, 1, 4.7));
            Flashes.bolt(a, b, 0.1f, VOLT, 1, 5, now);
            mod(level, s, it, "surge_vanish", 0.7f, 1.4f);
        }
        if (at(was, t, COUNTER)) {
            mod(level, s, me, "lucky_final", 1f, 0.8f);
            mod(level, s, me, "kit_uppercut", 1f, 0.8f);
            blow(level, s, v(-0.9, 1.6, 4.9), v(0, 0.5, -1), 2f, JADE, now);
            Flashes.ground(s.at(me.add(0, 0.05, 0)), 0.4f, 5f, JADE, 0.9f, 12, now);
            Flashes.beam(s.at(v(-0.9, 1.2, 5.4)), s.at(v(-0.9, 3.4, -9)), 0.5f, JADE, 0.9f, 9, now);
        }
        if (t >= COUNTER + 14 && t < COUNTER + 26 && t % 2 == 0) dust(level, s, it, 5, 0.08);
        if (at(was, t, COUNTER + 17)) ScenePieces.play(level, s, it.x, 0, it.z, ModSounds.get("real_gravel"), 1f, 0.5f);

        // --- the leg; the elbow; round the boxes; the door; the bolt
        if (at(was, t, CAUGHT - 9)) mod(level, s, it, "surge_dash", 0.8f, 1.3f);
        if (at(was, t, CAUGHT)) mod(level, s, me, "kit_hit_light", 0.9f, 0.7f);
        if (t >= CAUGHT + 1 && t < ELBOW - 7 && t % 3 == 0) {
            volt(level, s, v(-1.0, 1.05, -4.5), v(-0.95, 0.9 + 0.7 * r.nextDouble(), -3.6), 0.8f, now);
            ScenePieces.play(level, s, -1, 1, -4, ModSounds.get("real_thunder"), 0.3f, 1.7f);
        }
        if (at(was, t, ELBOW)) {
            mod(level, s, me, "kit_hit_heavy", 1f, 0.9f);
            blow(level, s, v(-0.9, 1.6, -3.7), v(0, 0, 1), 1.1f, VOLT, now);
        }
        if (at(was, t, ELBOW + 4)) mends(level, s, me.add(0, 1.6, 0), now);
        // (Four in every twelve ticks: stopped, gone by, stopped, gone by.)
        if (t >= LANE && t < DOOR - 11 && (t - LANE) % 3 == 1) {
            int n = (t - LANE) / 3 % 4;
            Vec3 mid = me.lerp(it, 0.5).add(0.2 * (r.nextDouble() - 0.5), 1.4, 0);
            if (n % 2 == 1) mod(level, s, me, n == 1 ? "ryu_weave" : "ryu_dodge", 0.7f, 1.2f);
            else {
                mod(level, s, me, n == 2 ? "kit_hit_light" : "lucky_hit", 0.8f, 0.95f + 0.2f * r.nextFloat());
                if (n == 2) volt(level, s, it.add(0, 1.3, 0), mid, 0.8f, now);
                else blow(level, s, mid, v(0, 0, 1), 0.7f, JADE, now);
            }
        }
        if (at(was, t, DOOR - 13)) for (int z = -6; z <= -4; z++) for (int y = 0; y <= 2; y++) {
            // (What was the end of that box is about to be in his hands.)
            SanctumClient.set(level, s, 7, y, -5, AIR);
            if (z == -5 || y < 2) SanctumClient.set(level, s, 8, y, z, z == -5 && y < 2 ? AIR : null);
        }
        if (at(was, t, DOOR - 7)) {
            mod(level, s, v(8, 0, -5), "door_slam", 1f, 0.7f);
            ScenePieces.play(level, s, 8, 1, -5, ModSounds.get("real_shield"), 1f, 0.6f);
            ClientFx.burst(level, s.at(v(7.8, 1.3, -4.6)), 16, 0.25, Sprite.SPARK, COIN, 0.09f, 10);
        }
        if (at(was, t, DOOR)) {
            ScenePieces.play(level, s, 6, 1.6, -6.6, ModSounds.get("real_metal_heavy"), 1f, 0.7f);
            ScenePieces.play(level, s, 6, 1.6, -6.6, ModSounds.get("real_bell"), 0.8f, 0.6f);
            mod(level, s, me, "crushing_hit", 0.9f, 0.9f);
            blow(level, s, v(6.0, 1.65, -6.3), v(1, 0, 0), 1.2f, WHITE, now);
        }
        if (at(was, t, DOOR + 8)) mends(level, s, me.add(0, 1.6, 0), now);
        if (at(was, t, DOOR + 18) || at(was, t, DOOR + 26)) ScenePieces.play(level, s, 5.4, 0, -7, ModSounds.get("real_iron_door"), 0.9f, 0.6f);
        if (t >= BOLT && t < BOLT + 14 && t % 2 == 0) {
            volt(level, s, v(6.25, 1.42, -3.35), v(6.4, 1.62, -6.35), 1.7f, now);
            Flashes.bolt(s.at(v(6.25, 1.42, -3.35)), s.at(v(6.4, 1.62, -6.35)), 0.2f, 0.12f, 4, WHITE, VOLT, 1f, 3, now);
            ScenePieces.play(level, s, 6.4, 1.5, -5, ModSounds.get("real_thunder"), 0.5f, 1.3f + 0.3f * r.nextFloat());
        }
        if (t >= BOLT + 14 && t < HEALS && t % 4 == 0) {
            Vec3 p = s.at(me.add(0, 1.95, 0));
            Puffs.add(level, ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 0, 0.03, 0);
        }
        if (at(was, t, BOLT + 20)) ScenePieces.note(level, ear, ModSounds.get("real_note_bass"), 0, 0.8f);
        if (at(was, t, HEALS)) mends(level, s, me.add(0, 1.7, 0), now);
        if (at(was, t, NOSE - 7)) ScenePieces.play(level, s, 6.4, 1.6, -6.4, ModSounds.get("real_breath"), 0.7f, 0.8f);
        if (at(was, t, NOSE)) {
            // Out by the way that was nearest.
            Vec3 a = s.at(v(6.35, 1.42, -6.0)), b = s.at(v(7.0, 0.95, -2.4)), d = s.at(v(8, 0.6, 1.5));
            Flashes.bolt(a, b, 0.08f, VOLT, 1, 6, now);
            Flashes.bolt(b, d, 0.10f, VOLT, 1, 6, now);
            Flashes.flash(a, 0.5f, VOLT, 5, now);
            Flashes.flash(d, 1.6f, VOLT, 7, now);
            ClientFx.burst(level, d, 16, 0.3, Sprite.SPARK, VOLT, 0.12f, 12);
            ScenePieces.play(level, s, 6.4, 1.6, -6.4, SoundEvents.PANDA_SNEEZE, 1f, 0.7f);
            ScenePieces.play(level, s, 8, 1, 1.5, ModSounds.get("real_thunder"), 0.6f, 1.5f);
        }

        // --- an arm
        if (at(was, t, GATHERS + 8)) mod(level, s, it, "rough_charge", 1f, 0.7f);
        if (t >= GATHERS + 8 && t < TORN - 6 && t % 4 == 0) {
            Vec3 p = s.at(it.add(0, 2.75, 0));
            Flashes.bolt(p.add(8 * (r.nextDouble() - 0.5), 18, 8 * (r.nextDouble() - 0.5)), p, 0.12f, VOLT, 1, 5, now);
            ScenePieces.play(level, s, it.x, 3, it.z, ModSounds.get("real_thunder"), 0.25f, 1.4f + 0.4f * r.nextFloat());
        }
        if (at(was, t, TORN)) {
            Vec3 a = s.at(it.add(0, 1.35, -0.9)), b = s.at(v(-0.5, 1.35, -4)), on = s.at(v(-0.1, 1.5, -13));
            Flashes.beam(a, on, 0.75f, VOLT, 1f, 12, now);
            Flashes.beam(a, on, 0.32f, WHITE, 1f, 10, now);
            for (int i = 0; i < 5; i++) Flashes.bolt(a, b.lerp(on, 0.25 * i), 0.10f, VOLT, 1, 7, now + i);
            blow(level, s, v(-0.5, 1.4, -4), v(0, 0, -1), 1.8f, VOLT, now);
            ScenePieces.play(level, s, -0.9, 1, -4, ModSounds.get("real_bolt"), 1f, 0.8f);
            ScenePieces.play(level, s, -0.9, 1, 4, ModSounds.get("real_thunder"), 0.8f, 1.2f);
        }
        if (at(was, t, RUSH + 6)) mod(level, s, it, "surge_dash", 1f, 1.1f);
        if (at(was, t, GROWS)) {
            mod(level, s, me, "jackpot_heal", 1f, 1f);
            Flashes.lens(s.at(me.add(0.4, 1.3, 0)), 1.6f, 0.3f, JADE, 0.9f, 14, now);
        }
        if (at(was, t, RUSH + 25)) ScenePieces.play(level, s, -0.9, 1.5, -5, ModSounds.get("real_whoosh"), 1f, 0.7f);
        if (at(was, t, LEFT)) {
            mod(level, s, me, "lucky_final", 1f, 0.75f);
            mod(level, s, me, "kit_crush", 1f, 0.9f);
            blow(level, s, v(-0.9, 1.4, -3.4), v(0, 0, 1), 2.1f, JADE, now);
            Flashes.beam(s.at(v(-0.9, 1.3, -3.6)), s.at(v(-0.6, 1.3, 14)), 0.45f, JADE, 0.9f, 9, now);
        }
        if (at(was, t, LEFT + 15)) {
            mod(level, s, it, "crushing_impact", 0.9f, 0.9f);
            ScenePieces.play(level, s, 0, 0, 16, ModSounds.get("real_wood_break"), 0.8f, 0.7f);
            for (int[] b : new int[][] {{-1, 0, 16}, {0, 0, 16}, {-1, 1, 16}, {0, 1, 16}, {-1, 0, 17}}) {
                SanctumClient.set(level, s, b[0], b[1], b[2], AIR);
                Vec3 p = s.at(b[0], b[1] + 0.5, b[2]);
                for (int i = 0; i < 22; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BARREL.defaultBlockState()), p.x + r.nextDouble() - 0.5, p.y + r.nextDouble() - 0.5, p.z + r.nextDouble() - 0.5, 0, 1.5, 0);
            }
            dust(level, s, it, 24, 0.16);
        }

        // --- it stops
        if (at(was, t, STOPS)) {
            ClientFx.stopSound("jackpot_music");
            mod(level, s, me, "jackpot_end", 1f, 1f);
        }
        if (t >= STOPS + 20 && t < SNAPS && t % 5 == 0) {
            Vec3 p = s.at(me.add(0.2, 0.9, 0.16));
            Flashes.bolt(p, p.add(0.5 * (r.nextDouble() - 0.5), 0.5 * (r.nextDouble() - 0.5), 0.5 * (r.nextDouble() - 0.5)), 0.02f, VOLT, 1, 3, now);
            Flashes.flash(p, 0.22f, VOLT, 4, now);
            ScenePieces.play(level, s, me.x, 1, me.z, ModSounds.get("real_hiss"), 0.25f, 1.9f);
        }
        if (at(was, t, SNAPS)) {
            Vec3 p = s.at(me.add(0.2, 0.95, 0));
            ScenePieces.play(level, s, me.x, 1, me.z, ModSounds.get("real_bolt"), 1f, 1.1f);
            mod(level, s, me, "kit_crush", 1f, 0.7f);
            Flashes.flash(p, 0.5f, 3.4f, WHITE, 1f, 7, now);
            Flashes.flash(p, 1f, 5f, VOLT, 1f, 11, now);
            for (int i = 0; i < 9; i++) Flashes.bolt(p, p.add(5 * (r.nextDouble() - 0.5), 3.4 * (r.nextDouble() - 0.4), 5 * (r.nextDouble() - 0.5)), 0.07f, VOLT, 1, 6, now + i / 3);
        }
        if (at(was, t, KNEES) || at(was, t, KNEES + 12)) ScenePieces.play(level, s, me.x, 0, me.z, ModSounds.get("real_thud"), 1f, 0.7f);
        if (t > KNEES && t < EXPANDS && t % 24 == 0) ScenePieces.play(level, s, me.x, 1, me.z, ModSounds.get("real_heart"), 1f, 0.8f - 0.002f * (t - KNEES));
        if (t > KNEES && t < EXPANDS && t % 30 == 12) ScenePieces.play(level, s, me.x, 1, me.z, ModSounds.get("real_breath"), 0.6f, 0.9f);

        // --- one; two; and then for a long time nothing
        if (at(was, t, EXPANDS + 6)) music("idg_music");
        if (t >= EXPANDS + 4 && t < SECOND && t % 5 == 0) mod(level, s, me, "gamble_spin", 0.6f, 1f);
        if (at(was, t, FIRST) || at(was, t, SECOND)) mod(level, s, me, "gamble_stop", 1f, t < SECOND ? 0.9f : 1.1f);
        if (at(was, t, SECOND + 4)) mod(level, s, me, "gamble_riichi", 1f, 1f);
        if (t > SECOND && t < ALIGNS && reel(2, t, true) != reel(2, t - 1, true)) mod(level, s, me, "gamble_signal", 0.9f, 0.7f + 0.02f * (t - SECOND));
        if (at(was, t, ALIGNS)) {
            ClientFx.stopSound("idg_music");
            jackpot(level, s, me, now);
            mends(level, s, me.add(0.2, 0.9, 0), now);
        }

        // --- off the edge of it
        if (at(was, t, RUNS - 8)) mod(level, s, me, "rushdown_rush", 1f, 1f);
        if (at(was, t, RUNS)) {
            mod(level, s, me, "rushdown_grab", 1f, 0.9f);
            mod(level, s, me, "kit_hit_heavy", 1f, 0.8f);
            blow(level, s, v(-0.9, 1.1, 3.3), v(0, 0, 1), 1.6f, JADE, now);
        }
        if (t > RUNS && t < LEAPS) dust(level, s, me, 4, 0.10);
        if (at(was, t, SPLASH)) {
            for (Vec3 p : new Vec3[] {me, it}) spray(level, s, p.add(0, 0.95, 0), 80, 0.75, 2.4);
            Flashes.ground(s.at(v(-0.4, SEA + 0.95, 26.2)), 0.6f, 7f, MIST, 0.8f, 18, now);
            ScenePieces.play(level, s, 0, SEA, 26, ModSounds.get("real_splash_big"), 1f, 0.7f);
            ScenePieces.play(level, s, 0, SEA, 26, ModSounds.get("real_splash"), 1f, 0.6f);
        }
        if (t > SPLASH && t < BLAST && (t < UNDER || t > HITS) && t % 6 == 0) spray(level, s, (t % 12 == 0 ? me : it).add(0, 0.9, 0), 2, 0.12, 0.8);
        if (at(was, t, SHORTED)) {
            mod(level, s, me, "kit_hit_light", 0.9f, 0.8f);
            volt(level, s, v(-0.4, -1.6, 26.4), v(-0.4, -1.6, 25.75), 0.9f, now);
            mod(level, s, me, "jackpot_end", 0.5f, 1.4f);
        }
        // (Down both of them and away over the water, every way at once, thinner and thinner.)
        if (t >= SHORTED && t < SHORTED + 16 && t % 2 == 0) for (int i = 0; i < 5; i++) {
            double a = r.nextDouble() * 6.283, d = 1 + 0.42 * (t - SHORTED);
            Vec3 o = v(-0.4 + d * Math.cos(a), SEA + 0.97, 26 + d * Math.sin(a));
            Flashes.bolt(s.at(o), s.at(o.add(1.4 * Math.cos(a + 0.4), 0, 1.4 * Math.sin(a + 0.4))), 0.05f * (1 - (t - SHORTED) / 20f), VOLT, 0.9f, 4, now);
        }
        if (at(was, t, SHORTED + 4)) ScenePieces.play(level, s, 0, SEA, 26, ModSounds.get("real_hiss"), 0.7f, 1.4f);

        // --- salt water
        if (at(was, t, GAS)) {
            ScenePieces.play(level, s, 0, SEA, 27, ModSounds.get("real_thunder"), 0.7f, 0.8f);
            spray(level, s, v(-0.4, SEA + 0.9, 26.6), 40, 0.4, 1.8);
        }
        if (t >= GAS && t < CHOKES + 6) {
            if (t % 2 == 0) {
                double a = r.nextDouble() * 6.283, d = 0.7 + 1.8 * r.nextDouble();
                Vec3 o = v(-0.4, SEA + 0.95, 26.6);
                Flashes.bolt(s.at(o), s.at(o.add(d * Math.cos(a), 0, d * Math.sin(a))), 0.04f, VOLT, 0.8f, 3, now);
            }
            if (t % 5 == 0) ScenePieces.play(level, s, 0, SEA, 27, ModSounds.get("real_hiss"), 0.35f, 0.7f + 0.2f * r.nextFloat());
            for (int i = 0; i < 4; i++) {
                Vec3 p = s.at(-0.4 + 7 * (r.nextDouble() - 0.5), SEA + 1.0, 26.6 + 6 * (r.nextDouble() - 0.5));
                Puffs.add(level, new DustParticleOptions(0xC8DC3C, 1.6f), p.x, p.y, p.z, 0, 0.05, 0);
                Puffs.add(level, ParticleTypes.BUBBLE_POP, p.x, p.y - 0.05, p.z, 0, 0.02, 0);
            }
        }
        if (at(was, t, CHOKES + 6) || at(was, t, CHOKES + 13)) ScenePieces.play(level, s, me.x, me.y + 1.5, me.z, ModSounds.get("real_bubble"), 0.9f, 1f);
        if (at(was, t, UNDER + 2)) {
            spray(level, s, me.add(0, 0.9, 0), 40, 0.35, 1.6);
            ScenePieces.play(level, s, me.x, SEA, me.z, ModSounds.get("real_splash"), 1f, 0.6f);
            ScenePieces.play(level, s, me.x, SEA, me.z, ModSounds.get("real_splash_big"), 1f, 0.8f);
        }
        if (t > UNDER && t < UP && t % 2 == 0) {
            Vec3 p = s.at(me.add(0.5 * (r.nextDouble() - 0.5), 1.4, 0.5 * (r.nextDouble() - 0.5)));
            Puffs.add(level, ParticleTypes.BUBBLE, p.x, p.y, p.z, 0, 0.3, 0);
        }
        if (at(was, t, UP - 18)) mends(level, s, me.add(0, 1.2, 0), now);
        if (at(was, t, UP - 8)) mod(level, s, me, "surge_vanish", 0.8f, 0.7f);
        if (at(was, t, UP + 3)) {
            spray(level, s, v(6.5, SEA + 0.95, 25.9), 120, 0.9, 2.2);
            Flashes.ground(s.at(v(6.5, SEA + 0.97, 25.9)), 0.5f, 6f, JADE_LIGHT, 0.8f, 14, now);
            ScenePieces.play(level, s, 7, SEA, 26, ModSounds.get("real_splash_big"), 1f, 0.9f);
            mod(level, s, me, "surge_launch", 0.9f, 1f);
        }
        if (at(was, t, HITS)) {
            mod(level, s, me, "lucky_final", 1f, 0.9f);
            blow(level, s, it.add(0.5, 1.4, 0), v(-1, -0.4, 0), 1.6f, JADE, now);
            spray(level, s, it.add(0, 0.9, 0), 60, 0.6, 2.4);
        }

        // --- the arm, then
        if (at(was, t, GRIPS)) {
            mod(level, s, me, "awaken_grab", 1f, 0.9f);
            volt(level, s, it.add(0.4, 1.3, 0), v(-0.5, -1.7, 26.6), 0.9f, now);
        }
        if (t >= GRIPS && t < BLAST && (t - GRIPS) % 5 == 0) {
            ScenePieces.play(level, s, 0, SEA, 26.6, ModSounds.get("real_hiss"), 0.5f + 0.015f * (t - GRIPS), 0.5f + 0.03f * (t - GRIPS));
            spray(level, s, v(-0.5, SEA + 0.95, 26.6), 6 + (t - GRIPS), 0.2 + 0.012 * (t - GRIPS), 2.8);
        }
        if (at(was, t, VOW + 6)) {
            // It runs down off the rest of him, into the one arm.
            Vec3 p = s.at(v(-0.3, -1.7, 26.6));
            ClientFx.implode(level, p, 1.6, 40, COIN, 0.12f, 12);
            Flashes.ring(p, 1.4f, 0.2f, COIN, 1f, 12, now);
            mod(level, s, me, "gamble_signal", 1f, 0.6f);
        }
        if (at(was, t, BLAST)) {
            ClientFx.stopSound("jackpot_music");
            ScenePieces.play(level, s, 0, SEA, 26.6, ModSounds.get("real_boom"), 1f, 0.5f);
            ScenePieces.play(level, s, 0, SEA, 26.6, ModSounds.get("real_bolt"), 1f, 0.6f);
            mod(level, s, me, "max_red_explosion", 1f, 0.7f);
            Flashes.ground(s.at(v(-0.5, SEA + 1.1, 26.6)), 1f, 22f, MIST, 1f, 22, now);
            Flashes.lens(s.at(v(-0.5, -1, 26.6)), 2f, 24f, WHITE, 0.9f, 16, now);
        }
        if (t >= BLAST + 1 && t < BLAST + 12) bowl(level, s, Math.min(8, 2 + (t - BLAST)));
        if (t >= BLAST && t < BLAST + 20 && t % 2 == 0) spray(level, s, v(-0.5, SEA + 1, 26.6), 40, 1.3, 9);
        if (t >= BLAST + 14 && t <= QUIET) bowl(level, s, Math.max(0, 8 - (t - BLAST - 14)));

        // --- and nothing
        if (t >= QUIET && t < STOPSHORT && t % 22 == 0) ScenePieces.play(level, s, 0, SEA, 24, ModSounds.get("real_splash"), 0.5f, 0.7f);
        if (t > QUIET && t < QUIET + 34 && t % 3 == 0) {
            Vec3 p = s.at(-6 + 12 * r.nextDouble(), 4, 22 + 8 * r.nextDouble());
            Puffs.add(level, ParticleTypes.FALLING_WATER, p.x, p.y, p.z, 0, 0, 0);
        }
        if (t >= OUT && t < STOPSHORT && (t - OUT) % 12 == 4) {
            ScenePieces.play(level, s, me.x, SEA, me.z, ModSounds.get("real_splash"), 0.5f, 0.8f);
            spray(level, s, me.add(0, 0.9, 0), 6, 0.14, 0.9);
        }
        if (at(was, t, STOPSHORT + 8)) ScenePieces.note(level, ear, ModSounds.get("real_note_bass"), 1, 1f);
        if (at(was, t, LAST - 4)) mod(level, s, me, "fever_rush", 1f, 1.1f);
        if (at(was, t, LAST + 1)) {
            mod(level, s, me, "lucky_final", 1f, 0.7f);
            mod(level, s, me, "kit_crush", 1f, 0.8f);
            blow(level, s, v(-0.9, -1.7, 23.0), v(0, 0, -1), 2f, JADE, now);
        }
    }

    // ---------------------------------------------------------------- the shots

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    private static Vec3 shook(Vec3 p, double k, double by) {
        double t = k * 90;
        return p.add(by * Math.sin(t * 1.7), by * Math.sin(t * 2.3 + 1), by * Math.sin(t * 1.9 + 2));
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // The yard, and what is going on in it; the staff goes up; somebody on the crane.
        cut.to(28, 56, k -> cut.f(v(4.6 - 0.6 * ease(k), 5.2 - 0.8 * k, -3.5 + 0.8 * k), v(-2, 0.9, 6.5)));
        cut.to(50, 40, k -> cut.f(v(-5.0, 1.5, 8.3 - 0.2 * k), v(0.6 - 0.4 * k, 1.5, 6)));
        cut.to(DROPS + 2, 40, k -> cut.f(v(-1.2, 16.6, 8.0 - 0.3 * k), v(-2.8, 17.7, 6.0)));
        cut.to(LANDS - 1, 62, k -> cut.f(v(1.9, 0.5, 9.2), v(-2.4, 7 - 6.2 * k * k, 6)));
        cut.to(STRIKES - 8, 50, k -> cut.f(shook(v(-0.6 + 0.2 * k, 0.6, 9.4 - 0.3 * k), k, 0.12 * (1 - k) * (1 - k)), v(-1.1, 1.15, 6)));
        cut.to(STRIKES + 4, 50, k -> cut.f(shook(v(-1.0, 1.35, 9.0), k, k > 0.66 ? 0.10 : 0), v(-0.3, 1.35, 6)));
        cut.to(WALL + 4, 64, k -> cut.f(shook(v(0.9 + 6.2 * ease(k), 1.25, 6.1), k, 0.07), v(20, 1.05, 6)));
        cut.to(SIGN - 2, 40, k -> cut.f(v(1.9 - 0.2 * k, 1.1, 4.4), v(-0.95, 1.4, 6.05)));
        // The parlour; the song.
        cut.to(SIGN + 6, 28, k -> cut.f(v(1.3 - 0.2 * k, 1.35, 6.3), v(-0.7, 1.3, 6)));
        cut.to(JACKPOT, 66, k -> cut.f(v(5.6 - 0.8 * k, 1.0, 6.4), v(-1.6, 2.75, 6)));
        cut.to(BACK, 54, k -> cut.f(shook(v(2.9 + 0.6 * k, 0.5, 7.7), k, 0.05 * (1 - k)), v(-0.9, 1.75, 6)));
        cut.to(BLOWS - 1, 62, k -> cut.f(v(-2.7, 1.9, 7.2), v(3.5, 1.15, 6)));
        cut.to(BLOWS + 26, 46, k -> cut.f(shook(v(-0.4 - 0.5 * k, 1.35, 9.3), k, 0.02), v(-0.3, 1.2, 6)));
        cut.to(SMILES, 34, k -> cut.f(shook(v(1.0, 1.75, 4.3), k, 0.02), v(-0.8, 1.45, 6)));
        cut.to(SMILES + 13, 26, k -> cut.f(v(1.35 - 0.25 * k, 1.35, 6.9 - 0.1 * k), v(-0.9, 1.5, 6)));
        cut.to(COUNTER - 2, 46, k -> cut.f(v(1.9, 0.75, 6.6), v(-0.9, 1.15, 5.3)));
        cut.to(COUNTER + 8, 54, k -> cut.f(shook(v(1.7, 0.9, 6.9), k, 0.10), v(-0.9, 1.7, 3.6)));
        cut.to(COUNTER + 28, 52, k -> cut.f(shook(v(-3.8, 1.0, -8.0), k, 0.05 * (1 - k)), v(-0.9, 1.0 + 0.5 * (1 - k), -6.6)));
        // The leg; the elbow; blow for blow between the boxes; a door.
        cut.to(CAUGHT + 1, 46, k -> cut.f(v(-3.9, 1.2, -3.3), v(-0.9, 1.15, -4.3)));
        cut.to(ELBOW - 4, 32, k -> cut.f(shook(v(-3.0 + 0.1 * k, 1.7, -5.9), k, 0.02), v(-0.9, 1.25, -4.1)));
        cut.to(LANE, 44, k -> cut.f(shook(v(-3.2, 1.35, -1.2), k, 0.08 * (1 - k)), v(-0.9, 1.4, -3.2)));
        cut.to(DOOR - 12, 60, k -> cut.f(shook(v(5.45, 1.7, -8.6 + 6.0 * k), k, 0.03), v(6.5, 1.25, -12.8 + 6.9 * k)));
        cut.to(DOOR - 1, 58, k -> cut.f(v(5.35, 1.9, -8.9), v(6.9, 1.2, -5.0)));
        cut.to(DOOR + 22, 34, k -> cut.f(shook(v(5.25, 1.45, -4.6), k, 0.10 * (1 - k) * (1 - k)), v(6.35, 1.5, -6.6)));
        cut.to(BOLT + 6, 50, k -> cut.f(shook(v(5.2, 1.4, -1.2), k, k > 0.55 ? 0.06 : 0), v(6.4, 1.4, -5)));
        cut.to(BOLT + 14, 30, k -> cut.f(shook(v(5.6, 1.7, -4.4), k, 0.08), v(6.4, 1.55, -6.6)));
        cut.to(NOSE - 9, 24, k -> cut.f(v(6.0, 1.3, -3.9 - 0.1 * k), v(6.4, 1.4, -6.6)));
        cut.to(NOSE + 3, 24, k -> cut.f(v(5.5, 1.55, -4.6), v(6.4, 1.5, -6.55)));
        cut.to(GATHERS, 48, k -> cut.f(v(5.3, 1.75, -8.4), v(6.7, 1.1, -3.2)));
        // Everything he has got; and what it takes.
        cut.to(GATHERS + 22, 50, k -> cut.f(v(-2.7, 0.5, 5.2 + 0.4 * k), v(-0.7, 2.2, 9)));
        cut.to(TORN - 3, 40, k -> cut.f(v(0.9, 1.7, -7.0 + 0.2 * k), v(-0.85, 1.5, 4)));
        cut.to(TORN + 8, 56, k -> cut.f(shook(v(2.6, 1.0, -1.6), k, 0.12), v(-0.7, 1.35, -4.4)));
        cut.to(RUSH + 4, 36, k -> cut.f(v(1.3 - 0.1 * k, 1.35, -2.9), v(-0.75, 1.3, -5.4)));
        cut.to(GROWS + 6, 54, k -> cut.f(shook(v(0.9, 1.4, -7.6), k, 0.03), v(-0.8, 1.35, -2)));
        cut.to(GROWS + 30, 40, k -> cut.f(v(1.9 - 0.2 * k, 1.1, -3.3), v(-0.85, 1.2, -4.9)));
        cut.to(LEFT + 4, 52, k -> cut.f(shook(v(2.1, 1.1, -4.2), k, k > 0.7 ? 0.12 : 0), v(-0.9, 1.35, -4.3)));
        cut.to(LEFT + 19, 58, k -> cut.f(shook(v(-3.2, 1.3, 9.5), k, 0.05 * k), v(-0.6, 1.1, 5 + 10 * k)));
        cut.to(STOPS - 2, 32, k -> cut.f(v(0.9 - 0.2 * k, 1.2, -1.9), v(-0.85, 1.3, -4.4)));
        // Quiet. A hand, up there; his side; his face.
        cut.to(STOPS + 22, 34, k -> cut.f(v(-0.2, 1.4, -1.6 + 0.1 * k), v(-0.9, 1.45, -4.4)));
        cut.to(SNAPS - 6, 30, k -> cut.f(v(1.3, 1.2, 10.4), v(-0.6, 1.3, 15)));
        cut.to(SNAPS + 14, 40, k -> cut.f(shook(v(1.1, 1.0, -1.9), k, k > 0.3 ? 0.10 * (1.3 - k) : 0), v(-0.8, 1.1, -4.4)));
        cut.to(KNEES + 22, 44, k -> cut.f(v(1.5, 0.75, -2.7), v(-0.8, 0.75, -4.3)));
        cut.to(AGAIN - 14, 40, k -> cut.f(v(0.7, 0.5, -6.6), v(-0.9, 1.1, 2)));
        cut.to(EXPANDS - 4, 26, k -> cut.f(v(0.4 - 0.2 * k, 0.75, -2.0), v(-0.85, 0.85, -4.4)));
        // The second time. One. Two.
        cut.to(FIRST - 6, 66, k -> cut.f(v(0.3, 0.9, 2.2 - 0.4 * k), v(-0.9, 2.7, -5)));
        cut.to(SECOND + 6, 62, k -> cut.f(v(-1.5, 1.2, 1.7 - 0.6 * k), v(-0.9, 2.9, -6)));
        cut.to(SECOND + 20, 24, k -> cut.f(v(-0.3, 0.95, -2.0 - 0.1 * k), v(-0.9, 0.95, -4.4)));
        cut.to(ALIGNS - 3, 40, k -> cut.f(v(-2.2 + 0.7 * k, 2.1, -0.9 - 0.4 * k), v(3.5, 3.8, -8.4)));
        cut.to(ALIGNS + 6, 66, k -> cut.f(shook(v(-0.7, 0.8, 2.2), k, 0.05), v(-0.9, 2.75, -5)));
        cut.to(RUNS - 9, 48, k -> cut.f(v(0.9, 0.5, -1.7 - 0.2 * k), v(-0.9, 1.45, -4.4)));
        // Off the quay.
        cut.to(RUNS + 3, 54, k -> cut.f(shook(v(-4.2, 1.2, 2.0), k, k > 0.6 ? 0.10 : 0.02), v(-0.9, 1.2, -1.5 + 4 * k)));
        cut.to(LEAPS + 1, 58, k -> cut.f(shook(v(-3.9, 1.0, 9 + 10 * k), k, 0.05), v(-0.8, 1.2, 5 + 14 * k)));
        cut.to(SPLASH + 5, 60, k -> cut.f(v(-5.0, -0.7, 27.8), v(-0.5, -0.4 - 1.2 * k, 23.4 + 2.2 * k)));
        cut.to(SHORTED + 5, 42, k -> cut.f(v(-3.6, -1.3, 26.4), v(-0.4, -1.8, 26.1)));
        cut.to(GAS - 10, 40, k -> cut.f(v(1.5, -0.9, 28.8 - 0.3 * k), v(-0.35, -1.75, 25.7)));
        cut.to(GAS + 18, 50, k -> cut.f(v(-2.3, -1.6, 23.3), v(-0.4, -1.9, 26.9)));
        cut.to(CHOKES + 10, 36, k -> cut.f(v(2.9, -1.3, 27.9), v(-0.1 + 1.4 * k, -1.6, 25.5)));
        cut.to(UNDER + 10, 50, k -> cut.f(v(5.4, 0.2, 29.6), v(4.2 + 2.4 * k, -2.1, 25.4)));
        cut.to(UP - 1, 62, k -> cut.f(v(9.9 - 0.4 * k, -5.9, 23.4), v(7.7, -4.0 - 2.3 * k, 25.6)));
        cut.to(HITS + 1, 58, k -> cut.f(v(2.6, -1.4, 31.0), v(6.6 - 5.2 * k, -0.6 + 1.0 * Math.sin(3 * k), 26)));
        cut.to(GRIPS, 48, k -> cut.f(shook(v(0.6, -1.2, 30.2), k, 0.08 * (1 - k)), v(-0.2, -1.7, 26.6)));
        // Take it, then.
        cut.to(VOW - 1, 36, k -> cut.f(shook(v(-0.5, -1.2, 29.7 - 0.2 * k), k, 0.02), v(-0.5, -1.7, 26.6)));
        cut.to(BLAST - 3, 28, k -> cut.f(shook(v(-1.5, -1.15, 24.6), k, 0.01 + 0.03 * k), v(0.15, -1.5, 26.6)));
        cut.to(BLAST + 2, 40, k -> cut.f(v(-0.4, -0.6, 30.6), v(-0.5, -1.7, 26.6)));
        cut.to(QUIET, 70, k -> cut.f(shook(v(1.2, 9.2, 4 - 1.5 * k), k, 0.14 * (1 - k)), v(-0.4, 2.2, 27)));
        cut.to(OUT, 46, k -> cut.f(v(-2.7 + 0.2 * k, -1.25, 22.6), v(-0.9, -1.7, 27.5)));
        // Somebody.
        cut.to(STOPSHORT + 2, 34, k -> cut.f(v(-2.3, -1.5, 22.6), v(-0.95, -1.6, 27.0 - 2.2 * k)));
        cut.to(STOPSHORT + 14, 22, k -> cut.f(v(-1.75, -1.6, 22.3), v(-0.95, -1.45, 24.3)));
        cut.to(END, 46, k -> cut.f(shook(v(-3.5, -1.35, 23.5), k, k > 0.6 ? 0.05 : 0), v(-0.9, -1.5, 23.35)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    List<Line> lines() {
        return List.of(new Line(WALL + 2, SIGN + 2, "Room for one more?", YOU), new Line(SNAPS - 24, SNAPS - 2, "Your song's over.", KASHIMO), new Line(AGAIN + 2, EXPANDS, "One more spin.", YOU),
                new Line(GAS + 6, CHOKES - 2, "Salt water. Breathe in.", KASHIMO), new Line(VOW - 6, BLAST - 2, "Take the arm. Just the arm.", YOU));
    }

    /** Dry, and older than he looks. */
    @Override
    Voice voice(int color) {
        return color == KASHIMO ? new Voice("soft", 0.8f, 0.06f) : super.voice(color);
    }

    @Override
    void hud(GuiGraphicsExtractor g, Font font, float t, int w, int h) {
        // (One white frame for what is too bright to be anything else.)
        float white = Math.max(SanctumHud.window(t, JACKPOT - 1, JACKPOT + 9, 1, 8), Math.max(SanctumHud.window(t, ALIGNS - 1, ALIGNS + 10, 1, 9), SanctumHud.window(t, BLAST - 2, BLAST + 9, 2, 9)));
        g.fill(0, 0, w, h, SanctumHud.tint(0.9f * white, 0xFFFFFF));
    }

    @Override
    float black(float t) {
        return t < 12 ? 1 - t / 12 : t >= LAST + 3 ? 1 : 0;
    }
}
