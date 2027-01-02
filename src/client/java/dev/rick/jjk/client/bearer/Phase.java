package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.model.Faces;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Something too fast to see: a model of cubes drawn into this comes out in flat slices that have slid off one another along the way it
 * went, smeared out that way, with more and more of it not there. Cubes stay whole; nothing is blended that doesn't have to be.
 */
final class Phase extends Faces {
    /** How high a slice is (blocks). */
    private static final float SLICE = 0.085f;

    /**
     * @param slide how far its slices are off one another (blocks)
     * @param smear how much longer it is, the way it goes
     * @param gone  0 all of it is there, 1 none
     * @param seed  another number, another arrangement
     */
    record Look(Vec3 way, float slide, float smear, float gone, int seed) {}

    private final Look look;
    private final Vector3f from, up, way;

    /** {@code here}: as it was where the thing stands, before it was turned or scaled. */
    Phase(VertexConsumer out, Matrix4f here, Look look) {
        super(out);
        this.look = look;
        from = here.transformPosition(new Vector3f());
        up = here.transformDirection(new Vector3f(0, 1, 0));
        way = here.transformDirection(new Vector3f((float) look.way.x, 0, (float) look.way.z));
    }

    /** As good as random, and the same every time. */
    static float hash(int a, int b) {
        int h = a * 0x27D4EB2D ^ b * 0x165667B1;
        h = (h ^ h >>> 15) * 0x85EBCA6B;
        h = (h ^ h >>> 13) * 0xC2B2AE35;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    @Override
    protected void face() {
        float y = 0, along = 0;
        for (float[] p : v) {
            float x = p[0] - from.x, h = p[1] - from.y, z = p[2] - from.z;
            y += (x * up.x + h * up.y + z * up.z) / 4;
            along += (x * way.x + h * way.y + z * way.z) / 4;
        }
        int slice = Mth.floor(y / SLICE);
        float own = hash(slice, look.seed), bit = hash(slice * 31 + Mth.floor(along / 0.1f), look.seed + 7);
        // (Whole slices go first, and the rest in crumbs, from the back.)
        if (own < look.gone * 0.75f || bit < look.gone * 1.25f - 0.25f) return;
        float off = (hash(slice, look.seed + 3) - 0.5f) * 2;
        // (Every so often one is a long way out.)
        off = look.slide * off * (hash(slice, look.seed + 5) > 0.8f ? 2.2f : 0.8f) + along * look.smear;
        for (float[] p : v) {
            p[0] += way.x * off;
            p[1] += way.y * off;
            p[2] += way.z * off;
        }
        if (looks(v)) for (float[] p : v) put(p, p[0], p[1], p[2]);
    }
}
