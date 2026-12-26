package dev.rick.jjk.client.firstdeath;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.render.FlungBlocks;
import dev.rick.jjk.firstdeath.FirstDeathPayload;
import dev.rick.jjk.firstdeath.Staging;
import dev.rick.jjk.firstdeath.Thought;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The world giving way in Gojo's scene, drawn: the wall bending into a bowl round the body pressed into it (the server has
 * taken those blocks out; these are the same ones, moved), and in the open the ground it ploughs up behind itself. When it
 * all goes, they fly like any block thrown out of the ground.
 */
public final class Scenery {
    private record Cell(BlockState state, BlockPos pos, Vec3 off, float tilt, Vector3f axis, float delay) {}

    private static final class Set {
        FirstDeathPayload p;
        final List<Cell> wall = new ArrayList<>(), heap = new ArrayList<>(), lift = new ArrayList<>();
        boolean gone;
    }

    private static final Map<Integer, Set> SETS = new HashMap<>();
    private static final RandomSource RNG = RandomSource.create();

    private Scenery() {}

    static void clear() {
        SETS.clear();
    }

    static void end(int hero) {
        SETS.remove(hero);
    }

    /** Remembers the wall as it stands, before any of it moves. */
    static void begin(ClientLevel level, FirstDeathPayload p) {
        Staging s = p.staging();
        if (s.thought() == Thought.RYU) {
            gather(level, p, s);
            return;
        }
        if (s.thought() != Thought.GOJO) return;
        Set set = new Set();
        set.p = p;
        for (BlockPos b : s.patch()) {
            BlockState st = level.getBlockState(b);
            if (st.getRenderShape() == RenderShape.MODEL && st.isCollisionShapeFullBlock(level, b)) set.wall.add(new Cell(st, b, Vec3.ZERO, 0, null, 0));
        }
        if (s.surface() == Staging.HEAP) {
            BlockPos under = BlockPos.containing(s.hero().add(s.dir().scale(3)).add(0, s.rise(3) - 0.5, 0));
            BlockState top = level.getBlockState(under), deep = level.getBlockState(under.below());
            if (deep.isAir() || deep.getRenderShape() != RenderShape.MODEL) deep = top;
            RandomSource r = RandomSource.create(under.asLong());
            Vec3 side = new Vec3(-s.dir().z, 0, s.dir().x);
            for (int layer = 0; layer < 3; layer++) for (int row = 0; row < 3; row++) for (int i = -2; i <= 2; i++) {
                double wide = 2.6 - layer * 0.75 - Math.abs(row - 1) * 0.35;
                if (Math.abs(i) * 0.8 > wide * 0.8 || layer > 0 && row == 0 && Math.abs(i) > 1) continue;
                Vec3 off = s.dir().scale(0.5 + row * 0.72 + layer * 0.12 + r.nextGaussian() * 0.06).add(side.scale(i * 0.78 + r.nextGaussian() * 0.08))
                        .add(0, layer * 0.62 - Math.abs(i) * 0.16 - row * 0.12 + r.nextGaussian() * 0.05, 0);
                Vector3f axis = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian() * 0.5f, (float) r.nextGaussian()).normalize();
                set.heap.add(new Cell(layer == 0 && r.nextFloat() < 0.5f ? deep : r.nextFloat() < 0.45f ? top : deep, null, off, 0.25f + 0.6f * r.nextFloat(), axis,
                        layer * 0.28f + r.nextFloat() * 0.15f));
            }
        }
        SETS.put(p.hero(), set);
    }

    /** Ryu: pieces of the ground round him that come loose while he gathers himself. */
    private static void gather(ClientLevel level, FirstDeathPayload p, Staging s) {
        Set set = new Set();
        set.p = p;
        RandomSource r = RandomSource.create(p.hero() * 31L + 7);
        for (int i = 0; i < 34; i++) {
            double a = Math.PI * 2 * (i * 0.618 % 1), far = 1.5 + 3.2 * r.nextDouble();
            Vec3 at = s.hero().add(Math.cos(a) * far, 0, Math.sin(a) * far);
            // (Not between the two of them: that is where to look.)
            Vec3 off = at.subtract(s.hero());
            double along = off.dot(s.dir());
            if (along > 0.4 && off.subtract(s.dir().scale(along)).length() < 1.1) continue;
            BlockPos b = BlockPos.containing(at.add(0, 0.3, 0));
            int down = 0;
            while (down++ < 3 && level.getBlockState(b).getCollisionShape(level, b).isEmpty()) b = b.below();
            BlockState st = level.getBlockState(b);
            if (st.getRenderShape() != RenderShape.MODEL || !st.isCollisionShapeFullBlock(level, b)) continue;
            Vector3f axis = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian() * 0.5f, (float) r.nextGaussian()).normalize();
            set.lift.add(new Cell(st, b, new Vec3(at.x, b.getY() + 1, at.z), 0.3f + 1.3f * r.nextFloat(), axis, 16 + 18 * r.nextFloat()));
        }
        SETS.put(p.hero(), set);
    }

    private static float sizeOf(Cell c) {
        return 0.14f + 0.26f * ((c.pos.hashCode() * 31 + (int) (c.tilt * 977) & 255) / 255f);
    }

    /** Where a loose piece hangs at {@code t}: up out of the ground, slower and slower, then drawn a little tighter in the last quiet. */
    private static Vec3 hang(Staging s, Cell c, float t) {
        float k = Mth.clamp((t - c.delay) / 26f, 0, 1);
        k = 1 - (1 - k) * (1 - k);
        return c.off.add(0, -0.25 + k * (0.55 + c.tilt * 1.15) + 0.03 * Mth.sin(t * 0.2f + c.delay), 0);
    }

    /** Ryu's: thrown off the moment it fires, and the ground it leaves glowing after. */
    private static void burn(ClientLevel level, Set set, Staging s, int t) {
        if (t > 16 && t < Staging.FIRE && t % 2 == 0) {
            for (Cell c : set.lift) if (t > c.delay && t < c.delay + 6) {
                Vec3 at = hang(s, c, t);
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, c.state), at.x, at.y - 0.1, at.z, 0, 0, 0);
            }
        }
        if (t >= Staging.FIRE && !set.gone) {
            set.gone = true;
            for (Cell c : set.lift) {
                Vec3 at = hang(s, c, t), out = at.subtract(s.hero()).multiply(1, 0, 1).normalize();
                for (int i = 0; i < ClientFx.q(5); i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, c.state), at.x, at.y, at.z, out.x * 0.35, 0.12, out.z * 0.35);
            }
        }
        if (t < Staging.FIRE + 30 || t > Staging.COMB + 26) return;
        float fade = 1 - Mth.clamp((t - Staging.FIRE - 34) / 50f, 0, 1);
        Vec3 side = new Vec3(-s.dir().z, 0, s.dir().x);
        long now = level.getGameTime();
        for (int i = 0; i < ClientFx.q(12); i++) {
            double far = 2.5 + 30 * RNG.nextDouble() * RNG.nextDouble();
            Vec3 at = ground(level, s.hero().add(s.dir().scale(far)).add(side.scale(RNG.nextGaussian() * 1.3)).add(0, 1.2, 0));
            // Still white with it in the middle, going to embers.
            float hot = Mth.clamp(fade * 1.3f - 0.5f * RNG.nextFloat(), 0, 1);
            float[] c = {Mth.lerp(hot, 1f, 0.45f), Mth.lerp(hot, 0.42f, 0.8f), Mth.lerp(hot, 0.12f, 1f)};
            ClientFx.add(level, at.add(0, 0.1, 0), new Vec3(RNG.nextGaussian() * 0.01, 0.03 + 0.05 * RNG.nextDouble(), RNG.nextGaussian() * 0.01),
                    dev.rick.jjk.client.particle.EnergyParticle.Sprite.GLOW, c, 0.55f + 0.4f * fade, 0.1f + 0.1f * RNG.nextFloat(), 0.02f, 22 + RNG.nextInt(16));
            if (i % 3 == 0) dev.rick.jjk.client.render.Flashes.flash(at.add(0, 0.05, 0), 0.7f + 0.6f * fade, 0.35f, c, 0.32f * fade + 0.1f, 16, now);
            if (i % 4 == 0) ClientFx.add(level, at.add(0, 0.2, 0), new Vec3(0, 0.05, 0), dev.rick.jjk.client.particle.EnergyParticle.Sprite.SMOKE,
                    new float[] {0.45f, 0.5f, 0.58f}, 0.25f, 0.3f, 1.1f, 30);
        }
    }

    private static Vec3 ground(ClientLevel level, Vec3 from) {
        BlockPos b = BlockPos.containing(from);
        for (int i = 0; i < 7 && level.getBlockState(b).getCollisionShape(level, b).isEmpty(); i++) b = b.below();
        return new Vec3(from.x, b.getY() + 1, from.z);
    }

    /** Chips and dust off whatever it is against, with every press; and the end of it. */
    static void tick(ClientLevel level, FirstDeathPayload p, int t) {
        Set set = SETS.get(p.hero());
        if (set == null) return;
        Staging s = p.staging();
        if (s.thought() == Thought.RYU) {
            burn(level, set, s, t);
            return;
        }
        for (int i = 0; i < 3; i++) if (t == s.press(i) && (i < 2 || s.spared())) chips(level, set, s, 1 + i, t);
        if (t == s.contact()) chips(level, set, s, 1, t);
        if (t > s.contact() && t < s.crush() && t % 3 == 0) dust(level, set, s, t);
        if (t < s.crush() || set.gone || s.spared()) return;
        set.gone = true;
        Vec3 mid = s.foe(s.crush()).add(0, s.height() / 2, 0);
        for (Cell c : set.wall) if (level.getBlockState(c.pos).isAir()) fly(level, c.state, Vec3.atCenterOf(c.pos), mid, s, 0.55f);
        for (Cell c : set.heap) fly(level, c.state, s.foe(s.crush()).add(c.off), mid, s, 1);
    }

    private static void fly(ClientLevel level, BlockState st, Vec3 at, Vec3 mid, Staging s, float share) {
        for (int i = 0; i < ClientFx.q(5); i++) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, st), at.x + RNG.nextGaussian() * 0.3, at.y + RNG.nextGaussian() * 0.3, at.z + RNG.nextGaussian() * 0.3,
                    RNG.nextGaussian() * 0.15, 0.1 + RNG.nextDouble() * 0.2, RNG.nextGaussian() * 0.15);
        }
        if (RNG.nextFloat() > share) return;
        Vec3 out = at.subtract(mid);
        out = out.lengthSqr() < 0.01 ? Vec3.ZERO : out.normalize();
        FlungBlocks.add(level, st, at, out.scale(0.16 + 0.2 * RNG.nextDouble()).add(s.dir().scale(0.12 + 0.3 * RNG.nextDouble())).add(0, 0.18 + 0.25 * RNG.nextDouble(), 0));
    }

    private static BlockState of(ClientLevel level, Set set, Staging s) {
        if (!set.wall.isEmpty()) return set.wall.get(RNG.nextInt(set.wall.size())).state;
        if (!set.heap.isEmpty()) return set.heap.get(RNG.nextInt(set.heap.size())).state;
        return level.getBlockState(BlockPos.containing(s.foe(s.contact()).add(0, -0.5, 0)));
    }

    private static void chips(ClientLevel level, Set set, Staging s, int hard, float t) {
        Vec3 mid = s.foe(t).add(0, s.height() / 2, 0), side = new Vec3(-s.dir().z, 0, s.dir().x);
        for (int i = 0; i < ClientFx.q(26 * hard); i++) {
            BlockState st = of(level, set, s);
            if (st.isAir()) return;
            // Out from its edges, and back toward him.
            double a = RNG.nextDouble() * Math.PI * 2, cx = Math.cos(a), cy = Math.sin(a);
            Vec3 at = mid.add(side.scale(cx * (s.width() * 0.6 + 0.2))).add(0, cy * (s.height() * 0.55 + 0.1), 0);
            Vec3 v = side.scale(cx * 0.12 * hard).add(0, 0.08 + Math.max(0, cy) * 0.12, 0).subtract(s.dir().scale(0.05 + 0.1 * RNG.nextDouble() * hard));
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, st), at.x, at.y, at.z, v.x, v.y, v.z);
        }
    }

    private static void dust(ClientLevel level, Set set, Staging s, float t) {
        Vec3 mid = s.foe(t).add(0, s.height() / 2, 0), side = new Vec3(-s.dir().z, 0, s.dir().x);
        BlockState st = of(level, set, s);
        if (st.isAir()) return;
        for (int i = 0; i < ClientFx.q(3); i++) {
            Vec3 at = mid.add(side.scale((RNG.nextDouble() - 0.5) * (s.width() + 1.6))).add(0, (RNG.nextDouble() - 0.2) * s.height(), 0);
            int rgb = st.getMapColor(level, BlockPos.containing(at)).col;
            float[] c = {(rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f};
            ClientFx.add(level, at.subtract(s.dir().scale(0.15)), new Vec3(RNG.nextGaussian() * 0.01, -0.015, RNG.nextGaussian() * 0.01).subtract(s.dir().scale(0.02)),
                    dev.rick.jjk.client.particle.EnergyParticle.Sprite.SMOKE, c, 0.3f, 0.12f, 0.5f, 16);
        }
    }

    /** Its feet carving the ground as it is pushed back over it. */
    public static void grind(ClientLevel level, Vec3 feet, Vec3 dir) {
        BlockState st = level.getBlockState(BlockPos.containing(feet.add(0, -0.4, 0)));
        if (st.isAir()) return;
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        for (int foot = -1; foot <= 1; foot += 2) for (int i = 0; i < ClientFx.q(4); i++) {
            Vec3 at = feet.add(side.scale(foot * 0.16)).add(dir.scale(RNG.nextDouble() * 0.25));
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, st), at.x, at.y + 0.05, at.z, dir.x * 0.08 + side.x * foot * 0.09 * RNG.nextDouble(), 0.1 + 0.12 * RNG.nextDouble(),
                    dir.z * 0.08 + side.z * foot * 0.09 * RNG.nextDouble());
        }
    }

    // ---------------------------------------------------------------- drawing

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || SETS.isEmpty()) return;
        for (Set set : SETS.values()) {
            if (set.gone) continue;
            Staging s = set.p.staging();
            float t = Math.max(0, level.getGameTime() - set.p.start() + partial);
            if (s.thought() == Thought.RYU) {
                for (Cell c1 : set.lift) if (t > c1.delay) {
                    block(level, c, ps, cam, c1.state, hang(s, c1, t), c1.axis, 0.045f * (t - c1.delay) * (0.4f + c1.tilt), sizeOf(c1), c1.pos.above());
                }
                continue;
            }
            float laid = s.laid(t), in = s.pressed(t);
            if (t >= s.contact()) {
                Vec3 mid = s.face().add(0, s.height() * 0.5, 0);
                Vec3 side = new Vec3(-s.dir().z, 0, s.dir().x);
                for (Cell cell : set.wall) {
                    if (!level.getBlockState(cell.pos).isAir()) continue;
                    Vec3 at = Vec3.atCenterOf(cell.pos);
                    double x = at.subtract(mid).dot(side), y = at.y - mid.y;
                    double r = Math.min(1, Math.hypot(x / (s.width() / 2 + 1.7), y / (s.height() / 2 + 1.5)));
                    // A bowl: deepest behind the body, its rim standing a little proud.
                    double depth = (0.06 * laid + 0.42 * in) * (1 - r * r) - 0.1 * in * Math.max(0, r - 0.6);
                    Vec3 lean = side.scale(y).subtract(0, x, 0);
                    Vector3f axis = lean.lengthSqr() < 0.05 ? new Vector3f((float) side.x, 0, (float) side.z) : lean.normalize().toVector3f();
                    float tilt = (float) (0.32 * in * r * (r > 0.95 ? 0.5 : 1)) + 0.02f * laid * ((cell.pos.hashCode() & 7) - 3.5f) / 3.5f;
                    // (Turned about its outer edge, so nothing stands out of the wall in front of the body.)
                    depth += 0.5 * Math.abs(Mth.sin(tilt));
                    block(level, c, ps, cam, cell.state, at.add(s.dir().scale(depth)), axis, tilt, 1.001f, cell.pos.relative(net.minecraft.core.Direction.getApproximateNearest(s.dir().scale(-1))));
                }
            }
            if (!set.heap.isEmpty() && t > Staging.WALK) {
                float grown = Mth.clamp((t - Staging.WALK) / Math.max(1, s.contact() - Staging.WALK), 0, 1);
                Vec3 at = s.foe(t);
                if (t >= s.contact()) at = s.foe(s.contact()).add(s.dir().scale(0.12 * in));
                for (Cell cell : set.heap) {
                    float up = Mth.clamp((grown - cell.delay) / (1.02f - cell.delay), 0, 1);
                    if (up <= 0) continue;
                    up = up * up * (3 - 2 * up);
                    Vec3 b = at.add(cell.off).add(0, -0.35 - 0.95 * (1 - up) - 0.12 * in, 0);
                    block(level, c, ps, cam, cell.state, b, cell.axis, cell.tilt * up + 0.3f * in * cell.tilt, 0.94f, BlockPos.containing(at.add(0, 1, 0)));
                }
            }
        }
    }

    private static void block(ClientLevel level, SubmitNodeCollector c, PoseStack ps, Vec3 cam, BlockState state, Vec3 at, Vector3f axis, float turn, float size, BlockPos lit) {
        if (at.distanceToSqr(cam) < 1.4 * 1.4) return;
        MovingBlockRenderState m = new MovingBlockRenderState();
        m.randomSeedPos = BlockPos.ZERO;
        m.blockPos = lit;
        m.blockState = state;
        m.biome = level.getBiome(lit);
        m.cardinalLighting = level.cardinalLighting();
        m.lightEngine = level.getLightEngine();
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        if (turn != 0) ps.rotate(new Quaternionf().rotateAxis(turn, axis));
        ps.scale(size, size, size);
        ps.translate(-0.5, -0.5, -0.5);
        c.submitMovingBlock(ps, m, 0);
        ps.popPose();
    }
}
