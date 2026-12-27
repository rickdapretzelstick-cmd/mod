package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.hush.Curtain;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushGateBlock;
import dev.rick.jjk.hush.HushGates;
import dev.rick.jjk.hush.HushItems;
import dev.rick.jjk.hush.Talisman;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The Hush, step 2 (docs/THE_HUSH.md): the talisman, the curtain, the standing gates, and coming home. */
public class HushTravelTests {
    private static ServerLevel hush(GameTestHelper h) {
        return h.getLevel().getServer().getLevel(Hush.KEY);
    }

    private static void floor(GameTestHelper h) {
        TestArea.keepTicking(h, -6, -6, 12, 12);
        for (int x = -5; x < 12; x++) for (int z = -5; z < 12; z++) {
            h.setBlock(x, 0, z, Blocks.STONE);
            for (int y = 1; y < 6; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
    }

    /** Has the ground of {@code to} there already: a test server's ticks run far faster than ground is made. */
    private static void ground(ServerLevel to, Vec3 at) {
        ChunkPos c = ChunkPos.containing(BlockPos.containing(at));
        to.getChunkSource().addTicketWithRadius(TicketType.PORTAL, c, 2);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) to.getChunk(c.x() + x, c.z() + z);
    }

    private static ServerPlayer player(GameTestHelper h, double x, double z) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        return p;
    }

    private static boolean safe(ServerPlayer p) {
        return p.level().noCollision(p) && !p.level().containsAnyLiquid(p.getBoundingBox()) && !p.level().noCollision(p, p.getBoundingBox().move(0, -0.6, 0));
    }

    private static void done(GameTestHelper h, ServerPlayer... ps) {
        for (ServerPlayer p : ps) p.discard();
        h.succeed();
    }

    @GameTest(maxTicks = 300)
    public void fourGoTogetherAndOneWhoWalksOutIsLeftBehind(GameTestHelper h) {
        floor(h);
        ServerPlayer a = player(h, 3.5, 3.5), b = player(h, 5.0, 3.5), c = player(h, 3.5, 5.5), d = player(h, 1.5, 2.5), leaves = player(h, 4.5, 2.5), far = player(h, 9.5, 9.5);
        Vec3 home = far.position();
        ground(hush(h), a.position());
        h.assertTrue(Curtain.fall(h.getLevel(), a.position(), 1), "It falls");
        // Out from under it before it takes anybody.
        h.runAfterDelay(10, () -> leaves.setPos(h.absoluteVec(new Vec3(8.5, 1, 3.5))));
        h.succeedWhen(() -> {
            List<ServerPlayer> four = List.of(a, b, c, d);
            for (ServerPlayer p : four) h.assertTrue(p.level() == hush(h), "All four are across");
            for (ServerPlayer p : four) {
                h.assertTrue(safe(p), "each on safe ground: " + p.position());
                h.assertTrue(p.position().subtract(a.position()).horizontalDistance() < 8, "and together");
                for (ServerPlayer o : four) h.assertTrue(o == p || !o.blockPosition().equals(p.blockPosition()), "none on top of another");
            }
            h.assertTrue(leaves.level() == h.getLevel() && leaves.isAlive(), "The one who walked out is still in the world");
            h.assertTrue(far.level() == h.getLevel() && far.position().equals(home), "and so is one who was never inside");
            for (ServerPlayer p : List.of(a, b, c, d, leaves, far)) p.discard();
        });
    }

    @GameTest(maxTicks = 300)
    public void whoeverUsedItCanLeaveAndTheRestStillArrive(GameTestHelper h) {
        floor(h);
        ServerPlayer used = player(h, 3.5, 3.5), other = player(h, 4.5, 4.5);
        ground(hush(h), used.position());
        Curtain.fall(h.getLevel(), used.position(), 1);
        h.runAfterDelay(8, used::discard);
        h.succeedWhen(() -> {
            h.assertTrue(other.level() == hush(h) && safe(other), "Carried across without them");
            other.discard();
        });
    }

    /** (Nothing ticks a test's player by itself, and a held item is counted down in the player's own tick.) */
    private static void tickAlone(GameTestHelper h, int ticks, ServerPlayer... ps) {
        for (int i = 1; i <= ticks; i++) h.runAfterDelay(i, () -> {
            for (ServerPlayer p : ps) if (!p.isRemoved() && p.level() == h.getLevel()) p.doTick();
        });
    }

    private static void hold(ServerPlayer p, int count) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Talisman.ITEM, count));
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    @GameTest(maxTicks = 300)
    public void heldForThreeSecondsItIsUsedUp(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, 3.5, 3.5);
        ground(hush(h), p.position());
        tickAlone(h, 90, p);
        h.runAfterDelay(5, () -> {
            hold(p, 3);
            h.assertTrue(p.isUsingItem(), "Held up");
        });
        h.runAfterDelay(45, () -> h.assertTrue(p.getMainHandItem().getCount() == 3 && p.level() == h.getLevel(), "Not yet, after two seconds"));
        h.succeedWhen(() -> {
            h.assertTrue(p.level() == hush(h), "Across");
            h.assertTrue(p.getMainHandItem().getCount() == 2, "for one talisman");
            p.discard();
        });
    }

    @GameTest(maxTicks = 200)
    public void aHitOrAStepStopsItAndItIsKept(GameTestHelper h) {
        floor(h);
        ServerPlayer hit = player(h, 1.5, 1.5), moved = player(h, 8.5, 8.5);
        tickAlone(h, 125, hit, moved);
        h.runAfterDelay(29, () -> h.assertTrue(hit.isUsingItem() && moved.isUsingItem(), "Both hold one up"));
        h.runAfterDelay(5, () -> {
            hold(hit, 1);
            hold(moved, 1);
        });
        h.runAfterDelay(30, () -> {
            hit.hurtServer(h.getLevel(), h.getLevel().damageSources().generic(), 1);
            moved.setPos(moved.position().add(1, 0, 0));
        });
        h.runAfterDelay(34, () -> h.assertTrue(!hit.isUsingItem() && !moved.isUsingItem(), "and both are stopped"));
        h.runAfterDelay(130, () -> {
            for (ServerPlayer p : List.of(hit, moved)) {
                h.assertTrue(p.level() == h.getLevel(), "Still here");
                h.assertTrue(p.getMainHandItem().is(Talisman.ITEM) && p.getMainHandItem().getCount() == 1, "and still has it");
            }
            done(h, hit, moved);
        });
    }

    @GameTest(maxTicks = 40, environment = "jjk-test:hush_setting")
    public void turnedOffThereIsNoWayInButStillAWayOut(GameTestHelper h) {
        JJKConfig.get().hush.enabled = false;
        try {
            h.assertTrue(Curtain.beyond(h.getLevel()) == null, "No way in");
            h.assertTrue(Curtain.beyond(hush(h)) == h.getLevel().getServer().overworld(), "The way out stays");
            h.assertTrue(Curtain.beyond(h.getLevel().getServer().getLevel(Level.NETHER)) == null, "and nothing answers from anywhere else");
        } finally {
            JJKConfig.get().hush.enabled = true;
        }
        h.succeed();
    }

    /** Lava, magma, a wall and a pit where one would come out: the ground beside them instead. */
    @GameTest(maxTicks = 100)
    public void itFindsTheNearestSafeGround(GameTestHelper h) {
        floor(h);
        ServerLevel hush = hush(h);
        ServerPlayer p = player(h, 3.5, 3.5);
        BlockPos c = p.blockPosition();
        hush.getChunk(c);
        int y = hush.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, c.getX(), c.getZ());
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            BlockPos at = new BlockPos(c.getX() + x, y - 1, c.getZ() + z);
            hush.setBlock(at, x < 0 ? Blocks.LAVA.defaultBlockState() : z < 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.CAMPFIRE.defaultBlockState(), 2);
        }
        Hush.cross(p);
        BlockPos under = p.blockPosition().below();
        h.assertTrue(p.level() == hush && safe(p), "On solid ground, at " + p.position());
        h.assertTrue(!hush.getBlockState(under).is(Blocks.MAGMA_BLOCK) && !hush.getBlockState(under).is(Blocks.CAMPFIRE), "that doesn't burn");
        h.assertTrue(Math.abs(p.getX() - c.getX()) < 7 && Math.abs(p.getZ() - c.getZ()) < 7, "and no further off than it had to be");
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) hush.setBlock(new BlockPos(c.getX() + x, y - 1, c.getZ() + z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        done(h, p);
    }

    @GameTest
    public void thereIsAlwaysAGateWithinThreeHundredBlocks(GameTestHelper h) {
        ServerLevel hush = hush(h);
        RandomSource rnd = RandomSource.create(8);
        List<HushGates.Gate> first = new ArrayList<>();
        double worst = 0;
        for (int i = 0; i < 400; i++) {
            // (Half of them right at the corners of the squares, the worst places to be.)
            double x = rnd.nextInt(40) - 20, z = rnd.nextInt(40) - 20;
            x = i % 2 == 0 ? x * HushGates.CELL + rnd.nextInt(3) - 1 : x * 211;
            z = i % 2 == 0 ? z * HushGates.CELL + rnd.nextInt(3) - 1 : z * 211;
            var g = HushGates.near(hush, new Vec3(x, 0, z)).getFirst();
            worst = Math.max(worst, Math.hypot(g.at().getX() + 0.5 - x, g.at().getZ() + 0.5 - z));
            if (i < 3) first.add(g);
        }
        h.assertTrue(worst < 300, "The furthest was " + worst);
        h.assertTrue(first.getFirst().equals(HushGates.in(hush, first.getFirst().at().getX(), first.getFirst().at().getZ())), "and it is always the same one");
        h.succeed();
    }

    @GameTest(maxTicks = 300)
    public void aGateTakesOneHomeAndNothingBreaksIt(GameTestHelper h) {
        ServerLevel hush = hush(h);
        ServerPlayer p = player(h, 1.5, 1.5);
        var g = HushGates.near(hush, p.position()).getFirst();
        ground(hush, Vec3.atCenterOf(g.at()));
        ground(h.getLevel(), Vec3.atCenterOf(g.at()));
        h.assertTrue(HushGates.build(hush, g), "Built");
        int veil = 0;
        for (BlockPos b : BlockPos.betweenClosed(g.at().offset(-3, 0, -3), g.at().offset(3, 8, 3))) {
            var s = hush.getBlockState(b);
            if (!s.is(HushGates.BLOCK)) continue;
            h.assertTrue(s.getDestroySpeed(hush, b) < 0, "No piece of it can be broken");
            if (s.getValue(HushGateBlock.PART) == HushGateBlock.Part.VEIL) veil++;
        }
        h.assertTrue(veil == 9, "with a veil in it: " + veil);
        hush.explode(null, g.at().getX(), g.at().getY() + 2, g.at().getZ() + 1.5, 6, Level.ExplosionInteraction.TNT);
        h.assertTrue(hush.getBlockState(g.at()).is(HushGates.BLOCK) && hush.getBlockState(g.at().above(7)).is(HushGates.BLOCK), "nor blown up");
        Vec3 in = Vec3.atBottomCenterOf(g.at());
        p.teleportTo(hush, in.x, in.y, in.z, java.util.Set.of(), 0, 0, true);
        h.succeedWhen(() -> {
            // (Its own blocks do this when somebody moves in it; nobody moves a test's player.)
            if (p.level() == hush) hush.getBlockState(g.at()).entityInside(hush, g.at(), p, net.minecraft.world.entity.InsideBlockEffectApplier.NOOP, true);
            h.assertTrue(p.level().dimension() == Level.OVERWORLD, "Home");
            h.assertTrue(p.position().subtract(in).horizontalDistance() < 20 && safe(p), "at the same spot, on safe ground");
            p.discard();
        });
    }

    @GameTest
    public void portalsAndEnderChestsDoNothingThere(GameTestHelper h) {
        ServerLevel hush = hush(h);
        ServerPlayer p = player(h, 1.5, 1.5);
        h.assertTrue(p.canUsePortal(false), "A portal works in the world");
        Hush.cross(p);
        h.assertTrue(!p.canUsePortal(false) && !p.canUsePortal(true), "and not in the Hush");
        BlockPos at = p.blockPosition().relative(Direction.EAST);
        for (var b : List.of(Blocks.ENDER_CHEST, Blocks.RESPAWN_ANCHOR)) {
            hush.setBlock(at, b.defaultBlockState(), 2);
            p.gameMode.useItemOn(p, hush, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
            h.assertTrue(p.containerMenu instanceof InventoryMenu, "Nothing opens");
            h.assertTrue(hush.getBlockState(at).is(b), "nothing blows up");
        }
        hush.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        done(h, p);
    }

    @GameTest(maxTicks = 60)
    public void whoDiesThereWakesAtHomeAndTheirThingsStay(GameTestHelper h) {
        ServerLevel hush = hush(h);
        ServerPlayer p = player(h, 1.5, 1.5);
        Hush.cross(p);
        ground(hush, p.position());
        Vec3 fell = p.position();
        p.getInventory().add(new ItemStack(Items.NETHERITE_SCRAP, 7));
        p.die(hush.damageSources().generic());
        ServerPlayer back = h.getLevel().getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.level().dimension() == Level.OVERWORLD, "They wake in the world, not in the Hush");
        back.discard();
        // (Dropped things are to be found once their chunk is up.)
        h.succeedWhen(() -> {
            List<ItemEntity> left = hush.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(fell, 12, 12, 12), i -> i.getItem().is(Items.NETHERITE_SCRAP));
            h.assertTrue(left.stream().mapToInt(i -> i.getItem().getCount()).sum() == 7, "Their things lie where they fell");
            left.forEach(Entity::discard);
        });
    }

    // ---------------------------------------------------------------- nothing is ever in two places

    /** All there is of {@code what} (each test counts a thing of its own, since they stand side by side): carried, on the cursor, in the chest, and lying about in either world. */
    private static int count(Item what, GameTestHelper h, Vec3 near, BlockPos chest, ServerPlayer... ps) {
        int n = 0;
        for (ServerPlayer p : ps) {
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) n += count(what, p.getInventory().getItem(i));
            n += count(what, p.containerMenu.getCarried());
        }
        if (chest != null && h.getLevel().getBlockEntity(chest) instanceof Container c) for (int i = 0; i < c.getContainerSize(); i++) n += count(what, c.getItem(i));
        for (ServerLevel l : List.of(h.getLevel(), hush(h))) {
            for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, new AABB(near.x - 12, l.getMinY(), near.z - 12, near.x + 12, l.getMaxY(), near.z + 12))) n += count(what, e.getItem());
        }
        return n;
    }

    private static int count(Item what, ItemStack s) {
        return s.is(what) ? s.getCount() : 0;
    }

    /** Taken with a chest open and some of it on the cursor, under two curtains at once. */
    @GameTest(maxTicks = 300)
    public void crossingWithAChestOpenCopiesNothing(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, 3.5, 3.5);
        ground(hush(h), p.position());
        Vec3 at = p.position();
        h.setBlock(4, 1, 3, Blocks.CHEST);
        BlockPos chest = h.absolutePos(new BlockPos(4, 1, 3));
        Container c = (Container) h.getLevel().getBlockEntity(chest);
        c.setItem(0, new ItemStack(Items.DIAMOND, 20));
        p.getInventory().add(new ItemStack(Items.DIAMOND, 5));
        p.openMenu((net.minecraft.world.MenuProvider) c);
        p.containerMenu.setCarried(c.removeItem(0, 8));
        h.assertTrue(count(Items.DIAMOND, h, at, chest, p) == 25, "25 to begin with");
        Curtain.fall(h.getLevel(), at, 1);
        Curtain.fall(h.getLevel(), at, 1);
        int[] since = {0};
        h.succeedWhen(() -> {
            h.assertTrue(count(Items.DIAMOND, h, at, chest, p) == 25, "25 all the way: " + count(Items.DIAMOND, h, at, chest, p));
            h.assertTrue(p.level() == hush(h), "Across");
            h.assertTrue(p.containerMenu instanceof InventoryMenu && p.containerMenu.getCarried().isEmpty(), "the chest is shut");
            h.assertTrue(c.getItem(0).getCount() == 12 && p.getInventory().countItem(Items.DIAMOND) == 13, "what was taken out came along, the rest stayed");
            h.assertTrue(++since[0] > 30, "and still so a while after");
            p.discard();
        });
    }

    /** Dead under the curtain before it takes anybody: the things stay, and nobody carries a second lot across. */
    @GameTest(maxTicks = 300)
    public void dyingUnderTheCurtainCopiesNothing(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, 3.5, 3.5);
        ground(hush(h), p.position());
        Vec3 at = p.position();
        p.getInventory().add(new ItemStack(Items.EMERALD, 9));
        Curtain.fall(h.getLevel(), at, 1);
        ServerPlayer[] back = {null};
        h.runAfterDelay(10, () -> {
            p.die(h.getLevel().damageSources().generic());
            back[0] = h.getLevel().getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(back[0].level() == h.getLevel().getServer().overworld(), "They wake at home");
            h.assertTrue(back[0].getInventory().countItem(Items.EMERALD) == 0, "with nothing");
            h.assertTrue(count(Items.EMERALD, h, at, null) == 9, "and nine lie on the ground: " + count(Items.EMERALD, h, at, null));
            done(h, back[0]);
        });
    }

    /** Leaving the game under the curtain, or right after it took them: one player, one lot of things, saved in one world. */
    @GameTest(maxTicks = 300)
    public void leavingTheGameMidwayCopiesNothing(GameTestHelper h) {
        floor(h);
        ServerPlayer before = player(h, 3.5, 3.5), after = player(h, 4.5, 4.5);
        ground(hush(h), before.position());
        Vec3 at = before.position();
        var list = h.getLevel().getServer().getPlayerList();
        for (ServerPlayer p : List.of(before, after)) p.getInventory().add(new ItemStack(Items.GOLD_INGOT, 4));
        Curtain.fall(h.getLevel(), at, 1);
        h.runAfterDelay(10, () -> list.remove(before));
        boolean[] gone = {false};
        h.succeedWhen(() -> {
            if (!gone[0]) {
                h.assertTrue(after.level() == hush(h), "The other is taken");
                list.remove(after);
                gone[0] = true;
            }
            for (ServerPlayer p : List.of(before, after)) for (ServerLevel l : List.of(h.getLevel(), hush(h))) {
                h.assertTrue(l.getEntity(p.getUUID()) == null && !l.players().contains(p), "Nobody of theirs is left in either world");
            }
            h.assertTrue(count(Items.GOLD_INGOT, h, at, null) == 0, "and nothing was dropped");
            h.assertTrue(before.getInventory().countItem(Items.GOLD_INGOT) == 4 && after.getInventory().countItem(Items.GOLD_INGOT) == 4, "each left with their own four");
        });
    }

    /** One talisman used is one talisman gone, however it ends; a second use at once takes nothing twice and gives nothing back. */
    @GameTest(maxTicks = 300)
    public void talismansAreCountedOnce(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, 3.5, 3.5);
        ground(hush(h), p.position());
        tickAlone(h, 90, p);
        Vec3 at = p.position();
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Talisman.ITEM, 1));
        h.runAfterDelay(5, () -> hold(p, 2));
        h.runAfterDelay(66, () -> hold2(p));
        h.runAfterDelay(250, () -> {
            h.assertTrue(p.level() == hush(h), "Across");
            int n = p.getInventory().countItem(Talisman.ITEM);
            for (ServerLevel l : List.of(h.getLevel(), hush(h))) for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, new AABB(at.x - 12, l.getMinY(), at.z - 12, at.x + 12, l.getMaxY(), at.z + 12)))
                if (e.getItem().is(Talisman.ITEM)) n += e.getItem().getCount();
            h.assertTrue(n == 2, "Three less one: " + n);
            done(h, p);
        });
    }

    private static void hold2(ServerPlayer p) {
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    // ---------------------------------------------------------------- what is from the Hush stays there

    /** The same way in and out: what was carried in comes home, inside its box too; what was got there is gone, not dropped. */
    @GameTest
    public void onlyWhatWasBroughtComesHome(GameTestHelper h) {
        ServerPlayer p = player(h, 1.5, 1.5);
        var inv = p.getInventory();
        ItemStack box = new ItemStack(Blocks.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.LAPIS_LAZULI, 6))));
        inv.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        inv.setItem(1, box);
        Hush.cross(p);
        h.assertTrue(p.level() == hush(h), "There");
        // Got there: loose, in their own box, in a box from there that has something of theirs in it, and worn.
        inv.add(new ItemStack(Items.IRON_INGOT, 30));
        inv.add(new ItemStack(Items.ANCIENT_DEBRIS, 3));
        ItemStack lapis = ItemStack.EMPTY;
        for (ItemStack s : inv.getItem(1).get(DataComponents.CONTAINER).itemCopies().toList()) if (!s.isEmpty()) lapis = s;
        inv.getItem(1).set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(lapis.copyWithCount(4), new ItemStack(Items.COAL, 9))));
        ItemStack theirs = new ItemStack(Blocks.SHULKER_BOX);
        theirs.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.QUARTZ, 9), lapis.copyWithCount(2))));
        inv.add(theirs);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        inv.add(new ItemStack(Keepsakes.of(Thought.YUJI)));
        Vec3 there = p.position();
        Hush.cross(p);
        h.assertTrue(p.level() == h.getLevel(), "Home");
        h.assertTrue(inv.countItem(Items.IRON_INGOT) == 10, "Their own ten and no more: " + inv.countItem(Items.IRON_INGOT));
        h.assertTrue(inv.countItem(Items.ANCIENT_DEBRIS) == 0 && p.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "Nothing found, nothing worn");
        h.assertTrue(inv.countItem(Items.SHULKER_BOX) == 1 && inv.countItem(Items.LAPIS_LAZULI) == 2, "One box, and what was theirs in the other");
        var in = inv.getItem(1).get(DataComponents.CONTAINER).nonEmptyItemCopyStream().toList();
        h.assertTrue(in.size() == 1 && in.getFirst().is(Items.LAPIS_LAZULI) && in.getFirst().getCount() == 4, "Nothing smuggled in the box: " + in);
        h.assertTrue(inv.countItem(Keepsakes.of(Thought.YUJI)) == 1, "A fighter's own thing does come home");
        for (int i = 0; i < inv.getContainerSize(); i++) h.assertTrue(!HushItems.brought(inv.getItem(i)), "No mark left on anything");
        h.assertTrue(!HushItems.brought(in.getFirst()), "nor in the box");
        h.assertTrue(ItemStack.isSameItemSameComponents(inv.getItem(0), new ItemStack(Items.IRON_INGOT)), "so it stacks as before");
        for (ServerLevel l : List.of(h.getLevel(), hush(h))) h.assertTrue(l.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(there, 8, 400, 8), e -> e.getItem().is(Items.ANCIENT_DEBRIS)).isEmpty(), "and it isn't dropped either");
        done(h, p);
    }

    /** What is made there of one's own things is one's own; with anything from there in it, it isn't. A box put down and picked up stays theirs. */
    @GameTest
    public void makingAndPlacingThingsIsNoWayRound(GameTestHelper h) {
        ServerPlayer p = player(h, 1.5, 1.5);
        var inv = p.getInventory();
        inv.setItem(0, new ItemStack(Items.OAK_PLANKS, 8));
        inv.setItem(1, new ItemStack(Blocks.SHULKER_BOX));
        inv.setItem(2, new ItemStack(Items.BUCKET));
        Hush.cross(p);
        ServerLevel hush = hush(h);
        ItemStack own = inv.getItem(0);
        p.inventoryMenu.getSlot(1).set(own.copyWithCount(1));
        p.inventoryMenu.getSlot(3).set(own.copyWithCount(1));
        ItemStack sticks = p.inventoryMenu.getSlot(0).getItem();
        h.assertTrue(sticks.is(Items.STICK) && HushItems.brought(sticks), "Sticks of their own planks are theirs");
        p.inventoryMenu.getSlot(3).set(new ItemStack(Items.OAK_PLANKS));
        sticks = p.inventoryMenu.getSlot(0).getItem();
        h.assertTrue(sticks.is(Items.STICK) && !HushItems.brought(sticks), "Half from the Hush is from the Hush");
        p.inventoryMenu.getSlot(1).set(ItemStack.EMPTY);
        p.inventoryMenu.getSlot(3).set(ItemStack.EMPTY);
        BlockPos at = p.blockPosition().relative(Direction.EAST, 2);
        for (boolean theirs : new boolean[] {true, false}) {
            hush.setBlock(at, Blocks.SHULKER_BOX.defaultBlockState(), 2);
            var be = hush.getBlockEntity(at);
            be.applyComponentsFromItemStack(theirs ? inv.getItem(1) : new ItemStack(Blocks.SHULKER_BOX));
            var drops = net.minecraft.world.level.block.Block.getDrops(hush.getBlockState(at), hush, at, be, p, ItemStack.EMPTY);
            h.assertTrue(theirs ? drops.size() == 1 && HushItems.brought(drops.getFirst()) : drops.isEmpty(), "Their own box comes back, one from there doesn't");
            hush.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        }
        ItemStack full = net.minecraft.world.item.ItemUtils.createFilledResult(inv.getItem(2).copy(), p, new ItemStack(Items.WATER_BUCKET));
        h.assertTrue(HushItems.brought(full), "A bucket is still theirs when full");
        done(h, p);
    }

    /** Dug up, blown up: no block there drops a thing; the same block in the world does. */
    @GameTest(maxTicks = 60)
    public void blocksThereDropNothing(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, 3.5, 3.5);
        BlockPos home = h.absolutePos(new BlockPos(6, 1, 6));
        h.getLevel().setBlock(home, Blocks.DIRT.defaultBlockState(), 2);
        h.getLevel().destroyBlock(home, true, p);
        ServerLevel hush = hush(h);
        Hush.cross(p);
        ground(hush, p.position());
        BlockPos at = p.blockPosition().offset(3, 1, 0);
        for (var b : List.of(Blocks.DIRT, Blocks.DIAMOND_BLOCK, Blocks.CHEST, Blocks.OAK_LOG)) {
            hush.setBlock(at, b.defaultBlockState(), 2);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            p.gameMode.destroyBlock(at);
            h.assertTrue(hush.getBlockState(at).isAir(), "Broken");
        }
        hush.setBlock(at, Blocks.DIRT.defaultBlockState(), 2);
        hush.explode(null, at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5, 3, Level.ExplosionInteraction.BLOCK);
        h.runAfterDelay(20, () -> {
            h.assertTrue(!h.getLevel().getEntitiesOfClass(ItemEntity.class, AABB.ofSize(Vec3.atCenterOf(home), 4, 4, 4), i -> i.getItem().is(Items.DIRT)).isEmpty(), "Dirt drops in the world");
            var left = hush.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(Vec3.atCenterOf(at), 10, 10, 10), i -> i.getItem().getItem() instanceof net.minecraft.world.item.BlockItem);
            h.assertTrue(left.isEmpty(), "and in the Hush nothing does: " + left);
            done(h, p);
        });
    }

    /** Dead there with keep_inventory on: still only what was brought. */
    @GameTest(environment = "jjk-test:hush_setting")
    public void dyingWithKeepInventoryIsNoWayRound(GameTestHelper h) {
        var rules = h.getLevel().getServer().getGameRules();
        ServerPlayer p = player(h, 1.5, 1.5);
        p.getInventory().add(new ItemStack(Items.COPPER_INGOT, 5));
        Hush.cross(p);
        p.getInventory().add(new ItemStack(Items.ANCIENT_DEBRIS, 3));
        rules.set(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY, true, h.getLevel().getServer());
        try {
            p.die(hush(h).damageSources().generic());
            ServerPlayer back = h.getLevel().getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
            h.assertTrue(back.getInventory().countItem(Items.COPPER_INGOT) == 5, "Kept what they brought");
            h.assertTrue(back.getInventory().countItem(Items.ANCIENT_DEBRIS) == 0, "and nothing else");
            done(h, back);
        } finally {
            rules.set(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY, false, h.getLevel().getServer());
        }
    }
}
