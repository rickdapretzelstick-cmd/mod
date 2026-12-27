package dev.rick.jjk.firstdeath;

/**
 * The six thoughts of a first death, each one a fighter: what it says, its colour, how long its scene lasts (ticks), how long
 * they take over their item before it ({@link Keepsakes}; that part runs at negative scene time) and when in it the item
 * leaves their hand.
 */
public enum Thought {
    GOJO("gojo", "Don't let it touch me.", 0x7FC4FF, 0, 40, 12),
    YUJI("yuji", "Hit it back.", 0xFF4030, 130, 48, 16),
    HAKARI("hakari", "Bet everything.", 0x4CF0A0, 192, 42, 34),
    YUTA("yuta", "Don't leave me alone.", 0xFF9AD0, 156, 46, 24),
    RYU("ryu", "Give it all I've got.", 0x8FE8FF, 152, 42, 35),
    MIWA("miwa", "Draw.", 0xE8F2FF, 164, 44, 27);

    public final String id, line;
    public final int color;
    public final int lead, gone;
    private final int length;

    Thought(String id, String line, int color, int length, int lead, int gone) {
        this.id = id;
        this.line = line;
        this.color = color;
        this.length = length;
        this.lead = lead;
        this.gone = gone;
    }

    public static Thought at(int i) {
        return i >= 0 && i < values().length ? values()[i] : YUJI;
    }

    /** Whether the item is in their hand at {@code t} of the scene (Ryu's comes out again once it is over). */
    public boolean holding(float t) {
        return t + lead < gone || this == RYU && t >= Staging.COMB + 7 && t < Staging.COMB + 33;
    }

    /** Ticks its scene lasts, staged as {@code s} (Gojo's walk is as long as the way to the wall). */
    public int length(Staging s) {
        return this == GOJO ? s.crush() + 28 : length;
    }
}
