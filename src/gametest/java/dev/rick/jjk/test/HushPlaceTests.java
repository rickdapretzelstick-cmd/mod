package dev.rick.jjk.test;

import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushBuilds;
import dev.rick.jjk.hush.HushGates;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Sanctums;
import dev.rick.jjk.sanctum.Stage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The fighters' places that stand in the Hush (hush/HushPlaces), and what happens in them. */
public class HushPlaceTests {
    private static ServerLevel hush(GameTestHelper h) {
        return h.getLevel().getServer().getLevel(Hush.KEY);
    }

    private static HushPlaces.Place place(GameTestHelper h) {
        return HushPlaces.find(hush(h), Sanctum.OLD_COLLECTION);
    }

    /** It stands in the Hush; at the same spot in the world there is nothing of it. */
    @GameTest(maxTicks = 100)
    public void theyStandOnlyInTheHush(GameTestHelper h) {
        HushPlaces.Place p = place(h);
        ServerLevel hush = hush(h), world = h.getLevel();
        HushBuilds.now(hush, ChunkPos.containing(p.heart()));
        world.getChunk(p.heart());
        int there = 0, here = 0;
        for (BlockPos q : BlockPos.betweenClosed(p.heart().offset(-7, -1, -5), p.heart().offset(7, 4, 6))) {
            BlockState s = hush.getBlockState(q);
            if (s.isAir()) continue;
            there++;
            if (world.getBlockState(q).equals(s)) here++;
        }
        h.assertTrue(hush.getBlockState(p.heart().above(3)).is(Blocks.COPPER_BULB.waxed().unaffected()), "The lamp hangs over the table");
        h.assertTrue(there > 240, "The room is there: " + there);
        h.assertTrue(here == 0, "None of it stands in the world: " + here);
        h.succeed();
    }

    /** What players built where it stands isn't copied into it. */
    @GameTest(maxTicks = 100)
    public void noRuinIsCopiedIntoOne(GameTestHelper h) {
        HushPlaces.Place p = place(h);
        ServerLevel world = h.getLevel();
        // (The west end of the yard, where no other test looks.)
        BlockPos yard = p.heart().offset(-24, 0, -40);
        world.getChunk(yard);
        for (BlockPos q : BlockPos.betweenClosed(yard, yard.offset(6, 4, 6))) world.setBlock(q, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
        HushBuilds.now(hush(h), ChunkPos.containing(yard));
        for (BlockPos q : BlockPos.betweenClosed(yard.offset(-2, -1, -2), yard.offset(8, 5, 8)))
            h.assertTrue(!hush(h).getBlockState(q).is(Blocks.DIAMOND_BLOCK), "Copied into the place at " + q);
        h.assertTrue(hush(h).getBlockState(yard.below()).is(Blocks.GRASS_BLOCK), "And the yard is whole");
        h.succeed();
    }

    /** One of each in a world, within reach of the spawn, on dry land, and clear of the gates. */
    @GameTest
    public void thereIsOneOfEachWithinReach(GameTestHelper h) {
        ServerLevel hush = hush(h);
        BlockPos spawn = h.getLevel().getServer().overworld().getRespawnData().pos();
        var all = HushPlaces.all(hush).join();
        h.assertTrue(all.stream().map(HushPlaces.Place::sanctum).distinct().count() == all.size(), "No kind twice");
        for (HushPlaces.Place p : all) {
            double d = Math.sqrt(p.heart().atY(0).distSqr(spawn.atY(0)));
            h.assertTrue(d > HushPlaces.NEAR - 40 && d < HushPlaces.FAR + 40, p.sanctum().title + " is " + (int) d + " blocks from the spawn");
            for (int gx = -1; gx < 2; gx++) for (int gz = -1; gz < 2; gz++) {
                HushGates.Gate g = HushGates.find(hush, p.heart().getX() + gx * HushGates.CELL, p.heart().getZ() + gz * HushGates.CELL).join();
                double off = Math.max(Math.abs(g.at().getX() - p.heart().getX()), Math.abs(g.at().getZ() - p.heart().getZ()));
                h.assertTrue(off > 60, "A gate " + off + " blocks from a place");
            }
        }
        h.succeed();
    }

    private static ServerPlayer visitor(GameTestHelper h, Stage s) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.teleportTo(hush(h), s.heart().x, s.heart().y, s.heart().z - 4, java.util.Set.of(), 0, 0, true);
        return p;
    }

    /**
     * Skipped, it still gives the finger, and that is the only one there is: whoever comes next gets none, until it is lost and so
     * back in its place. Then the scene in full: a minute in which nothing reaches the hero. (One test: there is one place.)
     */
    @GameTest(maxTicks = 1500)
    public void itGivesTheOneFingerThereIs(GameTestHelper h) {
        HushPlaces.Place at = place(h);
        var server = h.getLevel().getServer();
        HushPlaces.giveBack(server, at.sanctum());
        HushBuilds.now(hush(h), ChunkPos.containing(at.heart()));
        ServerPlayer first = visitor(h, at.stage()), next = visitor(h, at.stage());
        Sanctums.play(first, at.stage());
        h.runAfterDelay(10, () -> {
            h.assertTrue(!Sanctums.playing(next), "One at a time");
            Sanctums.skip(first);
            Sanctums.skip(first);
            h.assertTrue(!Sanctums.playing(first) && count(first) == 1, "Over, with one finger: " + count(first));
            h.assertTrue(HushPlaces.given(server, at.sanctum()), "It has been given");
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(!Sanctums.playing(next) && count(next) == 0, "There is none left for the next");
            Sanctums.play(next, at.stage());
            Sanctums.skip(next);
            h.assertTrue(count(next) == 0, "Not even with the scene");
            // Dropped, and burned.
            for (int i = 0; i < first.getInventory().getContainerSize(); i++) {
                var s = first.getInventory().getItem(i);
                if (!Keepsakes.kept(s, at.sanctum().gives)) continue;
                var lying = new net.minecraft.world.entity.item.ItemEntity(first.level(), first.getX(), first.getY(), first.getZ(), s.copyAndClear());
                first.level().addFreshEntity(lying);
                lying.kill(first.level());
            }
        });
        h.runAfterDelay(34, () -> {
            h.assertTrue(count(first) == 0 && !HushPlaces.given(server, at.sanctum()), "Lost, it is back in its place");
            first.discard();
            Sanctums.play(next, at.stage());
        });
        h.runAfterDelay(634, () -> {
            h.assertTrue(Sanctums.playing(next), "Still going, half a minute in");
            h.assertTrue(count(next) == 0, "Nothing given yet");
            h.assertTrue(!next.hurtServer(next.level(), next.damageSources().generic(), 4), "Nothing reaches them");
        });
        h.runAfterDelay(34 + Sanctum.OLD_COLLECTION.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(next) && count(next) == 1, "Over, with one finger: " + count(next));
            next.discard();
            h.succeed();
        });
    }

    private static int count(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Keepsakes.of(Sanctum.OLD_COLLECTION.gives).asItem())) n += p.getInventory().getItem(i).getCount();
        return n;
    }
}
