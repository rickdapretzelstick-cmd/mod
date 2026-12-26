package dev.rick.jjk.client.firstdeath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.firstdeath.Staging;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Hakari's left arm: knocked off him in cubes the size of a pixel of his skin, and built again out of them, shoulder to
 * fingertips, on the jackpot. The arm is drawn once into {@link Cells}, wherever its pose has it, and each pixel of its faces
 * becomes a little cube; so any skin, slim or not, its sleeve, and any armour on it all come apart and back the same way.
 */
final class VoxelArm {
    private static final float FLY = 7, SPREAD = 23, GREEN = 7;

    private VoxelArm() {}

    /** Whether the arm is anything but simply there. */
    static boolean active(float t) {
        return t >= 1 && t < Staging.REGROW + SPREAD + FLY + GREEN + 1;
    }

    /** One pixel of the arm: the middle of its cube, the three ways its edges go, and its place on the texture. */
    private record Cell(Vector3f at, Vector3f x, Vector3f y, Vector3f n, float u, float v, float along, int seed, boolean sleeve) {}

    /** Takes the arm's quads and cuts them into pixels. */
    private static final class Cells implements VertexConsumer {
        final List<Cell> out = new ArrayList<>(512);
        private final Vector3f root;
        private final float px;
        private final float[][] q = new float[4][5];
        private int i;
        private float[] cur;

        Cells(Vector3f root, float px) {
            this.root = root;
            this.px = px;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            q[i] = new float[] {x, y, z, u, v};
            if (++i < 4) return;
            i = 0;
            Vector3f a = p(0), ex = p(1).sub(a), ey = p(3).sub(a);
            float lx = ex.length() / px, ly = ey.length() / px;
            if (lx < 0.4f || ly < 0.4f) return;
            int nX = Math.max(1, Mth.floor(lx + 0.4f)), nY = Math.max(1, Mth.floor(ly + 0.4f));
            // (The skin's second layer stands a quarter of a pixel proud, so its edges are never whole pixels.)
            boolean sleeve = Math.abs(lx - Math.round(lx)) > 0.2f || Math.abs(ly - Math.round(ly)) > 0.2f;
            Vector3f sx = new Vector3f(ex).div(nX), sy = new Vector3f(ey).div(nY), n = new Vector3f(nx, ny, nz).normalize();
            for (int j = 0; j < nX; j++) for (int k = 0; k < nY; k++) {
                float fx = (j + 0.5f) / nX, fy = (k + 0.5f) / nY;
                Vector3f at = new Vector3f(a).add(new Vector3f(ex).mul(fx)).add(new Vector3f(ey).mul(fy)).sub(new Vector3f(n).mul(px / 2));
                float tu = q[0][3] + (q[1][3] - q[0][3]) * fx + (q[3][3] - q[0][3]) * fy, tv = q[0][4] + (q[1][4] - q[0][4]) * fx + (q[3][4] - q[0][4]) * fy;
                out.add(new Cell(at, sx, sy, n, tu, tv, Mth.clamp(at.distance(root) / (12.5f * px), 0, 1), out.size() * 7919 + 13, sleeve));
            }
        }

        private Vector3f p(int k) {
            return new Vector3f(q[k][0], q[k][1], q[k][2]);
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { cur = new float[] {x, y, z, 0, 0}; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setColor(int c) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { cur[3] = u; cur[4] = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setUv3(float u, float v) { return this; }
        @Override public VertexConsumer setLineWidth(float w) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { addVertex(cur[0], cur[1], cur[2], -1, cur[3], cur[4], 0, 0, x, y, z); return this; }
    }

    private static List<Cell> cells(ModelPart root, ModelPart arm, PoseStack.Pose pose) {
        PoseStack ps = new PoseStack();
        ps.last().set(pose);
        root.translateAndRotate(ps);
        PoseStack at = new PoseStack();
        at.last().set(ps.last());
        arm.translateAndRotate(at);
        Matrix4f m = at.last().pose();
        Cells c = new Cells(m.transformPosition(new Vector3f()), m.transformDirection(new Vector3f(0, 1, 0)).length() / 16);
        arm.render(ps, c, 0, 0, -1);
        return c.out;
    }

    private static float rnd(int seed, int k) {
        int h = seed * 0x9E3779B1 + k * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }

    /** The cubes in their own colours: flying off him, or home and being arm again. */
    static void skin(ModelPart root, ModelPart arm, PoseStack.Pose pose, VertexConsumer out, float t, Vector3f away, int light, int overlay, int tint) {
        for (Cell c : cells(root, arm, pose)) {
            Vector3f at = new Vector3f(c.at);
            float size;
            if (t < Staging.REGROW) {
                float since = t - 1 - 2.5f * (1 - c.along) * rnd(c.seed, 9), life = 11 + 9 * rnd(c.seed, 1);
                size = since <= 0 ? 1 : 1 - (since / life) * (since / life);
                if (size <= 0.05f) continue;
                if (since > 0) {
                    // Off the way the blow went, spreading and falling. (Quick at first, then hanging: it is his whole world.)
                    float k = 1 - (float) Math.exp(-since * 0.16f);
                    at.add(new Vector3f(away).mul(k * (0.5f + 1.5f * rnd(c.seed, 2))))
                            .add(k * 1.1f * (rnd(c.seed, 3) - 0.5f), k * (1.2f * rnd(c.seed, 4) - 0.25f) - 0.0035f * since * since, k * 1.1f * (rnd(c.seed, 5) - 0.5f));
                }
            } else {
                float since = t - start(c) - FLY;
                if (since < 0) continue;
                // It snaps in a touch too big, and settles.
                size = 1 + 0.35f * (1 - Mth.clamp(since / 4, 0, 1));
            }
            // (One that is simply where it belongs is only its own piece of the arm's surface.)
            if (size == 1) face(out, c, at, new Vector3f(c.n).mul((c.x.length() + c.y.length()) / 4), new Vector3f(c.x).div(2), new Vector3f(c.y).div(2), tint, light, overlay, false, 1);
            else cube(out, c, at, size, tint, light, overlay, false);
        }
    }

    private static float start(Cell c) {
        return Staging.REGROW + c.along * SPREAD + 2 * rnd(c.seed, 1) - 1;
    }

    /** The same cubes while they are still only energy: coming in from round about, and glowing until they have taken. */
    static void energy(ModelPart root, ModelPart arm, PoseStack.Pose pose, VertexConsumer out, float t) {
        if (t < Staging.REGROW - 1) return;
        for (Cell c : cells(root, arm, pose)) {
            if (c.sleeve) continue;
            float since = t - start(c);
            if (since < 0 || since > FLY + GREEN) continue;
            Vector3f at = new Vector3f(c.at);
            float size, a, k = Mth.clamp(since / FLY, 0, 1);
            if (k < 1) {
                float left = (1 - k) * (1 - k), turn = left * 5;
                at.add(new Vector3f(c.n).mul(left * (0.25f + 0.55f * rnd(c.seed, 2))))
                        .add(left * 0.6f * Mth.sin(turn + 6 * rnd(c.seed, 3)), left * (0.7f * rnd(c.seed, 4) - 0.35f), left * 0.6f * Mth.cos(turn + 6 * rnd(c.seed, 3)));
                size = 0.55f + 0.5f * k;
                a = Math.min(1, k * 4);
            } else {
                size = 1.1f + 0.35f * (1 - Mth.clamp((since - FLY) / 4, 0, 1));
                a = 1 - (since - FLY) / GREEN;
            }
            float white = Mth.clamp(1 - Math.abs(since - FLY) / 2.5f, 0, 1);
            int r = (int) Mth.lerp(white, 60 + 40 * rnd(c.seed, 6), 235), g = 255, b = (int) Mth.lerp(white, 140 + 50 * rnd(c.seed, 6), 245);
            cube(out, c, at, size, (int) (a * 255) << 24 | r << 16 | g << 8 | b, 0, 0, true);
        }
    }

    private static void cube(VertexConsumer out, Cell c, Vector3f at, float size, int color, int light, int overlay, boolean plain) {
        float h = size / 2;
        Vector3f x = new Vector3f(c.x).mul(h), y = new Vector3f(c.y).mul(h), z = new Vector3f(c.n).mul((c.x.length() + c.y.length()) / 2 * h);
        face(out, c, at, z, x, y, color, light, overlay, plain, 1);
        face(out, c, at, new Vector3f(z).negate(), y, x, color, light, overlay, plain, 0.7f);
        face(out, c, at, x, y, z, color, light, overlay, plain, 0.85f);
        face(out, c, at, new Vector3f(x).negate(), z, y, color, light, overlay, plain, 0.85f);
        face(out, c, at, y, z, x, color, light, overlay, plain, 0.75f);
        face(out, c, at, new Vector3f(y).negate(), x, z, color, light, overlay, plain, 0.92f);
    }

    private static void face(VertexConsumer out, Cell c, Vector3f at, Vector3f n, Vector3f a, Vector3f b, int color, int light, int overlay, boolean plain, float shade) {
        Vector3f no = new Vector3f(n).normalize();
        if (plain) color = color & 0xFF000000 | (int) ((color >> 16 & 255) * shade) << 16 | (int) ((color >> 8 & 255) * shade) << 8 | (int) ((color & 255) * shade);
        for (int i = 0; i < 4; i++) {
            float p = i == 0 || i == 3 ? -1 : 1, q = i < 2 ? -1 : 1;
            float X = at.x + n.x + a.x * p + b.x * q, Y = at.y + n.y + a.y * p + b.y * q, Z = at.z + n.z + a.z * p + b.z * q;
            if (plain) out.addVertex(X, Y, Z).setColor(color);
            else out.addVertex(X, Y, Z, color, c.u, c.v, overlay, light, no.x, no.y, no.z);
        }
    }
}
