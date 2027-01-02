package dev.rick.jjk.disaster;

import dev.rick.jjk.core.fx.Fx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * Something one of them has set going: it is always to be seen first, and then it is there. The server says once where it is to be, and
 * both sides know how it goes from there (everything in here that is public and static), so that what hits you is what you saw.
 */
public final class Hazard {
    public enum Kind {
        /** Out of the ground, straight up. {@code way}: unused. {@code size}: half across. */
        COLUMN(20, 14),
        /** Along the ground, as far as {@code way} is long. */
        LINE(5, 0),
        /** Through the air, to the end of {@code way}; there it bursts ({@code size}). */
        FLY(0, 0),
        /** Along the ground to all sides, as far as {@code size}: to be jumped over. */
        RING(4, 0),
        /** A wall of it, {@code size} to both sides of the middle, as far as {@code way} is long. */
        WAVE(8, 0),
        /** Out of the sky. */
        FALL(66, 6),
        /** It stays there a while. */
        FIELD(16, 130);

        /** Until it does anything, and for how long it does (ticks; 0: as long as it takes to get there). */
        public final int wait, lasts;

        Kind(int wait, int lasts) {
            this.wait = wait;
            this.lasts = lasts;
        }
    }

    public static final double LINE_FAST = 0.85, RING_FAST = 0.5, WAVE_FAST = 0.5, FLY_FAST = 0.72;
    /** As high as a ring is, a line, and a wave. */
    public static final double RING_HIGH = 0.85, LINE_HIGH = 2.4, WAVE_HIGH = 3.2, COLUMN_HIGH = 6;

    /** What it does to whoever it gets. {@code push}: how hard they go, {@code up}: and how high. */
    public record Blow(float damage, double push, double up, float weight, String source) {}

    private static int next = 1;

    final Disaster by;
    final Kind kind;
    final Vec3 at, way;
    final float size;
    final Blow blow;
    final int id, seed;
    int age;
    boolean over;
    private final Set<Entity> had = new HashSet<>();
    @Nullable private final Entity after;

    Hazard(Disaster by, Kind kind, Vec3 at, Vec3 way, float size, Blow blow, @Nullable Entity after) {
        this.by = by;
        this.kind = kind;
        this.at = at;
        this.way = way;
        this.size = size;
        this.blow = blow;
        this.after = after;
        id = next++;
        seed = id;
    }

    /** To be told to everybody near. */
    void tell(ServerLevel level) {
        Fx.play(level, "dis_" + kind.name().toLowerCase(java.util.Locale.ROOT) + "_" + by.element().id, at, way, size, id);
    }

    /** How many ticks it is going, once it goes. */
    public static int lasts(Kind k, Vec3 way, float size) {
        return switch (k) {
            case LINE -> Mth.ceil(way.length() / LINE_FAST);
            case WAVE -> Mth.ceil(way.length() / WAVE_FAST);
            case RING -> Mth.ceil(size / RING_FAST);
            case FLY -> Math.max(6, Mth.ceil(way.length() / FLY_FAST));
            default -> k.lasts;
        };
    }

    /** Where what flies is, {@code k} (0 to 1) of the way there. */
    public static Vec3 flies(Element e, Vec3 at, Vec3 way, int seed, double k) {
        double far = way.length(), high = e == Element.WOOD ? 1.2 + far * 0.16 : 0.6 + far * 0.04, wide = e == Element.WOOD ? 0.3 : 1.4;
        Vec3 side = new Vec3(-way.z, 0, way.x).normalize();
        // (Insects and fish don't fly straight: out to one side, each its own, and in again.)
        double out = Math.sin(Math.PI * k) * wide * Math.sin(seed * 2.4), up = 4 * high * k * (1 - k) + (e == Element.WOOD ? 0 : Math.sin(k * 14 + seed) * 0.16 * (1 - k));
        return at.add(way.scale(k)).add(side.scale(out)).add(0, up, 0);
    }

    /** The ground at or under a place, from a little over it; or the place, if there is none. */
    public static Vec3 ground(Level level, Vec3 v, double up, double down) {
        var hit = level.clip(new ClipContext(v.add(0, up, 0), v.add(0, -down, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? v : hit.getLocation();
    }

    void tick(ServerLevel level) {
        int t = age++ - kind.wait, lasts = lasts(kind, way, size);
        if (t < 0) return;
        if (t > lasts) {
            over = true;
            return;
        }
        switch (kind) {
            case COLUMN -> {
                for (LivingEntity e : near(level, new AABB(at, at).inflate(size + 1, COLUMN_HIGH, size + 1)))
                    if (e.position().subtract(at).horizontalDistance() < size + e.getBbWidth() / 2 && e.getY() > at.y - 1.5 && e.getY() < at.y + COLUMN_HIGH) gets(level, e, out(e, at));
            }
            case LINE -> {
                Vec3 dir = way.normalize();
                double front = Math.min(way.length(), t * LINE_FAST);
                Vec3 tip = ground(level, at.add(dir.scale(front)), 3, 5);
                for (LivingEntity e : near(level, new AABB(tip, tip).inflate(3, 3, 3))) {
                    Vec3 d = e.position().subtract(at);
                    double along = d.dot(dir), off = d.subtract(dir.scale(along)).horizontalDistance();
                    if (along > front - 2 && along < front + 0.6 && off < size + e.getBbWidth() / 2 && e.getY() > tip.y - 1.5 && e.getY() < tip.y + LINE_HIGH) gets(level, e, dir);
                }
            }
            case FLY -> {
                double k = Math.min(1, t / (double) lasts), was = Math.max(0, (t - 1) / (double) lasts);
                Vec3 p = flies(by.element(), at, way, seed, k), q = flies(by.element(), at, way, seed, was);
                boolean hits = k >= 1;
                var hit = level.clip(new ClipContext(q, p, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                if (hit.getType() != HitResult.Type.MISS && t > 2) {
                    p = hit.getLocation();
                    hits = true;
                }
                for (LivingEntity e : near(level, new AABB(p, q).inflate(0.5))) hits |= t > 2 && !e.isInvulnerable();
                if (!hits) return;
                over = true;
                Fx.play(level, "dis_burst_" + by.element().id, p, way.normalize(), size, id);
                for (LivingEntity e : near(level, new AABB(p, p).inflate(size))) if (e.getBoundingBox().getCenter().distanceTo(p) < size + 0.6) gets(level, e, out(e, p.subtract(way.normalize())));
            }
            case RING -> {
                double r = t * RING_FAST;
                for (LivingEntity e : near(level, new AABB(at, at).inflate(r + 1, 2, r + 1))) {
                    double d = e.position().subtract(at).horizontalDistance();
                    if (Math.abs(d - r) < 0.55 && e.getY() - at.y < RING_HIGH && e.getY() - at.y > -1.5) gets(level, e, out(e, at));
                }
            }
            case WAVE -> {
                Vec3 dir = way.normalize(), m = at.add(dir.scale(t * WAVE_FAST));
                for (LivingEntity e : near(level, new AABB(m, m).inflate(size + 1, WAVE_HIGH + 1, size + 1))) {
                    Vec3 d = e.position().subtract(m);
                    double along = d.dot(dir), off = d.subtract(dir.scale(along)).horizontalDistance();
                    if (Math.abs(along) < 0.9 && off < size && d.y < WAVE_HIGH * (1 - 0.5 * off / size) && d.y > -2) gets(level, e, dir);
                }
            }
            case FALL -> {
                if (t > 0) return;
                dev.rick.jjk.bearer.Blows.ground(level, by, at, Vec3.ZERO, Math.min(3, size / 2.6f));
                Fx.play(level, "dis_fell_" + by.element().id, at, Vec3.ZERO, size, id);
                for (LivingEntity e : near(level, new AABB(at, at).inflate(size, size, size))) {
                    double d = e.position().distanceTo(at);
                    if (d > size) continue;
                    gets(level, e, out(e, at));
                }
            }
            case FIELD -> {
                if (t % 10 != 0) return;
                had.clear();
                for (LivingEntity e : near(level, new AABB(at, at).inflate(size, 2.5, size))) if (e.position().subtract(at).horizontalDistance() < size) by.dwells(level, this, e);
            }
        }
    }

    private static Vec3 out(LivingEntity e, Vec3 from) {
        Vec3 d = e.position().subtract(from).multiply(1, 0, 1);
        return d.lengthSqr() < 1e-3 ? Vec3.directionFromRotation(0, e.getYRot()).scale(-1) : d.normalize();
    }

    private Iterable<LivingEntity> near(ServerLevel level, AABB box) {
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> e != by && e.isAlive() && !had.contains(e) && !(e instanceof Disaster) && !e.isSpectator());
    }

    private void gets(ServerLevel level, LivingEntity e, Vec3 dir) {
        had.add(e);
        by.strikes(level, e, blow, dir, false);
    }
}
