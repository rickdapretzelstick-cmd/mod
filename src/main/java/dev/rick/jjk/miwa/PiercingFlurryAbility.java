package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 4 · Piercing Flurry: a blur of thrusts that hold them in front of her and chew through a guard (two guard hits each).
 * The last thrust buries the blade, both of them locked for a beat, and she plants her foot on their chest and kicks
 * them off her sword into a long knockdown, then sheathes it with a click. From the stance: nine thrusts and a long
 * launch; alone: a small lunge, five thrusts and a shorter kick.
 */
public final class PiercingFlurryAbility extends Ability {
    public static final String ID = "piercing_flurry";
    public static final String BURY = "piercing_flurry_bury";
    public static final String KICK = "piercing_flurry_kick";

    public PiercingFlurryAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return MiwaCombat.cfg().flurryCost;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return MiwaCombat.cfg().flurryCooldown;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Instance(this, ctx, Aim.target(ctx.user(), 4.5, 14, ctx.targetHint()), false);
    }

    static Instance stanceForm(AbilityContext ctx, LivingEntity target) {
        return new Instance(ctx.caster().character().ability(ctx.slot()), ctx, target, true);
    }

    public static final class Instance extends AbilityInstance {
        private static final int START = 4;
        private final boolean full;
        private final int thrusts;
        @Nullable private LivingEntity target;
        private int thrown;
        private int buryAt = -1, kickAt = -1, sheatheAt = -1, endAt = -1;
        /** Kicked off the blade and still in the air: the landing is a long knockdown. */
        @Nullable private LivingEntity kicked;

        Instance(Ability ability, AbilityContext ctx, @Nullable LivingEntity target, boolean full) {
            super(ability, ctx);
            this.target = target;
            this.full = full;
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            thrusts = full ? cfg.flurryThrusts : cfg.flurryShortThrusts;
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) HakariCombat.faceTowards(user, target.getBoundingBox().getCenter());
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_flurry");
            setPhase(0, START + thrusts * cfg.flurryInterval + 20);
            // Alone she lunges in to reach them.
            if (!full) HakariCombat.drive(user, HakariCombat.flat(user), 0.75);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (kicked != null && age > kickAt + 2 && kicked.onGround()) {
                if (kicked.isAlive()) Statuses.apply(kicked, CombatStatus.KNOCKDOWN, cfg.kickKnockdown);
                kicked = null;
            }
            if (endAt >= 0) {
                if (age >= endAt) finish();
                return;
            }
            if (age >= 3) Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
            if (buryAt < 0 && kickAt < 0) {
                if (age >= START && (age - START) % cfg.flurryInterval == 0) thrust(cfg);
                return;
            }
            if (age == buryAt) bury(cfg);
            if (age == kickAt) kick(cfg);
            if (age == sheatheAt) {
                MiwaCombat.sheathe(user);
                Fx.play(level, "miwa_sheath", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
                endAt = age + 10;
            }
        }

        private void thrust(JJKConfig.Miwa cfg) {
            if (target == null || !target.isAlive()) target = HakariCombat.firstInFront(user, 2.6, 1.6, 2.2);
            Vec3 f = HakariCombat.flat(user);
            Fx.play(level, "miwa_thrust", user.getEyePosition().add(0, -0.35, 0).add(f.scale(0.6)), f, thrown, user.getId());
            if (target != null && target.distanceTo(user) < 3.4) {
                hold(target, f);
                HakariCombat.hit(MiwaCombat.strike(user, ID, cfg.thrustDamage, false).guardDamage(cfg.thrustGuardDamage)
                        .knockback(Knockback.HOLD).hitstun(cfg.flurryInterval * 3 + 4).fx("miwa_thrust_hit", 1f).build(), target);
            }
            thrown++;
            if (thrown >= thrusts) {
                buryAt = age + cfg.flurryInterval + 1;
                setPhase(1, 16);
            }
        }

        /** Keeps them on the end of the blade, just in front of her. */
        private void hold(LivingEntity t, Vec3 f) {
            Vec3 at = user.position().add(f.scale(1.5));
            Vec3 d = at.subtract(t.position());
            Motion.set(t, new Vec3(d.x * 0.6, Math.min(0.05, t.getDeltaMovement().y), d.z * 0.6));
        }

        private void bury(JJKConfig.Miwa cfg) {
            kickAt = age + 4;
            if (target == null || !target.isAlive() || target.distanceTo(user) > 3.6) {
                kickAt = age + 2;
                return;
            }
            Vec3 f = HakariCombat.flat(user);
            hold(target, f);
            HitResult r = HakariCombat.hit(MiwaCombat.strike(user, BURY, cfg.buryDamage, false).guardDamage(cfg.thrustGuardDamage * 2)
                    .knockback(Knockback.HOLD).hitstun(12).status(CombatStatus.GRABBED, 3).fx("miwa_bury", 1.2f).build(), target);
            if (!r.connected()) return;
            // Locked together for a beat: the blade is in them.
            Statuses.apply(user, CombatStatus.MELEE_ARMOR, 6);
            dev.rick.jjk.core.fx.BlackFlash.hold(level, user, target, cfg.buryHitStop);
        }

        /** Her foot on their chest: kicked off the blade. */
        private void kick(JJKConfig.Miwa cfg) {
            Anim.play(user, "miwa_flurry_kick");
            sheatheAt = age + 8;
            setPhase(2, 14);
            LivingEntity t = target;
            if (t == null || !t.isAlive() || t.distanceTo(user) > 3.8) return;
            Vec3 f = MiwaCombat.toward(user, t);
            Fx.play(level, "miwa_kick", t.getBoundingBox().getCenter(), f, full ? 1.3f : 1f, user.getId());
            if (full && MiwaCombat.finishable(t)) {
                HakariCombat.execute(user, t, KICK, "miwa_finisher");
                return;
            }
            double launch = full ? cfg.kickLaunch : cfg.kickShortLaunch;
            HakariCombat.hit(MiwaCombat.strike(user, KICK, cfg.kickDamage, false).tag(AttackTag.HEAVY)
                    .knockback(Knockback.set(f.scale(launch).add(0, 0.35, 0))).hitstun(24)
                    .status(CombatStatus.LAUNCHED, 20)
                    .fx("miwa_kick_hit", full ? 1.4f : 1.1f).noComboScaling().build(), t);
            kicked = t;
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
