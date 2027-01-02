package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.core.domain.structure.DomainFormation;
import dev.rick.jjk.core.net.DomainPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The inside of Moon on Still Water: nothing but black water and a pale moon, low and enormous, behind her as she opened it.
 * <ul>
 *   <li>Its light lies on the water in broken bands, always toward whoever is looking.</li>
 *   <li>The water is dead still, so a step shows: rings run out from anyone who moves (the domain's rule, made visible).</li>
 *   <li>On the click the moon is cut across; the halves slide apart, the bands of light part with them, and the dark falls
 *       away in pieces as the domain goes.</li>
 * </ul>
 */
public final class StillMoonRenderer {
    private static final RenderType MOON = RenderTypes.eyes(JJK.id("textures/entity/still_moon.png"));
    /** The disc's share of the texture's square (tools/gen_still_moon.py). */
    private static final float DISC = 0.68f;
    /** The line it is cut along, from the horizontal. */
    private static final float CUT = 24 * Mth.DEG_TO_RAD;
    private static final float WATER = -0.44f;

    private record Ripple(double x, double z, float size, long at) {}

    private static final List<Ripple> RIPPLES = new ArrayList<>();
    private static final Map<Integer, Float> FACING = new HashMap<>();
    private static final Map<Integer, Long> SPLIT = new HashMap<>();
    private static long lastTick = Long.MIN_VALUE;

    private StillMoonRenderer() {}

    public static void ripple(Vec3 at, float size, long now) {
        if (RIPPLES.size() > 80) RIPPLES.remove(0);
        RIPPLES.add(new Ripple(at.x, at.z, size, now));
    }

    public static void split(int domain, long now) {
        if (SPLIT.size() > 32) SPLIT.clear();
        SPLIT.put(domain, now);
    }

    private static float facing(ClientState.Domain d) {
        return FACING.computeIfAbsent(d.id, k -> {
            if (FACING.size() > 32) FACING.clear();
            Entity owner = Minecraft.getInstance().level.getEntity(d.ownerId);
            return owner != null ? owner.getYRot() : 0f;
        });
    }

    /** While it forms: the circle at her feet racing outward, a thin bright line with the black water behind it. */
    static void formation(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, float progress) {
        facing(d);
        float f = Mth.clamp(progress / DomainFormation.GROUND_END, 0, 1);
        if (f >= 1) return;
        float rad = Math.max(0.6f, (d.radius + d.thickness) * f);
        ps.pushPose();
        ps.translate(0, WATER + 0.12f, 0);
        Glow.ring(c, ps, rad, 0.12f, 0.95f, 0.98f, 1f, 1f);
        Glow.ring(c, ps, rad * 0.93f, 0.05f, 0.7f, 0.84f, 1f, 0.6f);
        ps.popPose();
    }

    /** Called with the pose at the domain's center. */
    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, ClientState.Domain d, float r, float edgeGlow,
                       boolean inside, long now, float partial) {
        Vec3 rel = cam.subtract(d.center);
        // From outside: a black dome, moonlight along its rim.
        if (edgeGlow > 0) Glow.sphere(c, ps, r * 0.995f, 0.45f, 0.6f, 1f, 0.2f * edgeGlow, new Vector3f((float) rel.x, (float) rel.y, (float) rel.z), true);
        if (!inside || Minecraft.getInstance().level == null) return;
        float time = now + partial;
        boolean ending = d.phase == DomainPayload.COLLAPSING;
        float rise = d.phase == DomainPayload.ACTIVE && d.prevPhase == DomainPayload.FORMING ? Mth.clamp((time - d.phaseStartTick) / 18f, 0, 1) : 1f;
        rise = 1 - (1 - rise) * (1 - rise);
        float gone = ending ? Mth.clamp((time - d.phaseStartTick) / 15f, 0, 1) : 0f;
        Long at = SPLIT.get(d.id);
        float cut = at == null ? -1 : time - at - 3;
        float part = cut <= 0 ? 0 : 1 - (float) Math.exp(-cut / 9f);
        float calm = (dev.rick.jjk.client.clash.ClashFocus.active() ? 0.4f : 1f) * (1 - gone);
        float R = d.radius;
        float yaw = facing(d);
        Vec3 look = Vec3.directionFromRotation(0, yaw);
        float size = R * (Cubes.on() ? 0.34f : 0.26f);
        Vec3 m = new Vec3(-look.x * R * 0.66, R * 0.06 + size * (0.25 + 0.75 * rise), -look.z * R * 0.66);
        boolean shown = DomainSpace.onSide(d, d.center.add(m));
        if (shown && gone < 1) {
            ps.pushPose();
            ps.translate(m.x, m.y, m.z);
            ps.rotate(Axis.YP.rotationDegrees(-yaw + 180));
            // Its light in the air, flat behind it.
            ps.pushPose();
            ps.translate(0, 0, 0.4f);
            Glow.halo(c, ps, new Quaternionf().rotateY(Mth.PI), size * 1.8f, 0.35f, 0.5f, 1f, 0.3f * rise * calm);
            Glow.halo(c, ps, new Quaternionf().rotateY(Mth.PI), size * 1.35f, 0.7f, 0.82f, 1f, 0.35f * rise * calm);
            ps.popPose();
            float shade = (0.35f + 0.65f * rise) * (1 - gone * 0.6f);
            float slip = part * size * 0.42f, open = part * size * 0.1f;
            for (int h = -1; h <= 1; h += 2) {
                int hh = h;
                ps.pushPose();
                float fall = gone * gone * size * (h < 0 ? 1.6f : 0.5f);
                ps.translate(h * slip * Mth.cos(CUT) - h * open * Mth.sin(CUT), h * slip * Mth.sin(CUT) + h * open * Mth.cos(CUT) - fall, 0);
                if (Cubes.on()) DomainRooms.moon(c, ps, size, hh, CUT, shade, DISC);
                else c.submitCustomGeometry(ps, MOON, (pose, buf) -> half(pose, buf, size, hh, shade));
                ps.popPose();
            }
            if (cut > -1 && cut < 9) {
                // The cut itself, right across the sky.
                float f = 1 - Math.max(0, cut) / 9f;
                ps.pushPose();
                ps.rotate(Axis.ZP.rotation(CUT));
                ps.translate(-size * 3.2f, 0, -0.3f);
                ps.rotate(Axis.YP.rotationDegrees(90));
                Glow.beam(c, ps, size * 6.4f, 0.5f * f, 0.6f, 0.78f, 1f, 0.6f * f);
                Glow.beam(c, ps, size * 6.4f, 0.14f * f, 1f, 1f, 1f, 1f);
                ps.popPose();
            }
            ps.popPose();
            glitter(c, ps, d, m, rel, size, time, rise * calm, part);
        }
        if (!DomainSpace.split(d) && !Cubes.on()) {
            // The faintest sheen, so the water has a surface.
            ps.pushPose();
            ps.translate(0, WATER, 0);
            ps.scale(1, 0.01f, 1);
            Glow.sphere(c, ps, R * 0.85f, 0.05f, 0.08f, 0.16f, 0.3f * calm, new Vector3f(0, 50, 0), false);
            ps.popPose();
        }
        ripples(c, ps, d, now, time, calm);
        // (In cubes it comes down in {@link DomainCubes#collapse}.)
        if (ending && !Cubes.on()) pieces(c, ps, d, time - d.phaseStartTick);
    }

    /** One half of the moon (h: 1 above the cut, -1 below), the texture staying where it was. */
    private static void half(PoseStack.Pose pose, VertexConsumer buf, float size, int h, float shade) {
        float cos = Mth.cos(CUT), sin = Mth.sin(CUT);
        float[][] q = {{-1, 0}, {1, 0}, {1, h}, {-1, h}};
        int v = Math.round(255 * Mth.clamp(shade, 0, 1)), col = 0xFF000000 | v << 16 | v << 8 | v;
        // (Both halves wound to face out over the water: it is only drawn from that side.)
        for (int i = 0; i < 4; i++) {
            float[] p = q[h > 0 ? 3 - i : i];
            float x = p[0] * cos - p[1] * sin, y = p[0] * sin + p[1] * cos;
            buf.addVertex(pose, x * size, y * size, 0).setColor(col).setUv(0.5f - x * DISC / 2, 0.5f - y * DISC / 2)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        }
    }

    /** The moon on the water: broken bands running from under it toward the eye, breathing, parting when it is cut. */
    private static void glitter(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, Vec3 m, Vec3 rel, float size, float time, float strength, float part) {
        double dx = rel.x - m.x, dz = rel.z - m.z, len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1) return;
        dx /= len;
        dz /= len;
        float reach = (float) Math.min(len - 0.5, d.radius * 1.25);
        ps.pushPose();
        ps.translate(m.x, WATER + 0.02f, m.z);
        if (Cubes.on()) {
            DomainRooms.glitter(c, ps, d, m, (float) dx, (float) dz, reach, size, time, strength, part);
            ps.popPose();
            return;
        }
        int n = 70;
        Random rnd = new Random(d.id * 57L);
        for (int i = 0; i < n; i++) {
            float f = (i + 0.5f) / n;
            float s = f * f * 0.6f + f * 0.4f;
            float wob = Mth.sin(i * 2.1f + time * 0.045f) * 0.5f + Mth.sin(i * 5.3f - time * 0.03f) * 0.5f;
            float len0 = rnd.nextFloat(), side = rnd.nextFloat() - 0.5f;
            float wide = size * (0.62f - 0.36f * f) * (0.12f + 0.5f * len0 * len0) * (0.75f + 0.25f * wob);
            float off = size * (0.62f - 0.36f * f) * side * 1.1f + size * 0.05f * Mth.sin(i * 3.7f + time * 0.02f) + part * size * 0.5f * (i % 2 == 0 ? 1 : -1) * (1 - f * 0.6f);
            double x = dx * reach * s, z = dz * reach * s;
            if (!DomainSpace.onSide(d, d.center.add(m.x + x, 0, m.z + z)) || Math.hypot(m.x + x, m.z + z) > d.radius - 0.5) continue;
            float a = strength * 0.75f * (1 - f) * (0.65f + 0.35f * wob);
            float hw = 0.018f + 0.09f * (1 - f);
            Glow.quad(c, ps, (float) (x - dz * (wide + off)), (float) (z + dx * (wide + off)), (float) (x + dz * (wide - off)), (float) (z - dx * (wide - off)),
                    -hw, 0.78f, 0.88f, 1f, Math.max(0, a));
        }
        ps.popPose();
    }

    private static void ripples(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, long now, float time, float calm) {
        if (now != lastTick) {
            lastTick = now;
            RIPPLES.removeIf(p -> now - p.at > 40 || now < p.at);
            if (now % 8 == 0 && d.phase == DomainPayload.ACTIVE) {
                var level = Minecraft.getInstance().level;
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(d.center, d.center).inflate(d.radius))) {
                    double mx = e.getX() - e.xo, mz = e.getZ() - e.zo;
                    if (mx * mx + mz * mz > 0.0016 && e.getY() < d.center.y + 0.6) ripple(e.position(), e.getId() == d.ownerId ? 0.8f : 1f, now);
                }
            }
        }
        for (Ripple p : RIPPLES) {
            float age = time - p.at;
            if (age < 0 || p.x < d.center.x - d.radius || p.x > d.center.x + d.radius || Math.hypot(p.x - d.center.x, p.z - d.center.z) > d.radius) continue;
            if (!DomainSpace.onSide(d, new Vec3(p.x, d.center.y, p.z))) continue;
            ps.pushPose();
            ps.translate(p.x - d.center.x, WATER + 0.03f, p.z - d.center.z);
            for (int k = 0; k < 3; k++) {
                float a = age - k * 4;
                if (a <= 0 || a > 28) continue;
                float f = a / 28f;
                Glow.ring(c, ps, 0.25f + p.size * 3f * (1 - (1 - f) * (1 - f)), 0.05f + 0.05f * f, 0.75f, 0.87f, 1f, (0.75f - 0.18f * k) * (1 - f) * calm);
            }
            ps.popPose();
        }
    }

    /** The dark coming down in pieces, thin light on their edges. */
    private static void pieces(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, float t) {
        float f = Mth.clamp(t / 28f, 0, 1);
        if (f >= 1) return;
        Random rnd = new Random(d.id * 131L);
        List<Vector3f[]> shards = new ArrayList<>();
        for (int i = 0; i < 70; i++) {
            float th = (float) Math.acos(rnd.nextFloat()), ph = rnd.nextFloat() * Mth.TWO_PI;
            float R = d.radius - 0.6f;
            Vector3f at = new Vector3f(R * Mth.sin(th) * Mth.cos(ph), R * Mth.cos(th), R * Mth.sin(th) * Mth.sin(ph));
            Vector3f n = new Vector3f(at).normalize();
            Vector3f u = new Vector3f(-n.z, 0, n.x);
            if (u.lengthSquared() < 1e-4f) u.set(1, 0, 0);
            u.normalize();
            Vector3f v = new Vector3f(n).cross(u);
            float drop = f * f * (6 + rnd.nextFloat() * 14), spin = f * (rnd.nextFloat() - 0.5f) * 5;
            at.add(0, -drop, 0);
            if (at.y < WATER) continue;
            float s = (1.4f + rnd.nextFloat() * 2.4f) * (1 - f * 0.7f);
            u.rotateAxis(spin, n.x, n.y, n.z).rotateAxis(spin * 0.7f, v.x, v.y, v.z);
            v.rotateAxis(spin, n.x, n.y, n.z);
            Vector3f[] q = new Vector3f[4];
            for (int k = 0; k < 4; k++) {
                float a = (k + rnd.nextFloat() * 0.7f) * Mth.HALF_PI;
                q[k] = new Vector3f(at).add(new Vector3f(u).mul(Mth.cos(a) * s)).add(new Vector3f(v).mul(Mth.sin(a) * s));
            }
            shards.add(q);
        }
        float alpha = 1 - f * f;
        if (Cubes.on()) {
            // A piece of that sky: a flat crust of cubes, light along its broken edge.
            Cubes.draw(c, ps, pen -> {
                for (int i = 0; i < shards.size(); i++) {
                    Vector3f[] q = shards.get(i);
                    Vector3f mid = new Vector3f(q[0]).add(q[1]).add(q[2]).add(q[3]).mul(0.25f);
                    float wide = Math.max(q[0].distance(q[2]), q[1].distance(q[3]));
                    int n = Mth.clamp(Math.round(wide / 0.85f), 2, 5);
                    for (int a = 0; a < n; a++) for (int b = 0; b < n; b++) {
                        float s = (a + 0.5f) / n, k = (b + 0.5f) / n, v = Cubes.hash(i * 17 + a, b + 3);
                        boolean edge = a == 0 || b == 0 || a == n - 1 || b == n - 1;
                        if (edge && v < 0.3f) continue;
                        Vector3f p = new Vector3f(q[0]).lerp(q[1], s).lerp(new Vector3f(q[3]).lerp(q[2], s), k);
                        pen.cube(p.x, p.y, p.z, wide / n * 0.36f * alpha, edge && v > 0.62f ? 0xB9DCFF : v > 0.93f ? 0xE8F4FF : v > 0.5f ? 0x0C1428 : 0x060A16);
                    }
                }
            });
            return;
        }
        Glow.painted(c, ps, quads -> {
            for (Vector3f[] q : shards) for (Vector3f p : q) quads.vertex(p, 0.01f, 0.015f, 0.035f, alpha);
        });
        for (int i = 0; i < shards.size(); i += 2) {
            Vector3f[] q = shards.get(i);
            Glow.strip(c, ps, new Vector3f[] {q[0], q[1], q[2], q[3], q[0]}, 0.04f, 0.7f, 0.85f, 1f, 0.8f * alpha, Glow.cameraLocal(ps));
        }
    }
}
