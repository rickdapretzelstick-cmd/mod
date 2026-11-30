package dev.rick.jjk.miwa;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * New Shadow Style's per-life memory, keyed to the living entity: the free follow-up a parry earns (until when, and on
 * whom), and whether the scabbard is in the air.
 */
public final class MiwaState {
    private static final Map<LivingEntity, MiwaState> STATES = new WeakHashMap<>();

    /** Game time until which 1, 3 or 4 is free (after a parry). */
    public long freeUntil = -1;
    /** Whom the parried attack came from: the free follow-up's target. */
    @Nullable public LivingEntity freeTarget;
    /** The scabbard is flying (her hip is empty; a second toss waits for it). */
    public boolean scabbardOut;
    /** Game time until which Iai Step's pass-through lasts, and whether this step already dodged something. */
    public long stepUntil = -1;
    public boolean stepDodged;

    public static MiwaState of(LivingEntity e) {
        return STATES.computeIfAbsent(e, k -> new MiwaState());
    }

    public static void clear(LivingEntity e) {
        STATES.remove(e);
    }

    public boolean free(long now) {
        return now < freeUntil;
    }
}
