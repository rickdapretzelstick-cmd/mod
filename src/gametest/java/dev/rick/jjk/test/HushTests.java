package dev.rick.jjk.test;

import dev.rick.jjk.hush.Hush;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The Hush (docs/THE_HUSH.md), step 1: made by the overworld's own generator, with nothing built and nothing of the game's
 * living in it, no weather and no morning. (The test world is flat; the ground of a real one is compared in HushClientTest.)
 */
public class HushTests {
    private static ServerLevel hush(GameTestHelper h) {
        ServerLevel l = h.getLevel().getServer().getLevel(Hush.KEY);
        h.assertTrue(l != null, "The Hush is there");
        return l;
    }

    @GameTest
    public void theLandIsTheWorldsOwn(GameTestHelper h) {
        ServerLevel over = h.getLevel().getServer().getLevel(Level.OVERWORLD), hush = hush(h);
        h.assertTrue(hush.getChunkSource().getGenerator() == over.getChunkSource().getGenerator(), "The Hush is made by the overworld's own generator, not a copy");
        h.assertTrue(hush.getSeed() == over.getSeed(), "with the world's own seed");
        h.assertTrue(hush.getMinY() == over.getMinY() && hush.getHeight() == over.getHeight(), "and is just as deep and high");
        h.assertTrue(hush.dimensionType().coordinateScale() == over.dimensionType().coordinateScale(), "one step there is one step here");
        h.succeed();
    }

    @GameTest
    public void nothingIsBuiltThere(GameTestHelper h) {
        h.assertTrue(!hush(h).structureManager().shouldGenerateStructures(), "No structures in the Hush");
        h.assertTrue(hush(h).structureManager().getAllStructuresAt(BlockPos.ZERO).isEmpty(), "nor any sign of one");
        h.succeed();
    }

    @GameTest
    public void nothingOfTheGamesLivesThere(GameTestHelper h) {
        ServerLevel hush = hush(h);
        hush.getChunk(0, 0);
        BlockPos at = new BlockPos(8, hush.getMaxY() - 40, 8);
        for (EntityType<?> t : new EntityType<?>[] {EntityTypes.ZOMBIE, EntityTypes.COW, EntityTypes.VILLAGER, EntityTypes.BAT}) {
            var e = t.create(hush, EntitySpawnReason.NATURAL);
            e.setPos(Vec3.atBottomCenterOf(at));
            h.assertTrue(!hush.addFreshEntity(e), "No " + EntityType.getKey(t).getPath() + " in the Hush");
        }
        ItemEntity item = new ItemEntity(hush, 8.5, at.getY(), 8.5, new ItemStack(Items.STICK));
        h.assertTrue(hush.addFreshEntity(item), "Things can lie there");
        item.discard();
        var spawns = hush.environmentAttributes().getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, at);
        for (MobCategory c : MobCategory.values()) h.assertTrue(spawns.getMobsToSpawn(c).isEmpty(), "Nothing spawns: " + c);
        h.assertTrue(!h.getLevel().environmentAttributes().getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, h.absolutePos(BlockPos.ZERO)).getMobsToSpawn(MobCategory.MONSTER).isEmpty(),
                "and the world itself is as it was");
        h.succeed();
    }

    @GameTest
    public void noWeatherAndNoMorning(GameTestHelper h) {
        ServerLevel hush = hush(h);
        h.assertTrue(!hush.canHaveWeather(), "No weather in the Hush");
        h.assertTrue(h.getLevel().getServer().overworld().canHaveWeather(), "The world keeps its own");
        BedRule bed = hush.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, BlockPos.ZERO);
        h.assertTrue(bed.canSleep() == BedRule.Rule.NEVER && bed.canSetSpawn() == BedRule.Rule.NEVER && !bed.destroyOnUse(), "A bed does nothing there (and doesn't blow up)");
        h.assertTrue(hush.environmentAttributes().getValue(EnvironmentAttributes.STAR_BRIGHTNESS, BlockPos.ZERO) == 0, "No stars");
        h.succeed();
    }

    @GameTest
    public void oneSeesFurtherFromAHeight(GameTestHelper h) {
        ServerLevel hush = hush(h);
        float low = hush.environmentAttributes().getValue(EnvironmentAttributes.FOG_END_DISTANCE, new BlockPos(0, 64, 0));
        float high = hush.environmentAttributes().getValue(EnvironmentAttributes.FOG_END_DISTANCE, new BlockPos(0, 180, 0));
        h.assertTrue(low == 60, "The fog closes at 60 blocks on low ground, was " + low);
        h.assertTrue(high > 150, "and thins on a height, was " + high);
        h.succeed();
    }

    @GameTest(maxTicks = 60)
    public void thereAndBackIsTheSameSpot(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 from = h.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.setPos(from);
        h.assertTrue(Hush.cross(p) == hush(h), "Across");
        h.assertTrue(p.level() == hush(h) && p.getX() == from.x && p.getZ() == from.z, "to the same spot, in the Hush");
        Hush.cross(p);
        h.assertTrue(p.level().dimension() == Level.OVERWORLD && p.getX() == from.x && p.getZ() == from.z, "and back");
        p.discard();
        h.succeed();
    }
}
