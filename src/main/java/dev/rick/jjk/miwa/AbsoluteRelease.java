package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.hitbox.HitShape;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Absolute Batto Circle let go: a dead-still beat (the warning), then every cut at once. In the open it goes through
 * everyone in the ring; inside a domain she runs its owner down wherever they stand in it. It is no sure-hit: a guard
 * holds a small one (enough cuts break it), and i-frames avoid it.
 */
final class AbsoluteRelease extends AbsoluteSpend {
    static final String ID = "absolute_release";
    private double radius;
    @Nullable private LivingEntity owner;
    private int cutAt = -1;

    AbsoluteRelease(Ability ability, AbilityContext ctx) {
        super(ability, ctx, true);
    }

    @Override
    public void start() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        radius = MiwaState.of(user).absRadius;
        DomainInstance d = AbsoluteBattoAbility.domain(user);
        owner = d == null ? null : d.owner;
        Anim.play(user, "miwa_abs_release_prep");
        setPhase(0, cfg.absReleasePrep);
        fx("miwa_abs_warn", user.position().add(0, 0.1, 0), new Vec3(cuts, 0, 0), (float) radius);
    }

    @Override
    public void tick() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        if (cutAt >= 0) {
            plant();
            if (age == cutAt + 14) noto();
            if (age >= cutAt + 18) finish();
            return;
        }
        if (age < cfg.absReleasePrep) {
            plant();
            return;
        }
        if (!valid(owner)) {
            cutAt = age;
            Anim.play(user, "miwa_abs_release");
            ring(cfg);
            return;
        }
        if (age == cfg.absReleasePrep) {
            Anim.play(user, "miwa_abs_dash");
            setPhase(1, cfg.absDashTicks);
            fx("miwa_abs_dash", user.position().add(0, 0.9, 0), toward(owner), 1f);
        }
        boolean there = chase(owner, cfg.absDashSpeed);
        if (!there && age < cfg.absReleasePrep + cfg.absDashTicks) return;
        cutAt = age;
        boolean reach = there || arrive(owner);
        plant();
        face(owner);
        MiwaCombat.drawKatana(user);
        Anim.play(user, "miwa_abs_draw");
        fx("miwa_abs_release", user.position().add(0, 1.0, 0), new Vec3(cuts, 3.4, 1), 1f);
        if (reach) cutOne(owner, 4.0, t -> blow(cfg, t));
        confirm();
    }

    private void ring(JJKConfig.Miwa cfg) {
        MiwaCombat.drawKatana(user);
        fx("miwa_abs_release", user.position().add(0, 1.0, 0), new Vec3(cuts, radius, 0), 1f);
        Vec3 c = user.position();
        AABB box = new AABB(c.x - radius - 1, c.y - cfg.circleBelow, c.z - radius - 1, c.x + radius + 1, c.y + cfg.circleAbove, c.z + radius + 1);
        var in = MiwaCombat.inCircle(user, radius, cfg.circleBelow, cfg.circleAbove);
        cut(HitShape.box(box), t -> blow(cfg, t), in::contains);
        confirm();
    }

    private Hit.Builder blow(JJKConfig.Miwa cfg, LivingEntity t) {
        Hit.Builder b = AbsoluteBattoAbility.blow(user, t, ID, cfg.absReleaseDamage, cuts).guardDamage(4).hitstun(24)
                .knockback(Knockback.directional(MiwaCombat.toward(user, t), 0.9, 0.35)).fx("miwa_abs_hit", 1.5f);
        if (cuts >= cfg.absGuardBreakCuts) b.tag(AttackTag.GUARD_BREAK);
        return b;
    }

    private void confirm() {
        if (!landed) return;
        Vec3 at = connectedWith.get(0).getBoundingBox().getCenter();
        fx("miwa_perfect_confirm", at, facing(), 1f);
        fx("miwa_abs_land", at, facing(), Math.min(1f, 0.55f + 0.08f * cuts));
    }
}
