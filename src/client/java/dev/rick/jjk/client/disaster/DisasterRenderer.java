package dev.rick.jjk.client.disaster;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.bearer.Alive;
import dev.rick.jjk.client.bearer.Phasing;
import dev.rick.jjk.client.bearer.Wounds;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.VoxelBeams;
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
        JOGO("jogo_voxel", 0.37f, new int[] {0xDDEBF2, 0xC8CC34, 0x15161A}, new int[] {0xFF8A1E, 0xC8340C}, new int[] {0xFFC23C, 0xE8480E, 0x3A0A06}),
        HANAMI("hanami_voxel", 0.50f, new int[] {0xE8E6DE, 0xC9C5B8, 0x2A2C30}, new int[] {0x8A5A34, 0x6A4326}, new int[] {0xB98A58, 0x7A5230, 0x3C2616}),
        DAGON("dagon_voxel", 0.54f, new int[] {0xC24A3E, 0xE08A70, 0x7A2230}, new int[] {0x2E6FB4, 0x1C4684}, new int[] {0x8A2A30, 0x4E1626, 0x1A2450});

        final String model;
        final float k, scale;
        final Wounds.Flesh flesh;
        final RenderType skin, shape;

        Kind(String model, float k, int[] skin, int[] blood, int[] deep) {
            this.model = model;
            this.k = k;
            scale = Alive.SCALE / 0.471f * k;
            flesh = new Wounds.Flesh(scale, skin, blood, deep);
            this.skin = RenderTypes.entityCutout(JJK.id("textures/entity/" + model + ".png"));
            shape = RenderTypes.outline(JJK.id("textures/entity/" + model + ".png"));
        }

        static Kind of(Element e) {
            return e == Element.FIRE ? JOGO : e == Element.WOOD ? HANAMI : DAGON;
        }
    }

    /** A spot of their skins that is plain white. */
    private static final float WHITE = 511.5f / 512;

    public static class State extends EntityRenderState {
        float yaw, clock, held, open, length;
        boolean hits;
        BbModel.Posing pose = BbModel.Posing.REST;
        @Nullable Wounds wounds;
        @Nullable Vec3 hand;
        Vec3 aim = Vec3.ZERO, eye = Vec3.ZERO;
    }

    private static final Map<Integer, Known> KNOWN = new HashMap<>();

    /** One of them, as this client knows it. */
    private static final class Known {
        final Alive alive;
        final Alive.World world = new Alive.World();
        final Wounds wounds;
        int turn = -1, heard = -1, shed, at = -1;
        Act act = Act.WATCH;
        float since, hold = -1, air, yaw, was = Float.NaN;
        Vec3 stands = Vec3.ZERO, before = Vec3.ZERO;
        BbModel.@Nullable Posing pose;
        boolean fired;
        /** What hangs off it, each on its own spring: how far, and how fast (radians). */
        final Map<String, float[]> loose = new HashMap<>();
        /** Where its eye is going, and how long it stays shut. */
        float eyeX, eyeY, goX, goY, blink = 30, shut;

        Known(Disaster e, Kind k) {
            alive = new Alive(e.getUUID().getLeastSignificantBits(), k.k, false);
            wounds = new Wounds(k.flesh);
        }
    }

    private final Kind kind;

    public DisasterRenderer(EntityRendererProvider.Context ctx, Kind kind) {
        super(ctx);
        this.kind = kind;
        shadowRadius = kind == Kind.JOGO ? 0.45f : 0.7f;
    }

    /** That was it: it goes the way what it was made of goes. */
    static void ends(int id, Element e) {
        Known k = KNOWN.remove(id);
        Kind kind = Kind.of(e);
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

    public static void clear() {
        KNOWN.clear();
    }

    @Override
    protected boolean affectedByCulling(T e) {
        return e.act() != Act.BEAM;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(T e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        BbModel model = BbModels.get(kind.model);
        if (model == null) return;
        if (KNOWN.size() > 24) KNOWN.clear();
        Known k = KNOWN.computeIfAbsent(e.getId(), i -> new Known(e, kind));
        Level level = e.level();
        float now = level.getGameTime() + partial, mine = e.tickCount + partial;
        Act act = e.act();
        if (e.turn() != k.turn) {
            k.turn = e.turn();
            k.act = act;
            k.since = e.tickCount;
            k.heard = -1;
            k.fired = false;
            if (!act.clip.isEmpty()) ClientAnimations.play(e.getId(), kind.model + "_" + act.clip, 1, now);
        }
        float t = mine - k.since;
        Alive.World w = k.world;
        w.at = e.getPosition(partial);
        w.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        var who = e.watched();
        w.look = who == null ? null : who.getEyePosition(partial);
        // (It floats because it pleases it to, and that takes a moment to begin and to stop.)
        float dt = Float.isNaN(k.was) ? 1 : Mth.clamp(mine - k.was, 0, 4);
        k.was = mine;
        boolean off = e.hover() > 0 && !e.down() || act == Act.DIVE || act == Act.GLIDE;
        k.air = Mth.approach(k.air, off ? 1 : 0, dt * 0.16f);
        w.air = k.air;
        w.still = act == Act.WATCH && who != null && e.hover() <= 0;
        w.glee = act == Act.LAUGH || act == Act.TAUNT || act == Act.ENTER ? 1 : 0.2f;
        w.cold = e.stage() > 1 ? 1 : 0;
        w.fear = act == Act.DOWN ? 0.9f : act == Act.SPENT ? 0.5f : 0;
        w.grip = act == Act.REEL || act == Act.PALM || act == Act.DIVE ? 1.1f : 0.5f;
        w.ground = v -> dev.rick.jjk.disaster.Hazard.ground(level, new Vec3(v.x, e.getY(), v.z), 1.2, 1.4);
        w.step = (at, hard) -> step(e, at, hard);
        sounds(e, k, act, Math.round(t), w.at);
        String clip = ClientAnimations.current(e.getId());
        PoseFrame f = ClientAnimations.computeModel(e, now);
        float in = clip == null || clip.isEmpty() ? -1 : ClientAnimations.elapsed(e.getId(), clip, now);
        boolean acting = !act.clip.isEmpty() && in >= 0 && (act == Act.DOWN || act == Act.SPENT || act == Act.GLIDE || act == Act.DIVE || t < act.ticks - (act.ticks > 40 ? 12 : 5));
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
        if (k.pose == null || mine >= k.hold || mine < k.hold - 6) k.pose = k.alive.live(w, model, mine, f, acting, act == Act.DOWN || act == Act.SPENT);
        s.yaw = k.yaw = k.alive.facing();
        k.stands = w.at;
        s.pose = k.wounds.over(model, k.pose, mine);
        s.wounds = k.wounds.any() ? k.wounds : null;
        s.hand = null;
        s.clock = mine;
        boolean tick = k.shed != e.tickCount;
        k.shed = e.tickCount;
        if (act == Act.BEAM) beam(e, k, s, w, t, tick);
        else if (tick) gathers(e, k, model, act, t);
        if (tick) smoulders(e, k, model, act, t);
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
        boolean wild = act == Act.RAGE || act == Act.REEL;
        k.eyeX += ((wild ? Mth.sin(now * 2.3f) * 0.12f : k.goX) - k.eyeX) * Math.min(1, 0.6f * dt);
        k.eyeY += ((wild ? Mth.sin(now * 3.1f) * 0.2f : k.goY) - k.eyeY) * Math.min(1, 0.6f * dt);
        float lid = Mth.sin(Mth.PI * Mth.clamp(k.shut / 5, 0, 1)), wide = wild || act == Act.ENTER ? -0.22f : act == Act.SPENT ? 0.55f : act == Act.DOWN ? 0.8f : e.stage() > 1 ? 0.16f : 0.05f;
        switch (kind) {
            case JOGO -> {
                more.put("eye", new float[] {k.eyeX, k.eyeY, 0});
                more.put("lid", new float[] {Math.max(wide, lid * 0.95f), 0, 0});
                more.put("lid_low", new float[] {-Math.max(wide * 0.4f, lid * 0.5f), 0, 0});
                more.put("fleece", new float[] {spring(k, "fleece", -fore * 0.5f + rise * 0.3f, 0.09f, 0.72f, dt), 0, spring(k, "fleece_z", side * 0.4f, 0.09f, 0.72f, dt)});
            }
            case HANAMI -> {
                float d = Mth.sin(now * 0.045f) * 0.02f;
                float x = spring(k, "bough", -fore * 0.45f - rise * 0.5f, 0.16f, 0.66f, dt), z = spring(k, "bough_z", side * 0.5f, 0.16f, 0.66f, dt), snapped = act == Act.SPENT ? 0.25f : 0;
                more.put("bough_left", new float[] {x + d + snapped, 0, z - d - snapped});
                more.put("bough_right", new float[] {x - d + snapped * 0.3f, 0, z + d});
                more.put("shawl", new float[] {spring(k, "shawl", -fore * 0.7f + rise * 0.4f, 0.06f, 0.8f, dt) + Mth.sin(now * 0.06f) * 0.02f, 0, spring(k, "shawl_z", side * 0.6f, 0.06f, 0.8f, dt)});
                // The flower on its arm opens when that is what is coming.
                float wake = act == Act.BEAM ? Mth.clamp(t / 20, 0, 1) : 0;
                more.put("flower", new float[] {-0.5f * wake, Mth.sin(now * 0.8f) * 0.1f * wake, 0});
            }
            default -> {
                more.put("eye", new float[] {k.eyeX, k.eyeY, 0});
                more.put("eye_2", new float[] {k.eyeX, k.eyeY, 0});
                for (int i = 1; i <= 8; i++) {
                    // (In water they would all go the same way; nearly.)
                    float p = i * 0.9f, slow = 0.07f + 0.008f * i;
                    for (int j = 1; j <= 3; j++) {
                        String n = "beard_" + i + "_" + j;
                        float soft = 0.16f - 0.035f * j, x = spring(k, n, (-fore * 0.9f - rise * 0.9f) / (1 + 0.3f * j), soft, 0.78f, dt), z = spring(k, n + "z", side * 0.7f / (1 + 0.3f * j), soft, 0.78f, dt);
                        float curl = Mth.sin(now * slow - j * 0.75f + p) * 0.10f * j, sway = Mth.cos(now * slow * 0.8f - j * 0.7f + p * 1.7f) * 0.07f * j;
                        if (act == Act.LAUGH || act == Act.RAGE) curl += Mth.sin(now * 1.1f + p + j) * 0.12f;
                        more.put(n, new float[] {Mth.clamp(x + curl, -1.1f, 1.1f), 0, Mth.clamp(z + sway, -0.9f, 0.9f)});
                    }
                }
                for (int i = 0; i < 2; i++) for (int j = 1; j <= 2; j++) {
                    float m = i == 0 ? 1 : -1;
                    more.put("fin_" + (i == 0 ? "left_" : "right_") + j, new float[] {spring(k, "fin" + j, fore * 0.6f, 0.1f, 0.75f, dt) + Mth.sin(now * 0.08f - j * 0.9f) * 0.10f, m * (0.12f * Mth.sin(now * 0.08f - j * 0.9f + 0.6f) + (act == Act.RAGE || act == Act.BEAM ? 0.45f : 0)), 0});
                }
            }
        }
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

    /** Where that is, in the world. */
    private Vec3 bone(Known k, BbModel model, String name, float up) {
        var g = model.bones.get(name);
        if (g == null || k.pose == null) return k.stands.add(0, 1.5, 0);
        Vector3f v = new Matrix4f().rotateY((180 - k.yaw) * Mth.DEG_TO_RAD).scale(kind.scale).mul(model.frame(name, k.pose)).transformPosition(new Vector3f(g.origin).add(0, up, 0));
        return k.stands.add(v.x, v.y, v.z);
    }

    private static final int[][] GATHERS = {{0xFFE08A, 0xFF7A1E, 0xC8300A}, {0xFFF0A8, 0x8CD460, 0xFFB9D4}, {0xD8F6FF, 0x58B8F0, 0x2066C0}};

    /** What it is about to let go of comes to its hands. */
    private void gathers(T e, Known k, BbModel model, Act act, float t) {
        if (act.lands <= 0 || t > act.lands || act == Act.DIVE || act == Act.STOMP || act == Act.RAGE) return;
        var r = e.getRandom();
        int[] c = GATHERS[e.element().ordinal()];
        boolean both = act == Act.PUSH || act == Act.RAISE || act == Act.SIGN || act == Act.VOLLEY;
        for (int h = 0; h < (both ? 2 : 1); h++) {
            Vec3 to = bone(k, model, h == 0 ? "hand_right" : "hand_left", -2);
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
                float hot = act == Act.RAGE ? 1 : act == Act.SPENT ? 0 : e.gauge();
                Vec3 top = bone(k, model, "head", 8.4f);
                if (r.nextFloat() < (act == Act.SPENT ? 0.8f : 0.2f + 0.6f * hot))
                    Voxels.loose(top.add(r.nextGaussian() * 0.06, 0, r.nextGaussian() * 0.06), new Vec3(r.nextGaussian() * 0.008, 0.035 + 0.05 * hot, r.nextGaussian() * 0.008), 0.05f + 0.05f * r.nextFloat(), act == Act.SPENT ? 0xC8C4C0 : Voxels.mix(0x6A6460, 0x2A1A16, hot), 0x8C8884, 26 + r.nextInt(16), -0.0012f, null);
                if (r.nextFloat() < hot * 1.1f) Voxels.loose(top.add(r.nextGaussian() * 0.07, 0, r.nextGaussian() * 0.07), new Vec3(r.nextGaussian() * 0.03, 0.06 + 0.16 * hot * r.nextDouble(), r.nextGaussian() * 0.03), 0.03f + 0.05f * r.nextFloat() * (0.5f + hot), r.nextInt(3) == 0 ? 0xFFF0A0 : 0xFF8A1E, 0x8A1E08, 16 + r.nextInt(12), 0.014f, null);
                if (hot > 0.72f && r.nextInt(2) == 0) Voxels.loose(top.add(new Vec3(r.nextGaussian(), -1.6, r.nextGaussian()).normalize().scale(0.16)), new Vec3(0, -0.012, 0), 0.035f, 0xFFB03A, 0xC8300A, 22, 0, null);
            }
            case HANAMI -> {
                if (r.nextInt(act == Act.SPENT ? 2 : 14) == 0) {
                    Vec3 at = bone(k, model, r.nextBoolean() ? "bough_left" : "flower", 1);
                    Voxels.loose(at, new Vec3(r.nextGaussian() * 0.02, 0.01, r.nextGaussian() * 0.02), 0.03f, r.nextBoolean() ? 0xFFB9D4 : 0xFFFFFF, 0xF0C8D8, 50, 0.0016f, null);
                }
            }
            default -> {
                // He drips.
                if (r.nextInt(3) == 0) Voxels.loose(bone(k, model, "beard_" + (1 + r.nextInt(8)) + "_3", 0), new Vec3(0, -0.01, 0), 0.022f + 0.02f * r.nextFloat(), 0xA8E4FF, 0x2E78C8, 22, 0.02f, null);
                if (k.air > 0.5f && r.nextInt(3) == 0) {
                    double a = r.nextDouble() * Math.PI * 2;
                    Vec3 under = dev.rick.jjk.disaster.Hazard.ground(e.level(), k.stands, 0.4, 5);
                    Voxels.loose(under.add(Math.cos(a) * 0.5, 0.04, Math.sin(a) * 0.5), new Vec3(Math.cos(a) * 0.05, 0, Math.sin(a) * 0.05), 0.035f, 0x8AD4FA, 0x2E78C8, 14, 0, null);
                }
            }
        }
    }

    /** Both hands out, and what there is between them; and then all of that goes. */
    private void beam(T e, Known k, State s, Alive.World w, float t, boolean tick) {
        Level level = e.level();
        Vec3 aim = e.aim(), from = e.palms(w.at, aim);
        var r = e.getRandom();
        int[] c = GATHERS[e.element().ordinal()];
        s.hand = from.subtract(w.at);
        s.aim = aim;
        s.eye = Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(from);
        if (t < Act.BEAM.lands) {
            float q = Mth.clamp((t - 6) / (Act.BEAM.lands - 6), 0, 1);
            s.held = q <= 0 ? 0 : (0.06f + 0.34f * q) * (q > 0.88f ? 0.6f : 1);
            s.length = 0;
            if (tick && q > 0 && q < 0.9f) for (int i = 0; i < 7; i++) {
                Vec3 o = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(1 + 1.6 * r.nextDouble());
                Voxels.loose(from.add(o), o.cross(aim).scale(-0.07), 0.035f + 0.05f * r.nextFloat(), c[r.nextInt(3)], c[0], 10, 0, from);
            }
            return;
        }
        double far = e.clear(from, aim);
        if (!k.fired) {
            k.fired = true;
            ClientFx.distanceShake(from, 26, 0.8f);
        }
        float on = t - Act.BEAM.lands, off = Disaster.POURED - t;
        if (off <= 0) {
            s.hand = null;
            return;
        }
        s.held = 0;
        s.length = (float) Math.min(far, 3 + on * 9);
        s.hits = far < Disaster.REACH - 0.1 && s.length >= far - 0.1;
        s.open = Math.min(1.2f - 0.2f * Mth.clamp(on / 3, 0, 1), 0.5f + on) * Mth.clamp(off / 5, 0, 1);
        if (!tick) return;
        for (int i = 0; i < 6; i++) {
            Vec3 out = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).cross(aim).normalize();
            Voxels.loose(from.add(aim.scale(s.length * r.nextDouble())).add(out.scale(1.0)), out.scale(0.08 + 0.1 * r.nextDouble()).add(aim.scale(0.4)), 0.05f + 0.08f * r.nextFloat(), c[r.nextInt(3)], c[2], 9 + r.nextInt(6), e.element() == Element.FIRE ? -0.006f : 0.02f, null);
        }
        if (!s.hits) return;
        Vec3 end = from.add(aim.scale(far));
        for (int i = 0; i < 7; i++) {
            Vec3 out = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(0.26).subtract(aim.scale(0.28));
            Voxels.loose(end.subtract(aim.scale(0.4)), out.add(0, 0.12, 0), 0.08f + 0.14f * r.nextFloat(), i % 3 == 0 ? 0x54504C : c[r.nextInt(3)], 0x1C1C24, 16 + r.nextInt(12), 0.045f, null);
        }
        if (Math.round(on) % 9 == 8) ClientFx.distanceShake(end, 18, 0.3f);
    }

    // ---------------------------------------------------------------- what is to be heard

    private void sounds(T e, Known k, Act act, int t, Vec3 at) {
        for (int i = Math.max(k.heard + 1, t - 3); i <= t; i++) DisasterFx.heard(e, kind, act, i, at);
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
        BbModel model = BbModels.get(kind.model);
        if (model == null) return;
        int light = LightCoordsUtil.pack(Math.max(10, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        Phasing.one(ps, c, model, s.pose, Vec3.ZERO, s.yaw, null, kind.skin, light, -1, kind.scale);
        if (s.outlineColor != 0) Phasing.one(ps, c, model, s.pose, Vec3.ZERO, s.yaw, null, kind.shape, light, s.outlineColor, kind.scale);
        if (s.wounds != null) {
            ps.pushPose();
            ps.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
            ps.scale(kind.scale, kind.scale, kind.scale);
            c.submitCustomGeometry(ps, kind.skin, (p, b) -> s.wounds.line(p, b, model, s.pose, light, WHITE, WHITE));
            ps.popPose();
        }
        if (s.hand != null) {
            Vector3f eye = s.eye.toVector3f();
            ps.pushPose();
            ps.translate(s.hand.x, s.hand.y, s.hand.z);
            VoxelBeams.Kind look = kind == Kind.JOGO ? VoxelBeams.Kind.FIRE : kind == Kind.HANAMI ? VoxelBeams.Kind.BLOOM : VoxelBeams.Kind.WATER;
            if (s.held > 0) VoxelBeams.held(c, ps, s.held, s.clock, eye, look);
            else if (s.length > 0) VoxelBeams.raw(c, ps, s.aim.toVector3f(), s.length, Disaster.WIDE, s.open, s.clock, eye, s.hits, look);
            ps.popPose();
        }
        super.submit(s, ps, c, cam);
    }
}
