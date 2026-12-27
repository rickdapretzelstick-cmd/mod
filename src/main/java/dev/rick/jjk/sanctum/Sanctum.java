package dev.rick.jjk.sanctum;

import dev.rick.jjk.firstdeath.Thought;
import org.jetbrains.annotations.Nullable;

/** The places that hold a fighter's item (docs/SANCTUMS_PROMPT.md): what each is called, whose item it keeps and its scene. */
public enum Sanctum {
    BROKEN_MILE("broken_mile", "The Broken Mile", Thought.YUTA, BrokenMile.SCRIPT, BrokenMile.END, BrokenMile.FOUND),
    SEVEN_PALMS("seven_palms", "Seven Palms", Thought.GOJO, SevenPalms.SCRIPT, SevenPalms.END, SevenPalms.HELD),
    STILL_YARD("still_yard", "The Still Yard", Thought.MIWA, StillYard.SCRIPT, StillYard.END, StillYard.STILL),
    LAST_CROSSING("last_crossing", "The Final Draw", Thought.MIWA, LastCrossing.SCRIPT, LastCrossing.END, LastCrossing.FALLS, true),
    KING_TAKES_OVER("king_takes_over", "The King Takes Over", Thought.YUJI, KingTakesOver.SCRIPT, KingTakesOver.END, KingTakesOver.MARKS, true),
    PURE_LOVE("pure_love", "Pure Love", Thought.YUTA, PureLove.SCRIPT, PureLove.END, PureLove.LIT, true),
    LAST_LESSON("last_lesson", "The Last Lesson", Thought.GOJO, LastLesson.SCRIPT, LastLesson.END, LastLesson.BARE, true),
    THE_FEVER("the_fever", "The Fever", Thought.HAKARI, TheFever.SCRIPT, TheFever.END, TheFever.ALIGNS, true),
    SWEETEST_SATISFACTION("sweetest_satisfaction", "The Sweetest Satisfaction", Thought.RYU, SweetestSatisfaction.SCRIPT, SweetestSatisfaction.END, SweetestSatisfaction.POWER, true),
    LAST_COURSE("last_course", "The Last Course", Thought.RYU, LastCourse.SCRIPT, LastCourse.END, LastCourse.HELD),
    EVENING_LINE("evening_line", "Evening Line Station", Thought.HAKARI, EveningLine.SCRIPT, EveningLine.END, 1012),
    OLD_COLLECTION("old_collection", "The Old Collection", Thought.YUJI, OldCollection.SCRIPT, OldCollection.END, OldCollection.LIGHT);

    /** The template, the structure and the marker's tag. */
    public final String id;
    public final String title;
    public final Thought gives;
    public final Script script;
    /** Ticks its scene lasts, and when in it the item is theirs. */
    public final int length, given;
    /** Whether it keeps no item, and has something to teach whoever is {@link #gives} already ({@link Lessons}). Such a place
     * doesn't stand in the Hush by itself: its scene has to be earned. */
    public final boolean teaches;

    Sanctum(String id, String title, Thought gives, Script script, int length, int given) {
        this(id, title, gives, script, length, given, false);
    }

    Sanctum(String id, String title, Thought gives, Script script, int length, int given, boolean teaches) {
        this.id = id;
        this.title = title;
        this.gives = gives;
        this.script = script;
        this.length = length;
        this.given = given;
        this.teaches = teaches;
    }

    @Nullable
    public static Sanctum byId(String id) {
        for (Sanctum s : values()) if (s.id.equals(id)) return s;
        return null;
    }
}
