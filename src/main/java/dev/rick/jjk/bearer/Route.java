package dev.rick.jjk.bearer;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * A way on foot from one place to another: round walls and whoever is standing about, up and down a step, and as short and as smooth as
 * that allows. It may be gone in no time, but it did go somehow.
 */
public final class Route {
    /** How far apart the places are that it considers (blocks), how many of them at most, and how tall what goes there is. */
    private static final double CELL = 0.5, TALL = 2.2;
    private static final int MOST = 1400;
    private static final double[] STEPS = {0, 0.5, 1, -0.5, -1, -1.5, -2};
    private static final int[][] ROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private final Level level;
    private final List<AABB> others;
    private final Vec3 from, to;
    /** Half as wide as it is, and how far it keeps from anybody. */
    private final double half, shy;

    private Route(Level level, List<AABB> others, Vec3 from, Vec3 to, double half, double shy) {
        this.level = level;
        this.others = others;
        this.from = from;
        this.to = to;
        this.half = half;
        this.shy = shy;
    }

    /** Whoever and whatever stands about between those two, but for {@code self}. */
    public static List<AABB> between(Level level, Entity self, Vec3 from, Vec3 to) {
        List<AABB> out = new ArrayList<>();
        for (Entity e : level.getEntities(self, new AABB(from, to).inflate(5, 2, 5), e -> e.isPickable() && !e.isSpectator())) out.add(e.getBoundingBox());
        return out;
    }

    /** The places it goes by, both ends among them; null if there is no getting there. */
    @Nullable
    public static List<Vec3> find(Level level, List<AABB> others, Vec3 from, Vec3 to) {
        // (With room to spare, if there is any.)
        List<Vec3> wide = new Route(level, others, from, to, 0.6, 0.45).find();
        return wide != null ? wide : new Route(level, others, from, to, 0.36, 0.1).find();
    }

    private boolean free(Vec3 p) {
        // (Where it starts and where it ends it has to be, however tight it is.)
        boolean end = near(p, from) || near(p, to);
        double h = end ? 0.3 : half;
        AABB box = new AABB(p.x - h, p.y + 0.02, p.z - h, p.x + h, p.y + TALL, p.z + h);
        if (!level.noCollision(box)) return false;
        if (!end) for (AABB o : others) if (o.inflate(shy, 0, shy).intersects(box)) return false;
        return true;
    }

    private static boolean near(Vec3 p, Vec3 q) {
        return p.distanceToSqr(q) < 0.36;
    }

    /** At that height or a step from it, with something under it; null if there is nowhere. */
    @Nullable
    private Vec3 stand(double x, double y, double z) {
        for (double s : STEPS) {
            Vec3 p = new Vec3(x, y + s, z);
            AABB foot = new AABB(x - 0.3, p.y - 0.52, z - 0.3, x + 0.3, p.y - 0.01, z + 0.3);
            if (!level.noCollision(foot) && free(p)) return p;
        }
        return null;
    }

    /** Straight from the one to the other, if that can be walked. */
    private boolean straight(Vec3 a, Vec3 b) {
        int n = Math.max(1, (int) Math.ceil(a.distanceTo(b) / 0.3));
        double y = a.y;
        for (int i = 1; i <= n; i++) {
            Vec3 p = a.lerp(b, i / (double) n), s = stand(p.x, y, p.z);
            if (s == null || Math.abs(s.y - y) > 1.01) return false;
            y = s.y;
        }
        return Math.abs(y - b.y) < 0.6;
    }

    private record Node(int x, int z, Vec3 at, double cost, double guess, @Nullable Node by) {}

    @Nullable
    private List<Vec3> find() {
        if (straight(from, to)) return smooth(List.of(from, to));
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
        Map<Long, Double> best = new HashMap<>();
        open.add(new Node(0, 0, from, 0, from.distanceTo(to), null));
        for (int seen = 0; !open.isEmpty() && seen < MOST; seen++) {
            Node n = open.poll();
            if (n.at.distanceTo(to) < 1.0 && straight(n.at, to)) {
                List<Vec3> back = new ArrayList<>();
                back.add(to);
                for (Node k = n; k != null; k = k.by) back.addFirst(k.at);
                return smooth(pulled(back));
            }
            for (int[] d : ROUND) {
                int x = n.x + d[0], z = n.z + d[1];
                Vec3 p = stand(from.x + x * CELL, n.at.y, from.z + z * CELL);
                if (p == null) continue;
                double cost = n.cost + n.at.distanceTo(p);
                long key = (long) x << 40 ^ (long) (z & 0xFFFFF) << 16 ^ Mth.floor((p.y - from.y) * 2) & 0xFFFF;
                Double had = best.get(key);
                if (had != null && had <= cost + 1e-6) continue;
                best.put(key, cost);
                open.add(new Node(x, z, p, cost, cost + 1.15 * p.distanceTo(to), n));
            }
        }
        return null;
    }

    /** Taut: no corner it could do without. */
    private List<Vec3> pulled(List<Vec3> way) {
        List<Vec3> out = new ArrayList<>(List.of(way.getFirst()));
        for (int i = 0; i < way.size() - 1; ) {
            int j = way.size() - 1;
            while (j > i + 1 && !straight(way.get(i), way.get(j))) j--;
            out.add(way.get(j));
            i = j;
        }
        return out;
    }

    /** The same, in short pieces, each corner taken as wide as there is room for. */
    private List<Vec3> smooth(List<Vec3> way) {
        List<Vec3> fine = new ArrayList<>();
        for (int i = 0; i + 1 < way.size(); i++) {
            Vec3 a = way.get(i), b = way.get(i + 1);
            int n = Math.max(1, (int) Math.ceil(a.distanceTo(b) / 0.3));
            double y = a.y;
            for (int k = 0; k < n; k++) {
                Vec3 p = a.lerp(b, k / (double) n), s = k == 0 ? a : stand(p.x, y, p.z);
                y = s == null ? p.y : s.y;
                fine.add(new Vec3(p.x, y, p.z));
            }
        }
        fine.add(way.getLast());
        if (way.size() == 2) return fine;
        Vec3[] p = fine.toArray(Vec3[]::new);
        for (int lap = 0; lap < 24; lap++) for (int i = 1; i < p.length - 1; i++) {
            // (Out of a corner the straight way from two before it to two after it goes inside; what is in there decides.)
            Vec3 mid = p[Math.max(0, i - 2)].add(p[Math.min(p.length - 1, i + 2)]).scale(0.5), to = p[i].lerp(mid, 0.5), s = stand(to.x, p[i].y, to.z);
            if (s != null) p[i] = s;
        }
        // (Up a step it goes over some of the way, not straight up.)
        double[] y = Arrays.stream(p).mapToDouble(v -> v.y).toArray();
        for (int i = 1; i < p.length - 1; i++) p[i] = new Vec3(p[i].x, Math.max(y[i], (y[i - 1] + y[i] + y[i + 1]) / 3), p[i].z);
        return List.of(p);
    }
}
