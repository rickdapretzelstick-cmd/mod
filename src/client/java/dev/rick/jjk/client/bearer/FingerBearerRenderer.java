package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.bearer.FingerBearer.Mood;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** The Finger Bearer, drawn from its cubes (tools/voxel_finger_bearer.py); how it holds itself is {@link Alive}'s. */
public class FingerBearerRenderer extends EntityRenderer<FingerBearer, FingerBearerRenderer.State> {
    public static final String NAME = "finger_bearer_voxel";
    private static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png"));

    public static class State extends EntityRenderState {
        public float yaw;
        public BbModel.Posing pose = BbModel.Posing.REST;
    }

    /** One of them, as this client knows it. */
    private static final class Known {
        final Alive alive;
        final Alive.World world = new Alive.World();
        int struck;
        Mood mood = Mood.WATCH;

        Known(FingerBearer e) {
            alive = new Alive(e.getUUID().getLeastSignificantBits());
            struck = e.struck;
        }
    }

    private final Map<Integer, Known> known = new HashMap<>();

    public FingerBearerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.9f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FingerBearer e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        BbModel model = BbModels.get(NAME);
        if (model == null) return;
        if (known.size() > 32) known.clear();
        Known k = known.computeIfAbsent(e.getId(), i -> new Known(e));
        Level level = e.level();
        float now = level.getGameTime() + partial;
        Alive.World w = k.world;
        w.at = e.getPosition(partial);
        w.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        var who = e.watched();
        w.look = who == null ? null : who.getEyePosition(partial);
        Mood mood = e.mood();
        double far = who == null ? 99 : who.distanceTo(e);
        // (Walking off, it turns its back; its head may not.)
        if (mood == Mood.LEAVE) w.yaw += 180;
        w.loom = (mood == Mood.LOOM || mood == Mood.CREEP) && far < FingerBearer.NEAR + 0.9;
        w.ground = v -> ground(level, e, v);
        w.step = (at, hard) -> step(e, at, hard);
        if (mood != k.mood) {
            k.mood = mood;
            if (mood == Mood.TAUNT) ClientAnimations.play(e.getId(), NAME + "_taunt", 1, now);
        }
        if (e.struck != k.struck) {
            k.struck = e.struck;
            Vec3 from = e.struckFrom != null ? e.struckFrom : who != null ? who.position() : w.at.add(0, 0, 1);
            k.alive.struck(w.at.subtract(from).multiply(1, 0, 1).add(0, 0.001, 0), 3.2f, 0.7f);
        }
        String clip = ClientAnimations.current(e.getId());
        PoseFrame f = ClientAnimations.computeModel(e, now);
        float t = clip == null || clip.isEmpty() ? -1 : ClientAnimations.elapsed(e.getId(), clip, now);
        // (It lets go of a taunt before the clip has quite finished with it.)
        boolean acting = mood == Mood.TAUNT && t >= 0 && t < 48;
        s.pose = k.alive.live(w, model, e.tickCount + partial, f, acting, false);
        s.yaw = k.alive.facing();
    }

    private static Vec3 ground(Level level, FingerBearer e, Vec3 v) {
        var hit = level.clip(new ClipContext(new Vec3(v.x, e.getY() + 1.2, v.z), new Vec3(v.x, e.getY() - 1.2, v.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return new Vec3(v.x, hit.getType() == HitResult.Type.MISS ? e.getY() : hit.getLocation().y, v.z);
    }

    /** It is heavy: a foot of its is heard, and felt when it is in a hurry. */
    private static void step(FingerBearer e, Vec3 at, float hard) {
        var ground = e.level().getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.1, at.z));
        if (ground.isAir()) return;
        var s = ground.getSoundType();
        e.level().playLocalSound(at.x, at.y, at.z, s.getStepSound(), net.minecraft.sounds.SoundSource.HOSTILE, 0.25f + 0.6f * hard, 0.55f + 0.1f * e.getRandom().nextFloat(), false);
        if (hard > 0.6f) ClientFx.distanceShake(at, 12, 0.18f * hard);
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(NAME);
        if (model == null) return;
        ps.pushPose();
        ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
        ps.scale(Alive.SIZE, Alive.SIZE, Alive.SIZE);
        BbModel.Posing pose = s.pose;
        int light = s.lightCoords;
        // (Its light and shade are drawn on it: the game's own on top only muddies them.)
        c.submitCustomGeometry(ps, SKIN, (p, b) -> model.render(p, b, pose, light, -1, OverlayTexture.NO_OVERLAY, true));
        ps.popPose();
        super.submit(s, ps, c, cam);
    }
}
