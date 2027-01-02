package dev.rick.jjk.curse;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * The places curses live in, as they are in the show (docs/LAIRS.md; tools/gen_lairs.py builds them). One of each in a world, in the
 * Hush. All numbers are the place's own coordinates: its heart is (0, 0, 0), feet on the street are at y 0, and it faces north.
 */
public enum Lair {
    /** Season 1, episode 3: abandoned, in Roppongi, next to a graveyard. */
    EMPTY_BUILDING("empty_building", "The Empty Building", new int[] {37, 5, 20}, new int[] {0, 0, -15}, 0),
    /** Season 2, episode 8: Yuji goes in by exit 2 and meets Ko-Guy on B2F. */
    MEIJI_JINGUMAE("meiji_jingumae", "Meiji-Jingumae Station", new int[] {24, 19, 18}, new int[] {-22, 0, -12}, -90);

    public final String id, title;
    /** Its heart, from the lowest corner of its template. */
    public final int[] heart;
    /** Where one stands to go in, and which way one looks. */
    public final int[] door;
    public final float yaw;

    Lair(String id, String title, int[] heart, int[] door, float yaw) {
        this.id = id;
        this.title = title;
        this.heart = heart;
        this.door = door;
        this.yaw = yaw;
    }

    public static @Nullable Lair byId(String id) {
        for (Lair l : values()) if (l.id.equals(id)) return l;
        return null;
    }

    /** Lowest and highest corner of a part of a place. */
    public record Room(int x0, int y0, int z0, int x1, int y1, int z1) {
        public boolean holds(BlockPos heart, net.minecraft.world.phys.Vec3 at) {
            double x = at.x - heart.getX(), y = at.y - heart.getY(), z = at.z - heart.getZ();
            return x >= x0 && x < x1 + 1 && y >= y0 - 0.1 && y < y1 + 1 && z >= z0 && z < z1 + 1;
        }
    }

    /**
     * Who lives where. {@code near}: with somebody in there, it is in its room. {@code room}: with a fighter in there, it has noticed.
     * {@code worth}: what there is to learn from beating it the first time.
     */
    public enum Den {
        /** Among the dummies of the boutique on the second floor. */
        MANNEQUIN(EMPTY_BUILDING, "jjk:mannequin", new Room(-14, 0, -20, 12, 10, 12), new Room(-13, 6, -7, 11, 10, 11), new double[] {3.5, 6, -4.5}, 3),
        /** One floor further up, through the broken wall, in the corner where the boxes are. */
        SHAGGY(EMPTY_BUILDING, "jjk:shaggy", new Room(-13, 9, -7, 11, 17, 11), new Room(-13, 12, -7, 3, 16, 11), new double[] {-6.5, 12, 7.5}, 4),
        /** Over the stake on B2F. */
        KO_GUY(MEIJI_JINGUMAE, "jjk:ko_guy", new Room(-20, -16, -14, 20, -2, 14), new Room(-20, -16, -13, 20, -10, 13), new double[] {0.5, -16, 2.5}, 5);

        public final Lair lair;
        public final String kind;
        public final Room near, room;
        public final double[] at;
        public final int worth;

        Den(Lair lair, String kind, Room near, Room room, double[] at, int worth) {
            this.lair = lair;
            this.kind = kind;
            this.near = near;
            this.room = room;
            this.at = at;
            this.worth = worth;
        }
    }
}
