package dev.rick.jjk.sanctum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The Last Lesson" (docs/SANCTUMS_PROMPT.md), as numbers both sides read. The place's own terms: the clearing where they fell is
 * round the heart, the one they are up against stands off along +x, and the schoolhouse is beyond the clearing on +z.
 */
public final class LastLesson {
    /** One eye opens; it mends; the head comes up; they see it; off the ground; said; one; the other; both; away; white; silence; black; years on, wearing the blindfold; a hand to it; off, and the eyes; round, and said. */
    public static final int EYE = 150, HEAL = 236, SIT = 330, SMILE = 392, RISE = 440, SPEAK = 596, BLUE = 716, RED = 762, MERGE = 812, FIRE = 868,
            WHITE = 890, SILENT = 912, DARK = 946, ROOM = 972, LIFT = 1046, BARE = 1078, TURN = 1106, END = 1200;
    /** How high they hang. */
    public static final double HIGH = 2.4;
    /** Where the other one stands, and where they stand themselves, years on. */
    public static final Vec3 RIVAL = new Vec3(22, 0, 0), ROOM_AT = new Vec3(0, 0, 19);

    private static final Track HERO = new Track()
            .mark(0, 0, 0, -90).mark(RISE, 0, 0, -90).mark(RISE + 34, 0, 0.3, 0, -90).mark(RISE + 90, 0, 1.6, 0, -90).mark(RISE + 140, 0, HIGH, 0, -90)
            .mark(DARK + 10, 0, HIGH, 0, -90).mark(DARK + 10, ROOM_AT.x, ROOM_AT.z, -90).mark(TURN, ROOM_AT.x, ROOM_AT.z, -52).mark(END, ROOM_AT.x, ROOM_AT.z, -52);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "lesson_down"), new Cue(SIT, "lesson_sit"), new Cue(RISE, "lesson_rise"), new Cue(SPEAK - 8, "lesson_say"),
                new Cue(BLUE - 8, "lesson_cast"), new Cue(DARK + 10, "lesson_room"), new Cue(LIFT, "lesson_bare"), new Cue(TURN, "lesson_turn"));

        @Override
        public Vec3 hero(float t) {
            Vec3 at = HERO.at(t);
            float in = Mth.clamp((t - RISE - 100) / 40, 0, 1);
            return t < DARK + 10 ? at.add(0, in * 0.05 * Mth.sin((t - RISE) * 0.07f), 0) : at;
        }

        @Override
        public float yaw(float t) {
            return HERO.yaw(t);
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        /** Out in the clearing, or in the schoolroom. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -0.6 && p.y < 4 && (p.x * p.x + p.z * p.z < 64 || Math.abs(p.x) < 6.3 && p.z > 14.7 && p.z < 25.4);
        }

        @Override
        public int[] heart() {
            return new int[] {20, 7, 18};
        }
    };

    private LastLesson() {}

    /** How deep the scar is at a spot of the clearing (0: none), going out along +x. (tools/gen_sanctums.py has the same.) */
    public static int scar(int x, int z) {
        double wide = 2.2 + 0.07 * x;
        return x < 4 || Math.abs(z) > wide ? 0 : (int) Math.ceil(Math.min(3, (x - 2) / 3.0) * (1 - Math.pow(Math.abs(z) / (wide + 0.5), 2)));
    }

    /** Where the mass is once it is let go. */
    public static Vec3 mass(float t) {
        Vec3 from = SCRIPT.hero(FIRE).add(1.5, 1.42, 0.1);
        float k = Math.max(0, (t - FIRE) / 21f);
        return from.lerp(new Vec3(28, 0.2, 0), k * k);
    }
}
