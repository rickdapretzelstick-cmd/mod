package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushBuilds;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.HashMap;
import java.util.Map;

/** The Hush, step 3 (docs/THE_HUSH.md): what players built in the world, standing there in ruins. */
public class HushRuinTests {
    private static ServerLevel hush(GameTestHelper h) {
        return h.getLevel().getServer().getLevel(Hush.KEY);
    }

    /** Has the chunks round {@code c} done, however busy the machine is (each go at it gives up after 15 seconds, done or not). */
    private static void now(GameTestHelper h, ServerLevel hush, ChunkPos c) {
        for (int i = 0; i < 4; i++) {
            HushBuilds.now(hush, c);
            boolean all = true;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) all &= HushBuilds.ready(hush, c.x() + x, c.z() + z);
            if (all) return;
        }
        h.fail("The Hush was not done round " + c + " in a minute");
    }

    /** A house on the test's own ground, and its ruin. The corner of its floor. */
    private static BlockPos house(GameTestHelper h) {
        TestArea.keepTicking(h, -8, -8, 32, 32);
        BlockPos o = h.absolutePos(new BlockPos(2, 0, 4));
        o = o.atY(ground(h, o));
        Builds.house(h.getLevel(), o);
        now(h, hush(h), ChunkPos.containing(o.offset(4, 0, 3)));
        return o;
    }

    /** The height of the Hush's own ground there (the same as the world's, but for what the test stands on). */
    private static int ground(GameTestHelper h, BlockPos p) {
        hush(h).getChunk(p);
        return hush(h).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()) - 1;
    }

    private static Iterable<BlockPos> all(BlockPos o) {
        return BlockPos.betweenClosed(o.offset(-1, 0, -3), o.offset(9, 9, 7));
    }

    @GameTest(padding = 64, maxTicks = 100)
    public void aHouseStandsThereInRuins(GameTestHelper h) {
        BlockPos o = house(h);
        ServerLevel w = h.getLevel(), hush = hush(h);
        int built = 0, left = 0, glass = 0, panes = 0, webs = 0;
        for (BlockPos p : all(o)) {
            BlockState real = w.getBlockState(p), ruin = hush.getBlockState(p);
            if (ruin.is(Blocks.COBWEB)) webs++;
            h.assertTrue(ruin.getLightEmission() == 0, "No light is on: " + ruin);
            if (ruin.getBlock() instanceof DoorBlock) h.assertTrue(ruin.getValue(DoorBlock.OPEN), "The door stands open");
            if (ruin.is(Blocks.FURNACE)) h.assertTrue(!ruin.getValue(FurnaceBlock.LIT), "The furnace is cold");
            if (real.is(Blocks.GLASS)) {
                glass++;
                if (ruin.is(Blocks.GLASS)) panes++;
            } else if (real.canOcclude()) {
                built++;
                if (!ruin.isAir() && !ruin.is(Blocks.COBWEB)) left++;
            }
            // No scraps: every solid piece touches another, or the ground.
            if (ruin.isAir() || ruin.is(Blocks.COBWEB)) continue;
            boolean held = false;
            for (Direction d : Direction.values()) held |= !hush.getBlockState(p.relative(d)).isAir();
            h.assertTrue(held, "Nothing hangs in the air: " + ruin + " at " + p.subtract(o));
        }
        float share = left / (float) built;
        h.assertTrue(share > 0.7f && share < 0.97f, "About one block in eight is missing; left: " + share);
        h.assertTrue(glass == 12 && panes <= 6, "Most of the glass is gone: " + panes + " of " + glass);
        h.assertTrue(w.getBlockState(o.offset(4, 1, 0)).is(Blocks.OAK_DOOR), "The real house is as it was");
        h.succeed();
    }

    /**
     * Beams two blocks long, stuck out from a wall as far as the edge of a chunk, with untouched land beyond it: where the inner
     * block is gone the outer one holds on to nothing, and is gone too.
     */
    @GameTest(padding = 64, maxTicks = 100)
    public void nothingHangsInTheAirAtTheEdgeOfAChunk(GameTestHelper h) {
        TestArea.keepTicking(h, 0, 0, 64, 48);
        ServerLevel w = h.getLevel(), hush = hush(h);
        ChunkPos c = ChunkPos.containing(h.absolutePos(new BlockPos(28, 0, 24)));
        BlockPos o = c.getWorldPosition();
        o = o.atY(ground(h, o.offset(13, 0, 8)));
        BlockState brick = Blocks.STONE_BRICKS.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(12, 0, 0), o.offset(13, 31, 15))) w.setBlock(p, brick, 2);
        for (int y = 6; y < 30; y += 2) for (int z = 0; z < 16; z += 2) for (int x = 14; x < 16; x++) w.setBlock(o.offset(x, y, z), brick, 2);
        now(h, hush, c);
        int broken = 0, hanging = 0;
        for (int y = 6; y < 30; y += 2) for (int z = 0; z < 16; z += 2) {
            if (!hush.getBlockState(o.offset(14, y, z)).isAir()) continue;
            broken++;
            if (!hush.getBlockState(o.offset(15, y, z)).isAir()) hanging++;
        }
        h.assertTrue(broken > 0, "Some of the beams are broken");
        h.assertTrue(hanging == 0, "Nothing hangs in the air: " + hanging + " ends of " + broken + " broken beams");
        h.succeed();
    }

    /** Full of diamonds here, empty there; and nothing broken there drops, or does anything to the real one. */
    @GameTest(padding = 64, maxTicks = 100)
    public void theChestIsEmptyAndTheRealHouseIsLeftAlone(GameTestHelper h) {
        BlockPos o = house(h);
        ServerLevel w = h.getLevel(), hush = hush(h);
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (BlockPos p : all(o)) {
            before.put(p.immutable(), w.getBlockState(p));
            if (hush.getBlockEntity(p) instanceof Container c) h.assertTrue(c.isEmpty(), "Whatever holds things is empty");
        }
        // (Whether this very chest is among the seven in eight is up to its spot: so put one through the same thing everywhere.)
        for (int i = 0; i < 6; i++) {
            BlockPos c = o.offset(1 + i, 1, 2);
            h.assertTrue(!(hush.getBlockEntity(c) instanceof Container f) || f.isEmpty(), "Empty");
        }
        for (int i = 0; i < 4; i++) hush.explode(null, o.getX() + 2 + i * 1.5, o.getY() + 2, o.getZ() + 3, 6, Level.ExplosionInteraction.TNT);
        h.runAfterDelay(10, () -> {
            before.forEach((p, s) -> h.assertTrue(w.getBlockState(p) == s, "Blowing up the ruin leaves the house alone: " + p));
            h.assertTrue(((Container) w.getBlockEntity(o.offset(1, 1, 5))).getItem(26).getCount() == 64, "with its chest full");
            h.assertTrue(hush.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(Vec3.atCenterOf(o), 40, 60, 40)).isEmpty(), "and nothing dropped there");
            h.succeed();
        });
    }

    /** Every container there is, full: each comes out empty, with nothing written on it or kept in it. */
    @GameTest(padding = 64, maxTicks = 100)
    public void everyContainerIsEmpty(GameTestHelper h) {
        TestArea.keepTicking(h, -8, -8, 32, 32);
        BlockPos o = h.absolutePos(new BlockPos(3, 0, 3));
        o = o.atY(ground(h, o) + 1);
        var kinds = java.util.List.of(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.HOPPER, Blocks.DROPPER, Blocks.DISPENSER, Blocks.SHULKER_BOX, Blocks.BREWING_STAND, Blocks.CRAFTER, Blocks.CHISELED_BOOKSHELF, Blocks.DECORATED_POT);
        // (Eight of each: what the years take is by chance, and of four it took all of one kind now and then.)
        for (int i = 0; i < kinds.size(); i++) for (int k = 0; k < 8; k++) {
            BlockPos p = o.offset(i, 0, k * 2);
            h.getLevel().setBlock(p, kinds.get(i).defaultBlockState(), 2);
            if (h.getLevel().getBlockEntity(p) instanceof Container c) c.setItem(0, new net.minecraft.world.item.ItemStack(kinds.get(i) == Blocks.CHISELED_BOOKSHELF ? net.minecraft.world.item.Items.BOOK : net.minecraft.world.item.Items.DIAMOND, 1));
        }
        for (int x = 0; x <= 14; x += 7) now(h, hush(h), ChunkPos.containing(o.offset(x, 0, 3)));
        for (int i = 0; i < kinds.size(); i++) {
            int found = 0;
            for (int k = 0; k < 8; k++) if (hush(h).getBlockEntity(o.offset(i, 0, k * 2)) instanceof Container c) {
                found++;
                h.assertTrue(c.isEmpty(), "Empty: " + kinds.get(i));
            }
            h.assertTrue(found > 0 || kinds.get(i) == Blocks.BREWING_STAND, "One of them stands there: " + kinds.get(i));
        }
        h.succeed();
    }

    /**
     * At the edge of explored land: a monster room whose spawner lies in a chunk that is saved but was never finished reaches over
     * into a finished one. No part of it is copied, nor anything of the unfinished chunk; what was built beside it is.
     */
    @GameTest(padding = 64, maxTicks = 100)
    public void aMonsterRoomAtTheEdgeOfExploredLandIsNotCopied(GameTestHelper h) {
        ServerLevel w = h.getLevel(), hush = hush(h);
        // (Far from every test: neither chunk may be loaded in the world, only saved.)
        ChunkPos here = ChunkPos.containing(h.absolutePos(BlockPos.ZERO).offset(-3000, 0, 0)), edge = new ChunkPos(here.x() + 1, here.z());
        BlockPos spawner = new BlockPos(edge.getMinBlockX() + 1, 0, edge.getMinBlockZ() + 8);
        spawner = spawner.atY(ground(h, spawner) + 2);
        Map<BlockPos, BlockState> room = new HashMap<>(), wall = new HashMap<>(), pillar = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(spawner.offset(-4, -1, -4), spawner.offset(4, 3, 4))) {
            int x = Math.abs(p.getX() - spawner.getX()), z = Math.abs(p.getZ() - spawner.getZ()), y = p.getY() - spawner.getY();
            room.put(p.immutable(), (x == 4 || z == 4 || y == -1 || y == 3 ? Blocks.COBBLESTONE : Blocks.CAVE_AIR).defaultBlockState());
        }
        room.put(spawner, Blocks.SPAWNER.defaultBlockState());
        for (int y = 0; y < 5; y++) {
            for (int z = 2; z < 14; z++) wall.put(new BlockPos(here.getMinBlockX() + 3, spawner.getY() - 1 + y, here.getMinBlockZ() + z), Blocks.BRICKS.defaultBlockState());
            pillar.put(new BlockPos(edge.getMinBlockX() + 12, spawner.getY() - 1 + y, edge.getMinBlockZ() + 8), Blocks.BRICKS.defaultBlockState());
        }
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (ChunkPos c : java.util.List.of(here, edge)) {
            h.assertTrue(w.getChunkSource().getChunkNow(c.x(), c.z()) == null, "Not loaded in the world: " + c);
            save(w, hush, c, c == here ? "minecraft:full" : "minecraft:features", java.util.List.of(room, wall, pillar));
        }
        room.keySet().forEach(p -> before.put(p, hush.getBlockState(p)));
        pillar.keySet().forEach(p -> before.put(p, hush.getBlockState(p)));

        now(h, hush, here);
        for (ChunkPos c : java.util.List.of(here, edge)) {
            h.assertTrue(HushBuilds.ready(hush, c.x(), c.z()), "Done: " + c);
            h.assertTrue(w.getChunkSource().getChunkNow(c.x(), c.z()) == null, "and still not loaded in the world: " + c);
        }
        long left = wall.keySet().stream().filter(p -> !hush.getBlockState(p).isAir()).count();
        h.assertTrue(left > wall.size() / 2, "The wall in the finished chunk stands there: " + left + " of " + wall.size());
        long copied = before.entrySet().stream().filter(e -> hush.getBlockState(e.getKey()) != e.getValue()).count();
        h.assertTrue(copied == 0, "Nothing of the room or the unfinished chunk is: " + copied + " blocks");
        h.succeed();
    }

    /** Saves a chunk of the world, without loading it: the land as the seed makes it, with {@code blocks} in it. */
    private static void save(ServerLevel w, ServerLevel hush, ChunkPos c, String status, java.util.List<Map<BlockPos, BlockState>> blocks) {
        // (A copy: the Hush's own chunk is left as it is.)
        SerializableChunkData data = SerializableChunkData.copyOf(hush, hush.getChunk(c.x(), c.z()));
        for (var some : blocks) some.forEach((p, s) -> {
            if (!ChunkPos.containing(p).equals(c)) return;
            for (var d : data.sectionData()) if (d.y() == p.getY() >> 4 && d.chunkSection() != null) d.chunkSection().setBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15, s);
        });
        CompoundTag tag = data.write();
        tag.putString("Status", status);
        w.getChunkSource().chunkMap.write(c, () -> tag);
    }

    @GameTest(padding = 64, maxTicks = 100)
    public void whatWasDugIsDugThereToo(GameTestHelper h) {
        TestArea.keepTicking(h, -8, -8, 32, 32);
        BlockPos o = h.absolutePos(new BlockPos(4, 0, 4));
        o = o.atY(ground(h, o));
        for (BlockPos p : BlockPos.betweenClosed(o.offset(0, -1, 0), o.offset(4, 0, 4))) h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        now(h, hush(h), ChunkPos.containing(o));
        now(h, hush(h), ChunkPos.containing(o.offset(4, 0, 4)));
        for (BlockPos p : BlockPos.betweenClosed(o.offset(0, -1, 0), o.offset(4, 0, 4))) h.assertTrue(hush(h).getBlockState(p).isAir(), "Dug: " + p);
        h.succeed();
    }

    /** Asked for again, once nobody has been there: made anew from the seed and the world as it is now, not on top of the old. */
    @GameTest(padding = 64, maxTicks = 4000)
    public void itIsMadeAnewWhenNobodyHasBeenThere(GameTestHelper h) {
        BlockPos o = house(h);
        ServerLevel hush = hush(h);
        BlockPos mark = o.offset(4, 20, 3);
        hush.setBlock(mark, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
        // Meanwhile the house is pulled down and a pillar put up, that hangs over where it was: a thing built in the air stays there.
        for (BlockPos p : all(o)) h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        for (int y = 1; y < 40; y++) for (int x = 3; x < 6; x++) for (int z = 3; z < 6; z++) h.getLevel().setBlock(o.offset(x, y, z), Blocks.BRICKS.defaultBlockState(), 2);
        // (Where the test was put, the house may stand across a border: every chunk of it has to be let go of, not one.)
        List<ChunkPos> under = java.util.stream.Stream.of(o, o.offset(8, 0, 0), o.offset(0, 0, 6), o.offset(8, 0, 6)).map(ChunkPos::containing).distinct().toList();
        HushBuilds.forget(hush, o.offset(4, 0, 3), 24);
        h.onEachTick(() -> {
            // (A test server never has time to spare, and only then are chunks let go.)
            if (h.getTick() % 10 == 0) hush.getChunkSource().tick(() -> true, false);
            if (h.getTick() % 40 == 0) HushBuilds.sweep(hush);
        });
        String[] wrong = {"It is never forgotten"};
        h.succeedWhen(() -> {
            if (under.stream().noneMatch(c -> HushBuilds.ready(hush, c.x(), c.z()))) {
                for (ChunkPos c : under) now(h, hush, c);
                int bricks = 0, planks = 0;
                for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 1, 0), o.offset(8, 39, 6))) {
                    if (hush.getBlockState(p).is(Blocks.BRICKS)) bricks++;
                    if (hush.getBlockState(p).is(Blocks.OAK_PLANKS)) planks++;
                }
                wrong[0] = hush.getBlockState(mark).is(Blocks.GOLD_BLOCK) ? "What was done there is still there"
                        : bricks < 200 || planks > 0 ? "Not the new one, or the old one as well: " + bricks + " bricks, " + planks + " planks" : null;
            }
            h.assertTrue(wrong[0] == null, String.valueOf(wrong[0]));
        });
    }

    @GameTest(padding = 64, maxTicks = 100, environment = "jjk-test:hush_setting")
    public void turnedOffNothingIsCopied(GameTestHelper h) {
        JJKConfig.get().hush.copyBuilds = false;
        try {
            BlockPos o = house(h);
            h.assertTrue(HushBuilds.ready(hush(h), o.getX() >> 4, o.getZ() >> 4), "Nothing is waited for");
            for (BlockPos p : all(o)) h.assertTrue(!hush(h).getBlockState(p).is(Blocks.OAK_PLANKS), "and nothing stands there");
        } finally {
            JJKConfig.get().hush.copyBuilds = true;
        }
        h.succeed();
    }
}
