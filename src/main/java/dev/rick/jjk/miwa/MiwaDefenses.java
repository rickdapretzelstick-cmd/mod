package dev.rick.jjk.miwa;

import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.defense.DefenseLayer;
import dev.rick.jjk.core.defense.DefenseResult;
import dev.rick.jjk.core.defense.IncomingAttack;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.entity.TechniqueEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Miwa's defenses: Batto Circle's parry window and its Simple Domain, and Iai Step's pass-through. */
public final class MiwaDefenses {
    private MiwaDefenses() {}

    /** Domain sure-hits, ultimates (beams, Hollow Purple) and the world itself are never parried or dodged. */
    static boolean untouchable(IncomingAttack a) {
        return a.has(AttackTag.SURE_HIT) || a.has(AttackTag.ENVIRONMENTAL) || a.has(AttackTag.ULTIMATE);
    }

    static boolean thrown(IncomingAttack a) {
        return a.has(AttackTag.PROJECTILE) && !a.has(AttackTag.MELEE) || a.direct instanceof Projectile
                || a.direct instanceof TechniqueEntity && !a.has(AttackTag.MELEE);
    }

    static boolean blow(IncomingAttack a) {
        return a.has(AttackTag.MELEE) || a.has(AttackTag.TECHNIQUE) && a.attacker == a.direct
                || a.vanillaSource != null && a.direct == a.attacker;
    }

    /** R in the stance: a blow is negated (and answered), a thrown thing cut out of the air and sent back. */
    public static final class Parry implements DefenseLayer {
        @Override
        public String id() {
            return "miwa_parry";
        }

        @Override
        public int priority() {
            return 66;
        }

        @Override
        public boolean isActive(LivingEntity defender) {
            return BattoParryAbility.open(defender);
        }

        @Override
        public DefenseResult intercept(LivingEntity defender, IncomingAttack attack) {
            if (untouchable(attack)) return DefenseResult.PASS;
            if (thrown(attack)) return DefenseResult.negate("miwa_reflect");
            if (blow(attack)) return DefenseResult.negate("miwa_parry");
            return DefenseResult.PASS;
        }

        @Override
        public void afterIntercept(LivingEntity defender, IncomingAttack attack, DefenseResult result) {
            BattoParryAbility.caught(defender, attack.attacker, attack.direct, "miwa_reflect".equals(result.reason()));
        }
    }

    /**
     * Batto Circle is a Simple Domain: a domain's sure-hit that reaches her inside it is neutralised, for
     * {@code sureHitCost} cursed energy each. When she can't pay, the circle breaks (its cooldown starts) and the hit
     * lands. Only the sure-hit's guarantee is answered: anything else that would hit her still does.
     */
    public static final class SimpleDomain implements DefenseLayer {
        @Override
        public String id() {
            return "miwa_simple_domain";
        }

        @Override
        public int priority() {
            return 67;
        }

        @Override
        public boolean isActive(LivingEntity defender) {
            return MiwaState.of(defender).batto;
        }

        @Override
        public DefenseResult intercept(LivingEntity defender, IncomingAttack attack) {
            if (!attack.has(AttackTag.SURE_HIT)) return DefenseResult.PASS;
            AbilityCaster c = Casters.getOrNull(defender);
            if (c == null) return DefenseResult.PASS;
            if (!c.spend(MiwaCombat.cfg().sureHitCost)) {
                BattoCircleAbility.end(c, "broken");
                if (defender.level() instanceof ServerLevel sl) {
                    Fx.play(sl, "miwa_circle_break", defender.position().add(0, 0.2, 0), Vec3.ZERO, 1f, defender.getId());
                }
                return DefenseResult.PASS;
            }
            return DefenseResult.negate("miwa_simple_domain");
        }

        @Override
        public void afterIntercept(LivingEntity defender, IncomingAttack attack, DefenseResult result) {
            if (defender.level() instanceof ServerLevel sl) {
                Fx.play(sl, "miwa_simple_domain", defender.position().add(0, 0.2, 0), Vec3.ZERO, 1f, defender.getId());
            }
        }
    }

    /** Iai Step: melee and projectiles pass through her while she steps; the first one refunds the stance. */
    public static final class Step implements DefenseLayer {
        @Override
        public String id() {
            return "miwa_step";
        }

        @Override
        public int priority() {
            return 65;
        }

        @Override
        public boolean isActive(LivingEntity defender) {
            MiwaState s = MiwaState.of(defender);
            return defender.level().getGameTime() < s.stepUntil;
        }

        @Override
        public DefenseResult intercept(LivingEntity defender, IncomingAttack attack) {
            if (untouchable(attack) || attack.has(AttackTag.AREA)) return DefenseResult.PASS;
            if (thrown(attack) || blow(attack)) return DefenseResult.negate("miwa_step");
            return DefenseResult.PASS;
        }

        @Override
        public void afterIntercept(LivingEntity defender, IncomingAttack attack, DefenseResult result) {
            MiwaState s = MiwaState.of(defender);
            if (s.stepDodged) return;
            s.stepDodged = true;
            AbilityCaster c = Casters.getOrNull(defender);
            if (c != null) MiwaCombat.refund(c, MiwaCombat.cfg().refundStep);
            if (defender.level() instanceof ServerLevel sl) {
                Fx.play(sl, "miwa_step_dodge", defender.position().add(0, 1.0, 0), Vec3.ZERO, 1f, defender.getId());
            }
        }
    }
}
