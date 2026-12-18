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
 * 1 · Three-Beat Form: three cuts in a rhythm, each its own swing and its own hitbox, each stepping in a little.
 * <ol>
 *   <li>a diagonal cut, high right to low left, drawn straight from the sheath;</li>
 *   <li>the blade comes back the other way: a reverse horizontal cut at the waist;</li>
 *   <li>she sets her feet and brings it down: a heavier diagonal, high left to low right, that knocks them away.</li>
 * </ol>
 * The first two keep them in front of her (no knockback, enough hitstun to reach the next beat); only the third sends
 * them off. A cut strikes each target once; a target that moves is tracked between beats (she turns and steps after it).
 */
final class ThreeBeatAbility {
    static final String ID = "three_beat";
    /** The third beat's own source (its hit refunds the stance; the first two don't add up). */
    static final String FINAL = "three_beat_final";

    private ThreeBeatAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.beatCost, c -> c.beatCooldown, Instance::new);
    }

    static final class Instance extends MiwaMove {
        @Nullable private LivingEntity target;
        private int beat;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            target = Aim.target(ctx.user(), MiwaCombat.cfg().beatReach + 3, 14, ctx.targetHint());
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) face(target);
            MiwaCombat.drawKatana(user);
            fx("miwa_draw", user.position().add(0, 0.9, 0), facing(), 1f);
            Anim.play(user, "miwa_beat_1");
            setPhase(0, cfg.beatTicks[2] + cfg.beatEndTicks);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            int[] at = cfg.beatTicks;
            if (beat < 3) {
                // Between beats: turn after them and step in (the step lands as the cut does).
                if (valid(target)) face(target);
                int next = at[beat];
                if (age >= next - 2 && age < next) {
                    double gap = valid(target) ? Math.max(0, target.distanceTo(user) - 1.8) : cfg.beatStep;
                    drive(facing(), Math.min(gap, cfg.beatStep) * 0.5);
                } else {
                    plant();
                }
                // Each beat's clip starts so its active frame meets the cut (Anim.LEAD ahead for the trip).
                if (beat > 0 && age == next - 4) Anim.play(user, "miwa_beat_" + (beat + 1));
                if (age == next) strike(cfg, beat++);
                return;
            }
            plant();
            if (age == at[2] + 12) noto();
            if (age >= at[2] + cfg.beatEndTicks) finish();
        }

        private void strike(JJKConfig.Miwa cfg, int i) {
            nextCut();
            boolean last = i == 2;
            Vec3 f = facing();
            // The swing's path (always: it is the swing, not the hit) - the client draws the slash along the real blade.
            fx("miwa_beat", user.position().add(0, 1.1, 0), f, i + 1);
            cut(sweep(cfg.beatReach, last ? 3.0 : 2.6), t -> {
                var b = MiwaCombat.strike(user, last ? FINAL : ID, cfg.beatDamage[i], false).guardDamage(last ? cfg.beatGuardDamage : 4);
                if (!last) {
                    // Kept in front of her, held long enough for the next beat to arrive.
                    return b.knockback(Knockback.set(f.scale(0.08))).hitstun(cfg.beatTicks[i + 1] - cfg.beatTicks[i] + 8)
                            .fx("miwa_hit_light", 1f);
                }
                return b.tag(AttackTag.HEAVY).knockback(Knockback.directional(MiwaCombat.toward(user, t), 0.95, 0.32)).hitstun(18)
                        .fx("miwa_heavy_hit", 1.3f).noComboScaling();
            });
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
