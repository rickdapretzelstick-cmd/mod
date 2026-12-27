package dev.rick.jjk.sanctum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "Pure Love" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the heart is the middle of the court, the
 * one they are up against stands toward the gate (+z), and she comes up behind them.
 */
public final class PureLove {
    /** They look at the ring; a voice; round, to what stands behind; it is said; the ring; she comes; over them; seen whole; a hand up to hers; it gathers; let go of; where it meets the other's; that gives; dust; she goes; it is looked at. */
    public static final int LOOK = 200, HEARD = 238, ROUND = 296, SAID = 326, LIT = 386, COMES = 400, OVER = 492, WHOLE = 540, REACH = 640, GATHER = 680, BRACE = 760, LOOSE = 860,
            MET = 866, GIVES = 902, DUST = 1050, GOES = 1096, LAST = 1130, END = 1200;
    /** Where she stands, how much larger than she is in a fight, and where the light gathers (tools/gen_sanctum_anims.py has the same). */
    public static final Vec3 HER = new Vec3(0, 0, -2.7), HEART = new Vec3(0, 2.9, 2.2);
    public static final float SIZE = 2.6f;
    /** Where the other one stands. */
    public static final double FAR = 17;

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "love_worn"), new Cue(LOOK, "love_ring"), new Cue(COMES, "love_stand"), new Cue(REACH, "love_reach"), new Cue(LOOSE - 10, "love_give"), new Cue(DUST - 10, "love_after"));

        @Override
        public Vec3 hero(float t) {
            return Vec3.ZERO;
        }

        @Override
        public float yaw(float t) {
            return 0;
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        /** In the court. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -1.6 && p.y < 4 && Math.abs(p.x) < 10.5 && p.z > -12 && p.z < 24;
        }

        @Override
        public int[] heart() {
            return new int[] {21, 6, 30};
        }
    };

    private PureLove() {}

    /** The other one: pushed back over the stones by it, and then not to be seen for light. */
    public static Vec3 foe(float t) {
        if (t >= GIVES + 3) return new Vec3(0, -40, FAR);
        return new Vec3(0, 0, FAR + 1.6 * Mth.clamp((t - MET) / (GIVES - MET), 0, 1));
    }
}
