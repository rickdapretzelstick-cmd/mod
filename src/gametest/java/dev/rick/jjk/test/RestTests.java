package dev.rick.jjk.test;

import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushBuilds;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.hush.StarCall;
import dev.rick.jjk.rest.Mark;
import dev.rick.jjk.rest.Pulls;
import dev.rick.jjk.rest.Rest;
import dev.rick.jjk.rest.RestBlock;
import dev.rick.jjk.sanctum.Sanctum;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;

/** What pulling at what rests on a pedestal costs, and what it earns (rest/Pulls, docs/RESTS.md). */
public class RestTests {
    private static ServerPlayer one(GameTestHelper h, ServerLevel hush, BlockPos at) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.teleportTo(hush, at.getX() + 0.5, at.getY(), at.getZ() - 0.5, java.util.Set.of(), 0, 0, true);
        p.hasChangedDimension();
        p.getInventory().clearContent();
        CharacterService.assign(p, null);
        p.setHealth(p.getMaxHealth());
        return p;
    }

    /** (The finger may be out for a moment: another test has its scene played.) */
    private static boolean take(ServerPlayer p, BlockPos at) {
        HushPlaces.giveBack(p.level().getServer(), Sanctum.OLD_COLLECTION);
        return Pulls.take(p, at);
    }

    /** One after the other, at the one pedestal there is. */
    @GameTest(maxTicks = 400)
    public void itMarksWhoeverHoldsOn(GameTestHelper h) {
        ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
        var all = HushPlaces.all(hush);
        hush.getServer().managedBlock(all::isDone);
        HushPlaces.Place place = HushPlaces.find(hush, Sanctum.OLD_COLLECTION);
        h.assertTrue(place.rest() == Rest.FINGER && !place.set(), "One is led to where it lies: " + place);
        BlockPos at = Rest.FINGER.pedestal(place.heart());
        HushBuilds.now(hush, ChunkPos.containing(at));
        hush.setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
        h.assertTrue(hush.getBlockState(at).is(RestBlock.BLOCK), "Its pedestal stands: " + hush.getBlockState(at));

        ServerPlayer p = one(h, hush, at), fighter = one(h, hush, at), last = one(h, hush, at);
        CharacterService.assign(fighter, Characters.get("ryu"));
        fighter.setHealth(fighter.getMaxHealth());
        h.assertTrue(!take(fighter, at), "It isn't for somebody who is a fighter");
        float whole = p.getMaxHealth();

        // Let go of too soon: it has cost that much, and that is all.
        h.assertTrue(take(p, at), "They have hold of it");
        h.assertTrue(!take(last, at), "One at a time");
        Pulls.of(p).life(0.5f);
        Pulls.hold(p, false);
        h.assertTrue(Pulls.of(p) == null && Mark.of(p, Rest.FINGER).n() == 0, "No mark for that");
        h.assertTrue(Math.abs(p.getHealth() - whole / 2) < 0.1, "But half of what they had: " + p.getHealth());
        h.assertTrue(!take(p, at), "And nobody starts that hurt");
        p.setHealth(whole);

        // Held on to until hardly anything is left; whatever mends them meanwhile doesn't.
        h.assertTrue(take(p, at), "Again");
        Pulls.of(p).life(0.15f);
        p.heal(whole);
        Pulls.hold(p, false);
        h.assertTrue(Mark.of(p, Rest.FINGER).n() == 1, "Marked");
        h.assertTrue(Math.abs(p.getHealth() - whole * 0.15f) < 0.1, "With what was left of them: " + p.getHealth());
        p.setHealth(whole);
        h.assertTrue(!take(p, at) && Mark.of(p, Rest.FINGER).cold(p), "And it is cold");

        // Too long: dead of it, whatever they carry; a mark poorer; and nobody's story begins like that.
        Mark.set(p, Rest.FINGER, 2, false);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        h.assertTrue(take(p, at), "Warm again");
        Pulls.of(p).life(0.0001f);
        h.runAfterDelay(4, () -> {
            h.assertTrue(!p.isAlive() && Pulls.of(p) == null, "It had all of them: " + p.getHealth());
            h.assertTrue(Mark.of(p, Rest.FINGER).n() == 1 && FirstDeath.isNobody(p), "And a mark back: " + Mark.of(p, Rest.FINGER));
            // The fourth time. It comes.
            Mark.set(last, Rest.FINGER, Mark.ALL, false);
            h.assertTrue(take(last, at), "With three marks");
            Pulls.of(last).life(0.0501f);
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(last.isAlive() && Pulls.of(last) == null && Mark.of(last, Rest.FINGER).n() == Mark.WHOLE, "It is out: " + Mark.of(last, Rest.FINGER));
            h.assertTrue(Math.abs(last.getHealth() - Math.max(1, whole * 0.05f)) < 0.1, "And they just live: " + last.getHealth());
            h.assertTrue(StarCall.away(last), "They are on their way to what it remembers");
            fighter.discard();
            last.discard();
            hush.setChunkForced(at.getX() >> 4, at.getZ() >> 4, false);
            h.succeed();
        });
    }

    /** All six of them lie on a pedestal of their own, and let themselves be pulled at; and a mark of one is none of another. */
    @GameTest(maxTicks = 400)
    public void everyOneOfThemRestsSomewhere(GameTestHelper h) {
        ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
        var all = HushPlaces.all(hush);
        hush.getServer().managedBlock(all::isDone);
        java.util.Set<BlockPos> where = new java.util.HashSet<>();
        for (Rest r : Rest.values()) {
            HushPlaces.Place place = HushPlaces.find(hush, r.memory);
            h.assertTrue(place != null && place.rest() == r && !place.set(), "One is led to where it lies: " + r + ", " + place);
            BlockPos at = r.pedestal(place.heart());
            HushBuilds.now(hush, ChunkPos.containing(at));
            h.assertTrue(hush.getBlockState(at).is(RestBlock.BLOCK), r + "'s pedestal stands: " + hush.getBlockState(at));
            h.assertTrue(where.add(at), "Each its own");
            if (r == Rest.FINGER) continue;
            ServerPlayer p = one(h, hush, at);
            HushPlaces.giveBack(hush.getServer(), r.memory);
            h.assertTrue(Pulls.take(p, at), "They have hold of it: " + r);
            Pulls.of(p).life(0.15f);
            Pulls.hold(p, false);
            for (Rest o : Rest.values()) h.assertTrue(Mark.of(p, o).n() == (o == r ? 1 : 0), r + " marks for itself: " + o);
            p.discard();
        }
        h.succeed();
    }
}
