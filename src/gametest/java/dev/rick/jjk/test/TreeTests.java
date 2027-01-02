package dev.rick.jjk.test;

import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.progression.tree.TreeNode;
import dev.rick.jjk.progression.tree.TreeProgress;
import dev.rick.jjk.progression.tree.Trees;
import dev.rick.jjk.ryu.RyuCombat;
import dev.rick.jjk.ryu.RyuState;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The fighters' trees: two moves to begin with, insight for each new kind of foe, and the rest to be learned with it. */
public class TreeTests {
    private static final List<AbilitySlot> SKILLS = List.of(AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4, AbilitySlot.SKILL_5);

    private static ServerPlayer fighter(GameTestHelper h, String kit, boolean fresh) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
        p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
        if (fresh) Trees.begin(p, kit);
        CharacterService.assign(p, Characters.get(kit));
        Casters.get(p).setNoCost(false);
        return p;
    }

    private static TreeProgress at(ServerPlayer p, String kit) {
        return Trees.progress(p, kit);
    }

    private static String refusal(AbilityCaster c, AbilitySlot s) {
        return c.input(s, true, 0, 0, null) ? null : c.lastRefusal;
    }

    private static boolean shown(AbilityCaster c, AbilitySlot s) {
        return !c.buildSync().abilities().split(",", -1)[s.ordinal()].isEmpty();
    }

    private static void kill(GameTestHelper h, ServerPlayer p, EntityType<? extends LivingEntity> type) {
        LivingEntity e = type.create(h.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        e.snapTo(p.getX(), p.getY(), p.getZ() + 1, 0, 0);
        h.getLevel().addFreshEntity(e);
        e.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 10000);
        h.assertTrue(!e.isAlive(), type + " is dead");
    }

    /** Every fighter: moves 1 and 2, and nothing else, in what the keys do and on the HUD. */
    @GameTest
    public void everyFighterStartsWithTheirFirstTwoMoves(GameTestHelper h) {
        for (String kit : List.of("gojo", "hakari", "yuji", "yuta", "ryu", "miwa")) {
            ServerPlayer p = fighter(h, kit, true);
            AbilityCaster c = Casters.get(p);
            for (AbilitySlot s : SKILLS) {
                boolean theirs = s == AbilitySlot.SKILL_1 || s == AbilitySlot.SKILL_2;
                h.assertTrue(shown(c, s) == theirs, kit + " " + s + " on the HUD: " + !theirs);
                if (!theirs) h.assertTrue("unlearned".equals(refusal(c, s)), kit + " " + s + " was not held back: " + c.lastRefusal);
                else h.assertTrue(!"unlearned".equals(refusal(c, s)), kit + " " + s + " was held back");
                c.interrupt("test");
            }
            c.setAwakening(c.maxAwakening());
            h.assertTrue(!shown(c, AbilitySlot.ULTIMATE) && "mastery".equals(refusal(c, AbilitySlot.ULTIMATE)), kit + " awakens without having learned it: " + c.lastRefusal);
            h.assertTrue(shown(c, AbilitySlot.DASH) && shown(c, AbilitySlot.GUARD), kit + " can dash and block");
        }
        h.succeed();
    }

    /** Somebody who was a fighter already, or was made one by an operator, keeps the lot. */
    @GameTest
    public void whoeverWasAFighterBeforeKeepsEverything(GameTestHelper h) {
        for (String kit : List.of("gojo", "hakari", "yuji", "yuta", "ryu", "miwa")) {
            ServerPlayer p = fighter(h, kit, false);
            for (AbilitySlot s : SKILLS) h.assertTrue(shown(Casters.get(p), s), kit + " has lost " + s);
            h.assertTrue(shown(Casters.get(p), AbilitySlot.ULTIMATE), kit + " has lost the awakening");
        }
        h.succeed();
    }

    /** Each kind of foe counts once; the harmless not at all. */
    @GameTest
    public void aKindOfFoeCountsOnce(GameTestHelper h) {
        ServerPlayer p = fighter(h, "yuji", true);
        kill(h, p, EntityTypes.ZOMBIE);
        h.assertTrue(at(p, "yuji").insight() == 1, "a zombie is worth 1: " + at(p, "yuji"));
        kill(h, p, EntityTypes.ZOMBIE);
        kill(h, p, EntityTypes.COW);
        h.assertTrue(at(p, "yuji").insight() == 1, "only the first zombie, and no cow: " + at(p, "yuji"));
        kill(h, p, EntityTypes.SKELETON);
        kill(h, p, EntityTypes.ENDERMAN);
        h.assertTrue(at(p, "yuji").insight() == 4, "a skeleton 1, an enderman 2: " + at(p, "yuji"));
        kill(h, p, dev.rick.jjk.registry.ModEntities.FLY_HEAD);
        h.assertTrue(at(p, "yuji").insight() == 5, "a Fly Head 1: " + at(p, "yuji"));
        h.succeed();
    }

    /** It takes the insight, and what comes before; then the key works. */
    @GameTest
    public void learningTakesInsightAndWhatComesBefore(GameTestHelper h) {
        ServerPlayer p = fighter(h, "yuji", true);
        AbilityCaster c = Casters.get(p);
        h.assertTrue(Trees.learn(p, "divergent_fist") != null, "learned for nothing");
        Trees.insight(p, "yuji", 50);
        h.assertTrue(Trees.learn(p, "divergent_fist.black_flash") != null, "Black Flash before Divergent Fist");
        h.assertTrue(Trees.learn(p, "yuji.awakening") != null, "the awakening before the moves");
        h.assertTrue(Trees.learn(p, "divergent_fist") == null, "Divergent Fist not learned");
        h.assertTrue(at(p, "yuji").free(Trees.of("yuji")) == 50 - Trees.MOVE, "what is left: " + at(p, "yuji").free(Trees.of("yuji")));
        h.assertTrue(shown(c, AbilitySlot.SKILL_3) && !"unlearned".equals(refusal(c, AbilitySlot.SKILL_3)), "3 still held back");
        h.assertTrue(!Trees.allows(p, "divergent_fist.black_flash"), "Black Flash came along");
        h.assertTrue(Trees.learn(p, "combat_instincts") == null && Trees.learn(p, "manji_kick") == null && Trees.learn(p, "yuji.awakening") == null, "the rest not learned");
        h.assertTrue(c.input(AbilitySlot.ULTIMATE, true, 0, 0, null) || !"mastery".equals(c.lastRefusal), "the awakening still held back");
        h.succeed();
    }

    /** In Creative anything is free, in any order; nothing is owed for it in Survival afterwards. */
    @GameTest
    public void inCreativeAnythingIsFree(GameTestHelper h) {
        for (Trees.Tree t : Trees.all()) for (TreeNode n : t.nodes()) {
            if (n.kind() == TreeNode.Kind.START || n.kind() == TreeNode.Kind.UNMADE) continue;
            ServerPlayer p = fighter(h, t.kit(), true);
            p.setGameMode(GameType.CREATIVE);
            h.assertTrue(Trees.learn(p, n.id()) == null && Trees.allows(p, n.id()), n.id() + " not to be had");
            for (String before : n.needs()) h.assertTrue(Trees.allows(p, before), before + " missing under " + n.id());
            p.setGameMode(GameType.SURVIVAL);
            h.assertTrue(Trees.allows(p, n.id()) && at(p, t.kit()).free(t) == 0, n.id() + " leaves them owing " + at(p, t.kit()).free(t));
            Trees.over(p, t.kit());
            h.assertTrue(Trees.allows(p, n.id()), "starting over is for Creative");
            p.setGameMode(GameType.CREATIVE);
            Trees.over(p, t.kit());
            h.assertTrue(!Trees.allows(p, n.id()), "not started over");
            p.discard();
        }
        h.succeed();
    }

    /** Somebody else's tree: not in Survival; in Creative like one's own, and it is there once they are that fighter. */
    @GameTest
    public void anotherFightersTreeIsForCreative(GameTestHelper h) {
        ServerPlayer p = fighter(h, "yuji", true);
        Trees.insight(p, "yuji", 50);
        Trees.begin(p, "gojo");
        Trees.insight(p, "gojo", 50);
        h.assertTrue(Trees.learn(p, "gojo", "teleport") != null, "learned as somebody else");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(Trees.learn(p, "gojo", "teleport") == null, "not in Creative either");
        h.assertTrue(at(p, "yuji").learned().isEmpty(), "on the wrong tree");
        p.setGameMode(GameType.SURVIVAL);
        CharacterService.assign(p, Characters.get("gojo"));
        h.assertTrue(shown(Casters.get(p), AbilitySlot.SKILL_5) && !shown(Casters.get(p), AbilitySlot.SKILL_3), "as Gojo: R and not 3");
        CharacterService.assign(p, Characters.get("yuji"));
        h.assertTrue(at(p, "yuji").insight() == 50 && !shown(Casters.get(p), AbilitySlot.SKILL_5), "Yuji's is as it was");
        h.succeed();
    }

    /** Every button is something real, in a place of its own, and can be reached. */
    @GameTest
    public void everyTreeHoldsTogether(GameTestHelper h) {
        for (Trees.Tree t : Trees.all()) {
            var c = Characters.get(t.kit());
            h.assertTrue(c != null, "nobody is " + t.kit());
            Set<String> ids = new HashSet<>(), places = new HashSet<>();
            c.abilitiesAllModes().forEach(a -> ids.add(a.id));
            TreeProgress all = TreeProgress.NEW.more(999);
            for (TreeNode n : t.nodes()) {
                h.assertTrue(places.add(n.x() + "," + n.y()), t.kit() + ": two at " + n.x() + "," + n.y());
                for (String s : n.needs()) h.assertTrue(t.node(s) != null, n.id() + " needs " + s + ", which is not there");
                if (n.id().endsWith(".black_flash")) h.assertTrue(!Trees.open(t, TreeProgress.NEW.more(999), n), n.id() + " could be the first thing they learn");
                if (n.kind() == TreeNode.Kind.MOVE) h.assertTrue(c.ability(n.slot()) != null && c.ability(n.slot()).id.equals(n.id()), n.id() + " is not on " + n.slot());
                if (n.kind() == TreeNode.Kind.TWIST) h.assertTrue(ids.contains(n.id().split("\\.")[0]), n.id() + " is of no move");
                h.assertTrue(n.kind() == TreeNode.Kind.UNMADE || Trees.open(t, all, n) || n.needs().stream().noneMatch(n.id()::equals), n.id() + " can't be reached");
            }
        }
        h.succeed();
    }

    /** Without Restyle nothing would cool Ryu: he does it by himself until he has it. */
    @GameTest
    public void ryuCoolsByHimselfUntilHeHasRestyle(GameTestHelper h) {
        ServerPlayer p = fighter(h, "ryu", true);
        RyuCombat.setHeat(p, 100f);
        for (int i = 0; i < 40; i++) {
            p.tickCount++;
            Casters.get(p).character().tick(Casters.get(p));
        }
        float heat = RyuState.of(p).heat;
        h.assertTrue(heat < 95f, "still at " + heat);
        Trees.insight(p, "ryu", Trees.MOVE);
        h.assertTrue(Trees.learn(p, "restyle") == null, "Restyle not learned");
        for (int i = 0; i < 40; i++) {
            p.tickCount++;
            Casters.get(p).character().tick(Casters.get(p));
        }
        h.assertTrue(RyuState.of(p).heat == heat, "cooled with Restyle there for it: " + RyuState.of(p).heat);
        h.succeed();
    }
}
