package dev.rick.jjk.firstdeath;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Finds where a scene can be played: the way the pair face, the ground along it, and what Gojo can crush it against. */
final class Stager {
    private static final int REACH = 15;

    private Stager() {}

    static Staging stage(ServerLevel level, Thought thought, Vec3 hero, Vec3 toward, float width, float height, boolean spared) {
        Vec3 flat = new Vec3(toward.x, 0, toward.z);
        flat = flat.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : flat.normalize();
        float w = Mth.clamp(width, 0.3f, 4f), h = Mth.clamp(height, 0.3f, 6f);
        if (thought == Thought.GOJO) return crush(level, hero, flat, w, h, spared);
        Vec3 dir = clearest(level, hero, flat, w, h, thought == Thought.MIWA ? 2 * (1.25 + w / 2) + 1.2 : 1.25 + w + 1);
        float run = 0;
        if (thought == Thought.YUTA) {
            Vec3 at = hero.add(dir.scale(1.25 + w / 2 + 1.6));
            while (run < 9 && level.noCollision(box(at.add(0, run + 1, 0), w * 0.8f, h))) run++;
            run = Math.max(1.5f, run);
        }
        return new Staging(thought, hero, dir, w, h, run, Staging.WALL, spared, ground(level, hero, dir));
    }

    /** The way nearest {@code want} with room for the attacker to stand ({@code need} blocks of it); {@code want} if none has. */
    private static Vec3 clearest(ServerLevel level, Vec3 hero, Vec3 want, float w, float h, double need) {
        for (int i = 0; i < 16; i++) {
            Vec3 d = turn(want, (i + 1) / 2 * (i % 2 == 0 ? 1 : -1) * Math.PI / 8);
            if (free(level, hero, d, h) >= need) return d;
        }
        return want;
    }

    /** How far the way along {@code d} is open and walkable (steps up of one block are). */
    private static double free(ServerLevel level, Vec3 hero, Vec3 d, float h) {
        float[] g = ground(level, hero, d);
        for (int i = 1; i < g.length; i++) {
            Vec3 at = hero.add(d.scale(i * 0.5)).add(0, g[i] + 0.05, 0);
            if (!level.noCollision(box(at, 0.4f, Math.min(h, 1.9f)))) return (i - 1) * 0.5;
        }
        return REACH;
    }

    private static AABB box(Vec3 feet, float w, float h) {
        return new AABB(feet.x - w / 2, feet.y, feet.z - w / 2, feet.x + w / 2, feet.y + h, feet.z + w / 2);
    }

    private static Staging crush(ServerLevel level, Vec3 hero, Vec3 want, float w, float h, boolean spared) {
        double gap = 1.25 + w / 2;
        Staging best = null;
        double cost = Double.MAX_VALUE;
        // Only the four ways square to the blocks: its back has to come flush with the wall.
        for (int q = 0; q < 4; q++) {
            Vec3 d = q == 0 ? new Vec3(1, 0, 0) : q == 1 ? new Vec3(-1, 0, 0) : q == 2 ? new Vec3(0, 0, 1) : new Vec3(0, 0, -1);
            float[] g = ground(level, hero, d);
            double wall = wall(level, hero, d, g);
            if (Double.isNaN(wall)) continue;
            double run = wall - gap - w / 2, back = 0;
            if (run < 2.2) {
                // Too near to walk at: he starts further back, if there is anywhere to.
                double want2 = 2.2 - run;
                back = Math.min(want2, Math.max(0, free(level, hero, d.scale(-1), 1.8f) - 0.4));
                run += back;
            }
            if (run < 1.3 || run > 12) continue;
            double c = Math.acos(Mth.clamp(d.dot(want), -1, 1)) * 2.2 + Math.abs(run - 3.8) + back * 0.4;
            if (c >= cost) continue;
            Vec3 from = hero.subtract(d.scale(back));
            if (back > 0) {
                from = from.add(0, footing(level, from.add(0, 0, 0), 0), 0);
                g = ground(level, from, d);
            }
            cost = c;
            best = new Staging(Thought.GOJO, from, d, w, h, (float) run, Staging.WALL, spared, g);
        }
        if (best != null) return best;
        // Nothing to push it into. Open ground: it ploughs up its own wall.
        for (int i = 0; i < 16; i++) {
            Vec3 d = turn(want, (i + 1) / 2 * (i % 2 == 0 ? 1 : -1) * Math.PI / 8);
            if (free(level, hero, d, h) < gap + w / 2 + 5.4 || !grounded(level, hero, d, gap + w / 2 + 5)) continue;
            return new Staging(Thought.GOJO, hero, d, w, h, 4.2f, Staging.HEAP, spared, ground(level, hero, d));
        }
        Vec3 d = clearest(level, hero, want, w, h, gap + w / 2 + 0.4);
        boolean floor = solid(level, BlockPos.containing(hero.add(d.scale(gap)).add(0, ground(level, hero, d)[(int) (gap * 2)] - 0.5, 0)));
        return new Staging(Thought.GOJO, hero, d, w, h, 0, floor ? Staging.FLOOR : Staging.AIR, spared, ground(level, hero, d));
    }

    /** How far away the first face at least two blocks high stands, or NaN. */
    private static double wall(ServerLevel level, Vec3 hero, Vec3 d, float[] g) {
        BlockPos at = BlockPos.containing(hero.add(0, 0.05, 0));
        for (int i = 1; i <= REACH; i++) {
            BlockPos p = at.offset((int) d.x * i, 0, (int) d.z * i);
            double face = Math.abs(d.x) > 0.5 ? (d.x > 0 ? p.getX() - hero.x : hero.x - p.getX() - 1) : d.z > 0 ? p.getZ() - hero.z : hero.z - p.getZ() - 1;
            int y = Mth.floor(hero.y + 0.05 + g[Mth.clamp((int) Math.floor(face * 2 - 0.2), 0, g.length - 1)]);
            BlockPos feet = new BlockPos(p.getX(), y, p.getZ());
            if (solid(level, feet) && solid(level, feet.above())) return face;
            if (solid(level, feet.above())) return Double.NaN;
        }
        return Double.NaN;
    }

    static boolean solid(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.isAir() && s.isCollisionShapeFullBlock(level, p);
    }

    private static boolean grounded(ServerLevel level, Vec3 hero, Vec3 d, double to) {
        float[] g = ground(level, hero, d);
        for (double a = 0; a <= to; a += 0.5) {
            if (!solid(level, BlockPos.containing(hero.add(d.scale(a)).add(0, g[(int) (a * 2)] - 0.5, 0)))) return false;
        }
        return true;
    }

    static float[] ground(ServerLevel level, Vec3 hero, Vec3 d) {
        float[] g = new float[REACH * 2 + 1];
        float y = 0;
        for (int i = 0; i < g.length; i++) {
            y += footing(level, hero.add(d.scale(i * 0.5)).add(0, y, 0), i == 0 ? 0 : 1);
            g[i] = y;
        }
        return g;
    }

    /** How much higher or lower one stands at {@code at} (up to {@code up} blocks up, two down); 0 over a drop or in the air. */
    private static float footing(ServerLevel level, Vec3 at, int up) {
        BlockPos b = BlockPos.containing(at.add(0, 0.05, 0));
        for (int dy = up; dy >= -2; dy--) {
            BlockPos p = b.above(dy);
            Double top = top(level, p);
            if (top == null) top = top(level, p.below()) == null ? null : top(level, p.below()) - 1;
            else if (top >= 1) continue;
            if (top == null) continue;
            double y = p.getY() + top - at.y;
            if (y <= up + 0.1 && y >= -2.1 && top(level, p.above()) == null) return (float) y;
        }
        return 0;
    }

    @Nullable
    private static Double top(ServerLevel level, BlockPos p) {
        var shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() ? null : shape.max(net.minecraft.core.Direction.Axis.Y);
    }

    private static Vec3 turn(Vec3 v, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new Vec3(v.x * c - v.z * s, 0, v.x * s + v.z * c);
    }
}
