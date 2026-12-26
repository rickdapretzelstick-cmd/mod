package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 4 · Crosscut Pursuit: her aggressive answer off the stance. She bursts at them and draws on arrival, a rising diagonal
 * cut (1); it carries her on past them, and she turns and cuts back through the other way, the two passes an X over them
 * (2); then she plants on the side she came from and finishes with a flat cut that knocks them away (3). She goes up after
 * someone in the air, which is what makes it the move that catches whoever another one has launched. Three damage events, the last the largest.
 * Each cut is gated on the one before connecting (resolved by the server): a cut that is dodged, blocked or parried ends
 * the pursuit into its recovery rather than swinging on at nothing.
 */
final class CrosscutPursuitAbility {
    static final String ID = "crosscut_pursuit";
    /** The planted finisher's own source (its hit refunds the stance). */
    static final String FINAL = "crosscut_pursuit_final";

    private CrosscutPursuitAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.crosscutCooldown, Instance::new);
    }

    static final class Instance extends MiwaMove {
        @Nullable private LivingEntity target;
        private int cuts;
        private int endAt = -1;
        /** Where this pass takes her (relative to them), and where it started. */
        private Vec3 through = Vec3.ZERO, from = Vec3.ZERO;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            target = Aim.target(ctx.user(), MiwaCombat.cfg().crosscutRange, 16, ctx.targetHint());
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
                    double speed = Math.min(1.6, gap / Math.max(1, at[0] - age));
                    chase(toward(target).scale(speed), Math.max(1, at[0] - age));
                } else {
                    drive(facing(), age < at[0] - 2 ? 0.8 : 0.2);
                }
                if (age == at[0]) strike(cfg, 0);
                return;
            }
            if (cuts == 1) {
                // Through them and out the other side, turning as she stops, for the cut back.
                pass(at[0], at[1]);
                if (age == at[1] - 4) Anim.play(user, "miwa_crosscut_2");
                if (age == at[1]) strike(cfg, 1);
                return;
            }
            // Back through to the side she came from; planted for the finisher.
            pass(at[1], at[2]);
            if (age == at[2] - 4) Anim.play(user, "miwa_crosscut_3");
            if (age == at[2]) strike(cfg, 2);
        }

        /** One pass through them: from the tick after the cut at {@code cut} to two ticks before the one at {@code next}. */
        private void pass(int cut, int next) {
            if (!valid(target)) {
                plant();
                return;
            }
            if (age == cut + 1) {
                Vec3 away = MiwaCombat.toward(target, user);
                double a = Math.toRadians(155);
                through = new Vec3(away.x * Math.cos(a) - away.z * Math.sin(a), 0, away.x * Math.sin(a) + away.z * Math.cos(a)).scale(1.8);
                from = user.position();
            }
            int left = next - 1 - age;
            if (left > 0) {
                Vec3 d = target.position().add(through).subtract(user.position());
                chase(new Vec3(d.x, 0, d.z).scale(1.0 / left), left);
                // (She keeps looking the way she runs until she is past them.)
                if (left <= 2) face(target);
            } else {
                if (left == 0) fx("miwa_cross_pass", from.add(0, 1.0, 0), user.position().subtract(from), cuts);
                hang();
                face(target);
            }
        }

        /** Along {@code flat}, and up (or down) to them if they are in the air. */
        private void chase(Vec3 flat, int left) {
            double up = target.getY() - user.getY();
            double y = !target.onGround() && Math.abs(up) > 0.4 ? Mth.clamp(up / Math.max(1, Math.min(left, 3)), -0.8, 0.9)
                    : target.onGround() ? Mth.clamp(user.getDeltaMovement().y, -0.4, 0.2) : 0.04;
            Motion.set(user, new Vec3(flat.x, y, flat.z));
        }

        /** Planted; level with them if they are in the air. */
        private void hang() {
            if (!valid(target) || target.onGround()) plant();
            else Motion.set(user, new Vec3(0, Mth.clamp((target.getY() - user.getY()) * 0.5, -0.4, 0.4), 0));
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
                    // Someone in the air stays there for the next pass.
                    if (!t.onGround()) b.status(CombatStatus.LAUNCHED, cfg.crosscutTicks[i + 1] - cfg.crosscutTicks[i] + 6);
                    return b.guardDamage(6).knockback(t.onGround() ? Knockback.HOLD : Knockback.set(new Vec3(0, 0.16, 0))).hitstun(cfg.crosscutTicks[i + 1] - cfg.crosscutTicks[i] + 8)
                            .fx("miwa_cross_hit", 1f);
                }
                // (Out of the air it drives them down and away rather than floating them.)
                if (!t.onGround()) dev.rick.jjk.core.combat.Statuses.remove(t, CombatStatus.LAUNCHED);
                return b.tag(AttackTag.HEAVY).guardDamage(20).knockback(Knockback.directional(MiwaCombat.toward(user, t), 1.15, t.onGround() ? 0.35 : -0.15))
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
