package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.anim.rig.Bone;
import dev.rick.jjk.client.anim.rig.Rig;
import dev.rick.jjk.client.curse.Drag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The people of a scene, smeared: a fist, a foot, or all of somebody, that goes too fast for the eye is for that moment as long as the way it
 * came, and is drawn round it ({@link Drag}). Each bone remembers where it was a moment ago, in the world. What goes at an ordinary pace, a walk
 * or a run, is as sharp as ever.
 */
public final class BodySmear {
    /** How long the eye keeps its shutter open (ticks); from how far on, in that, something is smeared, and altogether (blocks). */
    private static final float OPEN = 1.5f, LEAST = 0.45f, FULL = 1.0f;
    /** Going further than that in a tick is not going: it is somewhere else now (a cut). */
    private static final double CUT = 4.5;
    /** The middle of what hangs on each bone, in its own terms (pixels, y down). */
    private static final float[] MIDDLE = new float[Bone.COUNT];

    static {
        for (Bone b : Bone.ALL) MIDDLE[b.ordinal()] = switch (b) {
            case HEAD -> -4;
            case CHEST -> -6;
            case RIGHT_HAND, LEFT_HAND, RIGHT_FOOT, LEFT_FOOT -> 1;
            default -> 3;
        };
    }

    private record Was(float t, Vec3 at, Matrix4f[] bones) {}

    /** What of a model is where: {@code way} from now to half-way back and all the way back, in the model's own terms (blocks). */
    private record Way(Matrix4f half, Matrix4f before, Vector3f mid) {}

    private static final Map<Integer, Deque<Was>> WAS = new HashMap<>();
    private static final Map<Model<?>, Map<ModelPart, Way>> POSED = new IdentityHashMap<>();

    // What is being drawn just now.
    private static @Nullable Map<ModelPart, Way> ways;
    private static @Nullable VertexConsumer raw;
    private static Matrix4f here, back;
    private static int seed;

    private BodySmear() {}

    public static void clear() {
        WAS.clear();
        POSED.clear();
    }

    private static float now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() % 1_000_000 + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** It has been posed for somebody who is in none. */
    public static void rest(Model<?> model) {
        if (!POSED.isEmpty()) POSED.remove(model);
    }

    /** A model has been posed for somebody in a scene. */
    public static void posed(HumanoidModel<?> model, int id, HumanoidRenderState s, Matrix4f @Nullable [] bones) {
        POSED.remove(model);
        if (bones == null || MotionBlur.level() <= 0) return;
        float t = now();
        Vec3 at = new Vec3(s.x, s.y, s.z);
        Matrix4f turned = new Matrix4f().scale(s.scale).rotateY((180 - s.bodyRot) * Mth.DEG_TO_RAD).scale(-1, -1, 1).scale(0.9375f).translate(0, -1.501f, 0).scale(1 / 16f);
        Deque<Was> was = WAS.computeIfAbsent(id, k -> new ArrayDeque<>());
        if (!was.isEmpty()) {
            Was l = was.getLast();
            if (t < l.t || t - l.t > 4 || l.at.distanceTo(at) > CUT * Math.max(0.7f, t - l.t)) was.clear();
        }
        if (was.isEmpty() || t - was.getLast().t > 0.05f) {
            Matrix4f[] all = new Matrix4f[Bone.COUNT];
            for (int i = 0; i < all.length; i++) all[i] = new Matrix4f(turned).mul(bones[i]);
            was.addLast(new Was(t, at, all));
        }
        while (was.size() > 2 && t - was.getFirst().t > OPEN + 2) was.removeFirst();
        if (was.size() < 2) return;
        Matrix4f toModel = new Matrix4f().scale(1 / 16f).mul(new Matrix4f(turned).invert()), fromModel = new Matrix4f(turned).scale(16);
        Map<ModelPart, Way> out = null;
        for (Map.Entry<ModelPart, Bone> e : Rig.bones(Rig.parts(model)).entrySet()) {
            int b = e.getValue().ordinal();
            Matrix4f undo = new Matrix4f(turned).mul(bones[b]).invert();
            Matrix4f h = new Matrix4f(toModel).mul(at(was, t - OPEN / 2, b, at)).mul(undo).mul(fromModel), f = new Matrix4f(toModel).mul(at(was, t - OPEN, b, at)).mul(undo).mul(fromModel);
            Vector3f mid = bones[b].transformPosition(new Vector3f(0, MIDDLE[b], 0)).div(16);
            if (f.transformPosition(new Vector3f(mid)).distance(mid) < LEAST) continue;
            if (out == null) out = new IdentityHashMap<>();
            out.put(e.getKey(), new Way(h, f, mid));
        }
        if (out != null) POSED.put(model, out);
    }

    /** Where a bone was at {@code t}, about where its body is now. */
    private static Matrix4f at(Deque<Was> was, float t, int bone, Vec3 about) {
        Was a = null, b = null;
        for (Was w : was) {
            if (w.t <= t) a = w;
            else {
                b = w;
                break;
            }
        }
        if (a == null) a = b;
        if (b == null) b = a;
        float k = b.t - a.t < 1e-3f ? 0 : Mth.clamp((t - a.t) / (b.t - a.t), 0, 1);
        Vec3 o = a.at.lerp(b.at, k).subtract(about);
        return new Matrix4f().translation((float) o.x, (float) o.y, (float) o.z).mul(new Matrix4f(a.bones[bone]).lerp(b.bones[bone], k));
    }

    // ---------------------------------------------------------------- as it is drawn

    public static void begin(Model<?> model, PoseStack ps, VertexConsumer buf) {
        ways = POSED.isEmpty() ? null : POSED.get(model);
        if (ways == null) return;
        raw = buf;
        here = new Matrix4f(ps.last().pose());
        back = new Matrix4f(here).invert();
        seed = (int) (now() * 1.3f);
    }

    public static void end() {
        ways = null;
        raw = null;
    }

    /** What that part is drawn into. (What hangs on it and has no bone of its own goes with it.) */
    public static VertexConsumer part(ModelPart part, VertexConsumer buf) {
        if (ways == null || raw == null) return buf;
        Way w = ways.get(part);
        if (w == null) return Rig.driven(part) ? raw : buf;
        return Drag.of(raw, new Matrix4f(here).mul(w.half).mul(back), new Matrix4f(here).mul(w.before).mul(back), here.transformPosition(new Vector3f(w.mid)), seed, LEAST, FULL);
    }
}
