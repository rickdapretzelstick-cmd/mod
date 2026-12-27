package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The Old Collection" (docs/SANCTUMS_PROMPT.md): a store room at night, four students, one bundle. The place's own terms: the
 * table is (-1..1, 0..1, 0), one comes in from -z by the door at (0, -7). The hero is the one who unwraps it.
 */
public final class OldCollection {
    /** Its beats: at the table; the paper; it is open; picked up; what to do with it; nobody speaks; the lamp dies; the end. */
    public static final int THERE = 84, PEEL = 210, OPEN = 470, PICK = 580, ARGUE = 700, HUSH = 960, DARK = 1140, LIGHT = 1164, END = 1200;
    /** The tick each layer of paper comes away. */
    public static final int[] LAYERS = {262, 318, 372, 424, OPEN};

    private static final Track HERO = new Track().mark(0, 0, -9.6, 0).mark(THERE, 0, -0.98, 0).mark(END, 0, -0.98, 0);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "room_walk"), new Cue(THERE - 4, "room_lean"), new Cue(PEEL, "room_unwrap"),
                new Cue(OPEN + 4, "room_start"), new Cue(PICK - 14, "room_pick"), new Cue(PICK + 24, "room_turn_it"), new Cue(ARGUE + 60, "room_no"),
                new Cue(HUSH - 30, "room_hold"), new Cue(DARK + 6, "room_alone"));

        @Override
        public Vec3 hero(float t) {
            return HERO.at(t);
        }

        @Override
        public float yaw(float t) {
            return HERO.yaw(t);
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        @Override
        public boolean inside(Vec3 p) {
            return Math.abs(p.x) < 7.5 && p.z > -6.4 && p.z < 6.6 && p.y > -0.6 && p.y < 4;
        }

        @Override
        public int[] heart() {
            return new int[] {28, 5, 52};
        }
    };

    private OldCollection() {}
}
