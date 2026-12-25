package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 1 in Absolute Batto Circle · Perfect Draw from across the field: locked on whoever she is looking at when it is
 * pressed, she is on them in a few ticks, following wherever they go, and the draw goes through any guard. Only i-frames
 * or a wall in the way save them. It spends every cut, landed or not.
 */
final class AbsoluteDraw extends AbsoluteSpend {
    static final String ID = "absolute_draw";
    @Nullable private final LivingEntity target;
    private int cutAt = -1, dashTicks;

    AbsoluteDraw(Ability ability, AbilityContext ctx, @Nullable LivingEntity target) {
        super(ability, ctx, true);
        this.target = target;
    }

    /** Whom it would lock on to: whoever is under the crosshair (a little to either side counts), in sight and in range. */
    @Nullable
    static LivingEntity pick(AbilityContext ctx) {
        return Aim.target(ctx.user(), MiwaCombat.cfg().absDrawRange, 9, ctx.targetHint());
    }

    @Override
    public void start() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        if (target != null) face(target);
        double gap = target == null ? 0 : target.distanceTo(user);
        dashTicks = Mth.clamp((int) Math.ceil(gap / cfg.absDashSpeed) + 2, 2, cfg.absDashTicks);
        Anim.play(user, "miwa_abs_dash");
        setPhase(0, cfg.absDrawStill + dashTicks);
        fx("miwa_abs_lock", target == null ? user.position() : target.getBoundingBox().getCenter(), facing(), cfg.absDrawStill + dashTicks);
    }

    @Override
    public void tick() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        if (cutAt >= 0) {
            plant();
            if (age == cutAt + cfg.perfectSnapDelay) snap(cfg);
            if (age == cutAt + 14) noto();
            if (age >= cutAt + 18) finish();
            return;
        }
        if (age < cfg.absDrawStill) {
            plant();
            if (valid(target)) face(target);
            return;
        }
        if (age == cfg.absDrawStill) fx("miwa_abs_dash", user.position().add(0, 0.9, 0), toward(target), 1f);
        boolean gone = !valid(target);
        boolean there = !gone && chase(target, cfg.absDashSpeed);
        if (!gone && !there && age < cfg.absDrawStill + dashTicks) return;
        cutAt = age;
        boolean reach = !gone && (there || arrive(target));
        plant();
        MiwaCombat.drawKatana(user);
        Anim.play(user, "miwa_abs_draw");
        fx("miwa_perfect", user.position().add(0, 1.0, 0), facing(), (float) cfg.perfectReach);
        if (reach) {
            face(target);
            cutOne(target, 4.0, t -> AbsoluteBattoAbility.blow(user, t, ID, cfg.truePerfectDamage, cuts).tag(AttackTag.UNBLOCKABLE)
                    .knockback(Knockback.HOLD).hitstun(cfg.perfectSnapDelay + 20).fx("miwa_perfect_hit", 1.6f));
        }
        if (landed) {
            Vec3 at = target.getBoundingBox().getCenter();
            fx("miwa_line", at, facing().cross(new Vec3(0, 1, 0)), 1.5f);
            fx("miwa_perfect_confirm", at, facing(), 1f);
        }
    }

    private void snap(JJKConfig.Miwa cfg) {
        if (!landed || target == null || !target.isAlive() || target.isRemoved()) return;
        Vec3 away = MiwaCombat.toward(user, target);
        fx("miwa_perfect_snap", target.getBoundingBox().getCenter(), away.cross(new Vec3(0, 1, 0)), 1.6f);
        Motion.set(target, away.scale(0.7).add(0, 0.3, 0));
        Statuses.apply(target, CombatStatus.KNOCKDOWN, cfg.absKnockdown);
    }
}
