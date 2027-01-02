package dev.rick.jjk.disaster;

/** What each of them is out of: the land, the woods, the sea. */
public enum Element {
    FIRE, WOOD, WATER;

    public final String id = name().toLowerCase(java.util.Locale.ROOT);
}
