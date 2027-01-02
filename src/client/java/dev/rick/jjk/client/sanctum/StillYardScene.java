package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.render.Pixels;
import dev.rick.jjk.client.fx.Puffs;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.StillYard.*;

/** What moves in "The Simple Swordswoman": wooden dummies and what they are cut into, the log, the circle and the leaves about it. */
final class StillYardScene extends Scene {
    static final Scene IT = new StillYardScene();
    private static final float[] PALE = {0.62f, 0.84f, 1f};

    private final Solid whole = dummy(), log = log();
    /** Of each dummy: what still stands (from its cut on), and what came off. */
    private final List<Solid> stumps = new ArrayList<>();
    private final List<List<Loose>> off = new ArrayList<>();
    private final Solid[] halves;

    private StillYardScene() {
        // Shoulder to hip; up the way it came; level; level and low; and right down the middle.
        cutOne(0, new Vector3f(0, 1.12f, 0), 0.75f, 1, 1.9f);
        cutOne(1, new Vector3f(0, 1.02f, 0), 0.6f, -1, -4.6f);
        cutOne(2, new Vector3f(0, 1.2f, 0), 0.06f, 1, 1.75f);
        cutOne(3, new Vector3f(0, 0.84f, 0), -0.08f, -1, 4.8f);
        double yaw = Math.toRadians(SCRIPT.yaw(CUTS[4]));
        Vector3f right = new Vector3f((float) -Math.cos(yaw), 0, (float) -Math.sin(yaw));
        Solid[] in = whole.cut(new Vector3f(0, 1, 0), right);
        Vec3 o = new Vec3(DUMMIES[4][0], 0, DUMMIES[4][1]);
        Vector3f fwd = new Vector3f((float) -Math.sin(yaw), 0, (float) Math.cos(yaw));
        stumps.add(null);
        off.add(List.of(new Loose(in[0], o, CUTS[4] + 1, new Vec3(-right.x * 0.05, 0.02, -right.z * 0.05), fwd, 1.6f, 0.14f),
                new Loose(in[1], o, CUTS[4] + 1, new Vec3(right.x * 0.055, 0.03, right.z * 0.055), fwd, -1.6f, 0.14f)));
        halves = log.cut(new Vector3f(), new Vector3f(0, 0.7f, 0.7f));
    }

    private static Solid dummy() {
        Solid s = new Solid().post(Solid.WOOD, 8, 0.085f, 0, 0, 0, 1.0f).post(Solid.STAVES, 10, 0.235f, 0, 0, 0.72f, 1.46f).post(Solid.WOOD, 8, 0.075f, 0, 0, 1.46f, 1.56f)
                .post(Solid.STAVES, 10, 0.165f, 0, 0, 1.56f, 1.88f).bar(Solid.WOOD, 8, 0.055f, 1.3f, 0, -0.62f, 0.62f);
        for (float y : new float[] {0.80f, 1.08f, 1.36f}) s.post(Solid.ROPE, 10, 0.25f, 0, 0, y, y + 0.05f);
        s.post(Solid.ROPE, 10, 0.178f, 0, 0, 1.6f, 1.64f);
        return s.bar(Solid.WOOD, 6, 0.06f, 0.05f, 0, -0.3f, 0.3f);
    }

    private static Solid log() {
        Solid s = new Solid().bar(Solid.WOOD, 10, 0.15f, 0, 0, -0.75f, 0.75f);
        return s.bar(Solid.ROPE, 10, 0.165f, 0, 0, -0.5f, -0.4f).bar(Solid.ROPE, 10, 0.165f, 0, 0, 0.4f, 0.5f);
    }

    /** {@code slope}: how steeply the cut runs from their left up to their right. {@code way}: which side what comes off goes to (1: their left). */
    private void cutOne(int i, Vector3f at, float slope, int way, float turned) {
        double yaw = Math.toRadians(SCRIPT.yaw(CUTS[i] + 0.5f));
        Vector3f right = new Vector3f((float) -Math.cos(yaw), 0, (float) -Math.sin(yaw)), fwd = new Vector3f((float) -Math.sin(yaw), 0, (float) Math.cos(yaw));
        Vector3f n = new Vector3f(right).mul(-slope).add(0, 1, 0);
        Solid[] in = whole.cut(at, n);
        stumps.add(in[0]);
        Vec3 v = new Vec3(-right.x * 0.055 * way + fwd.x * 0.035, 0.13, -right.z * 0.055 * way + fwd.z * 0.035);
        off.add(List.of(new Loose(in[1], new Vec3(DUMMIES[i][0], 0, DUMMIES[i][1]), CUTS[i], v, new Vector3f(fwd).mul(way).add(right.x * 0.3f, 0, right.z * 0.3f), turned, 0.22f)));
    }

    // ---------------------------------------------------------------- them

    @Override
    int worn(float t) {
        return PoseKeys.NEW_SHADOW | PoseKeys.KATANA;
    }

    /** (The sword is on them, and in their hand when it is: {@link #worn}.) */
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
        return 700;
    }

    @Override
    Sky sky(float t) {
        // (It grows quiet, and a shade darker, about the circle.)
        float k = Mth.clamp((t - SINK) / 60, 0, 1) * (1 - Mth.clamp((t - FADE) / 60, 0, 1));
        return new Sky(0xF4D9B8, 0x86B0DC, 0xFFEBD0, 0.62f - 0.18f * k);
    }

    // ---------------------------------------------------------------- drawn

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Quaternionf as = new Quaternionf();
        for (int i = 0; i < DUMMIES.length; i++) {
            Vec3 at = new Vec3(DUMMIES[i][0], 0, DUMMIES[i][1]);
            if (t < CUTS[i]) {
                ScenePieces.solid(c, ps, cam, level, s, whole, at, as);
                continue;
            }
            // What is left rocks from it.
            float k = t - CUTS[i], rock = 0.09f * (float) Math.exp(-k / 7) * Mth.sin(k * 1.3f);
            if (stumps.get(i) != null) ScenePieces.solid(c, ps, cam, level, s, stumps.get(i), at, new Quaternionf().rotationX(rock));
            for (Loose l : off.get(i)) l.draw(c, ps, cam, level, s, t);
        }
        for (int[] d : REST) ScenePieces.solid(c, ps, cam, level, s, whole, new Vec3(d[0], 0, d[1]), as);
        log(c, ps, cam, level, s, t);
        if (t > RING - 6 && t < FADE + 40) circle(c, ps, cam, s, t);
        leaves(c, ps, cam, level, s, t);
    }

    /** Time as the log has it: all but stopped for as long as it is being cut. */
    private static float slow(float t) {
        float k = t - MEET;
        return k < 0 ? k : k < 15 ? 0.16f * k : 2.4f + (k - 15);
    }

    private void log(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Quaternionf along = new Quaternionf().rotationY((float) Math.PI / 2);
        double meets = SCRIPT.hero(MEET).z + 1.7;
        if (t < MEET) {
            float k = Mth.clamp((t - LAUNCH) / (MEET - LAUNCH), 0, 1), creak = t > LAUNCH - 26 && t < LAUNCH ? 1 : 0;
            // (Drawn back before it goes.)
            double back = 0.4 * Mth.clamp((t - LAUNCH + 26) / 22, 0, 1) * (1 - Mth.clamp((t - LAUNCH) / 2, 0, 1));
            Vec3 at = new Vec3(LOG.x + 0.008 * creak * Math.sin(t * 4.1), LOG.y, Mth.lerp(k * (0.55 + 0.45 * k), LOG.z, meets) + back);
            ScenePieces.solid(c, ps, cam, level, s, log, at, new Quaternionf(along).rotateX(k * 1.2f));
            if (t < LAUNCH) for (double z : new double[] {-0.45, 0.45}) rope(c, ps, cam, level, s, at.add(0, 0.12, z), new Vec3(LOG.x, 2.1, LOG.z + z));
            return;
        }
        float k = slow(t);
        for (int i = 0; i < 2; i++) {
            int w = i == 0 ? -1 : 1;
            // Past them on either side, and down behind.
            Loose l = new Loose(halves[i], new Vec3(LOG.x, LOG.y, meets), 0, new Vec3(0, 0.02 + 0.03 * w, 0), new Vector3f(w, 0.35f * w, 0), 0, 0.08f);
            double g = 0.03, y = Math.max(0.09, LOG.y + (0.03 + 0.05 * w) * k - g * 0.5 * k * k), land = 9 + 2 * w;
            double run = Math.min(k, land + 4), x = LOG.x + w * 0.085 * run, z = meets - 0.42 * Math.min(k, land) - Math.max(0, run - land) * 0.2;
            float roll = w * 0.16f * Math.min(k, (float) land + 2), pitch = w * 0.05f * Math.min(k, (float) land);
            ScenePieces.solid(c, ps, cam, level, s, l.what(), new Vec3(x, y, z), new Quaternionf(along).rotateZ(y <= 0.1 ? 0 : pitch).rotateX(roll));
        }
    }

    private static final Solid ROPE = new Solid().post(Solid.ROPE, 5, 0.018f, 0, 0, 0, 1);

    private static void rope(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        ScenePieces.solid(c, ps, cam, level, s, ROPE, a, new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d.toVector3f()).scale(1).normalize());
    }

    private static float reach(float t) {
        float k = Mth.clamp((t - RING) / 34, 0, 1);
        return (float) CIRCLE * (1 - (1 - k) * (1 - k) * (1 - k));
    }

    private static float strength(float t) {
        float cut = t >= MEET && t < MEET + 12 ? 1 - (t - MEET) / 12 : 0;
        return Mth.clamp((t - RING + 4) / 20, 0, 1) * (1 - Mth.clamp((t - FADE) / 34, 0, 1)) * (0.8f + 0.12f * Mth.sin(t * 0.23f) + 1.2f * cut);
    }

    private static void circle(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        Vec3 w = s.at(SCRIPT.hero(t));
        float r = reach(t), a = strength(t);
        ps.pushPose();
        ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
        ps.translate(0, 0.03, 0);
        Glow.ring(c, ps, r, 0.05f, 0.9f, 0.97f, 1f, 0.95f * a);
        Glow.ring(c, ps, r, 0.34f, PALE[0], PALE[1], PALE[2], 0.34f * a);
        Glow.ring(c, ps, r * 0.93f, 0.02f, PALE[0], PALE[1], PALE[2], 0.5f * a);
        // Now and again one runs out from their feet to the edge of it.
        float k = (t - RING) % 46 / 46;
        if (t > RING + 34 && t < FADE) Glow.ring(c, ps, r * k, 0.12f, PALE[0], PALE[1], PALE[2], 0.3f * (1 - k) * a);
        // The edge stands up a little: a wall of nothing much.
        c.order(2).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
            var b = Pixels.of(soft, 0.16f, 0.2f);
            int n = 72;
            for (int i = 0; i < n; i++) {
                double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
                float h = 0.42f + 0.12f * Mth.sin((float) a0 * 6 + t * 0.12f), f = 0.17f * a;
                float[][] q = {{(float) Math.cos(a0) * r, 0, (float) Math.sin(a0) * r, f}, {(float) Math.cos(a1) * r, 0, (float) Math.sin(a1) * r, f},
                        {(float) Math.cos(a1) * r, h, (float) Math.sin(a1) * r, 0}, {(float) Math.cos(a0) * r, h, (float) Math.sin(a0) * r, 0}};
                for (int j = 0; j < 8; j++) {
                    float[] v = q[j < 4 ? j : 7 - j];
                    b.addVertex(p, v[0], v[1], v[2]).setColor(PALE[0], PALE[1], PALE[2], v[3]);
                }
            }
        });
        ps.popPose();
    }

    /** They lie about the yard; the circle, as it spreads, puts them out to its edge, off the ground, and they go round with it. */
    private static void leaves(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Vec3 me = SCRIPT.hero(Math.max(t, SINK));
        float r = t < RING ? 0 : reach(t), up = strength(t);
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.at(0, 2, 5)));
        Random q = new Random(31);
        for (int i = 0; i < 64; i++) {
            double a = q.nextDouble() * 6.283, d = 0.7 + 4.4 * q.nextDouble(), h = q.nextDouble(), ph = q.nextDouble() * 6.28;
            float size = 0.05f + 0.035f * q.nextFloat();
            double out = r + 0.12 + 0.5 * h, k = d < out ? 1 : 0;
            double pushed = Math.max(d, k * out);
            float air = (float) (k * Math.min(1, up)), go = Math.max(0, Math.min(t, FADE + 34) - RING);
            double turn = a + k * go * 0.011 * (1 + 0.4 * h);
            Vec3 p = me.add(pushed * Math.cos(turn), 0.02 + air * (0.1 + 0.6 * h + 0.06 * Math.sin(t * 0.13 + ph)), pushed * Math.sin(turn));
            ScenePieces.leaf(c, ps, cam, s, p, new Quaternionf().rotationYXZ((float) (ph + k * go * 0.05), air * (float) Math.sin(t * 0.1 + ph), air * (float) Math.cos(t * 0.08 + ph)), size, light,
                    i % 3 == 0 ? 0xFFE8D9A0 : -1);
        }
    }

    // ---------------------------------------------------------------- tick by tick

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y + 1, at.z, ModSounds.get(name), volume, pitch);
    }

    private static final int[] TUNE = {5, 12, 10, 17, 15, 12, 10, 5};

    @Override
    List<Line> lines() {
        return List.of(new Line(150, CUTS[0] - 14, "One more set.", YOU), new Line(SPENT + 24, BACK - 6, "Still too slow...", YOU), new Line(SINK + 6, LAUNCH - 78, "Breathe. Let it come to you.", YOU),
                new Line(HOME + 10, FADE - 2, "...I felt that one.", YOU));
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        if (was < 0) {
            for (int[][] all : new int[][][] {DUMMIES, REST}) for (int[] d : all) for (int y = 0; y < 2; y++) SanctumClient.set(level, s, d[0], y, d[1], Blocks.AIR.defaultBlockState());
            SanctumClient.set(level, s, 0, 1, 12, Blocks.AIR.defaultBlockState());
        }
        var r = level.getRandom();
        Vec3 me = SCRIPT.hero(t), ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        for (int i = 0; i < CUTS.length; i++) if (at(was, t, CUTS[i])) {
            Vec3 d = new Vec3(DUMMIES[i][0], 0, DUMMIES[i][1]);
            chips(level, s, d.add(0, 1.1, 0), 34, 0.16);
            mod(level, s, d, "miwa_cut", 0.9f, new float[] {1f, 1.08f, 0.96f, 1.04f, 0.82f}[i]);
            ScenePieces.play(level, s, d.x, 1, d.z, ModSounds.get("real_wood_break"), 0.9f, 0.7f + 0.1f * i);
            ScenePieces.play(level, s, d.x, 1, d.z, ModSounds.get("real_gravel"), 0.9f, 0.8f);
        }
        for (int i = 0; i < CUTS.length; i++) {
            if (at(was, t, CUTS[i] - 4)) mod(level, s, me, "miwa_swing", 0.8f, 0.9f + 0.06f * i);
            if (at(was, t, CUTS[i] - 8)) mod(level, s, me, "miwa_step", 0.5f, 1.1f);
            if (at(was, t, CUTS[i] + 18)) ScenePieces.play(level, s, DUMMIES[i][0], 0, DUMMIES[i][1], ModSounds.get("real_wood_fall"), 0.8f, 0.9f);
        }
        // Their feet, over the dirt, whenever they go.
        for (int b : new int[] {203, 217, 241, 266, 299}) if (t >= b && t < b + 7) for (int i = 0; i < 3; i++) {
            Vec3 p = s.at(me.add((r.nextDouble() - 0.5) * 0.4, 0.08, (r.nextDouble() - 0.5) * 0.4));
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_MUD.defaultBlockState()), p.x, p.y, p.z, 0, 0.1, 0);
        }
        if (at(was, t, 78) || at(was, t, 122)) ScenePieces.play(level, s, 0, 1.4, 0, ModSounds.get("real_leather"), 0.35f, 1.4f);
        if (at(was, t, 126)) mod(level, s, me, "miwa_draw", 0.3f, 1.5f);
        if (at(was, t, 158)) mod(level, s, me, "miwa_stance", 0.7f, 1.1f);
        if (at(was, t, BACK + 37)) mod(level, s, me, "miwa_swing", 0.5f, 1.3f);
        if (at(was, t, BACK + 60)) mod(level, s, me, "miwa_draw", 0.4f, 0.7f);
        if (at(was, t, BACK + 74)) mod(level, s, me, "miwa_sheath", 0.9f, 1f);
        if (at(was, t, SINK + 14)) mod(level, s, me, "miwa_stance", 0.9f, 0.85f);
        if (at(was, t, RING)) mod(level, s, me, "miwa_abs_open", 0.45f, 1.2f);
        if (t >= RING && t < RING + 34) for (int i = 0; i < 1; i++) {
            double a = r.nextDouble() * 6.283, d = reach(t);
            Vec3 p = s.at(me.add(d * Math.cos(a), 0.08, d * Math.sin(a)));
            Puffs.add(level, ParticleTypes.CLOUD, p.x, p.y, p.z, Math.cos(a) * 0.05, 0.005, Math.sin(a) * 0.05);
        }
        if (at(was, t, LAUNCH - 26)) ScenePieces.play(level, s, LOG.x, 2, LOG.z, ModSounds.get("real_latch"), 0.9f, 0.6f);
        if (at(was, t, LAUNCH)) {
            ScenePieces.play(level, s, LOG.x, 2, LOG.z, ModSounds.get("real_whoosh"), 1f, 0.6f);
            ScenePieces.play(level, s, LOG.x, 2, LOG.z, ModSounds.get("real_cloth"), 1f, 0.7f);
        }
        if (at(was, t, MEET - 2)) mod(level, s, me, "miwa_cross", 0.8f, 1f);
        if (at(was, t, MEET)) {
            mod(level, s, me, "miwa_m1_draw", 1f, 0.95f);
            mod(level, s, me, "miwa_cut", 1f, 0.9f);
            ScenePieces.play(level, s, LOG.x, 1.3, me.z + 1.7, ModSounds.get("real_wood_break"), 1f, 0.6f);
            chips(level, s, new Vec3(LOG.x, LOG.y, me.z + 1.8), 40, 0.12);
        }
        if (at(was, t, MEET + 25)) ScenePieces.play(level, s, 0, 0, 3.2, ModSounds.get("real_wood_fall"), 0.9f, 0.7f);
        if (at(was, t, MEET - 6 + 34)) mod(level, s, me, "miwa_m1_sheath", 0.9f, 1f);
        if (at(was, t, AGAIN + 124)) mod(level, s, me, "miwa_draw", 0.35f, 1.4f);
        if (at(was, t, AGAIN + 160)) mod(level, s, me, "miwa_stance", 0.8f, 0.9f);
        if (at(was, t, LENS)) {
            mod(level, s, me, "miwa_m1_draw", 1f, 1f);
            mod(level, s, me, "miwa_perfect", 0.6f, 1.1f);
        }
        // Somebody a long way off, plucking a string; the wind; a petal or two.
        if (t < 190 && t % 24 == 4 || t > SPENT && t < SINK && t % 30 == 4 || t > AGAIN && t < LENS - 30 && t % 26 == 4) {
            ScenePieces.note(level, ear, ModSounds.get("real_note_string"), TUNE[t / 24 % 8], 0.3f);
            if (t % 3 == 0) ScenePieces.note(level, ear, ModSounds.get("real_note_chime"), TUNE[(t / 24 + 2) % 8] - 5, 0.14f);
        }
        if (t >= 200 && t < 340 && t % 8 == 0) ScenePieces.note(level, ear, ModSounds.get("real_note_drum"), t % 16 == 0 ? 6 : 10, 0.4f);
        if (t % 70 == 10) ScenePieces.play(level, s, 9, 5, 4, ModSounds.get("real_cloth"), 0.8f, 0.8f);
        if (t % 3 == 0) {
            Vec3 p = s.at(r.nextDouble() * 20 - 10, 5 + r.nextDouble() * 3, r.nextDouble() * 18 - 4);
            Puffs.add(level, ParticleTypes.CHERRY_LEAVES, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    private static void chips(ClientLevel level, Stage s, Vec3 at, int n, double speed) {
        var r = level.getRandom();
        Vec3 p = s.at(at);
        for (int i = 0; i < n; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, (i % 3 == 0 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.STRIPPED_OAK_LOG).defaultBlockState()),
                p.x + (r.nextDouble() - 0.5) * 0.5, p.y + (r.nextDouble() - 0.5) * 0.6, p.z + (r.nextDouble() - 0.5) * 0.5,
                (r.nextDouble() - 0.5) * speed * 8, r.nextDouble() * speed * 6, (r.nextDouble() - 0.5) * speed * 8);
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
        // Down over the yard to somebody alone in it; their feet; and all the way up to the face.
        cut.to(76, 55, k -> cut.f(v(-6.8 + 2.4 * ease(k), 5.4 - 2.6 * ease(k), 9.5 - 3.5 * ease(k)), v(0.3, 1.1, 1.2 - 1.2 * k)));
        cut.to(112, 40, k -> cut.f(v(1.7 - 0.5 * ease(k), 0.32, 1.9 - 0.7 * ease(k)), v(0, 0.14 + 0.05 * k, -0.45)));
        cut.to(196, 36, k -> cut.f(v(1.2 - 0.55 * ease(k), 0.32 + 1.28 * ease(k), 1.2 + 0.35 * ease(k)), v(0, 0.2 + 1.4 * ease(k), -0.5)));
        // One; two; three; four; and the last.
        cut.to(221, 58, k -> cut.f(v(2.9 - 0.3 * k, 1.25, 3.3), v(0, 1.1, 1.7 + 0.8 * k)));
        cut.to(245, 54, k -> cut.f(v(-3.9, 1.5, 3.0 + 0.8 * k), v(-1.4, 1.05, 4.4)));
        cut.to(272, 56, k -> cut.f(v(3.1, 0.75, 7.3 - 0.6 * k), v(0.2, 1.15, 5.4)));
        cut.to(304, 60, k -> cut.f(v(-3.6 + 0.8 * k, 2.1 - 0.5 * k, 9.4), v(-0.7, 0.95, 7.2)));
        cut.to(348, 52, k -> cut.f(v(3.3 - 0.3 * ease(k), 0.6 + 0.2 * k, 11.3 - 0.2 * k), v(0.8, 1.15, 9.0)));
        cut.to(400, 58, k -> cut.f(v(-4.6 - 0.8 * k, 3.3, 10.2), v(0.2, 0.7, 7.4)));
        cut.to(BACK, 34, k -> cut.f(v(0.1 + 0.25 * k, 1.5, 10.15 - 0.15 * k), v(0.62, 1.42, 8.35)));
        // Back; the sword away, by the hand that does it; and the face over it.
        cut.to(BACK + 38, 48, k -> cut.f(v(3.4, 1.35, 8.6 - 0.9 * k), v(0.4, 1.0, 7.0)));
        cut.to(BACK + 78, 32, k -> cut.f(v(1.95 - 0.15 * k, 1.18, 7.95), v(0.35, 0.92, 6.85)));
        cut.to(SINK + 6, 30, k -> cut.f(v(0.75 - 0.15 * k, 1.5, 8.45), v(0.3, 1.5, 6.7)));
        // Down; what comes up round their feet; and round it.
        cut.to(RING + 42, 46, k -> cut.f(v(-2.9 - 0.7 * ease(k), 0.4 + 0.35 * k, 8.9 + 0.5 * k), v(0.2, 0.55, 6.7)));
        cut.to(LAUNCH - 30, 48, k -> {
            double a = Math.toRadians(118 - 78 * ease(k)), r = 4.6 - 0.8 * k;
            return cut.f(v(0.3 + r * Math.cos(a), 2.3 - 1.2 * ease(k), 6.7 + r * Math.sin(a)), v(0.3, 0.8, 6.7));
        });
        // It goes.
        cut.to(LAUNCH + 3, 50, k -> cut.f(v(0.3 - 0.15 * k, 1.78, 14.1 + 0.1 * k), v(0.3, 1.02, 7.5)));
        cut.to(MEET + 17, 54, k -> cut.f(v(-3.5 + 0.35 * k, 1.05, 8.1 - 0.35 * k), v(0.35, 1.15, 7.45)));
        cut.to(HOME + 26, 46, k -> cut.f(v(0.9, 0.95, 10.4 - 0.25 * k), v(0.3, 1.0, 6.6)));
        cut.to(AGAIN + 14, 50, k -> cut.f(v(2.9 + 0.5 * k, 0.55 + 1.1 * ease(k), 9.4 + 0.5 * k), v(0.3, 0.75, 6.7)));
        // It isn't enough: what is left of them, over a shoulder; the face; the hand; and again.
        cut.to(AGAIN + 52, 40, k -> cut.f(v(1.35 - 0.1 * k, 1.62, 8.4), v(0.3, 1.45, 6.7)));
        cut.to(AGAIN + 92, 56, k -> cut.f(v(1.35 - 0.5 * k, 2.0, 5.1), v(0.0, 0.7, 9.0)));
        cut.to(AGAIN + 122, 32, k -> cut.f(v(-0.55 + 0.1 * k, 1.12, 8.25), v(0.3, 1.46, 6.75)));
        cut.to(AGAIN + 140, 30, k -> cut.f(v(1.65, 1.15, 7.75), v(0.4, 0.93, 6.85)));
        cut.to(LENS - 40, 38, k -> cut.f(v(-1.15 + 0.3 * k, 1.35, 8.75), v(0.3, 1.25 - 0.15 * ease(k), 6.7)));
        // At whoever is looking.
        cut.to(END, 50, k -> cut.f(v(0.95, 1.5, 9.75 - 0.08 * k), v(0.12, 1.16, 7.1)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    float black(float t) {
        return t < 12 ? 1 - t / 12 : Mth.clamp((t - END + 12) / 4, 0, 1);
    }
}
