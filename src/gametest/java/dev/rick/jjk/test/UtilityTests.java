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
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.pig.Pig;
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
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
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

    @GameTest(maxTicks = 20, skyAccess = true)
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

    @GameTest(maxTicks = 20, skyAccess = true)
    public void limitlessTravelAtTheSkyFizzlesAndCostsNothing(GameTestHelper h) {
        floor(h, 2);
        ServerPlayer p = player(h, "gojo", 3.5, 3.5, false);
        Vec3 start = p.position();
        float before = Casters.get(p).energy();
        p.setXRot(-90f);
        press(p, AbilitySlot.SKILL_5);
        h.assertTrue(p.position().distanceTo(start) < 0.01, "didn't move");
        h.assertValueEqual(Casters.get(p).energy(), before, "no cursed energy spent");
        // No cooldown either: aimed at the floor ahead right after, it works.
        look(p, h.absoluteVec(new Vec3(6.5, 0.99, 6.5)));
        press(p, AbilitySlot.SKILL_5);
        h.assertTrue(p.position().distanceTo(start) > 2, "a refusal starts no cooldown");
        h.succeed();
    }

    @GameTest(maxTicks = 20)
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

    @GameTest(maxTicks = 20)
    public void onlyACharacterWithAUtilityKitGetsOne(GameTestHelper h) {
        floor(h, 4);
        ServerPlayer p = player(h, "yuji", 2.5, 2.5, false);
        Vec3 start = p.position();
        look(p, h.absoluteVec(new Vec3(8.5, 0.99, 2.5)));
        press(p, AbilitySlot.SKILL_5);
        h.assertTrue(p.position().distanceTo(start) < 0.01, "Yuji has no travel");
        h.succeed();
    }

    @GameTest(maxTicks = 80)
    public void lapseBluePullDrawsItemsAndCreaturesButNeverPlayers(GameTestHelper h) {
        floor(h, 8);
        // All inside the test's walled 8x8 area.
        ServerPlayer p = player(h, "gojo", 0.5, 3.5, false);
        look(p, h.absoluteVec(new Vec3(7.5, 1.5, 3.5)));
        ItemEntity item = h.spawn(EntityTypes.ITEM, new Vec3(7.0, 1, 3.5));
        item.setItem(new ItemStack(Items.DIAMOND));
        item.setPickUpDelay(40);
        Pig pig = h.spawn(EntityTypes.PIG, new Vec3(7.0, 1, 6.5));
        ServerPlayer other = player(h, "yuji", 6.5, 0.5, false);
        Vec3 otherStart = other.position();
        double itemStart = item.distanceTo(p), pigStart = pig.distanceTo(p);
        press(p, AbilitySlot.ULTIMATE);
        h.assertTrue(GojoUtilities.pulling(p), "the pull starts");
        h.runAfterDelay(30, () -> {
            h.assertTrue(!item.isAlive() || item.distanceTo(p) < itemStart - 3, "the item came in (" + item.distanceTo(p) + " from " + itemStart
                    + "; pulling " + GojoUtilities.pulling(p) + ", energy " + Casters.get(p).energy() + ", item at " + item.position() + " v " + item.getDeltaMovement() + ")");
            h.assertTrue(pig.distanceTo(p) < pigStart - 2, "the pig came in (" + pig.distanceTo(p) + " from " + pigStart + ")");
            h.assertTrue(pig.distanceTo(p) > 1.5, "and stopped short of him");
            h.assertTrue(other.position().distanceTo(otherStart) < 0.3, "the other player stayed where they were");
            release(p, AbilitySlot.ULTIMATE);
        });
        h.runAfterDelay(32, () -> {
            h.assertTrue(!GojoUtilities.pulling(p), "letting go ends it");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40)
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
