package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LessonLayer;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Script;
import dev.rick.jjk.sanctum.SevenPalms;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.SevenPalms.*;

/**
 * What moves in "Seven Palms": two friends, four who are paid not to be; the air in front of a face that nothing gets through; the
 * point everything goes to; and, years on, a pair of dark glasses and a piece of black cloth.
 */
final class SevenPalmsScene extends Scene {
    static final Scene IT = new SevenPalmsScene();
    /** What is lying about to be picked up by it. */
    private static final Block[] LOOSE = {Blocks.BIRCH_PLANKS, Blocks.SAND, Blocks.WOOL.pick(DyeColor.LIGHT_BLUE), Blocks.SMOOTH_QUARTZ, Blocks.JUNGLE_LEAVES, Blocks.WOOL.pick(DyeColor.YELLOW), Blocks.SMOOTH_SANDSTONE, Blocks.JUNGLE_LOG};
    /** Where the oar comes to a stand: just off their left temple. */
    private static final Vec3 SHORT = new Vec3(-0.42, 1.68, 0.08);

    private SevenPalmsScene() {}

    // ---------------------------------------------------------------- them

    @Override
    LessonLayer.Marks marks(float t) {
        return new LessonLayer.Marks(0, 0, 0, 0, t < OFF + 14);
    }

    @Override
    int worn(float t) {
        if (t >= WRAP - 2) return PoseKeys.BLINDFOLD;
        return t >= OFF + 40 ? PoseKeys.AWAKENED : 0;
    }

    @Override
    ItemStack holding(float t) {
        if (t >= OFF + 14 && t < OFF + 60) return ScenePieces.prop("shades");
        return t >= HELD && t < WRAP - 2 ? new ItemStack(Keepsakes.of(Thought.GOJO)) : ItemStack.EMPTY;
    }

    private static Script.Cue cue(int at, String clip) {
        return new Script.Cue(at, clip);
    }

    private static Person someone(String look, boolean slim, dev.rick.jjk.sanctum.Track way, List<Script.Cue> cues) {
        return Person.of(look, slim, way, cues);
    }

    private static final List<Person> PEOPLE = List.of(
            someone("geto_young", false, ONE, List.of(cue(0, "line_stroll_slow"), cue(SWING - 4, "line_wait"), cue(SWING + 22, "line_stroll_slow"), cue(SWING + 50, "shore_amused"))),
            someone("riko", true, TWO, List.of(cue(0, "line_stroll_slow"), cue(SWING - 4, "line_talk"), cue(SWING + 20, "line_stroll_slow"), cue(SWING + 46, "line_wait"), cue(BACK, "line_wave"))),
            someone("kuroi", true, THIRD, List.of(cue(0, "line_stroll_slow"), cue(SWING - 4, "line_wait"))),
            new Person("palm_oar", false, OAR::at, OAR::yaw, List.of(cue(0, "thug_ready"), cue(CHASE, "thug_run"), cue(SWING - 4, "thug_swing"), cue(PULL, "thug_yanked"), cue(LANDS + 6, "thug_down"),
                    cue(LANDS + 90, "thug_ready"), cue(WALK + 10, "thug_back"), cue(FLEE, "thug_run")), t -> t < PULL + 6 ? ScenePieces.prop("oar") : ItemStack.EMPTY),
            someone("palm_net", false, NET, List.of(cue(0, "thug_run"), cue(NEXT + 36, "thug_ready"), cue(DRAW + 8, "thug_dragged"), cue(SHUT, "thug_flung"))),
            someone("palm_three", false, THREE, List.of(cue(0, "thug_ready"), cue(WALK + 16, "thug_back"), cue(FLEE - 6, "thug_run"))),
            someone("palm_four", false, FOUR, List.of(cue(0, "thug_ready"), cue(WALK + 10, "thug_back"), cue(FLEE, "thug_run"))));

    @Override
    List<Person> people() {
        return PEOPLE;
    }

    // ---------------------------------------------------------------- the light

    @Override
    long hour(float t) {
        return t < CUT + 6 ? 4600 : 11400;
    }

    @Override
    Sky sky(float t) {
        return t < CUT + 6 ? new Sky(0xBFE6F4, 0x3F97DC, 0xFFF6E0, 0.95f) : new Sky(0xF8C690, 0x7F9CD0, 0xFFDCB4, 0.8f);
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
        if (t >= STOP - 2 && t < PULL + 4) shortOf(c, ps, cam, s, t, face);
        if (t >= PULL + 5 && t < LANDS + 90) {
            // The oar, that nobody is holding any more.
            float k = Mth.clamp((t - PULL - 5) / 16, 0, 1);
            Vec3 p = new Vec3(-0.6, 1.9, 0.6).lerp(new Vec3(1.7, 0.05, -1.6), k).add(0, 1.1 * Math.sin(Math.PI * k), 0);
            ScenePieces.item(c, ps, cam, level, s, ScenePieces.prop("oar"), p, new Quaternionf().rotationY(0.7f + 5 * k).rotateZ((float) Math.PI / 2 * k + 6.28f * k), 1.05f);
        }
        if (t >= DRAW - 8 && t < GONE) point(c, ps, cam, level, s, t, face);
        sea(c, ps, cam, s, t);
        if (t >= CUT + 6) {
            if (t < HELD) ScenePieces.item(c, ps, cam, level, s, ScenePieces.prop("folded_cloth"), new Vec3(0.86, 1.2, 13.28), new Quaternionf().rotationY(0.25f), 0.4f);
            // (The glasses are put down where it was.)
            if (t >= OFF + 60) ScenePieces.item(c, ps, cam, level, s, ScenePieces.prop("shades"), new Vec3(1.45, 0.98, 13.05), new Quaternionf().rotationY(2.6f), 0.42f);
            sun(c, ps, cam, s);
        }
    }

    /** The air, where the oar is not getting any further: it rings, and rings. */
    private static void shortOf(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t, Quaternionf face) {
        float first = (float) Math.exp(-(t - STOP) / 8), go = 1 - Mth.clamp((t - PULL + 4) / 8, 0, 1);
        at(ps, cam, s, SHORT);
        Glow.halo(c, ps, face, 0.22f + 0.5f * first, 0.6f, 0.82f, 1f, (0.30f + 0.6f * first) * go);
        // Rings, standing across the way it came.
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())).rotateZ((float) Math.PI / 2 - 0.35f));
        for (int i = 0; i < 4; i++) {
            float k = ((t - STOP) / 26f + i / 4f) % 1;
            if (t - STOP < i * 6.5f) continue;
            Glow.ring(c, ps, 0.08f + 0.85f * k, 0.028f + 0.02f * k, 0.6f, 0.85f, 1f, 0.75f * (1 - k) * (1 - k) * go);
        }
        ps.popPose();
    }

    private static void point(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t, Quaternionf face) {
        float in = Mth.clamp((t - DRAW + 8) / 14, 0, 1), pull = draw(t), out = Math.max(0, t - SHUT);
        if (t < SHUT + 3) {
            float r = (0.16f + 0.16f * pull) * in * (1 + 0.05f * Mth.sin(t * 1.1f)) * (t < SHUT - 6 ? 1 : 1 + (t - SHUT + 6) * 0.05f);
            at(ps, cam, s, POINT);
            ScenePieces.blue(c, ps, face, cam.subtract(s.at(POINT)).toVector3f(), r, in, t);
            ps.popPose();
        } else {
            float k = Mth.clamp((t - SHUT - 3) / 14, 0, 1);
            at(ps, cam, s, POINT);
            Glow.halo(c, ps, face, 1 + 4 * k, 0.6f, 0.85f, 1f, 0.8f * (1 - k) * (1 - k));
            ps.pushPose();
            ps.rotate(new Quaternionf().rotationZ(0.35f));
            Glow.ring(c, ps, 0.4f + 7 * k, 0.35f * (1 - k) + 0.05f, 0.65f, 0.88f, 1f, 0.8f * (1 - k));
            ps.popPose();
            ps.popPose();
        }
        // Whatever was lying about: up, along, and round it; and away with the rest.
        BlockPos lit = BlockPos.containing(s.at(POINT.add(0, 1.5, 0)));
        Random r = new Random(404);
        for (int i = 0; i < 46; i++) {
            double a = r.nextDouble() * 6.283, d = 2.5 + 7 * r.nextDouble(), h = r.nextDouble(), w = 0.55 + 1.5 * r.nextDouble();
            float size = 0.08f + 0.24f * r.nextFloat() * r.nextFloat(), late = 0.05f + 0.6f * (float) (d / 9.5) * r.nextFloat(), tilt = (r.nextFloat() - 0.5f) * 1.6f;
            Vec3 from = new Vec3(POINT.x + d * Math.cos(a), 0.05, POINT.z + d * Math.sin(a) * 0.8);
            float k = Mth.clamp((pull > 0 || out > 0 ? (t >= SHUT ? 1 : pull) - late : 0) / 0.34f, 0, 1);
            k = k * k * (3 - 2 * k);
            double b = a + t * (0.10 + 0.10 / w);
            Vec3 ring = POINT.add(w * Math.cos(b), 0.5 * (h - 0.5) + w * Math.sin(b) * Math.sin(tilt), w * Math.sin(b) * Math.cos(tilt));
            Vec3 p = from.lerp(ring, k).add(0, 0.8 * Math.sin(Math.PI * k), 0);
            if (out > 0) {
                Vec3 way = ring.subtract(POINT).normalize().add(0.9, 0.35, -0.35);
                p = ring.add(way.scale(out * 0.42)).add(0, -0.012 * out * out, 0);
                if (p.y < -0.2) continue;
            }
            float spin = t * (0.04f + 0.1f * k + (out > 0 ? 0.2f : 0)) * (k > 0 ? 1 : 0) + i;
            ScenePieces.bit(c, ps, cam, level, s, LOOSE[i % LOOSE.length].defaultBlockState(), p, new Quaternionf().rotationXYZ(spin, i, spin * 0.7f), size, lit);
        }
    }

    /** The sea, which is black in the Hush, in its own colours while it is remembered: cell by cell, the way everything is here. */
    private static void sea(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        boolean late = t >= CUT + 6;
        at(ps, cam, s, Vec3.ZERO);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        c.submitCustomGeometry(ps, RenderTypes.debugQuads(), (p, b) -> {
            float step = 0.5f, tick = Mth.floor(t / 3);
            for (float x = -28; x < 29; x += step) for (float z = -22; z < -7.5f; z += step) {
                float swell = Mth.sin(x * 0.35f + z * 0.8f - tick * 0.16f) + 0.6f * Mth.sin(x * 0.9f - z * 0.5f + tick * 0.11f);
                float shore = -9.5f + 1.1f * Mth.sin((float) Math.floor(x + 0.5f) * 0.21f) + 0.5f * Mth.sin((float) Math.floor(x + 0.5f) * 0.53f + 1), in = shore - z;
                float deep = Mth.clamp(in / 7, 0, 1), k = 0.92f + 0.07f * swell;
                float r = Mth.lerp(deep, 0.36f, 0.08f) * k, g = Mth.lerp(deep, 0.80f, 0.44f) * k, bl = Mth.lerp(deep, 0.82f, 0.74f) * k;
                if (late) {
                    r = r * 0.6f + 0.40f * k;
                    g = g * 0.72f + 0.10f;
                    bl *= 0.72f;
                }
                // (The light on it, and the edge where it runs out.)
                if (swell > 1.42f || in < 0.9f + 0.35f * swell && in > 0.1f) {
                    r = r * 0.35f + 0.62f;
                    g = g * 0.35f + 0.61f;
                    bl = bl * 0.35f + (late ? 0.48f : 0.63f);
                }
                b.addVertex(p, x, -0.07f, z).setColor(r, g, bl, 1);
                b.addVertex(p, x, -0.07f, z + step).setColor(r, g, bl, 1);
                b.addVertex(p, x + step, -0.07f, z + step).setColor(r, g, bl, 1);
                b.addVertex(p, x + step, -0.07f, z).setColor(r, g, bl, 1);
            }
        });
        ps.popPose();
    }

    /** The evening, off the sea and in at the long window. */
    private static void sun(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s) {
        at(ps, cam, s, Vec3.ZERO);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        c.order(2).submitCustomGeometry(ps, Glow.ADDITIVE, (p, b) -> {
            for (int w = -4; w <= 2; w++) for (int i = 0; i < 2; i++) {
                double x = w - 0.4 + i * 0.7, lo = 0.1, hi = 2.95, fall = 2.3;
                float a = 0.075f;
                double[][] q = {{x, hi, 10.4, a}, {x, lo, 10.4, a * 0.6}, {x - 0.1, 0.02, 10.4 + lo * fall, a * 0.3}, {x - 1.5, 0.02, 10.4 + hi * fall, 0}};
                for (int k = 0; k < 8; k++) {
                    double[] v = q[k < 4 ? k : 7 - k];
                    b.addVertex(p, (float) v[0], (float) v[1], (float) v[2]).setColor(1f, 0.74f, 0.45f, (float) v[3]);
                }
            }
        });
        ps.popPose();
    }

    // ---------------------------------------------------------------- tick by tick

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        var rnd = level.getRandom();
        // Feet that won't hold.
        if (t >= DRAW + 12 && t < DRAW + 90 && t % 2 == 0) {
            Vec3 p = s.at(NET.at(t).add(-0.2, 0.05, rnd.nextGaussian() * 0.25));
            level.addParticle(ParticleTypes.POOF, p.x, p.y, p.z, 0, 0.02, 0);
        }
        if (at(was, t, LANDS)) for (int i = 0; i < 10; i++) {
            Vec3 p = s.at(6.4 + rnd.nextGaussian() * 0.5, 0.05, 1.9 + rnd.nextGaussian() * 0.3);
            level.addParticle(ParticleTypes.POOF, p.x, p.y, p.z, 0.05, 0.03, 0);
        }
        if (at(was, t, SHUT + 36)) for (int i = 0; i < 90; i++) {
            Vec3 p = s.at(18.6 + rnd.nextGaussian() * 0.7, 0.05, -12.2 + rnd.nextGaussian() * 0.6);
            level.addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, p.x, p.y, p.z, rnd.nextGaussian() * 0.12, 0.25 + rnd.nextFloat() * 0.45, rnd.nextGaussian() * 0.12);
        }
        if (t >= ROOM && t % 5 == 0) {
            Vec3 p = s.at(rnd.nextFloat() * 6 - 4, 0.5 + rnd.nextFloat() * 2, 11.5 + rnd.nextFloat() * 4);
            level.addParticle(ParticleTypes.WHITE_ASH, p.x, p.y, p.z, 0, 0, 0);
        }
        sounds(level, s, was, t);
    }

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y, at.z, ModSounds.get(name), volume, pitch);
    }

    /** Easy, up the scale and half way down again. */
    private static final int[] TUNE = {5, 9, 12, 17, 14, 12, 9, 12, 7, 10, 14, 19, 17, 14, 10, 14};

    private static void sounds(ClientLevel level, Stage s, int was, int t) {
        Vec3 me = SCRIPT.hero(t), ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        if (t < CUT) {
            if (t % 70 == 4) ScenePieces.play(level, s, me.x, 0, -9, SoundEvents.GENERIC_SPLASH, 0.12f, 0.5f);
            if (t % 110 == 60) ScenePieces.play(level, s, me.x + 6, 5, -12, SoundEvents.PARROT_AMBIENT, 0.25f, 0.6f);
        }
        boolean walking = t < SWING || t >= WALK && t < HALT || t >= BACK + 8 && t < CUT;
        if (walking && t % 9 == 4) ScenePieces.play(level, s, me.x, 0, me.z, SoundEvents.STONE_STEP, 0.35f, 1.05f + 0.08f * (t / 9 % 2));
        // A tune for a day off; it stops when the oar does, and comes back when they have finished being interested.
        boolean tune = t < SWING - 2 || t >= HALT && t < CUT - 8;
        if (tune && t % 8 == 0) {
            int n = TUNE[t / 8 % TUNE.length];
            ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_GUITAR.value(), n, 0.3f);
            if (t / 8 % 4 == 0) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), n, 0.35f);
        }
        if (t >= CHASE + 40 && t < SWING - 6 && t % 5 == 0) ScenePieces.play(level, s, OAR.at(t).x, 0, 0.4, SoundEvents.STONE_STEP, 0.25f + 0.4f * (t - CHASE) / 140f, 0.85f);
        if (at(was, t, SWING + 6)) ScenePieces.play(level, s, -0.6, 1.8, 0, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.7f);
        if (at(was, t, STOP)) {
            mod(level, s, SHORT, "infinity_on", 0.9f, 1.1f);
            mod(level, s, SHORT, "infinity_hold", 0.6f, 1f);
        }
        if (t > STOP + 6 && t < PULL && (t - STOP) % 26 == 0) mod(level, s, SHORT, "infinity_ripple", 0.7f, 1f + 0.1f * ((t - STOP) / 26 % 3));
        if (t > STOP + 10 && t < PULL && t % 21 == 0) ScenePieces.play(level, s, -0.8, 1.7, 0, SoundEvents.LADDER_STEP, 0.5f, 0.6f);
        if (at(was, t, HAND)) mod(level, s, me.add(0, 1.5, 0), "blue_cast", 0.6f, 1.2f);
        if (at(was, t, PULL)) mod(level, s, me.add(0, 1.4, 0), "blue_collapse", 0.7f, 1.2f);
        if (at(was, t, LANDS - 2)) ScenePieces.play(level, s, 6, 0, 1.9, SoundEvents.PLAYER_BIG_FALL, 0.9f, 0.9f);
        if (at(was, t, LANDS + 3)) ScenePieces.play(level, s, 1.7, 0, -1.6, SoundEvents.WOOD_FALL, 0.9f, 0.9f);
        if (t >= NEXT && t < NEXT + 36 && t % 5 == 0) ScenePieces.play(level, s, NET.at(t).x, 0, 0, SoundEvents.STONE_STEP, 0.7f, 0.8f);
        if (at(was, t, DRAW - 6)) mod(level, s, POINT, "blue_spawn", 1f, 1f);
        if (at(was, t, DRAW + 14)) mod(level, s, POINT, "blue_hum", 0.9f, 1f);
        if (at(was, t, DRAW + 20)) mod(level, s, POINT, "max_blue_wind", 0.5f, 1.1f);
        if (t >= DRAW + 20 && t < SHUT && t % 13 == 0) ScenePieces.play(level, s, POINT.x, 1, 0, t % 2 == 0 ? SoundEvents.WOOD_HIT : SoundEvents.SAND_HIT, 0.6f, 0.7f);
        if (at(was, t, SHUT)) {
            mod(level, s, POINT, "blue_collapse", 1.2f, 0.9f);
            ScenePieces.play(level, s, POINT.x, 1, 0, SoundEvents.WIND_CHARGE_BURST.value(), 1f, 0.8f);
        }
        if (at(was, t, SHUT + 36)) ScenePieces.play(level, s, 17, 0, -11, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.4f, 0.8f);
        if (at(was, t, SHADES + 24)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), 17, 0.25f);
        if (t >= FLEE && t < CUT - 16 && t % 3 == 0) ScenePieces.play(level, s, THREE.at(t).x, 0, 0, SoundEvents.STONE_STEP, 0.6f, 0.9f + 0.1f * (t % 2));
        // Years on.
        if (t >= ROOM && t < END - 20 && (t - ROOM) % 30 == 6) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_HARP.value(), new int[] {5, 12, 9, 17, 14, 12, 9, 5, 12, 17}[(t - ROOM) / 30 % 10], 0.28f);
        if (at(was, t, OFF + 14)) ScenePieces.play(level, s, 0, 1.6, 14, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 0.4f, 1.6f);
        if (at(was, t, OFF + 60)) ScenePieces.play(level, s, 1.4, 1, 13, SoundEvents.ITEM_FRAME_PLACE, 0.4f, 1.5f);
        if (at(was, t, EYES)) for (int k : new int[] {5, 12, 17}) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), k, 0.3f);
        if (at(was, t, HELD)) ScenePieces.play(level, s, 0.8, 1, 13.4, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.7f, 1.1f);
        if (at(was, t, WRAP - 2)) ScenePieces.play(level, s, 0, 1.6, 14, SoundEvents.WOOL_PLACE, 0.7f, 1.2f);
        if (at(was, t, TIED)) {
            ScenePieces.play(level, s, 0, 1.6, 14.4, SoundEvents.WOOL_BREAK, 0.6f, 1.4f);
            mod(level, s, me.add(0, 1.6, 0), "infinity_on", 0.7f, 0.9f);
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
        // The shore, and three people on it with nothing to do; you; and who is behind you.
        cut.to(64, 58, k -> cut.f(v(-1.5 - 0.5 * k, 3.6 - 0.8 * k, -8.6), v(-8.6 + 2.4 * ease(k), 1.4, 1)));
        cut.to(134, 44, k -> cut.f(cut.me().add(3.6 - 0.4 * k, 1.35, -0.75), cut.me().add(0, 1.32, 0.1)));
        cut.to(SWING - 14, 40, k -> cut.f(cut.me().add(2.3 - 0.35 * k, 1.75, 0.95), cut.me().add(-0.6, 1.58, 0.05)));
        // It comes; it does not arrive.
        cut.to(STOP + 6, 50, k -> cut.f(v(0.7, 1.75, -3.1), v(-0.55, 1.5, 0)));
        cut.to(LOOK + 6, 30, k -> cut.f(v(0.85 - 0.2 * k, 1.85, 1.75 - 0.2 * k), v(-0.42, 1.65, 0.1)));
        cut.to(HAND + 4, 36, k -> cut.f(v(-1.05 + 0.1 * k, 1.8, 2.35), v(-0.42, 1.58, 0.1)));
        cut.to(PULL - 2, 44, k -> cut.f(v(2.3, 1.55, 1.5), v(-0.5, 1.45, 0.2)));
        cut.to(LANDS + 34, 56, k -> cut.f(v(3.2, 1.9, -4.6), v(1.6 + 2.0 * ease(Math.min(1, k * 2.2)), 0.9, 0.6)));
        // What they think of it; the next.
        cut.to(NEXT, 42, k -> cut.f(v(1.4, 1.65, -0.9 - 0.2 * k), v(-2.4, 1.45, 0.6)));
        cut.to(REACH + 8, 46, k -> cut.f(v(-1.7, 1.95, 1.0), v(12, 1.1, -0.4)));
        // A hand; all of it, from the side; from where they are hanging; the hand.
        cut.to(DRAW + 26, 42, k -> cut.f(v(3.3 - 0.3 * k, 1.75, -2.3), v(0.9, 1.45, 0)));
        cut.to(DRAW + 78, 60, k -> cut.f(v(4.0 + 0.5 * k, 2.1, -6.4 + 0.5 * k), v(4.4, 1.25, 0)));
        cut.to(SHUT - 26, 54, k -> cut.f(v(8.7 - 0.5 * k, 2.35, 2.3), v(3.6, 1.35, 0)));
        cut.to(SHUT + 1, 34, k -> cut.f(v(2.2 - 0.15 * k, 1.75, 0.85), v(0.3, 1.5, 0.08)));
        cut.to(GONE + 4, 62, k -> cut.f(v(-3.7, 2.7, 0.8), v(4.6 + 6.5 * ease(Math.min(1, k * 1.4)), 1.7 + 0.4 * k, -5.2 * ease(Math.min(1, k * 1.4)))));
        // Three left, who have seen that.
        cut.to(SHADES - 2, 44, k -> cut.f(v(6.4 - 0.2 * k, 1.5, -1.0), v(11.4, 1.35, 0.6)));
        cut.to(WALK - 2, 28, k -> cut.f(v(1.65 - 0.1 * k, 1.68, 0.35), v(0, 1.62, 0)));
        cut.to(FLEE - 8, 50, k -> cut.f(v(13.6, 1.15, 2.2), cut.me().add(1.5, 1.35, 0)));
        cut.to(BACK, 46, k -> cut.f(cut.me().add(-2.5, 1.95, -1.25), v(13, 1.0, 0.4)));
        cut.to(CUT + 6, 52, k -> cut.f(v(-4.6 - 0.3 * k, 1.7, -0.2), v(1.8, 1.35, 0.4)));
        // Years on.
        cut.to(OFF + 6, 48, k -> cut.f(v(-1.9 + 0.5 * k, 1.7, 17.2 - 0.3 * k), v(0.2, 1.4, 13)));
        cut.to(EYES, 38, k -> cut.f(v(-1.05 + 0.1 * k, 1.62, 12.85), v(0.03, 1.5, 14.3)));
        cut.to(TAKE + 2, 24, k -> cut.f(v(-0.22 + 0.08 * k, 1.68, 12.62), v(0, 1.63, 14.4)));
        cut.to(HELD + 14, 44, k -> cut.f(v(1.7, 1.8, 12.0), v(0.75, 1.1, 13.5).lerp(v(0.2, 1.42, 14.2), ease(Mth.clamp((k - 0.35) / 0.4, 0, 1)))));
        cut.to(WRAP + 6, 34, k -> cut.f(v(0.75 - 0.15 * k, 1.68, 12.55), v(0, 1.5, 14.3)));
        // Round them, once it is on.
        cut.to(END, 36, k -> {
            double a = Math.toRadians(75 - 185 * ease(Math.min(1, k * 1.5))), r = 1.95;
            return cut.f(v(r * Math.cos(a), 1.66, 14.4 + r * Math.sin(a)), v(0, 1.56, 14.4));
        });
    }

    // ---------------------------------------------------------------- over it

    private static final int HIS = 0xFFFFC890, HERS = 0xFFBFE0FF, THEIRS = 0xFFF09080;

    @Override
    Voice voice(int color) {
        return switch (color) {
            case HERS -> new Voice("bright", 1.3f, 0.14f);
            case HIS -> new Voice("soft", 0.84f, 0.1f);
            case THEIRS -> new Voice("rough", 0.72f, 0.1f);
            default -> super.voice(color);
        };
    }

    @Override
    List<Line> lines() {
        return List.of(new Line(24, 62, "We're supposed to be working, you know.", HERS), new Line(70, 112, "We are. Look how hard I'm walking.", YOU),
                new Line(150, 190, "Behind you.", HIS), new Line(194, 214, "I know.", YOU),
                new Line(STOP + 14, LOOK, "What... why won't it...", THEIRS), new Line(LOOK + 12, HAND - 4, "Go on. Push a bit harder.", YOU),
                new Line(LANDS + 38, NEXT - 4, "Every time.", HIS),
                new Line(REACH + 10, DRAW + 24, "Oh, there's more of you.", YOU),
                new Line(WALK + 10, FLEE - 6, "Anybody else?", YOU), new Line(BACK + 8, CUT - 8, "Boring. Who wants ice cream?", YOU),
                new Line(TIED + 24, END - 16, "Don't worry. I'm the strongest.", YOU));
    }

    @Override
    float black(float t) {
        if (t >= CUT && t < ROOM) return Mth.clamp((t - CUT) / 4, 0, 1);
        if (t >= ROOM && t < ROOM + 14) return 1 - (t - ROOM) / 14;
        return Mth.clamp((t - END + 9) / 5, 0, 1);
    }
}
