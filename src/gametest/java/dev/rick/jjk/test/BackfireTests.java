package dev.rick.jjk.test;

import dev.rick.jjk.backfire.Backfire;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.CombatTicker;
import dev.rick.jjk.core.world.WorldRestoration;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.yuta.YutaState;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The first awakening goes wrong, once; it is the way to the scene; and what Sukuna does in it comes back. (Each high over its own plot, clear of the others.) */
public class BackfireTests {
    private static ServerPlayer fighter(GameTestHelper h, String kit, int up) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(3, up, 3));
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().invulnerable = false;
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
        CharacterService.assign(p, Characters.get(kit));
        AbilityCaster c = Casters.get(p);
        c.setNoCost(false);
        h.onEachTick(() -> {
            if (p.isAlive()) CombatTicker.tick(p, Combat.stateOrNull(p), Casters.getOrNull(p));
        });
        return p;
    }

    private static boolean awaken(AbilityCaster c) {
        c.setAwakening(c.maxAwakening());
        return c.input(AbilitySlot.ULTIMATE, true, 0, 0, null);
    }

    /** With less than a full meter nothing happens; with one it breaks; the second time there is only the way there, and that is there. */
    @GameTest(maxTicks = 500)
    public void theFirstAwakeningBreaksAndOnlyTheFirst(GameTestHelper h) {
        ServerPlayer p = fighter(h, "gojo", 60);
        AbilityCaster c = Casters.get(p);
        c.setAwakening(c.maxAwakening() * 0.5f);
        c.input(AbilitySlot.ULTIMATE, true, 0, 0, null);
        h.assertTrue(!c.isCasting(Backfire.ID) && Lessons.called(p) == null, "Not with half a meter");
        h.assertTrue(awaken(c) && c.isCasting(Backfire.ID), "It starts");
        h.runAfterDelay(30, () -> h.assertTrue(c.isAwakened(), "For a moment they have it"));
        h.runAfterDelay(230, () -> {
            h.assertTrue(!c.isAwakened() && !c.isCasting() && c.awakening() < c.maxAwakening() * 0.2f, "And then it is gone");
            h.assertTrue(Combat.has(p, CombatStatus.BURNOUT) && !Combat.has(p, CombatStatus.AWAKENING), "They are weak, and can move");
            h.assertTrue(Lessons.called(p) == Sanctum.LAST_LESSON, "They are called to their scene");
            awaken(c);
            h.assertTrue(!c.isCasting(Backfire.ID) && !c.isAwakened(), "It doesn't happen twice");
            ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
            var place = HushPlaces.call(hush, Sanctum.LAST_LESSON);
            h.succeedWhen(() -> {
                h.assertTrue(place.isDone(), "Being put there");
                HushPlaces.Place at = place.join();
                BlockPos spawn = HushPlaces.from(hush.getServer());
                double far = Math.hypot(at.heart().getX() - spawn.getX(), at.heart().getZ() - spawn.getZ());
                h.assertTrue(far > HushPlaces.NEAR - 40 && far < HushPlaces.FAR + 40, "No further than the others: " + far);
                for (HushPlaces.Place o : HushPlaces.all(hush).join()) {
                    h.assertTrue(o.sanctum() == at.sanctum() || Math.hypot(o.heart().getX() - at.heart().getX(), o.heart().getZ() - at.heart().getZ()) > 150, "Clear of " + o.sanctum().title);
                }
                h.assertTrue(HushPlaces.all(hush).join().contains(at) && HushPlaces.call(hush, Sanctum.LAST_LESSON).join().equals(at), "One of it, and it stays");
                p.discard();
            });
        });
    }

    /** He takes a house apart round a villager, who comes to no harm; and every block of it is down to be put back, the chest with what is in it. */
    @GameTest(maxTicks = 700)
    public void whatSukunaDoesComesBack(GameTestHelper h) {
        var cfg = JJKConfig.get().backfire;
        cfg.sukunaRadius = 7;
        cfg.sukunaFlameRadius = 3;
        ServerPlayer p = fighter(h, "yuji", 100);
        ServerLevel level = h.getLevel();
        BlockPos wall = p.blockPosition().offset(-3, 0, 4), chest = wall.offset(3, 0, 0);
        for (int x = 0; x < 6; x++) for (int y = 0; y < 4; y++) level.setBlockAndUpdate(wall.offset(x, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));
        var villager = EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        villager.snapTo(p.getX() + 2, p.getY(), p.getZ(), 0, 0);
        level.addFreshEntity(villager);
        AbilityCaster c = Casters.get(p);
        h.assertTrue(awaken(c) && c.isCasting(Backfire.ID), "It starts");
        h.runAfterDelay(595, () -> {
            cfg.sukunaRadius = 34;
            cfg.sukunaFlameRadius = 15;
            int gone = 0;
            for (int x = 0; x < 6; x++) for (int y = 0; y < 4; y++) {
                BlockPos b = wall.offset(x, y, 0);
                if (!level.getBlockState(b).isAir()) continue;
                gone++;
                h.assertTrue(WorldRestoration.recordAt(level, b) != null, "It is remembered");
            }
            h.assertTrue(gone == 24, "Nothing of it stands: " + gone);
            h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(chest).inflate(12, 30, 12)).isEmpty(), "And nothing of it lies about");
            h.assertTrue(villager.isAlive() && villager.getHealth() == villager.getMaxHealth(), "The villager is unhurt");
            h.assertTrue(!c.isAwakened() && !c.isCasting() && p.isAlive(), "And Yuji is back");
            villager.discard();
            p.discard();
            h.succeed();
        });
    }

    private void breaks(GameTestHelper h, String kit, Sanctum to, int up) {
        ServerPlayer p = fighter(h, kit, up);
        AbilityCaster c = Casters.get(p);
        h.assertTrue(awaken(c) && c.isCasting(Backfire.ID), "It starts");
        h.runAfterDelay(345, () -> {
            h.assertTrue(p.isAlive() && !c.isAwakened() && !c.isCasting(), "It is over");
            h.assertTrue(YutaState.of(p).rika() == null, "Nobody is left behind");
            h.assertTrue(Lessons.called(p) == to && !c.awakeningUnlocked(), "They are called to " + to.title);
            p.discard();
            h.succeed();
        });
    }

    @GameTest(maxTicks = 420)
    public void ryusHairCatchesFire(GameTestHelper h) {
        breaks(h, "ryu", Sanctum.SWEETEST_SATISFACTION, 60);
    }

    @GameTest(maxTicks = 420)
    public void rikaDoesntKnowYuta(GameTestHelper h) {
        breaks(h, "yuta", Sanctum.PURE_LOVE, 60);
    }

    @GameTest(maxTicks = 420)
    public void hakariIsOneShort(GameTestHelper h) {
        breaks(h, "hakari", Sanctum.THE_FEVER, 60);
    }

    @GameTest(maxTicks = 420)
    public void miwasBladeStaysIn(GameTestHelper h) {
        breaks(h, "miwa", Sanctum.LAST_CROSSING, 60);
    }
}
