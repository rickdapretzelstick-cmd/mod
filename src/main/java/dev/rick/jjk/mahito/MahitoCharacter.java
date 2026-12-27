package dev.rick.jjk.mahito;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.common.DashAbility;
import dev.rick.jjk.core.ability.common.GuardAbility;
import dev.rick.jjk.core.character.JJKCharacter;
import dev.rick.jjk.core.combat.melee.MeleeMoveset;

/**
 * Mahito (Idle Transfiguration): he touches the soul, and the body follows. So far: his hands (each bare hit leaves a mark)
 * and the touch itself on R, which turns whoever it kills into something else of his choosing.
 */
public final class MahitoCharacter extends JJKCharacter {
    public static final String ID = "mahito";
    private final MeleeMoveset melee = new MeleeMoveset("", "", 1.0f, 0.95f, 1.1f);

    public MahitoCharacter() {
        super(ID);
        bind(AbilitySlot.DASH, new DashAbility());
        bind(AbilitySlot.GUARD, new GuardAbility());
        bind(AbilitySlot.SKILL_5, new IdleTransfigurationAbility());
    }

    @Override
    public String displayName() {
        return "Mahito";
    }

    @Override
    public String title() {
        return dev.rick.jjk.core.Names.of("Idle Transfiguration");
    }

    @Override
    public String description() {
        return dev.rick.jjk.core.Names.of("Bare-hand hits loosen the soul. Finish someone with R and they become whatever you picked: a cow, or a beast that fights for you. (In progress: 1 to 4 are not made yet.)");
    }

    @Override
    public float maxEnergy() {
        return JJKConfig.get().mahito.maxCursedEnergy;
    }

    @Override
    public float regenPerSecond() {
        return JJKConfig.get().mahito.regenPerSecond;
    }

    @Override
    public MeleeMoveset melee() {
        return melee;
    }
}
