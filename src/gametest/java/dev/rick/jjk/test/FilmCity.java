package dev.rick.jjk.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * The release film's set: a scramble crossing at the middle of a city, neon and lit windows all round, and one tower with a
 * big screen closing the street the fighters face down. Built block by block in the test world, never part of the mod.
 * Local axes: x to the right of the hero, z the way they face; y 0 is the road surface.
 */
public final class FilmCity {
    private static final int PLAZA = 26, ROAD = 8, EDGE = 66, LOT = 13;
    private static final String[] WALLS = {"light_gray_concrete", "white_concrete", "stone_bricks", "deepslate_tiles", "polished_andesite", "bricks",
            "cyan_terracotta", "gray_concrete", "smooth_sandstone", "polished_deepslate"};
    private static final String[] NEON = {"magenta", "cyan", "red", "lime", "orange", "light_blue", "pink", "yellow", "purple"};

    private final ServerLevel level;
    private final BlockPos origin;
    private final Random rnd = new Random(26);
    private final Map<String, BlockState> states = new HashMap<>();
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    private FilmCity(ServerLevel level, BlockPos origin) {
        this.level = level;
        this.origin = origin;
    }

    /** Builds it round {@code origin}, the road surface block at the crossing's middle. */
    public static void build(ServerLevel level, BlockPos origin) {
        FilmCity c = new FilmCity(level, origin);
        c.ground();
        c.lots();
        c.tower();
        c.street();
    }

    private void set(int x, int y, int z, String block) {
        BlockState s = states.computeIfAbsent(block, b -> BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(b)).defaultBlockState());
        level.setBlock(at.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static boolean road(int x, int z) {
        return Math.abs(x) <= ROAD || Math.abs(z) <= ROAD;
    }

    private void ground() {
        for (int x = -EDGE; x <= EDGE; x++) {
            for (int z = -EDGE; z <= EDGE; z++) {
                boolean plaza = Math.abs(x) <= PLAZA && Math.abs(z) <= PLAZA;
                boolean asphalt = road(x, z) || plaza && Math.abs(x) + Math.abs(z) <= PLAZA + ROAD + 4;
                for (int y = -3; y < 0; y++) set(x, y, z, y == -1 ? "gravel" : y == -3 ? "bedrock" : "stone");
                String top = asphalt ? rnd.nextInt(7) == 0 ? "gray_concrete_powder" : "gray_concrete" : rnd.nextInt(9) == 0 ? "polished_andesite" : "smooth_stone";
                // The crossings: a zebra at each road's mouth, and the two diagonals between them.
                if (asphalt && plaza) {
                    int ax = Math.abs(x), az = Math.abs(z);
                    if (ax >= 19 && ax <= 23 && az <= ROAD && Math.floorMod(z, 4) < 2) top = "white_concrete";
                    if (az >= 19 && az <= 23 && ax <= ROAD && Math.floorMod(x, 4) < 2) top = "white_concrete";
                    if (Math.abs(ax - az) <= 2 && ax + az < 34 && ax + az > 5 && Math.floorMod(x + (x * z > 0 ? z : -z), 6) < 3) top = "white_concrete";
                } else if (asphalt && (x == 0 && Math.floorMod(z, 6) < 3 || z == 0 && Math.floorMod(x, 6) < 3)) {
                    top = "white_concrete";
                }
                set(x, 0, z, top);
            }
        }
    }

    private void lots() {
        for (int gx = -5; gx <= 4; gx++) {
            for (int gz = -5; gz <= 4; gz++) {
                int x0 = gx * LOT + (gx >= 0 ? 10 : 3), z0 = gz * LOT + (gz >= 0 ? 10 : 3);
                int x1 = x0 + LOT - 2, z1 = z0 + LOT - 2;
                int nearX = x0 > 0 ? x0 : -x1, nearZ = z0 > 0 ? z0 : -z1;
                if (nearX <= ROAD || nearZ <= ROAD || nearX < PLAZA && nearZ < PLAZA || x1 > EDGE || z1 > EDGE || x0 < -EDGE || z0 < -EDGE) continue;
                int far = Math.max(nearX, nearZ);
                building(x0, z0, x1, z1, 12 + rnd.nextInt(10) + far / 4);
            }
        }
    }

    private void building(int x0, int z0, int x1, int z1, int height) {
        String wall = WALLS[rnd.nextInt(WALLS.length)], neon = NEON[rnd.nextInt(NEON.length)];
        int pitch = 2 + rnd.nextInt(3);
        height -= height % 4;
        for (int y = 1; y <= height; y++) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    boolean side = x == x0 || x == x1, end = z == z0 || z == z1;
                    if (!side && !end) {
                        if (y % 4 == 0) set(x, y, z, "smooth_stone");
                        continue;
                    }
                    boolean corner = side && end;
                    int along = side ? z - z0 : x - x0;
                    String b = wall;
                    if (!corner && y <= 3) {
                        b = y == 3 ? neon + "_concrete" : "white_stained_glass";
                    } else if (!corner && y % 4 != 0 && y % 4 != 3 && along % (pitch + 1) != 0) {
                        // One light to a window, not to a block.
                        int cell = java.util.Objects.hash(x0, z0, y / 4, along / (pitch + 1), side, side ? x : z);
                        int k = Math.floorMod(cell * 31 + (cell >> 7), 100);
                        b = k < 34 ? "ochre_froglight" : k < 44 ? "pearlescent_froglight" : "gray_stained_glass";
                    }
                    set(x, y, z, b);
                }
            }
        }
        // The shop's light, and what stands on the roof.
        for (int x = x0 + 2; x < x1; x += 4) for (int z = z0 + 2; z < z1; z += 4) set(x, 3, z, "sea_lantern");
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (x == x0 || x == x1 || z == z0 || z == z1) set(x, height + 1, z, "smooth_stone_slab");
        int tx = x0 + 3 + rnd.nextInt(4), tz = z0 + 3 + rnd.nextInt(4);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) for (int y = 1; y < 4; y++) set(tx + x, height + y, tz + z, "iron_block");
        // Signs hang off the faces that look on the crossing or the road.
        if (rnd.nextInt(4) != 0) sign(x0 > 0 ? x0 - 1 : x1 + 1, z0 + 2 + rnd.nextInt(5), true, 6, 5 + rnd.nextInt(Math.max(1, height - 12)), x0 > 0 ? 1 : -1);
        if (rnd.nextInt(4) != 0) sign(x0 + 2 + rnd.nextInt(5), z0 > 0 ? z0 - 1 : z1 + 1, false, 6, 5 + rnd.nextInt(Math.max(1, height - 12)), z0 > 0 ? 1 : -1);
    }

    /** A lit panel: coloured glass over a lantern wall, with a second colour in bands so it reads as writing. */
    private void sign(int x, int z, boolean alongZ, int w, int y0, int in) {
        String a = NEON[rnd.nextInt(NEON.length)], b = rnd.nextBoolean() ? "white" : NEON[rnd.nextInt(NEON.length)];
        int tall = 6 + rnd.nextInt(4), wide = rnd.nextBoolean() ? 3 : w;
        for (int i = 0; i < wide; i++) {
            for (int j = 0; j < tall; j++) {
                boolean rim = i == 0 || i == wide - 1 || j == 0 || j == tall - 1;
                String c = !rim && ((i * 7 + j * 5 + a.length()) % 3 != 0) ? b : a;
                set(alongZ ? x : x + i, y0 + j, alongZ ? z + i : z, c + "_stained_glass");
                set(alongZ ? x + in : x + i, y0 + j, alongZ ? z + i : z + in, "sea_lantern");
            }
        }
    }

    /** Closes the street the fighters face down: the tallest one, round-shouldered, with the big screen. */
    private void tower() {
        int z0 = 50, h = 46;
        for (int y = 1; y <= h; y++) {
            int half = y > 38 ? 9 : 13;
            for (int x = -half; x <= half; x++) {
                for (int z = z0; z <= z0 + 12; z++) {
                    boolean shell = Math.abs(x) == half || z == z0 || z == z0 + 12;
                    if (!shell) {
                        if (y % 4 == 0) set(x, y, z, "smooth_stone");
                        continue;
                    }
                    boolean lit = Math.floorMod(x * 7 + y / 4 * 13, 5) < 2;
                    set(x, y, z, y % 4 == 0 || x % 4 == 0 ? "white_concrete" : lit ? "pearlescent_froglight" : "light_blue_stained_glass");
                }
            }
        }
        // The screen: two colours sweeping against each other.
        for (int x = -10; x <= 10; x++) {
            for (int y = 12; y <= 25; y++) {
                boolean rim = Math.abs(x) == 10 || y == 12 || y == 25;
                double wave = 5 * Math.sin(y * 0.45);
                String c = rim ? "black_concrete" : Math.abs(x - wave) < 1.6 ? "white_stained_glass" : x < wave ? "blue_stained_glass" : "red_stained_glass";
                set(x, y, z0 - 1, c);
                if (!rim) set(x, y, z0, "sea_lantern");
            }
        }
    }

    /** Lamps and cherry trees round the crossing, out of the fighters' way. */
    private void street() {
        for (int sx : new int[] {-1, 1}) {
            for (int sz : new int[] {-1, 1}) {
                for (int i = 0; i < 2; i++) {
                    int x = sx * (i == 0 ? 12 : 24), z = sz * (i == 0 ? 24 : 12);
                    for (int y = 1; y <= 5; y++) set(x, y, z, "polished_blackstone_wall");
                    set(x, 6, z, "sea_lantern");
                }
                tree(sx * 22, sz * 22);
                for (int d = 32; d < 48; d += 12) {
                    tree(sx * (ROAD + 1), sz * d);
                    tree(sx * d, sz * (ROAD + 1));
                }
            }
        }
    }

    private void tree(int x, int z) {
        set(x, 0, z, "grass_block");
        for (int y = 1; y <= 4; y++) set(x, y, z, "cherry_log");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 0; dy <= 2; dy++) {
            double r = dx * dx + dz * dz + (dy - 1) * (dy - 1) * 1.6;
            if (r < 6 && !(dx == 0 && dz == 0 && dy == 0)) set(x + dx, 4 + dy, z + dz, "cherry_leaves");
        }
    }
}
