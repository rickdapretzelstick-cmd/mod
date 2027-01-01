package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.bearer.FingerBearer.Mood;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.VoxelBeams;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** The Finger Bearer, drawn from its cubes (tools/voxel_finger_bearer.py); how it holds itself is {@link Alive}'s. */
public class FingerBearerRenderer extends EntityRenderer<FingerBearer, FingerBearerRenderer.State> {
    public static final String NAME = "finger_bearer_voxel";
    private static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png")), THIN = RenderTypes.entityTranslucent(JJK.id("textures/entity/" + NAME + ".png"));

    public static class State extends EntityRenderState {
        public float yaw;
        public BbModel.Posing pose = BbModel.Posing.REST;
        /** How much of it is there, and what is left of it elsewhere. */
        public Phasing.Now now = Phasing.Now.WHOLE;
        /** Where what is in its hand is, from its feet; how much of that there is; and, once it has let go, which way and how far. */
        @org.jetbrains.annotations.Nullable public Vec3 hand;
        public Vec3 aim = Vec3.ZERO, eye = Vec3.ZERO;
        public float held, open, length, clock;
        public boolean hits;
    }

    /** One of them, as this client knows it. */
    private static final class Known {
        final Alive alive;
        final Alive.World world = new Alive.World();
        int struck;
        Mood mood = Mood.WATCH;
        int gone;
        boolean fired;
        int shed;
        float still;
        BbModel.@org.jetbrains.annotations.Nullable Posing pose;
        final Phasing phasing = new Phasing();

        Known(FingerBearer e) {
            alive = new Alive(e.getUUID().getLeastSignificantBits());
            struck = e.struck;
            gone = e.gone;
        }
    }

    private final Map<Integer, Known> known = new HashMap<>();

    public FingerBearerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.5f;
    }

    /** (Behind you, what it left in front of you is still to be seen.) */
    @Override
    protected boolean affectedByCulling(FingerBearer e) {
        Known k = known.get(e.getId());
        return k == null || k.gone == e.gone && k.phasing.over() && e.mood() != Mood.BLAST;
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
        w.loom = mood == Mood.LOOM && far < FingerBearer.NEAR + 0.6;
        float since = e.tickCount + partial - k.still;
        w.glee = w.loom ? 1 : mood == Mood.TAUNT && since < 52 ? 1 : mood == Mood.STROLL ? 0.7f : mood == Mood.BLAST && since < FingerBearer.FIRES ? 0.8f : 0;
        w.cold = mood == Mood.PHASE ? 1 : 0;
        w.ground = v -> ground(level, e, v);
        w.step = (at, hard) -> step(e, at, hard);
        if (mood != k.mood) {
            k.mood = mood;
            k.still = e.tickCount;
            k.fired = false;
            if (mood == Mood.TAUNT || mood == Mood.BLAST) ClientAnimations.play(e.getId(), NAME + (mood == Mood.TAUNT ? "_taunt" : "_blast"), 1, now);
            if (mood == Mood.BLAST) level.playLocalSound(w.at.x, w.at.y + 1.7, w.at.z, ModSounds.get("ryu_granite_charge"), SoundSource.HOSTILE, 1f, 0.7f, false);
        }
        if (e.struck != k.struck) {
            k.struck = e.struck;
            Vec3 from = e.struckFrom != null ? e.struckFrom : who != null ? who.position() : w.at.add(0, 0, 1);
            k.alive.struck(w.at.subtract(from).multiply(1, 0, 1).add(0, 0.001, 0), 1.5f, 0.7f);
        }
        float mine = e.tickCount + partial;
        if (e.gone != k.gone) {
            k.gone = e.gone;
            if (k.pose != null) k.phasing.went(level, k.pose, e.goneFrom, w.at, k.alive.facing(), dev.rick.jjk.bearer.Route.between(level, e, e.goneFrom, w.at), e.goneAt, k.gone);
            k.alive.arrived(w, k.phasing.way());
            // (A crack where it was, and the thump of it where it is.)
            crack(level, e.goneFrom, "open_clap", 1.1f, 1.7f);
            crack(level, e.goneFrom, "surge_dash", 1.2f, 1.5f);
            crack(level, w.at, "side_dash", 1.2f, 0.8f);
            crack(level, w.at, "ground_impact", 0.55f, 1.5f);
        }
        String clip = ClientAnimations.current(e.getId());
        PoseFrame f = ClientAnimations.computeModel(e, now);
        float t = clip == null || clip.isEmpty() ? -1 : ClientAnimations.elapsed(e.getId(), clip, now);
        // (It lets go of a taunt before the clip has quite finished with it.)
        boolean acting = (mood == Mood.TAUNT && t < 48 || mood == Mood.BLAST && t < 35) && t >= 0;
        s.pose = k.alive.live(w, model, mine, f, acting, false);
        s.yaw = k.alive.facing();
        k.pose = s.pose;
        // (It is hardly there any more before it goes.)
        s.now = k.phasing.now(w.at, mine, mood == Mood.PHASE ? (mine - k.still - FingerBearer.STILL + 3.5f) / 3.5f : 0);
        if (!s.now.there()) s.shadowPieces.clear();
        s.hand = null;
        if (mood == Mood.BLAST) blast(e, k, s, w, mine - k.still, mine);
    }

    /** Its one hand: what there is comes to it out of the air, and then it all goes the other way. */
    private static void blast(FingerBearer e, Known k, State s, Alive.World w, float t, float now) {
        Level level = e.level();
        var r = e.getRandom();
        boolean aimed = t >= FingerBearer.AIMS + 1;
        Vec3 aim = aimed || w.look == null ? e.aim() : w.look.subtract(w.at.add(0, 1.7, 0)).normalize(), palm = FingerBearer.palm(w.at, aim);
        s.aim = aim;
        s.clock = now;
        s.eye = Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(palm);
        boolean tick = k.shed != e.tickCount;
        k.shed = e.tickCount;
        if (t < FingerBearer.FIRES) {
            if (t < 7) return;
            float q = (t - 7) / (FingerBearer.FIRES - 7);
            s.hand = palm.subtract(w.at);
            // (Right at the end it draws in on itself.)
            s.held = 0.05f + 0.20f * q * (q > 0.86f ? 0.6f : 1);
            if (tick && t < FingerBearer.FIRES - 3) for (int i = 0; i < 4; i++) {
                Vec3 from = palm.add(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(0.9 + 0.9 * r.nextDouble()));
                Voxels.loose(from, palm.subtract(from).cross(new Vec3(0, 1, 0)).scale(0.06), 0.03f + 0.04f * r.nextFloat(), i % 2 == 0 ? 0xC2E6FA : 0x10163E, 0xF8FFFF, 9, 0, palm);
            }
            return;
        }
        double far = FingerBearer.clear(level, e, palm, aim);
        boolean hits = far < FingerBearer.REACH - 0.1;
        Vec3 end = palm.add(aim.scale(far));
        if (!k.fired) {
            k.fired = true;
            level.playLocalSound(palm.x, palm.y, palm.z, ModSounds.get("ryu_granite_fire_hard"), SoundSource.HOSTILE, 1.6f, 0.75f, false);
            level.playLocalSound(end.x, end.y, end.z, ModSounds.get("outburst_explosion"), SoundSource.HOSTILE, 1.1f, 0.8f, false);
            ClientFx.distanceShake(palm, 26, 0.7f);
        }
        float on = t - FingerBearer.FIRES, off = FingerBearer.SPENT - t;
        if (off <= 0) return;
        s.hand = palm.subtract(w.at);
        s.held = 0;
        s.length = (float) Math.min(far, 3 + on * 11);
        s.hits = hits && s.length >= far - 0.1;
        // (Thrown wide open at once; and at the end it thins out to nothing.)
        s.open = Math.min(1.15f - 0.15f * Mth.clamp(on / 3, 0, 1), 0.5f + on) * Mth.clamp(off / 4.5f, 0, 1);
        if (!tick) return;
        for (int i = 0; i < 5; i++) {
            Vec3 at = palm.add(aim.scale(s.length * r.nextDouble())), out = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).cross(aim).normalize();
            Voxels.loose(at.add(out.scale(0.9)), out.scale(0.10 + 0.12 * r.nextDouble()).add(aim.scale(0.5)), 0.05f + 0.08f * r.nextFloat(), i % 2 == 0 ? 0x6AA6E0 : 0x10163E, 0x04040C, 8 + r.nextInt(6), 0.01f, null);
        }
        if (s.hits) for (int i = 0; i < 6; i++) {
            Vec3 out = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(0.25).subtract(aim.scale(0.28));
            Voxels.loose(end.subtract(aim.scale(0.4)), out.add(0, 0.12, 0), 0.08f + 0.14f * r.nextFloat(), i % 3 == 0 ? 0xC2E6FA : 0x54545C, 0x1C1C24, 16 + r.nextInt(12), 0.045f, null);
        }
    }

    private static void crack(Level level, Vec3 at, String name, float volume, float pitch) {
        level.playLocalSound(at.x, at.y + 1, at.z, ModSounds.get(name), SoundSource.HOSTILE, volume, pitch, false);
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
        int light = s.lightCoords;
        Phasing.draw(ps, c, model, s.pose, s.yaw, s.now, SKIN, THIN, light);
        if (s.hand != null) {
            Vector3f eye = s.eye.toVector3f();
            ps.pushPose();
            ps.translate(s.hand.x, s.hand.y, s.hand.z);
            if (s.held > 0) VoxelBeams.held(c, ps, s.held, s.clock, eye);
            else VoxelBeams.raw(c, ps, s.aim.toVector3f(), s.length, FingerBearer.WIDE, s.open, s.clock, eye, s.hits);
            ps.popPose();
        }
        super.submit(s, ps, c, cam);
    }
}
