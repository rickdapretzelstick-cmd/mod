package dev.rick.jjk.core.ability.common;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.defense.DefenseLayer;
import dev.rick.jjk.core.defense.DefenseResult;
import dev.rick.jjk.core.defense.IncomingAttack;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.util.Motion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Physical guard. Frontal melee is blocked (guard wears down per hit), techniques are halved,
 * guard-break attacks shatter it, and blocking in the first few ticks is a parry that stuns the attacker.
 */
public final class GuardDefense implements DefenseLayer {
    @Override
    public String id() {
        return "guard";
    }

    @Override
    public int priority() {
        return 50;
    }

    @Override
    public boolean isActive(LivingEntity defender) {
        return Combat.isGuarding(defender);
    }

    @Override
    public DefenseResult intercept(LivingEntity defender, IncomingAttack attack) {
        if (attack.has(AttackTag.SURE_HIT) || attack.has(AttackTag.UNBLOCKABLE) || attack.has(AttackTag.ENVIRONMENTAL)) return DefenseResult.PASS;
        Vec3 from = attack.directionFromTarget();
        Vec3 look = defender.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0, look.z);
        if (!attack.has(AttackTag.BLOCKABLE_360) && from.lengthSqr() > 1e-4 && flatLook.lengthSqr() > 1e-4 && from.normalize().dot(flatLook.normalize()) < -0.1) {
            return DefenseResult.PASS; // hit from behind
        }
        JJKConfig.Guard cfg = JJKConfig.get().guard;
        CombatState state = Combat.state(defender);
        if (attack.has(AttackTag.GUARD_BREAK)) return new DefenseResult(DefenseResult.Kind.BREAK, 1f, "guard_break");
        long now = defender.level().getGameTime();
        if (attack.has(AttackTag.MELEE) && now - state.guardStartTime() <= cfg.perfectBlockWindow) {
            return new DefenseResult(DefenseResult.Kind.PARRY, 0f, "parry");
        }
        int wear = attack.hit != null ? attack.hit.guardDamage : 1;
        if (!attack.has(AttackTag.MELEE)) wear = 2;
        if (state.guardHitsTaken() + wear >= cfg.maxGuardHits) return new DefenseResult(DefenseResult.Kind.BREAK, 1f, "guard_worn");
        return DefenseResult.block(attack.has(AttackTag.MELEE) ? 0f : cfg.blockedTechniqueDamageScale);
    }

    /** How hard a blow drives the guard: 1 is an ordinary one. */
    private static float force(IncomingAttack attack) {
        if (attack.hit == null) return net.minecraft.util.Mth.clamp(0.6f + attack.damage * 0.05f, 0.6f, 1.6f);
        float f = 0.65f + attack.hit.hitstun * 0.025f + 0.3f * (attack.hit.guardDamage - 1);
        return net.minecraft.util.Mth.clamp(attack.has(AttackTag.MELEE) ? f : f + 0.25f, 0.6f, 1.7f);
    }

    /** The guard clip this fighter is holding, or null when it is a weapon's own (it has its own answer to a parry). */
    @org.jetbrains.annotations.Nullable
    private static String guardClip(LivingEntity e) {
        var caster = dev.rick.jjk.core.ability.Casters.getOrNull(e);
        return caster != null && caster.cast() instanceof GuardAbility.Raised g && !g.clip.equals("rf_guard") ? g.clip : null;
    }

    @Override
    public void afterIntercept(LivingEntity defender, IncomingAttack attack, DefenseResult result) {
        if (!(defender.level() instanceof ServerLevel level)) return;
        JJKConfig.Guard cfg = JJKConfig.get().guard;
        CombatState state = Combat.state(defender);
        Vec3 fxPos = defender.getEyePosition().add(defender.getLookAngle().scale(0.6)).subtract(0, 0.4, 0);
        // The blow lands on the side of the guard it came from.
        Vec3 from = attack.directionFromTarget();
        Vec3 look = defender.getLookAngle();
        if (from.lengthSqr() > 1e-4) {
            from = from.normalize();
            fxPos = defender.getEyePosition().add(look.scale(0.22)).add(from.scale(0.33)).subtract(0, 0.4, 0);
        }
        float force = force(attack);
        switch (result.kind()) {
            case BLOCK -> {
                if (defender instanceof net.minecraft.server.level.ServerPlayer sp && dev.rick.jjk.progression.tool.rifle.RifleServer.wielding(sp)) {
                    dev.rick.jjk.progression.tool.rifle.RifleServer.guardImpact(sp, false);
                }
                state.addGuardHit();
                if (attack.hit != null && attack.hit.guardDamage > 1) for (int i = 1; i < attack.hit.guardDamage; i++) state.addGuardHit();
                Fx.play(level, "block", fxPos, from.lengthSqr() > 1e-4 ? from : look, force, defender.getId());
                Fx.play(level, "guarded", fxPos, from.scale(-force), state.guardHitsTaken() / (float) Math.max(1, cfg.maxGuardHits - 1), defender.getId());
            }
            case PARRY -> {
                if (defender instanceof net.minecraft.server.level.ServerPlayer sp && dev.rick.jjk.progression.tool.rifle.RifleServer.wielding(sp)) {
                    dev.rick.jjk.progression.tool.rifle.RifleServer.guardImpact(sp, true);
                }
                Fx.play(level, "parry", fxPos, defender.getLookAngle(), 1f, defender.getId());
                // Struck aside, toward the side it came from (from straight ahead, either).
                if (guardClip(defender) != null) {
                    double left = from.x * look.z - from.z * look.x;
                    boolean l = Math.abs(left) > 0.12 ? left > 0 : defender.getRandom().nextBoolean();
                    dev.rick.jjk.core.anim.Anim.play(defender, guardClip(defender) + (l ? "_parry_l" : "_parry_r"));
                }
                Fx.play(level, "guarded", fxPos, from.scale(-0.35), 0f, defender.getId());
                if (attack.attacker instanceof LivingEntity a) {
                    Statuses.apply(a, CombatStatus.GUARD_BROKEN, cfg.parryStun);
                    Vec3 push = a.position().subtract(defender.position());
                    Motion.set(a, new Vec3(push.x, 0, push.z).normalize().scale(0.6).add(0, 0.15, 0));
                }
                state.resetGuard();
            }
            case BREAK -> {
                state.stopGuard();
                state.resetGuard();
                Statuses.apply(defender, CombatStatus.GUARD_BROKEN, cfg.guardBreakStun);
                Fx.play(level, "guard_break", fxPos, defender.getLookAngle(), 1f, defender.getId());
                Fx.shake(level, defender.position(), 8, 0.6f, 8);
            }
            default -> {}
        }
    }
}
