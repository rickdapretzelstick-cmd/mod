package dev.rick.jjk.disaster;

/**
 * What a {@link Disaster} can be at. {@code clip}: how that looks (tools/disaster_moves.py, whose LANDS these are); how long it takes; and
 * when in it something comes of it (ticks).
 */
public enum Act {
    WATCH("", 16),
    /** From one place to another: it gathers itself, and is there ({@link Disaster#slips}). */
    GLIDE("glide", 15, 5),
    /** The first you see of it. */
    ENTER("taunt", 56), TAUNT("taunt", 54), LAUGH("laugh", 42),
    /** One hand. */
    CAST("cast", 20, 10),
    /** Hand after hand. */
    VOLLEY("volley", 32, 5, 10, 15, 20),
    PUSH("push", 38, 14), SWEEP("sweep", 28, 13),
    /** Up close. */
    PALM("palm", 23, 8), SWAT("swat", 26, 10), STOMP("stomp", 28, 12),
    /** Up, and down on you. */
    DIVE("dive", 40, 22),
    /** All it has. */
    RAISE("raise", 68, 44),
    SIGN("sign", 48, 28),
    /** It has had enough of you, and everybody is to know. */
    RAGE("rage", 44, 18),
    REEL("reel", 20),
    /** Nothing left for the moment. This is when. */
    SPENT("spent", 90),
    DOWN("kneel", 60),

    // ---- Jogo's
    /** They come up out of his crater and hang about him; what becomes of them after that is their own affair. */
    SWARM("swarm", 34, 12),
    /** Past you, and his hand was on you: gone at the first, there at the second. */
    TOUCH("touch", 34, 6, 9),
    /** He snaps his fingers. */
    JETS("snap", 26, 12),
    /** Fire from one palm, short and wide, and brought round from one side of him to the other. */
    FLAME("flame", 64, 14),

    // ---- Hanami's
    COMBO("combo", 50, 9, 20, 34),
    /** On the crest of its roots, over you. */
    RIDE("ride", 54, 12),
    /** Shut up in them; and when that opens it opens outward. */
    WARD("ward", 70, 58),
    /** What it keeps under that cloth. */
    UNVEIL("unveil", 56, 30),
    CANNON("cannon", 84, 58),

    // ---- Dagon's
    /** Round you, as a fish goes round: three times from nowhere. */
    SWIM("swim", 68, 14, 32, 50),
    SERPENT("serpent", 34, 14),
    /** The sea stands up about him; and then it falls over. */
    PILLAR("pillar", 64, 44),
    SPEW("spew", 34, 12, 16, 20),
    /** He has a name. */
    EVOLVE("evolve", 78, 46);

    public final String clip;
    public final int ticks, lands;
    /** When something comes of it; {@code lands} is the first of these. */
    public final int[] beats;

    Act(String clip, int ticks, int... beats) {
        this.clip = clip;
        this.ticks = ticks;
        this.beats = beats;
        lands = beats.length == 0 ? 0 : beats[0];
    }

    boolean idle() {
        return this == WATCH || this == GLIDE;
    }
}
