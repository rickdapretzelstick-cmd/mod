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
import dev.rick.jjk.core.hitbox.HitShape;
import dev.rick.jjk.core.hitbox.HitboxQuery;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 1 · Scabbard. She has no technique to throw, only the sheath:
 * <ul>
 *   <li>Alone, <b>Scabbard Toss</b>: the scabbard flies about 12 blocks and staggers the first one it meets (3),
 *       interrupting them, then comes back to her hand.</li>
 *   <li>In the stance with nobody inside, <b>Scabbard Lure</b>: thrown at the crosshair target, it yanks them just
 *       inside the circle. The stance stays up, so it sets up a Perfect Draw.</li>
 *   <li>In the stance with someone inside, <b>Rising Draw</b>: an upward draw that launches them (7), and she leaps
 *       after them for the air combo.</li>
 * </ul>
 */
public final class ScabbardAbility extends Ability {
    public static final String ID = "scabbard";
    public static final String RISING = "rising_draw";

    public ScabbardAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return MiwaCombat.cfg().scabbardCost;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return MiwaCombat.cfg().scabbardCooldown;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable String checkActivation(AbilityContext ctx) {
        return MiwaState.of(ctx.user()).scabbardOut ? "scabbard_out" : null;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        return new Toss(this, ctx, Aim.target(ctx.user(), cfg.tossRange, 10, ctx.targetHint()), cfg.tossRange, null);
    }

    /** The stance's lure: thrown from the stance, it brings its target to the circle's edge. */
    static Toss lure(AbilityContext ctx, SimpleDomainAbility.Instance stance) {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        return new Toss(ctx.caster().character().ability(ctx.slot()), ctx, Aim.target(ctx.user(), cfg.lureRange, 12, ctx.targetHint()), cfg.lureRange, stance);
    }

    static Rising rising(AbilityContext ctx, LivingEntity target) {
        return new Rising(ctx.caster().character().ability(ctx.slot()), ctx, target);
    }

    /** The scabbard in flight: a point moving along a line, checked each tick (no entity). */
    public static final class Toss extends AbilityInstance {
        private static final int WINDUP = 3;
        private final double range;
        @Nullable private final LivingEntity aimed;
        @Nullable private final SimpleDomainAbility.Instance stance;
        private Vec3 pos;
        private Vec3 dir;
        private double travelled;
        private int returnAt = -1;
        @Nullable private LivingEntity pulling;
        private int pullUntil = -1;

        Toss(Ability ability, AbilityContext ctx, @Nullable LivingEntity aimed, double range, @Nullable SimpleDomainAbility.Instance stance) {
            super(ability, ctx);
            this.aimed = aimed;
            this.range = range;
            this.stance = stance;
            pos = user.getEyePosition().add(0, -0.25, 0);
            dir = aimed != null ? aimed.getBoundingBox().getCenter().subtract(pos).normalize() : user.getLookAngle();
        }

        @Override
        public void start() {
            MiwaState.of(user).scabbardOut = true;
            // The sword comes out as the sheath leaves her hip.
            MiwaCombat.drawKatana(user);
            Statuses.apply(user, CombatStatus.SCABBARD_OUT, 200);
            // From the stance the throw is a flick of the left hand: her feet and her right hand stay where they are.
            if (stance == null) Anim.play(user, "miwa_scabbard_throw");
            setPhase(0, WINDUP + 20);
            Fx.play(level, "miwa_scabbard_throw", pos, dir, 1f, user.getId());
        }

        /** Exclusive only for the throw itself; the flight goes on while she acts. */
        @Override
        public boolean exclusive() {
            return stance == null && age < WINDUP + 2;
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (pulling != null) {
                pull(cfg);
                return;
            }
            if (returnAt >= 0) {
                if (age >= returnAt) finish();
                return;
            }
            if (age < WINDUP) return;
            if (aimed != null && aimed.isAlive() && travelled < range * 0.8) {
                // A little homing: a thrown sheath, not a bullet, but it goes where she threw it.
                Vec3 want = aimed.getBoundingBox().getCenter().subtract(pos).normalize();
                dir = dir.add(want.subtract(dir).scale(0.35)).normalize();
            }
            Vec3 next = pos.add(dir.scale(cfg.scabbardSpeed));
            var clip = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
            boolean wall = clip.getType() != Type.MISS;
            Vec3 end = wall ? clip.getLocation() : next;
            List<LivingEntity> hits = HitboxQuery.targets(user, HitShape.capsule(pos, end, 0.45), 0.1, false);
            hits.remove(user);
            pos = end;
            travelled += cfg.scabbardSpeed;
            Fx.play(level, "miwa_scabbard", pos, dir, 1f, user.getId());
            if (!hits.isEmpty()) {
                land(cfg, hits.get(0));
                return;
            }
            if (wall || travelled >= range) comeBack(wall ? "miwa_scabbard_wall" : "");
        }

        private void land(JJKConfig.Miwa cfg, LivingEntity t) {
            boolean lure = stance != null && !stance.done();
            HitResult r = HakariCombat.hit(MiwaCombat.strike(user, ID, cfg.tossDamage, false).tag(AttackTag.PROJECTILE)
                    .origin(pos.subtract(dir)).knockback(Knockback.NONE).hitstun(lure ? cfg.lureStagger : cfg.tossStagger)
                    .fx("miwa_scabbard_hit", 1f).build(), t);
            if (lure && r.outcome().contacted()) {
                pulling = t;
                pullUntil = age + 5;
                Fx.play(level, "miwa_lure", t.getBoundingBox().getCenter(), dir.reverse(), 1f, user.getId());
                return;
            }
            comeBack("");
        }

        /** Scabbard Lure: drawn in across the edge of her circle. */
        private void pull(JJKConfig.Miwa cfg) {
            LivingEntity t = pulling;
            if (t == null || !t.isAlive() || age > pullUntil || stance == null) {
                pulling = null;
                comeBack("");
                return;
            }
            double edge = Math.max(0.8, stance.radius() - 0.9);
            Vec3 dest = user.position().add(MiwaCombat.toward(user, t).scale(edge));
            Vec3 d = dest.subtract(t.position());
            Statuses.apply(t, CombatStatus.PULLED, 2);
            Motion.set(t, new Vec3(d.x * 0.55, Math.max(-0.2, Math.min(0.3, d.y * 0.5)) + 0.04, d.z * 0.55));
            pos = t.getBoundingBox().getCenter();
            if (d.horizontalDistance() < 0.4) pullUntil = age;
        }

        private void comeBack(String fx) {
            if (!fx.isEmpty()) Fx.play(level, fx, pos, dir, 1f, user.getId());
            double back = pos.distanceTo(user.getEyePosition());
            returnAt = age + Math.max(2, (int) Math.ceil(back / 2.4));
            Fx.play(level, "miwa_scabbard_return", pos, dir, (float) returnAt - age, user.getId());
        }

        @Override
        public void end() {
            MiwaState.of(user).scabbardOut = false;
            Statuses.remove(user, CombatStatus.SCABBARD_OUT);
            if (user.isAlive()) Fx.play(level, "miwa_scabbard_catch", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
        }
    }

    /** Rising Draw: the stance's draw turned upward, and her leap after them. */
    public static final class Rising extends AbilityInstance {
        private final LivingEntity target;

        Rising(Ability ability, AbilityContext ctx, LivingEntity target) {
            super(ability, ctx);
            this.target = target;
        }

        @Override
        public void start() {
            HakariCombat.faceTowards(user, target.getBoundingBox().getCenter());
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_rising_draw");
            setPhase(0, 14);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (age == 2) {
                Vec3 f = MiwaCombat.toward(user, target);
                Fx.play(level, "miwa_rising", target.position().add(0, 0.6, 0), f, 1f, user.getId());
                if (MiwaCombat.finishable(target)) {
                    HakariCombat.execute(user, target, RISING, "miwa_finisher");
                } else {
                    HakariCombat.hit(MiwaCombat.strike(user, RISING, cfg.risingDamage, false).tag(AttackTag.OTG)
                            .knockback(Knockback.set(f.scale(0.12).add(0, 1.15, 0))).hitstun(26)
                            .status(CombatStatus.LAUNCHED, 30).fx("miwa_rising_hit", 1.2f).build(), target);
                }
                // After them: the air combo starts in the air beside them.
                Motion.set(user, f.scale(0.25).add(0, 0.95, 0));
            }
            if (age >= 12) finish();
        }
    }
}
