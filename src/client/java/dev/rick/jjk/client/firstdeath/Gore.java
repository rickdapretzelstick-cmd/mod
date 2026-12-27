package dev.rick.jjk.client.firstdeath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.anim.rig.MeshSplit;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What has been blown out of a body: bites out of the chest, the belly and the head, a pixel of the skin at a time, and what
 * is under it (flesh, ribs, a spine; the bone of the head). The skin and all that is worn over it lose the same pixels,
 * so it is right for any skin. Everything is measured on the body at rest, in pixels, so it moves with every pose.
 */
public final class Gore {
    /**
     * How much of each there is (0..1), and how brightly it is growing back.
     *
     * @param shoulder the left shoulder and the ribs under it, @param side the left of the belly, @param gash across the right
     *                 of the head, @param brow a hole in the forehead
     */
    public record Wounds(float shoulder, float side, float gash, float brow, float mend) {
        public static final Wounds NONE = new Wounds(0, 0, 0, 0, 0);

        boolean body() {
            return shoulder > 0.01f || side > 0.01f;
        }

        boolean head() {
            return gash > 0.01f || brow > 0.01f;
        }
    }

    private Gore() {}

    private static float rnd(int x, int y, int z) {
        int h = x * 0x9E3779B1 + y * 0x85EBCA6B + z * 0xC2B2AE35;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }

    private static float bite(float x, float y, float z, float cx, float cy, float cz, float rx, float ry, float rz, float k) {
        if (k <= 0.01f) return -9;
        float a = (x - cx) / (rx * k), b = (y - cy) / (ry * k), c = (z - cz) / (rz * k);
        return 1 - (float) Math.sqrt(a * a + b * b + c * c);
    }

    /** Above 0: gone. */
    private static float chest(Wounds w, float x, float y, float z) {
        return Math.max(bite(x, y, z, 5.0f, 2.2f, -0.4f, 5.2f, 5.6f, 4.6f, w.shoulder), bite(x, y, z, 4.6f, 9.4f, -0.5f, 4.6f, 3.5f, 4.6f, w.side));
    }

    private static float head(Wounds w, float x, float y, float z) {
        // (Slantwise: down from the crown towards the eye.)
        float s = z + 1.0f + 0.35f * (y + 6);
        return Math.max(bite(x, y, s, -3.6f, -7.2f, 0, 2.4f, 4.4f, 1.4f, w.gash), bite(x, y, z, 0.6f, -6.6f, -4.4f, 2.5f, 2.2f, 2.8f, w.brow));
    }

    private static float field(Wounds w, boolean head, float x, float y, float z) {
        return head ? head(w, x, y, z) : chest(w, x, y, z);
    }

    /** Whether a pixel of the outside is missing. */
    private static boolean pixel(Wounds w, boolean head, float x, float y, float z) {
        int i = Mth.floor(x), j = Mth.floor(y), k = Mth.floor(z);
        return field(w, head, i + 0.5f, j + 0.5f, k + 0.5f) + 0.22f * (rnd(i, j, k) - 0.5f) > 0;
    }

    /** Draws the model's body and head without what is missing of them. (The caller has hidden both.) */
    static void skin(HumanoidModel<?> m, PoseStack.Pose pose, VertexConsumer out, Wounds w, int light, int overlay, int tint) {
        if (w.head() && m.head.visible) part(m.root(), m.head, null, pose, out, w, true, light, overlay, tint);
        if (!w.body() || !m.body.visible) return;
        ModelPart lower = m.body.hasChild(MeshSplit.LOWER) ? m.body.getChild(MeshSplit.LOWER) : null;
        boolean seen = lower != null && lower.visible;
        if (lower != null) lower.visible = false;
        try {
            part(m.root(), m.body, null, pose, out, w, false, light, overlay, tint);
        } finally {
            if (lower != null) lower.visible = seen;
        }
        if (seen) part(m.root(), lower, m.body, pose, out, w, false, light, overlay, tint);
    }

    /** Where a part's own space is, and (for the belly) how far down the body it begins. */
    private static Matrix4f space(ModelPart root, ModelPart part, ModelPart parent, PoseStack.Pose pose, PoseStack before) {
        before.last().set(pose);
        root.translateAndRotate(before);
        if (parent != null) parent.translateAndRotate(before);
        PoseStack at = new PoseStack();
        at.last().set(before.last());
        part.translateAndRotate(at);
        Matrix4f m = new Matrix4f(at.last().pose()).scale(1 / 16f);
        return parent == null ? m : m.translate(-part.getInitialPose().x(), -part.getInitialPose().y(), -part.getInitialPose().z());
    }

    private static void part(ModelPart root, ModelPart part, ModelPart parent, PoseStack.Pose pose, VertexConsumer out, Wounds w, boolean head, int light, int overlay, int tint) {
        PoseStack ps = new PoseStack();
        Matrix4f m = space(root, part, parent, pose, ps), back = new Matrix4f(m).invert();
        VoxelArm.Cells c = new VoxelArm.Cells(new Vector3f(), m.transformDirection(new Vector3f(0, 1, 0)).length());
        part.render(ps, c, 0, 0, -1);
        for (VoxelArm.Cell cell : c.out) {
            Vector3f p = back.transformPosition(new Vector3f(cell.at()));
            if (pixel(w, head, p.x, p.y, p.z)) continue;
            VoxelArm.face(out, cell, cell.at(), new Vector3f(cell.n()).mul((cell.x().length() + cell.y().length()) / 4), new Vector3f(cell.x()).div(2), new Vector3f(cell.y()).div(2), tint, light, overlay, false, 1);
        }
    }

    // ---------------------------------------------------------------- the inside

    /** What is seen in there. ({@code out}: position and colour only.) */
    static void inside(HumanoidModel<?> m, PoseStack.Pose pose, VertexConsumer out, Wounds w, int light) {
        float lit = Math.max(0.30f, Math.max(LightCoordsUtil.block(light) / 15f, 0.85f * LightCoordsUtil.sky(light) / 15f));
        if (w.head()) hollow(space(m.root(), m.head, null, pose, new PoseStack()), out, w, true, -4, -8, -4, 4, 0, 4, lit);
        if (!w.body()) return;
        ModelPart lower = m.body.hasChild(MeshSplit.LOWER) ? m.body.getChild(MeshSplit.LOWER) : null;
        Matrix4f chest = space(m.root(), m.body, null, pose, new PoseStack());
        hollow(chest, out, w, false, -4, 0, -2, 4, 8, 2, lit);
        hollow(lower == null ? chest : space(m.root(), lower, m.body, pose, new PoseStack()), out, w, false, -4, 8, -2, 4, 12, 2, lit);
    }

    /** Half a pixel of him: 0 if there is nothing, else what colour it is. */
    private static int solid(Wounds w, boolean head, float x, float y, float z) {
        float deep = head ? Math.min(4 - Math.abs(x), Math.min(4 - Math.abs(z), Math.min(-y, y + 8))) : Math.min(4 - Math.abs(x), 2 - Math.abs(z));
        if (!head && y < 1) deep = Math.min(deep, y);
        if (deep < 0) return 0;
        int i = Mth.floor(x * 2), j = Mth.floor(y * 2), k = Mth.floor(z * 2);
        float n = rnd(i + 91, j, k), f = field(w, head, x, y, z);
        if (deep < 1) {
            if (pixel(w, head, x, y, z)) return 0;
            if (deep < 0.5f) return shade(0x7A1410, 0.8f + 0.4f * n);
            return head ? shade(0xE6DAC0, 0.82f + 0.2f * n) : n > 0.7f ? 0xE0B070 : shade(0x9C1C18, 0.8f + 0.4f * n);
        }
        if (head) {
            // (Bone, as far in as it goes: cracked, and wet in the cracks.)
            boolean crack = (i * 2 + j * 3 + (int) (3 * rnd(j, k >> 1, 5))) % 7 == 0;
            return crack ? shade(0x7A1410, 0.8f + 0.3f * n) : n > 0.8f ? shade(0xB4483C, 0.95f) : shade(0xDCCFB4, 0.70f + 0.22f * n);
        }
        // What stands out of it: ribs round the lung, the collar bone, the spine.
        float round = (float) Math.sqrt(x * x / 9.6f + z * z / 1.0f);
        boolean rib = y > 1 && y < 8 && j % 3 == 0 && round > 0.62f && round < 1.12f, collar = y > 0.4f && y < 1.1f && z < -0.4f, spine = Math.abs(x) < 0.8f && z > 0.2f;
        if (rib || collar || spine) {
            if (f + 0.3f * (rnd(j, k > 0 ? 1 : 0, 7) - 0.5f) < (spine ? 9 : 0.42f)) return shade(n > 0.86f ? 0xB04A3C : 0xEFE4CC, (spine && j % 3 == 0 ? 0.68f : 0.88f) + 0.14f * n);
            return 0;
        }
        if (f + 0.24f * (n - 0.5f) > -0.05f) return 0;
        if (y > 8) return (j + Mth.floor(1.2f * Mth.sin(i * 0.9f))) % 3 == 0 ? shade(0x8E2A26, 0.9f + 0.2f * n) : shade(0xC4685A, 0.8f + 0.3f * n);
        return shade(n > 0.75f ? 0xB03028 : 0x8C1612, 0.75f + 0.4f * n);
    }

    private static int shade(int c, float k) {
        return Math.min(255, (int) ((c >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((c >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((c & 255) * k));
    }

    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final float[] LIGHT = {0.82f, 0.82f, 0.62f, 1.05f, 0.92f, 0.92f};

    private static void hollow(Matrix4f m, VertexConsumer out, Wounds w, boolean head, int x0, int y0, int z0, int x1, int y1, int z1, float lit) {
        int nx = (x1 - x0) * 2, ny = (y1 - y0) * 2, nz = (z1 - z0) * 2;
        int[] g = new int[nx * ny * nz];
        for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) for (int k = 0; k < nz; k++) g[(i * ny + j) * nz + k] = solid(w, head, x0 + (i + 0.5f) / 2, y0 + (j + 0.5f) / 2, z0 + (k + 0.5f) / 2);
        for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) for (int k = 0; k < nz; k++) {
            int c = g[(i * ny + j) * nz + k];
            if (c == 0) continue;
            for (int s = 0; s < 6; s++) {
                int a = i + SIDES[s][0], b = j + SIDES[s][1], d = k + SIDES[s][2];
                // (The outside has its skin on.)
                if (a < 0 || b < 0 || d < 0 || a >= nx || b >= ny || d >= nz || g[(a * ny + b) * nz + d] != 0) continue;
                int col = shade(c, lit * LIGHT[s]);
                if (w.mend > 0) {
                    int q = 0;
                    for (int n = 0; n < 24; n += 8) q |= Math.round(Mth.lerp(0.85f * w.mend, col >> n & 255, 0x8CFFC8 >> n & 255)) << n;
                    col = q;
                }
                quad(m, out, x0 + (i + 0.5f) / 2, y0 + (j + 0.5f) / 2, z0 + (k + 0.5f) / 2, SIDES[s], 0xFF000000 | col);
            }
        }
    }

    private static void quad(Matrix4f m, VertexConsumer out, float x, float y, float z, int[] n, int color) {
        float h = 0.25f;
        for (int v = 0; v < 8; v++) {
            int q = v < 4 ? v : 7 - v;
            float a = q == 0 || q == 3 ? -h : h, b = q < 2 ? -h : h;
            Vector3f p = new Vector3f(x + n[0] * h + (n[0] == 0 ? a : 0), y + n[1] * h + (n[0] != 0 ? a : n[1] == 0 ? b : 0), z + n[2] * h + (n[2] == 0 ? b : 0));
            m.transformPosition(p);
            out.addVertex(p.x, p.y, p.z).setColor(color);
        }
    }
}
