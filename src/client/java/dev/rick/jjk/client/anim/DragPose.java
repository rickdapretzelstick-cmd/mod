package dev.rick.jjk.client.anim;

import dev.rick.jjk.client.anim.rig.Bone;
import dev.rick.jjk.client.render.MiwaStalk;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Miwa's sword bumping through the dirt: over the smooth drag of the clip, the blade rides in the ground, catches, skips out
 * and drops back in ({@link MiwaStalk#chatter}), turned about her wrist, with a tug at the arm each time it catches.
 */
final class DragPose {
    /** From her fist to the sword's point (model pixels). */
    private static final float BLADE = 24.1f;

    private DragPose() {}

    static void apply(int id, PoseFrame f, float now) {
        float[] c = MiwaStalk.chatter(id, now);
        if (c == null) return;
        // (The blade lies along the hand's -z, its edge to +y: a turn down about x lifts the point.)
        turn(f, Bone.RIGHT_HAND, -c[0] / BLADE, c[1] / BLADE);
        turn(f, Bone.RIGHT_ARM, c[2] * 0.05f, 0);
        turn(f, Bone.CHEST, 0, c[2] * 0.03f);
    }

    /** Turns a bone, as this frame has it, a little further about its own x and y. */
    private static void turn(PoseFrame f, Bone b, float x, float y) {
        float w = f.weight[Clip.ROT][b.ordinal()];
        if (w <= 0) return;
        float[] v = f.value[Clip.ROT][b.ordinal()];
        Vector3f e = new Quaternionf().rotationZYX(v[2], v[1], v[0]).rotateX(x).rotateY(y).getEulerAnglesZYX(new Vector3f());
        f.value[Clip.ROT][b.ordinal()] = new float[] {e.x, e.y, e.z};
    }
}
