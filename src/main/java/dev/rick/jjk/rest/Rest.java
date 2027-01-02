package dev.rick.jjk.rest;

import dev.rick.jjk.sanctum.Sanctum;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Where a fighter's item rests in the Hush until somebody pulls it out (docs/RESTS.md): a small place of its own with a pedestal in the
 * middle. What used to be the item's place is then only the set its memory plays in ({@link Sanctum}); nobody comes across that.
 */
public enum Rest {
    FINGER(Sanctum.OLD_COLLECTION, "finger", "The Sealed Shrine", new int[] {9, 4, 11}, 2,
            "It has had a taste of you. It sits a little looser.", "A second mark. It knows your grip now.", "The third. It will come, if you don't let go again."),
    BLINDFOLD(Sanctum.SEVEN_PALMS, "blindfold", "The Unfallen Dome", new int[] {10, 4, 12}, 1,
            "One of the walls round it is gone. You never touched it.", "Another. There is less and less between you and it.", "There is nothing left in the way. Next time, don't let go."),
    RING(Sanctum.BROKEN_MILE, "ring", "The Roadside Vow", new int[] {10, 4, 12}, 0,
            "One of its fingers has let go of it.", "Another. It doesn't want to be taken. It wants to be worn.", "The last. Say yes, next time, and don't let go."),
    TICKET(Sanctum.EVENING_LINE, "ticket", "The Gate of Odds", new int[] {10, 4, 12}, 1,
            "Seven.", "Seven, seven.", "Seven, seven, seven. All of it on the next one."),
    COMB(Sanctum.LAST_COURSE, "comb", "The Cold Counter", new int[] {10, 4, 12}, 1,
            "A piece of it has cracked off. Your palm smells of burnt sugar.", "Another piece. It is still hot in there.", "There is only the comb now. It wants somebody who is hungry for it."),
    SWORD(Sanctum.STILL_YARD, "sword", "The Cut Grove", new int[] {11, 4, 12}, 0,
            "A cord has come undone, cut clean through. You never saw it happen.", "Another. Your breathing has slowed down by itself.", "The last one. Breathe out, next time, and draw.");

    /** What is remembered once the item is out. */
    public final Sanctum memory;
    /** The template, and what it is known by. */
    public final String id;
    /** What lies there: the name of its looks (tools/gen_rest_places.py), and the pedestal's ({@link RestBlock#LOOK}: the order they stand in here). */
    public final String key;
    public final String title;
    /** Where the place's heart is in the template; and how far over it the pedestal stands. */
    public final int[] heart;
    private final int up;
    private final String[] says;

    /** {@code says}: what the first, the second and the third mark on it are told. */
    Rest(Sanctum memory, String key, String title, int[] heart, int up, String... says) {
        this.memory = memory;
        this.key = key;
        this.id = key + "_rest";
        this.title = title;
        this.heart = heart;
        this.up = up;
        this.says = says;
    }

    /** What somebody is told who has just got their mark number {@code n} (from 0). */
    public String says(int n) {
        return says[Math.clamp(n, 0, says.length - 1)];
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
