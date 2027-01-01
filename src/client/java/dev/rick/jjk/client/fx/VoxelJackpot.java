package dev.rick.jjk.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Hakari's Jackpot out of cubes ({@link Voxels}): jade bars stood round him that jump to the song it plays, band for band,
 * loose cubes thrown up off them as it gets loud and left behind as he moves, and gold among them. Only the look.
 */
public final class VoxelJackpot {
    private static final Voxels.Look JADE = new Voxels.Look(0xF0FFF6, 0xA6FFCB, 0x4CF59A, 0x12CC6C, 0x088A48, 0x034E2A);
    private static final int GOLD = 0xFFDC50, BRASS = 0xB47A12;
    private static final Random R = new Random();

    private VoxelJackpot() {}

    /** Whether his is drawn this way now. */
    public static boolean has(Entity e) {
        return Voxels.on() && e instanceof LivingEntity le && !le.isInvisible() && Combat.has(le, CombatStatus.JACKPOT);
    }

    private static boolean own(Minecraft mc, Entity e) {
        return e == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    // ---------------------------------------------------------------- the song

    /** The song's levels (tools/gen_song_bars.py): one byte for each band at each moment. */
    private static byte[] song;
    private static int bands = 16, rate = 30;
    /** Seconds into it, or less than nothing while it is not playing. */
    private static float heard = -1;
    private static long last;

    /** The song has started. */
    static void play() {
        heard = 0;
        last = System.nanoTime();
        if (song == null) {
            song = new byte[0];
            try (java.io.InputStream f = VoxelJackpot.class.getResourceAsStream("/assets/jjk/bars/jackpot_music.bin")) {
                if (f == null) return;
                byte[] all = f.readAllBytes();
                bands = all[32];
                rate = all[33];
                song = java.util.Arrays.copyOfRange(all, 34, all.length);
            } catch (java.io.IOException x) {
                dev.rick.jjk.JJK.LOGGER.warn("Jackpot's bars have no song to follow", x);
            }
        }
    }

    static void stop() {
        heard = -1;
    }

    /** For filming, where time does not run as it should: so far into it, exactly. */
    public static void at(float seconds) {
        heard = seconds;
        last = System.nanoTime();
    }

    /** The song goes by the clock, not by ticks, and waits while the game is paused. */
    private static void listen() {
        long now = System.nanoTime();
        if (heard >= 0 && !Minecraft.getInstance().isPaused()) heard += (now - last) / 1e9f;
        last = now;
    }

    private static float level(int band, int moment) {
        int i = moment * bands + band;
        return song == null || moment < 0 || i >= song.length ? 0 : (song[i] & 255) / 255f;
    }

    /** How high a band stands now, 0 to 1. With no song to hear (one came by late, or it is over) they only stir. */
    private static float level(int band, float t) {
        if (heard < 0 || song == null || heard * rate * bands >= song.length) return 0.22f + 0.12f * Mth.sin(t * 0.23f + band * 1.9f) + 0.08f * Mth.sin(t * 0.41f + band * 0.7f);
        float m = heard * rate;
        int i = (int) m;
        return Mth.lerp(m - i, level(band, i), level(band, i + 1));
    }

    /** Where the highest it has lately been is still falling from. */
    private static float peak(int band, float now) {
        if (heard < 0 || song == null) return now;
        float top = now;
        int m = (int) (heard * rate);
        for (int i = 0; i < rate; i++) top = Math.max(top, level(band, m - i) - 0.9f * (i / (float) rate) * (i / (float) rate) - 0.1f * i / rate);
        return top;
    }

    // ---------------------------------------------------------------- the look

    private static final int BARS = 32, CELLS = 13;

    /** The bars, stood all round him: the bass at his sides, up to the treble before and behind him. */
    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        listen();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!has(e) || e.distanceToSqr(cam) > 96 * 96) continue;
            // In his own eyes they stand further off and stay low, along the bottom of the view.
            boolean own = own(mc, e);
            Vec3 at = e.getPosition(partial);
            float t = e.tickCount + partial, k = e.getBbWidth() / 0.6f, wide = (own ? 1.7f : 1.0f) * k, tall = own ? 0.6f : e.getBbHeight() * 1.3f, step = tall / CELLS, half = Math.min(step, wide * Mth.TWO_PI / BARS) * 0.42f;
            // Seen over his own shoulder: only the bars at his sides may stand up, and none past his chest.
            boolean mine = e == mc.player && !own;
            float turn = own || mine ? e.getViewYRot(partial) : ((LivingEntity) e).yBodyRotO + Mth.wrapDegrees(((LivingEntity) e).yBodyRot - ((LivingEntity) e).yBodyRotO) * partial;
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.rotate(new org.joml.Quaternionf().rotationY(-turn * Mth.DEG_TO_RAD));
            c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
                float bass = Math.max(level(0, t), level(1, t));
                for (int i = 0; i < BARS; i++) {
                    float a = Mth.TWO_PI * (i + 0.5f) / BARS;
                    // Down each quarter from the side: the two sides take turns at the bands, so no two bars beside each other are the same.
                    int q = i % (BARS / 2) < BARS / 4 ? i % (BARS / 4) : BARS / 4 - 1 - i % (BARS / 4);
                    int band = Math.min(bands - 1, q * 2 + (Mth.cos(a) > 0 ? 0 : 1));
                    float room = mine ? 0.18f + 0.37f * Mth.cos(a) * Mth.cos(a) : 1, now = Mth.clamp(level(band, t), 0.04f, 1), top = peak(band, now) * room, r = wide * (1 + 0.1f * bass), x = Mth.cos(a) * r, z = Mth.sin(a) * r, high = now * room * CELLS;
                    for (int j = 0; j < CELLS && j < high; j++) {
                        float full = Math.min(1, high - j), up = j / (CELLS * room);
                        int col = up < 0.25f ? JADE.mid() : up < 0.55f ? JADE.edge() : up < 0.8f ? JADE.core2() : GOLD;
                        Voxels.cube(pose, buf, x, (j + 0.5f) * step, z, half * full, col, 63);
                    }
                    Voxels.cube(pose, buf, x, (top * CELLS + 0.9f) * step, z, half * 0.7f, top > 0.8f * room ? GOLD : JADE.core(), 63);
                }
                // On the ground, a ring that jumps out with the bass, with money in it.
                for (int i = 0; i < 40; i++) {
                    float a = Mth.TWO_PI * i / 40 + t * 0.03f, d = wide * (1.25f + 0.55f * bass);
                    Voxels.cube(pose, buf, Mth.cos(a) * d, 0.06f, Mth.sin(a) * d, 0.03f + 0.045f * bass, i % 8 == 0 ? GOLD : i % 2 == 0 ? JADE.edge() : JADE.mid(), 63);
                }
            });
            ps.popPose();
        }
    }

    /** Every tick: what comes loose of it, and stays behind. */
    static void tick(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        for (Entity e : level.entitiesForRendering()) {
            if (!has(e)) continue;
            // (Low and off to the sides for whoever is him.)
            boolean own = e == mc.player;
            Vec3 at = e.position();
            float loud = (level(0, e.tickCount) + level(1, e.tickCount) + level(6, e.tickCount)) / 3;
            double moving = e.getDeltaMovement().horizontalDistance();
            for (int i = 0; i < (own ? 1 : 2) + (int) (4 * loud) + (moving > 0.12 ? 3 : 0); i++) {
                double a = R.nextDouble() * Mth.TWO_PI, d = (own ? 1.5 + 1.5 * R.nextDouble() : 0.9 + 0.3 * R.nextDouble()) * e.getBbWidth() / 0.6;
                Voxels.Bit b = new Voxels.Bit(at.add(Math.cos(a) * d, own ? 0.1 : R.nextDouble() * e.getBbHeight(), Math.sin(a) * d),
                        new Vec3(-Math.sin(a) * 0.025, 0.06 + (0.08 + (own ? 0.04 : 0.2) * loud) * R.nextDouble(), Math.cos(a) * 0.025), 0.06f + 0.12f * R.nextFloat() * R.nextFloat(),
                        i == 0 ? JADE.core2() : JADE.edge(), JADE.thick(), 12 + R.nextInt(12), 0);
                b.drag = 0.98f;
                Voxels.add(b);
            }
            if (!own && R.nextInt(4) == 0) coin(at.add(0, 1.1, 0), 0.12, 0);
            if (R.nextInt(3) == 0) {
                Voxels.Bit b = Voxels.clod(level, at.add(0, 1, 0), 0.8 + 1.6 * R.nextDouble(), R, JADE.edge(), 22, 0);
                if (b != null) {
                    b.vel = new Vec3(0, 0.07 + 0.08 * R.nextDouble(), 0);
                    b.drag = 1;
                    Voxels.add(b);
                }
            }
        }
    }

    private static void coin(Vec3 at, double wide, int delay) {
        Voxels.add(Voxels.fall(new Voxels.Bit(at, Voxels.way(R).multiply(wide, 0, wide).add(0, 0.2 + 0.16 * R.nextDouble(), 0), 0.09f + 0.05f * R.nextFloat(), GOLD, BRASS, 26 + R.nextInt(10), delay), 0.035f));
    }

    /** It hits. */
    static void hit(ClientLevel level, Vec3 pos) {
        Vec3 up = new Vec3(0, 1, 0), foot = ClientFx.groundBelow(level, pos).add(0, 0.2, 0);
        for (int k = 0; k < 4; k++) Voxels.ring(foot, up, 1 + 0.3f * k, 0.75 - 0.13 * k, 56, 0.32f, k % 2 == 0 ? JADE.core() : GOLD, k % 2 == 0 ? JADE.thick() : BRASS, 18, 3 * k, R);
        // A pillar of it, torn up out of the ground round him.
        for (int i = 0; i < 260; i++) {
            double a = R.nextDouble() * Mth.TWO_PI, d = 0.5 + 1.3 * R.nextDouble();
            Voxels.Bit b = new Voxels.Bit(foot.add(Math.cos(a) * d, R.nextDouble(), Math.sin(a) * d), new Vec3(-Math.sin(a) * 0.12, 0.35 + 0.95 * R.nextDouble(), Math.cos(a) * 0.12), 0.12f + 0.26f * R.nextFloat(),
                    i % 4 == 0 ? JADE.core() : JADE.edge(), i % 3 == 0 ? JADE.deep() : JADE.thick(), 18 + R.nextInt(18), R.nextInt(14));
            b.drag = 0.95f;
            Voxels.add(b);
        }
        for (int i = 0; i < 70; i++) {
            Voxels.Bit b = Voxels.clod(level, pos, 1 + 4 * R.nextDouble(), R, JADE.mid(), 28 + R.nextInt(10), R.nextInt(8));
            if (b == null) continue;
            b.vel = new Vec3(0, 0.25 + 0.3 * R.nextDouble(), 0);
            Voxels.add(Voxels.fall(b, 0.03f));
        }
        // And it pays out.
        for (int i = 0; i < 110; i++) coin(foot.add(0, 1.4, 0), 0.34, R.nextInt(30));
    }

    /** What was hurt is put back: all of it drawn in. */
    static void heal(Vec3 pos) {
        for (int i = 0; i < 70; i++) {
            Voxels.add(Voxels.sink(new Voxels.Bit(pos.add(Voxels.way(R).scale(1.4 + 1.5 * R.nextDouble())), Vec3.ZERO, 0.06f + 0.12f * R.nextFloat(), i % 3 == 0 ? JADE.core() : JADE.edge(), JADE.core2(), 13, R.nextInt(5)), pos));
        }
    }

    /** Over: it drops off him. */
    static void end(Vec3 pos) {
        for (int i = 0; i < 90; i++) {
            Vec3 out = Voxels.way(R);
            Voxels.add(Voxels.fall(new Voxels.Bit(pos.add(out.multiply(0.6, 1, 0.6)), out.multiply(0.08, 0, 0.08), 0.08f + 0.14f * R.nextFloat(), JADE.mid(), JADE.deep(), 24 + R.nextInt(16), R.nextInt(6)), 0.03f));
        }
    }
}
