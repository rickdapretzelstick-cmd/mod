package dev.rick.jjk.client.disaster;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.bearer.Entrance;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.bearer.Alive;
import dev.rick.jjk.client.bearer.Phasing;
import dev.rick.jjk.client.bearer.Wounds;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.disaster.Act;
import dev.rick.jjk.disaster.Disaster;
import dev.rick.jjk.disaster.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Jogo, Hanami and Dagon, drawn from their cubes (tools/voxel_jogo.py and the two beside it). How they hold themselves is {@link Alive}'s, as the
 * Finger Bearer's is; what is their own (an eye, a beard, boughs, fins, what hangs off them) is here.
 */
public class DisasterRenderer<T extends Disaster> extends EntityRenderer<T, DisasterRenderer.State> {
    /** One of them: its model; how large it is; what it is made of. */
    public enum Kind {
        JOGO("jogo_voxel", 0.57f, new int[] {0xA9C4D6, 0xC8CC34, 0x15161A}, new int[] {0xFF8A1E, 0xC8340C}, new int[] {0xFFC23C, 0xE8480E, 0x3A0A06},
                new int[] {0xFFF6D0, 0xFFC23C, 0xFF8A1E, 0xE8480E, 0x3A0A06, 0xA9C4D6}, 0xFFE27A, 0xC8300A),
        HANAMI("hanami_voxel", 0.575f, new int[] {0xE8E6DE, 0xC9C5B8, 0x2A2C30}, new int[] {0x8A5A34, 0x6A4326}, new int[] {0xB98A58, 0x7A5230, 0x3C2616},
                new int[] {0xF4F2EA, 0xE8E6DE, 0x6A4A30, 0x9CDC68, 0x2A2C30, 0xFFB9D4}, 0xF0F6E4, 0x5E9A3E),
        DAGON("dagon_voxel", 0.61f, new int[] {0xC24A3E, 0xE08A70, 0x7A2230}, new int[] {0x2E6FB4, 0x1C4684}, new int[] {0x8A2A30, 0x4E1626, 0x1A2450},
                new int[] {0xF0FCFF, 0x8AD4FA, 0x3A92E0, 0xA83A3E, 0x1C5CB0, 0x5A1A26}, 0xF0FCFF, 0x2E78C8),
        /** What {@link #DAGON} is before he has a name; he moves as he does after. */
        HUSK("dagon_husk", 0.46f, new int[] {0xC8402E, 0xE8E2D2, 0xF0F2F6}, new int[] {0x2E6FB4, 0x1C4684}, new int[] {0x8A2A30, 0x4E1626, 0x1A2450},
                new int[] {0xF0FCFF, 0x8AD4FA, 0xFFFFFF, 0xC8402E, 0x1C5CB0, 0x15161A}, 0xF0FCFF, 0x2E78C8);

        final String model, clips;
        final float k, scale;
        final Wounds.Flesh flesh;
        final RenderType skin, shape, thin;
        /** What it leaves behind it when it goes too fast to be seen. */
        final int[] threads;
        final int air, airTo;

        Kind(String model, float k, int[] skin, int[] blood, int[] deep, int[] threads, int air, int airTo) {
            this.model = model;
            clips = model.equals("dagon_husk") ? "dagon_voxel" : model;
            this.threads = threads;
            this.air = air;
            this.airTo = airTo;
            this.k = k;
            scale = Alive.SCALE / 0.471f * k;
            flesh = new Wounds.Flesh(scale, skin, blood, deep);
            this.skin = RenderTypes.entityCutout(JJK.id("textures/entity/" + model + ".png"));
            shape = RenderTypes.outline(JJK.id("textures/entity/" + model + ".png"));
            thin = RenderTypes.entityTranslucent(JJK.id("textures/entity/" + model + ".png"));
        }

        static Kind of(Element e) {
            return e == Element.FIRE ? JOGO : e == Element.WOOD ? HANAMI : DAGON;
        }

        static Kind of(Disaster e) {
            return e.element() == Element.WATER && e.form() == 0 ? HUSK : of(e.element());
        }
    }

    /** A spot of their skins that is plain white. */
    private static final float WHITE = 511.5f / 512;

    public static class State extends EntityRenderState {
        float yaw, into, gauge, whole, beam;
        int id, seed;
        Act act = Act.WATCH;
        Kind kind = Kind.JOGO;
        BbModel.Posing pose = BbModel.Posing.REST;
        Phasing.Now now = Phasing.Now.WHOLE;
        @Nullable Wounds wounds;
        /** Its hands, from where it stands; and where it is aiming. */
        Vec3 right = Vec3.ZERO, left = Vec3.ZERO, aim = Vec3.ZERO, under = Vec3.ZERO, body = Vec3.ZERO; Vec3 bloom = Vec3.ZERO;
        boolean smeared;
        dev.rick.jjk.client.bearer.Whirl.@Nullable Swept swept;
        final Map<String, Matrix4f> half = new HashMap<>(), before = new HashMap<>();
        final Map<String, Vector3f> middle = new HashMap<>();
    }

    private static final Map<Integer, Known> KNOWN = new HashMap<>();

    /** One of them, as this client knows it. */
    private static final class Known {
        final Kind kind;
        final Phasing phasing;
        final dev.rick.jjk.client.bearer.Whirl whirl = new dev.rick.jjk.client.bearer.Whirl();
        int gone;
        float aims = Float.NaN;
        final java.util.ArrayDeque<Was> was2 = new java.util.ArrayDeque<>();
        final Alive alive;
        final Alive.World world = new Alive.World();
        final Wounds wounds;
        int turn = -1, heard = -1, shed, at = -1;
        Act act = Act.WATCH;
        float since, hold = -1, air, yaw, was = Float.NaN;
        Vec3 stands = Vec3.ZERO, before = Vec3.ZERO;
        BbModel.@Nullable Posing pose;
        /** What hangs off it, each on its own spring: how far, and how fast (radians). */
        final Map<String, float[]> loose = new HashMap<>();
        /** Where its eye is going, and how long it stays shut. */
        float eyeX, eyeY, goX, goY, blink = 30, shut;
        /** What is on its face now ({@link DisasterRenderer#face}). */
        final float[] face = new float[5];
        float beam;
        int poured;

        Known(Disaster e, Kind k) {
            kind = k;
            gone = e.gone;
            phasing = new Phasing(k.scale, k.threads, k.air, k.airTo);
            alive = new Alive(e.getUUID().getLeastSignificantBits(), k.k, false);
            wounds = new Wounds(k.flesh);
        }
    }

    /** Where its limbs were, a moment ago. */
    private record Was(float t, Map<String, Matrix4f> bones, Vec3 at) {}

    private final Kind kind;

    public DisasterRenderer(EntityRendererProvider.Context ctx, Kind kind) {
        super(ctx);
        this.kind = kind;
        shadowRadius = kind == Kind.JOGO ? 0.55f : 0.75f;
    }

    /** That was it: it goes the way what it was made of goes. */
    static void ends(int id, Element e) {
        Known k = KNOWN.remove(id);
        Kind kind = k == null ? Kind.of(e) : k.kind;
        BbModel model = BbModels.get(kind.model);
        if (k == null || k.pose == null || model == null) return;
        var r = new java.util.Random();
        int[] s = kind.flesh.skin(), d = kind.flesh.deep();
        switch (kind) {
            // To ash, that goes up; to flowers; and to water, all at once.
            case JOGO -> Wounds.scatter(model, k.pose, k.stands, k.yaw, kind.scale, 1500, 2, n -> r.nextInt(6) == 0 ? d[r.nextInt(2)] : Voxels.mix(0x1A1614, 0x6E6660, r.nextFloat()), false);
            case HANAMI -> Wounds.scatter(model, k.pose, k.stands, k.yaw, kind.scale, 1500, 2.6f, n -> r.nextInt(4) == 0 ? new int[] {0xFFB9D4, 0xFFFFFF, 0xFFE27A}[r.nextInt(3)] : Voxels.mix(0x4A3422, 0xB98A58, r.nextFloat()), true);
            default -> Wounds.scatter(model, k.pose, k.stands, k.yaw, kind.scale, 1500, 2.8f, n -> r.nextInt(4) == 0 ? s[r.nextInt(3)] : Voxels.mix(0x1C4684, 0xA8E4FF, r.nextFloat()), true);
        }
        ClientFx.distanceShake(k.stands, 22, 0.7f);
    }

    /** What he was comes off him, all at once; what he is was under it. */
    static void sheds(int id) {
        Known k = KNOWN.get(id);
        BbModel model = BbModels.get(Kind.HUSK.model);
        if (k == null || k.pose == null || model == null) return;
        var r = new java.util.Random();
        Wounds.scatter(model, k.pose, k.stands, k.yaw, k.kind.scale, 1100, 3.4f, n -> n.equals("sheet") || n.startsWith("cloth") ? r.nextInt(4) == 0 ? 0xC8D2DC : 0xFFFFFF : r.nextInt(3) == 0 ? 0xE8E2D2 : r.nextInt(4) == 0 ? 0x15161A : 0xC8402E, true);
    }

    /** Which of them there are at the moment, and where one's bone is. */
    static @Nullable Vec3 at(int id, String bone) {
        Known k = KNOWN.get(id);
        BbModel model = k == null ? null : BbModels.get(k.kind.model);
        return model == null ? null : bone(k, model, bone, 0, 0, 0);
    }

    public static void clear() {
        KNOWN.clear();
    }

    @Override
    public boolean shouldRender(T e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z, float partial) {
        return super.shouldRender(e, f, x, y, z, partial);
    }

    @Override
    protected boolean affectedByCulling(T e) {
        return switch (e.act()) {
            case FLAME, RIDE, WARD, PILLAR, EVOLVE, CANNON, RAISE, PYRE, PRESS, TIDE, ARRIVE -> false;
            default -> e.tickCount - e.goneAt > 12;
        };
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(T e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        Kind kind = Kind.of(e);
        s.kind = kind;
        BbModel model = BbModels.get(kind.model);
        if (model == null) return;
        if (KNOWN.size() > 24) KNOWN.clear();
        Known k = KNOWN.computeIfAbsent(e.getId(), i -> new Known(e, kind));
        if (k.kind != kind) {
            // (Somebody else now; but still in the middle of the same thing.)
            Known had = k;
            KNOWN.put(e.getId(), k = new Known(e, kind));
            k.turn = had.turn;
            k.act = had.act;
            k.since = had.since;
            k.heard = had.heard;
        }
        Level level = e.level();
        float now = level.getGameTime() + partial, mine = e.tickCount + partial;
        Act act = e.act();
        if (e.turn() != k.turn) {
            k.turn = e.turn();
            k.act = act;
            k.since = e.tickCount;
            k.heard = -1;
            if (!act.clip.isEmpty()) ClientAnimations.play(e.getId(), kind.clips + "_" + act.clip, 1, now);
        }
        float t = mine - k.since;
        Alive.World w = k.world;
        w.at = e.goneAt == e.tickCount && e.gone > 0 ? e.position() : e.getPosition(partial);
        w.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        var who = e.watched();
        boolean went = k.gone != e.gone;
        if (went) {
            k.gone = e.gone;
            k.was2.clear();
            if (k.pose != null) {
                k.phasing.went(level, k.pose, e.goneFrom, w.at, k.alive.facing(), dev.rick.jjk.bearer.Route.between(level, e, e.goneFrom, w.at), mine, k.gone);
                DisasterFx.slipped(e, level, k.phasing, e.goneFrom, w.at);
            }
            // (Whoever it has come out behind, it faces them already.)
            k.alive.arrived(w, k.phasing.way());
            k.before = w.at;
        }
        w.look = who == null ? null : who.getEyePosition(partial);
        if (act == Act.ARRIVE && t < Entrance.HEARS) w.look = null;
        w.minds = act == Act.ARRIVE;
        // (It floats because it pleases it to, and that takes a moment to begin and to stop.)
        float dt = Float.isNaN(k.was) ? 1 : Mth.clamp(mine - k.was, 0, 4);
        k.was = mine;
        boolean off = e.hover() > 0 && !e.down() || act == Act.DIVE || act == Act.RAISE && e.position().y - dev.rick.jjk.disaster.Hazard.ground(level, e.position(), 0.5, 8).y > 0.6;
        k.air = Mth.approach(k.air, off ? 1 : 0, dt * 0.16f);
        w.air = k.air;
        w.still = act == Act.WATCH && who != null && e.hover() <= 0;
        w.glee = act == Act.LAUGH || act == Act.TAUNT || act == Act.ENTER || act == Act.ARRIVE && t > Entrance.STANDS - 6 ? 1 : 0.2f;
        w.cold = e.stage() > 1 ? 1 : 0;
        w.fear = act == Act.DOWN ? 0.9f : act == Act.SPENT ? 0.5f : 0;
        w.grip = act == Act.REEL || act == Act.PALM || act == Act.DIVE || act == Act.COMBO || act == Act.SWIM ? 1.1f : 0.5f;
        // (On the crest of those it has its feet on them.)
        boolean rides = act == Act.RIDE;
        w.ground = v -> rides ? new Vec3(v.x, w.at.y, v.z) : dev.rick.jjk.disaster.Hazard.ground(level, new Vec3(v.x, e.getY(), v.z), 1.2, 1.4);
        w.step = (at, hard) -> step(e, at, hard);
        sounds(e, k, act, Math.round(t), w.at);
        String clip = ClientAnimations.current(e.getId());
        PoseFrame f = ClientAnimations.computeModel(e, now);
        float in = clip == null || clip.isEmpty() ? -1 : ClientAnimations.elapsed(e.getId(), clip, now);
        boolean acting = !act.clip.isEmpty() && in >= 0 && (act != Act.ARRIVE || t > Entrance.SHOWS - 7) && (act == Act.DOWN || act == Act.SPENT || act == Act.GLIDE || act == Act.DIVE || t < act.ticks - (act.ticks > 40 ? 12 : 5));
        if (k.pose != null) for (Wounds.Blow b = Wounds.told(e.getId()); b != null; b = Wounds.told(e.getId())) {
            Vec3 at = k.wounds.struck(model, k.pose, w.at, k.alive.facing(), b, mine);
            float hard = Mth.clamp(b.power() / 14, 0, 1);
            k.alive.struck(b.dir().multiply(1, 0.3, 1).add(0, 0.001, 0), (float) (at.y - w.at.y), 0.3f + 0.7f * hard);
            k.hold = mine + 1.2f + 2.2f * hard;
            DisasterFx.sound(level, at, hard > 0.5f ? "kit_crush" : "surge_hit", 0.7f + 0.5f * hard, 1.15f - 0.25f * hard);
            ClientFx.distanceShake(at, 7, 0.18f + 0.4f * hard);
            for (float[] l : k.loose.values()) l[2] += (e.getRandom().nextFloat() - 0.5f) * 0.6f * hard;
        }
        hangs(e, k, w, act, t, dt, mine);
        w.whirl = act == Act.ARRIVE ? k.whirl.faces(t, k.alive.facing(), e.getYRot()) : Float.NaN;
        if (k.pose == null || mine >= k.hold || mine < k.hold - 6) k.pose = k.alive.live(w, model, mine, f, acting, act == Act.DOWN || act == Act.SPENT);
        s.yaw = k.yaw = k.alive.facing();
        k.stands = w.at;
        s.now = k.phasing.now(w.at, mine, act == Act.GLIDE && t < act.lands ? t / act.lands : 0);
        s.pose = sized(e, k, k.wounds.over(model, k.pose, mine), act, t);
        s.swept = act == Act.ARRIVE ? k.whirl.swept(t, model, s.pose, s.yaw, kind.scale, e.getId()) : null;
        s.wounds = k.wounds.any() ? k.wounds : null;
        s.id = e.getId();
        s.seed = e.getId() * 31 + e.turn();
        s.act = act;
        s.into = t;
        s.gauge = e.gauge();
        s.whole = e.getBbHeight();
        float beam = e.beam();
        k.beam = beam <= 0 ? 0 : k.beam <= 0 ? Math.min(beam, 3) : k.beam + (beam - k.beam) * Math.min(1, 0.6f * dt);
        s.beam = k.beam;
        k.poured = beam <= 0 ? 0 : k.poured;
        s.under = dev.rick.jjk.disaster.Hazard.ground(level, w.at, 0.5, 12).subtract(w.at);
        s.right = bone(k, model, "hand_right", 0, -2, 0).subtract(w.at);
        s.left = bone(k, model, "hand_left", 0, -2, 0).subtract(w.at);
        s.body = bone(k, model, "torso", 0, 3, 0).subtract(w.at);
        s.bloom = kind == Kind.HANAMI ? bone(k, model, "flower", 0, 0.5f, 0).subtract(w.at) : s.left;
        Vec3 aim = e.aim();
        float to = (float) (Mth.atan2(-aim.x, aim.z) * Mth.RAD_TO_DEG);
        k.aims = Float.isNaN(k.aims) || Math.abs(Mth.wrapDegrees(to - k.aims)) > 45 ? to : k.aims + Mth.wrapDegrees(to - k.aims) * Math.min(1, 0.5f * dt);
        s.aim = Vec3.directionFromRotation((float) (-Math.asin(Mth.clamp(aim.y, -1, 1)) * Mth.RAD_TO_DEG), k.aims);
        past(model, k, s, act, t, mine);
        boolean tick = k.shed != e.tickCount;
        k.shed = e.tickCount;
        if (tick) gathers(e, k, model, act, t);
        if (tick && s.smeared) DisasterFx.swept(e, kind, w.at, s.right, s.left);
        if (tick) smoulders(e, k, model, act, t);
        if (tick && beam > 0) DisasterFx.poured(e, level, kind, w.at, kind == Kind.HANAMI ? s.bloom : s.right.add(s.left).scale(0.5), s.aim, s.beam, ++k.poured);
    }

    // ---------------------------------------------------------------- what is its own

    /** What hangs off it, and its eyes. */
    private void hangs(T e, Known k, Alive.World w, Act act, float t, float dt, float now) {
        var more = k.alive.more;
        more.clear();
        Vec3 went = k.before == Vec3.ZERO || w.at.distanceToSqr(k.before) > 16 ? Vec3.ZERO : w.at.subtract(k.before).scale(1 / Math.max(0.05, dt));
        k.before = w.at;
        float a = (k.yaw) * Mth.DEG_TO_RAD;
        // Forward of it, and to its left; a block a tick is a great deal.
        float fore = (float) (-Mth.sin(a) * went.x + Mth.cos(a) * went.z), side = (float) (Mth.cos(a) * went.x + Mth.sin(a) * went.z), rise = (float) went.y;
        // Its eye goes to one thing at a time, and there it is.
        if ((k.blink -= dt) < 0) {
            k.blink = 50 + e.getRandom().nextInt(90);
            k.shut = 5;
        }
        k.shut = Math.max(0, k.shut - dt);
        if (e.getRandom().nextFloat() < 0.035f * dt) {
            k.goX = (e.getRandom().nextFloat() - 0.5f) * 0.16f;
            k.goY = (e.getRandom().nextFloat() - 0.5f) * 0.26f;
        }
        float[] face = face(e, k, act, t, dt);
        boolean wild = face[4] > 0.55f;
        k.eyeX += ((wild ? Mth.sin(now * 2.3f) * 0.12f : k.goX) - k.eyeX) * Math.min(1, 0.6f * dt);
        k.eyeY += ((wild ? Mth.sin(now * 3.1f) * 0.2f : k.goY) - k.eyeY) * Math.min(1, 0.6f * dt);
        float lid = Mth.sin(Mth.PI * Mth.clamp(k.shut / 5, 0, 1)), shiver = face[3] * Mth.sin(now * 2.9f) * 0.035f;
        if (shiver != 0) more.put("jaw", new float[] {shiver, 0, shiver * 0.6f});
        switch (kind) {
            case JOGO -> {
                more.put("eye", new float[] {k.eyeX, k.eyeY, 0});
                more.put("lid", new float[] {Math.max(eased(face[0]), lid * 0.95f) + shiver, 0, face[2]});
                more.put("lid_low", new float[] {-Math.max(eased(face[1]), lid * 0.5f) - shiver, 0, face[2] * 0.5f});
                more.put("fleece", new float[] {spring(k, "fleece", -fore * 0.3f + rise * 0.2f, 0.09f, 0.72f, dt), 0, spring(k, "fleece_z", side * 0.25f, 0.09f, 0.72f, dt)});
                // His cape: it fills going up, trails, and never quite settles. (Hot, it lifts of itself.)
                // (And it stands straight out behind him in front of a fire like that.)
                float hot = k.beam > 0 ? 1.15f + 0.12f * Mth.sin(now * 2.2f) : act == Act.RAGE || act == Act.RAISE || act == Act.ERUPT && t > act.lands ? 0.5f : 0.10f * e.gauge();
                for (String c : new String[] {"cape_left", "cape_right", "cape_back"}) {
                    float m = c.equals("cape_back") ? 1 : -1, o = c.length() * 1.3f, x = spring(k, c, -fore * 0.9f - rise * 0.7f * m + (m > 0 ? hot : 0), 0.05f, 0.80f, dt), z = spring(k, c + "z", side * 0.8f, 0.05f, 0.80f, dt), flap = Mth.sin(now * 0.07f + o) * (0.03f + 0.08f * hot);
                    // (Backward is away from him behind, and into him before: there it opens to its side instead.)
                    more.put(c, new float[] {m > 0 ? Math.max(-0.05f, -x) + flap : Mth.clamp(-x, -0.5f, 0.08f) + flap, 0, z + (c.equals("cape_left") ? -hot * 0.5f : c.equals("cape_right") ? hot * 0.5f : 0)});
                    more.put(c + "_tip", new float[] {spring(k, c + "t", m > 0 ? -x * 1.1f : -x * 0.6f, 0.035f, 0.86f, dt) + Mth.sin(now * 0.09f + o - 1) * (0.05f + 0.1f * hot), 0, z * 0.7f});
                }
            }
            case HANAMI -> {
                float d = Mth.sin(now * 0.045f) * 0.02f;
                float x = spring(k, "bough", -fore * 0.45f - rise * 0.5f, 0.16f, 0.66f, dt), z = spring(k, "bough_z", side * 0.5f, 0.16f, 0.66f, dt), snapped = act == Act.SPENT ? 0.25f : 0;
                // (It has no eyes to say it with. They are as good as a cat's ears: back when it strains, up and out when it is sure, and hanging when it isn't.)
                float back = -0.75f * face[1] + 0.35f * Math.max(0, face[0]) + shiver, out = 0.9f * face[2] + 0.25f * Math.max(0, -face[0]);
                more.put("bough_left", new float[] {x + d + snapped + back, 0, z - d - snapped - out});
                more.put("bough_right", new float[] {x - d + snapped * 0.3f + back, 0, z + d + out});
                more.put("wrap_shoulder", new float[] {spring(k, "shawl", -fore * 0.3f + rise * 0.2f, 0.06f, 0.8f, dt), 0, spring(k, "shawl_z", side * 0.3f, 0.06f, 0.8f, dt)});
                more.put("sash", new float[] {spring(k, "sash", fore * 0.8f, 0.05f, 0.84f, dt) + Mth.sin(now * 0.05f) * 0.03f, 0, spring(k, "sash_z", side * 0.7f, 0.05f, 0.84f, dt)});
                // The flower on its arm opens when that is what is coming.
                float wake = wakes(k, act, t);
                // (Full, it bows to where all of that is to go; shut, it only nods. What is pouring out of it has its petals flat back, and shaking.)
                float wide = opened(wake), pours = k.beam > 0 ? 1 : 0, nods = spring(k, "bud", -fore * 0.3f, 0.10f, 0.78f, dt);
                more.put("bud", new float[] {nods + 1.25f * wide, 0, 0.12f * wide + Mth.sin(now * 0.05f) * 0.03f});
                for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) {
                    // One after the other, and its tips last.
                    float o = opened(wake - 0.05f * i - 0.06f * j), to = Mth.lerp(wide > 0.99f ? 1 : o, SHUT[j], WIDE[j]) + pours * (7 + 6 * Mth.sin(now * 2.7f + i * 2 + j)) + 1.5f * Mth.sin(now * 0.06f + i);
                    more.put("petal_" + (i + 1) + PIECES[j], new float[] {to * Mth.DEG_TO_RAD, 0, 0});
                }
            }
            default -> {
                if (kind == Kind.HUSK) for (String c : new String[] {"cloth", "cloth_side", "cloth_back"}) {
                    // (A sheet on somebody under water.)
                    float o = c.length(), x = spring(k, c, -fore * 0.9f, 0.05f, 0.82f, dt), z = spring(k, c + "z", side * 0.9f, 0.05f, 0.82f, dt), up = spring(k, c + "u", -rise * 0.9f + (act == Act.EVOLVE ? 0.5f : 0.06f), 0.05f, 0.82f, dt), a1 = Mth.sin(now * 0.06f + o) * 0.05f;
                    float[] v = c.equals("cloth_back") ? new float[] {Math.max(-0.05f, -x + up) + a1, 0, z} : new float[] {-x * 0.5f, 0, z + (c.equals("cloth") ? -1 : 1) * (Math.max(-0.05f, up) + a1)};
                    more.put(c, v);
                    more.put(c + "_tip", new float[] {v[0] * 0.8f + a1, 0, v[2] * 0.8f});
                }
                float close = Math.max(face[0], lid) + shiver, low = Math.max(face[1], lid * 0.6f) + shiver, slant = face[2];
                more.put("lid", new float[] {close, 0, -slant});
                more.put("lid_2", new float[] {kind == Kind.HUSK && lid > 0 ? Math.max(face[0], lid * 0.4f) : close, 0, slant});
                more.put("lid_low", new float[] {-low, 0, -slant * 0.4f});
                more.put("lid_low_2", new float[] {-low, 0, slant * 0.4f});
                more.put("eye", new float[] {k.eyeX, k.eyeY, 0});
                more.put("eye_2", kind == Kind.HUSK ? new float[] {-k.eyeX * 1.4f, k.eyeY * 0.5f - 0.1f, 0} : new float[] {k.eyeX, k.eyeY, 0});
                for (int i = 1; i <= 8; i++) {
                    // (In water they would all go the same way; nearly.)
                    float p = i * 0.9f, slow = 0.07f + 0.008f * i;
                    for (int j = 1; j <= 3; j++) {
                        String n = "beard_" + i + "_" + j;
                        float soft = 0.16f - 0.035f * j, x = spring(k, n, (-fore * 0.9f - rise * 0.9f) / (1 + 0.3f * j), soft, 0.78f, dt), z = spring(k, n + "z", side * 0.7f / (1 + 0.3f * j), soft, 0.78f, dt);
                        float curl = Mth.sin(now * slow - j * 0.75f + p) * 0.10f * j, sway = Mth.cos(now * slow * 0.8f - j * 0.7f + p * 1.7f) * 0.07f * j;
                        if (act == Act.LAUGH || act == Act.RAGE || act == Act.SPEW || act == Act.EVOLVE) curl += Mth.sin(now * 1.1f + p + j) * 0.12f;
                        more.put(n, new float[] {Mth.clamp(x + curl, -1.1f, 1.1f), 0, Mth.clamp(z + sway, -0.9f, 0.9f)});
                    }
                }
                for (int i = 0; i < 2; i++) for (int j = 1; j <= 2; j++) {
                    float m = i == 0 ? 1 : -1;
                    more.put("fin_" + (i == 0 ? "left_" : "right_") + j, new float[] {spring(k, "fin" + j, fore * 0.6f, 0.1f, 0.75f, dt) + Mth.sin(now * 0.08f - j * 0.9f) * 0.10f, m * (0.12f * Mth.sin(now * 0.08f - j * 0.9f + 0.6f) + (act == Act.RAGE || act == Act.PILLAR || act == Act.SWARM || act == Act.EVOLVE || act == Act.TIDE || act == Act.SHOAL || act == Act.DEEP ? 0.45f : 0)), 0});
                }
            }
        }
    }

    /**
     * What is on its face: how far its upper lids are down (less than nothing: wide open), how far the lower ones are up, how they slant
     * (more than nothing: down to the middle, which is anger), how much it shakes with what it is holding, and how wild its eyes are.
     */
    private static float[] face(Disaster e, Known k, Act act, float t, float dt) {
        int lands = act.lands;
        float[] to = switch (act) {
            // (Looking forward to it.)
            case LAUGH -> new float[] {0.30f, 0.62f, -0.12f, 0, 0};
            // (Nobody in particular; then, under half a lid, them.)
            case ARRIVE -> t < Entrance.HEARS ? new float[] {0.16f, 0.04f, 0.04f, 0, 0} : t < Entrance.STANDS ? new float[] {0.44f, 0.16f, 0.16f, 0, 0} : t < Entrance.SHOWS - 2 ? new float[] {0.10f, 0.40f, 0.12f, 0, 0} : t < Entrance.LEAVES - 8 ? new float[] {-0.34f, 0.05f, 0.34f, 0.6f, 0.5f} : new float[] {0.30f, 0.44f, 0.10f, 0, 0};
            case ENTER, TAUNT -> t < 14 ? new float[] {0.42f, 0.10f, 0.05f, 0, 0} : t < 34 ? new float[] {-0.10f, 0.05f, -0.10f, 0, 0} : new float[] {0.40f, 0.40f, 0.12f, 0, 0};
            case RAGE -> t < lands - 3 ? new float[] {0.45f, 0.50f, 0.34f, 1, 0} : new float[] {-0.34f, 0.05f, 0.34f, 0.6f, 1};
            // All of it goes through him: he sees it coming, it hits him, he shuts his teeth and everything else on it, and then he has it, and likes it.
            case PYRE, CANNON -> t < lands - 8 ? new float[] {0.30f, 0.35f, 0.26f, 0.2f, 0} : t < lands + 2 ? new float[] {-0.30f, 0, 0.20f, 0, 0.3f} : t < lands + 9 ? new float[] {0.72f, 0.60f, -0.18f, 1, 0}
                    : t < lands + 32 ? new float[] {0.52f, 0.58f, 0.34f, 1, 0} : t < lands + 78 && e.beam() > 0 ? new float[] {-0.26f, 0.30f, 0.34f, 0.7f, 0.6f} : new float[] {0.20f, 0.10f, -0.20f, 0, 0};
            case PRESS -> Mth.sin(t * 0.157f) > 0.1f ? new float[] {-0.24f, 0.28f, 0.36f, 1, 0.5f} : new float[] {0.60f, 0.62f, 0.10f, 1, 0};
            // (It is heavy; and there it is.)
            case ERUPT, TIDE, DEEP, CRUSH, EVOLVE, PILLAR -> {
                int up = switch (act) { case ERUPT -> 40; case TIDE, CRUSH -> 62; case DEEP -> 58; default -> lands; };
                yield t < up - 2 ? new float[] {0.42f, 0.50f, 0.28f, Mth.clamp(t / up, 0, 1), 0} : t < up + 14 ? new float[] {-0.34f, 0.05f, 0.26f, 0, 0.8f} : new float[] {0.16f, 0.46f, 0.02f, 0, 0};
            }
            case RAISE, SHOAL, SWARM, FOREST, SIGN, UNVEIL -> t < lands - 3 ? new float[] {0.34f, 0.16f, 0.16f, 0.15f, 0} : new float[] {-0.24f, 0.30f, 0.22f, 0, 0.3f};
            case COMBO, SWAT, PALM, SWIM, STOMP, DIVE, TOUCH, RIDE, SERPENT -> new float[] {-0.06f, 0.26f, 0.32f, 0, 0.1f};
            case REEL -> t < 7 ? new float[] {-0.36f, -0.10f, -0.30f, 0, 1} : new float[] {0.50f, 0.45f, -0.10f, 0.5f, 0};
            case SPENT -> new float[] {0.50f + 0.12f * Mth.sin(t * 0.11f), 0.10f, -0.32f, 0, 0};
            case DOWN -> t < 30 ? new float[] {-0.30f, 0, -0.36f, 0.3f, 0.6f} : new float[] {0.46f, 0.12f, -0.34f, 0.2f, 0};
            // Nobody in particular, to begin with; and later somebody who has annoyed it.
            default -> e.stage() > 1 ? new float[] {0.18f, 0.20f, 0.24f, 0, 0} : new float[] {0.16f, 0.04f, 0.04f, 0, 0};
        };
        for (int i = 0; i < to.length; i++) k.face[i] += (to[i] - k.face[i]) * Math.min(1, (act == Act.REEL && t < 7 ? 0.9f : 0.34f) * dt);
        return k.face;
    }

    /** His is a large eye: it takes a good deal for him to shut it. */
    private static float eased(float v) {
        return v > 0.5f ? v : v > 0 ? v * v * 1.6f + v * 0.2f - 0.05f : v - 0.05f;
    }

    /** Something hanging: {@code to} is where it is being pulled. */
    private static float spring(Known k, String name, float to, float stiff, float damp, float dt) {
        float[] s = k.loose.computeIfAbsent(name, n -> new float[3]);
        // (Everything that is asked for twice in a frame has moved already.)
        for (float left = Math.min(dt, 3); left > 0; left -= 0.5f) {
            float d = Math.min(0.5f, left);
            s[2] += (Mth.clamp(to, -1.2f, 1.2f) - s[0]) * stiff * d;
            s[2] *= (float) Math.pow(damp, d);
            s[0] += s[2] * d;
        }
        return s[0];
    }

    /** Where that is, in the world: so far from where that bone begins, as the model is drawn. */
    private static Vec3 bone(Known k, BbModel model, String name, float x, float y, float z) {
        var g = model.bones.get(name);
        if (g == null || k.pose == null) return k.stands.add(0, 1.5, 0);
        Vector3f v = new Matrix4f().rotateY((180 - k.yaw) * Mth.DEG_TO_RAD).scale(k.kind.scale).mul(model.frame(name, k.pose)).transformPosition(new Vector3f(g.origin).add(x, y, z));
        return k.stands.add(v.x, v.y, v.z);
    }

    private static final float[] NOTHING = {0, 0, 0};
    /** How far it has filled when the flower opens. */
    static final float OPENS = 0.42f;
    /** Each piece of a petal, on the one before it: shut, and open (degrees out). */
    private static final float[] SHUT = {20, -16, -40}, WIDE = {66, 16, 12};
    private static final String[] PIECES = {"", "_mid", "_tip"};

    /** How full it is. */
    private static float wakes(Known k, Act act, float t) {
        return act == Act.CANNON ? Mth.clamp(t / act.lands, 0, 1) * (t > act.lands && k.beam <= 0 ? Mth.clamp(1 - (t - act.lands - 56) / 16, 0, 1) : 1) : act == Act.PRESS ? 1 : 0;
    }

    /** How far it is open by then. */
    static float opened(float wake) {
        float x = Mth.clamp((wake - OPENS) / (1 - OPENS) * 1.5f, 0, 1);
        return x * x * (3 - 2 * x);
    }


    /** What of it is larger than it was, or not there. */
    private static BbModel.Posing sized(Disaster e, Known k, BbModel.Posing p, Act act, float t) {
        Map<String, float[]> size = new HashMap<>();
        if (k.kind == Kind.JOGO) {
            // (It starts out of his head when he is beside himself.)
            float out = act == Act.RAGE ? 1.16f + 0.05f * Mth.sin(t * 2.1f) : 1 + 0.10f * e.gauge();
            size.put("eye", new float[] {out, out, out});
        } else if (k.kind == Kind.HANAMI) {
            if (e.form() > 0) for (String b : new String[] {"wrap_shoulder", "wrap_arm", "wrap_forearm"}) size.put(b, NOTHING);
            else if (act == Act.UNVEIL && t > 14) {
                // (It swells under that, until it gives.)
                float s = 1 + 0.16f * Mth.clamp((t - 14) / 15, 0, 1) * (1 + 0.35f * Mth.sin(t * 2.6f));
                for (String b : new String[] {"wrap_shoulder", "wrap_arm", "wrap_forearm"}) size.put(b, new float[] {s, 1, s});
            }
            float wake = wakes(k, act, t);
            // (Under the cloth there is nothing of it to be seen. Bare, it stands up; filling, it swells; and open it is twice as large again.)
            float up = e.form() == 0 ? 0 : act == Act.UNVEIL ? Mth.clamp((t - act.lands) / 9, 0, 1) : 1, big = (1 + 0.35f * Math.min(wake, OPENS) / OPENS + 1.0f * opened(wake)) * (act == Act.CANNON && t < act.lands ? 1 + 0.05f * Mth.sin(t * 1.1f) : 1);
            size.put("bud", new float[] {up, up, up});
            size.put("flower", new float[] {big, big, big});
        } else return p;
        return new BbModel.Posing() {
            @Override
            public float @Nullable [] rot(String bone) {
                return p.rot(bone);
            }

            @Override
            public float @Nullable [] pos(String bone) {
                return p.pos(bone);
            }

            @Override
            public float @Nullable [] scale(String bone) {
                float[] s = size.get(bone);
                return s == null ? p.scale(bone) : s;
            }

            @Override
            public BbModel.@Nullable Warp warp(String bone) {
                return p.warp(bone);
            }

            @Override
            public java.util.@Nullable BitSet gone(String bone) {
                return p.gone(bone);
            }
        };
    }

    // ---------------------------------------------------------------- what of it is too fast

    /** How long ago what is smeared reaches back to (ticks). */
    private static final float LAG = 1.7f;
    private static final String[] LIMBS = {"arm_right", "forearm_right", "hand_right", "arm_left", "forearm_left", "hand_left", "shin_right", "foot_right", "shin_left", "foot_left"};

    /** Which limb's that is, if it is one's. */
    private static @Nullable String limb(String bone) {
        String s = bone.contains("_right") ? "_right" : bone.contains("_left") ? "_left" : null;
        if (s == null) return bone.equals("wrap_arm") ? "arm_left" : bone.equals("wrap_forearm") ? "forearm_left" : null;
        if (bone.startsWith("finger") || bone.startsWith("claw") || bone.startsWith("hand") || bone.startsWith("wrist")) return "hand" + s;
        return bone.startsWith("arm") || bone.startsWith("forearm") || bone.startsWith("shin") || bone.startsWith("foot") ? bone : null;
    }

    /** About when it strikes: its limbs are where they are and where they were, and all the way between. */
    private static void past(BbModel model, Known k, State s, Act act, float t, float now) {
        s.smeared = false;
        boolean soon = false;
        if (act != Act.GLIDE) for (int b : act.beats) soon |= t > b - 5 && t < b + 4;
        if (!soon) {
            k.was2.clear();
            return;
        }
        Matrix4f base = new Matrix4f().rotateY((180 - k.yaw) * Mth.DEG_TO_RAD).scale(k.kind.scale);
        Map<String, Matrix4f> bones = new HashMap<>();
        for (String b : LIMBS) bones.put(b, new Matrix4f(base).mul(model.frame(b, k.pose)));
        k.was2.addLast(new Was(now, bones, k.stands));
        while (k.was2.size() > 2 && now - k.was2.getFirst().t > LAG + 1) k.was2.removeFirst();
        if (now - k.was2.getFirst().t < 0.3f) return;
        Was half = near(k, now - LAG / 2), before = near(k, now - LAG);
        for (String b : LIMBS) {
            Matrix4f back = new Matrix4f(bones.get(b)).invert();
            Vec3 h = half.at.subtract(k.stands), f = before.at.subtract(k.stands);
            Vector3f c = new Vector3f(model.bones.get(b).origin).add(0, b.startsWith("hand") ? -1.6f : b.startsWith("foot") ? 0 : -2.6f, 0);
            bones.get(b).transformPosition(c);
            s.half.put(b, new Matrix4f().translation((float) h.x, (float) h.y, (float) h.z).mul(half.bones.get(b)).mul(back));
            s.before.put(b, new Matrix4f().translation((float) f.x, (float) f.y, (float) f.z).mul(before.bones.get(b)).mul(back));
            s.middle.put(b, c);
            s.smeared |= dev.rick.jjk.client.curse.Drag.moved(s.before.get(b), c);
        }
    }

    private static Was near(Known k, float t) {
        Was best = k.was2.getFirst();
        for (Was w : k.was2) if (Math.abs(w.t - t) < Math.abs(best.t - t)) best = w;
        return best;
    }

    private static final int[][] GATHERS = {{0xFFE08A, 0xFF7A1E, 0xC8300A}, {0xFFF0A8, 0x8CD460, 0xE4557A}, {0xD8F6FF, 0x58B8F0, 0x2066C0}};

    /** What it is about to let go of comes to its hands. */
    private void gathers(T e, Known k, BbModel model, Act act, float t) {
        if (act.lands <= 0 || t > act.lands || act == Act.GLIDE || act == Act.DIVE || act == Act.STOMP || act == Act.RAGE || act == Act.WARD || act == Act.UNVEIL || act == Act.EVOLVE || act == Act.PILLAR || act == Act.SPEW || act == Act.PYRE || act == Act.ERUPT || act == Act.RIDE) return;
        var r = e.getRandom();
        int[] c = GATHERS[e.element().ordinal()];
        boolean both = act == Act.PUSH || act == Act.RAISE || act == Act.SIGN || act == Act.VOLLEY || act == Act.SWARM || act == Act.FOREST || act == Act.CRUSH || act == Act.TIDE || act == Act.SHOAL || act == Act.DEEP;
        for (int h = 0; h < (both ? 2 : 1); h++) {
            Vec3 to = bone(k, model, h == 0 && act != Act.CANNON ? "hand_right" : "hand_left", 0, -2, 0);
            int n = act == Act.RAISE ? 6 : 3;
            for (int i = 0; i < n; i++) {
                Vec3 o = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(0.45 + 0.6 * r.nextDouble() * (act == Act.RAISE ? 2.4 : 1));
                Voxels.loose(to.add(o), o.cross(new Vec3(0, 1, 0)).scale(0.08), 0.025f + 0.045f * r.nextFloat(), c[r.nextInt(3)], c[0], 8, 0, to);
            }
        }
    }

    /** What is to be seen of how it is. */
    private void smoulders(T e, Known k, BbModel model, Act act, float t) {
        var r = e.getRandom();
        switch (kind) {
            case JOGO -> {
                // The crater: a thread of smoke, and the hotter he gets the more; at the last it is running over.
                float hot = act == Act.RAGE || k.beam > 0 || act == Act.ERUPT ? 1 : act == Act.SPENT ? 0 : e.gauge();
                Vec3 top = bone(k, model, "head", 0, 9.8f, 0);
                if (r.nextFloat() < (act == Act.SPENT ? 0.8f : 0.2f + 0.6f * hot))
                    Voxels.loose(top.add(r.nextGaussian() * 0.06, 0, r.nextGaussian() * 0.06), new Vec3(r.nextGaussian() * 0.008, 0.035 + 0.05 * hot, r.nextGaussian() * 0.008), 0.05f + 0.05f * r.nextFloat(), act == Act.SPENT ? 0xC8C4C0 : Voxels.mix(0x6A6460, 0x2A1A16, hot), 0x8C8884, 26 + r.nextInt(16), -0.0012f, null);
                if (r.nextFloat() < hot * 1.1f) Voxels.loose(top.add(r.nextGaussian() * 0.07, 0, r.nextGaussian() * 0.07), new Vec3(r.nextGaussian() * 0.03, 0.06 + 0.16 * hot * r.nextDouble(), r.nextGaussian() * 0.03), 0.03f + 0.05f * r.nextFloat() * (0.5f + hot), r.nextInt(3) == 0 ? 0xFFF0A0 : 0xFF8A1E, 0x8A1E08, 16 + r.nextInt(12), 0.014f, null);
                // Out of both his ears: the corks don't hold it.
                boolean goes = act == Act.RAGE && t > 12 && t < 36 || k.beam > 0 || act == Act.ERUPT && t > 15 && t < 44;
                if (goes || hot > 0.6f && r.nextInt(4) == 0) for (int m = -1; m <= 1; m += 2) for (int i = 0; i < (goes ? 7 : 1); i++) {
                    Vec3 ear = bone(k, model, "head", m * 4.2f, 4.4f, 0.4f), out = ear.subtract(bone(k, model, "head", 0, 4.4f, 0.4f)).normalize();
                    Voxels.loose(ear, out.scale((goes ? 0.28 : 0.07) * (0.6 + 0.8 * r.nextDouble())).add(r.nextGaussian() * 0.03, 0.05, r.nextGaussian() * 0.03), (goes ? 0.06f : 0.03f) + 0.06f * r.nextFloat(), i % 3 == 0 ? 0xFFF0A0 : goes ? 0xFF8A1E : 0xB0AAA4, goes ? 0x8A1E08 : 0x6A6460, 9 + r.nextInt(8), -0.003f, null);
                }
                if (act == Act.RAISE && k.air > 0.3f) for (String f : new String[] {"foot_left", "foot_right"}) for (int i = 0; i < 6; i++)
                    Voxels.loose(bone(k, model, f, 0, -1, 0), new Vec3(r.nextGaussian() * 0.03, -0.30 - 0.25 * r.nextDouble(), r.nextGaussian() * 0.03), 0.05f + 0.07f * r.nextFloat(), i % 3 == 0 ? 0xFFFBE0 : 0xFF8A1E, 0x8A1E08, 7 + r.nextInt(6), 0, null);
                if (hot > 0.72f && r.nextInt(2) == 0) Voxels.loose(top.add(new Vec3(r.nextGaussian(), -1.6, r.nextGaussian()).normalize().scale(0.16)), new Vec3(0, -0.012, 0), 0.035f, 0xFFB03A, 0xC8300A, 22, 0, null);
            }
            case HANAMI -> {
                if (act == Act.CANNON && t > 9 && t < act.lands + 2) {
                    // Up that arm, from the ends of its fingers, and into what stands on its shoulder.
                    String[] up = {"hand_left", "forearm_left", "arm_left", "flower"};
                    Vec3[] on = new Vec3[4];
                    for (int i = 0; i < 4; i++) on[i] = bone(k, model, up[i], 0, i == 0 ? -2.4f : i == 3 ? 1 : 0, 0);
                    for (int i = 0; i < 9; i++) {
                        int j = r.nextInt(3);
                        Vec3 from = on[j].lerp(on[j + 1], r.nextDouble()).add(r.nextGaussian() * 0.11, r.nextGaussian() * 0.11, r.nextGaussian() * 0.11);
                        Voxels.loose(from, on[j + 1].subtract(on[j]).scale(0.16), 0.03f + 0.035f * r.nextFloat(), i % 3 == 0 ? 0xF4FFD0 : i % 3 == 1 ? 0x9CDC68 : 0x5E9A3E, 0xF4FFD0, 9, 0, on[3]);
                    }
                    DisasterFx.drains(e, e.level(), k.stands, on[0], t / act.lands);
                }
                if (r.nextInt(act == Act.SPENT ? 2 : 14) == 0) {
                    boolean bough = e.form() == 0 || r.nextBoolean();
                    Vec3 at = bone(k, model, bough ? "bough_left" : "flower", 0, 1, 0);
                    Voxels.loose(at, new Vec3(r.nextGaussian() * 0.02, 0.01, r.nextGaussian() * 0.02), 0.03f, !bough ? 0xCC2F54 : r.nextBoolean() ? 0xFFB9D4 : 0xFFFFFF, bough ? 0xF0C8D8 : 0xA8193F, 50, 0.0016f, null);
                }
            }
            default -> {
                // He drips.
                if (r.nextInt(3) == 0) Voxels.loose(bone(k, model, "beard_" + (1 + r.nextInt(8)) + "_3", 0, 0, 0), new Vec3(0, -0.01, 0), 0.022f + 0.02f * r.nextFloat(), 0xA8E4FF, 0x2E78C8, 22, 0.02f, null);
                if (k.air > 0.5f && r.nextInt(3) == 0) {
                    double a = r.nextDouble() * Math.PI * 2;
                    Vec3 under = dev.rick.jjk.disaster.Hazard.ground(e.level(), k.stands, 0.4, 5);
                    Voxels.loose(under.add(Math.cos(a) * 0.5, 0.04, Math.sin(a) * 0.5), new Vec3(Math.cos(a) * 0.05, 0, Math.sin(a) * 0.05), 0.035f, 0x8AD4FA, 0x2E78C8, 14, 0, null);
                }
            }
        }
    }

    // ---------------------------------------------------------------- what is to be heard

    private void sounds(T e, Known k, Act act, int t, Vec3 at) {
        for (int i = Math.max(k.heard + 1, t - 3); i <= t; i++) DisasterFx.heard(e, k.kind, act, i, at);
        k.heard = Math.max(k.heard, t);
    }

    private void step(T e, Vec3 at, float hard) {
        var ground = e.level().getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.1, at.z));
        if (ground.isAir()) return;
        e.level().playLocalSound(at.x, at.y, at.z, ground.getSoundType().getStepSound(), SoundSource.HOSTILE, 0.25f + 0.6f * hard, (kind == Kind.JOGO ? 0.9f : 0.55f) + 0.1f * e.getRandom().nextFloat(), false);
        if (hard > 0.6f && kind != Kind.JOGO) ClientFx.distanceShake(at, 12, 0.18f * hard);
    }

    // ---------------------------------------------------------------- drawing it

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        Kind kind = s.kind;
        BbModel model = BbModels.get(kind.model);
        if (model == null) return;
        int light = LightCoordsUtil.pack(Math.max(10, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        Vec3 eye = cam.pos.subtract(s.x, s.y, s.z);
        // (What is smeared is never right before somebody's eyes.)
        boolean smeared = s.smeared;
        if (smeared && Minecraft.getInstance().options.getCameraType().isFirstPerson()) for (String b : new String[] {"hand_right", "hand_left"}) {
            Vector3f m = s.middle.get(b), h = s.half.get(b).transformPosition(new Vector3f(m));
            smeared &= eye.distanceToSqr(h.x, h.y, h.z) > 0.8 && eye.distanceToSqr(m.x, m.y, m.z) > 0.8;
        }
        whole(s, ps, c, model, smeared, kind.skin, light, -1);
        if (s.outlineColor != 0) whole(s, ps, c, model, smeared, kind.shape, 0xF000F0, s.outlineColor);
        Phasing.rest(ps, c, model, s.now, kind.skin, kind.thin, light, kind.scale);
        if (s.wounds != null && s.now.there() && s.now.look() == null) {
            ps.pushPose();
            ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
            ps.scale(kind.scale, kind.scale, kind.scale);
            c.submitCustomGeometry(ps, kind.skin, (p, b) -> s.wounds.line(p, b, model, s.pose, light, WHITE, WHITE));
            ps.popPose();
        }
        DisasterFx.about(c, ps, s);
        super.submit(s, ps, c, cam);
    }

    private static void whole(State s, PoseStack ps, SubmitNodeCollector c, BbModel model, boolean smeared, RenderType type, int light, int color) {
        if (!s.now.there()) return;
        if (s.swept != null) {
            s.swept.draw(ps, c, model, s.pose, s.yaw, s.kind.scale, type, light, color);
            return;
        }
        if (!smeared || s.now.look() != null) {
            Phasing.one(ps, c, model, s.pose, Vec3.ZERO, s.yaw, s.now.look(), type, light, color, s.kind.scale);
            return;
        }
        Matrix4f here = new Matrix4f(ps.last().pose()), back = new Matrix4f(here).invert();
        Map<String, Matrix4f[]> ways = new HashMap<>();
        Map<String, Vector3f> mids = new HashMap<>();
        for (String b : LIMBS) {
            ways.put(b, new Matrix4f[] {new Matrix4f(here).mul(s.half.get(b)).mul(back), new Matrix4f(here).mul(s.before.get(b)).mul(back)});
            mids.put(b, here.transformPosition(new Vector3f(s.middle.get(b))));
        }
        int seed = s.seed;
        ps.pushPose();
        ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
        ps.scale(s.kind.scale, s.kind.scale, s.kind.scale);
        BbModel.Posing pose = s.pose;
        c.submitCustomGeometry(ps, type, (p, b) -> model.render(p, n -> {
            String l = limb(n);
            return l == null ? b : dev.rick.jjk.client.curse.Drag.of(b, ways.get(l)[0], ways.get(l)[1], mids.get(l), seed);
        }, pose, light, color));
        ps.popPose();
    }
}
