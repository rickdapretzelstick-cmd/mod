package dev.rick.jjk.sanctum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "Seven Palms" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the walk along the shore runs along
 * x through the heart, the beach and the sea are on -z, the hotel is on +z; the room with the table is behind its long window.
 */
public final class SevenPalms {
    /** Somebody comes up behind; swings; it stops; a look; a hand; and along they come. The next one; a hand out; drawn; shut; gone.
     *  The rest; the glasses; walked at; they run; back to the others. Black; the room; glasses off; eyes; the cloth; on; said. */
    public static final int CHASE = 72, SWING = 212, STOP = 222, LOOK = 262, HAND = 326, PULL = 350, LANDS = 368,
            NEXT = 436, REACH = 470, DRAW = 492, SHUT = 622, GONE = 668, REST = 696, SHADES = 706, WALK = 752, HALT = 824, FLEE = 800, BACK = 838, CUT = 896,
            ROOM = 910, OFF = 934, EYES = 992, TAKE = 1034, HELD = 1052, WRAP = 1080, TIED = 1104, END = 1200;
    public static final Vec3 ROOM_AT = new Vec3(0, 0, 14.4), POINT = new Vec3(4.6, 1.55, 0.25);

    private static final Track HERO = new Track()
            .mark(0, -10.6, 0, -90).mark(SWING, 0, 0, -90).mark(WALK, 0, 0, -90).mark(HALT, 3.6, 0, -90).mark(BACK, 3.6, 0, 90).mark(CUT + 6, 0.2, 0, 90)
            .mark(CUT + 6, ROOM_AT.x, ROOM_AT.z, 180).mark(END, ROOM_AT.x, ROOM_AT.z, 180);
    /** The two they are with. */
    public static final Track ONE = new Track().mark(0, -9.8, 1.5, -90).mark(150, -2.35, 1.5, -90).mark(SWING - 8, -1.2, 2.7, -90).mark(SWING + 6, -1.2, 2.7, -150).mark(PULL, -1.2, 2.7, -110)
            .mark(CUT + 6, -1.2, 2.7, -100).mark(CUT + 6, -1.2, -40, 2.7, -100);
    public static final Track TWO = new Track().mark(0, -10.2, -1.5, -90).mark(150, -2.85, -1.5, -90).mark(SWING - 8, -1.7, -2.5, -90).mark(SWING + 6, -1.7, -2.5, -40).mark(BACK, -1.7, -2.5, -75)
            .mark(CUT + 6, -1.7, -2.5, -75).mark(CUT + 6, -1.7, -40, -2.5, -75);
    /** And the one who looks after TWO, a step behind her. */
    public static final Track THIRD = new Track().mark(0, -11.7, -2.3, -90).mark(150, -4.35, -2.3, -90).mark(SWING - 8, -3.1, -3.1, -90).mark(SWING + 6, -3.1, -3.1, -60).mark(CUT + 6, -3.1, -3.1, -75).mark(CUT + 6, -3.1, -40, -3.1, -75);
    /** From behind, with an oar. Past them, on to their face, and off to where the rest are. */
    public static final Track OAR = new Track().mark(0, -34, 0.4, -90).mark(CHASE, -24, 0.4, -90).mark(SWING - 2, -2.5, 0.25, -90).mark(PULL, -2.5, 0.25, -90)
            .mark(PULL + 5, -0.6, 0.9, 1.25, -90).mark(PULL + 11, 2.4, 1.0, 1.7, -90).mark(LANDS, 5.4, 0, 1.9, -90).mark(LANDS + 90, 5.4, 1.9, -90).mark(LANDS + 90, 10.2, 2.6, 90).mark(FLEE, 10.6, 2.6, -90).mark(CUT, 26, 3, -90);
    /** From in front. Dragged off their feet, held, and let go of: into the sea. */
    public static final Track NET = new Track().mark(0, 40, 0, 90).mark(NEXT - 30, 19, -0.5, 90).mark(NEXT + 36, 8.8, -0.3, 90).mark(DRAW + 20, 8.8, -0.3, 90).mark(DRAW + 84, 6.7, 0, 90).mark(DRAW + 104, 5.6, 0.7, 0.1, 90).mark(SHUT, 5.35, 0.75, 0.15, 90)
            .mark(SHUT + 3, 5.15, 0.8, 0.2, 90).mark(SHUT + 10, 8.5, 3.4, -3, 90).mark(SHUT + 20, 13.5, 5.4, -7.5, 90).mark(SHUT + 30, 17.4, 4.2, -11, 90).mark(SHUT + 40, 20, -1.4, -13.4, 90).mark(SHUT + 41, 20, -40, -13.4, 90);
    public static final Track THREE = new Track().mark(0, 40, 0, 90).mark(REST - 60, 11.4, -1.6, 90).mark(WALK + 16, 11.4, -1.6, 90).mark(FLEE - 6, 13, -1.8, 90).mark(FLEE - 6, 13, -1.8, -90).mark(CUT, 28, -1.4, -90);
    public static final Track FOUR = new Track().mark(0, 40, 0, 90).mark(REST - 60, 12.4, 0.7, 90).mark(WALK + 10, 12.4, 0.7, 90).mark(FLEE, 14.2, 0.8, 90).mark(FLEE, 14.2, 0.8, -90).mark(CUT, 28, 1, -90);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "shore_walk"), new Cue(152, "shore_walk_tilt"), new Cue(SWING, "shore_still"), new Cue(REACH - 6, "shore_draw"),
                new Cue(SHADES, "shore_glasses"), new Cue(WALK, "shore_walk"), new Cue(HALT, "shore_bored"), new Cue(BACK + 4, "shore_walk"), new Cue(CUT + 6, "shore_room"),
                new Cue(OFF, "shore_unshade"), new Cue(TAKE, "shore_blindfold"));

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

        /** Out on the walk by the sea, or in the room. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -0.6 && p.y < 4 && (Math.abs(p.x) < 16 && Math.abs(p.z) < 3.5 || Math.abs(p.x) < 5.4 && p.z > 10.6 && p.z < 18.4);
        }

        @Override
        public int[] heart() {
            return new int[] {28, 7, 22};
        }
    };

    private SevenPalms() {}

    /** How strongly things are drawn to the point (0..1). */
    public static float draw(float t) {
        return t >= SHUT ? 0 : Mth.clamp((t - DRAW) / 100, 0, 1);
    }
}
