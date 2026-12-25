package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.util.Aim;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 3 in Batto Circle · Rising Moon. She sinks lower than the stance, steps in, and draws upward: a crescent from low at
 * her left hip to high over her right shoulder. Whoever it catches is launched straight up, and the circle answers with a
 * burst under them (only on a hit the server resolved). The stance stays up; she settles back into it.
 */
final class RisingMoonAbility {
    static final String ID = "rising_moon";

    private RisingMoonAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.risingCooldown, Instance::new);
    }

    static final class Instance extends MiwaMove {
        @Nullable private LivingEntity target;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            target = Aim.target(ctx.user(), MiwaCombat.cfg().risingReach + 2, 14, ctx.targetHint());
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) face(target);
            // Drawing leaves the stance: the circle doesn't come back after the cut.
            BattoCircleAbility.end(caster, "draw");
            Anim.play(user, "miwa_rising_moon");
            setPhase(0, cfg.risingWindup + cfg.risingEndTicks);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            int at = cfg.risingWindup;
            if (age < at - 2) {
                plant();
                if (valid(target)) face(target);
                return;
            }
            if (age < at) {
                // The step in (two ticks) as she starts to rise out of the crouch.
                double gap = valid(target) ? Math.max(0, target.distanceTo(user) - 1.7) : 0.6;
                drive(facing(), Math.min(gap, 1.4) * 0.5);
                return;
            }
            if (age == at) moon(cfg);
            plant();
            if (age == at + 10) noto();
            if (age >= at + cfg.risingEndTicks) finish();
        }

        private void moon(JJKConfig.Miwa cfg) {
            MiwaCombat.drawKatana(user);
            Vec3 f = facing();
            fx("miwa_rising", user.position().add(0, 0.3, 0), f, (float) cfg.risingReach);
            cut(rising(cfg.risingReach, 2.6), t -> MiwaCombat.strike(user, ID, cfg.risingDamage, false).guardDamage(14)
                    .knockback(Knockback.set(MiwaCombat.toward(user, t).scale(0.12).add(0, cfg.risingLaunch, 0))).hitstun(26)
                    .status(CombatStatus.LAUNCHED, 30).fx("miwa_rising_hit", 1.2f));
            // The burst under each one it launched: only for a connected hit.
            for (LivingEntity t : connectedWith) fx("miwa_rising_burst", t.position(), f, 1f);
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
