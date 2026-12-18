package dev.rick.jjk.miwa;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * New Shadow Style's per-life memory, keyed to the living entity: Batto Circle (whether it is up, since and until when,
 * who stands inside and when each came in), the parry window, the free follow-up a parry earns, and Iai Step's
 * pass-through.
 */
public final class MiwaState {
    private static final Map<LivingEntity, MiwaState> STATES = new WeakHashMap<>();

    /** Batto Circle is up: 1, 3 and 4 are the draw-cut forms (MiwaCharacter#mode). */
    public boolean batto;
    /** Game time the stance came up, and the latest it can last to. */
    public long battoSince = -1, battoUntil = -1;
    /** Who stood inside the circle at the last check, and the game time each one crossed in. */
    public Set<Integer> inside = new HashSet<>();
    public final Map<Integer, Long> enteredAt = new HashMap<>();
    /** Game time until which R's parry window is open. */
    public long parryUntil = -1;
    /** Game time until which 1, 3 or 4 is free (after a parry). */
    public long freeUntil = -1;
    /** Whom the parried attack came from: the free follow-up's target. */
    @Nullable public LivingEntity freeTarget;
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

    /** Whether {@code id} crossed into the circle within the last {@code window} ticks and is still inside. */
    public boolean fresh(int id, long now, int window) {
        Long at = enteredAt.get(id);
        return at != null && inside.contains(id) && now - at <= window;
    }
}
