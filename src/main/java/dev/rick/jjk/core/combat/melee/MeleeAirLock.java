package dev.rick.jjk.core.combat.melee;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.util.Motion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The air lock, for every character. Air attacks don't hang anyone in the air; instead, the first air M1 with an
 * airborne foe in reach (both off the ground: launched, jumping, falling) snaps the attacker level with them, square in front, and holds the two still in the air for
 * {@code airLockTicks}. Every swing after holds them that long again; the chain's last swing (a downslam, since the
 * attacker is still airborne) lets go and brings them down. Using any move, being hit, the foe dying or getting away, or
 * the time running out lets go too.
 */
public final class MeleeAirLock {
    private MeleeAirLock() {}

    /** A swing has started: maybe begins, renews or ends the attacker's air lock. */
    static void onSwing(LivingEntity user, MeleeState m, MeleeMove move, ServerLevel level) {
        if (move.id().equals("downslam")) {
            // The last swing: let go, and it brings them both down.
            m.lockTarget = null;
            return;
        }
        if (!move.id().startsWith("air_")) return;
        JJKConfig.Melee cfg = JJKConfig.get().melee;
        long now = level.getGameTime();
        if (m.lockTarget != null) {
            m.lockUntil = now + cfg.airLockTicks;
            return;
        }
        LivingEntity foe = foeInReach(user, cfg.airLockReach);
        if (foe == null) return;
        Vec3 dir = new Vec3(foe.getX() - user.getX(), 0, foe.getZ() - user.getZ());
        dir = dir.lengthSqr() < 1e-4 ? flatLook(user) : dir.normalize();
        Vec3 dest = foe.position().subtract(dir.scale(1.4 + foe.getBbWidth() * 0.5));
        if (!level.noCollision(user, user.getDimensions(user.getPose()).makeBoundingBox(dest))) dest = user.position();
        float yaw = (float) Math.toDegrees(Math.atan2(dir.z, dir.x)) - 90f;
        teleport(user, dest, yaw);
        m.lockTarget = foe;
        m.lockUntil = now + cfg.airLockTicks;
        Fx.play(level, "air_lock", foe.getBoundingBox().getCenter(), dir, 1f, user.getId());
    }

    /** Holds the lock still, or lets go (called every tick from the attacker's melee state). */
    static void tick(AbilityCaster caster, MeleeState m) {
        LivingEntity foe = m.lockTarget;
        if (foe == null) return;
        LivingEntity u = caster.owner;
        boolean over = !u.isAlive() || u.isRemoved() || u.onGround() || u.level().getGameTime() > m.lockUntil
                || !foe.isAlive() || foe.isRemoved() || foe.level() != u.level() || foe.distanceTo(u) > 6
                || caster.cast() != null || Combat.has(u, CombatStatus.HITSTUN);
        if (over) {
            m.lockTarget = null;
            return;
        }
        for (LivingEntity x : new LivingEntity[] {u, foe}) {
            Motion.set(x, Vec3.ZERO);
            Statuses.apply(x, CombatStatus.HOVER, 3);
        }
    }

    /** Whether this fighter is holding someone in the air (tests, the HUD). */
    public static boolean locked(AbilityCaster caster) {
        return caster.melee.lockTarget != null;
    }

    @Nullable
    private static LivingEntity foeInReach(LivingEntity user, double reach) {
        Vec3 eye = user.getEyePosition();
        Vec3 look = user.getLookAngle();
        AABB box = user.getBoundingBox().inflate(reach);
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity t : user.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != user && e.isAlive())) {
            // Both must be airborne: a jump at someone standing on the ground is just an air swing.
            if (!Targeting.canTarget(user, t) || t.onGround()) continue;
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > reach + t.getBbWidth() * 0.5 || d < 1e-3) continue;
            // Roughly in front (a wide cone: the air is hard to aim in).
            if (to.dot(look) / d < 0.2) continue;
            if (d < bd) {
                bd = d;
                best = t;
            }
        }
        return best;
    }

    private static Vec3 flatLook(LivingEntity user) {
        Vec3 l = user.getLookAngle();
        Vec3 h = new Vec3(l.x, 0, l.z);
        return h.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : h.normalize();
    }

    private static void teleport(LivingEntity user, Vec3 dest, float yaw) {
        if (user instanceof ServerPlayer sp) {
            sp.teleportTo(sp.level(), dest.x, dest.y, dest.z, java.util.Set.of(), yaw, sp.getXRot(), false);
            return;
        }
        user.teleportTo(dest.x, dest.y, dest.z);
        user.setYRot(yaw);
        user.setYHeadRot(yaw);
        user.setYBodyRot(yaw);
    }
}
