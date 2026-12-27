package dev.rick.jjk.client.firstdeath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.firstdeath.Staging;
import dev.rick.jjk.firstdeath.Thought;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * What a first death does to its attacker's body, whatever creature it is: held in the middle of its blow; laid flat along a
 * surface and pressed into it (Gojo); cut in two along a plane, the halves sliding apart (Miwa).
 *
 * <p>Pressing is a transform round everything it submits. Posing and cutting wrap the collector it submits to, so its model
 * and every layer on it (armour, clothes, what it holds) go the same way: each model is drawn as custom geometry, posed once
 * more after its own animation, and for a cut its quads are split along the plane and drawn as two moving halves with the
 * open faces closed.
 */
public final class Bodies {
    /** Set on the attacker's render state while a scene has it. */
    public static final RenderStateDataKey<Held> HELD = RenderStateDataKey.create(() -> "jjk first death");

    /** {@code t}: ticks into the scene (negative while the choice is being made). {@code at}: where its feet are drawn. */
    public record Held(@Nullable Staging staging, float t, Vec3 at, float width, float height, float seed, @Nullable Vec3 split) {
        Held(@Nullable Staging staging, float t, Vec3 at, float width, float height, float seed) {
            this(staging, t, at, width, height, seed, null);
        }

        /** Cut in two outside any scene, {@code t} ticks ago: the halves slide along {@code dir}. */
        public static Held cut(float t, Vec3 at, float width, float height, float seed, Vec3 dir) {
            return new Held(null, t, at, width, height, seed, dir);
        }

        boolean upright() {
            return height > width * 1.25f;
        }

        boolean pressed() {
            return staging != null && staging.thought() == Thought.GOJO && t >= staging.contact() - 2;
        }

        /** Yuta's: sent up by her, until she brings it down. */
        boolean thrown() {
            return staging != null && staging.thought() == Thought.YUTA && t >= 60;
        }

        /** Yuji's: struck, and not yet let go. */
        boolean folded() {
            return staging != null && staging.thought() == Thought.YUJI && t >= staging.release();
        }

        /** Hakari's: hit back. */
        boolean reeling() {
            return staging != null && staging.thought() == Thought.HAKARI && t >= Staging.PUNCH;
        }

        boolean cut() {
            return split != null || staging != null && staging.thought() == Thought.MIWA && t >= Staging.CLICK;
        }
    }

    /** Set on Hakari's own render state while his arm is coming off or back. */
    public static final RenderStateDataKey<Arm> ARM = RenderStateDataKey.create(() -> "jjk first death arm");

    /** {@code t}: ticks into the scene; {@code away}: the way the blow went. */
    public record Arm(float t, Vec3 away, Gore.@Nullable Wounds wounds) {
        public Arm(float t, Vec3 away) {
            this(t, away, null);
        }
    }

    private Bodies() {}

    // ---------------------------------------------------------------- pressed

    /** Moves everything {@code state} is about to submit at ({@code x}, {@code y}, {@code z}); whether it pushed a pose. */
    public static boolean push(EntityRenderState state, double x, double y, double z, PoseStack ps) {
        Held h = state.getData(HELD);
        if (h != null && h.thrown()) {
            // Head over heels on the way up, hanging on its back at the top, and driven down flat.
            float up = Staging.ease((h.t - 60) / 12f), down = Staging.ease((h.t - 87) / 5f);
            float turn = 1.15f * up + 0.12f * Mth.sin(h.t * 0.35f) * up * (1 - down) + (Mth.HALF_PI - 1.15f) * down;
            float mid = h.height / 2, toward = (float) Math.atan2(h.staging.dir().x, h.staging.dir().z);
            ps.pushPose();
            ps.mulPose(new Matrix4f().translate((float) x, (float) y + mid, (float) z).rotateY(toward).rotateX(turn).rotateY(-toward)
                    .translate((float) -x, (float) -y - mid, (float) -z));
            return true;
        }
        if (h != null && h.reeling()) {
            float k = Staging.ease((h.t - Staging.PUNCH) / 2f), two = Staging.ease((h.t - Staging.PUNCH2) / 2f);
            float toward = (float) Math.atan2(h.staging.dir().x, h.staging.dir().z);
            ps.pushPose();
            ps.mulPose(new Matrix4f().translate((float) x, (float) y, (float) z).rotateY(toward).rotateX(0.2f * k + 0.12f * two).rotateY(-toward).translate((float) -x, (float) -y, (float) -z));
            return true;
        }
        if (h != null && h.folded()) {
            // Lifted off its feet and shaking harder and harder.
            float k = Staging.ease((h.t - h.staging.release()) / 3f), shake = 0.015f + 0.0015f * (h.t - h.staging.release());
            float toward = (float) Math.atan2(h.staging.dir().x, h.staging.dir().z);
            ps.pushPose();
            ps.mulPose(new Matrix4f().translate((float) x + shake * Mth.sin(h.t * 9.3f), (float) y + 0.18f * k + h.height / 2, (float) z + shake * Mth.cos(h.t * 7.7f))
                    .rotateY(toward).translate(0, 0, 0.12f * k).rotateX(-0.42f * k).rotateY(-toward).translate((float) -x, (float) -y - h.height / 2, (float) -z));
            return true;
        }
        if (h == null || !h.pressed()) return false;
        Staging s = h.staging;
        float laid = s.laid(h.t), in = s.pressed(h.t);
        ps.pushPose();
        // It shakes under it, harder each time.
        float tremor = 0.012f * laid + 0.02f * in;
        ps.translate(tremor * Mth.sin(h.t * 7.3f), tremor * 0.6f * Mth.sin(h.t * 9.1f), tremor * Mth.cos(h.t * 6.1f));
        float toward = (float) Math.atan2(s.dir().x, s.dir().z);
        Matrix4f m = new Matrix4f();
        if (s.surface() == Staging.AIR) {
            float k = 1 - 0.1f * laid - 0.3f * in;
            m.translate((float) x, (float) y + h.height / 2, (float) z).scale(k).translate((float) -x, (float) -y - h.height / 2, (float) -z);
        } else if (s.surface() == Staging.FLOOR) {
            // Down on its back, flat to the ground.
            float k = 1 - 0.2f * laid - 0.4f * in;
            m.translate((float) x, (float) y + 0.02f, (float) z).rotateY(toward).scale(1, k, 1);
            if (h.upright()) m.translate(0, h.width * 0.22f * laid, -h.height * 0.4f * laid).rotateX(laid * Mth.HALF_PI);
            m.rotateY(-toward).translate((float) -x, (float) -y - 0.02f, (float) -z);
        } else {
            Vec3 face = s.face();
            float px = (float) (x + face.x - h.at.x), pz = (float) (z + face.z - h.at.z);
            float k = 1 - 0.12f * laid - 0.38f * in, lean = s.surface() == Staging.HEAP ? 0.28f * laid : 0;
            m.translate(px, (float) y, pz).rotateY(toward).scale(1, 1, k).translate(0, 0, 0);
            // Everything here is seen with the wall at 0 and the open air at -z.
            if (lean > 0) m.rotateX(lean);
            if (!h.upright()) {
                // Its belly to him, its back to the wall.
                float z0 = (float) -s.thick();
                m.translate(0, h.width * 0.5f * laid, laid * (-z0 - h.height)).translate(0, 0, z0).rotateX(laid * Mth.HALF_PI).translate(0, 0, -z0);
            }
            m.rotateY(-toward).translate(-px, (float) -y, -pz);
        }
        ps.mulPose(m);
        return true;
    }

    /** Limbs laid out along the surface behind it (or, before anything, caught in the middle of the blow). */
    public static void pose(Model<?> model, @Nullable Held h) {
        if (h == null) return;
        if (!(model instanceof HumanoidModel<?> b)) return;
        if (h.pressed()) {
            float k = h.staging.laid(h.t), in = h.staging.pressed(h.t), q = 0.05f * Mth.sin(h.t * 5.7f);
            set(b.rightArm, k, -0.12f, 0.15f, 1.75f + 0.35f * in + q);
            set(b.leftArm, k, -0.12f, -0.15f, -1.35f - 0.25f * in + q);
            set(b.rightLeg, k, 0.1f, 0, 0.3f + 0.12f * in + q * 0.6f);
            set(b.leftLeg, k, -0.05f, 0, -0.38f - 0.1f * in + q * 0.6f);
            set(b.head, k, -0.22f - 0.12f * in, 0.55f + q, 0.12f);
        } else if (h.folded()) {
            float k = Staging.ease((h.t - h.staging.release()) / 3f), q = 0.08f * Mth.sin(h.t * 6.1f);
            set(b.rightArm, 1, Mth.lerp(k, -1.72f, -1.25f + q), 0.15f, 0.2f);
            set(b.leftArm, 1, Mth.lerp(k, 0.35f, -1.1f - q), -0.15f, -0.25f);
            set(b.rightLeg, 1, Mth.lerp(k, 0.5f, -0.55f), 0, 0.12f);
            set(b.leftLeg, 1, Mth.lerp(k, -0.55f, -0.8f + q), 0, -0.1f);
            set(b.head, 1, Mth.lerp(k, 0.12f, 0.75f), 0.15f + q, 0.1f);
        } else if (h.reeling()) {
            // Knocked out of its blow, and not given the time to get back into it.
            float k = Staging.ease((h.t - Staging.PUNCH) / 2f), two = Staging.ease((h.t - Staging.PUNCH2) / 2f) * (1 - Staging.ease((h.t - Staging.PUNCH2 - 5) / 6f));
            float q = 0.07f * Mth.sin(h.t * 0.9f);
            set(b.rightArm, 1, Mth.lerp(k, -1.72f, -0.55f + 0.7f * two), 0.2f, 0.45f * k + 0.7f * two + q);
            set(b.leftArm, 1, Mth.lerp(k, 0.35f, -0.4f + 0.5f * two), -0.2f, -0.4f * k - 0.8f * two - q);
            set(b.rightLeg, 1, Mth.lerp(k, 0.5f, 0.25f), 0, 0.12f);
            set(b.leftLeg, 1, Mth.lerp(k, -0.55f, -0.35f - 0.3f * two), 0, -0.12f);
            set(b.head, 1, Mth.lerp(k, 0.12f, -0.5f - 0.3f * two), Mth.lerp(k, 0.1f, 0.55f - 1.1f * two), 0.2f * k);
        } else if (h.thrown()) {
            float k = Staging.ease((h.t - 60) / 4f), q = Mth.sin(h.t * 0.8f), w = Mth.cos(h.t * 0.65f), down = Staging.ease((h.t - 87) / 4f);
            // Trailing behind it going up, loose at the top, thrown up in front when it is driven down.
            set(b.rightArm, k, Mth.lerp(down, -0.6f + 0.4f * q, -1.5f), 0.2f, 1.1f + 0.25f * w);
            set(b.leftArm, k, Mth.lerp(down, -0.9f - 0.4f * w, -1.7f), -0.2f, -0.9f + 0.25f * q);
            set(b.rightLeg, k, Mth.lerp(down, -0.5f + 0.3f * w, -0.9f), 0, 0.2f);
            set(b.leftLeg, k, Mth.lerp(down, 0.1f - 0.3f * q, -0.5f), 0, -0.25f);
            set(b.head, k, 0.35f - 0.7f * down, 0.2f * q, 0);
        } else if (!h.cut()) {
            // Stopped in the middle of the blow: the whole arm behind it, the weight going onto the front foot.
            set(b.rightArm, 1, -1.72f, -0.28f, 0.12f);
            set(b.leftArm, 1, 0.35f, 0.1f, -0.3f);
            set(b.rightLeg, 1, 0.5f, 0, 0.06f);
            set(b.leftLeg, 1, -0.55f, 0, -0.06f);
            set(b.head, 1, 0.12f, 0.1f, 0);
        }
    }

    private static void set(net.minecraft.client.model.geom.ModelPart p, float k, float x, float y, float z) {
        p.xRot = Mth.lerp(k, p.xRot, x);
        p.yRot = Mth.lerp(k, p.yRot, y);
        p.zRot = Mth.lerp(k, p.zRot, z);
    }

    // ---------------------------------------------------------------- the collector it submits to

    public static SubmitNodeCollector wrap(EntityRenderState state, double x, double y, double z, SubmitNodeCollector c) {
        Arm arm = state.getData(ARM);
        if (arm != null) return (SubmitNodeCollector) Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(), new Class<?>[] {SubmitNodeCollector.class}, handler(c, arm));
        Held h = state.getData(HELD);
        if (h == null) return c;
        Cut cut = h.cut() ? Cut.of(h, new Vector3f((float) x, (float) y, (float) z)) : null;
        return (SubmitNodeCollector) Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(), new Class<?>[] {SubmitNodeCollector.class}, handler(c, h, cut));
    }

    private static InvocationHandler handler(OrderedSubmitNodeCollector to, Held h, @Nullable Cut cut) {
        return (proxy, method, args) -> {
            String name = method.getName();
            if (name.equals("submitModel") && args.length == 9) {
                model(to, h, cut, args);
                return null;
            }
            if (cut != null && name.equals("submitModel") == false && args != null && args.length > 0 && args[0] instanceof PoseStack ps && moves(name)) {
                // What it holds goes with the half it is in.
                Matrix4f at = ps.last().pose();
                Matrix4f m = cut.side(at.m30(), at.m31(), at.m32()) >= 0 ? cut.top : cut.bottom;
                ps.pushPose();
                try {
                    ps.last().pose().mulLocal(m);
                    return method.invoke(to, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                } finally {
                    ps.popPose();
                }
            }
            if (method.isDefault() && name.startsWith("submitModel")) return InvocationHandler.invokeDefault(proxy, method, args);
            try {
                Object r = method.invoke(to, args);
                if (name.equals("order") && r instanceof OrderedSubmitNodeCollector o) {
                    return Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(), new Class<?>[] {OrderedSubmitNodeCollector.class}, handler(o, h, cut));
                }
                return r;
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
    }

    /** Everything as it comes, but his left arm (and whatever he wears on it) in cubes. */
    private static InvocationHandler handler(OrderedSubmitNodeCollector to, Arm arm) {
        return (proxy, method, args) -> {
            String name = method.getName();
            if (name.equals("submitModel") && args.length == 9 && args[0] instanceof HumanoidModel<?>) {
                armless(to, arm, args);
                return null;
            }
            if (method.isDefault() && name.startsWith("submitModel")) return InvocationHandler.invokeDefault(proxy, method, args);
            try {
                Object r = method.invoke(to, args);
                if (name.equals("order") && r instanceof OrderedSubmitNodeCollector o) {
                    return Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(), new Class<?>[] {OrderedSubmitNodeCollector.class}, handler(o, arm));
                }
                return r;
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static void armless(OrderedSubmitNodeCollector to, Arm arm, Object[] a) {
        Model<Object> model = (Model<Object>) a[0];
        var left = ((HumanoidModel<?>) a[0]).leftArm;
        Object state = a[1];
        int light = (int) a[4], overlay = (int) a[5], tint = (int) a[6];
        UvMapping uv = (UvMapping) a[7];
        to.submitCustomGeometry((PoseStack) a[2], (RenderType) a[3], (pose, vc) -> {
            model.setupAnim(state);
            PoseStack ps = new PoseStack();
            ps.last().set(pose);
            VertexConsumer out = uv == null ? vc : uv.wrap(vc);
            boolean seen = left.visible;
            left.visible = false;
            var whole = (HumanoidModel<?>) a[0];
            Gore.Wounds w = arm.wounds;
            boolean head = whole.head.visible, body = whole.body.visible;
            if (w != null) {
                Gore.skin(whole, pose, out, w, light, overlay, tint);
                if (w.head()) whole.head.visible = false;
                if (w.body()) whole.body.visible = false;
            }
            try {
                model.renderToBuffer(ps, out, light, overlay, tint);
            } finally {
                left.visible = seen;
                whole.head.visible = head;
                whole.body.visible = body;
            }
            if (seen) VoxelArm.skin(model.root(), left, pose, out, arm.t, arm.away.toVector3f(), light, overlay, tint);
        });
        if (a[0] instanceof net.minecraft.client.model.player.PlayerModel) {
            to.submitCustomGeometry((PoseStack) a[2], net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads(), (pose, vc) -> {
                model.setupAnim(state);
                VoxelArm.energy(model.root(), left, pose, vc, arm.t);
            });
            if (arm.wounds != null && (arm.wounds.body() || arm.wounds.head())) to.submitCustomGeometry((PoseStack) a[2], dev.rick.jjk.client.render.Glow.SOLID, (pose, vc) -> {
                model.setupAnim(state);
                Gore.inside((HumanoidModel<?>) a[0], pose, vc, arm.wounds, light);
            });
        }
    }

    private static boolean moves(String name) {
        return name.equals("submitItem") || name.equals("submitMovingBlock") || name.equals("submitBlockModel");
    }

    @SuppressWarnings("unchecked")
    private static void model(OrderedSubmitNodeCollector to, Held h, @Nullable Cut cut, Object[] a) {
        Model<Object> model = (Model<Object>) a[0];
        Object state = a[1];
        int light = (int) a[4], overlay = (int) a[5], tint = (int) a[6];
        UvMapping uv = (UvMapping) a[7];
        to.submitCustomGeometry((PoseStack) a[2], (RenderType) a[3], (pose, vc) -> {
            model.setupAnim(state);
            pose(model, h);
            PoseStack ps = new PoseStack();
            ps.last().set(pose);
            VertexConsumer out = uv == null ? vc : uv.wrap(vc);
            if (cut == null) {
                model.renderToBuffer(ps, out, light, overlay, tint);
                return;
            }
            Halves halves = new Halves(out, cut);
            model.renderToBuffer(ps, halves, light, overlay, tint);
            halves.close();
        });
    }

    // ---------------------------------------------------------------- cut in two

    /** The plane it was cut along, and where each half has got to. */
    private record Cut(Vector3f point, Vector3f normal, Matrix4f top, Matrix4f bottom) {
        float side(float x, float y, float z) {
            return (x - point.x) * normal.x + (y - point.y) * normal.y + (z - point.z) * normal.z;
        }

        static Cut of(Held h, Vector3f feet) {
            Vector3f d = (h.split != null ? h.split : h.staging.dir()).toVector3f(), up = new Vector3f(0, 1, 0);
            Vector3f across = new Vector3f(up).cross(d);
            float u = h.split != null ? h.t : Math.max(0, h.t - Staging.CLICK - 1), H = h.height;
            float k = u / 24f, slide = Math.min(1, k * k), fall = Mth.clamp((u - 13) / 15f, 0, 1);
            fall *= fall;
            Vector3f c = new Vector3f(feet).add(0, H * 0.56f, 0), n;
            Matrix4f top = new Matrix4f(), bottom = new Matrix4f();
            float ratio = H / Math.max(0.1f, h.width);
            if (ratio > 1.25f) {
                // Upright: a diagonal. The upper half slides down along it, tips off the end and drops.
                float a = 0.62f;
                n = new Vector3f(up).mul(Mth.cos(a)).add(new Vector3f(d).mul(-Mth.sin(a)));
                Vector3f down = new Vector3f(up).mul(-Mth.sin(a)).add(new Vector3f(d).mul(-Mth.cos(a)));
                float far = slide * Math.min(0.62f, h.width * 0.95f);
                Vector3f o = new Vector3f(down).mul(far).add(new Vector3f(d).mul(-0.35f * fall)).add(0, -fall * H * 0.3f, 0);
                top.translate(o).translate(c).rotate(new Quaternionf().rotateAxis(-1.35f * fall, across)).translate(-c.x, -c.y, -c.z);
                float t = Mth.clamp((u - 18) / 14f, 0, 1);
                t *= t;
                bottom.translate(feet).rotate(new Quaternionf().rotateAxis(1.2f * t, across)).translate(-feet.x, -feet.y, -feet.z);
            } else if (ratio > 0.8f) {
                // As wide as it is tall (a slime): straight down the middle, and the halves part.
                n = new Vector3f(d);
                for (int i = 0; i < 2; i++) {
                    float w = i == 0 ? 1 : -1;
                    (i == 0 ? top : bottom).translate(new Vector3f(d).mul(w * (0.35f * slide + 0.2f * fall))).translate(feet)
                            .rotate(new Quaternionf().rotateAxis(w * 0.75f * fall, across)).translate(-feet.x, -feet.y, -feet.z);
                }
            } else {
                // Low and long (a spider): flat across, the back sliding off the legs.
                n = new Vector3f(up);
                c = new Vector3f(feet).add(0, H * 0.6f, 0);
                Vector3f o = new Vector3f(d).mul(-slide * h.width * 0.7f).add(0, -fall * H * 0.4f, 0);
                top.translate(o).translate(c).rotate(new Quaternionf().rotateAxis(-0.35f * fall, across)).translate(-c.x, -c.y, -c.z);
            }
            return new Cut(c, n, top, bottom);
        }
    }

    /** Takes a model's quads, splits each along the plane, moves the two sides apart and closes the cut across every box. */
    private static final class Halves implements VertexConsumer {
        private static final float NONE = Float.NaN;

        private final VertexConsumer out;
        private final Cut cut;
        // x y z u v nx ny nz
        private final float[][] quad = new float[4][8];
        private int n, quads, color = -1, light, overlay;
        private final List<Vector3f> rim = new ArrayList<>();
        private float rimU = NONE, rimV;
        private float[] cur = new float[8];

        Halves(VertexConsumer out, Cut cut) {
            this.out = out;
            this.cut = cut;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            float[] q = quad[n];
            q[0] = x;
            q[1] = y;
            q[2] = z;
            q[3] = u;
            q[4] = v;
            q[5] = nx;
            q[6] = ny;
            q[7] = nz;
            this.color = color;
            this.overlay = overlay;
            this.light = light;
            if (++n == 4) {
                n = 0;
                split();
                if (++quads % 6 == 0) cap();
            }
        }

        private void split() {
            List<float[]> a = new ArrayList<>(6), b = new ArrayList<>(6);
            for (int i = 0; i < 4; i++) {
                float[] p = quad[i], q = quad[(i + 1) % 4];
                float dp = cut.side(p[0], p[1], p[2]), dq = cut.side(q[0], q[1], q[2]);
                (dp >= 0 ? a : b).add(p.clone());
                if (dp >= 0 == dq >= 0) continue;
                float k = dp / (dp - dq);
                float[] m = new float[8];
                for (int j = 0; j < 8; j++) m[j] = p[j] + (q[j] - p[j]) * k;
                a.add(m);
                b.add(m.clone());
                rim.add(new Vector3f(m[0], m[1], m[2]));
                if (Float.isNaN(rimU)) {
                    rimU = m[3];
                    rimV = m[4];
                }
            }
            emit(a, cut.top, color, light);
            emit(b, cut.bottom, color, light);
        }

        private void emit(List<float[]> poly, Matrix4f m, int color, int light) {
            // A fan of quads (a triangle is a quad with its last corner twice).
            for (int i = 1; i + 1 < poly.size(); i += 2) {
                put(poly.getFirst(), m, color, light);
                put(poly.get(i), m, color, light);
                put(poly.get(i + 1), m, color, light);
                put(poly.get(Math.min(i + 2, poly.size() - 1)), m, color, light);
            }
        }

        private void put(float[] p, Matrix4f m, int color, int light) {
            Vector3f at = m.transformPosition(new Vector3f(p[0], p[1], p[2])), no = m.transformDirection(new Vector3f(p[5], p[6], p[7]));
            out.addVertex(at.x, at.y, at.z, color, p[3], p[4], overlay, light, no.x, no.y, no.z);
        }

        /** Closes one box: its cut edge is a flat, pale face on both halves. */
        private void cap() {
            if (rim.size() >= 3) {
                Vector3f mid = new Vector3f();
                for (Vector3f p : rim) mid.add(p);
                mid.div(rim.size());
                Vector3f ax = new Vector3f(), ay = new Vector3f();
                for (Vector3f p : rim) if (p.distanceSquared(mid) > 1e-8f) {
                    ax.set(p).sub(mid).normalize();
                    break;
                }
                cut.normal.cross(ax, ay);
                rim.sort(java.util.Comparator.comparingDouble(p -> Math.atan2(new Vector3f(p).sub(mid).dot(ay), new Vector3f(p).sub(mid).dot(ax))));
                List<float[]> face = new ArrayList<>(), back = new ArrayList<>();
                Vector3f no = cut.normal;
                for (Vector3f p : rim) {
                    face.add(new float[] {p.x, p.y, p.z, rimU, rimV, -no.x, -no.y, -no.z});
                    back.addFirst(new float[] {p.x, p.y, p.z, rimU, rimV, no.x, no.y, no.z});
                }
                int full = 0xF000F0;
                for (Matrix4f m : new Matrix4f[] {cut.top, cut.bottom}) {
                    emit(face, m, 0xFFFFFFFF, full);
                    emit(back, m, 0xFFFFFFFF, full);
                }
            }
            rim.clear();
            rimU = NONE;
        }

        void close() {
            cap();
        }

        // The long way round, for anything that builds its vertices a piece at a time.
        private int curColor = -1, curLight, curOverlay;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            cur = new float[] {x, y, z, 0, 0, 0, 1, 0};
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            curColor = a << 24 | r << 16 | g << 8 | b;
            return this;
        }

        @Override
        public VertexConsumer setColor(int c) {
            curColor = c;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            cur[3] = u;
            cur[4] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            curOverlay = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            curLight = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float w) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            addVertex(cur[0], cur[1], cur[2], curColor, cur[3], cur[4], curOverlay, curLight, x, y, z);
            return this;
        }
    }
}
