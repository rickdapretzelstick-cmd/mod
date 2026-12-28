package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.camera.ShotSequence;
import dev.rick.jjk.client.camera.Shots;
import dev.rick.jjk.yuta.TrueLoveBeamProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The placed shots of the big moves (docs/CAMERA_PLAN.md, tier 3), on their user's own screen, for the part of the move
 * where there is nothing to aim: Hollow Purple as the two meet, Open as the flame is drawn, True Love Beam as Rika's jaws
 * open, Every Last Drop's charge, Ryu's exchanges once both are locked in them, Hakari's Jackpot. The view is back before
 * any of them is aimed, and at once if the player is hit, dies, or does anything else. (Black Flash and Miwa have their own.)
 */
public final class MoveCamera {
    private static long since;
    private static double lengthMs;
    private static int targetId = -1, hurtBefore;
    /** The clips it goes on through; any other ends it. */
    private static Set<String> through = Set.of();
    @Nullable private static ShotSequence seq;
    private static Vec3 ahead = new Vec3(0, 0, 1), side = new Vec3(1, 0, 0), target = Vec3.ZERO;

    private MoveCamera() {}

    /** The player's own body starts a clip. */
    public static void clip(String name) {
        if (since != 0 && !through.contains(name)) stop();
        if (BackfireCamera.active()) return;
        switch (name) {
            case "purple_fusion" -> {
                if (!begin(false)) return;
                run(new ShotSequence().then(k -> {
                    Vec3 eyes = feet().add(0, 1.6, 0);
                    Vec3 from = eyes.subtract(ahead.scale(1.7 - 0.35 * Shots.ease(k))).add(side.scale(1.0)).add(0, 0.3, 0);
                    return new Frame(Shots.clip(eyes, from), eyes.add(ahead.scale(1.4)).add(0, -0.25, 0));
                }, 720), Set.of(name));
            }
            case "open_clap" -> {
                if (!begin(false)) return;
                run(new ShotSequence()
                        // Low in front as the hands meet, then side-on as the flame is drawn out between them.
                        .then(k -> Shots.place(chest(), feet().add(ahead.scale(2.5 - 0.3 * k)).add(side.scale(0.8)).add(0, 0.35, 0)), 360)
                        .then(k -> Shots.place(chest().add(ahead.scale(0.3)), chest().add(side.scale(2.7 - 0.3 * k)).add(ahead.scale(0.9)).add(0, -0.45, 0)), 540),
                        Set.of(name, "open_draw"));
            }
            case "ryu_eld_charge" -> {
                if (!begin(false)) return;
                run(new ShotSequence().then(k -> Shots.place(chest().add(0, 0.15, 0),
                        feet().add(ahead.scale(3.4 - 0.9 * Shots.ease(k))).add(side.scale(1.2)).add(0, 0.35, 0)), 1200), Set.of(name));
            }
            case "ryu_dessert_flurry" -> {
                if (!begin(true)) return;
                run(new ShotSequence().then(k -> both(1, 2.7 - 0.4 * k, 0.1), 700).then(k -> both(-1, 2.4 - 0.2 * k, -0.35), 750), Set.of(name));
            }
            case "ryu_no_idea_exchange" -> {
                if (!begin(true)) return;
                run(new ShotSequence().then(k -> both(1, 2.8 - 0.4 * k, 0.2), 850).then(k -> both(-1, 2.4 - 0.2 * k, -0.35), 850), Set.of(name));
            }
            case "ryu_after_trade" -> {
                if (!begin(true)) return;
                run(new ShotSequence().then(k -> both(1, 2.6 + 0.8 * k, -0.4), 800), Set.of(name));
            }
            case "jackpot" -> {
                if (!begin(false)) return;
                run(new ShotSequence().then(k -> Shots.lowHero(feet(), feet().add(ahead), 3.0 - 0.4 * Shots.ease(k), 1.8), 900), Set.of(name));
            }
            default -> {}
        }
    }

    /** The player's own cast moves on to {@code phase}, {@code ticks} long. */
    public static void phase(String ability, int phase, int ticks) {
        // Rika has planted herself and the line is set: her jaws, until a second before it comes out of them.
        if (!ability.equals(dev.rick.jjk.yuta.TrueLoveBeamAbility.ID) || phase != 1 || ticks < 30 || !begin(false)) return;
        run(new ShotSequence().then(k -> {
            Vec3 mouth = feet().subtract(ahead.scale(TrueLoveBeamProfile.BEHIND - TrueLoveBeamProfile.MOUTH_FORWARD)).add(0, TrueLoveBeamProfile.MOUTH_UP, 0);
            // (Her jaws in the upper half: the middle of the screen has the charge bar on it.)
            return Shots.place(mouth.add(0, -0.9, 0), mouth.add(side.scale(4.6 - 0.8 * Shots.ease(k))).add(ahead.scale(3.2)).add(0, -1.1, 0));
        }, (ticks - 20) * 50.0), Set.of("yuta_beam_conjure"));
    }

    /** Takes the view if it may be taken now. {@code finisher}: only with nobody else in the fight. */
    private static boolean begin(boolean finisher) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || dev.rick.jjk.client.clash.BeamClashCamera.active() || BlackFlashCamera.running() || MiwaCamera.running() != 0) return false;
        Vec3 look = mc.player.getLookAngle();
        Vec3 flat = look.multiply(1, 0, 1);
        ahead = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, mc.player.getYRot()) : flat.normalize();
        side = Shots.perpendicular(ahead, 1);
        target = feet().add(ahead.scale(1.5)).add(0, 1.1, 0);
        targetId = -1;
        if (finisher) {
            double best = 16;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof LivingEntity le) || e == mc.player || !le.isAlive()) continue;
                double d = e.getBoundingBox().getCenter().distanceToSqr(target);
                if (d < best) {
                    best = d;
                    targetId = e.getId();
                }
            }
            if (CameraDirector.crowded(targetId)) return false;
        }
        return CameraDirector.takeShot();
    }

    private static void run(ShotSequence s, Set<String> clips) {
        Minecraft mc = Minecraft.getInstance();
        seq = s;
        lengthMs = Math.min(s.length(), dev.rick.jjk.client.camera.CameraLimits.SHOT_MS);
        through = clips;
        hurtBefore = mc.player == null ? 0 : mc.player.hurtTime;
        since = FxClock.nanos();
    }

    private static Vec3 feet() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? target : mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    private static Vec3 chest() {
        return feet().add(0, 1.2, 0);
    }

    /** Side-on to the two of them. */
    private static Frame both(int which, double spread, double height) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(targetId);
        if (e != null && !e.isRemoved()) target = e.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(0, e.getBbHeight() * 0.6, 0);
        return Shots.twoShot(chest(), target, which, spread, height);
    }

    public static boolean active() {
        return since != 0;
    }

    public static void tick(Minecraft mc) {
        if (since == 0) return;
        if (mc.player == null || !mc.player.isAlive() || (FxClock.nanos() - since) / 1e6 > lengthMs || !CameraDirector.shots()) {
            stop();
            return;
        }
        // Hit since it began (the exchanges cost their user health of their own: not a reason to look away).
        if (targetId < 0 && mc.player.hurtTime > hurtBefore) stop();
        hurtBefore = mc.player.hurtTime;
        // Thrown apart: the exchange is over.
        if (targetId >= 0 && target.distanceTo(chest()) > 5.5) stop();
    }

    public static void stop() {
        since = 0;
        seq = null;
    }

    /** {x, y, z, yaw, pitch}, or null when not in use. */
    @Nullable
    public static double[] apply(Vec3 vanillaPos, float vanillaYaw, float vanillaPitch) {
        if (since == 0 || seq == null) return null;
        Frame f = seq.at((FxClock.nanos() - since) / 1e6);
        return f == null ? null : f.array();
    }
}
