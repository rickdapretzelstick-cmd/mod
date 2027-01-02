package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.anim.rig.Bone;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.yuta.RikaEntity;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Whoever Rika has hold of is drawn in her hand, not merely near it: the ankle, or the waist, sits inside her closed fist
 * through every frame of her move. By the leg, the rest of them is a dead weight on the end of her arm: it hangs, trails
 * behind the swing, is whipped over and hits the floor by its own momentum. Round the waist they go the way the fist
 * turns, legs dangling. Her wrist turns to them as far as a wrist will. Only drawing: the server moves the real body along.
 */
public final class RikaGrip {
    /** How a body is drawn instead of where it stands: {@code grip} on it (from its feet) goes to {@code palm}, turned by {@code turn}. */
    private record Placed(Vector3f grip, Vector3f palm, Quaternionf turn, float weight) {}

    private static final RenderStateDataKey<Placed> PLACED = RenderStateDataKey.create(() -> "jjk rika grip");
    /** The middle of her closed fist, from her wrist (model pixels). */
    private static final Vector3f FIST = new Vector3f(0, 0.4f, -3);
    private static final float IN = 2.5f, OUT = 3, WRIST = 65 * Mth.DEG_TO_RAD;
    private static final double PULL = 0.055;

    private static final Map<Integer, RikaGrip> BY_RIKA = new HashMap<>();
    /** Who holds them, by their own id. */
    private static final Map<Integer, Integer> HOLDER = new HashMap<>();

    private int victim = -1, how;
    private float since, freed = Float.NaN, posedAt = Float.NaN;
    private BbModel.Posing pose = BbModel.Posing.REST;
    /** Her fist and the way a bar in it would lie, in the world. */
    private Vec3 fist = Vec3.ZERO;
    private Vector3f bar = new Vector3f(1, 0, 0);
    private final Quaternionf wrist = new Quaternionf();
    /** The far end of the body (their head, when she has their leg), how it moves, and the time it is at. */
    private Vec3 end = Vec3.ZERO, speed = Vec3.ZERO, from = Vec3.ZERO;
    private float at = Float.NaN, along = 1, side = 1;
    /** From her grip to the rest of them; and how hard it is being swung, forward or back (radians a tick). */
    private Vector3f body = new Vector3f(0, 1, 0);
    private float whip;

    private RikaGrip() {}

    /** Her pose this frame: her clips, her own life over them, and her wrist turned to whoever she has. */
    static BbModel.Posing pose(RikaEntity e, float partial) {
        if (BY_RIKA.size() > 32) BY_RIKA.clear();
        RikaGrip g = BY_RIKA.computeIfAbsent(e.getId(), k -> new RikaGrip());
        float now = e.level().getGameTime() + partial;
        if (now != g.posedAt) {
            g.pose = RikaLife.of(e).over(e, ClientAnimations.computeModel(e, now), now, partial);
            g.hold(e, now, partial);
            g.posedAt = now;
        }
        return g.pose;
    }

    private void hold(RikaEntity e, float now, float partial) {
        int held = e.held();
        if (held >= 0 && held != victim || held >= 0 && !Float.isNaN(freed)) {
            victim = held;
            how = e.hold();
            since = now;
            freed = at = Float.NaN;
            wrist.identity();
            HOLDER.put(held, e.getId());
            if (HOLDER.size() > 64) HOLDER.keySet().removeIf(id -> e.level().getEntity(id) == null);
        } else if (held < 0 && victim >= 0) {
            if (Float.isNaN(freed)) freed = now;
            else if (now - freed > OUT || now < freed) {
                HOLDER.remove(victim);
                victim = -1;
            }
        }
        BbModel model = BbModels.get("rika");
        if (victim < 0 || model == null || !(e.level().getEntity(victim) instanceof LivingEntity who)) return;
        Matrix4f out = new Matrix4f().rotateY((180 - Mth.rotLerp(partial, e.yRotO, e.getYRot())) * Mth.DEG_TO_RAD).scale(RikaRenderer.SCALE);
        Vec3 stands = e.getPosition(partial);
        Vector3f right = out.transformDirection(new Vector3f(-1, 0, 0)).normalize(), ahead = out.transformDirection(new Vector3f(0, 0, -1)).normalize();
        if (how == RikaEntity.HOLD_PINNED) {
            // Flat on their back under both her hands, their head away from her.
            Vector3f a = model.locate("right_hand", pose, FIST), b = model.locate("left_hand", pose, FIST);
            Vec3 mid = stands.add(new Vec3(out.transformPosition(a.add(b).mul(0.5f))));
            fist = new Vec3(mid.x, Math.min(mid.y, floor(e, mid) + 0.14), mid.z);
            body.set(ahead);
            whip = 0;
            return;
        }
        Matrix4f hand = model.frame("right_hand", pose);
        BbModel.Group bone = model.bones.get("right_hand");
        if (hand == null || bone == null) return;
        bar = out.transformDirection(hand.transformDirection(new Vector3f(1, 0, 0))).normalize();
        boolean first = Float.isNaN(at) || now < at || now - at > 10;
        fist = stands.add(new Vec3(out.transformPosition(hand.transformPosition(gripOf(bone)))));
        float size = who.getBbHeight() / 1.8f;
        if (first) {
            at = now;
            from = fist;
            speed = Vec3.ZERO;
            Vec3 feet = who.getPosition(partial);
            end = how == RikaEntity.HOLD_LEG ? feet.add(0, 1.7 * size, 0) : fist.add(0, 1, 0);
            body.set(0, 1, 0);
            along = bar.y >= 0 ? 1 : -1;
            // Which way round they are to her, and stay.
            float yaw = who.yBodyRot * Mth.DEG_TO_RAD;
            side = new Vector3f(Mth.cos(yaw), 0, Mth.sin(yaw)).dot(right) <= 0 ? 1 : -1;
        }
        swing(e, now, size, stands, right);
        // Her wrist goes with them, as far as it can and not at once.
        Vector3f want = new Vector3f(body);
        if (how == RikaEntity.HOLD_LEG && bar.dot(want) < 0) want.negate();
        if (how == RikaEntity.HOLD_WAIST) want.mul(along);
        Quaternionf turn = new Quaternionf().rotationTo(bar, want);
        float angle = 2 * (float) Math.acos(Mth.clamp(Math.abs(turn.w), 0, 1));
        if (angle > WRIST) turn = new Quaternionf().slerp(turn, WRIST / angle);
        float k = weight(now);
        Matrix3f world = new Matrix3f(out).scale(1 / RikaRenderer.SCALE);
        Quaternionf local = new Quaternionf().setFromNormalized(new Matrix3f(world).transpose().mul(new Matrix3f().rotation(turn)).mul(world));
        wrist.slerp(local, first ? 1 : 0.45f);
        Quaternionf eased = new Quaternionf().slerp(wrist, k);
        Quaternionf inHand = own(hand, eased);
        // (Her own turn of the hand, then this one, back as the angles the model takes.)
        float[] r = pose.rot("right_hand");
        float rx = bone.rot.x - (r == null ? 0 : r[0]), ry = bone.rot.y - (r == null ? 0 : r[1]), rz = bone.rot.z + (r == null ? 0 : r[2]);
        Vector3f a = new Matrix3f().rotation(new Quaternionf().rotationZYX(rz, ry, rx).mul(inHand)).getEulerAnglesZYX(new Vector3f());
        float[] turned = {bone.rot.x - a.x, bone.rot.y - a.y, a.z - bone.rot.z};
        BbModel.Posing was = pose;
        pose = new BbModel.Posing() {
            @Override
            public float @Nullable [] rot(String b) {
                return b.equals("right_hand") ? turned : was.rot(b);
            }

            @Override
            public float @Nullable [] pos(String b) {
                return was.pos(b);
            }

            @Override
            public float @Nullable [] scale(String b) {
                return was.scale(b);
            }
        };
        Matrix4f after = model.frame("right_hand", pose);
        fist = stands.add(new Vec3(out.transformPosition(after.transformPosition(gripOf(bone)))));
        // Round the waist her fist has all of them: they lie half as it does, half as they would themselves.
        if (how == RikaEntity.HOLD_WAIST) {
            Vector3f lies = out.transformDirection(after.transformDirection(new Vector3f(along, 0, 0))).normalize();
            body = new Vector3f(body).add(lies).normalize();
        }
    }

    /** A turn in the model's space, as one in the hand's own. */
    private static Quaternionf own(Matrix4f hand, Quaternionf inModel) {
        Quaternionf h = hand.getUnnormalizedRotation(new Quaternionf());
        return new Quaternionf(h).conjugate().mul(inModel).mul(h);
    }

    private static Vector3f gripOf(BbModel.Group bone) {
        return new Vector3f(bone.origin).add(FIST);
    }

    private float weight(float now) {
        float k = Mth.clamp((now - since) / IN, 0, 1);
        if (!Float.isNaN(freed)) k = Math.min(k, 1 - Mth.clamp((now - freed) / (how == RikaEntity.HOLD_WAIST ? 1 : OUT), 0, 1));
        return k * k * (3 - 2 * k);
    }

    /** What is not in her fist goes on by itself: a weight on the end of a body that can't get longer, that falls, and lands. */
    private void swing(RikaEntity e, float now, float size, Vec3 stands, Vector3f right) {
        double length = 1.55 * size, floor = floor(e, fist);
        int steps = Mth.clamp(Mth.ceil((now - at) * 10), 0, 60);
        Vec3 was = from, moved = Vec3.ZERO;
        float dt = steps == 0 ? 0 : (now - at) / steps;
        for (int i = 1; i <= steps; i++) {
            Vec3 h = was.lerp(fist, i / (double) steps);
            if (how == RikaEntity.HOLD_WAIST) {
                // Upright, dragged at by the way they are moved.
                Vec3 pull = fist.subtract(was).scale(1 / Math.max(0.05, now - at));
                Vec3 to = h.add(new Vec3(0, 1, 0).subtract(pull.scale(1.1)).normalize());
                speed = speed.add(to.subtract(end).scale(0.35 * dt)).scale(Math.pow(0.55, dt));
                end = h.add(end.add(speed.scale(dt)).subtract(h).normalize());
                continue;
            }
            Vec3 old = end;
            speed = speed.add(0, -PULL * dt, 0).scale(Math.pow(0.97, dt));
            Vec3 next = end.add(speed.scale(dt));
            // Not through her.
            double dx = next.x - stands.x, dz = next.z - stands.z, d = Math.sqrt(dx * dx + dz * dz);
            if (d < 0.55 && next.y < stands.y + 2.4 && d > 1e-3) next = new Vec3(stands.x + dx / d * 0.55, next.y, stands.z + dz / d * 0.55);
            next = h.add(next.subtract(h).normalize().scale(length));
            boolean down = next.y < floor + 0.16;
            if (down) next = new Vec3(next.x, floor + 0.16, next.z);
            speed = next.subtract(old).scale(1 / dt);
            // The floor stops them: a little bounce, and they drag.
            if (down) speed = new Vec3(speed.x * 0.6, Math.abs(speed.y) * 0.12, speed.z * 0.6);
            if (speed.lengthSqr() > 9) speed = speed.normalize().scale(3);
            end = next;
        }
        if (steps > 0) {
            Vector3f to = end.subtract(fist).normalize().toVector3f();
            float turned = new Vector3f(body).cross(to).dot(right);
            whip += (Mth.clamp(turned / (now - at), -0.6f, 0.6f) - whip) * Math.min(1, 0.5f * (now - at));
            body = to;
        }
        from = fist;
        at = now;
    }

    private static double floor(RikaEntity e, Vec3 at) {
        Vec3 top = new Vec3(at.x, Math.max(at.y, e.getY()) + 1, at.z);
        var hit = e.level().clip(new ClipContext(top, top.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? at.y - 6 : hit.getLocation().y;
    }

    // ---------------------------------------------------------------- whoever it is

    /** Notes how {@code who} is to be drawn if she has them, and gives their pose: thrown about, not standing in mid air. */
    public static @Nullable PoseFrame extract(LivingEntity who, EntityRenderState state, @Nullable PoseFrame f, float partial) {
        state.setData(PLACED, null);
        Integer by = HOLDER.get(who.getId());
        if (by == null) return f;
        if (!(who.level().getEntity(by) instanceof RikaEntity rika)) {
            HOLDER.remove(who.getId());
            return f;
        }
        pose(rika, partial);
        RikaGrip g = BY_RIKA.get(by);
        if (g == null || g.victim != who.getId()) return f;
        float now = who.level().getGameTime() + partial, k = g.weight(now), size = who.getBbHeight() / 1.8f;
        if (k <= 0) return f;
        // Upright, they face the way their body does; turned, their head is that way and their front square to her swing.
        float yaw = Mth.rotLerp(partial, who.yBodyRotO, who.yBodyRot) * Mth.DEG_TO_RAD;
        Vector3f up = new Vector3f(0, 1, 0), front = new Vector3f(-Mth.sin(yaw), 0, Mth.cos(yaw)), left = new Vector3f(up).cross(front);
        float ry = Mth.rotLerp(partial, rika.yRotO, rika.getYRot()) * Mth.DEG_TO_RAD;
        Vector3f across = new Vector3f(Mth.cos(ry), 0, Mth.sin(ry)).mul(g.how == RikaEntity.HOLD_PINNED ? -1 : g.side);
        Vector3f head = new Vector3f(g.body), l2 = new Vector3f(across).sub(new Vector3f(head).mul(across.dot(head)));
        if (l2.lengthSquared() < 1e-4f) l2.set(left);
        l2.normalize();
        Vector3f f2 = new Vector3f(l2).cross(head);
        Matrix3f turn = new Matrix3f(l2, head, f2).mul(new Matrix3f(left, up, front).transpose());
        Vector3f grip = switch (g.how) {
            case RikaEntity.HOLD_LEG -> new Vector3f(left).mul(-0.12f * size).add(0, 0.2f * size, 0);
            case RikaEntity.HOLD_WAIST -> new Vector3f(0, 0.85f * size, 0);
            default -> new Vector3f(0, 1.1f * size, 0);
        };
        Vector3f palm = g.fist.subtract(who.getPosition(partial)).toVector3f();
        state.setData(PLACED, new Placed(grip, palm, new Quaternionf().setFromNormalized(turn), k));
        if (g.how == RikaEntity.HOLD_WAIST && f != null) {
            return PoseFrame.between(f, legs(new PoseFrame().copyFrom(f), g, now), k);
        }
        return PoseFrame.between(f, g.how == RikaEntity.HOLD_LEG ? flung(g, now) : g.how == RikaEntity.HOLD_PINNED ? pinned(now) : legs(new PoseFrame(), g, now), k);
    }

    /** By one leg: the arms thrown out past the head, the other leg loose, all of it a little behind the swing. */
    private static PoseFrame flung(RikaGrip g, float now) {
        float w = Mth.clamp(g.whip * g.side * 150, -60, 60), a = Mth.sin(now * 0.9f) * 9, b = Mth.sin(now * 1.13f + 2) * 11;
        return new PoseFrame().rot(Bone.ROOT, 0, 0, 0).pos(Bone.ROOT, 0, 0, 0).rot(Bone.HIPS, 0, 0, 0)
                .rot(Bone.CHEST, w * 0.35f, 6, a * 0.4f).rot(Bone.HEAD, -14 + w * 0.5f, b, a)
                .rot(Bone.RIGHT_ARM, -158 + w + a, 0, 20 + b).rot(Bone.RIGHT_FOREARM, -22 - Math.abs(w) * 0.4f + b, 0, 0)
                .rot(Bone.LEFT_ARM, -146 + w - b, 0, -24 + a).rot(Bone.LEFT_FOREARM, -34 - Math.abs(w) * 0.4f - a, 0, 0)
                .rot(Bone.RIGHT_THIGH, 0, 0, 0).rot(Bone.RIGHT_SHIN, 0, 0, 0)
                .rot(Bone.LEFT_THIGH, -38 + w * 0.8f + b, 0, -20 + a).rot(Bone.LEFT_SHIN, 52 + Math.abs(w) * 0.5f - a, 0, 0);
    }

    /** Round the waist: the legs trail after the rest of them. */
    private static PoseFrame legs(PoseFrame f, RikaGrip g, float now) {
        float w = Mth.clamp(g.whip * g.side * 130, -55, 55), a = Mth.sin(now * 0.7f) * 6;
        return f.rot(Bone.ROOT, 0, 0, 0).pos(Bone.ROOT, 0, 0, 0).rot(Bone.HIPS, 0, 0, 0)
                .rot(Bone.RIGHT_THIGH, -24 + w + a, 0, 5).rot(Bone.RIGHT_SHIN, 38 + Math.abs(w) * 0.5f, 0, 0)
                .rot(Bone.LEFT_THIGH, -8 + w - a, 0, -5).rot(Bone.LEFT_SHIN, 24 + Math.abs(w) * 0.5f, 0, 0);
    }

    /** Under her hands: arms and legs come up round them, kicking. */
    private static PoseFrame pinned(float now) {
        float a = Mth.sin(now * 1.5f) * 12, b = Mth.sin(now * 1.9f + 1) * 12;
        return new PoseFrame().rot(Bone.ROOT, 0, 0, 0).pos(Bone.ROOT, 0, 0, 0).rot(Bone.HIPS, 0, 0, 0).rot(Bone.CHEST, 4, 0, 0).rot(Bone.HEAD, 16, b, 0)
                .rot(Bone.RIGHT_ARM, -52 + a, 0, 48).rot(Bone.RIGHT_FOREARM, -58 - b, 0, 0).rot(Bone.LEFT_ARM, -48 + b, 0, -52).rot(Bone.LEFT_FOREARM, -62 - a, 0, 0)
                .rot(Bone.RIGHT_THIGH, -46 + b, 0, 10).rot(Bone.RIGHT_SHIN, 58 + a, 0, 0).rot(Bone.LEFT_THIGH, -18 - a, 0, -12).rot(Bone.LEFT_SHIN, 34 + b, 0, 0);
    }

    /** Puts everything {@code state} is about to submit at ({@code x}, {@code y}, {@code z}) in her hand; whether it pushed a pose. */
    public static boolean push(EntityRenderState state, double x, double y, double z, PoseStack ps) {
        Placed p = state instanceof LivingEntityRenderState ? state.getData(PLACED) : null;
        if (p == null) return false;
        Vector3f to = new Vector3f(p.grip).lerp(p.palm, p.weight);
        ps.pushPose();
        ps.mulPose(new Matrix4f().translate((float) x, (float) y, (float) z).translate(to).rotate(new Quaternionf().slerp(p.turn, p.weight))
                .translate(-p.grip.x, -p.grip.y, -p.grip.z).translate((float) -x, (float) -y, (float) -z));
        return true;
    }
}
