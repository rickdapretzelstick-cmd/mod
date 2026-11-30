package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * R · Iai Step (off the stance; in the stance R is the parry): a fast sidestep in the movement direction (straight back
 * with no input), leaving an afterimage. Melee and projectiles pass through her while she steps, and an attack that
 * does takes time off the stance's cooldown.
 */
public final class IaiStepAbility extends Ability {
    public static final String ID = "iai_step";

    public IaiStepAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return MiwaCombat.cfg().stepCost;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return MiwaCombat.cfg().stepCooldown;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Instance(this, ctx);
    }

    public static final class Instance extends AbilityInstance {
        private final Vec3 dir;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            Vec3 d = ctx.hasMovementInput() ? ctx.inputDirection() : HakariCombat.flat(ctx.user()).reverse();
            Vec3 f = new Vec3(d.x, 0, d.z);
            dir = f.lengthSqr() < 1e-4 ? HakariCombat.flat(ctx.user()).reverse() : f.normalize();
            String side = ctx.strafe() > 0.01f ? "left" : ctx.strafe() < -0.01f ? "right" : ctx.forward() > 0.01f ? "forward" : "back";
            clip = "miwa_step_" + side;
        }

        private final String clip;

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            MiwaState s = MiwaState.of(user);
            s.stepUntil = level.getGameTime() + cfg.stepTicks;
            s.stepDodged = false;
            Anim.play(user, clip);
            setPhase(0, cfg.stepTicks + 4);
            Fx.play(level, "miwa_step", user.position().add(0, 0.9, 0), dir, 1f, user.getId());
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (age <= 4) HakariCombat.drive(user, dir, cfg.stepDistance / 4.0);
            else if (age == 5) HakariCombat.drive(user, dir, 0.1);
            if (age >= cfg.stepTicks + 3) finish();
        }

        /** The step is a movement in its own right: she isn't slowed. */
        @Override
        public boolean exclusive() {
            return age < MiwaCombat.cfg().stepTicks;
        }
    }
}
