package dev.rick.jjk.disaster;

import dev.rick.jjk.core.clash.BeamClashManager;
import dev.rick.jjk.core.clash.BeamClashSession;
import dev.rick.jjk.core.clash.ClashBeam;
import dev.rick.jjk.util.Destruction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * All of a disaster poured out one way: {@link Jogo}'s fire, and what {@link Hanami} keeps in that arm. Whoever has a beam of their own can
 * answer it with that and have it out ({@link BeamClashSession}); everybody else gets out of its way, which it is slow to follow.
 * It eats into whatever it meets, so a wall is only somewhere to be for a moment.
 */
final class DisasterBeam implements ClashBeam {
    static final double RANGE = 44;
    /** How often it does what it does to whoever is in it. */
    private static final int EVERY = 10;

    private final Disaster by;
    private final ServerLevel level;
    private final String kind;
    private final double half;
    private final Hazard.Blow blow;
    private boolean out, over;
    private int age;
    /** How far it has got. */
    private double far;
    @Nullable private BeamClashSession session;
    private Vec3 held = Vec3.ZERO;

    DisasterBeam(Disaster by, ServerLevel level, String kind, double half, Hazard.Blow blow) {
        this.by = by;
        this.level = level;
        this.kind = kind;
        this.half = half;
        this.blow = blow;
    }

    boolean out() {
        return out && !over;
    }

    boolean clashes() {
        return session != null;
    }

    void fire() {
        out = true;
        BeamClashManager.fired(this);
    }

    void tick() {
        if (!out()) return;
        age++;
        Vec3 from = beamOrigin(), dir = beamDir();
        double to = session != null ? session.reach(this) : by.clear(from, dir, RANGE);
        // (It has to get there.)
        far = Math.min(to, far + 3.2);
        by.beam((float) far);
        if (age % EVERY == 1) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, from.add(dir.scale(far))).inflate(half + 1), e -> e != by && e.isAlive() && !(e instanceof Disaster))) {
            if (session != null && session.sideOf(e) != null) continue;
            Vec3 m = e.getBoundingBox().getCenter().subtract(from);
            double on = m.dot(dir);
            if (on < -0.3 || on > far + 0.8 || m.subtract(dir.scale(on)).length() > half * Math.min(1, 0.45 + on * 0.08) + e.getBbWidth() / 2 + 0.3) continue;
            by.strikes(level, e, blow, Disaster.flat(dir), false);
        }
        if (age % 3 != 0) return;
        Vec3 end = from.add(dir.scale(far));
        if (session == null && far < RANGE - 1) Destruction.sphere(level, end, 2.7, 40, 70, by, s -> true, "finger_bearer");
        // And a trench under all of it.
        Vec3 p = from.add(dir.scale(3 + (far - 3) * by.getRandom().nextDouble())), g = Hazard.ground(level, p, 0.2, 4);
        if (far > 5 && g != p && p.y - g.y < half + 1.2) Destruction.sphere(level, g, 1.5, 40, 12, by, s -> true, "finger_bearer");
    }

    void stop() {
        if (over) return;
        over = true;
        by.beam(0);
        BeamClashManager.beamGone(this);
    }

    @Override
    public LivingEntity beamOwner() {
        return by;
    }

    @Override
    public ServerLevel beamLevel() {
        return level;
    }

    @Override
    public Vec3 beamOrigin() {
        return session != null ? held : by.palms(by.position(), by.aim());
    }

    @Override
    public Vec3 beamDir() {
        return by.aim();
    }

    @Override
    public double beamRange() {
        return RANGE;
    }

    @Override
    public double beamHalf() {
        return half;
    }

    @Override
    public boolean beamLive() {
        return out() && session == null;
    }

    @Override
    public String beamKind() {
        return kind;
    }

    @Override
    public float beamStrength() {
        // (It never runs so low that it is pushed over without a fight.)
        return Mth.clamp(1 - age / 160f, 0.6f, 1);
    }

    @Override
    public void enterClash(BeamClashSession s, Vec3 origin, Vec3 dir) {
        session = s;
        held = origin;
        by.presses(dir);
    }

    @Override
    public void leaveClash(boolean won, int extraTicks) {
        LivingEntity other = null;
        if (session != null) for (LivingEntity e : session.entities()) if (e != by) other = e;
        session = null;
        if (won) by.pressed(extraTicks);
        else {
            stop();
            by.beaten(other);
        }
    }
}
