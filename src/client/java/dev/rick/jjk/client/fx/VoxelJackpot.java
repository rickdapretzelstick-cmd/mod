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
 * Hakari's Jackpot out of cubes ({@link Voxels}): jade tongues of them streaming up off him for as long as it lasts, left
 * behind him as he moves, with gold among them. Only the look.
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

    /** The flame itself, which goes where he goes. */
    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!has(e) || own(mc, e) || e.distanceToSqr(cam) > 96 * 96) continue;
            Vec3 at = e.getPosition(partial);
            float t = e.tickCount + partial, tall = e.getBbHeight() * 1.75f, wide = e.getBbWidth();
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
                // Tongues all round him, drawn together over his head, every one of them always climbing.
                int tongues = 8, deep = 15;
                for (int i = 0; i < tongues; i++) {
                    float reach = 0.55f + 0.45f * Mth.sin(t * 0.21f + i * 2.4f) * Mth.sin(t * 0.13f + i), rise = t * (0.3f + 0.1f * Voxels.noise(i, 1, 31)) + i * 0.37f, part = rise % 1;
                    for (int j = 0; j < deep; j++) {
                        float q = (j + part) / deep, up = q * tall * (0.55f + 0.45f * reach);
                        int id = j - Mth.floor(rise);
                        float a = Mth.TWO_PI * i / tongues + 0.3f * Mth.sin(up * 1.9f - t * 0.3f + i) + t * 0.025f;
                        float out = wide * (1.2f + 0.3f * Mth.sin(q * 3.1f)) * (1 - 0.72f * q * q) + 0.05f * Voxels.noise(id, i, 32);
                        float h = (0.075f + 0.05f * Voxels.noise(id, i, 33)) * (1.2f - q) * Math.min(1, q * 7);
                        int col = q < 0.2f ? JADE.edge() : q < 0.55f ? ((id + i) % 4 == 0 ? JADE.core2() : JADE.edge()) : q < 0.8f ? JADE.mid() : JADE.thick();
                        Voxels.cube(pose, buf, Mth.cos(a) * out, up, Mth.sin(a) * out, h, col, 63);
                    }
                }
                // And a ring of them running round his feet, with money in it.
                for (int i = 0; i < 28; i++) {
                    float a = Mth.TWO_PI * i / 28 + t * 0.09f, beat = 0.6f + 0.4f * Mth.sin(i * 1.35f - t * 0.5f), d = wide * (1.75f + 0.12f * Mth.sin(i * 0.9f + t * 0.2f));
                    Voxels.cube(pose, buf, Mth.cos(a) * d, 0.06f + 0.05f * beat, Mth.sin(a) * d, 0.055f * beat, i % 7 == 0 ? GOLD : i % 2 == 0 ? JADE.edge() : JADE.mid(), 63);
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
            boolean own = own(mc, e);
            Vec3 at = e.position();
            double moving = e.getDeltaMovement().horizontalDistance();
            for (int i = 0; i < (own ? 3 : 5) + (moving > 0.12 ? 3 : 0); i++) {
                double a = R.nextDouble() * Mth.TWO_PI, d = (own ? 1.5 + 1.5 * R.nextDouble() : 0.65 + 0.4 * R.nextDouble()) * e.getBbWidth() / 0.6;
                Voxels.Bit b = new Voxels.Bit(at.add(Math.cos(a) * d, own ? 0.1 : R.nextDouble() * e.getBbHeight(), Math.sin(a) * d),
                        new Vec3(-Math.sin(a) * 0.025, 0.09 + 0.12 * R.nextDouble(), Math.cos(a) * 0.025), 0.06f + 0.12f * R.nextFloat() * R.nextFloat(),
                        i == 0 ? JADE.core2() : JADE.edge(), JADE.thick(), 12 + R.nextInt(12), 0);
                b.drag = 0.98f;
                Voxels.add(b);
            }
            if (R.nextInt(4) == 0) coin(at.add(0, own ? 0.3 : 1.1, 0), 0.12, 0);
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
