package dev.rick.jjk.miwa;

import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.domain.DomainAbility;
import dev.rick.jjk.core.domain.DomainCinematics;
import dev.rick.jjk.core.domain.DomainCounter;
import dev.rick.jjk.core.domain.DomainDefinition;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.core.anim.Anim;
import org.jetbrains.annotations.Nullable;

/**
 * R while the vow is up: her domain ({@link StillMoon}) in place of the one swing. The thumb breaks the seal, the circle at
 * her feet races outward and the world goes black behind it. Costs the whole ultimate (what the vow already spent); with a
 * full meter it can also answer someone else's domain as it opens (G, {@link DomainCounter}).
 */
public final class StillMoonAbility extends Ability implements DomainAbility {
    public static final String ID = StillMoon.ID;

    public StillMoonAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public DomainDefinition domain() {
        return StillMoon.INSTANCE;
    }

    /** The vow has paid; answering another domain straight from the meter spends it all. */
    @Override
    public float awakeningCost(AbilityCaster caster) {
        return MiwaState.of(caster.owner).absolute ? 0 : caster.maxAwakening();
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable String checkActivation(AbilityContext ctx) {
        MiwaState s = MiwaState.of(ctx.user());
        if (DomainManager.ownedBy(ctx.user()) != null) return "domain_active";
        return !s.absolute || s.spending || ctx.level().getGameTime() < s.absSince ? "locked" : null;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Open(this, ctx);
    }

    static final class Open extends MiwaMove {
        private boolean expanded;

        Open(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            // (The wait stands still while she opens it, and nothing that comes at her lands.)
            MiwaState.of(ctx.user()).spending = true;
        }

        @Override
        public void start() {
            int startup = MiwaCombat.cfg().stillStartup;
            Anim.play(user, "miwa_still_open");
            setPhase(0, startup);
            fx("miwa_still_open", user.position().add(0, 0.9, 0), facing(), (float) MiwaCombat.cfg().absRadius);
            DomainCinematics.opening(user, StillMoon.INSTANCE, startup);
            DomainCounter.opening(user, StillMoon.INSTANCE);
        }

        @Override
        public void tick() {
            plant();
            if (age < MiwaCombat.cfg().stillStartup) return;
            expanded = DomainManager.expand(user, StillMoon.INSTANCE) != null;
            finish();
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }

        /** Opened or broken off, the vow is spent. */
        @Override
        public void end() {
            AbsoluteBattoAbility.over(caster, false);
            if (!expanded) fx("domain_fizzle", user.position().add(0, 1.2, 0), facing(), 1f);
        }
    }

    /** The end of it: up slowly, the blade home, and on the click the moon comes apart ({@link StillMoon#onTick}). */
    static final class Shut extends MiwaMove {
        Shut(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        public void start() {
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_still_shut");
            setPhase(0, StillMoon.SHUT_AT);
        }

        @Override
        public void tick() {
            plant();
            if (age == StillMoon.SHUT_CLICK) noto();
            // (Free to move again as the halves drift.)
            if (age >= StillMoon.SHUT_CLICK + 14) finish();
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
