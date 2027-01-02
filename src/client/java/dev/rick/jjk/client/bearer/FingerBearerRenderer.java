package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.bearer.Bout;
import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.bearer.FingerBearer.Mood;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.VoxelBeams;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.Gathers;
import dev.rick.jjk.client.render.Cubes;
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
    private static final RenderType SHAPE = RenderTypes.outline(JJK.id("textures/entity/" + NAME + ".png"));
    private static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png")), THIN = RenderTypes.entityTranslucent(JJK.id("textures/entity/" + NAME + ".png"));

    /** A plain white spot on its skin, for what has a colour of its own. */
    private static final float WHITE_U = 511.5f / 512, WHITE_V = 77.5f / 512;

    public static class State extends EntityRenderState {
        public float yaw;
        public BbModel.Posing pose = BbModel.Posing.REST;
        public Mood mood = Mood.WATCH;
        public Vec3 at = Vec3.ZERO;
        /** How much of it is there, and what is left of it elsewhere. */
        public Phasing.Now now = Phasing.Now.WHOLE;
        /** Where what is in its hand is, from its feet; how much of that there is; and, once it has let go, which way and how far. */
        @org.jetbrains.annotations.Nullable public Vec3 hand;
        public Vec3 aim = Vec3.ZERO, eye = Vec3.ZERO;
        public float held, open, length, clock, arrives;
        public boolean hits;
        @org.jetbrains.annotations.Nullable Wounds wounds;
    }

    private static final Map<Integer, Known> KNOWN = new HashMap<>();

    /** It comes apart where it kneels. */
    public static void ends(int id) {
        Known k = KNOWN.remove(id);
        BbModel model = BbModels.get(NAME);
        Level level = Minecraft.getInstance().level;
        if (k == null || k.pose == null || model == null || level == null) return;
        Wounds.end(model, k.pose, k.at, k.yaw);
        crack(level, k.at, "ground_impact", 1.1f, 0.8f);
        crack(level, k.at, "outburst_explosion", 0.9f, 1.3f);
        ClientFx.distanceShake(k.at, 20, 0.7f);
    }

    /** One of them, as this client knows it. */
    private static final class Known {
        final Alive alive;
        final Alive.World world = new Alive.World();
        Mood mood = Mood.WATCH;
        int gone;
        boolean fired;
        int shed, clock;
        final Wounds wounds = new Wounds();
        /** It hangs there a moment when something goes in: till then. */
        float hold = -1;
        float yaw;
        Vec3 at = Vec3.ZERO;
        float still;
        BbModel.@org.jetbrains.annotations.Nullable Posing pose;
        final Phasing phasing = new Phasing();

        Known(FingerBearer e) {
            alive = new Alive(e.getUUID().getLeastSignificantBits());
            gone = e.gone;
        }
    }

    private final Map<Integer, Known> known = KNOWN;

    public FingerBearerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.5f;
    }

    /** (Behind you, what it left in front of you is still to be seen.) */
    @Override
    protected boolean affectedByCulling(FingerBearer e) {
        Known k = known.get(e.getId());
        return k == null || k.gone == e.gone && k.phasing.over() && e.mood() != Mood.BLAST && e.mood() != Mood.POUR && e.mood() != Mood.ARRIVE;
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
        boolean cold = e.cold();
        s.arrives = mood == k.mood ? since : 0;
        w.still = mood == Mood.WATCH && who != null || mood == Mood.TURN;
        // (Dead still it goes on smiling at you. Until it doesn't.)
        w.glee = mood == Mood.LAUGH || mood == Mood.RISE || mood == Mood.ARRIVE && since > Bout.WAKES ? 1 : mood == Mood.ARRIVE ? 0 : cold || mood == Mood.TURN || mood == Mood.REEL || mood == Mood.DOWN || mood == Mood.PHASE ? 0 : mood == Mood.TAUNT && since > 52 || mood == Mood.BLAST && since > FingerBearer.FIRES ? 0.3f : mood == Mood.WATCH ? who == null ? 0 : 0.72f : mood == Mood.STROLL || mood == Mood.BLAST ? 0.75f : 1;
        w.cold = mood == Mood.PHASE || cold || mood == Mood.TURN ? 1 : 0;
        w.fear = mood == Mood.DOWN ? 0.9f : 0;
        w.grip = mood == Mood.SLIP || mood == Mood.JAB || mood == Mood.STOP || mood == Mood.CATCH || mood == Mood.REEL ? 1.1f : 0.5f;
        w.ground = v -> ground(level, e, v);
        w.step = (at, hard) -> step(e, at, hard);
        if (mood != k.mood) {
            k.mood = mood;
            k.still = e.tickCount;
            k.fired = false;
            k.clock = -1;
            if (!mood.clip.isEmpty()) ClientAnimations.play(e.getId(), NAME + "_" + e.clip(), 1, now);
            if (mood == Mood.SLIP) crack(level, w.at, "ryu_dodge", 0.8f, 1.1f);
            if (mood == Mood.BLAST || mood == Mood.POUR || mood == Mood.PUNCH) level.playLocalSound(w.at.x, w.at.y + 1.7, w.at.z, ModSounds.get("ryu_granite_charge"), SoundSource.HOSTILE, 1f, 0.7f, false);
        }
        float mine = e.tickCount + partial;
        sounds(e, k, mood, Math.round(mine - k.still), w, who);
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
        // (It lets go of one before the clip has quite finished with it.)
        boolean acting = !mood.clip.isEmpty() && t >= 0 && (mood == Mood.DOWN || t < mood.ticks - (mood.ticks > 40 ? 14 : 5));
        if (k.pose != null) for (Wounds.Blow b = Wounds.told(e.getId()); b != null; b = Wounds.told(e.getId())) {
            Vec3 at = k.wounds.struck(model, k.pose, w.at, k.alive.facing(), b, mine);
            float hard = Mth.clamp(b.power() / 14, 0, 1);
            k.alive.struck(b.dir().multiply(1, 0.3, 1).add(0, 0.001, 0), (float) (at.y - w.at.y), 0.3f + 0.7f * hard);
            k.hold = mine + 1.2f + 2.2f * hard;
            level.playLocalSound(at.x, at.y, at.z, ModSounds.get(hard > 0.5f ? "kit_crush" : "surge_hit"), SoundSource.HOSTILE, 0.7f + 0.5f * hard, 1.15f - 0.25f * hard, false);
            ClientFx.distanceShake(at, 7, 0.18f + 0.4f * hard);
        }
        if (e.whole() < FingerBearer.OPENS) k.wounds.open(model, mine);
        // (For as long as it hangs there it is as it was; then it all goes at once.)
        if (k.pose == null || mine >= k.hold || mine < k.hold - 6) k.pose = k.alive.live(w, model, mine, f, acting, mood == Mood.DOWN);
        k.yaw = s.yaw = k.alive.facing();
        k.at = w.at;
        s.pose = k.wounds.over(model, k.pose, mine);
        s.mood = mood;
        s.at = w.at;
        Grip.closes(e, model, s.pose, w.at, s.yaw, e.into() + partial);
        s.wounds = k.wounds.any() ? k.wounds : null;
        // (It is hardly there any more before it goes.)
        s.now = k.phasing.now(w.at, mine, mood == Mood.PHASE ? (mine - k.still - FingerBearer.STILL + 3.5f) / 3.5f : 0);
        if (!s.now.there()) s.shadowPieces.clear();
        s.hand = null;
        float t0 = mine - k.still;
        if (mood == Mood.BLAST) blast(e, k, s, w, t0, mine, FingerBearer.FIRES, FingerBearer.SPENT);
        else if (mood == Mood.POUR) blast(e, k, s, w, t0, mine, Mood.POUR.lands, FingerBearer.POURED);
        else if (mood == Mood.PUNCH || mood == Mood.BURST) draws(model, k, s, w, e, mood, t0, mine);
    }

    /** Where that is, by how it stands now. */
    private static Vec3 bone(BbModel model, Known k, String name) {
        var m = model.frame(name, k.pose);
        Vector3f v = new org.joml.Matrix4f().rotateY((180 - k.alive.facing()) * Mth.DEG_TO_RAD).scale(Alive.SCALE).mul(m)
                .transformPosition(new Vector3f(model.bones.get(name).origin));
        return new Vec3(v.x, v.y, v.z);
    }

    /** What there is comes to its fist, or to all of it at once; and stays there until that goes somewhere. */
    private static void draws(BbModel model, Known k, State s, Alive.World w, FingerBearer e, Mood mood, float t, float now) {
        boolean all = mood == Mood.BURST;
        if (t < 5 || t >= mood.lands) return;
        float q = (t - 5) / (mood.lands - 5);
        Vec3 at = all ? new Vec3(0, 1.45, 0).add(Vec3.directionFromRotation(0, k.alive.facing()).scale(0.5)) : bone(model, k, "hand_right");
        s.hand = at;
        s.held = (all ? 0.08f + 0.30f * q : 0.10f + 0.16f * q) * (q > 0.86f ? 0.65f : 1);
        s.clock = now;
        s.eye = Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(w.at.add(at));
        boolean tick = k.shed != e.tickCount;
        k.shed = e.tickCount;
        if (!tick || q > 0.8f) return;
        var r = e.getRandom();
        Vec3 to = w.at.add(at);
        for (int i = 0; i < (all ? 12 : 5); i++) {
            Vec3 o = new Vec3(r.nextGaussian(), r.nextGaussian() * (all ? 0.5 : 1), r.nextGaussian()).normalize().scale(all ? 2.4 + 2.6 * r.nextDouble() : 0.9 + 0.9 * r.nextDouble());
            Vec3 from = to.add(o.x, all ? Math.max(o.y, -1.3) : o.y, o.z);
            Voxels.loose(from, to.subtract(from).cross(new Vec3(0, 1, 0)).scale(0.05), (all ? 0.05f : 0.03f) + 0.05f * r.nextFloat(), i % 2 == 0 ? 0xC2E6FA : 0x10163E, 0xF8FFFF, 9, 0, to);
        }
    }

    /** It goes out from it along the ground, and over it, on all sides. */
    private static void ring(Level level, FingerBearer e, Vec3 at, double y, int n, double fast, float size, int from, int to, int life) {
        var r = e.getRandom();
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * (i + r.nextDouble()) / n;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Voxels.loose(at.add(out.scale(0.5)).add(0, y, 0), out.scale(fast * (0.85 + 0.3 * r.nextDouble())).add(0, 0.02 * r.nextDouble(), 0), size * (0.6f + 0.7f * r.nextFloat()), from, to, life + r.nextInt(3), 0, null);
        }
    }

    /** Somebody came down there, or went into it: what was there is all over the place. */
    public static void crater(Vec3 at, Vec3 out, float weight) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        Craters.open((net.minecraft.client.multiplayer.ClientLevel) level, at, out, weight);
        crack(level, at, "crushing_impact", 0.7f + 0.4f * weight, 1.15f - 0.2f * weight);
        crack(level, at, "ground_impact", 0.7f + 0.3f * weight, 1f);
    }

    /** What it cut. */
    public static void severed(Vec3 eye, Vec3 way) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        var r = level.getRandom();
        Vec3 side = new Vec3(-way.z, 0, way.x), at = eye.add(0, -0.55, 0).subtract(way.scale(0.35));
        for (int i = 0; i < 15; i++) Voxels.loose(at.add(side.scale(0.12 * (i - 7))).add(0, 0.045 * (i - 7), 0), side.scale(0.04), 0.045f, 0xFFFFFF, 0x8A98B0, 5, 0, null);
        for (int i = 0; i < 9; i++) Voxels.chip(at, side.scale(0.10 * r.nextGaussian()).add(way.scale(0.08 * r.nextDouble())).add(0, 0.10 + 0.08 * r.nextDouble(), 0), 0.05f + 0.03f * r.nextFloat(), i % 3 == 0 ? 0x5E0F18 : 0x8E1626, 40 + r.nextInt(30));
        crack(level, at, "resolute_slash", 0.8f, 1.5f);
    }

    /** Its one hand: what there is comes to it out of the air, and then it all goes the other way. */
    private static void blast(FingerBearer e, Known k, State s, Alive.World w, float t, float now, int fires, int spent) {
        Level level = e.level();
        boolean pours = e.mood() == Mood.POUR;
        var r = e.getRandom();
        boolean aimed = t >= FingerBearer.AIMS + 1;
        Vec3 aim = aimed || w.look == null ? e.aim() : w.look.subtract(w.at.add(0, 1.7, 0)).normalize(), palm = FingerBearer.palm(w.at, aim);
        s.aim = aim;
        s.clock = now;
        s.eye = Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(palm);
        boolean tick = k.shed != e.tickCount;
        k.shed = e.tickCount;
        if (t < fires) {
            if (t < 7) return;
            float q = (t - 7) / (fires - 7);
            s.hand = palm.subtract(w.at);
            // (Right at the end it draws in on itself.)
            s.held = 0.05f + 0.20f * q * (q > 0.86f ? 0.6f : 1);
            if (tick && t < fires - 3) for (int i = 0; i < 4; i++) {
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
        float on = t - fires, off = spent - t;
        if (off <= 0) return;
        if (pours && tick && Math.round(on) % 11 == 10 && off > 8) {
            level.playLocalSound(palm.x, palm.y, palm.z, ModSounds.get("ryu_granite_fire_hard"), SoundSource.HOSTILE, 1.1f, 0.6f + 0.05f * r.nextFloat(), false);
            ClientFx.distanceShake(palm, 22, 0.35f);
        }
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

    /** What is to be heard of it, each at its time. */
    private static void sounds(FingerBearer e, Known k, Mood mood, int t, Alive.World w, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.Entity who) {
        for (int i = Math.max(k.clock + 1, t - 3); i <= t; i++) {
            Level level = e.level();
            Vec3 face = w.at.add(Vec3.directionFromRotation(0, e.getYRot()).scale(1.3)).add(0, 1.6, 0);
            switch (mood) {
                case STOP -> {
                    if (i == 5) {
                        // (All of that air goes on past you.)
                        crack(level, face.subtract(0, 1, 0), "swing_heavy", 1.3f, 0.6f);
                        crack(level, face.subtract(0, 1, 0), "kit_shockwave", 0.7f, 1.4f);
                        gust(face, face.subtract(w.at).multiply(1, 0, 1).normalize(), e.getRandom(), 1);
                        ClientFx.distanceShake(face, 4, 0.35f);
                    }
                    if (i == 18) crack(level, w.at.add(0, 1.2, 0), "bearer_laugh", 0.9f, 1.05f);
                    if (i == Mood.STOP.lands) crack(level, face.subtract(0, 1, 0), "kit_hit_light", 0.9f, 1.5f);
                }
                case LOOM -> {
                    // (Right in your ear.)
                    if (i == 11) crack(level, w.at.add(0, 1, 0), "bearer_laugh", 0.45f, 0.62f);
                }
                case PEER, TAUNT -> {
                    if (i == 14) crack(level, w.at.add(0, 1.2, 0), "bearer_laugh", 0.55f, mood == Mood.PEER ? 0.7f : 0.95f);
                }
                case POKE -> {
                    if (i == 20) crack(level, face.subtract(0, 1, 0), "swing_heavy", 0.8f, 1.5f);
                }
                case JAB -> {
                    if (i == 5) {
                        crack(level, w.at, "overwhelm_swing", 1.1f, 1.1f);
                        gust(face, face.subtract(w.at).multiply(1, 0, 1).normalize(), e.getRandom(), 0.7f);
                    }
                }
                case SWAT -> {
                    if (i == 9) {
                        crack(level, w.at, "swing_heavy", 1.3f, 0.7f);
                    }
                }
                case CATCH -> {
                    if (i == 1) crack(level, face.subtract(0, 1, 0), "clash_hit", 0.9f, 1.3f);
                    if (i == FingerBearer.LIFTS) crack(level, w.at.add(0, 1.5, 0), "face_grater_drag", 0.35f, 0.55f);
                    if (i == FingerBearer.SHAKES) crack(level, w.at.add(0, 1.8, 0), "side_dash", 0.7f, 1.3f);
                    if (i == FingerBearer.SHAKES + 5) crack(level, w.at.add(0, 2, 0), "bearer_laugh", 0.8f, 0.9f);
                    if (i == FingerBearer.DROPS) crack(level, w.at, "overwhelm_swing", 1.1f, 0.9f);
                }
                case LAUGH -> {
                    if (i == 13) crack(level, w.at.add(0, 1, 0), "bearer_laugh", 1.6f, 1f);
                    if (i >= 14 && i <= 30 && (i - 14) % 5 == 0) {
                        // (Each "ha" of it goes out as a ring: low, and out of your eyes.)
                        ring(level, e, w.at, 0.25, 30, 0.62, 0.11f, 0xFFFFFF, 0x6A7FA8, 9);
                        ring(level, e, w.at, 1.0, 18, 0.5, 0.07f, 0xC2E6FA, 0x10163E, 8);
                        if (i == 14) crack(level, w.at, "kit_shockwave", 1.2f, 0.8f);
                        ClientFx.distanceShake(w.at, 14, i == 14 ? 0.6f : 0.25f);
                    }
                }
                case SEVER -> {
                    if (i == 8) crack(level, face.subtract(0, 1, 0), "swing_heavy", 0.9f, 1.8f);
                }
                case PUNCH -> {
                    if (i == 24) crack(level, w.at, "overwhelm_swing", 1.4f, 0.65f);
                    if (i == Mood.PUNCH.lands) {
                        Vec3 way = face.subtract(w.at).multiply(1, 0, 1).normalize();
                        gust(face, way, e.getRandom(), 1.5f);
                        crack(level, w.at, "outburst_explosion", 1.3f, 0.75f);
                        for (int j = 0; j < 30; j++) {
                            var r = e.getRandom();
                            Voxels.loose(face, way.scale(0.35 + 0.4 * r.nextDouble()).add(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(0.11)), 0.06f + 0.10f * r.nextFloat(), j % 2 == 0 ? 0xC2E6FA : 0x10163E, 0x04040C, 9 + r.nextInt(7), 0.01f, null);
                        }
                        ClientFx.distanceShake(face, 24, 0.9f);
                    }
                }
                case DRIVE -> {
                    if (i == FingerBearer.MEETS) {
                        crack(level, w.at, "crushing_hit", 1.3f, 0.8f);
                        ClientFx.distanceShake(w.at, 20, 0.8f);
                    }
                }
                case BURST -> {
                    if (i == 2) crack(level, w.at, "max_charge", 1f, 0.8f);
                    if (i == Mood.BURST.lands) {
                        crack(level, w.at, "red_explosion", 1.5f, 0.8f);
                        crack(level, w.at, "kit_shockwave", 1.3f, 0.6f);
                        ClientFx.distanceShake(w.at, 28, 1f);
                        for (int j = 0; j < 4; j++) ring(level, e, w.at, 0.2 + 0.7 * j, 34 - 5 * j, 0.68 - 0.10 * j, 0.20f - 0.025f * j, j % 2 == 0 ? 0xC2E6FA : 0x6AA6E0, 0x10163E, 8);
                    }
                }
                case RISE -> {
                    if (i == 21) crack(level, w.at, "bearer_laugh", 1.2f, 0.85f);
                }
                default -> {}
            }
        }
        k.clock = t;
    }

    /** The air a hand of its pushes in front of it. */
    private static void gust(Vec3 at, Vec3 way, net.minecraft.util.RandomSource r, float k) {
        Vec3 side = new Vec3(-way.z, 0, way.x);
        for (int i = 0; i < 26 * k; i++) {
            double a = Math.PI * 2 * i / (26 * k);
            Vec3 out = side.scale(Math.cos(a)).add(0, Math.sin(a), 0);
            Voxels.loose(at.add(out.scale(0.25)), out.scale(0.13).add(way.scale(0.22 + 0.2 * r.nextDouble())), (0.04f + 0.04f * r.nextFloat()) * k, 0xFFFFFF, 0x8A98B0, 6 + r.nextInt(3), 0, null);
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

    /** One of Sukuna's fingers, in the air; and what comes down to it, goes round it, and is used up. {@code ps}: where it will stand. */
    private static void spite(SubmitNodeCollector c, PoseStack ps, float t) {
        float in = Mth.clamp((t - 8) / 34, 0, 1), built = Bout.built(t), thin = 1 - Mth.clamp((t - 84) / 24, 0, 1);
        Cubes.draw(c, ps, pen -> {
            // It: three joints, bent a little, and the nail.
            float y0 = 1.25f, beat = 1 + 0.10f * Math.max(0, Mth.sin(t * 0.55f));
            if (built < 0.75f) for (int i = 0; i < 9; i++) {
                float y = i * 0.055f, x = 0.035f * Mth.sin(i * 0.5f) * 2, w = i == 2 || i == 5 ? 0.052f : 0.045f - 0.0015f * i;
                pen.cube(x, y0 + y, 0, w * beat, i % 3 == 2 ? 0x8A2A34 : 0xC05048);
                if (i > 6) pen.cube(x, y0 + y, -0.030f, w * 0.7f, 0x140408);
            }
            if (thin <= 0 || in <= 0) return;
            for (int w = 0; w < 6; w++) {
                // Down out of the dark up there, and round, and in.
                for (float k = 0; k < in; k += 0.012f) {
                    float a = w * 1.0472f + k * 7.5f - t * 0.10f, r = 0.55f + 3.4f * (1 - k) * (1 - k) + 0.12f * Mth.sin(k * 20 - t * 0.5f), y = 1.45f + 9 * (1 - k) * (1 - k) * (1 - k) + 0.5f * Mth.sin(w * 2 + t * 0.07f) * k, v = Cubes.hash(Mth.floor(k * 84 + t * 0.9f) * 7 + w, 161), h = (0.07f + 0.11f * k) * thin * (0.7f + 0.6f * v);
                    pen.cube(Mth.cos(a) * r, y, Mth.sin(a) * r, h, v < 0.14f ? 0xFF6A78 : v < 0.45f ? 0xC01838 : v < 0.74f ? 0x5A0C58 : 0x14040E);
                }
            }
            // What has come already goes round it.
            int n = 260;
            for (int i = 0; i < n * in; i++) {
                float v = Cubes.hash(i, 162), y = 1 - 2 * (i + 0.5f) / n, r = Mth.sqrt(1 - y * y), a = i * 2.39996f - t * (0.10f + 0.10f * v);
                if (0.5f - 0.5f * y < built || v < 0.25f) continue;
                float rr = (1.15f + 0.16f * Mth.sin(a * 3 + t * 0.4f)) * in;
                pen.cube(Mth.cos(a) * r * rr, 1.4f - y * rr * 1.15f, Mth.sin(a) * r * rr, 0.05f + 0.07f * v, v > 0.9f ? 0xFF6A78 : v > 0.66f ? 0xC01838 : v > 0.45f ? 0x5A0C58 : 0x14040E);
            }
        });
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(NAME);
        if (model == null) return;
        // (As pale as it is, it is the one thing you can make out in the dark.)
        int light = net.minecraft.util.LightCoordsUtil.pack(Math.max(11, net.minecraft.util.LightCoordsUtil.block(s.lightCoords)), net.minecraft.util.LightCoordsUtil.sky(s.lightCoords));
        if (s.mood == Mood.ARRIVE && s.arrives < Bout.WAKES) {
            float built = Bout.built(s.arrives);
            spite(c, ps, s.arrives);
            if (built > 0) Phasing.gathers(ps, c, model, s.pose, s.yaw, new Gathers.Look(2.3f, built, 2.2f, new int[] {0xFFD0C0, 0xE02840, 0x5A0A40}, WHITE_U, WHITE_V, 77), SKIN, light);
            super.submit(s, ps, c, cam);
            return;
        }
        Phasing.draw(ps, c, model, s.pose, s.yaw, s.now, SKIN, THIN, light);
        // (Its shape, for an impact frame: whose fist it was.)
        Grip.own(s.mood, s.at, ps, c, light);
        if (s.outlineColor != 0) Phasing.shape(ps, c, model, s.pose, s.yaw, s.now, SHAPE, s.outlineColor);
        if (s.wounds != null && s.now.there()) {
            ps.pushPose();
            ps.rotate(com.mojang.math.Axis.YP.rotationDegrees(180 - s.yaw));
            ps.scale(Alive.SCALE, Alive.SCALE, Alive.SCALE);
            c.submitCustomGeometry(ps, SKIN, (p, b) -> s.wounds.line(p, b, model, s.pose, light, WHITE_U, WHITE_V));
            ps.popPose();
        }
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
