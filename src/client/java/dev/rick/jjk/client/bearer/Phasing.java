package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.bearer.Route;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.Gathers;
import dev.rick.jjk.client.render.Glow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Going somewhere too fast to be seen going: it is there, and then it is here. For an instant it is as long as the way between the two,
 * and then it snaps together. What it left behind stands there a moment longer and comes apart.
 */
public final class Phasing {
    /** How long it is nowhere, and then how long it takes to be all there (ticks). */
    private static final float NOWHERE = 1.4f, GATHERS = 3.6f, LINGERS = 11, TEARS = 5, ARRIVES = 1.1f, LEAVES = 0.5f, SNAPS = 4.2f;

    /** Where it was: still to be seen for a moment. */
    private record Ghost(BbModel.Posing pose, Vec3 at, float yaw, Vec3 way, float from, int seed) {}

    /** The whole of it, drawn out from where it was to where it is. */
    private record Pulled(BbModel.Posing pose, float yaw, Path path, float from, int seed) {}

    /** And how far that has got: its front, its back. */
    private record Drawn(Pulled it, Vec3 off, Smear.Look look) {}

    /** One of those, as it is now. */
    private record Seen(BbModel.Posing pose, Vec3 off, float yaw, Phase.Look look, int color) {}

    /** How it is broken up, if it is; whether it is there at all; and what there is of it elsewhere. */
    public record Now(Phase.@Nullable Look look, boolean there, List<Seen> ghosts, List<Bar> torn, @Nullable Drawn smear) {
        public static final Now WHOLE = new Now(null, true, List.of(), List.of(), null);
    }

    /** How large it is, for a Finger Bearer; what its threads are coloured; and the air it goes through. */
    private final float big;
    private final int[] tints;
    private final int air, airTo;
    private final boolean red;

    public Phasing() {
        this(1, new int[] {0xFFFFFF, 0xE6EEE8, 0xC8D6DA, 0x18224A, 0xFFFFFF, 0x0C1230}, 0xFFFFFF, 0x6A7CA4, true);
    }

    /** Somebody else's: {@code scale} as in {@link #one}. */
    public Phasing(float scale, int[] tints, int air, int airTo) {
        this(scale / Alive.SCALE, tints, air, airTo, false);
    }

    private Phasing(float big, int[] tints, int air, int airTo, boolean red) {
        this.big = big;
        this.tints = tints;
        this.air = air;
        this.airTo = airTo;
        this.red = red;
    }

    /** So much of the way it went, the last time; null if nobody saw one. */
    public @Nullable Vec3 along(double q) {
        return smear == null ? null : smear.path.at(q);
    }

    private final List<Ghost> ghosts = new ArrayList<>();
    private final List<Tear> tears = new ArrayList<>();
    private Vec3 way = new Vec3(0, 0, 1);
    private float came = -99;
    @Nullable private Pulled smear;

    /** Which way it went, the last time. */
    public Vec3 way() {
        return way;
    }

    public boolean over() {
        return ghosts.isEmpty();
    }

    /** It was there, looking like that, and is here. {@code others}: whatever stands about that it would have had to go round. */
    public void went(Level level, BbModel.Posing pose, Vec3 from, Vec3 to, float yaw, List<AABB> others, float now, int seed) {
        List<Vec3> route = Route.find(level, others, from, to);
        // (No way there that anybody could believe in: then nothing is seen of one.)
        Path path = new Path(route == null ? List.of(from, to) : route);
        Vec3 off = path.way(0);
        way = path.way(1);
        came = now;
        ghosts.add(new Ghost(pose, from, yaw, off, now, seed * 17));
        smear = route == null ? null : new Pulled(pose, yaw, path, now, seed);
        Vec3 side = Path.side(off);
        Random r = new Random(seed * 31L + 5);
        // A few loose threads of it beside that.
        for (int i = 0; i < (red ? 12 : 18) && route != null; i++) {
            double x = 0.34 * big * r.nextGaussian(), y = 0.12 + 2.2 * big * r.nextDouble();
            // (Thin ones a long way out; and its hands, which are red.)
            boolean hand = red && i % 6 == 0;
            if (hand) {
                x = (i % 2 == 0 ? 0.55 : -0.55) + 0.06 * r.nextGaussian();
                y = 1.0 + 0.12 * r.nextGaussian();
            }
            float thick = (hand ? 0.035f : 0.012f + 0.045f * r.nextFloat() * r.nextFloat()), late = 0.9f * r.nextFloat(), size = 0.35f + 0.5f * r.nextFloat();
            tears.add(new Tear(path, x, y, thick, size, late, hand ? 0xB01020 : tints[i % tints.length], now));
        }
        // The air shuts behind it with a crack: a ring of it thrown out, and the rest dragged along after.
        Vec3 mid = from.add(0, 1.2 * big, 0);
        for (int i = 0; i < 40; i++) {
            double a = Math.PI * 2 * i / 40;
            Vec3 out = side.scale(Math.cos(a)).add(0, Math.sin(a), 0);
            Voxels.loose(mid.add(out.scale(0.35)), out.scale(0.34 + 0.10 * r.nextDouble()).add(off.scale(0.12)), 0.05f + 0.05f * r.nextFloat(), air, airTo, 5 + r.nextInt(3), 0, null);
        }
        for (int i = 0; i < 26 && route != null; i++) {
            double q = r.nextDouble() * r.nextDouble();
            Vec3 go = path.way(q);
            Voxels.loose(path.at(q).add(Path.side(go).scale(0.3 * r.nextGaussian())).add(0, 0.1 + 2 * big * r.nextDouble(), 0), go.scale(0.3 + 0.5 * r.nextDouble()), 0.03f + 0.05f * r.nextFloat(), red ? i % 3 == 0 ? 0x18224A : 0xE6EEF0 : tints[i % tints.length], red ? 0x24304E : airTo, 5 + r.nextInt(5), 0, null);
        }
        side = Path.side(way);
        // And all of that stops dead where it does: the floor gets it, flat out to every side, and most of it straight on.
        for (int i = 0; i < 54; i++) {
            double a = Math.PI * 2 * i / 54;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            double on = Math.max(0, d.dot(way));
            Voxels.loose(to.add(d.scale(0.4)).add(0, 0.07, 0), d.scale(0.30 + 0.34 * on + 0.06 * r.nextDouble()).add(0, 0.02 + 0.07 * r.nextDouble(), 0), 0.06f + 0.07f * r.nextFloat(), i % 3 == 0 ? 0xE4E8EA : 0x8A8A90, 0x3A3A42, 8 + r.nextInt(6), 0.012f, null, 1);
        }
        for (int i = 0; i < 16; i++) {
            Voxels.loose(to.add(way.scale(0.3)).add(side.scale(0.5 * r.nextGaussian())).add(0, 0.1, 0), way.scale(0.15 + 0.3 * r.nextDouble()).add(side.scale(0.08 * r.nextGaussian())).add(0, 0.16 + 0.16 * r.nextDouble(), 0), 0.06f + 0.09f * r.nextFloat(), 0x6E6E76, 0x3A3A42, 16 + r.nextInt(10), 0.045f, null, 1);
        }
        ClientFx.distanceShake(to, 11, 0.5f);
    }

    /** One line of it, all along where it went: there nearly at once, and then its end catches up with its front. */
    private record Tear(Path path, double x, double y, float thick, float size, float late, int color, float at) {
        Vec3 along(double q) {
            return path.at(q).add(Path.side(path.way(q)).scale(x)).add(0, y, 0);
        }
    }

    /** A piece of one, from where it stands now: flat-sided, and pointed along the way. */
    private record Bar(Vec3 a, Vec3 b, float thick, int color) {}

    private List<Bar> torn(Vec3 at, float now) {
        if (tears.isEmpty()) return List.of();
        tears.removeIf(t -> now - t.at > TEARS || now < t.at - 5);
        Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
        List<Bar> out = new ArrayList<>();
        for (Tear t : tears) {
            float age = now - t.at - t.late * 0.6f;
            if (age < 0) continue;
            double head = Math.min(1, age / 1.3), tail = Mth.clamp((age - 0.5 - t.late) / 3.2, 0, 1);
            tail = Math.max(tail * tail * (3 - 2 * tail), head - t.size * 1.6);
            if (head - tail < 0.02) continue;
            int n = 14;
            for (int i = 0; i < n; i++) {
                double p = Mth.lerp(i / (double) n, tail, head), q = Mth.lerp((i + 1) / (double) n, tail, head);
                Vec3 a = t.along(p), b = t.along(q);
                // (Right past an eye it is nothing: it must never be a wall.)
                double close = Math.min(a.distanceTo(eye), b.distanceTo(eye));
                float thick = t.thick * Mth.clamp((float) (close - 0.7) / 1.6f, 0, 1) * (0.35f + 0.65f * (i + 1) / n) * Mth.clamp((TEARS - age) / 1.5f, 0, 1);
                if (thick > 0.002f) out.add(new Bar(a.subtract(at), b.subtract(at), thick, t.color));
            }
        }
        return out;
    }

    private static void bars(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buf, List<Bar> bars) {
        for (Bar r : bars) {
            Vec3 d = r.b.subtract(r.a).normalize(), u = d.cross(Math.abs(d.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = d.cross(u);
            Vec3[] c = {u.add(v).scale(r.thick), v.subtract(u).scale(r.thick), u.add(v).scale(-r.thick), u.subtract(v).scale(r.thick)};
            for (int i = 0; i < 4; i++) {
                Vec3 m = c[i], n = c[(i + 1) % 4];
                float lit = i == 0 ? 0.86f : i == 1 ? 1 : i == 2 ? 0.8f : 0.66f;
                int col = 0xFF000000 | (int) ((r.color >> 16 & 255) * lit) << 16 | (int) ((r.color >> 8 & 255) * lit) << 8 | (int) ((r.color & 255) * lit);
                // (Both ways round, so that it is there from every side.)
                for (Vec3[] q : new Vec3[][] {{r.a.add(m), r.b.add(m), r.b.add(n), r.a.add(n)}, {r.a.add(n), r.b.add(n), r.b.add(m), r.a.add(m)}})
                    for (Vec3 p : q) buf.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(col);
            }
        }
    }

    /** What there is to see of it, standing {@code at}; {@code going}: 0 it is staying, 1 it is about to be gone. */
    public Now now(Vec3 at, float now, float going) {
        Phase.Look look = null;
        float t = now - came;
        int flick = Mth.floor(now * 1.5f);
        if (t >= 0 && t < NOWHERE + GATHERS) {
            // Its slices come in from the way it came, and are one thing again.
            float q = Mth.clamp((t - NOWHERE) / GATHERS, 0, 1), left = (1 - q) * (1 - q);
            look = new Phase.Look(way, 0.75f * left, 0.9f * left, 0.75f * left, 5);
        } else if (going > 0) {
            float q = Math.min(1, going);
            look = new Phase.Look(way, (0.02f + 0.10f * q) * (Phase.hash(flick, 1) > 0.35f ? 1 : 0), 0, 0.12f * q * Phase.hash(flick, 2), flick);
        }
        ghosts.removeIf(g -> now - g.from > LINGERS || now < g.from - 5);
        List<Seen> seen = new ArrayList<>();
        for (Ghost g : ghosts) {
            float q = (now - g.from) / LINGERS;
            if (q < 0) continue;
            // (You would think what it left was still it; and then that comes apart too.)
            float e = Mth.clamp((q - 0.22f) / 0.78f, 0, 1);
            seen.add(new Seen(g.pose, g.at.subtract(at), g.yaw, new Phase.Look(g.way, 0.03f + 0.55f * e * e, 0.35f * e, 0.95f * e, g.seed), Math.round(235 * (1 - 0.6f * e)) << 24 | 0xFFFFFF));
        }
        Drawn drawn = null;
        if (smear != null && t >= 0 && t < SNAPS) {
            // Its front is there at once; its back holds on, and then is let go of.
            float front = Math.min(1, t / ARRIVES), k = Mth.clamp((t - LEAVES) / (SNAPS - LEAVES), 0, 1);
            drawn = new Drawn(smear, smear.path.from().subtract(at), new Smear.Look(smear.path, 1 - (1 - front) * (1 - front), k * k * (2 - k), smear.seed, big));
        }
        return new Now(look, t < 0 || t >= NOWHERE, seen, torn(at, now), drawn);
    }

    /** All of that, with {@code ps} where it stands and not turned. */
    public static void draw(PoseStack ps, SubmitNodeCollector c, BbModel model, BbModel.Posing pose, float yaw, Now now, RenderType skin, RenderType thin, int light) {
        if (now.there) one(ps, c, model, pose, Vec3.ZERO, yaw, now.look, skin, light, -1);
        rest(ps, c, model, now, skin, thin, light, Alive.SCALE);
    }

    /** What there is of it besides where it stands. */
    public static void rest(PoseStack ps, SubmitNodeCollector c, BbModel model, Now now, RenderType skin, RenderType thin, int light, float scale) {
        for (Seen g : now.ghosts) one(ps, c, model, g.pose, g.off, g.yaw, g.look, thin, light, g.color, scale);
        if (now.smear != null) smeared(ps, c, model, now.smear, skin, light);
        if (!now.torn.isEmpty()) c.submitCustomGeometry(ps, Glow.SOLID, (p, b) -> bars(p, b, now.torn));
    }

    /** Only what there is of it that is solid, all one colour. */
    public static void shape(PoseStack ps, SubmitNodeCollector c, BbModel model, BbModel.Posing pose, float yaw, Now now, RenderType flat, int color) {
        if (now.there) one(ps, c, model, pose, Vec3.ZERO, yaw, now.look, flat, 0xF000F0, color);
        if (now.smear != null) smeared(ps, c, model, now.smear, flat, 0xF000F0);
    }

    private static void smeared(PoseStack ps, SubmitNodeCollector c, BbModel model, Drawn d, RenderType type, int light) {
        Matrix4f here = new Matrix4f(ps.last().pose());
        Vec3 stands = d.it.path.from().subtract(d.off);
        ps.pushPose();
        ps.translate(d.off.x, d.off.y, d.off.z);
        ps.rotate(Axis.YP.rotationDegrees(180 - d.it.yaw));
        ps.scale(Alive.SCALE * d.look.big(), Alive.SCALE * d.look.big(), Alive.SCALE * d.look.big());
        c.submitCustomGeometry(ps, type, (p, b) -> model.render(p, new Smear(b, here, stands, d.look), d.it.pose, light, -1, OverlayTexture.NO_OVERLAY, true));
        ps.popPose();
    }

    private static void one(PoseStack ps, SubmitNodeCollector c, BbModel model, BbModel.Posing pose, Vec3 off, float yaw, Phase.@Nullable Look look, RenderType type, int light, int color) {
        one(ps, c, model, pose, off, yaw, look, type, light, color, Alive.SCALE);
    }

    /** It isn't all there yet ({@link Gathers}). */
    static void gathers(PoseStack ps, SubmitNodeCollector c, BbModel model, BbModel.Posing pose, float yaw, Gathers.Look look, RenderType type, int light) {
        Matrix4f here = new Matrix4f(ps.last().pose());
        ps.pushPose();
        ps.rotate(Axis.YP.rotationDegrees(180 - yaw));
        ps.scale(Alive.SCALE, Alive.SCALE, Alive.SCALE);
        c.submitCustomGeometry(ps, type, (p, b) -> model.render(p, new Gathers(b, here, look), pose, light, -1, OverlayTexture.NO_OVERLAY, true));
        ps.popPose();
    }

    /** One of those, as large as that. */
    public static void one(PoseStack ps, SubmitNodeCollector c, BbModel model, BbModel.Posing pose, Vec3 off, float yaw, Phase.@Nullable Look look, RenderType type, int light, int color, float scale) {
        ps.pushPose();
        ps.translate(off.x, off.y, off.z);
        Matrix4f here = new Matrix4f(ps.last().pose());
        ps.rotate(Axis.YP.rotationDegrees(180 - yaw));
        ps.scale(scale, scale, scale);
        // (Its light and shade are drawn on it: the game's own on top only muddies them.)
        c.submitCustomGeometry(ps, type, (p, b) -> model.render(p, look == null ? b : new Phase(b, here, look), pose, light, color, OverlayTexture.NO_OVERLAY, true));
        ps.popPose();
    }
}
