package dev.rick.jjk.firstdeath;

/** The six thoughts of a first death, each one a fighter: what it says, its colour, and how long its scene lasts (ticks). */
public enum Thought {
    GOJO("gojo", "Don't let it touch me.", 0x7FC4FF, 0),
    YUJI("yuji", "Hit it back.", 0xFF4030, 118),
    HAKARI("hakari", "Bet everything.", 0x4CF0A0, 146),
    YUTA("yuta", "Don't leave me alone.", 0xFF9AD0, 156),
    RYU("ryu", "Give it all I've got.", 0x8FE8FF, 136),
    MIWA("miwa", "Draw.", 0xE8F2FF, 164);

    public final String id, line;
    public final int color;
    private final int length;

    Thought(String id, String line, int color, int length) {
        this.id = id;
        this.line = line;
        this.color = color;
        this.length = length;
    }

    public static Thought at(int i) {
        return i >= 0 && i < values().length ? values()[i] : YUJI;
    }

    /** Ticks its scene lasts, staged as {@code s} (Gojo's walk is as long as the way to the wall). */
    public int length(Staging s) {
        return this == GOJO ? s.crush() + 28 : length;
    }
}
