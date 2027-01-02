package dev.rick.jjk.progression.mastery;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Mastery's stand-in. The mastery system (skill trees, unlocks and number tweaks, bought with contract rewards) is
 * archived under archive/survival; with it gone no number is tweaked and every cursed-tool move comes whole. What a fighter's
 * moves ask here (whether they have something yet) is answered by their tree ({@code progression/tree}).
 */
public final class Mastery {
    private Mastery() {}

    /** Whether {@code e} has it: for a Survival fighter, what is on their tree has to be learned ({@link dev.rick.jjk.progression.tree.Trees}). */
    public static boolean unlocked(@Nullable LivingEntity e, String key) {
        return dev.rick.jjk.progression.tree.Trees.allows(e, key);
    }

    /** No move's number is scaled. */
    public static double param(@Nullable LivingEntity e, String key) {
        return 1.0;
    }

    public static double scaled(@Nullable LivingEntity e, String key, double base) {
        return base;
    }
}
