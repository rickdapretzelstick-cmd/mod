package dev.rick.jjk.rest;

import dev.rick.jjk.sanctum.Sanctum;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Where a fighter's item rests in the Hush until somebody pulls it out (docs/RESTS.md): a small place of its own with a pedestal in the
 * middle. What used to be the item's place is then only the set its memory plays in ({@link Sanctum}); nobody comes across that.
 */
public enum Rest {
    FINGER(Sanctum.OLD_COLLECTION, "finger_rest", "The Sealed Shrine", new int[] {9, 4, 11}, 2);

    /** What is remembered once the item is out. */
    public final Sanctum memory;
    /** The template, and what it is known by. */
    public final String id;
    public final String title;
    /** Where the place's heart is in the template; and how far over it the pedestal stands. */
    public final int[] heart;
    private final int up;

    Rest(Sanctum memory, String id, String title, int[] heart, int up) {
        this.memory = memory;
        this.id = id;
        this.title = title;
        this.heart = heart;
        this.up = up;
    }

    public BlockPos pedestal(BlockPos heart) {
        return heart.above(up);
    }

    /** The one that keeps what {@code s} is about; null: that one is still walked into. */
    public static @Nullable Rest of(Sanctum s) {
        for (Rest r : values()) if (r.memory == s) return r;
        return null;
    }
}
