package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.curse.ShaggyArm;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** What came off the shaggy curse, lying there: its claws go on feeling about for somebody until it is struck. */
public class ShaggyArmRenderer extends EntityRenderer<ShaggyArm, ShaggyArmRenderer.State> {
    public static class State extends EntityRenderState {
        float yaw;
        boolean still;
    }

    public ShaggyArmRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.35f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ShaggyArm e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.still = e.tickCount > 240;
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(ShaggyRenderer.NAME);
        if (model == null || model.bones.get("forearm_right") == null) return;
        float t = s.ageInTicks, k = s.still ? 0 : 1, grope = Mth.sin(t * 0.22f) * 0.5f + 0.5f;
        Map<String, Matrix4f> in = new HashMap<>();
        // It lies there; and now and then the whole of it heaves.
        float heave = k * (float) Math.pow(Math.max(0, Mth.sin(t * 0.085f)), 6);
        Matrix4f m = new Matrix4f().translate(0, 0.17f + 0.10f * heave, 0).rotateY((180 - s.yaw) * Mth.DEG_TO_RAD).scale(ShaggyBody.SCALE).rotateX(-1.52f - 0.25f * heave);
        Vector3f o = model.bone("forearm_right")[0], h = model.bone("hand_right")[0];
        m.translate(-o.x, -(o.y + h.y) / 2, -o.z);
        in.put("forearm_right", m);
        Matrix4f hand = turned(m, h, 0.35f * heave + (s.still ? 0.2f : -0.15f), 0, 0.12f * k * Mth.sin(t * 0.13f));
        in.put("hand_right", hand);
        for (int f = 1; f <= 4; f++) {
            Vector3f[] a = model.bone("finger_right_" + f), b = model.bone("claw_right_" + f);
            float curl = s.still ? 1.15f : 0.15f + 0.75f * (0.5f + 0.5f * Mth.sin(t * 0.34f - f * 0.9f)) * (0.4f + 0.6f * grope);
            Matrix4f x = turned(hand, a[0], a[1].x * 0.3f + curl, a[1].y, a[1].z);
            in.put("finger_right_" + f, x);
            in.put("claw_right_" + f, turned(x, b[0], 0.2f + curl, b[1].y, b[1].z));
        }
        KoSmear.Look seen = new KoSmear.Look(in, Map.of(), Map.of(), 0, cam.pos.subtract(s.x, s.y, s.z).toVector3f(), false, 1);
        int light = LightCoordsUtil.pack(Math.max(12, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        c.submitCustomGeometry(ps, ShaggyRenderer.SKIN, (p, b) -> KoSmear.piece(p, b, model.bones.get("forearm_right"), seen, light));
        super.submit(s, ps, c, cam);
    }

    private static Matrix4f turned(Matrix4f m, Vector3f at, float x, float y, float z) {
        return new Matrix4f(m).translate(at.x, at.y, at.z).rotate(new Quaternionf().rotationZYX(z, y, x)).translate(-at.x, -at.y, -at.z);
    }
}
