package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 4 · Crosscut Pursuit: her aggressive answer off the stance. She bursts at them and draws on arrival, a rising diagonal
 * cut (1); she pivots round them, her feet really carrying her to their side, and cuts back the other way (2); then she
 * plants and finishes with a flat horizontal cut that knocks them away (3). Three damage events, the last the largest.
 * Each cut is gated on the one before connecting (resolved by the server): a cut that is dodged, blocked or parried ends
 * the pursuit into its recovery rather than swinging on at nothing.
 */
final class CrosscutPursuitAbility {
    static final String ID = "crosscut_pursuit";
    /** The planted finisher's own source (its hit refunds the stance). */
    static final String FINAL = "crosscut_pursuit_final";

    private CrosscutPursuitAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.crosscutCost, c -> c.crosscutCooldown, Instance::new);
    }

    static final class Instance extends MiwaMove {
        @Nullable private LivingEntity target;
        private int cuts;
        private int endAt = -1;
        /** Which way round them she pivots (toward the side her blade is on after the first cut). */
        private final double side;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            target = Aim.target(ctx.user(), MiwaCombat.cfg().crosscutRange, 16, ctx.targetHint());
            side = 1;
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) face(target);
            Anim.play(user, "miwa_crosscut_1");
            setPhase(0, cfg.crosscutTicks[2] + cfg.crosscutEndTicks);
            fx("miwa_burst", user.position().add(0, 0.2, 0), facing(), 1f);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            int[] at = cfg.crosscutTicks;
            if (endAt >= 0) {
                plant();
                if (age == endAt - cfg.crosscutEndTicks + 12) noto();
                if (age >= endAt) finish();
                return;
            }
            if (cuts == 0) {
                // The burst: closing to arm's length by the first cut (a moving target is chased).
                if (valid(target)) {
                    face(target);
                    double gap = Math.max(0, target.distanceTo(user) - 1.6);
                    drive(toward(target), Math.min(1.6, gap / Math.max(1, at[0] - age)));
                } else {
                    drive(facing(), age < at[0] - 2 ? 0.8 : 0.2);
                }
                if (age == at[0]) strike(cfg, 0);
                return;
            }
            if (cuts == 1) {
                // The pivot: round them to their side, facing them all the way.
                if (valid(target)) {
                    Vec3 from = target.position().subtract(user.position());
                    Vec3 away = new Vec3(-from.x, 0, -from.z);
                    away = away.lengthSqr() < 1e-4 ? facing().scale(-1) : away.normalize();
                    double a = Math.toRadians(100) * side;
                    Vec3 orbit = new Vec3(away.x * Math.cos(a) - away.z * Math.sin(a), 0, away.x * Math.sin(a) + away.z * Math.cos(a));
                    Vec3 want = target.position().add(orbit.scale(1.7));
                    Vec3 d = want.subtract(user.position());
                    int left = Math.max(1, at[1] - 1 - age);
                    double len = Math.sqrt(d.x * d.x + d.z * d.z);
                    if (len > 0.05) drive(d, Math.min(1.4, len / left));
                    else plant();
                    face(target);
                } else {
                    plant();
                }
                if (age == at[1] - 4) Anim.play(user, "miwa_crosscut_2");
                if (age == at[1]) strike(cfg, 1);
                return;
            }
            // Planted for the finisher.
            plant();
            if (valid(target)) face(target);
            if (age == at[2] - 4) Anim.play(user, "miwa_crosscut_3");
            if (age == at[2]) strike(cfg, 2);
        }

        private void strike(JJKConfig.Miwa cfg, int i) {
            nextCut();
            cuts = i + 1;
            boolean last = i == 2;
            Vec3 f = facing();
            if (i == 0) MiwaCombat.drawKatana(user);
            fx("miwa_crosscut", user.position().add(0, 1.0, 0), f, i + 1);
            if (last && valid(target) && MiwaCombat.finishable(target) && target.distanceTo(user) < 3.6) {
                HakariCombat.execute(user, target, FINAL, "miwa_finisher");
                endAt = age + cfg.crosscutEndTicks;
                return;
            }
            List<HitResult> rs = cut(sweep(last ? 3.4 : 3.0, last ? 3.2 : 2.6), t -> {
                var b = MiwaCombat.strike(user, last ? FINAL : ID, cfg.crosscutDamage[i], false);
                if (!last) {
                    return b.guardDamage(6).knockback(Knockback.HOLD).hitstun(cfg.crosscutTicks[i + 1] - cfg.crosscutTicks[i] + 8)
                            .fx("miwa_cross_hit", 1f);
                }
                return b.tag(AttackTag.HEAVY).guardDamage(20).knockback(Knockback.directional(MiwaCombat.toward(user, t), 1.15, 0.35))
                        .hitstun(20).fx("miwa_heavy_hit", 1.5f).noComboScaling();
            });
            boolean hit = anyConnected(rs);
            if (i == 0 && hit) {
                LivingEntity t = firstConnected();
                if (t != null) {
                    target = t;
                    fx("miwa_crosscut_confirm", t.getBoundingBox().getCenter(), f, 1f);
                }
            }
            // Gated: a cut that didn't connect ends the pursuit into its recovery.
            if (last || !hit) {
                if (!last) Anim.play(user, "miwa_crosscut_recover");
                endAt = age + cfg.crosscutEndTicks;
            }
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
