package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.camera.ShotSequence;
import dev.rick.jjk.client.camera.Shots;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Miwa's short cinematics, on her own screen only, and only once the server has resolved a hit (the
 * {@code miwa_rush_confirm} / {@code miwa_perfect_confirm} effects are sent from the connected HitResult, never from the
 * press):
 * <ul>
 *   <li>Batto Rush: from the first cut that connects, a side-on shot drifting round the target while she passes it;
 *       when the finisher connects, a low wide shot holds on the two of them through the hit-stop and the beat before
 *       the cuts open. If the finisher never connects, the shot ends where the rush broke off.</li>
 *   <li>A true Perfect Draw: a brief low side shot on the cut as it snaps.</li>
 *   <li>Never Again: the view creeping in over her shoulder while she waits; low in front of her once she has swung, whoever
 *       she crossed standing behind her; then close on her last look at the sword.</li>
 *   <li>Another ultimate sent back: low on her as she stops it, then chasing the slash to its sender.</li>
 * </ul>
 * Short (under two seconds), eased within, never through a wall (Shots clips every frame), and it gives the view back at
 * once if she is hit (but not by the ultimate she is sending back), dies, or the target is gone. With Reduced Camera Motion there is no cinematic.
 */
public final class MiwaCamera {
    private static long since;
    private static double lengthMs;
    private static int targetId = -1;
    private static Vec3 anchor = Vec3.ZERO, side = new Vec3(1, 0, 0), along = new Vec3(0, 0, 1);
    @Nullable private static Vec3 lastTarget;
    @Nullable private static ShotSequence seq;
    /** Which cinematic is running: 0 none, 1 the rush's passes, 2 the rush's finisher, 3 the Perfect Draw, 4 the return, 5 Never Again. */
    private static int kind;

    private MiwaCamera() {}

    /** The rush's first connected cut (finisher = false), or its connected finisher (true), at {@code at}. */
    static void rush(Vec3 at, boolean finisher) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null) return;
        if (finisher) {
            // Only as the end of a rush this screen is already framing (no cold start on the last beat).
            if (kind != 1) return;
            begin(at, mc);
            kind = 2;
            lengthMs = 900;
            seq = new ShotSequence()
                    .then(k -> Shots.place(target(), anchor.add(side.scale(4.2 + 0.4 * k)).add(0, -0.3 + 0.2 * k, 0).subtract(along.scale(1.2))), 350,
                            ShotSequence.Join.MOVE, 120)
                    .then(k -> Shots.place(target(), anchor.add(side.scale(4.6 + 1.2 * k)).add(0, -0.1 + 0.6 * k, 0).subtract(along.scale(1.2 + 0.8 * k))), 550,
                            ShotSequence.Join.MOVE, 160);
            restart();
            return;
        }
        if (kind != 0 || !mayFinish(mc, at)) return;
        begin(at, mc);
        kind = 1;
        lengthMs = 750;
        seq = new ShotSequence().then(k -> {
            double a = Math.atan2(side.x, side.z) + Math.toRadians(-25 + 58 * Shots.ease(k));
            return Shots.orbit(target(), 3.6 - 0.5 * k, 0.6, a);
        }, 750);
        restart();
    }

    /** A true Perfect Draw's cut snapping at {@code at}. */
    static void perfect(Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null || kind != 0 || !mayFinish(mc, at)) return;
        begin(at, mc);
        kind = 3;
        lengthMs = 650;
        seq = new ShotSequence().then(k -> Shots.place(target(), anchor.add(side.scale(2.0 - 0.3 * k)).add(0, -0.5 + 0.2 * k, 0)
                .subtract(along.scale(3.4 + 0.6 * k))), 650);
        restart();
    }

    /**
     * Another ultimate stopped on her sword at {@code feet} and about to go back along {@code dir}: low in front of her
     * while she holds it, then behind it all the way to whoever sent it. She is rooted for the whole of it on the server.
     */
    static void returned(Vec3 feet, Vec3 dir) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null) return;
        LivingEntity sender = null;
        double best = 0.9;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e == mc.player || !le.isAlive() || e.distanceTo(mc.player) > 60) continue;
            double dot = Shots.flatDir(feet, e.position()).dot(Shots.flatDir(Vec3.ZERO, dir));
            if (dot > best) {
                best = dot;
                sender = le;
            }
        }
        if (sender == null) return;
        CameraDirector.takeUltimateShot();
        anchor = feet.add(0, 1.1, 0);
        lastTarget = null;
        targetId = sender.getId();
        along = Shots.flatDir(feet, sender.position());
        side = Shots.perpendicular(along, 1);
        double far = Math.min(24, sender.position().distanceTo(feet));
        kind = 4;
        lengthMs = 1150;
        seq = new ShotSequence()
                .then(k -> Shots.place(anchor, anchor.add(along.scale(2.9 - 0.4 * k)).add(side.scale(1.5)).add(0, -0.75, 0)), 270)
                .then(k -> {
                    // From over her shoulder, chasing it, and pulled up short of them as it lands.
                    double run = Shots.ease(k) * Math.max(0, far - 7.5);
                    Vec3 from = Shots.clip(anchor, anchor.add(along.scale(run - 3.4)).add(side.scale(2.6)).add(0, 0.7 + 0.5 * k, 0));
                    return new Frame(from, target());
                }, 880);
        restart();
    }

    // ---- Never Again -------------------------------------------------------------------------------------------------

    /**
     * She has swung and stands at {@code end} of the line (which came along {@code dir}): low in front of her while nothing
     * moves; from behind the first she crossed as it opens on them, her back beyond; then close, for the last look at the
     * sword.
     */
    static void never(Vec3 end, Vec3 dir, double stillMs) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null) return;
        CameraDirector.takeUltimateShot();
        anchor = end;
        lastTarget = null;
        targetId = -1;
        along = Shots.flatDir(Vec3.ZERO, dir);
        side = Shots.perpendicular(along, 1);
        victim = null;
        kind = 5;
        double them = 950, look = 850;
        lengthMs = stillMs + them + look;
        seq = new ShotSequence()
                .then(k -> front(k * stillMs / (stillMs + them)), stillMs)
                .then(k -> {
                    if (victim == null) return front((stillMs + k * them) / (stillMs + them));
                    Vec3 from = victim.subtract(along.scale(3.1 + 0.5 * k)).add(side.scale(-1.7)).add(0, 0.55, 0);
                    return new Frame(Shots.clip(victim.add(0, 0.6, 0), from), victim.add(along.scale(1.2)).add(0, 0.1, 0));
                }, them)
                .then(k -> {
                    Vec3 eyes = feet().add(0, 1.4, 0);
                    return Shots.place(eyes.add(along.scale(0.15)), eyes.add(along.scale(1.75 - 0.2 * k)).add(side.scale(-1.0)).add(0, 0.05, 0));
                }, look);
        restart();
    }

    private static Frame front(double k) {
        Vec3 f = anchor, from = f.add(along.scale(2.7 + 0.35 * k)).add(side.scale(-1.25)).add(0, 0.75 + 0.15 * k, 0);
        return new Frame(Shots.clip(f.add(0, 1.1, 0), from), f.subtract(along.scale(2.2)).add(side.scale(0.35)).add(0, 1.05, 0));
    }

    /** The first of those the line went through. */
    @Nullable private static Vec3 victim;

    static void crossed(Vec3 at) {
        if (kind == 5 && (victim == null || at.distanceTo(anchor) > victim.distanceTo(anchor))) victim = at;
    }

    /** While she waits, from behind her: the camera comes in over her shoulder, a little more the longer she stands there. */
    @Nullable
    private static double[] waiting(float yaw, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().equals(net.minecraft.client.CameraType.THIRD_PERSON_BACK) || !CameraDirector.shots()
                || !dev.rick.jjk.core.combat.Combat.has(mc.player, dev.rick.jjk.core.combat.CombatStatus.ABSOLUTE_BATTO)) return null;
        double p = dev.rick.jjk.client.render.BattoCircleRenderer.patience(mc.player.getId());
        creep += (p - creep) * 0.08;
        if (creep < 0.01) return null;
        Vec3 look = Vec3.directionFromRotation(pitch, yaw), right = Vec3.directionFromRotation(0, yaw + 90), eyes = feet().add(0, 1.55, 0);
        Vec3 want = Shots.clip(eyes, eyes.subtract(look.scale(2.0)).add(right.scale(0.85)).add(0, 0.1, 0));
        Vec3 f = Shots.clip(eyes, eyes.subtract(look.scale(4))).lerp(want, Shots.ease(creep));
        return new double[] {f.x, f.y, f.z, yaw, pitch};
    }

    private static double creep;

    private static Vec3 feet() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? anchor : mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    /** Nobody else in the fight, and long enough since the last shot. */
    private static boolean mayFinish(Minecraft mc, Vec3 at) {
        LivingEntity t = nearestLiving(mc, at);
        return !CameraDirector.crowded(t == null ? -1 : t.getId()) && CameraDirector.takeShot();
    }

    private static void begin(Vec3 at, Minecraft mc) {
        anchor = at;
        lastTarget = null;
        LivingEntity t = nearestLiving(mc, at);
        targetId = t != null ? t.getId() : -1;
        along = Shots.flatDir(mc.player.position(), at);
        side = Shots.perpendicular(along, 1);
    }

    private static void restart() {
        since = FxClock.nanos();
    }

    @Nullable
    private static LivingEntity nearestLiving(Minecraft mc, Vec3 at) {
        LivingEntity best = null;
        double bd = 4.0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e == mc.player || !le.isAlive()) continue;
            double d = e.getBoundingBox().getCenter().distanceToSqr(at);
            if (d < bd) {
                bd = d;
                best = le;
            }
        }
        return best;
    }

    private static Vec3 target() {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(targetId);
        if (e != null && !e.isRemoved()) {
            lastTarget = e.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(0, e.getBbHeight() * 0.55, 0);
        }
        return lastTarget != null ? lastTarget : anchor;
    }

    public static boolean active() {
        return since != 0 && CameraDirector.shots();
    }

    /** Ends it (its time is up, or it was interrupted: she was hit, died, or the target is gone). */
    public static void tick(Minecraft mc) {
        if (since == 0) return;
        double ms = (FxClock.nanos() - since) / 1e6;
        Entity t = mc.level == null ? null : mc.level.getEntity(targetId);
        boolean targetGone = targetId >= 0 && (t == null || t.isRemoved()) && kind != 2 && kind != 4;
        boolean hurt = mc.player != null && mc.player.hurtTime > 0 && ms > 60 && kind < 4;
        if (ms > lengthMs || mc.player == null || !mc.player.isAlive() || hurt || targetGone) stop();
    }

    public static void stop() {
        since = 0;
        kind = 0;
        seq = null;
    }

    /** {x, y, z, yaw, pitch}, or null when not in use. */
    @Nullable
    public static double[] apply(Vec3 vanillaPos, float vanillaYaw, float vanillaPitch) {
        if (!active() || seq == null) return waiting(vanillaYaw, vanillaPitch);
        Frame f = seq.at((FxClock.nanos() - since) / 1e6);
        return f == null ? null : f.array();
    }

    /** Tests: which cinematic is running (0 none). */
    public static int running() {
        return since == 0 ? 0 : kind;
    }
}
