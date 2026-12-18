package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 3 · Piercing Advance. She coils (blade drawn back level past her hip, weight on the back foot, the point aimed), then
 * the lunge: her body really travels, {@code advanceLungeTicks} ticks driven forward at {@code advanceSpeed}, the point
 * leading. The thrust's hitbox is narrow and travels with her: whoever it meets on the way is struck once, staggered and
 * carried a little along the line; she carries through past where they stood, turns, and withdraws the blade with a
 * step back before it goes home. A wall stops the lunge where it is.
 */
final class PiercingAdvanceAbility {
    static final String ID = "piercing_advance";

    private PiercingAdvanceAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.advanceCost, c -> c.advanceCooldown, Instance::new);
    }

    static final class Instance extends MiwaMove {
        @Nullable private LivingEntity target;
        private Vec3 line = Vec3.ZERO;
        private int lungeEnd, withdrawAt;
        private boolean stopped;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            target = Aim.target(ctx.user(), cfg.advanceSpeed * cfg.advanceLungeTicks + 2.5, 12, ctx.targetHint());
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) face(target);
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_advance");
            lungeEnd = cfg.advanceWindup + cfg.advanceLungeTicks;
            withdrawAt = lungeEnd + 5;
            setPhase(0, lungeEnd + cfg.advanceEndTicks);
            fx("miwa_coil", user.position().add(0, 1.0, 0), facing(), cfg.advanceWindup);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (age < cfg.advanceWindup) {
                // The coil: rooted, the point kept on them.
                plant();
                if (valid(target)) face(target);
                line = facing();
                return;
            }
            if (age < lungeEnd && !stopped) {
                if (age == cfg.advanceWindup) {
                    setPhase(1, cfg.advanceLungeTicks);
                    fx("miwa_thrust", user.position().add(0, 1.1, 0), line, (float) (cfg.advanceSpeed * cfg.advanceLungeTicks));
                }
                drive(line, cfg.advanceSpeed);
                // The point travels with her: one cut for the whole lunge, so each target is struck once.
                cut(thrust(2.2), t -> MiwaCombat.strike(user, ID, cfg.advanceDamage, false).guardDamage(cfg.advanceGuardDamage)
                        .knockback(Knockback.set(line.scale(cfg.advanceSpeed * 0.7).add(0, 0.05, 0))).hitstun(cfg.advanceStagger)
                        .status(CombatStatus.GUARD_BROKEN, cfg.advanceStagger / 2).fx("miwa_thrust_hit", 1.2f));
                if (age > cfg.advanceWindup && user.horizontalCollision) stopped = true;
                return;
            }
            if (age == lungeEnd || (stopped && age < withdrawAt - 4)) {
                // Carry-through: she skids out of the lunge (a little of it left).
                Motion.set(user, new Vec3(line.x * 0.25, Math.min(0, user.getDeltaMovement().y), line.z * 0.25));
                if (age == lungeEnd && landed) {
                    LivingEntity t = firstConnected();
                    if (t != null) fx("miwa_advance_confirm", t.getBoundingBox().getCenter(), line, 1f);
                }
                return;
            }
            if (age == withdrawAt) {
                // Turn and withdraw: the blade drawn back out of the line with a step back toward where she came from.
                LivingEntity t = firstConnected();
                if (t != null) face(t);
                Anim.play(user, "miwa_advance_withdraw");
                setPhase(2, cfg.advanceEndTicks);
            }
            if (age > withdrawAt && age <= withdrawAt + 3) drive(facing().scale(-1), 0.3);
            else plant();
            if (age == withdrawAt + 10) noto();
            if (age >= lungeEnd + cfg.advanceEndTicks) finish();
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
