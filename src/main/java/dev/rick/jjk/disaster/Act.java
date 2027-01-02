package dev.rick.jjk.disaster;

/**
 * What a {@link Disaster} can be at. {@code clip}: how that looks (tools/disaster_moves.py, whose LANDS these are); how long it takes; and
 * when in it something comes of it (ticks).
 */
public enum Act {
    WATCH("", 16, 0),
    /** From one place to another, carried. */
    GLIDE("glide", 14, 0),
    /** The first you see of it. */
    ENTER("taunt", 56, 0), TAUNT("taunt", 54, 0), LAUGH("laugh", 42, 0),
    /** One hand. */
    CAST("cast", 20, 10),
    /** Hand after hand: four, from {@code lands} on, {@link Disaster#BEAT} apart. */
    VOLLEY("volley", 32, 5),
    PUSH("push", 38, 14), SWEEP("sweep", 28, 13),
    /** Up close. */
    PALM("palm", 23, 8), SWAT("swat", 26, 10), STOMP("stomp", 28, 12),
    /** Both hands held out, and what comes out of them for as long as it lasts ({@link Disaster#POURED}). */
    BEAM("beam", 92, 36),
    /** Up, and down on you. */
    DIVE("glide", 40, 22),
    /** All it has. */
    RAISE("raise", 68, 44),
    SIGN("sign", 48, 28),
    /** It has had enough of you, and everybody is to know. */
    RAGE("rage", 44, 18),
    REEL("reel", 20, 0),
    /** Nothing left for the moment. This is when. */
    SPENT("spent", 90, 0),
    DOWN("kneel", 60, 0);

    public final String clip;
    public final int ticks, lands;

    Act(String clip, int ticks, int lands) {
        this.clip = clip;
        this.ticks = ticks;
        this.lands = lands;
    }

    boolean idle() {
        return this == WATCH || this == GLIDE;
    }
}
