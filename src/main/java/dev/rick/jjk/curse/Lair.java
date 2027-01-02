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
    MEIJI_JINGUMAE("meiji_jingumae", "Meiji-Jingumae Station", new int[] {24, 19, 18}, new int[] {-22, 0, -12}, -90),
    // The three disasters' (docs/DISASTERS.md; tools/gen_disaster_lairs.py), further out: nobody is led there before their awakening.
    /** Season 1, episode 7: where Jogo stopped somebody's car. */
    LAKESIDE_ROAD("lakeside_road", "The Road by the Lake", new int[] {32, 9, 28}, new int[] {-28, 0, 0}, -90),
    /** Season 1, episodes 18 to 20: behind Jujutsu High. */
    JUJUTSU_FOREST("jujutsu_forest", "The Wood behind Jujutsu High", new int[] {31, 6, 29}, new int[] {0, 0, -18}, 0),
    /** Season 2, episodes 14 and 15: where the Inokashira Line comes in. */
    SHIBUYA_STATION("shibuya_station", "Shibuya Station", new int[] {31, 5, 28}, new int[] {0, 0, -25}, 0),
    /** Season 1, episode 4: what three first-years were sent into. Nothing lives in it: it is where a fighter meets the Finger Bearer ({@link dev.rick.jjk.bearer.Chamber}). */
    DETENTION_CENTRE("detention_centre", "Eishu Detention Centre", new int[] {25, 2, 34}, new int[] {1, 0, -28}, 0);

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

    /** One of the disasters': for whoever has awakened. */
    public boolean late() {
        return ordinal() >= LAKESIDE_ROAD.ordinal();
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
        KO_GUY(MEIJI_JINGUMAE, "jjk:ko_guy", new Room(-20, -16, -14, 20, -2, 14), new Room(-20, -16, -13, 20, -10, 13), new double[] {0.5, -16, 2.5}, 5),
        /** In the middle of the road. */
        JOGO(LAKESIDE_ROAD, "jjk:jogo", new Room(-32, -6, -28, 32, 20, 32), new Room(-24, -2, -9, 24, 12, 15), new double[] {6.5, 0, 0.5}, 8),
        /** On this side of the river. */
        HANAMI(JUJUTSU_FOREST, "jjk:hanami", new Room(-31, -3, -29, 31, 24, 29), new Room(-22, -3, -17, 22, 12, 22), new double[] {0.5, 0, 1.5}, 9),
        /** In the middle of the hall. */
        DAGON(SHIBUYA_STATION, "jjk:dagon", new Room(-31, -3, -28, 31, 14, 23), new Room(-30, -3, -18, 30, 12, 22), new double[] {0.5, 0, 4.5}, 10);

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
