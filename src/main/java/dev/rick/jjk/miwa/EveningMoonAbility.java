package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;

import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.hitbox.HitboxQuery;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 2 · Evening Moon Sword Drawing (New Shadow Style: Iai, Yūzuki). She drops low and slips whichever way she is moving
 * (toward them with no input); melee and projectiles pass over her while she does ({@link MiwaDefenses}). From the crouch
 * the sword is drawn only part of the way and is home again at once: a low crescent of light at the flash, and the cut
 * itself lands on the click, a moment later. It comes in under a guard (it wears it hard) and leaves them open for 1 or 3.
 * A miss leaves her down in the crouch for a moment.
 */
final class EveningMoonAbility {
    static final String ID = "evening_moon";

    private EveningMoonAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.moonCooldown, Instance::new);
    }

    static final class Instance extends MiwaMove {
        @Nullable private final LivingEntity target;
        private final Vec3 dir;
        private final String clip;
        /** Whom the flash passed through: the cut is theirs on the click. */
        private final List<LivingEntity> crossed = new ArrayList<>();
        /** Whether the slip is toward the target: then it eases off a sword's reach from them. */
        private final boolean at;
        private int endAt;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            target = Aim.target(ctx.user(), cfg.moonSlip + cfg.moonReach + 1, 20, ctx.targetHint());
            Vec3 d = ctx.hasMovementInput() ? ctx.inputDirection() : target != null ? MiwaCombat.toward(ctx.user(), target) : HakariCombat.flat(ctx.user());
            Vec3 f = new Vec3(d.x, 0, d.z);
            dir = f.lengthSqr() < 1e-4 ? HakariCombat.flat(ctx.user()) : f.normalize();
            at = target != null && dir.dot(MiwaCombat.toward(ctx.user(), target)) > 0.5;
            clip = "miwa_moon_" + (ctx.strafe() > 0.01f ? "left" : ctx.strafe() < -0.01f ? "right" : ctx.forward() < -0.01f ? "back" : "forward");
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            MiwaCombat.sheathe(user);
            MiwaState s = MiwaState.of(user);
            s.stepUntil = level.getGameTime() + cfg.moonFlashTick;
            s.stepDodged = false;
            if (valid(target)) face(target);
            Anim.play(user, clip);
            setPhase(0, cfg.moonClickTick);
            endAt = cfg.moonMissEnd;
            fx("miwa_moon_slip", user.position().add(0, 0.9, 0), dir, 1f);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (age < cfg.moonFlashTick) {
                // The slip, quick and then settling into the crouch.
                double pace = cfg.moonSlip / 4.0;
                if (at && valid(target)) pace = Math.min(pace, (target.distanceTo(user) - 2.3) * 0.45);
                if (age <= 4 && pace > 0.05) drive(dir, pace);
                else plant();
                if (valid(target)) face(target);
                return;
            }
            plant();
            if (age == cfg.moonFlashTick) {
                if (valid(target) && target.distanceTo(user) < cfg.moonReach + 2) face(target);
                fx("miwa_moon", user.position().add(0, 0.85, 0), facing(), (float) cfg.moonReach);
                for (LivingEntity t : HitboxQuery.targets(user, sweep(cfg.moonReach, 4.2), 0.15, true)) {
                    if (t != user && MiwaCombat.canTarget(user, t)) crossed.add(t);
                }
            }
            if (age == cfg.moonClickTick) {
                fx("miwa_moon_click", user.position().add(0, 0.9, 0), facing(), crossed.isEmpty() ? 0f : 1f);
                for (LivingEntity t : crossed) {
                    HitResult r = cutOne(t, cfg.moonReach + 2.5, v -> MiwaCombat.strike(user, ID, cfg.moonDamage, false)
                            .guardDamage(cfg.moonGuardDamage).hitstun(cfg.moonStagger).knockback(Knockback.HOLD).fx("miwa_moon_hit", 1.1f));
                    if (r != null && r.connected()) endAt = cfg.moonHitEnd;
                }
            }
            if (age >= endAt) finish();
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
