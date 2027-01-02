package dev.rick.jjk.client.disaster;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.render.Cubes;
import dev.rick.jjk.disaster.Act;
import dev.rick.jjk.disaster.Disaster;
import dev.rick.jjk.disaster.Hazard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What grows: Minecraft's own blocks, in Minecraft's own places, one out of the other. Nothing here is ever in the world: it is only drawn, so nothing
 * of anybody's is replaced and there is nothing to be had from it. A block comes out of the one before it, stays where it has come to, and when its time
 * is up draws in again; nothing that has grown moves.
 */
public final class Growth {
    /** Out, and in again (ticks). */
    private static final float OUT = 3, IN = 6;
    /** More than that of them at once there never are. */
    private static final int MOST = 9000;
    private static final List<Growth> ALL = new ArrayList<>();
    /** What one of them is standing on, or in, just now. */
    private static final Map<Integer, Growth> RIDDEN = new java.util.HashMap<>(), SHUT = new java.util.HashMap<>();

    private static final class Cell {
        final BlockPos at;
        final BlockState st;
        /** Out of which side it comes. */
        final float fx, fy, fz;
        /** When it begins to, and when it goes; and how large it gets. */
        float born, dies, big = 1;
        final boolean solid;
        int light = -1;
        boolean buried;
        /** How light each corner of each of its sides is; null: to be worked out (again). */
        float[] ao;

        Cell(BlockPos at, BlockState st, Vec3 from, float born, float dies) {
            this.at = at;
            this.st = st;
            fx = (float) from.x;
            fy = (float) from.y;
            fz = (float) from.z;
            this.born = born;
            this.dies = dies;
            solid = st.isSolidRender();
        }

        float size(float now) {
            float q = (now - born) / OUT;
            if (q <= 0) return 0;
            q = q >= 1 ? 1 : 1 - (1 - q) * (1 - q);
            return q * big * Mth.clamp((dies - now) / IN, 0, 1);
        }
    }

    /** What has only just grown; what there is to be on it waits until all about it is there. */
    private record Bare(BlockPos at, float when, float dies, double top) {}

    private final List<Bare> bare = new ArrayList<>();
    private final ClientLevel level;
    private final Map<BlockPos, Cell> cells = new java.util.LinkedHashMap<>();
    private final long began;
    private final int seed;
    private Vec3 mid, last;
    private double went;
    private float until;
    /** In a domain: how far out there is anything, what the wood there is, and how light it is. */
    private double within;
    private Block[] kinds;
    private int lit = -1;

    private Growth(ClientLevel level, Vec3 at, int seed) {
        this(level, at, seed, true);
    }

    private Growth(ClientLevel level, Vec3 at, int seed, boolean about) {
        this.level = level;
        began = level.getGameTime();
        mid = at;
        this.seed = seed;
        if (about) ALL.add(this);
    }

    static void clear() {
        ALL.clear();
        RIDDEN.clear();
        SHUT.clear();
        ROOMS.clear();
    }

    // ---------------------------------------------------------------- what it is made of

    private static BlockState log(Block b, Vec3 dir) {
        double x = Math.abs(dir.x), y = Math.abs(dir.y), z = Math.abs(dir.z);
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, y >= x && y >= z ? Direction.Axis.Y : x > z ? Direction.Axis.X : Direction.Axis.Z);
    }

    private float hash(BlockPos p, int n) {
        return Cubes.hash(p.getX() * 73 + p.getY() * 179 + p.getZ() * 283 + seed, n);
    }

    private @org.jetbrains.annotations.Nullable Cell put(BlockPos p, BlockState st, Vec3 from, float born, float dies) {
        Cell was = cells.get(p);
        if (was != null) {
            // (It is there already; and it goes when the last that leans on it does.)
            was.dies = Math.max(was.dies, dies);
            until = Math.max(until, was.dies);
            return null;
        }
        if (cells.size() >= (within > 0 ? MOST : MOST / 4) || within > 0 && Vec3.atCenterOf(p).distanceTo(mid) > within) return null;
        Cell c = new Cell(p.immutable(), st, from, born, dies);
        cells.put(c.at, c);
        until = Math.max(until, dies);
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
            Cell n = cells.get(q);
            if (n != null) n.ao = null;
        }
        return c;
    }

    /** Several have grown round one another, and no two are of the same wood. */
    private BlockState bark(BlockPos q, Vec3 p, Vec3 dir) {
        if (kinds != null) return kinds[(int) (hash(q, 1) * (kinds.length - 0.01f))].defaultBlockState();
        Vec3 a = Math.abs(dir.y) > 0.8 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), u = dir.cross(a).normalize(), w = dir.cross(u), d = Vec3.atCenterOf(q).subtract(p);
        double turn = Math.atan2(d.dot(u), d.dot(w)) / (Math.PI * 2) + (q.getX() + q.getY() + q.getZ()) * 0.07 + 8;
        int strand = (int) (turn % 1 * 5);
        float v = hash(q, 1);
        // (Wood with bark all round it: nobody has sawn this.)
        return (strand == 1 && v < 0.75f ? Blocks.MANGROVE_ROOTS : strand == 3 ? Blocks.DARK_OAK_WOOD : v < 0.14f ? Blocks.SPRUCE_WOOD : Blocks.OAK_WOOD).defaultBlockState();
    }

    /** A piece of root about {@code p}, so thick, going that way: wood inside, and outside what wood has on it. {@code top}: nothing above that. */
    private void wood(Vec3 p, Vec3 dir, double thick, float born, float dies, double top) {
        int r = Mth.ceil(thick);
        BlockPos m = BlockPos.containing(p);
        Vec3 from = dir.scale(-1);
        for (BlockPos q : BlockPos.betweenClosed(m.offset(-r, -r, -r), m.offset(r, r, r))) {
            double d = Vec3.atCenterOf(q).distanceTo(p);
            boolean heart = q.equals(m);
            if (!heart && d > thick || q.getY() + 1 > top + 0.3) continue;
            boolean out = d > thick - 0.75;
            if (put(q, bark(q, p, dir), from, born + (heart ? 0 : 0.5f + (float) d * 0.6f), dies) != null && out) bare.add(new Bare(q.immutable(), born + 4, dies, top));
        }
    }

    /** In leaf, in flower, and with something hanging from it. */
    private void dress(BlockPos p, float born, float dies, double top) {
        float v = hash(p, 2);
        if (!cells.containsKey(p)) return;
        // (Moss, where it gets the light.)
        if (hash(p, 7) < 0.6f && !cells.containsKey(p.above())) {
            Cell c = cells.get(p);
            cells.put(c.at, c = new Cell(c.at, Blocks.MOSS_BLOCK.defaultBlockState(), new Vec3(c.fx, c.fy, c.fz), c.born, c.dies));
        }
        BlockPos up = p.above(), down = p.below();
        if (v < 0.30f && up.getY() + 1 <= top && !cells.containsKey(up)) {
            put(up, (v < 0.08f ? Blocks.FLOWERING_AZALEA_LEAVES : v < 0.17f ? Blocks.AZALEA_LEAVES : flower(hash(p, 3))).defaultBlockState(), new Vec3(0, -1, 0), born + 3 * hash(p, 4), dies - 4);
        } else if (v > 0.80f) {
            Direction d = Direction.Plane.HORIZONTAL.stream().toList().get((int) (hash(p, 5) * 3.99f));
            BlockPos q = p.relative(d);
            if (!cells.containsKey(q) && q.getY() + 1 <= top) put(q, (v > 0.93f ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).defaultBlockState(), d.getUnitVec3().scale(-1), born + 3 * hash(p, 4), dies - 4);
        } else if (v > 0.56f && !cells.containsKey(down)) {
            int n = v > 0.70f ? 2 + (int) (hash(p, 6) * 2.9f) : 1;
            for (int i = 0; i < n && !cells.containsKey(p.below(i + 1)); i++)
                put(p.below(i + 1), (n == 1 ? Blocks.HANGING_ROOTS : i == n - 1 ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState(), new Vec3(0, 1, 0), born + 1 + 3 * i, dies - 5);
        }
    }

    private static Block flower(float v) {
        return v < 0.25f ? Blocks.PINK_TULIP : v < 0.45f ? Blocks.ALLIUM : v < 0.65f ? Blocks.AZURE_BLUET : v < 0.8f ? Blocks.OXEYE_DAISY : Blocks.CORNFLOWER;
    }

    private interface Way {
        Vec3 at(double k);
    }

    /** All along a way: {@code when} it is there, how {@code thick} it is there, and when it {@code goes}; by how far along (0 to 1). */
    private void along(Way way, double far, java.util.function.DoubleUnaryOperator thick, java.util.function.DoubleUnaryOperator when, java.util.function.DoubleUnaryOperator goes) {
        int n = Mth.ceil(far / 0.35);
        for (int i = 0; i <= n; i++) {
            double k = i / (double) n;
            Vec3 p = way.at(k), d = way.at(Math.min(1, k + 0.02)).subtract(way.at(Math.max(0, k - 0.02)));
            if (d.lengthSqr() < 1e-8) continue;
            wood(p, d.normalize(), thick.applyAsDouble(k), (float) when.applyAsDouble(k), (float) goes.applyAsDouble(k), 1e9);
        }
    }

    // ---------------------------------------------------------------- the things that grow

    /** One of the great ones: out of the ground, over, and down. It is where {@link Hazard#reaches} says it is. */
    static void vine(ClientLevel level, Vec3 at, Vec3 way, float size, int id) {
        Growth g = new Growth(level, at.add(way.scale(0.5)), id * 7919);
        float wait = Hazard.Kind.VINE.wait, back = wait + Hazard.VINE_FOR + 30;
        double[] there = new double[61];
        for (int i = 0; i <= 60; i++) there[i] = Hazard.reaches(i * Hazard.VINE_FOR / 60.0);
        double far = (4 + way.length() * 0.55) * 1.7 + way.length() * 0.5;
        g.along(k -> Hazard.vine(at, way, id, k), far, k -> Math.max(0.9, size * (1.42 - 0.72 * k)), k -> {
            int i = 0;
            while (i < 60 && there[i] < k) i++;
            return wait - 2 + i * Hazard.VINE_FOR / 60.0;
        }, k -> back + (1 - k) * 16);
        // And a thinner one, that has gone up round it.
        g.along(k -> {
            Vec3 p = Hazard.vine(at, way, id, k * 0.9), d = Hazard.vine(at, way, id, k * 0.9 + 0.01).subtract(p).normalize(), u = d.cross(new Vec3(0.2, 1, 0.1)).normalize(), w = d.cross(u);
            double an = k * 15 + id, o = size * (1.42 - 0.7 * k) + 0.7;
            return p.add(u.scale(Math.cos(an) * o)).add(w.scale(Math.sin(an) * o));
        }, far * 1.5, k -> 0.5, k -> {
            int i = 0;
            while (i < 60 && there[i] < k * 0.9) i++;
            return wait + 2 + i * Hazard.VINE_FOR / 60.0;
        }, k -> back + (1 - k) * 15);
        // What holds it: others, out from its foot and into the ground.
        for (int i = 0; i < 6; i++) {
            Vec3 o = Vec3.directionFromRotation(0, i * 60 + 40 * Cubes.hash(id, i));
            double r = size * (1.5 + 0.9 * Cubes.hash(id + i, 3));
            g.along(k -> at.add(o.scale(size * 0.6 + r * k)).add(0, 1.4 - 2.1 * k, 0), r + 2, k -> 0.5, k -> wait + 1 + k * 5, k -> back + 14);
        }
    }

    /** Straight up, as thorns do: thick below, and a point. {@code for_}: how long it stands. */
    private void thorn(Vec3 at, double wide, double high, float born, float dies, int n) {
        int r = Mth.ceil(wide);
        BlockPos m = BlockPos.containing(at.add(0, 0.1, 0));
        for (BlockPos q : BlockPos.betweenClosed(m.offset(-r, 0, -r), m.offset(r, 0, r))) {
            double d = Math.sqrt(Mth.square(q.getX() + 0.5 - at.x) + Mth.square(q.getZ() + 0.5 - at.z));
            if (d > wide && !q.equals(m)) continue;
            float v = hash(q, 10 + n);
            int tall = Math.max(1, (int) Math.round(high * (1 - 0.62 * d / wide) * (0.72 + 0.5 * v)));
            for (int y = 0; y < tall; y++) {
                float w = hash(q.above(y), 11);
                boolean tip = y == tall - 1 && tall > 1;
                Cell c = put(q.above(y), tip ? Blocks.OAK_WOOD.defaultBlockState() : y == 0 && w < 0.4f ? Blocks.ROOTED_DIRT.defaultBlockState() : w < 0.35f ? Blocks.MANGROVE_ROOTS.defaultBlockState() : w < 0.55f ? Blocks.DARK_OAK_WOOD.defaultBlockState() : Blocks.OAK_WOOD.defaultBlockState(),
                        new Vec3(0, -1, 0), born + y * 0.45f + v, dies + (tall - y) * 1.1f);
                if (c != null && tip) c.big = 0.6f;
            }
        }
    }

    static void column(ClientLevel level, Vec3 at, float size, int id) {
        Growth g = new Growth(level, at, id * 7919);
        g.thorn(at, size, 3.4, Hazard.Kind.COLUMN.wait - 1, Hazard.Kind.COLUMN.wait + Hazard.Kind.COLUMN.lasts + 3, 0);
    }

    static void line(ClientLevel level, Vec3 at, Vec3 way, float size, int id, java.util.function.DoubleUnaryOperator floor) {
        Growth g = new Growth(level, at.add(way.scale(0.5)), id * 7919);
        Vec3 dir = way.normalize(), side = new Vec3(-dir.z, 0, dir.x);
        for (int i = 0; i * 1.1 < way.length(); i++) {
            double s = i * 1.1;
            float v = Cubes.hash(i + id, 31), born = Hazard.Kind.LINE.wait + (float) (s / Hazard.LINE_FAST);
            Vec3 p = at.add(dir.scale(s)).add(side.scale((v - 0.5) * size * 0.9)).add(0, floor.applyAsDouble(s), 0);
            g.thorn(p, size * 0.75, 1.6 + 1.3 * Cubes.hash(i + id, 32), born - 1, born + 9 + 3 * v, i & 7);
        }
    }

    /** All round, and over; and then it goes on growing, inward. */
    static void cage(ClientLevel level, Vec3 at, float size, int id) {
        Growth g = new Growth(level, at, id * 7919);
        float wait = Hazard.Kind.CAGE.wait, gone = wait + Hazard.Kind.CAGE.lasts;
        double high = size * 1.25;
        for (int s = 0; s < 14; s++) {
            boolean stout = s % 4 == 0;
            double way = s % 2 == 0 ? 1 : -1, a0 = s * Math.PI / 7, late = 5 * Cubes.hash(s + id, 160);
            g.along(k -> {
                double an = a0 + way * k * 1.15, r = size * Math.cos(k * 1.53);
                return at.add(Math.cos(an) * r, high * Math.sin(k * 1.53), Math.sin(an) * r);
            }, size * 1.9, k -> stout && k < 0.45 ? 1.1 : 0.87, k -> late + k * 24, k -> gone + 8 * k);
        }
        // (Every one of them puts out more, toward the middle, until there is no more middle.)
        Vec3 up = new Vec3(0, 1, 0);
        for (double r = size - 1; r > 0.8; r -= 1) {
            float born = wait - 16 + 15 * (float) ((size - 1 - r) / (size - 1.8));
            int n = (int) (r * r * 3.6);
            for (int i = 0; i < n; i++) {
                double u = (i + 0.5) / n, an = i * 2.39996 + r, h = r * Math.sqrt(1 - u * u);
                Vec3 o = new Vec3(Math.cos(an) * h, u * r * 1.2, Math.sin(an) * h);
                BlockPos p = BlockPos.containing(at.add(o).add(0, 0.1, 0));
                float v = g.hash(p, 161);
                if (v > 0.66f) continue;
                Cell c = g.put(p, (v < 0.22f ? Blocks.OAK_WOOD : v < 0.34f ? Blocks.DARK_OAK_WOOD : Blocks.MANGROVE_ROOTS).defaultBlockState(), o.normalize(), born + 1.5f * v, gone + 3 * v);
                if (c != null && v >= 0.52f) c.big = 0.7f;
            }
        }
    }

    /** A mountain: what it is made of comes up from under it, all the way up, and it stands there. */
    static void mountain(ClientLevel level, Vec3 at, float size, int id) {
        Growth g = new Growth(level, at, id * 7919);
        float wait = Hazard.Kind.MOUNT.wait, gone = wait + Hazard.Kind.MOUNT.lasts;
        int r = Mth.ceil(size);
        double open = size * 0.17;
        BlockPos m = BlockPos.containing(at.add(0, 0.1, 0));
        int[][] tall = new int[2 * r + 3][2 * r + 3];
        for (int x = -r - 1; x <= r + 1; x++) for (int z = -r - 1; z <= r + 1; z++) {
            double an = Math.atan2(z, x), d = Math.sqrt(x * x + z * z) + (Math.sin(an * 7 + id) * 0.5 + Math.sin(an * 13) * 0.3) * 0.8, k = 1 - d / size;
            tall[x + r + 1][z + r + 1] = k <= 0 ? 0 : d < open ? (int) (size * Hazard.MOUNT_HIGH * 0.72) : Math.max(1, (int) Math.round(size * Hazard.MOUNT_HIGH * Math.pow(k, 1.18) * 1.08));
        }
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            int h = tall[x + r + 1][z + r + 1], low = Math.min(Math.min(tall[x + r][z + r + 1], tall[x + r + 2][z + r + 1]), Math.min(tall[x + r + 1][z + r], tall[x + r + 1][z + r + 2]));
            double an = Math.atan2(z, x), d = Math.sqrt(x * x + z * z);
            boolean runs = Math.abs(Math.sin(an * 2.5 + 0.5 * Math.sin(d + id))) < 0.16 + 0.5 / (d + 1), mouth = d < open;
            // (Only its skin: nobody sees the rest.)
            for (int y = Math.max(0, Math.min(low, h - 1) - 1); y < h; y++) {
                BlockPos p = m.offset(x, y, z);
                float v = g.hash(p, 133);
                BlockState st = mouth || runs && y >= h - 2 ? Blocks.MAGMA_BLOCK.defaultBlockState() : v < 0.05f ? Blocks.MAGMA_BLOCK.defaultBlockState() : v < 0.45f ? log(Blocks.BASALT, new Vec3(0, 1, 0)) : v < 0.72f ? Blocks.BLACKSTONE.defaultBlockState() : v < 0.9f ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.TUFF.defaultBlockState();
                g.put(p, st, new Vec3(0, -1, 0), wait - 2 + y * 0.8f + v, gone + (h - y) * 0.9f);
            }
        }
    }

    /**
     * What one of them is made out of, where there was nothing ({@link Act#ARRIVE}): it heaps up off the ground, higher than a house; goes, from below, as it
     * is used up; and what is left of it lies round the spot till it comes down there.
     */
    static void heap(ClientLevel level, dev.rick.jjk.disaster.Element e, Vec3 at, int id) {
        Growth g = new Growth(level, at, id * 7919);
        BlockPos m = BlockPos.containing(at.add(0, 0.1, 0));
        float left = Act.ARRIVE.beats[1] - 4;
        // (What is left of it lies behind it, as whoever it came for sees it: nothing in between.)
        var eyes = Minecraft.getInstance().player;
        Vec3 to = eyes == null ? new Vec3(0, 0, 1) : eyes.position().subtract(at).multiply(1, 0, 1).normalize();
        if (e == dev.rick.jjk.disaster.Element.WOOD) {
            // Out of the ground all round, over, and wound about one another.
            for (int w = 0; w < 7; w++) {
                double a0 = w * Math.PI * 2 / 7 + id, out = 5.2 + 1.6 * Cubes.hash(w, id), first = 3 + w * 1.5;
                g.along(k -> {
                    double a = a0 + k * 3.4, r = Mth.lerp(Math.pow(k, 0.7), out, 1.3);
                    return at.add(Math.cos(a) * r, -0.6 + 6.2 * Math.pow(k, 1.5) + 1.2 * Math.sin(k * Math.PI), Math.sin(a) * r);
                }, 11, k -> 0.95 - 0.35 * k, k -> first + k * 38, k -> k < 0.3 && Math.cos(a0 + k * 3.4) * to.x + Math.sin(a0 + k * 3.4) * to.z < 0.1 ? left + 8 * k : 62 + 38 * k);
            }
            return;
        }
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = 0; y <= 6; y++) {
            BlockPos p = m.offset(x, y, z);
            double lump = 0.5 * Math.sin(x * 1.3 + id) * Math.cos(z * 1.1) + 0.3 * Math.sin(y * 1.7 + x), d = Math.sqrt((x * x + z * z) / 8.4 + (y - 2.9) * (y - 2.9) / 12.5) + lump * 0.14, far = Math.sqrt(x * x + z * z);
            float v = g.hash(p, 141);
            boolean rim = y == 0 && far > 2.2 && far < 5.6 && v < 1.25f - far * 0.19f || y == 1 && far > 2.6 && far < 4 && v < 0.3f;
            if (!rim && (d > 1 || d < 0.66)) continue;
            // (It runs down it in veins.)
            double an = Math.atan2(z, x);
            boolean vein = Math.abs(Math.sin(an * 2.5 + y * 0.8 + id)) < 0.34;
            BlockState st = vein || v < 0.12f ? Blocks.MAGMA_BLOCK.defaultBlockState() : v < 0.42f ? Blocks.BLACKSTONE.defaultBlockState() : v < 0.7f ? log(Blocks.BASALT, new Vec3(0, 1, 0)) : Blocks.SMOOTH_BASALT.defaultBlockState();
            g.put(p, st, new Vec3(0, -1, 0), 4 + y * 6 + 5 * v, rim ? (x * to.x + z * to.z < 0.25 * far ? left : 98) + 7 * v : 53 + y * 4.5f + 6 * v);
        }
    }

    /**
     * It grows, and it is standing on the end of it. Up under its feet first; then on, out ahead of it, wherever it goes; down from that, every few
     * blocks, another into the ground; and all of that stays where it is.
     */
    static void rides(Disaster e, int t, Vec3 at) {
        if (!(e.level() instanceof ClientLevel level)) return;
        Growth g = RIDDEN.get(e.getId());
        if (g == null || t <= 2) {
            RIDDEN.put(e.getId(), g = new Growth(level, at, e.getId() * 7919 + e.turn()));
            g.last = at;
            // (It takes hold first.)
            Growth h = g;
            for (int i = 0; i < 9; i++) {
                Vec3 o = Vec3.directionFromRotation(0, i * 40 + 20 * Cubes.hash(g.seed, i));
                double r = 2.2 + 2.0 * Cubes.hash(g.seed, i + 20);
                g.along(k -> at.add(o.scale(0.8 + r * k)).add(0, 1.9 * (1 - k) * (1 - k) - 0.5 * k, 0), r + 1.5, k -> k < 0.4 ? 0.9 : 0.5, k -> 2 + (1 - k) * 8, k -> 118 + 6 * k);
            }
        }
        float now = level.getGameTime() - g.began, dies = now + 92;
        Vec3 was = g.last, d = at.subtract(was);
        double far = d.length();
        if (far < 0.05) return;
        g.last = at;
        g.mid = g.mid.lerp(at, 0.06);
        boolean climbs = d.horizontalDistance() < 0.25;
        Vec3 dir = d.normalize();
        int n = Mth.ceil(far / 0.5);
        Vec3 flat = climbs ? Vec3.directionFromRotation(0, e.getYRot()) : d.multiply(1, 0, 1).normalize(), side = new Vec3(-flat.z, 0, flat.x);
        double top = Math.round(at.y);
        for (int i = 1; i <= n; i++) {
            Vec3 p = was.lerp(at, i / (double) n);
            double s = climbs ? p.y : g.went + d.horizontalDistance() * i / n, swell = 1.75 + 0.35 * Math.sin(s * 0.55 + g.seed);
            g.wood(p.add(side.scale(0.55 * Math.sin(s * 0.4 + g.seed))).add(0, climbs ? -1.05 : -swell + 0.45, 0), dir, swell, now - 1.5f, dies, top);
            // (Two more go along with it, over and under.)
            for (int j = 0; j < 2; j++) {
                double an = s * 0.5 + j * Math.PI, o = 2.3 + 0.3 * Math.sin(s * 0.3);
                Vec3 q = climbs ? p.add(side.scale(Math.cos(an) * 1.9)).add(flat.scale(Math.sin(an) * 1.9)).add(0, -1.5, 0) : p.add(side.scale(Math.cos(an) * o)).add(0, -1.5 + 1.5 * Math.sin(an), 0);
                g.wood(q, dir, 0.87, now + 1, dies - 3, Math.abs(Math.cos(an)) > 0.8 ? top + 1 : top);
            }
        }
        if (climbs) return;
        // Ahead of it, thinner: the next of it.
        for (double s = 1; s < 4.4; s += 0.5) g.wood(at.add(dir.scale(s)).add(0, -1.05, 0), dir, 1.35 - 0.2 * s, now + (float) s * 0.9f - 1, dies, Math.round(at.y));
        double before = g.went;
        g.went += d.horizontalDistance();
        int k0 = (int) (g.went / 3.4);
        if ((int) (before / 3.4) == k0) return;
        float v = Cubes.hash(g.seed + k0, 40), w = Cubes.hash(g.seed + k0, 41);
        Vec3 o = side.scale(k0 % 2 == 0 ? 1 : -1);
        if (k0 % 2 == 0 || v < 0.5f) {
            // One goes down.
            Vec3 a = at.add(0, -2.2, 0), b = Hazard.ground(level, a.add(o.scale(1.8 + 2.4 * v)).add(flat.scale(1.5 * w)), 0.5, 12);
            double h = a.distanceTo(b);
            if (b.y < a.y - 1) {
                g.along(k -> a.lerp(b, k).add(o.scale(1.3 * Math.sin(k * Math.PI))), h * 1.2, k -> k > 0.8 ? 1.2 : 0.9, k -> now + 2 + k * h * 0.9, k -> dies + 4);
                g.thorn(b, 1.5, 1.5, (float) (now + 2 + h * 0.9), dies + 4, k0 & 7);
            }
        } else {
            // And one goes up beside it, and opens.
            Vec3 a = at.add(0, -1, 0), b = a.add(o.scale(4.0 + 1.2 * w)).add(0, 1.4 + 2.2 * v, 0);
            g.along(k -> a.lerp(b, k).add(0, -0.8 * Math.sin(k * Math.PI), 0), 5, k -> 0.5, k -> now + 2 + k * 5, k -> dies - 8 * k);
            for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(b).offset(-2, -1, -2), BlockPos.containing(b).offset(2, 2, 2))) {
                double r = Vec3.atCenterOf(q).distanceTo(b.add(0, 0.4, 0));
                if (r < 1.45 + 1.0 * g.hash(q, 42)) g.put(q.immutable(), (g.hash(q, 43) < 0.45f ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).defaultBlockState(), b.subtract(Vec3.atCenterOf(q)).normalize(), now + 7 + (float) r * 2, dies - 10);
            }
        }
    }

    /** Shut in: from the floor up, and over its head. */
    static void shuts(Disaster e, int t, Vec3 at) {
        if (t != 3 || !(e.level() instanceof ClientLevel level)) return;
        Growth g = new Growth(level, at, e.getId() * 7919 + e.turn());
        SHUT.put(e.getId(), g);
        double high = e.getBbHeight() + 1.1, half = high / 2;
        Vec3 m = at.add(0, half - 0.2, 0);
        for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(m).offset(-4, -5, -4), BlockPos.containing(m).offset(4, 5, 4))) {
            Vec3 c = Vec3.atCenterOf(q).subtract(m);
            double an = Math.atan2(c.z, c.x), r = Math.sqrt(Mth.square(c.horizontalDistance() / 2.35) + Mth.square(c.y / (half + 0.6)));
            if (r > 1.06 || r < 0.66 || q.getY() < at.y - 0.6) continue;
            // (Round it, all of them one way.)
            double turn = (an / Math.PI * 2 + c.y * 0.55 + 20) % 1;
            float v = g.hash(q, 104), born = (float) ((c.y + half) / high * 13 + 2 * v);
            BlockState st = (turn < 0.42 ? Blocks.OAK_WOOD : turn < 0.7 ? Blocks.DARK_OAK_WOOD : v < 0.6f ? Blocks.MANGROVE_ROOTS : Blocks.MOSS_BLOCK).defaultBlockState();
            if (g.put(q.immutable(), st, new Vec3(Math.sin(an), -0.5, -Math.cos(an)), born, 400) == null || v > 0.16f) continue;
            // Buds on it: when those are open, so is that.
            Direction d = Direction.getApproximateNearest(c.x, 0, c.z);
            g.put(q.relative(d), Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), d.getUnitVec3().scale(-1), 26 + 110 * v, 400);
        }
    }

    // ---------------------------------------------------------------- the insides of the three domains

    private static final Map<Integer, Growth> ROOMS = new java.util.HashMap<>();

    /** What stands in a disaster's domain, of blocks: {@code ps} is at its centre, {@code since} is how long it has been shut, {@code mine} what of it is its own. */
    public static void room(SubmitNodeCollector c, PoseStack ps, int id, dev.rick.jjk.disaster.DisasterDomain of, Vec3 at, float r, float since, java.util.function.Predicate<Vec3> mine) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        models();
        Growth g = ROOMS.get(id);
        if (g == null || g.level != level || g.mid.distanceToSqr(at) > 0.01) {
            g = new Growth(level, at, id * 7919, false);
            g.within = r - 0.6;
            g.lit = LightCoordsUtil.FULL_BRIGHT;
            switch (of.element()) {
                case FIRE -> g.coffin(r);
                case WOOD -> g.grove(r);
                case WATER -> g.shore(r);
            }
            ROOMS.put(id, g);
        }
        Growth room = g;
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        List<Cell> seen = new ArrayList<>(g.cells.size());
        for (Cell x : g.cells.values()) if (since > x.born && mine.test(Vec3.atCenterOf(x.at))) {
            if (x.ao == null) g.shades(x, since);
            seen.add(x);
        }
        ps.pushPose();
        ps.translate(cam.x - at.x, cam.y - at.y, cam.z - at.z);
        c.submitCustomGeometry(ps, RenderTypes.cutoutMovingBlock(), (pose, buf) -> {
            Matrix4f m = pose.pose();
            Vector3f v = new Vector3f(), n = new Vector3f();
            for (Cell x : seen) room.draw(x, since, cam, m, pose, buf, v, n);
        });
        ps.popPose();
    }

    private static final float STAYS = 1e9f;

    private Vec3 out(double angle, double far, double up) {
        return mid.add(Math.cos(angle) * far, up, Math.sin(angle) * far);
    }

    private void post(Vec3 p, BlockState st, Vec3 from, float born) {
        put(BlockPos.containing(p), st, from, born, STAYS);
    }

    /** A rounded heap, or a crown: only what can be seen of it. */
    private void heap(Vec3 p, double wide, double high, float born, Block... of) {
        int w = Mth.ceil(wide), h = Mth.ceil(high);
        BlockPos m = BlockPos.containing(p);
        for (BlockPos q : BlockPos.betweenClosed(m.offset(-w, -h, -w), m.offset(w, h, w))) {
            Vec3 o = Vec3.atCenterOf(q).subtract(p);
            double d = Math.sqrt((o.x * o.x + o.z * o.z) / (wide * wide) + o.y * o.y / (high * high)) + 0.28 * hash(q, 71);
            if (d > 1.08 || d < 0.45 || q.getY() < Mth.floor(mid.y + 0.01)) continue;
            put(q, of[(int) (hash(q, 72) * (of.length - 0.01f))].defaultBlockState(), d < 0.01 ? new Vec3(0, -1, 0) : o.normalize().scale(-1), born + 3 * (float) d, STAYS);
        }
    }

    /** The inside of a volcano: its ribs, the banks of what runs down it, and teeth. */
    private void coffin(float r) {
        int seed = this.seed / 7919 * 17;
        kinds = new Block[] {Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.DEEPSLATE, Blocks.MAGMA_BLOCK};
        for (int i = 0; i < 10; i++) {
            double a = Mth.TWO_PI * (i + 0.25) / 10;
            int n = i;
            along(k -> out(a + Math.sin(k * 21 + n) * 0.03, r * 0.90 * Math.cos(k * 1.32), r * 0.90 * Math.sin(k * 1.32)), r * 1.19, k -> 1.35 - 0.75 * k, k -> -10, k -> STAYS);
        }
        // (As DisasterRooms has the lava.)
        for (int i = 0; i < 9; i++) {
            float a = Mth.TWO_PI * (i + 0.5f * Cubes.hash(i, seed)) / 9, wide = 0.5f + 1.3f * Cubes.hash(i, seed + 1), top = r * (0.45f + 0.35f * Cubes.hash(i, seed + 2));
            for (double y = 0; y < top; y += 0.5) for (int m = -1; m <= 1; m += 2) {
                double far = Math.sqrt(Math.max(1, r * r * 0.88 - y * y)), bend = Math.sin(y / 0.55 * 0.45 + i) * 0.45, an = a + (m * (Math.max(1, Math.round(wide / 0.5f)) * 0.5 + 0.55) + bend) / far;
                post(out(an, far - 0.3, y), (hash(BlockPos.containing(out(an, far, y)), 74) < 0.2f ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), new Vec3(0, -1, 0), -10);
            }
        }
        // The rim of what it runs into.
        double rim = Math.sqrt(r * r * 0.88) - 1.9;
        for (int i = 0; i < 180; i++) {
            Vec3 p = out(Mth.TWO_PI * i / 180, rim, 0.1);
            float v = hash(BlockPos.containing(p), 75);
            if (v < 0.86f) post(p, (v < 0.16f ? Blocks.MAGMA_BLOCK : v < 0.5f ? Blocks.SMOOTH_BASALT : Blocks.BLACKSTONE).defaultBlockState(), new Vec3(0, -1, 0), -10);
        }
        for (int i = 0; i < 6; i++) heap(out(Cubes.hash(i, seed + 40) * Mth.TWO_PI, rim - 0.6, 0), 1.3 + 1.2 * Cubes.hash(i, seed + 41), 1 + 1.6 * Cubes.hash(i, seed + 42), -10, Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.DEEPSLATE, Blocks.MAGMA_BLOCK);
        // Teeth, from above.
        for (int i = 0; i < 26; i++) {
            double a = Cubes.hash(i, seed + 5) * Mth.TWO_PI, far = r * (0.25 + 0.5 * Cubes.hash(i, seed + 6)), top = Math.sqrt(Math.max(1, r * r * 0.9 - far * far));
            int n = 2 + (int) (4 * Cubes.hash(i, seed + 7));
            for (int k = 0; k < n; k++) {
                BlockState st = k < n - 1 ? (k == 0 ? Blocks.BLACKSTONE : Blocks.BASALT).defaultBlockState() : Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.VERTICAL_DIRECTION, Direction.DOWN);
                post(out(a, far, top - k), st, new Vec3(0, 1, 0), -10);
            }
        }
    }

    /** A wood in blossom, and the oldest tree in it over half of everything; it comes up as the place shuts. */
    private void grove(float r) {
        int seed = this.seed / 7919 * 17;
        for (int i = 0; i < 11; i++) {
            double a = Mth.TWO_PI * (i + 0.6 * Cubes.hash(i, seed)) / 11, far = r * (0.74 + 0.09 * Cubes.hash(i, seed + 1)), tall = 4.5 + 3.2 * Cubes.hash(i, seed + 2);
            if (Math.abs(Mth.wrapDegrees(Math.toDegrees(a - 0.9))) < 17) continue;
            Vec3 foot = out(a, far, 0);
            int n = i;
            kinds = i % 3 == 0 ? new Block[] {Blocks.OAK_WOOD} : new Block[] {Blocks.CHERRY_WOOD};
            along(k -> foot.add(Math.sin(k * 4 + n) * 0.7 * k, k * tall, Math.cos(k * 3 + n) * 0.5 * k), tall, k -> k < 0.14 ? 0.9 : 0.55, k -> n * 1.5 + k * 12, k -> STAYS);
            heap(foot.add(0, tall + 0.4, 0), 2.5 + Cubes.hash(i, seed + 3), 1.9, n * 1.5f + 11, i % 3 == 0 ? new Block[] {Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES} : new Block[] {Blocks.CHERRY_LEAVES});
        }
        bare.clear();
        // The oldest of them.
        kinds = null;
        double ta = 0.9, tall = r * 0.45;
        Vec3 foot = out(ta, r * 0.72, 0);
        along(k -> foot.add(Math.sin(k * 5) * 0.5, k * tall, Math.cos(k * 4) * 0.4), tall, k -> 1.7 + 1.5 * Math.max(0, 0.25 - k) * 4 * 0.9, k -> 4 + k * 14, k -> STAYS);
        for (int b = 0; b < 7; b++) {
            double an = ta + Math.PI + (b - 3) * 0.34, len = r * (0.66 + 0.35 * Cubes.hash(b, seed + 31));
            int n = b;
            Way bough = k -> foot.add(Math.cos(an + 0.25 * k * Math.sin(n)) * k * len, tall - 0.5 + r * 0.22 * Math.sin(k * 1.9), Math.sin(an + 0.25 * k * Math.sin(n)) * k * len);
            along(bough, len, k -> 1.15 - 0.55 * k, k -> 16 + k * 16, k -> STAYS);
            for (int i = 2; i * 1.7 < len; i++) {
                double k = i * 1.7 / len;
                Vec3 p = bough.at(k);
                heap(p.add(0, 0.7, 0), 1.5 + 0.9 * Cubes.hash(b * 9 + i, seed + 32), 1.25, 19 + (float) k * 16, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES);
                if (i % 2 == 1) continue;
                // And hanging off it, lights.
                BlockPos q = BlockPos.containing(p);
                while (cells.containsKey(q)) q = q.below();
                int drop = 2 + (int) (5 * Cubes.hash(b * 20 + i, seed + 33));
                for (int j = 0; j < drop; j++) put(q.below(j), (j == drop - 1 ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState().setValue(net.minecraft.world.level.block.CaveVines.BERRIES, (j + i) % 2 == 0), new Vec3(0, 1, 0), 24 + (float) k * 16 + 2 * j, STAYS);
            }
        }
        for (Bare b : List.copyOf(bare)) if (hash(b.at, 78) < 0.6f) dress(b.at, b.when, STAYS, 1e9);
        bare.clear();
        // Flowers, thicker and thicker toward the edge.
        for (int i = 0; i < 300; i++) {
            BlockPos p = BlockPos.containing(out(Cubes.hash(i, seed + 6) * Mth.TWO_PI, r * (0.40 + 0.5 * Math.sqrt(Cubes.hash(i, seed + 5))), 0.1));
            float v = hash(p, 79);
            if (!cells.containsKey(p)) put(p, (v < 0.12f ? Blocks.FLOWERING_AZALEA : v < 0.2f ? Blocks.MOSS_CARPET : flower((v - 0.2f) / 0.8f)).defaultBlockState(), new Vec3(0, -1, 0), 4 + 20 * hash(p, 80), STAYS);
        }
    }

    /** A beach: palms and rocks on the one side, and a reef out in the water on the other. */
    private void shore(float r) {
        int seed = this.seed / 7919 * 17;
        kinds = new Block[] {Blocks.JUNGLE_WOOD};
        BlockState leaf = Blocks.JUNGLE_LEAVES.defaultBlockState();
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * (0.62 + 0.76 * (i + 0.5 * Cubes.hash(i, seed + 1)) / 6), far = r * 0.80, tall = 5.5 + 3 * Cubes.hash(i, seed + 2), lean = 1.2 + 1.8 * Cubes.hash(i, seed + 3);
            along(k -> out(a, far - lean * k * k, k * tall), tall, k -> 0.45, k -> -10, k -> STAYS);
            BlockPos top = BlockPos.containing(out(a, far - lean, tall)).above();
            post(Vec3.atCenterOf(top), leaf, new Vec3(0, -1, 0), -10);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                boolean slant = x != 0 && z != 0;
                Vec3 in = new Vec3(-x, 0, -z).normalize();
                int[] down = slant ? new int[] {0, 1} : new int[] {0, 0, 1, 2};
                for (int k = 0; k < down.length; k++) {
                    post(Vec3.atCenterOf(top.offset(x * (k + 1), -down[k], z * (k + 1))), leaf, in, -10);
                    // (So that it holds together where it bends.)
                    if (slant && k == 1) post(Vec3.atCenterOf(top.offset(x * 2, -1, z)), leaf, in, -10);
                }
            }
        }
        bare.clear();
        for (int i = 0; i < 5; i++) heap(out(Math.PI * (0.55 + 0.9 * (i + 0.6 * Cubes.hash(i, seed + 40)) / 5), r * 0.86, 0), 1.2 + 1.6 * Cubes.hash(i, seed + 41), 0.9 + 1.7 * Cubes.hash(i, seed + 42), -10, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.SANDSTONE, Blocks.STONE);
        Block[][] coral = {{Blocks.BRAIN_CORAL_BLOCK, Blocks.BUBBLE_CORAL_BLOCK}, {Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK}, {Blocks.TUBE_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK}, {Blocks.HORN_CORAL_BLOCK, Blocks.PRISMARINE}};
        for (int i = 0; i < 7; i++) heap(out((i - 3) * 0.3 + 0.1 * Cubes.hash(i, seed + 43), r * (0.66 + 0.16 * Cubes.hash(i, seed + 44)), 0), 1.0 + 0.9 * Cubes.hash(i, seed + 45), 0.8 + 1.1 * Cubes.hash(i, seed + 46), -10, coral[i % 4]);
    }

    static void tick(ClientLevel level) {
        long time = level.getGameTime();
        ROOMS.keySet().removeIf(id -> !dev.rick.jjk.client.ClientState.DOMAINS.containsKey(id));
        RIDDEN.keySet().removeIf(id -> !(level.getEntity(id) instanceof Disaster d) || d.act() != Act.RIDE);
        SHUT.entrySet().removeIf(s -> {
            if (level.getEntity(s.getKey()) instanceof Disaster d && d.act() == Act.WARD && d.into() < Act.WARD.lands) return false;
            s.getValue().bursts(time);
            return true;
        });
        for (Iterator<Growth> it = ALL.iterator(); it.hasNext(); ) {
            Growth g = it.next();
            float now = time - g.began;
            if (g.level != level || now < 0 || now > g.until) {
                it.remove();
                continue;
            }
            g.bare.removeIf(b -> {
                if (now < b.when) return false;
                g.dress(b.at, b.when, b.dies, b.top);
                return true;
            });
            int heard = 0;
            for (Iterator<Cell> i = g.cells.values().iterator(); i.hasNext(); ) {
                Cell c = i.next();
                if (now > c.dies) {
                    i.remove();
                    continue;
                }
                if (now < c.born - 1) continue;
                if (c.light == -1 || (time + c.at.hashCode()) % 12 == 0 || now < c.born + 3) {
                    BlockState in = level.getBlockState(c.at);
                    c.buried = in.isSolidRender();
                    if (!c.buried) c.light = LightCoordsUtil.getLightCoords(level, c.at);
                }
                // (Leaves come off it as it goes.)
                if (c.dies - now < IN && heard < 3 && g.hash(c.at, (int) time) < 0.02f) {
                    heard++;
                    Voxels.loose(Vec3.atCenterOf(c.at), new Vec3(0.02, 0.01, 0.02), 0.06f, c.solid ? 0x6A4A30 : 0x6E9A3E, c.solid ? 0x3A2818 : 0xFFB9D4, 26, 0.008f, null);
                }
            }
        }
    }

    /** All of it at once, outward. */
    private void bursts(long time) {
        float now = time - began;
        for (Cell c : cells.values()) {
            if (now > c.born) for (int i = 0; i < 2; i++) Voxels.chip(Vec3.atCenterOf(c.at), Vec3.atCenterOf(c.at).subtract(mid).multiply(1, 0.4, 1).normalize().scale(0.28 + 0.2 * hash(c.at, 50 + i)).add(0, 0.12 + 0.2 * hash(c.at, 52 + i), 0), 0.12f + 0.16f * hash(c.at, 54 + i), c.solid ? hash(c.at, 56 + i) < 0.5f ? 0x6A4A30 : 0xB08F55 : 0x6E9A3E, 50);
            c.dies = now + 2;
        }
        until = now + 2;
    }

    // ---------------------------------------------------------------- what there is to be seen

    /** A block's sides, by which way they face; and last what it has inside. */
    private record Model(BakedQuad[][] sides) {}

    private static final Map<BlockState, Model> MODELS = new IdentityHashMap<>();
    private static BlockStateModelSet of;
    private static final Direction[] WAYS = Direction.values();
    private static final float[] SHADE = new float[6];

    static {
        for (Direction d : WAYS) SHADE[d.ordinal()] = d == Direction.UP ? 1 : d == Direction.DOWN ? 0.5f : d.getAxis() == Direction.Axis.Z ? 0.8f : 0.6f;
    }

    private static Model model(BlockState st) {
        return MODELS.computeIfAbsent(st, s -> {
            List<BlockStateModelPart> parts = new ArrayList<>();
            of.get(s).collectParts(RandomSource.create(42), parts);
            BakedQuad[][] sides = new BakedQuad[7][];
            for (int i = 0; i < 7; i++) {
                List<BakedQuad> q = new ArrayList<>();
                for (BlockStateModelPart p : parts) q.addAll(p.getQuads(i == 6 ? null : WAYS[i]));
                sides[i] = q.toArray(BakedQuad[]::new);
            }
            return new Model(sides);
        });
    }

    private static void models() {
        BlockStateModelSet set = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        // (Somebody has changed their resource packs.)
        if (set != of) {
            MODELS.clear();
            of = set;
        }
    }

    /** What would be green by where it grows, if it were in the world. */
    private static int tint(BlockState st) {
        return st.is(Blocks.JUNGLE_LEAVES) ? 0x62BE42 : 0xFFFFFF;
    }

    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        if (ALL.isEmpty()) return;
        models();
        for (Growth g : ALL) {
            if (g.cells.isEmpty() || g.mid.distanceToSqr(cam) > 130 * 130) continue;
            float now = g.level.getGameTime() - g.began + partial;
            List<Cell> seen = new ArrayList<>(g.cells.size());
            for (Cell x : g.cells.values()) if (!x.buried && x.light != -1 && now > x.born) {
                if (x.ao == null) g.shades(x, now);
                seen.add(x);
            }
            if (seen.isEmpty()) continue;
            c.submitCustomGeometry(ps, RenderTypes.cutoutMovingBlock(), (pose, buf) -> {
                Matrix4f m = pose.pose();
                Vector3f v = new Vector3f(), n = new Vector3f();
                for (Cell x : seen) g.draw(x, now, cam, m, pose, buf, v, n);
            });
        }
    }

    private boolean covers(Cell n, float now) {
        return n != null && n.solid && n.big == 1 && !n.buried && now > n.born + OUT && now < n.dies - IN;
    }

    /** How dark it is in its corners: as Minecraft reckons that, among the blocks that are here. */
    private void shades(Cell x, float now) {
        x.ao = new float[24];
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int f = 0; f < 6; f++) {
            Direction d = WAYS[f];
            for (int i = 0; i < 4; i++) {
                int a = (i & 1) * 2 - 1, b = (i >> 1) * 2 - 1;
                x.ao[f * 4 + i] = 1 - 0.2f * (dark(x, q, d, a, 0) + dark(x, q, d, 0, b) + dark(x, q, d, a, b));
            }
        }
    }

    private int dark(Cell x, BlockPos.MutableBlockPos q, Direction d, int a, int b) {
        int dx = d.getStepX(), dy = d.getStepY(), dz = d.getStepZ();
        // (Along it: the two that are left, in their order.)
        if (dx != 0) q.set(x.at.getX() + dx, x.at.getY() + a, x.at.getZ() + b);
        else if (dy != 0) q.set(x.at.getX() + a, x.at.getY() + dy, x.at.getZ() + b);
        else q.set(x.at.getX() + a, x.at.getY() + b, x.at.getZ() + dz);
        Cell n = cells.get(q);
        return n != null && n.solid && n.big == 1 ? 1 : 0;
    }

    private void draw(Cell x, float now, Vec3 cam, Matrix4f m, PoseStack.Pose pose, VertexConsumer buf, Vector3f v, Vector3f n) {
        float s = x.size(now);
        double dx = x.at.getX() + 0.5 - cam.x, dy = x.at.getY() + 0.5 - cam.y, dz = x.at.getZ() + 0.5 - cam.z;
        // (Nothing is ever right in front of your eyes.)
        s = Math.min(s, (float) (Math.sqrt(dx * dx + dy * dy + dz * dz) - 0.8) / 1.3f);
        if (s < 0.02f) return;
        // It comes out of what it grows from.
        float back = (x.big - s) * 0.5f, cx = (float) dx + x.fx * back, cy = (float) dy + x.fy * back, cz = (float) dz + x.fz * back, h = s * 0.5f;
        Model model = model(x.st);
        int green = tint(x.st);
        for (int f = 0; f < 7; f++) {
            BakedQuad[] quads = model.sides[f];
            if (quads.length == 0) continue;
            if (f < 6) {
                Direction d = WAYS[f];
                if (d.getStepX() * (cx + d.getStepX() * h) + d.getStepY() * (cy + d.getStepY() * h) + d.getStepZ() * (cz + d.getStepZ() * h) >= 0) continue;
                if (s > 0.99f && covers(cells.get(x.at.relative(d)), now)) continue;
            }
            for (BakedQuad quad : quads) {
                Direction d = quad.direction();
                float shade = f == 6 && !x.solid ? 1 : SHADE[d.ordinal()];
                pose.transformNormal(d.getStepX(), d.getStepY(), d.getStepZ(), n);
                int light = LightCoordsUtil.lightCoordsWithEmission(lit != -1 ? lit : x.light, x.st.is(Blocks.MAGMA_BLOCK) ? 13 : quad.materialInfo().lightEmission());
                for (int i = 0; i < 4; i++) {
                    Vector3fc p = quad.position(i);
                    float l = shade;
                    if (f < 6) {
                        float a = d.getAxis() == Direction.Axis.X ? p.y() : p.x(), b = d.getAxis() == Direction.Axis.Z ? p.y() : p.z();
                        l *= x.ao[f * 4 + (a > 0.5f ? 1 : 0) + (b > 0.5f ? 2 : 0)];
                    }
                    int k = 0xFF000000 | (int) (l * (green >> 16 & 255)) << 16 | (int) (l * (green >> 8 & 255)) << 8 | (int) (l * (green & 255));
                    long uv = quad.packedUV(i);
                    m.transformPosition(cx + (p.x() - 0.5f) * s, cy + (p.y() - 0.5f) * s, cz + (p.z() - 0.5f) * s, v);
                    buf.addVertex(v.x, v.y, v.z, k, net.minecraft.client.model.geom.builders.UVPair.unpackU(uv), net.minecraft.client.model.geom.builders.UVPair.unpackV(uv), OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
                }
            }
        }
    }
}
