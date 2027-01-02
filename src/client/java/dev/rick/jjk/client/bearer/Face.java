package dev.rick.jjk.client.bearer;

import dev.rick.jjk.client.model.BbModel;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * What the Finger Bearer's face does. Its skin is one piece of cubes, so nothing is swapped and nothing turns on a hinge: the corners of its
 * mouth are drawn out and up (or let down), and its cheeks, the folds in them and its lids go with that, every cube a little. Where
 * things are on it is from tools/voxel_finger_bearer.py (CORNER, GRIN, EYES).
 */
final class Face implements BbModel.Warp {
    /** The corners of its mouth (+1 a grin from ear to ear, 0 as it was made, -1 none); its upper lip; its four lids (1 shut, below 0 wide open); the lower ones. */
    static final int LEFT = 0, RIGHT = 1, SNEER = 2, LID = 3, LOW = 7, ALL = 8;
    private static final float UP = 0.85f, CORNER = 1.12f, GRIN = 29.95f;
    private static final float[][] EYES = {{0.72f, 33.22f, -1.20f, 0.33f}, {-0.72f, 33.22f, -1.20f, 0.33f}, {0.74f, 32.36f, -1.72f, 0.24f}, {-0.74f, 32.36f, -1.72f, 0.24f}};

    /** How far each corner of each cube goes for each of those, worked out once. */
    private static final class Learnt {
        float[] by = new float[0];
        /** (Most of a head never moves.) */
        boolean[] moves = new boolean[0];
        int n;
    }

    private static final Map<String, Learnt> LEARNT = new HashMap<>();

    private final float[] now;
    private final Learnt learnt;

    private Face(float[] now, Learnt learnt) {
        this.now = now;
        this.learnt = learnt;
    }

    @Nullable
    static BbModel.Warp of(String bone, float[] now) {
        return bone.equals("head") || bone.equals("jaw") ? new Face(now, LEARNT.computeIfAbsent(bone, b -> new Learnt())) : null;
    }

    @Override
    public void at(int i, Vector3f v) {
        if (i >= learnt.n) learn(i, v);
        if (!learnt.moves[i]) return;
        int k = i * ALL * 3;
        float x = 0, y = 0, z = 0;
        for (int f = 0; f < ALL; f++, k += 3) {
            x += now[f] * learnt.by[k];
            y += now[f] * learnt.by[k + 1];
            z += now[f] * learnt.by[k + 2];
        }
        v.add(x, y, z);
    }

    private static float bump(float a, float b, float ra, float rb) {
        return (float) Math.exp(-(a * a / (ra * ra) + b * b / (rb * rb)));
    }

    /** 0 at a, 1 at b. */
    private static float step(float a, float b, float x) {
        float k = Mth.clamp((x - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    private void learn(int i, Vector3f v) {
        int width = ALL * 3;
        if (learnt.by.length < (i + 1) * width) learnt.by = Arrays.copyOf(learnt.by, Math.max((i + 1) * width, learnt.by.length * 2));
        if (learnt.moves.length <= i) learnt.moves = Arrays.copyOf(learnt.moves, Math.max(i + 1, learnt.moves.length * 2));
        learnt.n = i + 1;
        float[] by = learnt.by;
        int o = i * width;
        float x = v.x, y = v.y - UP, z = v.z + 0.10f, r = Math.max(0.01f, Mth.sqrt(x * x + z * z)), round = (float) Math.atan2(x, -z), u = Math.abs(round) * 1.5f;
        float front = step(2.5f, 1.9f, u);
        for (int f = LEFT; f <= RIGHT; f++) {
            float s = f == LEFT ? 1 : -1, side = step(-0.25f, 0.25f, s * round * 1.5f) * front;
            float corner = bump(u - CORNER, y - GRIN, 0.55f, 0.50f) * side, cheek = bump(u - 1.25f, y - 30.55f, 0.42f, 0.34f) * side, lip = bump(u - 0.55f, y - 29.15f, 0.5f, 0.35f) * side;
            float turn = s * 0.26f * corner / 1.5f;
            by[o + f * 3] = r * (Mth.sin(round + turn) - Mth.sin(round)) + x / r * 0.11f * cheek;
            by[o + f * 3 + 1] = 0.36f * corner + 0.10f * cheek - 0.07f * lip;
            by[o + f * 3 + 2] = -r * (Mth.cos(round + turn) - Mth.cos(round)) + z / r * 0.11f * cheek;
        }
        by[o + SNEER * 3 + 1] = 0.16f * bump(u - 0.5f, y - 30.14f, 0.42f, 0.22f) * front * step(29.7f, 29.95f, y);
        for (int e = 0; e < 4; e++) {
            float[] at = EYES[e];
            float q = at[3], vx = x - at[0], vy = y - at[1], vz = v.z - at[2], far = Mth.sqrt(vx * vx + vy * vy + vz * vz);
            if (vx * vx + vy * vy > q * q * 2.1f || vz > 0.1f) continue;
            // (From the edge of the lid down to the bottom of the eye; and what is above it is drawn after.)
            float edge = 0.12f * q - 0.25f * vx * Math.signum(at[0]), floor = -Mth.sqrt(Math.max(0.96f * q * q - vx * vx, 0)), gap = Math.max(0, edge - floor), across = step(1.25f * q, 0.85f * q, Math.abs(vx));
            float upper = step(-0.05f * q, 0.05f * q, vy - edge + 0.04f * q) * step(1.35f * q, 0.25f * q, vy - edge) * across;
            float lower = step(0.05f * q, -0.05f * q, vy - floor - 0.04f * q) * step(-0.6f * q, -0.1f * q, vy - floor) * across;
            lid(by, o + (LID + e) * 3, -upper * gap * 0.86f, vx, vy, vz, far, q);
            lid(by, o + LOW * 3, lower * gap * 0.55f, vx, vy, vz, far, q);
        }
        for (int k = o; k < o + width; k++) learnt.moves[i] |= Math.abs(by[k]) > 1e-5f;
    }

    /** That much down (or up), and as far out as it has to be to stay on the ball. */
    private static void lid(float[] by, int k, float down, float x, float y, float z, float far, float q) {
        by[k + 1] += down;
        if (Math.abs(down) < 1e-4f || far > 1.5f * q) return;
        float to = y + down;
        by[k + 2] += Math.min(0, -Mth.sqrt(Math.max(0, far * far - x * x - to * to)) - z) * 0.9f;
    }
}
