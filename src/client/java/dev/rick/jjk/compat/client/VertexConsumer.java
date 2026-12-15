package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The 1.21+ vertex API the mod is written against (addVertex/setColor/..., a vertex ends when the next begins), over
 * 1.20.1's (vertex/color/.../endVertex in format order). {@link #of} adapts a vanilla consumer; call {@link #flush}
 * (the collector does) after the last vertex.
 */
public interface VertexConsumer {
    VertexConsumer addVertex(float x, float y, float z);

    VertexConsumer setColor(int r, int g, int b, int a);

    VertexConsumer setUv(float u, float v);

    VertexConsumer setUv1(int u, int v);

    VertexConsumer setUv2(int u, int v);

    VertexConsumer setNormal(float x, float y, float z);

    default VertexConsumer setUv3(float u, float v) {
        return this;
    }

    default VertexConsumer setLineWidth(float width) {
        return this;
    }

    /** Ends the last vertex (a no-op for wrappers that pass straight through). */
    default void flush() {}

    default VertexConsumer setColor(int argb) {
        return setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    default VertexConsumer setColor(float r, float g, float b, float a) {
        return setColor((int) (r * 255f), (int) (g * 255f), (int) (b * 255f), (int) (a * 255f));
    }

    default VertexConsumer setWhiteAlpha(int a) {
        return setColor(255, 255, 255, a);
    }

    default VertexConsumer setLight(int packed) {
        return setUv2(packed & 0xFFFF, packed >> 16 & 0xFFFF);
    }

    default VertexConsumer setOverlay(int packed) {
        return setUv1(packed & 0xFFFF, packed >> 16 & 0xFFFF);
    }

    default VertexConsumer addVertex(Vector3f p) {
        return addVertex(p.x(), p.y(), p.z());
    }

    default VertexConsumer addVertex(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(x, y, z, new Vector3f());
        return addVertex(v.x(), v.y(), v.z());
    }

    default VertexConsumer addVertex(PoseStack.Pose pose, float x, float y, float z) {
        return addVertex(pose.pose(), x, y, z);
    }

    default VertexConsumer addVertex(PoseStack.Pose pose, Vector3f p) {
        return addVertex(pose, p.x(), p.y(), p.z());
    }

    default VertexConsumer setNormal(PoseStack.Pose pose, float x, float y, float z) {
        Vector3f n = pose.normal().transform(new Vector3f(x, y, z)).normalize();
        return setNormal(n.x(), n.y(), n.z());
    }

    default VertexConsumer setNormal(PoseStack.Pose pose, Vector3f n) {
        return setNormal(pose, n.x(), n.y(), n.z());
    }

    default void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        addVertex(x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
    }

    /** Adapts a vanilla 1.20.1 consumer. */
    static Emit of(com.mojang.blaze3d.vertex.VertexConsumer out) {
        return new Emit(out);
    }

    /** Buffers one vertex at a time and writes it whole, in format order, when the next starts or on flush. */
    final class Emit implements VertexConsumer {
        private final com.mojang.blaze3d.vertex.VertexConsumer out;
        private boolean open;
        private float x, y, z, u, v, nx, ny = 1, nz;
        private int r = 255, g = 255, b = 255, a = 255, ou, ov = 10, lu = 240, lv = 240;

        Emit(com.mojang.blaze3d.vertex.VertexConsumer out) {
            this.out = out;
        }

        public com.mojang.blaze3d.vertex.VertexConsumer vanilla() {
            flush();
            return out;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            flush();
            open = true;
            this.x = x; this.y = y; this.z = z;
            r = g = b = a = 255;
            u = v = 0;
            ou = OverlayTexture.NO_OVERLAY & 0xFFFF; ov = OverlayTexture.NO_OVERLAY >> 16 & 0xFFFF;
            lu = 240; lv = 240;
            nx = 0; ny = 1; nz = 0;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            this.r = r; this.g = g; this.b = b; this.a = a;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.u = u; this.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            ou = u; ov = v;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            lu = u; lv = v;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            nx = x; ny = y; nz = z;
            return this;
        }

        @Override
        public void flush() {
            if (!open) return;
            open = false;
            out.vertex(x, y, z).color(r, g, b, a).uv(u, v).overlayCoords(ou, ov).uv2(lu, lv).normal(nx, ny, nz).endVertex();
        }
    }

    /** The other way: a vanilla consumer over one of these (for vanilla model code drawing into a mod consumer). */
    static com.mojang.blaze3d.vertex.VertexConsumer vanilla(VertexConsumer c) {
        if (c instanceof Emit e) return e.vanilla();
        return new com.mojang.blaze3d.vertex.DefaultedVertexConsumer() {
            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer vertex(double x, double y, double z) {
                c.addVertex((float) x, (float) y, (float) z);
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer color(int r, int g, int b, int a) {
                c.setColor(r, g, b, a);
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer uv(float u, float v) {
                c.setUv(u, v);
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer overlayCoords(int u, int v) {
                c.setUv1(u, v);
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer uv2(int u, int v) {
                c.setUv2(u, v);
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer normal(float x, float y, float z) {
                c.setNormal(x, y, z);
                return this;
            }

            @Override
            public void endVertex() {}
        };
    }
}
