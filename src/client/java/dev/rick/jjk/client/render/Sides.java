package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.model.BbModel;
import org.joml.Matrix4f;

/** The sides of cubes, as quick as they can be put down: there are tens of thousands of them in a big effect. Up, down, +x, -x, +z, -z. */
public final class Sides {
    /** Each side's corners, from the middle: which way along x, y and z. */
    private static final float[][] AT = {
            {-1, 1, -1, -1, 1, 1, 1, 1, 1, 1, 1, -1}, {-1, -1, -1, 1, -1, -1, 1, -1, 1, -1, -1, 1}, {1, -1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1},
            {-1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1}, {-1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1}, {-1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1, -1}};

    private Sides() {}

    /** As {@link #put}, into the silhouette buffer (RenderTypes.outline): that has a texture too. */
    public static void mark(PoseStack.Pose pose, VertexConsumer buf, float x, float y, float z, float h, int side, int mark) {
        float[] at = AT[side];
        for (int i = 0; i < 12; i += 3) buf.addVertex(pose, x + at[i] * h, y + at[i + 1] * h, z + at[i + 2] * h).setUv(0.5f, 0.5f).setColor(mark);
    }

    /** One side of a cube: its middle, half its edge. */
    public static void put(PoseStack.Pose pose, VertexConsumer buf, float x, float y, float z, float h, int side, int argb) {
        Matrix4f m = pose.pose();
        float xx = m.m00() * h, xy = m.m01() * h, xz = m.m02() * h, yx = m.m10() * h, yy = m.m11() * h, yz = m.m12() * h, zx = m.m20() * h, zy = m.m21() * h, zz = m.m22() * h;
        float cx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), cy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), cz = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
        float[] at = AT[side];
        for (int i = 0; i < 12; i += 3) {
            float a = at[i], b = at[i + 1], c = at[i + 2];
            buf.addVertex(cx + a * xx + b * yx + c * zx, cy + a * xy + b * yy + c * zy, cz + a * xz + b * yz + c * zz).setColor(argb);
        }
    }

    /** Which sides of that cube the eye can see (a bit each): never more than three. All of them where that can't be told. */
    public static int seen(PoseStack.Pose pose, float x, float y, float z, float h) {
        Matrix4f m = pose.pose();
        if (!BbModel.fromEye() || Math.abs(m.determinant3x3()) < 1e-12f) return 63;
        float cx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), cy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), cz = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
        // (Square on to two of its edges, whatever the pose has made of it.)
        float det = m.determinant3x3(), r = Math.abs(det) * h, s = Math.signum(det);
        return facing(m.m20(), m.m21(), m.m22(), m.m00(), m.m01(), m.m02(), cx, cy, cz, r, s)
                | facing(m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22(), cx, cy, cz, r, s) << 2
                | facing(m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), cx, cy, cz, r, s) << 4;
    }

    private static int facing(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float r, float s) {
        float d = s * ((ay * bz - az * by) * cx + (az * bx - ax * bz) * cy + (ax * by - ay * bx) * cz);
        return d < -r ? 1 : d > r ? 2 : 0;
    }
}
