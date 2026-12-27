package dev.rick.jjk.mahito;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.common.DashAbility;
import dev.rick.jjk.core.ability.common.GuardAbility;
import dev.rick.jjk.core.character.JJKCharacter;
import dev.rick.jjk.core.combat.melee.MeleeMoveset;

/**
 * Mahito (Idle Transfiguration): he touches the soul, and the body follows. So far: his hands (each bare hit leaves a mark)
 * the touch
 * itself on 2, which turns whoever it kills into something else, and the wheel on R that says what.
 */
public final class MahitoCharacter extends JJKCharacter {
    public static final String ID = "mahito";
    private final MeleeMoveset melee = new MeleeMoveset("", "", 1.0f, 0.95f, 1.1f);

    public MahitoCharacter() {
        super(ID);
        bind(AbilitySlot.DASH, new DashAbility());
        bind(AbilitySlot.GUARD, new GuardAbility());
        bind(AbilitySlot.SKILL_2, new IdleTransfigurationAbility());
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
        return dev.rick.jjk.core.Names.of("Bare-hand hits loosen the soul. Finish someone with 2 and they become whatever you picked on R: a cow, or a beast that fights for you. (In progress: 1, 3 and 4 are not made yet.)");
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
