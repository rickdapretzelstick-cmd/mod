package dev.rick.jjk.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.render.Cubes;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Cursed energy burning off somebody at full power, out of cubes: tongues of it stood round the body, each its own height
 * and never still, pulled back by the way they move, with crumbs coming off the tips.
 * <ul>
 *   <li>Sukuna's is a fire: black at the root, blood red, ragged, tall.</li>
 *   <li>Gojo's is calm: low, pale blue, thin, and two slow rings of it turning round him.</li>
 * </ul>
 * Whoever wears it sees past it: in his own eyes there is only a low edge of it, and from over his own shoulder it stands at
 * his sides and not between him and what he is looking at.
 */
public final class VoxelAura {
    /** @param ramp its colours from root to tip */
    public record Kind(int[] ramp, int tongues, float tall, float ragged, float cell, boolean calm) {}

    private static final Kind SUKUNA = new Kind(new int[] {0x12040A, 0x3A0410, 0x8C0618, 0xD01024, 0xFF4038}, 20, 1.25f, 1f, 0.085f, false);
    private static final Kind GOJO = new Kind(new int[] {0x1E5CFF, 0x4C9CFF, 0x86CCFF, 0xC8ECFF, 0xFFFFFF}, 16, 0.8f, 0.55f, 0.06f, true);

    private VoxelAura() {}

    /** What is burning off them now, drawn this way, or null. */
    @Nullable
    public static Kind of(Entity e) {
        if (!Voxels.on() || !(e instanceof LivingEntity le) || le.isInvisible() || Combat.has(le, CombatStatus.JACKPOT)) return null;
        return Combat.has(le, CombatStatus.SUKUNA) ? SUKUNA : Combat.has(le, CombatStatus.AWAKENED) ? GOJO : null;
    }

    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            Kind k = of(e);
            // (In a clash the duel has its own fire on them.)
            if (k == null || e.distanceToSqr(cam) > 80 * 80 || Combat.has((LivingEntity) e, CombatStatus.CLASHING)) continue;
            Vec3 at = e.getPosition(partial), v = e.position().subtract(e.xo, e.yo, e.zo);
            boolean mine = e == mc.player, own = mine && mc.options.getCameraType().isFirstPerson();
            float size = e.getBbWidth() / 0.6f, yaw = e.getViewYRot(partial) * Mth.DEG_TO_RAD;
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            draw(c, ps, k, e.getId(), e.tickCount + partial, size, e.getBbHeight(), v, mine, own, yaw);
            ps.popPose();
        }
    }

    private static void draw(SubmitNodeCollector c, PoseStack ps, Kind k, int id, float time, float size, float body, Vec3 v, boolean mine, boolean own, float yaw) {
        // Blown back by how they move, never further than it is tall.
        float bx = (float) Mth.clamp(-v.x * 2.6, -0.9, 0.9), by = (float) Mth.clamp(-v.y * 0.8, -0.4, 0.3), bz = (float) Mth.clamp(-v.z * 2.6, -0.9, 0.9), cell = k.cell * size;
        Cubes.draw(c, ps, pen -> {
            for (int i = 0; i < k.tongues; i++) {
                float an = Mth.TWO_PI * (i + 0.6f * hash(id, i)) / k.tongues, speed = 0.17f + 0.12f * hash(i, 3);
                // Across the view it may stand as high as it likes; along it, in front of or behind him, it would hide him.
                float side = Mth.abs(Mth.cos(an - yaw)), room = own ? 0.22f : mine ? 0.28f + 0.72f * side * side : 1;
                float lick = 0.5f + 0.3f * Mth.sin(time * speed + i * 2.1f) + 0.2f * Mth.sin(time * speed * 2.7f + i * 1.3f);
                float high = body * k.tall * (0.4f + 0.6f * lick) * (1 - 0.35f * k.ragged * hash(i, 5)) * room, r = (own ? 0.95f : 0.44f + 0.1f * hash(i, 7)) * size;
                int n = Math.max(2, (int) (high / (cell * 1.5f)));
                for (int j = 0; j < n; j++) {
                    float t = (j + (time * (k.calm ? 0.12f : 0.3f) + hash(i, 9)) % 1) / n;
                    if (t >= 1) continue;
                    // In at the foot, out at the hip, closing over the head; and it wavers more the higher it is.
                    float out = r * (0.85f + 0.55f * Mth.sin(Mth.PI * Math.min(1, t * 1.1f)) - 0.45f * t), turn = an + 0.35f * k.ragged * t * Mth.sin(time * 0.21f + i * 1.7f - t * 4);
                    float h = cell * (0.62f - 0.42f * t) * (0.75f + 0.5f * hash(i * 31 + j, 11)) * Math.min(1, t * 6 + 0.35f);
                    float shake = cell * 0.9f * k.ragged * (hash(i * 31 + j, (int) (time / 2)) - 0.5f), tt = t * t;
                    int col = k.ramp[Math.min(k.ramp.length - 1, (int) (t * k.ramp.length + 0.8f * hash(i * 31 + j, 13)))];
                    pen.cube(Mth.cos(turn) * out + bx * tt + shake, 0.04f + t * high + by * tt, Mth.sin(turn) * out + bz * tt - shake, h, col);
                }
                // A crumb off the tip.
                float gone = (time * 0.045f + hash(i, 15)) % 1;
                if (!own && room > 0.5f) pen.cube(Mth.cos(an) * r * 0.9f + bx * (1 + gone), high + gone * 0.8f, Mth.sin(an) * r * 0.9f + bz * (1 + gone), cell * 0.4f * (1 - gone), k.ramp[k.ramp.length - 1 - (i & 1)]);
            }
            if (k.calm) for (int ring = 0; ring < 2; ring++) {
                int m = 26;
                float y = own ? 0.1f + 0.1f * ring : body * (0.22f + 0.4f * ring), rr = (own ? 1.15f : 0.72f + 0.1f * ring) * size;
                for (int i = 0; i < m; i++) {
                    if (hash(i, 17 + ring) < 0.35f) continue;
                    float an = Mth.TWO_PI * i / m + time * 0.035f * (ring == 0 ? 1 : -1);
                    pen.cube(Mth.cos(an) * rr, y + 0.1f * Mth.sin(an * 2 + time * 0.06f), Mth.sin(an) * rr, cell * 0.36f, i % 3 == 0 ? 0xFFFFFF : 0x7CC4FF);
                }
            }
        });
    }

    private static float hash(int a, int b) {
        return Cubes.hash(a, b);
    }
}
