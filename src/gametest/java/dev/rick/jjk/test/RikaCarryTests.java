package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.utility.Utilities;
import dev.rick.jjk.progression.tool.kit.CursedKits;
import dev.rick.jjk.yuta.RikaCarry;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Yuta's utility kit (docs/RIKA_CARRY_PROMPT.md): Rika lifts blocks into her arms with their data, they keep working
 * there, and they come back whole; the unbreakable are refused, and nothing is ever lost.
 */
public class RikaCarryTests {
    /** Rika's flight in or out, plus a tick. */
    private static final int FLY = RikaCarry.FLY_TICKS + 2;

    private static void floor(GameTestHelper h) {
        JJKConfig.get().utility.enabled = true;
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static ServerPlayer yuta(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().invulnerable = false;
        p.setPos(h.absoluteVec(new Vec3(1.5, 1, 1.5)));
        CharacterService.assign(p, Characters.get("yuta"));
        AbilityCaster c = Casters.get(p);
        c.setEnergy(c.maxEnergy());
        CursedKits.setCombatMode(p, false);
        Utilities.reset(p);
        return p;
    }

    private static void look(ServerPlayer p, Vec3 at) {
        Vec3 d = at.subtract(p.getEyePosition());
        p.setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
        p.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
    }

    /** Looks at block {@code (x, y, z)} (relative) and presses R. */
    private static void liftAt(GameTestHelper h, ServerPlayer p, int x, int y, int z) {
        look(p, h.absoluteVec(new Vec3(x + 0.5, y + 0.5, z + 0.5)));
        Utilities.reset(p);
        Utilities.input(p, AbilitySlot.SKILL_5.ordinal(), true);
    }

    /** Looks at the top of the floor at {@code (x, z)} and presses R: she puts it down on it (at y 1). */
    private static void putDownOn(GameTestHelper h, ServerPlayer p, int x, int z) {
        look(p, h.absoluteVec(new Vec3(x + 0.5, 0.999, z + 0.5)));
        Utilities.reset(p);
        Utilities.input(p, AbilitySlot.SKILL_5.ordinal(), true);
    }

    private static int itemsAround(GameTestHelper h) {
        // This test's own area only (tests run side by side; a neighbour's drops must not count here).
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, Gt.bounds(h).inflate(2)).size();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 80, batch = "cls_RikaCarryTests")
    public void aChestIsLiftedWithItsItemsAndComesBackWithThem(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 1, Blocks.CHEST);
        ((Container) Gt.be(h, new BlockPos(5, 1, 1), net.minecraft.world.level.block.entity.ChestBlockEntity.class)).setItem(3, new ItemStack(Items.DIAMOND, 7));
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.assertTrue(RikaCarry.carried(p) != null && RikaCarry.carried(p).is(Blocks.CHEST), "Rika holds the chest");
        h.assertBlockPresent(Blocks.AIR, 5, 1, 1);
        h.assertTrue(((Container) RikaCarry.carriedData(p)).getItem(3).is(Items.DIAMOND), "its diamonds are in her arms with it");
        h.runAfterDelay(2, () -> h.assertTrue(itemsAround(h) == 0, "nothing spilled"));
        h.runAfterDelay(FLY, () -> putDownOn(h, p, 3, 5));
        h.runAfterDelay(FLY * 2 + 1, () -> {
            h.assertBlockPresent(Blocks.CHEST, 3, 1, 5);
            Container back = (Container) Gt.be(h, new BlockPos(3, 1, 5), net.minecraft.world.level.block.entity.ChestBlockEntity.class);
            h.assertTrue(back.getItem(3).is(Items.DIAMOND) && back.getItem(3).getCount() == 7, "put down with its 7 diamonds");
            h.assertTrue(RikaCarry.carried(p) == null, "her arms are empty");
            h.assertTrue(itemsAround(h) == 0, "nothing was dropped");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "cls_RikaCarryTests")
    public void liftingNeverStopsWorldRestorationTrackingDamage(GameTestHelper h) {
        // Rika asks other mods for permission to break what she lifts; every check must be closed (AFTER or CANCELED),
        // or world restoration thinks a player is still mid-break and stops recording knock-on damage for good.
        floor(h);
        h.setBlock(5, 1, 1, Blocks.CRAFTING_TABLE);
        h.setBlock(2, 1, 6, Blocks.STONE);
        h.setBlock(2, 2, 6, Blocks.SAND);
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.assertTrue(RikaCarry.carried(p) != null, "lifted");
        // (Same tick: no per-tick reset can hide a leak here.)
        dev.rick.jjk.util.Destruction.destroy(h.getLevel(), h.absolutePos(new BlockPos(2, 1, 6)), 60f, null, "jjk:test");
        h.runAfterDelay(10, () -> {
            h.assertTrue(dev.rick.jjk.core.world.WorldRestoration.recordAt(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 6))) != null,
                    "the sand set loose by the destruction is still recorded for restoration");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 20, batch = "cls_RikaCarryTests")
    public void bedrockAndBarriersAreRefusedAndCostNothing(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 1, Blocks.BEDROCK);
        h.setBlock(5, 1, 4, Blocks.BARRIER);
        ServerPlayer p = yuta(h);
        float before = Casters.get(p).energy();
        liftAt(h, p, 5, 1, 1);
        h.assertTrue(RikaCarry.carried(p) == null, "bedrock refused");
        h.assertBlockPresent(Blocks.BEDROCK, 5, 1, 1);
        liftAt(h, p, 5, 1, 4);
        h.assertTrue(RikaCarry.carried(p) == null, "a barrier refused");
        h.assertTrue(Casters.get(p).energy() == before, "a refusal costs nothing");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 20, batch = "cls_RikaCarryTests")
    public void obsidianIsLiftedToo(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 1, Blocks.OBSIDIAN);
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.assertTrue(RikaCarry.carried(p) != null && RikaCarry.carried(p).is(Blocks.OBSIDIAN), "obsidian is in her arms");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 80, batch = "cls_RikaCarryTests")
    public void aDoorIsLiftedWholeAndPutDownWhole(GameTestHelper h) {
        floor(h);
        BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
        h.setBlock(5, 1, 1, lower);
        h.setBlock(5, 2, 1, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.assertBlockPresent(Blocks.AIR, 5, 1, 1);
        h.assertBlockPresent(Blocks.AIR, 5, 2, 1);
        h.runAfterDelay(2, () -> h.assertTrue(itemsAround(h) == 0, "no door item popped off"));
        h.runAfterDelay(FLY, () -> putDownOn(h, p, 4, 5));
        h.runAfterDelay(FLY * 2 + 1, () -> {
            h.assertBlockPresent(Blocks.OAK_DOOR, 4, 1, 5);
            h.assertBlockPresent(Blocks.OAK_DOOR, 4, 2, 5);
            h.assertTrue(h.getBlockState(new BlockPos(4, 2, 5)).getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER, "its top half on top");
            h.assertTrue(itemsAround(h) == 0, "nothing dropped");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 80, batch = "cls_RikaCarryTests")
    public void aDoubleChestIsLiftedWholeWithBothHalvesContents(GameTestHelper h) {
        floor(h);
        // Two chests facing west, side by side along z: a double chest.
        BlockState c = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST);
        h.setBlock(5, 1, 1, c.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        h.setBlock(5, 1, 2, c.setValue(ChestBlock.TYPE, ChestType.LEFT));
        var cbe = net.minecraft.world.level.block.entity.ChestBlockEntity.class;
        ((Container) Gt.be(h, new BlockPos(5, 1, 1), cbe)).setItem(0, new ItemStack(Items.GOLD_INGOT));
        ((Container) Gt.be(h, new BlockPos(5, 1, 2), cbe)).setItem(0, new ItemStack(Items.EMERALD));
        h.assertTrue(h.getBlockState(new BlockPos(5, 1, 1)).getValue(ChestBlock.TYPE) != ChestType.SINGLE, "set up as a double chest");
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.assertBlockPresent(Blocks.AIR, 5, 1, 1);
        h.assertBlockPresent(Blocks.AIR, 5, 1, 2);
        h.runAfterDelay(FLY, () -> putDownOn(h, p, 3, 5));
        h.runAfterDelay(FLY * 2 + 1, () -> {
            int found = 0;
            boolean gold = false, emerald = false;
            for (int x = 1; x < 7; x++) {
                for (int z = 2; z < 8; z++) {
                    BlockPos at = new BlockPos(x, 1, z);
                    if (!h.getBlockState(at).is(Blocks.CHEST)) continue;
                    found++;
                    h.assertTrue(h.getBlockState(at).getValue(ChestBlock.TYPE) != ChestType.SINGLE, "still a double chest");
                    Container ct = (Container) Gt.be(h, at, cbe);
                    gold |= ct.getItem(0).is(Items.GOLD_INGOT);
                    emerald |= ct.getItem(0).is(Items.EMERALD);
                }
            }
            h.assertTrue(found == 2, "both halves put down (" + found + ")");
            h.assertTrue(gold && emerald, "both halves kept their contents");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "cls_RikaCarryTests")
    public void withNoRoomSheKeepsHoldingIt(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 1, Blocks.CRAFTING_TABLE);
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.runAfterDelay(FLY, () -> {
            // Something standing on the spot.
            var pig = EntityType.PIG.create(h.getLevel());
            pig.setNoAi(true);
            pig.setPos(h.absoluteVec(new Vec3(3.5, 1, 5.5)));
            h.getLevel().addFreshEntity(pig);
            putDownOn(h, p, 3, 5);
            h.assertTrue(!RikaCarry.isSettingDown(p), "refused: someone is standing there");
            h.assertTrue(RikaCarry.carried(p) != null, "she still holds it");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "cls_RikaCarryTests")
    public void switchingToCombatModeSetsItDownSafely(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 1, Blocks.BARREL);
        ((Container) Gt.be(h, new BlockPos(5, 1, 1), net.minecraft.world.level.block.entity.BarrelBlockEntity.class)).setItem(0, new ItemStack(Items.APPLE, 3));
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.runAfterDelay(FLY, () -> CursedKits.setCombatMode(p, true));
        h.runAfterDelay(FLY + 3, () -> {
            h.assertTrue(RikaCarry.carried(p) == null, "she let go");
            int barrels = 0;
            for (int x = -3; x < 11; x++) for (int y = 1; y < 5; y++) for (int z = -3; z < 11; z++) {
                BlockPos at = new BlockPos(x, y, z);
                if (h.getBlockState(at).is(Blocks.BARREL)) {
                    barrels++;
                    Container ct = (Container) Gt.be(h, at, net.minecraft.world.level.block.entity.BarrelBlockEntity.class);
                    h.assertTrue(ct.getItem(0).is(Items.APPLE) && ct.getItem(0).getCount() == 3, "with its apples");
                }
            }
            h.assertTrue(barrels == 1, "the barrel was put down by him (" + barrels + ")");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 80, batch = "cls_RikaCarryTests")
    public void theChestInHerArmsStillOpensAndWhatChangesStays(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 1, Blocks.CHEST);
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.runAfterDelay(FLY, () -> {
            Utilities.input(p, AbilitySlot.ULTIMATE.ordinal(), true);
            h.assertTrue(p.containerMenu instanceof ChestMenu, "G opened the chest she holds (" + p.containerMenu + ")");
            h.assertTrue(p.containerMenu.stillValid(p), "and it stays open while she holds it");
            p.containerMenu.getSlot(0).set(new ItemStack(Items.EMERALD, 5));
            h.assertTrue(((Container) RikaCarry.carriedData(p)).getItem(0).is(Items.EMERALD), "putting something in changes what she holds");
            putDownOn(h, p, 3, 5);
            h.assertTrue(!p.containerMenu.stillValid(p), "setting it down makes the menu invalid (it closes)");
        });
        h.runAfterDelay(FLY * 2 + 2, () -> {
            Container back = (Container) Gt.be(h, new BlockPos(3, 1, 5), net.minecraft.world.level.block.entity.ChestBlockEntity.class);
            h.assertTrue(back.getItem(0).is(Items.EMERALD) && back.getItem(0).getCount() == 5, "the emeralds are in the chest put down");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 40, batch = "cls_RikaCarryTests")
    public void aCraftingTableInHerArmsOpensItsGrid(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 1, Blocks.CRAFTING_TABLE);
        ServerPlayer p = yuta(h);
        liftAt(h, p, 5, 1, 1);
        h.runAfterDelay(FLY, () -> {
            Utilities.input(p, AbilitySlot.ULTIMATE.ordinal(), true);
            h.assertTrue(p.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu, "a crafting grid (" + p.containerMenu + ")");
            h.assertTrue(p.containerMenu.stillValid(p), "valid while she holds it, though no crafting table stands there");
            h.succeed();
        });
    }
}
