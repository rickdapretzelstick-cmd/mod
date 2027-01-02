package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.model.Faces;
import dev.rick.jjk.client.model.Moves;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A smear frame, for something small in the air: for as long as it goes too fast for the eye it is all along the way it came, its front where
 * it is and its back where it was a moment ago, round whatever bend it took. In bands that don't quite keep up with each other, and thin where
 * it is oldest. A model of cubes is drawn into this.
 */
final class Stretch implements VertexConsumer, Moves {
    /** How high a band is, and how far what is smeared reaches from its middle (blocks). */
    private static final float BAND = 0.07f, HALF = 0.42f;

    /** The way it came: so many places, evenly in time, from where it is ({@code at[0]}, nothing) back to where it was. World axes, blocks. */
    record Way(Vector3f[] at, float length, float much) {}

    private final VertexConsumer out;
    private final Vector3f mid, on, up, p = new Vector3f(), t = new Vector3f(), to = new Vector3f();
    private final Vector3f[] back;
    private final float much, thin;
    private final int seed;

    /** {@code here}: the world's own axes, about the middle of the thing. */
    Stretch(VertexConsumer out, Matrix4f here, Way way, int seed) {
        this.out = Faces.seen(out);
        this.seed = seed;
        much = way.much;
        thin = Math.min(1, way.length / 1.3f) * much;
        mid = here.transformPosition(new Vector3f());
        back = new Vector3f[way.at.length];
        for (int i = 0; i < back.length; i++) back[i] = here.transformDirection(new Vector3f(way.at[i]));
        on = new Vector3f(back[back.length - 1]).negate();
        if (on.lengthSquared() < 1e-8f) on.set(0, 0, 1);
        on.normalize();
        // (Bands lie along it, one over the other.)
        up = here.transformDirection(new Vector3f(0, 1, 0));
        up.sub(new Vector3f(on).mul(up.dot(on)));
        if (up.lengthSquared() < 1e-3f) up.set(here.transformDirection(new Vector3f(1, 0, 0)));
        up.normalize();
    }

    static float hash(int a, int b) {
        int h = a * 0x27D4EB2D ^ b * 0x165667B1;
        h = (h ^ h >>> 15) * 0x85EBCA6B;
        return ((h ^ h >>> 13) & 0xFFFF) / 65535f;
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
        float along = p.dot(on), high = p.dot(up);
        float k = Mth.clamp((HALF - along) / (2 * HALF), 0, 1);
        // (Now and then one hangs back a long way, and most nearly keep up.)
        float own = hash(Mth.floor(high / BAND), seed), q = Mth.clamp(k * (0.62f + 0.38f * own * own) + 0.06f * own, 0, 1) * much;
        float w = Mth.lerp(k * thin, 1, 0.30f);
        float n = q * (back.length - 1);
        int i = Math.min(back.length - 2, (int) n);
        back[i].lerp(back[i + 1], n - i, t);
        // What is across it is drawn in; what is along it stays as it was, and goes back to where it was then.
        float a = along * (1 - w);
        to.set(mid.x + p.x * w + on.x * a + t.x, mid.y + p.y * w + on.y * a + t.y, mid.z + p.z * w + on.z * a + t.z);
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
