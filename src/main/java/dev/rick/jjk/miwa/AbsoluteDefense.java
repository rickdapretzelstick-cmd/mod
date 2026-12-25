package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.defense.DefenseLayer;
import dev.rick.jjk.core.defense.DefenseResult;
import dev.rick.jjk.core.defense.IncomingAttack;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.entity.HollowPurpleEntity;
import dev.rick.jjk.hakari.HakariCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * Absolute Batto Circle's defense: nothing that comes at her lands, with no timing needed. What she does about it depends on
 * what it is: a blow is parried, a thrown thing or a small beam goes back where it came from, a domain's sure-hit is turned
 * aside (a cut stored for each); an ultimate beam is caught on the blade ({@link AbsoluteDeflect}), and any other ultimate
 * is taken whole and returned ({@link AbsoluteReturn}). The world itself (a fall, the void) still hurts, and a grab that
 * strikes no blow still takes hold of her.
 */
public final class AbsoluteDefense implements DefenseLayer {
    private static final String SURE = "miwa_abs_sure", BEAM = "miwa_abs_beam", TAKE = "miwa_abs_take", THROWN = "miwa_abs_thrown",
            BLOW = "miwa_abs_blow", ASIDE = "miwa_abs_aside";
    /** The hits that are an ultimate beam's (its finisher's too), or Hollow Purple's. */
    private static final Set<String> BEAMS = Set.of("true_love_beam", "every_last_drop", "cursed_rifle_beam", "hollow_purple");

    @Override
    public String id() {
        return "miwa_absolute";
    }

    @Override
    public int priority() {
        return 68;
    }

    @Override
    public boolean isActive(LivingEntity defender) {
        MiwaState s = MiwaState.of(defender);
        return s.absolute || s.sentBack != null && defender.level().getGameTime() < s.sentBackUntil;
    }

    private static String source(IncomingAttack a) {
        return a.hit == null ? "" : a.hit.source;
    }

    /** A finisher on someone low: a blow like any other to her, however big its number. */
    private static boolean finisher(LivingEntity defender, IncomingAttack a) {
        return a.has(AttackTag.UNBLOCKABLE) && a.damage >= defender.getHealth() + defender.getMaxHealth() * 3;
    }

    @Override
    public DefenseResult intercept(LivingEntity defender, IncomingAttack a) {
        if (a.has(AttackTag.ENVIRONMENTAL) || a.attacker == null && a.direct == null || a.attacker == defender) return DefenseResult.PASS;
        MiwaState s = MiwaState.of(defender);
        String src = source(a);
        if (!s.absolute) return src.equals(s.sentBack) ? DefenseResult.negate(ASIDE) : DefenseResult.PASS;
        if (a.has(AttackTag.SURE_HIT)) return DefenseResult.negate(SURE);
        if (s.spending) return DefenseResult.negate(ASIDE);
        if (BEAMS.contains(src)) return DefenseResult.negate(a.attacker instanceof LivingEntity ? BEAM : ASIDE);
        if (a.has(AttackTag.ULTIMATE) && !finisher(defender, a)) return DefenseResult.negate(a.attacker instanceof LivingEntity ? TAKE : ASIDE);
        if (MiwaDefenses.thrown(a) || src.equals("granite_blast")) return DefenseResult.negate(THROWN);
        return DefenseResult.negate(BLOW);
    }

    @Override
    public void afterIntercept(LivingEntity user, IncomingAttack a, DefenseResult result) {
        AbilityCaster caster = Casters.getOrNull(user);
        if (caster == null || !(user.level() instanceof ServerLevel level)) return;
        MiwaState s = MiwaState.of(user);
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        Vec3 at = user.position().add(0, 1.2, 0);
        LivingEntity attacker = a.attacker instanceof LivingEntity le ? le : null;
        switch (result.reason()) {
            case SURE -> {
                Fx.play(level, "miwa_simple_domain", user.position().add(0, 0.2, 0), Vec3.ZERO, 1f, user.getId());
                AbsoluteBattoAbility.store(user);
            }
            case BEAM, TAKE -> {
                Ability g = caster.character() == null ? null : caster.character().ability(AbilitySlot.ULTIMATE, MiwaCharacter.BATTO);
                if (g == null || attacker == null) return;
                AbilityContext ctx = new AbilityContext(caster, user, level, AbilitySlot.ULTIMATE, 0, 0, attacker);
                float damage = Math.min(a.damage, user.getMaxHealth());
                // Whatever of the same ultimate is still on its way is turned aside as well, even after the circle is gone.
                s.sentBack = source(a);
                s.sentBackUntil = level.getGameTime() + 80;
                if (result.reason().equals(BEAM)) {
                    caster.begin(new AbsoluteDeflect(g, ctx, attacker, source(a), damage, a.origin, a.direct instanceof HollowPurpleEntity p ? p : null));
                } else {
                    caster.begin(new AbsoluteReturn(g, ctx, attacker, damage));
                }
            }
            case THROWN -> {
                answer(caster, a.origin);
                boolean thing = a.direct != null && !(a.direct instanceof LivingEntity);
                if (thing) {
                    MiwaCombat.reflect(user, a.direct, a.attacker);
                } else if (attacker != null) {
                    // A beam or a shot with nothing to catch: straight back up its own line, as hard as it came.
                    Vec3 dir = attacker.getBoundingBox().getCenter().subtract(at);
                    Fx.play(level, "miwa_bounce", at, dir, 1f, user.getId());
                    HakariCombat.hit(MiwaCombat.strike(user, "absolute_bounce", a.damage, false).tag(AttackTag.PROJECTILE).noComboScaling().hitstun(10)
                            .knockback(Knockback.directional(dir.normalize(), 0.5, 0.15)).fx("miwa_draw_hit", 1f).build(), attacker);
                }
                Fx.play(level, "miwa_reflect", thing ? a.direct.position() : at, HakariCombat.flat(user), 1f, user.getId());
                AbsoluteBattoAbility.store(user);
            }
            case BLOW -> {
                answer(caster, a.origin);
                Fx.play(level, "miwa_parry", at, HakariCombat.flat(user), 1f, user.getId());
                if (attacker != null && attacker.distanceTo(user) < 7) {
                    Statuses.apply(attacker, CombatStatus.GUARD_BROKEN, cfg.absStagger);
                    dev.rick.jjk.util.Motion.set(attacker, MiwaCombat.toward(user, attacker).scale(0.4).add(0, 0.1, 0));
                }
                AbsoluteBattoAbility.store(user);
            }
            default -> { }
        }
    }

    /** The blade comes up to meet it, if her hands are free (a move under way isn't broken off). */
    private static void answer(AbilityCaster caster, Vec3 from) {
        if (caster.cast() != null) return;
        HakariCombat.faceTowards(caster.owner, from);
        Anim.play(caster.owner, "miwa_abs_cut");
    }
}
