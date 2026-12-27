package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.render.BladeTrail;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LessonLayer;
import dev.rick.jjk.client.render.YutaGear;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Script;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.LastCrossing.*;

/** What moves in "The Final Draw": ash, that stops; what gathers on a blade; one line of light down an avenue; and a sword on the ground. */
final class LastCrossingScene extends Scene {
    static final Scene IT = new LastCrossingScene();
    private static final float[] PALE = {0.55f, 0.8f, 1f};
    private static final BlockState[] BITS = {Blocks.ANDESITE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState()};

    private LastCrossingScene() {}

    // ---------------------------------------------------------------- them

    private static boolean hall(float t) {
        return t >= HALL && t < BACK;
    }

    @Override
    int worn(float t) {
        return PoseKeys.NEW_SHADOW | PoseKeys.KATANA | (t >= FALLS ? PoseKeys.BLADE_HIDDEN : 0);
    }

    @Override
    LessonLayer.Marks marks(float t) {
        if (hall(t)) return null;
        // (The eyes: heavy at first; shut, on the word; and at the end.)
        float lids = t < BACK ? 0.34f : t < BACK + 44 ? 0.34f * (1 - Mth.clamp((t - BACK - 24) / 16, 0, 1)) : 0;
        float vow = Mth.clamp((t - HUSHED + 6) / 10, 0, 1) * (1 - Mth.clamp((t - GATHER - 62) / 6, 0, 1));
        float last = 0.5f * Mth.clamp((t - FALLS - 20) / 30, 0, 1) + 0.5f * Mth.clamp((t - END + 26) / 10, 0, 1);
        float shut = Math.max(Math.max(lids, vow), Math.max(last, blink(t)));
        return new LessonLayer.Marks(0.55f, 0, shut, shut, false);
    }

    private static float blink(float t) {
        for (int b : new int[] {58, 131, 222, SHEATHE + 60, SIGHT + 40}) if (t >= b && t < b + 6) return 1 - Math.abs(t - b - 3) / 3;
        return 0;
    }

    /** (The sword is on them, or in their hand: {@link #worn}. This one teaches, and gives nothing.) */
    @Override
    ItemStack holding(float t) {
        return ItemStack.EMPTY;
    }

    @Override
    List<Person> people() {
        return List.of(new Person("crossing_foe", false, t -> hall(t) ? new Vec3(0, -40, 0) : foe(t), dev.rick.jjk.sanctum.LastCrossing::foeYaw,
                List.of(new Script.Cue(0, "foe_stroll"), new Script.Cue(THERE, "foe_stand"), new Script.Cue(MEET - 1, "foe_catch"), new Script.Cue(FLUNG - 1, "foe_shove"), new Script.Cue(1012, "foe_stroll")),
                t -> ItemStack.EMPTY));
    }

    @Override
    long hour(float t) {
        if (hall(t)) return t < HALL + 24 ? 800 : t < HALL + 48 ? 6000 : 11600;
        return 12300;
    }

    @Override
    Sky sky(float t) {
        if (hall(t)) return t < HALL + 24 ? new Sky(0xF8E4C0, 0xA8C8E8, 0xFFEED0, 0.7f) : t < HALL + 48 ? new Sky(0xD8ECFF, 0x68A8E8, 0xFFFFFF, 0.8f) : new Sky(0xF8B878, 0x9080B0, 0xFFC890, 0.75f);
        float k = Mth.clamp((t - HUSHED) / 60, 0, 1) * (1 - Mth.clamp((t - BROKEN) / 30, 0, 1));
        return new Sky(0xB88870, 0x4C5268, 0xE8CCB8, 0.62f - 0.24f * k);
    }

    // ---------------------------------------------------------------- drawn

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (hall(t)) return;
        ash(c, ps, cam, level, s, t);
        stones(c, ps, cam, level, s, t);
        if (t >= GATHER && t < BROKEN) blade(c, ps, cam, t);
        if (t >= GATHER && t < SHEATHE) gather(c, ps, cam, s, t);
        if (t >= RING && t < BROKEN) circle(c, ps, cam, s, t);
        if (t >= MEET - 2 && t < BROKEN + 40) line(c, ps, cam, s, t);
        if (t >= MEET && t < BROKEN + 30) palm(c, ps, cam, s, t);
        if (t >= FALLS) sword(c, ps, cam, level, s, t);
    }

    private static void at(PoseStack ps, Vec3 cam, Stage s, Vec3 where) {
        Vec3 w = s.at(where);
        ps.pushPose();
        ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
    }

    /** How far time has gone for what hangs in the air: it stops, for as long as the vow holds. */
    private static float air(float t) {
        float from = HUSHED - 14;
        if (t < from) return t;
        float k = Math.min(28, t - from), held = from + k - k * k / 56;
        return t < MEET + 24 ? held : held + (t - MEET - 24);
    }

    private static void ash(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Random r = new Random(5);
        float go = air(t);
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.at(0, 3, 0)));
        for (int i = 0; i < 130; i++) {
            double x = -8 + 16 * r.nextDouble(), z = -8 + 26 * r.nextDouble(), top = 8 * r.nextDouble(), v = 0.012 + 0.012 * r.nextDouble(), ph = r.nextDouble() * 6.28;
            double y = ((top - v * go) % 8 + 8) % 8;
            Vec3 p = new Vec3(x + 0.6 * Math.sin(go * 0.03 + ph), y, z + 0.5 * Math.cos(go * 0.024 + ph));
            // What went down the avenue took the ones in its way with it.
            float k = t - MEET;
            if (k > 0 && Math.abs(p.x) < 2.6 && k < 40) p = p.add(Math.signum(p.x) * 1.4 * (1 - Math.exp(-k / 4)), 0, 0);
            ScenePieces.leaf(c, ps, cam, s, p, new Quaternionf().rotationYXZ((float) (ph + go * 0.03), (float) Math.sin(go * 0.05 + ph), (float) ph), 0.018f + 0.016f * r.nextFloat(), light, i % 5 == 0 ? 0xFFFFB070 : 0xFF6A6460);
        }
    }

    /** Small stones round them come off the ground and hang there; and drop, once it is over. */
    private static void stones(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t < GATHER + 20 || t > BROKEN + 40) return;
        Random r = new Random(8);
        for (int i = 0; i < 26; i++) {
            double a = r.nextDouble() * 6.283, d = 1.5 + 2.6 * r.nextDouble(), h = 0.3 + 1.5 * r.nextDouble(), late = 50 * r.nextDouble();
            float up = Mth.clamp((t - GATHER - 20 - (float) late) / 60, 0, 1), down = Math.max(0, t - BROKEN);
            double y = h * up * up * (3 - 2 * up) + 0.04 * Math.sin(t * 0.09 + a) * up - 0.03 * down * down;
            if (y < 0.03) y = 0.03;
            float turn = (t - GATHER) * 0.02f * (i % 2 == 0 ? 1 : -1);
            ScenePieces.bit(c, ps, cam, level, s, BITS[i % 3], new Vec3(d * Math.cos(a), y + 0.04, d * Math.sin(a)), new Quaternionf().rotationXYZ(turn + i, turn * 1.4f, i), 0.07f + 0.09f * r.nextFloat(), BlockPos.containing(s.at(0, 1, 0)));
        }
    }

    private static float strength(float t) {
        return Mth.clamp((t - GATHER) / 120, 0, 1) * (1 - Mth.clamp((t - BROKEN + 6) / 8, 0, 1));
    }

    /** What the blade carries: a line of light down its edge, and little hairs of it off it. */
    private static void blade(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float t) {
        var me = Minecraft.getInstance().player;
        Vec3[] e = me == null ? null : BladeTrail.edge(me.getId());
        float a = strength(t);
        if (e == null || a <= 0) return;
        Vector3f[] p = new Vector3f[e.length];
        for (int i = 0; i < p.length; i++) p[i] = e[i].subtract(cam).toVector3f();
        Vector3f eye = new Vector3f();
        float beat = 0.85f + 0.15f * Mth.sin(t * 0.5f);
        Glow.strip(c, ps, p, 0.34f * a * beat, PALE[0], PALE[1], PALE[2], 0.42f * a, eye);
        Glow.strip(c, ps, p, 0.12f * a, 0.8f, 0.93f, 1f, 0.9f * a, eye);
        Glow.strip(c, ps, p, 0.045f, 1f, 1f, 1f, a, eye);
        Random r = new Random((long) (t / 2) * 31);
        for (int i = 0; i < 5; i++) {
            Vector3f q = p[1 + r.nextInt(p.length - 2)];
            Vector3f to = new Vector3f(q).add((r.nextFloat() - 0.5f) * 0.7f, (r.nextFloat() - 0.3f) * 0.7f, (r.nextFloat() - 0.5f) * 0.7f);
            Glow.bolt(c, ps, q, to, 0.02f, 0.7f, 0.9f, 1f, 0.8f * a, (long) (t / 2) * 7 + i);
        }
    }

    /** It comes up out of the ground in turns round them, and in to the blade; and a band of it shuts round each wrist: that is the vow. */
    private static void gather(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        Vec3 me = SCRIPT.hero(t);
        float a = strength(t) * (1 - Mth.clamp((t - SHEATHE + 14) / 14, 0, 1));
        at(ps, cam, s, me);
        Vector3f eye = cam.subtract(s.at(me)).toVector3f();
        for (int i = 0; i < 7; i++) {
            float ph = (t * 0.016f + i / 7f) % 1;
            Vector3f[] p = new Vector3f[18];
            for (int j = 0; j < p.length; j++) {
                float k = Mth.clamp(ph - 0.24f + 0.24f * j / (p.length - 1), 0, 1);
                double turn = i * 2.4 + k * 7.5, d = 2.5 * Math.pow(1 - k, 1.4) + 0.08;
                p[j] = new Vector3f((float) (d * Math.cos(turn)), 0.05f + 2.5f * k, (float) (d * Math.sin(turn)) + 0.5f * k);
            }
            Glow.strip(c, ps, p, 0.09f, PALE[0], PALE[1], PALE[2], 0.55f * a, eye);
            Glow.strip(c, ps, p, 0.025f, 1, 1, 1, 0.8f * a, eye);
        }
        ps.popPose();
        var who = Minecraft.getInstance().player;
        float shut = Mth.clamp((t - GATHER - 40) / 24, 0, 1), show = shut * (1 - Mth.clamp((t - SHEATHE + 20) / 16, 0, 1));
        if (who == null || show <= 0) return;
        for (int hand = 0; hand < 2; hand++) {
            Matrix4f m = HandPos.handWorld(who, 1, hand == 0);
            if (m == null) continue;
            Vector3f o = m.transformPosition(new Vector3f(0, -0.06f, 0)), y = m.transformDirection(new Vector3f(0, 1, 0)).normalize();
            float rad = 0.17f + 0.6f * (1 - shut) * (1 - shut), flash = 1 + 1.4f * Math.max(0, 1 - Math.abs(t - GATHER - 65) / 8);
            ps.pushPose();
            ps.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
            ps.rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), y));
            Glow.ring(c, ps, rad, 0.09f * flash, 1f, 0.82f, 0.5f, 0.7f * show);
            Glow.ring(c, ps, rad, 0.025f, 1f, 1f, 1f, show);
            ps.popPose();
        }
    }

    private static void circle(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        float k = Mth.clamp((t - RING) / 26, 0, 1), r = 2.6f * (1 - (1 - k) * (1 - k) * (1 - k));
        float a = Mth.clamp((t - RING) / 14, 0, 1) * (1 - Mth.clamp((t - MEET) / 14, 0, 1)) * (0.85f + 0.15f * Mth.sin(t * 0.3f));
        if (a <= 0) return;
        at(ps, cam, s, new Vec3(0, 0.03, 0));
        Glow.ring(c, ps, r, 0.06f, 0.92f, 0.98f, 1f, a);
        Glow.ring(c, ps, r, 0.5f, PALE[0], PALE[1], PALE[2], 0.42f * a);
        Glow.ring(c, ps, r * 0.9f, 0.02f, PALE[0], PALE[1], PALE[2], 0.6f * a);
        float go = (t - RING) % 22 / 22;
        // (Inward, this time.)
        if (t > RING + 26) Glow.ring(c, ps, r * (1 - go), 0.14f, PALE[0], PALE[1], PALE[2], 0.4f * go * a);
        ps.popPose();
    }

    /** The bright line of it down the avenue, from where they stood to where it stopped. */
    private static void line(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        float k = t - MEET, a = k < 0 ? 0.6f : (float) Math.exp(-k / 16);
        if (a < 0.02f) return;
        Vec3 from = new Vec3(0, 1.15, -0.5);
        at(ps, cam, s, from);
        Vector3f eye = cam.subtract(s.at(from)).toVector3f();
        float yaw = (float) Math.toRadians(-s.yaw()), to = (float) (FAR - 0.6 + 0.5);
        for (int i = 0; i < 9; i++) {
            float off = (i - 4) * 0.13f, up = (i * 5 % 9 - 4) * 0.05f, wide = i == 4 ? 0.3f : 0.05f;
            Vector3f[] p = new Vector3f[14];
            for (int j = 0; j < p.length; j++) {
                float q = j / 13f;
                p[j] = new Vector3f(off * (1 - q) * (1 + k * 0.03f), up * (1 - q), to * q).rotateY(yaw);
            }
            Glow.strip(c, ps, p, wide * (0.5f + 0.5f * a), PALE[0], PALE[1], PALE[2], 0.8f * a, eye);
            Glow.strip(c, ps, p, wide * 0.3f * a, 1, 1, 1, a, eye);
        }
        ps.popPose();
    }

    private static final Vec3 PALM = new Vec3(0.05, 0.92, FAR - 0.7);

    /** Where it met a hand: it pours round it, and gets thinner, and that is all it does. */
    private static void palm(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        float k = t - MEET, press = k < 6 ? k / 6 : 1 - Mth.clamp((k - 6) / (BROKEN - MEET - 6), 0, 1) * 0.8f, gone = t >= BROKEN ? 1 - Mth.clamp((t - BROKEN) / 6, 0, 1) : 1;
        at(ps, cam, s, PALM);
        Quaternionf face = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        Glow.halo(c, ps, face, 0.9f * press * gone + (k < 5 ? 2.4f * (1 - k / 5) : 0), 0.7f, 0.9f, 1f, 0.8f * press * gone);
        float yaw = (float) Math.toRadians(-s.yaw());
        Vector3f eye = cam.subtract(s.at(PALM)).toVector3f();
        Random r = new Random((long) (t / 1.5f));
        if (gone > 0) for (int i = 0; i < 16; i++) {
            double a = r.nextDouble() * 6.283, l = (0.5 + 1.5 * r.nextDouble()) * press;
            // (Few and long: where many short ones meet, one sees every joint.)
            Vector3f[] p = new Vector3f[7];
            for (int j = 0; j < p.length; j++) {
                float u = 0.06f + 0.94f * j / (p.length - 1);
                // Round the hand and away behind it.
                p[j] = new Vector3f((float) (Math.cos(a) * l * u), (float) (Math.sin(a) * l * u), (float) (0.9 * l * u * u * u)).rotateY(yaw);
            }
            Glow.strip(c, ps, p, 0.035f, 0.75f, 0.92f, 1f, 0.9f * press * gone, eye);
        }
        ps.popPose();
        // And then it comes apart, into nothing in particular.
        if (t >= BROKEN) {
            Random q = new Random(77);
            float d = t - BROKEN;
            for (int i = 0; i < 70; i++) {
                double a = q.nextDouble() * 6.283, b = q.nextDouble() * 3.14, v = 0.25 + 1.6 * q.nextDouble();
                double out = v * (1 - Math.exp(-d / 7));
                Vec3 p = PALM.add(out * Math.cos(a) * Math.sin(b), out * Math.cos(b) - 0.0009 * d * d, out * Math.sin(a) * Math.sin(b));
                at(ps, cam, s, p);
                Glow.halo(c, ps, face, 0.05f + 0.05f * q.nextFloat(), 0.7f, 0.9f, 1f, 0.9f * (1 - d / 30));
                ps.popPose();
            }
        }
    }

    /** The sword, that nobody will pick up: out of the hand, once over the road, and still. */
    private static void sword(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Vec3 me = SCRIPT.hero(t), from = me.add(-0.12, 0.72, 0.5), to = me.add(-0.1, 0.05, 0.85);
        float k = Mth.clamp((t - FALLS) / 7, 0, 1), hop = Mth.clamp((t - FALLS - 7) / 6, 0, 1);
        Vec3 p = from.lerp(to, k).add(0, (from.y - to.y) * (k - k * k) + 0.09 * Math.sin(Math.PI * hop), 0);
        // It lies on its side, its point off to the left of them.
        Quaternionf held = new Quaternionf().rotationY(-0.7f).rotateX(0.12f), lies = new Quaternionf().rotationY(-1.15f).rotateX(-0.06f).rotateZ((float) Math.PI / 2);
        Quaternionf turn = held.slerp(lies, k * k).rotateX(0.16f * (float) Math.sin(Math.PI * hop));
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.at(to.add(0, 0.6, 0))));
        at(ps, cam, s, p);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(180 - s.yaw())).mul(turn));
        c.submitCustomGeometry(ps, YutaGear.TYPE, (pose, b) -> YutaGear.miwaKatana(pose, b, light, true));
        ps.popPose();
    }

    // ---------------------------------------------------------------- tick by tick

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y + 1, at.z, ModSounds.get(name), volume, pitch);
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        var r = level.getRandom();
        Vec3 me = SCRIPT.hero(t), foe = foe(t), ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        if (hall(t)) {
            for (int i = 0; i < 3; i++) {
                if (at(was, t, HALL + 24 * i + 9)) mod(level, s, me, "miwa_swing", 0.8f, 0.95f + 0.08f * i);
                if (at(was, t, HALL + 24 * i + 14)) ScenePieces.play(level, s, 0, 0, 44, SoundEvents.WOOD_STEP, 0.6f, 0.9f);
                if (at(was, t, HALL + 24 * i + 1)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), 8 + 4 * i, 0.5f);
            }
            return;
        }
        // One's steps, that are all there is to hear; a wind; two low notes under it.
        if ((t < THERE || t > 1024) && t % 15 == 7) ScenePieces.play(level, s, foe.x, 0, foe.z, SoundEvents.DEEPSLATE_STEP, t < THERE ? 1f : 0.6f, 0.62f);
        if (t < HUSHED && t % 90 == 5) ScenePieces.play(level, s, 0, 6, 8, SoundEvents.ELYTRA_FLYING, 0.12f, 0.5f);
        if (t < HUSHED && t % 40 == 10) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), t % 80 == 10 ? 1 : 0, 0.55f);
        if (t < BACK && t % 26 == 12) ScenePieces.play(level, s, me.x, 1.5, me.z, SoundEvents.PLAYER_BREATH, 0.25f, 1.3f);
        if (at(was, t, LOOK + 6)) mod(level, s, me, "miwa_line", 0.4f, 1.2f);
        if (at(was, t, BACK + 10)) ScenePieces.play(level, s, 0, 1.2, 0, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.7f, 0.8f);
        if (at(was, t, RAISE + 10)) mod(level, s, me, "miwa_draw", 0.4f, 0.8f);
        if (at(was, t, HUSHED)) ScenePieces.play(level, s, 0, 2, 0, SoundEvents.BEACON_DEACTIVATE, 0.35f, 0.5f);
        if (at(was, t, GATHER)) mod(level, s, me, "miwa_abs_start", 0.7f, 1f);
        if (at(was, t, GATHER + 64)) {
            ScenePieces.play(level, s, 0, 1.6, 0, SoundEvents.CHAIN_PLACE, 0.8f, 0.6f);
            ScenePieces.play(level, s, 0, 1.6, 0, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.6f, 0.7f);
        }
        if (t > GATHER && t < SHEATHE && (t - GATHER) % 40 == 20) mod(level, s, me, "miwa_abs_pulse", 0.6f, 0.8f + (t - GATHER) / 400f);
        if (at(was, t, SHEATHE + 29)) mod(level, s, me, "miwa_draw", 0.4f, 0.7f);
        if (at(was, t, SHEATHE + 41)) mod(level, s, me, "miwa_sheath", 1f, 0.9f);
        if (at(was, t, RING)) mod(level, s, me, "miwa_abs_open", 0.8f, 1f);
        if (t >= RING + 20 && t < GO && (t - RING) % (t < GO - 24 ? 16 : 10) == 4) ScenePieces.play(level, s, 0, 1, 0, SoundEvents.WARDEN_HEARTBEAT, 0.9f, 0.9f);
        if (at(was, t, GO + 4)) mod(level, s, me, "miwa_abs_release", 1f, 1f);
        if (at(was, t, MEET - 1)) mod(level, s, me, "miwa_m1_draw", 1f, 0.9f);
        if (at(was, t, MEET)) {
            mod(level, s, foe, "miwa_abs_boom", 1f, 1f);
            mod(level, s, foe, "miwa_parry", 1f, 0.6f);
            for (int i = 0; i < 60; i++) {
                int side = i % 2 * 2 - 1;
                Vec3 p = s.at(side * 0.5, 0.1, r.nextDouble() * 12), v = s.at(new Vec3(side * (0.2 + 0.3 * r.nextDouble()), 0, 0)).subtract(s.at(Vec3.ZERO));
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, BITS[i % 3]), p.x, p.y, p.z, v.x * 8, 1 + 3 * r.nextDouble(), v.z * 8);
                if (i % 2 == 0) level.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, v.x, 0.03, v.z);
            }
        }
        if (t > MEET + 4 && t < BROKEN && t % 12 == 0) mod(level, s, foe, "miwa_deflect_loop", 0.5f * (1 - (t - MEET) / 160f), 0.8f);
        if (at(was, t, BROKEN)) {
            mod(level, s, foe, "miwa_abs_shatter", 0.8f, 1f);
            ScenePieces.play(level, s, foe.x, 1.3, foe.z, SoundEvents.GLASS_BREAK, 0.5f, 0.7f);
        }
        if (at(was, t, FLUNG)) ScenePieces.play(level, s, foe.x, 1.3, foe.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.9f, 0.7f);
        if (at(was, t, LANDS)) ScenePieces.play(level, s, me.x, 0, me.z, SoundEvents.GRAVEL_BREAK, 1f, 0.7f);
        if (t >= LANDS && t < LANDS + 12) for (int i = 0; i < 3; i++) {
            Vec3 p = s.at(me.add((r.nextDouble() - 0.5) * 0.5, 0.08, 0.3));
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, BITS[2]), p.x, p.y, p.z, 0, 0.12, 0);
        }
        if (at(was, t, FALLS + 7)) {
            mod(level, s, me, "miwa_scabbard_hit", 0.7f, 1.5f);
            ScenePieces.play(level, s, me.x, 0, me.z + 0.8, SoundEvents.CHAIN_FALL, 1f, 1.3f);
        }
        if (at(was, t, FALLS + 13)) ScenePieces.play(level, s, me.x, 0, me.z + 0.8, SoundEvents.CHAIN_FALL, 0.5f, 1.6f);
        if (at(was, t, FALLS + 40)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), 8, 0.35f);
        if (at(was, t, FALLS + 62)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), 5, 0.3f);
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
        // The avenue, and how small they are in it; somebody coming; the face.
        cut.to(62, 56, k -> cut.f(v(3.4 - 1.2 * ease(k), 6.2 - 3.4 * ease(k), -8.2 + 1.8 * ease(k)), v(0, 1.6, 6)));
        cut.to(112, 34, k -> cut.f(v(0.75, 0.5 + 0.1 * k, -1.7), v(-0.05, 1.35, 9)));
        cut.to(158, 34, k -> cut.f(v(-0.75 + 0.2 * k, 1.46, 1.75), v(0, 1.45, 0)));
        cut.to(LOOK, 32, k -> cut.f(v(0.5, 0.75, FAR - 3.2 + 0.2 * k), v(0, 1.35 + 0.1 * k, FAR)));
        cut.to(HALL, 34, k -> cut.f(v(0.75 - 0.1 * k, 1.85 - 0.05 * k, 1.35), v(-0.05, 1.1, 0.35)));
        // Morning; noon; evening.
        cut.to(HALL + 24, 44, k -> cut.f(v(2.6, 1.2, 46.4 - 0.3 * k), v(0, 1.25, 44.2)));
        cut.to(HALL + 48, 40, k -> cut.f(v(-3.2 + 0.3 * k, 1.5, 44.6), v(0, 1.25, 44.3)));
        cut.to(BACK, 46, k -> cut.f(v(0.9, 2.2 - 0.2 * k, 41.2), v(0, 1.2, 45)));
        cut.to(BACK + 26, 28, k -> cut.f(v(1.0 - 0.1 * k, 1.12, 1.25), v(0, 0.86, 0.42)));
        cut.to(RAISE, 30, k -> cut.f(v(0.6 - 0.2 * k, 1.42, 1.7 - 0.2 * k), v(0, 1.42, 0.05)));
        // Up it goes; everything stands still; the word; it comes.
        cut.to(RAISE + 58, 46, k -> cut.f(v(-1.9 + 0.3 * k, 0.7, 2.5 - 0.2 * k), v(0, 1.3 + 0.35 * ease(k), 0.1)));
        cut.to(GATHER + 58, 32, k -> cut.f(v(0.75 - 0.12 * k, 1.55, 1.75 - 0.15 * k), v(0.02, 1.52, 0.1)));
        cut.to(GATHER + 84, 30, k -> cut.f(v(-1.35, 1.35, 1.35 - 0.1 * k), v(0, 1.18, 0.4)));
        cut.to(SHEATHE - 20, 54, k -> {
            double a = Math.toRadians(35 + 95 * ease(k)), d = 4.4 - 0.7 * k;
            return cut.f(v(d * Math.cos(a), 0.7 + 0.9 * k, d * Math.sin(a)), v(0, 1.45, 0.1));
        });
        cut.to(SHEATHE + 8, 32, k -> cut.f(v(0.6, 0.9, FAR - 2.6), v(0, 1.5, FAR)));
        // Away with it; down; what goes out round them; the hand.
        cut.to(RING - 6, 42, k -> cut.f(v(1.9 - 0.2 * k, 1.05, 1.7), v(0.05, 0.95, 0.1)));
        cut.to(RING + 28, 50, k -> cut.f(v(-3.5 + 0.3 * k, 1.9 - 0.4 * k, 3.0), v(0, 0.55, 0.1)));
        cut.to(GO - 20, 26, k -> cut.f(v(-0.95 + 0.2 * ease(k), 0.8, 1.6 - 0.15 * k), v(0.05, 0.62, 0.3)));
        cut.to(GO + 4, 26, k -> cut.f(v(0.35, 0.95, 1.95 - 0.1 * k), v(0, 0.98, 0.1)));
        // Gone; the whole avenue of it; and what came of it.
        cut.to(MEET + 22, 60, k -> cut.f(v(5.0 + 0.2 * k, 1.7, 3.6 + 0.4 * k), v(0, 1.1, 6.0)));
        cut.to(SEEN + 6, 40, k -> cut.f(v(-2.6 + 0.2 * k, 1.2, FAR - 1.7), v(0, 1.05, FAR - 1.1)));
        cut.to(SEEN + 44, 28, k -> cut.f(v(1.0 - 0.1 * k, 1.3, FAR - 1.9), v(0.0, 1.3, FAR - 0.2)));
        cut.to(BROKEN - 4, 30, k -> cut.f(v(0.85, 1.35, FAR - 0.7 - 0.05 * k), v(0.0, 1.1, FAR - 2.2)));
        cut.to(LANDS + 22, 56, k -> cut.f(v(3.9, 0.8, 4.4 - 0.9 * ease(k)), v(0, 1.0, 5.6 - 3.8 * ease(Math.min(1, k * 1.3)))));
        cut.to(SIGHT + 34, 42, k -> cut.f(v(-1.35 - 0.1 * k, 1.75, -0.6), v(0.15, 1.1, 5.2)));
        cut.to(LOOSE - 26, 32, k -> cut.f(v(0.62 - 0.08 * k, 1.36, 3.15), v(0, 1.38, 1.65)));
        // The hand; what it lets go of; the hand; and the face.
        cut.to(FALLS + 3, 26, k -> cut.f(v(1.2, 1.35, 2.3 + 0.05 * k), v(-0.15, 0.78, 2.1)));
        cut.to(FALLS + 28, 40, k -> cut.f(v(1.05, 0.95, 3.5 - 0.1 * k), v(-0.15, 0.1, 2.45)));
        cut.to(FALLS + 56, 24, k -> cut.f(v(0.7 - 0.05 * k, 1.12, 3.05), v(-0.1, 0.82, 2.05)));
        cut.to(END, 30, k -> cut.f(v(0.35 - 0.05 * k, 1.3, 3.55 - 0.3 * k), v(0, 1.42, 1.65)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    List<Line> lines() {
        return List.of(new Line(HUSHED + 6, HUSHED + 40, "One last cut.", YOU), new Line(HUSHED + 46, GATHER + 60, "And I never hold a sword again.", YOU));
    }

    @Override
    float black(float t) {
        if (t < 12) return 1 - t / 12;
        for (int f : new int[] {HALL, BACK}) if (Math.abs(t - f) < 4) return 1 - Math.abs(t - f) / 4;
        return Mth.clamp((t - END + 14) / 5, 0, 1);
    }
}
