package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.client.anim.rig.MeshSplit;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Its hand round somebody's arm. Its own clip only brings that hand to about the right place: whoever it has, their arm is laid in it here, from
 * their shoulder straight to the middle of what its fingers close round (tools/finger_bearer_moves.py, {@code grasp}), its side flat against the palm.
 * So however either of them moves, it has them.
 */
public final class Grip {
    /** Where the middle of an arm is in its hand, as that hangs (its model's pixels): as IN_HAND there. */
    private static final Vector3f IN_HAND = new Vector3f(0, -1.35f, -1.74f);
    /** How far down the arm from the shoulder it has them (pixels), and how far the shoulder gives. */
    private static final float DOWN = 7, GIVES = 3;
    private static final float PIXEL = 0.9375f / 16;

    /** Around what, in the world; the way out of its palm; how well it has it, 0 to 1; until when that is so. */
    private record Hold(Vector3f at, Vector3f palm, float much, long tick) {}

    private static final Map<Integer, Hold> HELD = new HashMap<>();

    private Grip() {}

    /** Called as it is posed: where its hand is now, if there is somebody in it. */
    static void closes(FingerBearer e, BbModel model, BbModel.Posing pose, Vec3 at, float yaw, float t) {
        if (e.mood() != FingerBearer.Mood.CATCH || t < 1 || t >= FingerBearer.DROPS || !(e.watched() instanceof LivingEntity who)) return;
        CombatState s = Combat.stateOrNull(who);
        if (s == null || !s.has(CombatStatus.GRABBED)) return;
        Matrix4f m = new Matrix4f().translate((float) at.x, (float) at.y, (float) at.z).rotateY((180 - yaw) * Mth.DEG_TO_RAD).scale(Alive.SCALE).mul(model.frame("hand_left", pose));
        Vector3f o = new Vector3f(model.bones.get("hand_left").origin);
        Vector3f middle = m.transformPosition(new Vector3f(o).add(IN_HAND)), palm = m.transformDirection(new Vector3f(0, 0, -1)).normalize();
        if (HELD.size() > 32) HELD.clear();
        HELD.put(who.getId(), new Hold(middle, palm, Mth.clamp((t - 1) / 2, 0, 1), e.level().getGameTime()));
    }

    @Nullable
    private static Hold of(int id) {
        Hold h = HELD.get(id);
        var level = Minecraft.getInstance().level;
        return h == null || level == null || Math.abs(level.getGameTime() - h.tick) > 1 ? null : h;
    }

    /** From the model's pixels (feet down, its right at -x) to the world. */
    private static Matrix4f body(LivingEntity who, float partial) {
        Vec3 p = who.getPosition(partial);
        return new Matrix4f().translate((float) p.x, (float) p.y, (float) p.z).scale(who.getScale())
                .rotateY((180 - Mth.rotLerp(partial, who.yBodyRotO, who.yBodyRot)) * Mth.DEG_TO_RAD).scale(-PIXEL, -PIXEL, PIXEL).translate(0, -24.016f, 0);
    }

    /** The arm in its hand (the left one), as its skeleton left it: to where the hand is. */
    public static void pose(int id, ModelPart arm) {
        Hold h = of(id);
        Minecraft mc = Minecraft.getInstance();
        if (h == null || !(mc.level.getEntity(id) instanceof LivingEntity who)) return;
        Matrix4f in = body(who, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).invert();
        Vector3f middle = in.transformPosition(new Vector3f(h.at)), palm = in.transformDirection(new Vector3f(h.palm)).normalize();
        Vector3f from = new Vector3f(arm.x, arm.y, arm.z), down = new Vector3f(middle).sub(from).normalize();
        Quaternionf to = turned(down, palm);
        Vector3f gives = new Vector3f(middle).sub(new Vector3f(down).mul(DOWN)).sub(from);
        if (gives.length() > GIVES) gives.normalize(GIVES);
        Quaternionf q = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).slerp(to, h.much);
        Vector3f r = new Matrix4f().rotation(q).getEulerAnglesZYX(new Vector3f());
        arm.setRotation(r.x, r.y, r.z);
        arm.x += gives.x * h.much;
        arm.y += gives.y * h.much;
        arm.z += gives.z * h.much;
        // (You hang by it: it is straight.)
        for (ModelPart p = arm.hasChild(MeshSplit.LOWER) ? arm.getChild(MeshSplit.LOWER) : null; p != null; p = p.hasChild(MeshSplit.END) ? p.getChild(MeshSplit.END) : null) {
            float k = 1 - h.much;
            p.setRotation(p.xRot * k, p.yRot * k, p.zRot * k);
        }
    }

    /** An arm that way down, its outer side against the palm. */
    private static Quaternionf turned(Vector3f down, Vector3f palm) {
        Vector3f x = new Vector3f(palm).negate().sub(new Vector3f(down).mul(-palm.dot(down)));
        if (x.lengthSquared() < 1e-5f) x.set(1, 0, 0);
        x.normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f().setColumn(0, x).setColumn(1, down).setColumn(2, new Vector3f(x).cross(down)));
    }

    /** With your own eyes there is no body of yours to be seen, and its hand would be round nothing: your arm, then, out of the corner of them. */
    static void own(FingerBearer.Mood mood, @Nullable Vec3 at, PoseStack ps, SubmitNodeCollector c, int light) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer p = mc.player;
        if (mood != FingerBearer.Mood.CATCH || at == null || p == null || !mc.options.getCameraType().isFirstPerson()) return;
        Hold h = of(p.getId());
        if (h == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vector3f from = body(p, partial).transformPosition(new Vector3f(5, 2, 0)), down = new Vector3f(h.at).sub(from).normalize();
        Vector3f shoulder = new Vector3f(h.at).sub(new Vector3f(down).mul(DOWN * PIXEL * p.getScale()));
        AvatarRenderer<?> renderer = (AvatarRenderer<?>) mc.getEntityRenderDispatcher().getRenderer(p);
        AvatarRenderState s = (AvatarRenderState) mc.getEntityRenderDispatcher().extractEntity(p, partial);
        ps.pushPose();
        ps.translate(shoulder.x - at.x, shoulder.y - at.y, shoulder.z - at.z);
        ps.mulPose(new Matrix4f().rotation(turned(down, h.palm)).scale(0.9375f * p.getScale()));
        // (The hand renderer tilts it by 0.1 about its shoulder: undone here.)
        ps.mulPose(new Matrix4f().rotationZ(0.1f));
        ps.translate(-5 / 16f, -2 / 16f, 0);
        renderer.renderLeftHand(ps, c, light, s.skin.body().texturePath(), s.showLeftSleeve);
        ps.popPose();
    }
}
