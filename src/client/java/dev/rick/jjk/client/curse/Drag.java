package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.model.Faces;
import dev.rick.jjk.client.model.Moves;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A smear frame for one part of something: that part is where it is, and it is still where it was, and it is everything in between. How it got
 * from the one to the other is two matrices, so that an arm that swung is drawn round, and a body that went across a room is drawn across it.
 */
public final class Drag implements VertexConsumer, Moves {
    /** How high a band is, how far a part reaches either way from its middle, and from how far on it is smeared at all, and altogether (blocks). */
    private static final float BAND = 0.08f, HALF = 0.2f, LEAST = 0.22f, FULL = 0.55f;

    private final VertexConsumer out;
    private final Matrix4f half, before;
    private final Vector3f mid, back = new Vector3f(), p = new Vector3f(), a = new Vector3f(), b = new Vector3f(), to = new Vector3f();
    private final float much;
    private final int seed;

    private Drag(VertexConsumer out, Matrix4f half, Matrix4f before, Vector3f mid, Vector3f back, float much, int seed) {
        this.out = Faces.seen(out);
        this.half = half;
        this.before = before;
        this.mid = mid;
        this.back.set(back);
        this.much = much;
        this.seed = seed;
    }

    /** {@code half}, {@code before}: from where anything of it is now to where that was; {@code mid}: its middle. {@code out} itself if it hardly moved. */
    public static VertexConsumer of(VertexConsumer out, Matrix4f half, Matrix4f before, Vector3f mid, int seed) {
        return of(out, half, before, mid, seed, LEAST, FULL);
    }

    public static VertexConsumer of(VertexConsumer out, Matrix4f half, Matrix4f before, Vector3f mid, int seed, float least, float full) {
        Vector3f d = before.transformPosition(new Vector3f(mid)).sub(mid);
        float far = d.length();
        if (far < least || far > 9) return out;
        return new Drag(out, half, before, mid, d.div(far), Math.min(1, (far - least) / (full - least)), seed);
    }

    public static boolean moved(Matrix4f before, Vector3f mid) {
        return before.transformPosition(new Vector3f(mid)).distance(mid) >= LEAST;
    }

    /** (All of a corner at once.) */
    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        move(x, y, z);
        out.addVertex(to.x, to.y, to.z, color, u, v, overlay, light, nx, ny, nz);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        move(x, y, z);
        out.addVertex(to.x, to.y, to.z);
        return this;
    }

    private void move(float x, float y, float z) {
        p.set(x, y, z).sub(mid);
        float along = p.dot(back), k = Mth.clamp(0.5f + along / (2 * HALF), 0, 1);
        float own = Stretch.hash(Mth.floor((p.y - along * back.y + p.x * 0.3f) / BAND), seed), q = Mth.clamp(k * (0.6f + 0.4f * own), 0, 1) * much;
        // (Drawn in across the way it goes, the further back the more.)
        float w = 1 - 0.55f * q;
        p.mul(w).add(back.x * along * (1 - w), back.y * along * (1 - w), back.z * along * (1 - w)).add(mid);
        half.transformPosition(p, a);
        before.transformPosition(p, b);
        // From now, by way of half-way, to then.
        float u = (1 - q) * (1 - 2 * q), v = 4 * q * (1 - q), n = q * (2 * q - 1);
        to.set(p.x * u + a.x * v + b.x * n, p.y * u + a.y * v + b.y * n, p.z * u + a.z * v + b.z * n);
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        out.setColor(r, g, b, a);
        return this;
    }

    @Override
    public VertexConsumer setColor(int c) {
        out.setColor(c);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        out.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        out.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        out.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        out.setUv3(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        out.setNormal(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float w) {
        out.setLineWidth(w);
        return this;
    }
}
