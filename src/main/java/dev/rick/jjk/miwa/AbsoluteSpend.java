package dev.rick.jjk.miwa;

import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;

/**
 * What she does with an ultimate on her blade while she waits: the vow still guards her, the wait stands still until her
 * hands are free again, and then it goes on.
 */
abstract class AbsoluteSpend extends MiwaMove {
    AbsoluteSpend(Ability ability, AbilityContext ctx) {
        super(ability, ctx);
        MiwaState.of(ctx.user()).spending = true;
    }

    @Override
    public void end() {
        AbsoluteBattoAbility.resume(user);
    }

    @Override
    public float movementMultiplier() {
        return 0f;
    }
}
