package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.utility.Utilities;
import dev.rick.jjk.gojo.GojoUtilities;
import dev.rick.jjk.progression.tool.kit.CursedKits;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Techniques outside combat (Vanilla Minecraft mode): Gojo's Limitless travel and Lapse Blue pull, and the rules around
 * them (Vanilla mode only, the character's own kit, a refusal costs nothing).
 */
public class UtilityTests {
    private static void floor(GameTestHelper h, int size) {
        JJKConfig.get().utility.enabled = true;
        for (int x = -size; x < 8 + size; x++) for (int z = -size; z < 8 + size; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** A Survival player as {@code character}, in Vanilla mode unless {@code combat}, full of cursed energy. */
    private static ServerPlayer player(GameTestHelper h, String character, double x, double z, boolean combat) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().invulnerable = false;
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        CharacterService.assign(p, Characters.get(character));
        AbilityCaster c = Casters.get(p);
        c.setEnergy(c.maxEnergy());
        CursedKits.setCombatMode(p, combat);
        Utilities.reset(p);
        return p;
    }

    private static void look(ServerPlayer p, Vec3 at) {
        Vec3 d = at.subtract(p.getEyePosition());
        p.setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
        p.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
    }

    private static void press(ServerPlayer p, AbilitySlot slot) {
        Utilities.input(p, slot.ordinal(), true);
    }

    private static void release(ServerPlayer p, AbilitySlot slot) {
        Utilities.input(p, slot.ordinal(), false);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 20, batch = "cls_UtilityTests")
    public void limitlessTravelStandsGojoOnTheBlockHeLooksAt(GameTestHelper h) {
        floor(h, 4);
        // A stone pillar 5 blocks ahead, 3 high (inside the test's walled 8x8 area): he should land on top of it.
        for (int y = 1; y <= 3; y++) h.setBlock(6, y, 2, Blocks.STONE);
        ServerPlayer p = player(h, "gojo", 1.5, 2.5, false);
        float before = Casters.get(p).energy();
        look(p, h.absoluteVec(new Vec3(6.5, 3.99, 2.5)));
        press(p, AbilitySlot.SKILL_5);
        Vec3 top = h.absoluteVec(new Vec3(6.5, 4, 2.5));
        h.assertTrue(p.position().distanceTo(top) < 0.6, "on top of the pillar (" + p.position() + " vs " + top + ")");
        h.assertTrue(Casters.get(p).energy() < before, "it costs cursed energy");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 20, batch = "cls_UtilityTests")
    public void limitlessTravelAtTheSkyFizzlesAndCostsNothing(GameTestHelper h) {
        floor(h, 2);
        ServerPlayer p = player(h, "gojo", 3.5, 3.5, false);
        Vec3 start = p.position();
        float before = Casters.get(p).energy();
        p.setXRot(-90f);
        press(p, AbilitySlot.SKILL_5);
        h.assertTrue(p.position().distanceTo(start) < 0.01, "didn't move");
        Gt.assertValueEqual(h, Casters.get(p).energy(), before, "no cursed energy spent");
        // No cooldown either: aimed at the floor ahead right after, it works.
        look(p, h.absoluteVec(new Vec3(6.5, 0.99, 6.5)));
        press(p, AbilitySlot.SKILL_5);
        h.assertTrue(p.position().distanceTo(start) > 2, "a refusal starts no cooldown");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 20, batch = "cls_UtilityTests")
    public void utilityKeysDoNothingInCombatMode(GameTestHelper h) {
        floor(h, 4);
        ServerPlayer p = player(h, "gojo", 2.5, 2.5, true);
        Vec3 start = p.position();
        look(p, h.absoluteVec(new Vec3(8.5, 0.99, 2.5)));
        press(p, AbilitySlot.SKILL_5);
        press(p, AbilitySlot.ULTIMATE);
        h.assertTrue(p.position().distanceTo(start) < 0.01, "Combat Mode keeps the combat moves: no travel");
        h.assertTrue(!GojoUtilities.pulling(p), "and no pull");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 20, batch = "cls_UtilityTests")
    public void onlyACharacterWithAUtilityKitGetsOne(GameTestHelper h) {
        floor(h, 4);
        ServerPlayer p = player(h, "yuji", 2.5, 2.5, false);
        Vec3 start = p.position();
        look(p, h.absoluteVec(new Vec3(8.5, 0.99, 2.5)));
        press(p, AbilitySlot.SKILL_5);
        h.assertTrue(p.position().distanceTo(start) < 0.01, "Yuji has no travel");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100, batch = "cls_UtilityTests")
    public void lapseBluePullFliesItemsInHangsThemThenSnatchesThem(GameTestHelper h) {
        floor(h, 8);
        // All inside the test's walled 8x8 area.
        ServerPlayer p = player(h, "gojo", 0.5, 3.5, false);
        look(p, h.absoluteVec(new Vec3(7.5, 1.5, 3.5)));
        ItemEntity item = h.spawn(EntityType.ITEM, new Vec3(7.0, 1, 3.5));
        item.setItem(new ItemStack(Items.DIAMOND));
        Pig pig = h.spawn(EntityType.PIG, new Vec3(7.0, 1, 6.5));
        ServerPlayer other = player(h, "yuji", 6.5, 0.5, false);
        Vec3 otherStart = other.position();
        double pigStart = pig.distanceTo(p);
        press(p, AbilitySlot.ULTIMATE);
        h.assertTrue(GojoUtilities.pulling(p), "the pull starts");
        h.runAfterDelay(30, () -> {
            // Hanging in front of his face, not picked up the vanilla way, gravity off.
            h.assertTrue(item.isAlive(), "the item still hangs there (vanilla pickup is off)");
            h.assertTrue(item.position().distanceTo(GojoUtilities.hoverPoint(p, 0)) < 0.5, "in front of his face (" + item.position().distanceTo(GojoUtilities.hoverPoint(p, 0)) + " away)");
            h.assertTrue(item.isNoGravity(), "gravity off while held");
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 0, "not in the inventory yet");
            h.assertTrue(pig.distanceTo(p) < pigStart - 2, "the pig came in (" + pig.distanceTo(p) + " from " + pigStart + ")");
            h.assertTrue(pig.distanceTo(p) > 1.5, "and stopped short of him");
            h.assertTrue(other.position().distanceTo(otherStart) < 0.3, "the other player stayed where they were");
            release(p, AbilitySlot.ULTIMATE);
        });
        // Let go: the snatch; the fist closes on it at the contact tick and it's his, once.
        h.runAfterDelay(30 + 1 + GojoUtilities.SNATCH_CONTACT + 1, () -> {
            h.assertTrue(!item.isAlive(), "snatched out of the air");
            Gt.assertValueEqual(h, p.getInventory().countItem(Items.DIAMOND), 1, "in his inventory, once");
        });
        h.runAfterDelay(30 + 2 + GojoUtilities.SNATCH_TICKS + GojoUtilities.POCKET_TICKS, () -> {
            h.assertTrue(!GojoUtilities.pulling(p), "pocketed: the pull is over");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100, batch = "cls_UtilityTests")
    public void holdingOnSnatchesOnItsOwnOnceEverythingHasArrived(GameTestHelper h) {
        floor(h, 4);
        ServerPlayer p = player(h, "gojo", 0.5, 3.5, false);
        look(p, h.absoluteVec(new Vec3(7.5, 1.5, 3.5)));
        ItemEntity item = h.spawn(EntityType.ITEM, new Vec3(5.5, 1, 3.5));
        item.setItem(new ItemStack(Items.EMERALD, 3));
        press(p, AbilitySlot.ULTIMATE);
        h.succeedWhen(() -> Gt.assertValueEqual(h, p.getInventory().countItem(Items.EMERALD), 3, "the emeralds, snatched without letting go"));
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100, batch = "cls_UtilityTests")
    public void aFullInventoryDropsWhatItCantHoldAtHisFeet(GameTestHelper h) {
        floor(h, 4);
        ServerPlayer p = player(h, "gojo", 0.5, 3.5, false);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        look(p, h.absoluteVec(new Vec3(7.5, 1.5, 3.5)));
        ItemEntity item = h.spawn(EntityType.ITEM, new Vec3(5.5, 1, 3.5));
        item.setItem(new ItemStack(Items.DIAMOND));
        press(p, AbilitySlot.ULTIMATE);
        h.succeedWhen(() -> {
            h.assertTrue(!item.isAlive(), "snatched");
            var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(2), e -> e.getItem().is(Items.DIAMOND));
            h.assertTrue(dropped.size() == 1 && !dropped.get(0).isNoGravity(), "no room: it dropped at his feet, falling as normal");
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "cls_UtilityTests")
    public void aCancelledPullLetsWhatItHeldFallAgain(GameTestHelper h) {
        floor(h, 4);
        ServerPlayer p = player(h, "gojo", 0.5, 3.5, false);
        look(p, h.absoluteVec(new Vec3(7.5, 1.5, 3.5)));
        ItemEntity item = h.spawn(EntityType.ITEM, new Vec3(4.5, 1, 3.5));
        item.setItem(new ItemStack(Items.DIAMOND));
        press(p, AbilitySlot.ULTIMATE);
        h.runAfterDelay(8, () -> {
            h.assertTrue(item.isNoGravity(), "held");
            // Back to Combat Mode mid-pull: it ends, and nothing is left floating.
            CursedKits.setCombatMode(p, true);
        });
        h.runAfterDelay(11, () -> {
            h.assertTrue(!GojoUtilities.pulling(p), "the pull ended");
            h.assertTrue(item.isAlive() && !item.isNoGravity(), "the item falls again");
            Gt.assertValueEqual(h, p.getInventory().countItem(Items.DIAMOND), 0, "and it wasn't taken");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 40, batch = "cls_UtilityTests")
    public void aTappedPullStillRunsItsMinimumThenStops(GameTestHelper h) {
        floor(h, 2);
        ServerPlayer p = player(h, "gojo", 3.5, 3.5, false);
        press(p, AbilitySlot.ULTIMATE);
        release(p, AbilitySlot.ULTIMATE);
        h.assertTrue(GojoUtilities.pulling(p), "a tap still pulls");
        h.runAfterDelay(JJKConfig.get().utility.pullMinTicks + 2, () -> {
            h.assertTrue(!GojoUtilities.pulling(p), "then stops on its own");
            h.succeed();
        });
    }
}
