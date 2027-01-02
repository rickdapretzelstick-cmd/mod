package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.rick.jjk.bearer.Entrance;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.Faces;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * It turns round ({@link Entrance#TURNS}), and nobody sees it do that: it winds up a little the other way, and then it is round. For as long as that takes
 * all of it is drawn out along the way it turned, round itself, each limb by as much as it is further out; its legs go round with the rest of it.
 */
public final class Whirl {
    /** How long the eye keeps its shutter open (ticks); from how much on (degrees) it is smeared. */
    private static final float LAG = 1.6f, LEAST = 10;
    private static final String[] LIMBS = {"arm", "forearm", "hand", "leg", "shin", "foot"}, SIDES = {"_left", "_right"};

    private static final java.util.Set<String> LEG = java.util.Set.of("leg", "shin", "foot");

    private float from = Float.NaN, way;

    /** How it is to face, {@code t} ticks into its entrance, facing {@code now} and meaning to face {@code to}: not a number if that is its own affair. */
    public float faces(float t, float now, float to) {
        if (t < Entrance.TURNS - 3 || t > Entrance.WALKS - 1) {
            from = Float.NaN;
            way = 0;
            return Float.NaN;
        }
        if (Float.isNaN(from)) from = now;
        way = Mth.wrapDegrees(to - from);
        return Mth.wrapDegrees(from + way * Entrance.turned(t));
    }

    /** It as it is at that moment, if that is too fast for the eye. */
    public @Nullable Swept swept(float t, BbModel model, BbModel.Posing pose, float yaw, float scale, int seed) {
        float sweep = way * (Entrance.turned(t) - Entrance.turned(t - LAG));
        if (Float.isNaN(from) || Math.abs(sweep) < LEAST) return null;
        Matrix4f base = new Matrix4f().rotateY((180 - yaw) * Mth.DEG_TO_RAD).scale(scale);
        Map<String, Vector3f> mids = new HashMap<>();
        for (String side : SIDES) for (String limb : LIMBS) {
            String b = limb + side;
            if (!model.bones.containsKey(b)) continue;
            Vector3f c = new Vector3f(model.bones.get(b).origin).add(0, limb.equals("hand") ? -1.6f : limb.equals("foot") ? 0 : -2.6f, 0);
            mids.put(b, new Matrix4f(base).mul(model.frame(b, pose)).transformPosition(c));
        }
        return new Swept(mids, sweep * Mth.DEG_TO_RAD, scale / Alive.SCALE, seed);
    }

    /** {@code mids}: where the middle of each limb is, from where it stands; {@code sweep}: how far round it has come while the eye was open (radians). */
    public record Swept(Map<String, Vector3f> mids, float sweep, float big, int seed) {
        /** With {@code ps} where it stands and not turned. */
        public void draw(PoseStack ps, SubmitNodeCollector c, BbModel model, BbModel.Posing pose, float yaw, float scale, RenderType type, int light, int color) {
            Matrix4f here = new Matrix4f(ps.last().pose()), in = new Matrix4f(here).invert();
            ps.pushPose();
            ps.rotate(Axis.YP.rotationDegrees(180 - yaw));
            ps.scale(scale, scale, scale);
            c.submitCustomGeometry(ps, type, (p, b) -> model.render(p, n -> new Part(b, here, in, mids.get(limb(n)), LEG.contains(n.substring(0, Math.max(0, n.indexOf('_')))), this), pose, light, color));
            ps.popPose();
        }
    }

    /** Which limb's that is; nobody's if it is of its middle, or hangs off it. */
    private static String limb(String bone) {
        if (bone.startsWith("wrap_arm") || bone.startsWith("wrap_shoulder")) return "arm_left";
        if (bone.equals("wrap_forearm")) return "forearm_left";
        String s = bone.contains("_right") ? "_right" : bone.contains("_left") ? "_left" : "";
        return bone.startsWith("finger_") || bone.startsWith("claw_") || bone.startsWith("wrist_") ? "hand" + s : bone;
    }

    private static final class Part extends Faces {
        private static final float BAND = 0.07f, HALF = 0.17f;
        private final Matrix4f here, in;
        private final @Nullable Vector3f mid;
        /** (A leg has to go on meeting what it stands on.) */
        private final float thins;
        private final Swept it;
        private final Vector3f p = new Vector3f();
        private final float[][] to = new float[4][3];
        /** From the middle of it, the way back. */
        private float backX, backZ;

        Part(VertexConsumer out, Matrix4f here, Matrix4f in, @Nullable Vector3f mid, boolean leg, Swept it) {
            super(out);
            this.here = here;
            this.in = in;
            this.mid = mid;
            this.it = it;
            thins = leg ? 0 : 0.45f;
            if (mid == null) return;
            float r = Math.max(0.01f, (float) Math.hypot(mid.x, mid.z)) * Math.signum(it.sweep);
            backX = mid.z / r;
            backZ = -mid.x / r;
        }

        @Override
        protected void face() {
            float high = 0;
            for (float[] c : v) high += in.transformPosition(p.set(c[0], c[1], c[2])).y / 4;
            // (Neighbours go nearly together, and now and then one hangs back.)
            int band = Mth.floor(high / (BAND * it.big));
            float own = 0.62f + 0.22f * Mth.sin(band * 0.7f + it.seed) * 0.5f + 0.27f * Phase.hash(band, it.seed);
            for (int i = 0; i < 4; i++) {
                in.transformPosition(p.set(v[i][0], v[i][1], v[i][2]));
                float q;
                if (mid == null) q = 0.45f * own * Mth.clamp((float) Math.hypot(p.x, p.z) / (0.5f * it.big), 0, 1);
                else {
                    // Its front is there; its back is still where it was; and it is thinner the longer ago that is.
                    q = own * Mth.clamp(0.5f + ((p.x - mid.x) * backX + (p.z - mid.z) * backZ) / (2 * HALF * it.big), 0, 1);
                    p.y = mid.y + (p.y - mid.y) * (1 - thins * q);
                }
                p.rotateY(it.sweep * q);
                here.transformPosition(p);
                to[i][0] = p.x;
                to[i][1] = p.y;
                to[i][2] = p.z;
            }
            if (!looks(to)) return;
            for (int i = 0; i < 4; i++) put(v[i], to[i][0], to[i][1], to[i][2]);
        }
    }
}
