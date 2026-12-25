package dev.rick.jjk.client.anim;

import dev.rick.jjk.client.anim.rig.Bone;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Someone holding a line on something (Ryu pouring out Every Last Drop): whatever their own view does, the body stays
 * squared to that line, the head looks down it, and the pointing (left) arm lies along it, up and down as well.
 */
public final class AimPose {
    private static final class Aim {
        Vec3 dir;
        float yaw, pitch;
        long since, until;
        float last = Float.NaN;
    }

    private static final Map<Integer, Aim> AIMS = new HashMap<>();
    /** Ticks it takes to come onto the line, and to let go of it. */
    private static final float IN = 5, OUT = 5;
    /** The tilt of the head as he sights along his finger (radians). */
    private static final float TILT = 0.16f;

    private AimPose() {}

    /** The line {@code id} is on now, until {@code until} unless it is told again. */
    public static void hold(int id, Vec3 dir, long now, long until) {
        if (dir.lengthSqr() < 1e-6) return;
        Aim a = AIMS.get(id);
        if (a == null || now > a.until + OUT) {
            AIMS.put(id, a = new Aim());
            a.since = now;
            a.yaw = yawOf(dir);
            a.pitch = pitchOf(dir);
        }
        a.dir = dir.normalize();
        a.until = until;
    }

    public static void end(int id, long now) {
        Aim a = AIMS.get(id);
        if (a != null) a.until = Math.min(a.until, now);
    }

    public static void clear() {
        AIMS.clear();
    }

    /** Where their body should face (degrees), or null when they are on no line. */
    @Nullable
    public static Float yaw(int id, long now) {
        Aim a = AIMS.get(id);
        return a == null || now > a.until ? null : yawOf(a.dir);
    }

    private static float yawOf(Vec3 d) {
        return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
    }

    private static float pitchOf(Vec3 d) {
        return (float) -Math.asin(Mth.clamp(d.normalize().y, -1, 1));
    }

    /** Turns the head and the pointing arm of this frame's pose onto the line. {@code bodyYaw} is as it is drawn. */
    static void apply(int id, PoseFrame f, float bodyYaw, float now) {
        Aim a = AIMS.get(id);
        if (a == null) return;
        if (now > a.until + OUT) {
            AIMS.remove(id);
            return;
        }
        // (The line is told a few times a second while he is still choosing it: eased between.)
        float k = Float.isNaN(a.last) ? 1 : 1 - (float) Math.exp(-Math.max(0, now - a.last) * 0.5f);
        a.last = now;
        a.yaw += Mth.wrapDegrees(yawOf(a.dir) - a.yaw) * k;
        a.pitch += (pitchOf(a.dir) - a.pitch) * k;
        float w = Math.min(Mth.clamp((now - a.since) / IN, 0, 1), Mth.clamp(1 - (now - a.until) / OUT, 0, 1));
        w = w * w * (3 - 2 * w);
        if (w <= 0) return;
        float turn = Mth.wrapDegrees(a.yaw - bodyYaw) * Mth.DEG_TO_RAD;
        // What the head and the arms hang from: the root, the hips and the chest as this frame has them.
        Quaternionf trunk = new Quaternionf();
        for (Bone b : new Bone[] {Bone.ROOT, Bone.HIPS, Bone.CHEST}) trunk.mul(of(f, b));
        Quaternionf inv = trunk.invert(new Quaternionf());
        Quaternionf neck = new Quaternionf(of(f, Bone.NECK)).invert();
        Quaternionf look = new Quaternionf().rotationY(turn).rotateX(a.pitch).rotateZ(TILT);
        set(f, Bone.HEAD, neck.mul(inv, new Quaternionf()).mul(look), w);
        Quaternionf arm = new Quaternionf().rotationY(turn + 0.05f).rotateX(a.pitch - Mth.HALF_PI + 0.1f);
        set(f, Bone.LEFT_ARM, new Quaternionf(inv).mul(arm), w);
    }

    private static Quaternionf of(PoseFrame f, Bone b) {
        float[] v = f.value[Clip.ROT][b.ordinal()];
        Quaternionf q = new Quaternionf().rotationZYX(v[2], v[1], v[0]);
        return new Quaternionf().slerp(q, f.weight[Clip.ROT][b.ordinal()]);
    }

    private static void set(PoseFrame f, Bone b, Quaternionf q, float w) {
        Vector3f e = q.normalize().getEulerAnglesZYX(new Vector3f());
        f.layer(Clip.ROT, b, new float[] {e.x, e.y, e.z}, w);
    }
}
