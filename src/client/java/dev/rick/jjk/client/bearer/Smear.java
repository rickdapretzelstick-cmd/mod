package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.model.Faces;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Something too fast for the eye, the way it is drawn by hand: for a moment the thing itself is as long as the way it went. A model
 * drawn into this has its front already there and its back still here, in bands that don't quite keep up with one another, and it is thin
 * where it is oldest.
 */
final class Smear extends Faces {
    /** How high a band is, and how far what is smeared reaches before and behind the middle of it (blocks). */
    private static final float BAND = 0.06f, HALF = 0.55f, MIDDLE = 1.15f;

    /** How far along its front and its back are (0 where it was, 1 where it is). */
    record Look(Path path, float front, float back, int seed, float big) {}

    private final Look look;
    /** How far it reaches and how high its middle is, as large as this one is. */
    private final float half, middle;
    private final Matrix4f here;
    private final Vector3f at, way, side, p = new Vector3f();
    private final Matrix4f in;
    /** The way it went, and which way it was going there, at so many places along it. */
    private static final int PARTS = 96;
    private final Vector3f[] places = new Vector3f[PARTS + 1], ways = new Vector3f[PARTS + 1];
    private final Vector3f place = new Vector3f(), goes = new Vector3f();
    private final float[][] to = new float[4][3];

    /** {@code here}: the world's own axes, about a place that is {@code from} in it. */
    Smear(VertexConsumer out, Matrix4f here, Vec3 from, Look look) {
        super(out);
        this.look = look;
        half = HALF * look.big;
        middle = MIDDLE * look.big;
        this.here = here;
        in = new Matrix4f(here).invert();
        at = look.path.from().subtract(from).toVector3f();
        Vec3 w = look.path.way(0);
        way = w.toVector3f();
        side = Path.side(w).toVector3f();
        for (int i = 0; i <= PARTS; i++) {
            places[i] = look.path.at(i / (double) PARTS).subtract(from).toVector3f();
            ways[i] = look.path.way(i / (double) PARTS).toVector3f();
        }
    }

    @Override
    protected void face() {
        float high = 0;
        for (float[] c : v) high += in.transformPosition(p.set(c[0], c[1], c[2])).y / 4;
        int band = Mth.floor((high - at.y) / BAND);
        // (Neighbours go nearly together, and now and then one hangs back a long way.)
        float own = Phase.hash(band, look.seed), wave = 0.5f + 0.5f * Mth.sin(band * 0.55f + look.seed), slow = 0.10f * wave + 0.16f * own * own, long_ = (float) look.path.length();
        float front = look.front - slow * 0.5f * (1 - look.front), back = Math.max(0, look.back - slow * 1.6f * Mth.sin(Mth.PI * Mth.clamp(look.back, 0, 1)));
                float near = 99;
        for (int i = 0; i < 4; i++) {
            in.transformPosition(p.set(v[i][0], v[i][1], v[i][2])).sub(at);
            float along = p.x * way.x + p.z * way.z, off = p.x * side.x + p.z * side.z, k = Mth.clamp((along + half) / (2 * half), 0, 1);
            // (At its front it is all there; behind that it is drawn out, and comes to next to nothing.)
            float q = Mth.lerp(k, back, front), thin = Mth.lerp(Math.min(1, (front - back) * long_ / 2.5f), 1, 0.22f + 0.78f * (float) Math.pow(k, 0.7));
            float n = Mth.clamp(q, 0, 1) * PARTS;
            int a = Math.min(PARTS - 1, (int) n);
            places[a].lerp(places[a + 1], n - a, place);
            ways[a].lerp(ways[a + 1], n - a, goes).normalize();
            // (Across it, and along it, as the way turns.)
            float x = off * thin;
            here.transformPosition(p.set(place.x - goes.z * x + goes.x * along, place.y + middle + (p.y - middle) * thin, place.z + goes.x * x + goes.z * along));
            to[i][0] = p.x;
            to[i][1] = p.y;
            to[i][2] = p.z;
            near = Math.min(near, p.length());
        }
        // (Past somebody's own eyes it is gone: it must never be a wall.)
        if (near < 0.8f + 1.2f * own || !looks(to)) return;
        for (int i = 0; i < 4; i++) put(v[i], to[i][0], to[i][1], to[i][2]);
    }
}
