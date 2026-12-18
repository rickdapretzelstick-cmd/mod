package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * One of Miwa's sword moves: an instant press that plays out a {@link MiwaMove}, its cost and cooldown read live from the
 * config (so /jjk config changes apply at once). Swordsmanship, not a cursed technique: Simple Domain-style negation and
 * technique locks don't stop it.
 */
final class MiwaSkill extends Ability {
    private final Function<JJKConfig.Miwa, Float> cost;
    private final ToIntFunction<JJKConfig.Miwa> cooldown;
    private final BiFunction<Ability, AbilityContext, AbilityInstance> factory;

    MiwaSkill(String id, Function<JJKConfig.Miwa, Float> cost, ToIntFunction<JJKConfig.Miwa> cooldown,
              BiFunction<Ability, AbilityContext, AbilityInstance> factory) {
        super(id);
        this.cost = cost;
        this.cooldown = cooldown;
        this.factory = factory;
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return cost.apply(MiwaCombat.cfg());
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return cooldown.applyAsInt(MiwaCombat.cfg());
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return factory.apply(this, ctx);
    }
}
