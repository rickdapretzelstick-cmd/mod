package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Quaternionf;

/** PoseStack.Pose helpers 1.20.1 lacks (a Pose is only a matrix pair there). */
public final class Poses {
    private Poses() {}

    public static PoseStack.Pose copy(PoseStack.Pose p) {
        PoseStack ps = new PoseStack();
        ps.last().pose().set(p.pose());
        ps.last().normal().set(p.normal());
        return ps.last();
    }

    public static void translate(PoseStack.Pose p, float x, float y, float z) {
        p.pose().translate(x, y, z);
    }

    public static void mulPose(PoseStack.Pose p, Quaternionf q) {
        p.pose().rotate(q);
        p.normal().rotate(q);
    }

    public static void scale(PoseStack.Pose p, float x, float y, float z) {
        p.pose().scale(x, y, z);
        if (x == y && y == z) {
            if (x < 0) p.normal().scale(-1);
        } else {
            float ix = 1f / x, iy = 1f / y, iz = 1f / z, k = (float) Math.cbrt(ix * iy * iz);
            p.normal().scale(k * ix, k * iy, k * iz);
        }
    }
}
