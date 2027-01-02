package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.bearer.Flung;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.render.Glow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Round the hole somebody has left ({@link Flung}): plates of whatever the floor there is, broken up and standing out all round the rim; lumps of it
 * thrown out, that lie about; cracks running on from there; and its dust. A wall the same, sideways. When the hole mends, the plates
 * lie down again, the cracks close, and it was never there.
 */
public final class Craters {
    private static final int MOST = 10, LIES = 11, FOREVER = 1800;

    /** A broken plate: its far edge is where it still holds ({@code hinge}); it stands {@code tilt} up on that. */
    private record Plate(BlockPos on, MovingBlockRenderState block, Vec3 hinge, Quaternionf turned, float tilt, float wide, float thick, float across, float late) {}

    private static final class Lump {
        MovingBlockRenderState block;
        Vec3 pos, old, vel;
        float size, turn, was, spin;
        Vec3 about;
        int life;
    }

    /** One bit of a crack: {@code from} how far along it is (0..1). */
    private record Cell(Vec3 at, float half, float from) {}

    private static final class Hole {
        Vec3 n, u, v;
        BlockPos heart;
        int age, mends = -1, dark;
        final List<Plate> plates = new ArrayList<>();
        final List<Lump> lumps = new ArrayList<>();
        final List<Cell> cracks = new ArrayList<>();
    }

    private static final List<Hole> HOLES = new ArrayList<>();
    @Nullable private static ClientLevel in;

    private Craters() {}

    /** {@code out}: which way is out of it; on a floor, leaning the way they were going. */
    public static void open(ClientLevel level, Vec3 at, Vec3 out, float weight) {
        var r = level.getRandom();
        Hole h = new Hole();
        boolean floor = out.y > 0.5;
        Vec3 skid = floor ? out.multiply(1, 0, 1) : Vec3.ZERO;
        h.n = floor ? new Vec3(0, 1, 0) : Math.abs(out.x) > Math.abs(out.z) ? new Vec3(Math.signum(out.x), 0, 0) : new Vec3(0, 0, Math.signum(out.z));
        h.u = floor ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        h.v = h.n.cross(h.u);
        double wide = Flung.wide(weight), wide2 = skid.lengthSqr() > 0.01 ? wide * Flung.SKID : 0;
        Vec3 heart = floor ? at.add(0, wide * Flung.RAISED, 0) : at, heart2 = wide2 > 0 ? Flung.skids(at, skid.normalize(), weight) : heart;
        // What the floor is there; each block of it that stays is asked for a plate, or two.
        List<MovingBlockRenderState> stuff = new ArrayList<>();
        int reach = Mth.ceil(wide + wide2 * 0.8 + 1.6), color = -1;
        BlockPos mid = BlockPos.containing(floor ? at.add(0, -0.1, 0) : at);
        for (int i = -reach; i <= reach; i++) for (int j = -reach; j <= reach; j++) {
            BlockPos p = face(level, mid, h, i, j);
            if (p == null) continue;
            BlockState st = level.getBlockState(p);
            Vec3 c = Vec3.atCenterOf(p), top = c.add(h.n.scale(0.5));
            MovingBlockRenderState b = block(level, st, BlockPos.containing(top.add(h.n.scale(1.3))));
            boolean gone = c.distanceTo(heart) < wide || wide2 > 0 && c.distanceTo(heart2) < wide2;
            if (gone || color < 0) {
                // (Turf is earth underneath. And what a map shows of anything is brighter than the thing.)
                color = st.is(net.minecraft.tags.BlockTags.DIRT) || st.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) ? 0x7A5A3E : Voxels.mix(st.getMapColor(level, p).col, 0, 0.25f);
                h.heart = p;
                stuff.add(b);
            }
            if (gone || st.getRenderShape() != RenderShape.MODEL || !st.isCollisionShapeFullBlock(level, p)) continue;
            // How far it is outside of the rim; and which way that is.
            double e1 = flat(top.subtract(heart), h.n) - rim(heart, top, h.n, wide), e2 = wide2 > 0 ? flat(top.subtract(heart2), h.n) - rim(heart2, top, h.n, wide2) : 99;
            double beyond = Math.min(e1, e2);
            if (beyond > 1.7) continue;
            stuff.add(b);
            Vec3 away = top.subtract(e1 <= e2 ? heart : heart2);
            away = away.subtract(h.n.scale(away.dot(h.n)));
            if (away.lengthSqr() < 0.01) continue;
            away = away.normalize();
            boolean first = beyond < 0.85;
            if (!first && r.nextFloat() < 0.35f) continue;
            for (int k = 0; k < (first && r.nextFloat() < 0.45f ? 2 : 1); k++) {
                float yaw = (float) (r.nextGaussian() * 0.24), tilt = first ? 24 + 30 * r.nextFloat() + 5 * weight : 5 + 9 * r.nextFloat();
                Vec3 side = h.n.cross(away), a = away.scale(Mth.cos(yaw)).add(side.scale(Mth.sin(yaw))), s = h.n.cross(a);
                // (Its own x is outwards, its y out of the floor.)
                Quaternionf q = new Quaternionf().setFromNormalized(new Matrix3f(a.toVector3f(), h.n.toVector3f(), a.cross(h.n).toVector3f()));
                float across = (k == 0 ? 0.72f : 0.42f) + 0.28f * r.nextFloat();
                Vec3 hinge = top.add(a.scale(0.30 + 0.15 * r.nextDouble())).add(s.scale((k == 0 ? 0.14 : 0.4) * r.nextGaussian()));
                h.plates.add(new Plate(p, b, hinge, q, tilt * (k == 0 ? 1 : 0.7f), (first ? 0.62f : 0.72f) + 0.3f * r.nextFloat(), 0.20f + 0.16f * r.nextFloat(), across, (float) Math.max(0, beyond) * 1.6f));
            }
        }
        if (stuff.isEmpty() || h.heart == null) return;
        h.dark = Voxels.mix(color, 0x08080A, 0.80f);
        cracks(level, h, r, at, heart, wide, mid, weight);
        // (Cubes have no light of their own: in a dark hall its dust is dark.)
        color = Voxels.mix(0x050506, color, 0.35f + 0.65f * lit(level, BlockPos.containing(at.add(h.n.scale(1.2)))));
        lumps(h, r, at, out, skid, stuff, color, wide, weight);
        dust(h, r, at, color, lit(level, BlockPos.containing(at.add(h.n.scale(1.2)))), wide, weight);
        if (HOLES.size() >= MOST) HOLES.removeFirst();
        HOLES.add(h);
    }

    /** The outermost block there, {@code i} and {@code j} along the face from {@code mid}. */
    @Nullable
    private static BlockPos face(ClientLevel level, BlockPos mid, Hole h, double i, double j) {
        for (int k = 2; k >= -2; k--) {
            Vec3 c = Vec3.atCenterOf(mid).add(h.u.scale(i)).add(h.v.scale(j)).add(h.n.scale(k));
            BlockPos p = BlockPos.containing(c);
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()) continue;
            BlockPos over = BlockPos.containing(c.add(h.n));
            return level.getBlockState(over).getCollisionShape(level, over).isEmpty() ? p : null;
        }
        return null;
    }

    private static float lit(ClientLevel level, BlockPos p) {
        return Math.max(level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p), level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p)) / 15f;
    }

    private static double flat(Vec3 d, Vec3 n) {
        return d.subtract(n.scale(d.dot(n))).length();
    }

    /** How wide a hole {@code r} round {@code heart} is at the height of {@code p}. */
    private static double rim(Vec3 heart, Vec3 p, Vec3 n, double r) {
        double up = p.subtract(heart).dot(n) - 0.5;
        return Math.sqrt(Math.max(0.3, r * r - up * up));
    }

    private static MovingBlockRenderState block(ClientLevel level, BlockState st, BlockPos lit) {
        MovingBlockRenderState s = new MovingBlockRenderState();
        s.blockPos = lit;
        s.blockState = st;
        s.cardinalLighting = level.cardinalLighting();
        s.lightEngine = level.getLightEngine();
        s.biome = level.getBiome(lit);
        return s;
    }

    /** Out from the rim, each its own crooked way, getting thinner, forking; flat on whatever there is. */
    private static void cracks(ClientLevel level, Hole h, RandomSource r, Vec3 at, Vec3 heart, double wide, BlockPos mid, float weight) {
        int n = 5 + Math.round(3 * weight);
        double start = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) crack(level, h, r, at, mid, start + (i + 0.5 * r.nextDouble()) * Math.PI * 2 / n, wide * 0.6, wide + (0.9 + 1.5 * r.nextDouble()) * (0.5 + 0.6 * weight), 0.055f + 0.02f * weight, true);
    }

    private static void crack(ClientLevel level, Hole h, RandomSource r, Vec3 at, BlockPos mid, double a, double from, double to, float half, boolean forks) {
        Vec3 o = at.add(h.u.scale(Math.cos(a) * from)).add(h.v.scale(Math.sin(a) * from));
        double way = a;
        for (double d = from; d < to; d += 0.085) {
            float k = (float) ((d - from) / (to - from));
            // (Straight for a bit, and then not.)
            if (r.nextFloat() < 0.24f) way = a + (r.nextDouble() - 0.5) * 2.1;
            o = o.add(h.u.scale(Math.cos(way) * 0.085)).add(h.v.scale(Math.sin(way) * 0.085));
            Vec3 rel = o.subtract(Vec3.atCenterOf(mid));
            BlockPos p = face(level, mid, h, rel.dot(h.u), rel.dot(h.v));
            if (p == null) continue;
            Vec3 c = Vec3.atCenterOf(p);
            // On the floor's own little squares, sixteen to a block.
            double x = (Math.floor(o.dot(h.u) * 16) + 0.5) / 16, y = (Math.floor(o.dot(h.v) * 16) + 0.5) / 16;
            h.cracks.add(new Cell(h.u.scale(x).add(h.v.scale(y)).add(h.n.scale(c.dot(h.n) + 0.508 + 0.002 * r.nextDouble())), Math.max(0.03125f, half * (1 - k)), k));
            if (forks && k > 0.25 && r.nextFloat() < 0.045f) crack(level, h, r, at.add(o.subtract(at)), mid, way + (r.nextBoolean() ? 0.8 : -0.8), 0, (to - d) * 0.6, half * (1 - k) * 0.8f, false);
        }
    }

    private static void lumps(Hole h, RandomSource r, Vec3 at, Vec3 out, Vec3 skid, List<MovingBlockRenderState> stuff, int color, double wide, float weight) {
        int n = Math.round(9 + 11 * weight);
        for (int i = 0; i < n; i++) {
            Lump l = new Lump();
            l.block = stuff.get(r.nextInt(stuff.size()));
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 d = h.u.scale(Math.cos(a)).add(h.v.scale(Math.sin(a)));
            l.pos = l.old = at.add(d.scale(wide * (0.3 + 0.5 * r.nextDouble()))).add(h.n.scale(0.35));
            // (More of it goes on the way they were going.)
            l.vel = d.scale(0.05 + 0.13 * r.nextDouble()).add(h.n.scale(0.14 + (0.16 + 0.10 * weight) * r.nextDouble())).add(skid.scale(0.22 * r.nextDouble()));
            l.size = 0.10f + (0.12f + 0.10f * weight) * r.nextFloat() * r.nextFloat() + 0.05f;
            l.spin = (r.nextBoolean() ? 1 : -1) * (0.25f + 0.4f * r.nextFloat());
            l.about = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            l.turn = l.was = r.nextFloat() * 6;
            l.life = 70 + r.nextInt(80);
            h.lumps.add(l);
        }
        Vec3 side = skid.lengthSqr() > 0.01 ? skid : out;
        for (int i = 0; i < n; i++) Voxels.chip(at.add(h.n.scale(0.2)), h.n.scale(0.12 + 0.24 * r.nextDouble()).add(h.u.scale(0.12 * r.nextGaussian())).add(h.v.scale(0.12 * r.nextGaussian())).add(side.scale(0.1 * r.nextDouble())),
                0.04f + 0.05f * r.nextFloat(), Voxels.mix(h.dark, color, 0.45f + 0.5f * r.nextFloat()), 40 + r.nextInt(40));
    }

    /** Low, and outwards, and slower and slower. */
    private static void dust(Hole h, RandomSource r, Vec3 at, int color, float lit, double wide, float weight) {
        int n = Math.round(26 + 26 * weight);
        for (int i = 0; i < n; i++) {
            double a = (i + r.nextDouble()) * Math.PI * 2 / n;
            Vec3 d = h.u.scale(Math.cos(a)).add(h.v.scale(Math.sin(a)));
            int pale = Voxels.mix(color, 0xB8B4AC, (0.08f + 0.22f * r.nextFloat()) * lit);
            boolean up = i % 4 == 0;
            Voxels.loose(at.add(d.scale(wide * (up ? 0.4 : 0.8))).add(h.n.scale(0.1 + 0.25 * r.nextDouble())), d.scale(up ? 0.03 : 0.07 + 0.08 * weight * r.nextDouble()).add(h.n.scale(up ? 0.07 + 0.07 * r.nextDouble() : 0.012)),
                    0.12f + 0.20f * r.nextFloat(), pale, Voxels.mix(pale, color, 0.5f), 14 + r.nextInt(16), 0, null);
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.level != in) {
            HOLES.clear();
            in = mc.level;
        }
        if (in == null || mc.isPaused()) return;
        HOLES.removeIf(h -> {
            h.age++;
            // (Whatever went after all has nothing to hold on to.)
            if (h.age == 5 || h.age == 9) {
                h.plates.removeIf(p -> in.getBlockState(p.on).isAir());
                h.cracks.removeIf(c -> in.getBlockState(BlockPos.containing(c.at.subtract(h.n.scale(0.3)))).isAir());
            }
            if (h.mends < 0 && h.age > 50 && (h.age > FOREVER || !in.getBlockState(h.heart).isAir())) h.mends = h.age;
            for (Lump l : h.lumps) fall(in, l);
            h.lumps.removeIf(l -> --l.life <= 0);
            return h.mends >= 0 && h.age > h.mends + LIES && h.lumps.isEmpty();
        });
    }

    private static void fall(ClientLevel level, Lump l) {
        l.old = l.pos;
        l.was = l.turn;
        Vec3 next = l.pos.add(l.vel);
        if (solid(level, next.add(0, -l.size * 0.45, 0))) {
            if (Math.abs(l.vel.y) < 0.09 && !solid(level, l.pos)) {
                l.vel = Vec3.ZERO;
                l.spin = 0;
                return;
            }
            l.vel = solid(level, new Vec3(l.pos.x, next.y - l.size * 0.45, l.pos.z)) ? new Vec3(l.vel.x * 0.55, -l.vel.y * 0.34, l.vel.z * 0.55) : new Vec3(-l.vel.x * 0.3, l.vel.y, -l.vel.z * 0.3);
            l.spin *= 0.5f;
        } else l.pos = next;
        l.vel = l.vel.scale(0.985).add(0, -0.045, 0);
        l.turn += l.spin;
    }

    private static boolean solid(ClientLevel level, Vec3 p) {
        BlockPos b = BlockPos.containing(p);
        var s = level.getBlockState(b).getCollisionShape(level, b);
        return !s.isEmpty() && p.y - b.getY() < s.max(net.minecraft.core.Direction.Axis.Y);
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        for (Hole h : HOLES) {
            if (Vec3.atCenterOf(h.heart).distanceToSqr(cam) > 72 * 72) continue;
            float t = h.age + partial, down = h.mends < 0 ? 0 : Mth.clamp((t - h.mends) / LIES, 0, 1);
            down = down * down * (3 - 2 * down);
            if (down < 1) {
                for (Plate p : h.plates) {
                    float k = Mth.clamp((t - p.late) / 4, 0, 1);
                    // (Nothing stands right in front of anybody's eye.)
                    float near = (float) Mth.clamp((p.hinge.distanceTo(cam) - 0.7) / 0.8, 0, 1);
                    if (k <= 0 || near <= 0.02f) continue;
                    // (Up, a little too far, and back.)
                    float up = 1 + 2.2f * (k - 1) * (k - 1) * (k - 1) + 1.2f * (k - 1) * (k - 1);
                    ps.pushPose();
                    ps.translate(p.hinge.x - cam.x, p.hinge.y - cam.y, p.hinge.z - cam.z);
                    ps.rotate(p.turned);
                    ps.translate(0, -p.thick * 1.02f * down, 0);
                    ps.rotate(com.mojang.math.Axis.ZP.rotationDegrees(-p.tilt * up * (1 - down)));
                    ps.scale(p.wide * near, p.thick * near, p.across * near);
                    ps.translate(-1, -0.45f, -0.5f);
                    c.submitMovingBlock(ps, p.block, 0);
                    ps.popPose();
                }
                float open = 1 - down, along = Mth.clamp(t / 6, 0, 1);
                if (!h.cracks.isEmpty()) {
                    ps.pushPose();
                    c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
                        for (Cell x : h.cracks) {
                            if (x.from > along) continue;
                            float s = x.half * open;
                            Vec3 m = x.at.subtract(cam), a = h.u.scale(s), b = h.v.scale(s);
                            Vec3[] q = {m.add(a).add(b), m.subtract(a).add(b), m.subtract(a).subtract(b), m.add(a).subtract(b)};
                            for (int i = 0; i < 8; i++) {
                                Vec3 w = q[i < 4 ? i : 7 - i];
                                buf.addVertex(pose, (float) w.x, (float) w.y, (float) w.z).setColor(0xFF000000 | h.dark);
                            }
                        }
                    });
                    ps.popPose();
                }
            }
            for (Lump l : h.lumps) {
                Vec3 p = l.old.lerp(l.pos, partial);
                float s = l.size * Math.min(1, (l.life - partial) / 10) * (float) Mth.clamp((p.distanceTo(cam) - 0.5) / 0.9, 0, 1);
                if (s < 0.01f) continue;
                ps.pushPose();
                ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
                ps.rotate(new Quaternionf().rotationAxis(Mth.lerp(partial, l.was, l.turn), l.about.toVector3f()));
                ps.scale(s, s * 0.8f, s);
                ps.translate(-0.5f, -0.5f, -0.5f);
                c.submitMovingBlock(ps, l.block, 0);
                ps.popPose();
            }
        }
    }
}
