package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.progression.level.Levels;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Levels: only a fighter come by in survival has them, each level opens its key, and nothing is ever taken back. */
public class LevelTests {
    private static ServerPlayer player(GameTestHelper h, String id) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        // (Nothing can hurt a player whose client hasn't said it is in the world.)
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.setPos(h.absoluteVec(new Vec3(2.5, 1, 2.5)));
        CharacterService.assign(p, Characters.get(id));
        return p;
    }

    private static int open(ServerPlayer p) {
        int n = 0;
        for (AbilitySlot s : AbilitySlot.values()) if (Levels.needed(s) > 0 && !Levels.locked(p, s)) n++;
        return n;
    }

    @GameTest
    public void aFighterGivenByCommandComesWhole(GameTestHelper h) {
        ServerPlayer p = player(h, "yuji");
        h.assertTrue(Levels.level(p) == 0 && open(p) == 6, "never levelled: everything");
        h.succeed();
    }

    @GameTest
    public void eachLevelOpensItsKey(GameTestHelper h) {
        ServerPlayer p = player(h, "ryu");
        Levels.begin(p, "ryu");
        h.assertTrue(Levels.level(p) == 1 && open(p) == 1 && !Levels.locked(p, AbilitySlot.SKILL_1), "one move to begin with");
        h.assertTrue(!Levels.locked(p, AbilitySlot.DASH) && !Levels.locked(p, AbilitySlot.GUARD), "dash and block are always theirs");
        h.assertTrue(!Casters.get(p).input(AbilitySlot.SKILL_2, true, 0, 0, null) && "level".equals(Casters.get(p).lastRefusal), "the second does nothing yet");
        int[] at = JJKConfig.get().levels.at;
        float had = 0;
        for (int i = 0; i < at.length; i++) {
            Levels.gain(p, at[i] - had - 1);
            h.assertTrue(Levels.level(p) == i + 1, "just short of level " + (i + 2));
            Levels.gain(p, 1);
            had = at[i];
            h.assertTrue(Levels.level(p) == i + 2, "level " + (i + 2));
        }
        h.assertTrue(open(p) == 5 && Levels.locked(p, AbilitySlot.ULTIMATE), "the ultimate waits for a big fight");
        h.succeed();
    }

    @GameTest
    public void aBigFightOpensTheUltimate(GameTestHelper h) {
        ServerPlayer p = player(h, "gojo"), foe = player(h, "yuji");
        Levels.begin(p, "gojo");
        Levels.gain(p, 1_000_000);
        foe.hurtServer(h.getLevel(), dev.rick.jjk.registry.ModDamageTypes.source(h.getLevel(), dev.rick.jjk.registry.ModDamageTypes.TECHNIQUE, p, p), 1000);
        h.assertTrue(!foe.isAlive() && open(p) == 6, "beat somebody with a technique: all of it");
        h.succeed();
    }

    @GameTest
    public void progressIsPerFighterAndKept(GameTestHelper h) {
        ServerPlayer p = player(h, "miwa");
        Levels.begin(p, "miwa");
        Levels.gain(p, JJKConfig.get().levels.at[1]);
        CharacterService.assign(p, Characters.get("yuta"));
        Levels.begin(p, "yuta");
        h.assertTrue(Levels.level(p) == 1, "somebody new starts over");
        CharacterService.assign(p, Characters.get("miwa"));
        Levels.begin(p, "miwa");
        h.assertTrue(Levels.level(p) == 3, "somebody they have been goes on");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(open(p) == 6, "creative: everything");
        h.succeed();
    }
}
