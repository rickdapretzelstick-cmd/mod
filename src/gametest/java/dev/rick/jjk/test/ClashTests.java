package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.core.domain.clash.ClashJudgement;
import dev.rick.jjk.core.domain.clash.ClashManager;
import dev.rick.jjk.core.domain.clash.ClashParticipant;
import dev.rick.jjk.core.domain.clash.ClashSession;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.gojo.GojoCharacter;
import dev.rick.jjk.gojo.UnlimitedVoid;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Domain clashes are rhythm duels decided by timing, not by domain strength or who expanded first. */
public class ClashTests {
    private static JJKConfig testConfig;

    private static void applyConfig() {
        if (testConfig != null && JJKConfig.get() == testConfig) return;
        JJKConfig cfg = new JJKConfig();
        cfg.general.autoAssignGojo = false;
        cfg.domain.radius = 6;
        cfg.domain.duration = 200;
        cfg.domain.startup = 10;
        cfg.domain.physicalStructure = false;
        cfg.clash.countdownTicks = 10;
        cfg.clash.notes = 12;
        JJKConfig.set(cfg);
        testConfig = cfg;
    }

    private static TrainingDummy gojo(GameTestHelper h, double x, double z, float skill) {
        applyConfig();
        TrainingDummy g = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(x, 1, z));
        g.setMode(TrainingDummy.Mode.STAND);
        CharacterService.assign(g, Characters.get(GojoCharacter.ID));
        ClashManager.setBotSkill(g, skill);
        return g;
    }

    private static void floor(GameTestHelper h) {
        applyConfig();
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** Two domains expanded next to each other: returns them (first expanded first). */
    private static DomainInstance[] clash(GameTestHelper h, LivingEntity a, LivingEntity b) {
        DomainInstance da = DomainManager.expand(a, UnlimitedVoid.INSTANCE);
        DomainInstance db = DomainManager.expand(b, UnlimitedVoid.INSTANCE);
        h.assertTrue(da != null && db != null, "both expanded");
        h.assertTrue(da.clash() != null && da.clash() == db.clash(), "overlapping domains start a clash session");
        return new DomainInstance[] {da, db};
    }

    /** Presses every note for {@code who} exactly on time (offset in ms added), as a skilled player would. */
    private static void playNotes(ClashSession s, LivingEntity who, double offsetMs, boolean[] pressed) {
        if (s.phase() != ClashSession.Phase.PLAYING) return;
        double clock = s.clock();
        for (int i = 0; i < s.chart().size(); i++) {
            double t = s.chart().times()[i] + offsetMs / 50.0;
            if (!pressed[i] && t <= clock) {
                pressed[i] = true;
                s.input(who, s.chart().lanes()[i], s.startTick() + t);
            }
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 400, batch = "jjk-test:clash_a")
    public void theBetterPlayerWinsNotTheFirstToExpand(GameTestHelper h) {
        floor(h);
        // The first to expand is the weaker player: activation order must not decide it.
        TrainingDummy first = gojo(h, 2, 4, 0.1f);
        TrainingDummy second = gojo(h, 6, 4, 0.95f);
        DomainInstance[] d = clash(h, first, second);
        h.startSequence()
                .thenIdle(1)
                .thenExecute(() -> h.assertTrue(Combat.has(first, CombatStatus.CLASHING) && Combat.has(second, CombatStatus.CLASHING),
                        "both duellists are locked in the clash"))
                .thenWaitUntil(() -> h.assertTrue(!d[0].isLive() || !d[1].isLive(), "the clash was decided"))
                .thenExecute(() -> {
                    h.assertTrue(d[1].isLive() && !d[0].isLive(), "the better player's domain survives");
                    Gt.assertValueEqual(h, d[0].endReason(), DomainInstance.EndReason.CLASH_LOST, "the loser lost the clash");
                    h.assertTrue(d[1].phase() == DomainInstance.Phase.ACTIVE, "the winner's domain takes over");
                    h.assertTrue(!Combat.has(second, CombatStatus.CLASHING), "released after the clash");
                })
                .thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 400, batch = "jjk-test:clash_a")
    public void timingIsJudgedAndDrivesTheMeter(GameTestHelper h) {
        floor(h);
        JJKConfig.Clash cfg = JJKConfig.get().clash;
        Gt.assertValueEqual(h, ClashSession.rate(0), ClashJudgement.PERFECT, "dead on");
        Gt.assertValueEqual(h, ClashSession.rate(cfg.perfectWindowMs + 1), ClashJudgement.GREAT, "just outside perfect");
        Gt.assertValueEqual(h, ClashSession.rate(-(cfg.greatWindowMs + 1)), ClashJudgement.GOOD, "a little early");
        Gt.assertValueEqual(h, ClashSession.rate(cfg.goodWindowMs + 30), ClashJudgement.MISS, "far off");
        // Two human-driven sorcerers: one plays perfectly, the other never presses.
        TrainingDummy player = gojo(h, 2, 4, -1f);
        TrainingDummy idle = gojo(h, 6, 4, -1f);
        DomainInstance[] d = clash(h, player, idle);
        ClashSession s = d[0].clash();
        boolean[] pressed = new boolean[s.chart().size()];
        float[] meterAfterFirst = {Float.NaN};
        h.onEachTick(() -> {
            playNotes(s, player, 0, pressed);
            if (Float.isNaN(meterAfterFirst[0]) && s.participant(player).perfects() == 1) meterAfterFirst[0] = s.meter();
        });
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(s.phase() == ClashSession.Phase.ENDED, "clash over"))
                .thenExecute(() -> {
                    ClashParticipant p = s.participant(player), q = s.participant(idle);
                    Gt.assertValueEqual(h, p.index, 0, "participants are in expansion order");
                    h.assertTrue(p.perfects() > 0 && p.misses() == 0, "on-time presses are PERFECT (" + p.perfects() + " perfect, " + p.misses() + " miss)");
                    h.assertTrue(q.misses() > 0 && q.score() == 0, "silence is all misses");
                    h.assertTrue(meterAfterFirst[0] > 0, "a perfect pushes the meter toward its player");
                    h.assertTrue(p.maxStreak() >= 3, "streak tracked");
                    h.assertTrue(p.accuracy() > 0.99f, "accuracy tracked (" + p.accuracy() + ")");
                    Gt.assertValueEqual(h, s.winner(), 0, "the player who played wins");
                    Gt.assertValueEqual(h, s.outcome(), ClashSession.Outcome.KNOCKOUT, "overwhelmed before the chart ended");
                    h.assertTrue(!d[1].isLive(), "the silent side's domain collapsed");
                })
                .thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 600, batch = "jjk-test:clash_a")
    public void aDeadEvenClashGoesToSuddenDeath(GameTestHelper h) {
        floor(h);
        TrainingDummy a = gojo(h, 2, 4, -1f);
        TrainingDummy b = gojo(h, 6, 4, -1f);
        DomainInstance[] d = clash(h, a, b);
        ClashSession s = d[0].clash();
        boolean[][] pa = {new boolean[s.chart().size()]}, pb = {new boolean[s.chart().size()]};
        int[] seenRound = {0};
        h.onEachTick(() -> {
            if (s.round() != seenRound[0]) {
                seenRound[0] = s.round();
                pa[0] = new boolean[s.chart().size()];
                pb[0] = new boolean[s.chart().size()];
            }
            // Main sequence: identical play. Sudden death: B cracks under pressure.
            playNotes(s, a, 0, pa[0]);
            if (s.round() == 0) playNotes(s, b, 0, pb[0]);
        });
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(s.phase() == ClashSession.Phase.ENDED, "clash over"))
                .thenExecute(() -> {
                    h.assertTrue(s.round() >= 1, "a tie went to sudden death (round " + s.round() + ")");
                    Gt.assertValueEqual(h, s.winner(), 0, "sudden death decided it");
                    h.assertTrue(s.outcome() == ClashSession.Outcome.SUDDEN_DEATH || s.outcome() == ClashSession.Outcome.KNOCKOUT,
                            "decided by play, not a coin flip: " + s.outcome());
                })
                .thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 400, batch = "jjk-test:clash_a")
    public void strayPressesAndStaleTimesAreHandled(GameTestHelper h) {
        floor(h);
        TrainingDummy a = gojo(h, 2, 4, -1f);
        TrainingDummy b = gojo(h, 6, 4, -1f);
        DomainInstance[] d = clash(h, a, b);
        ClashSession s = d[0].clash();
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(s.phase() == ClashSession.Phase.PLAYING, "playing"))
                .thenExecute(() -> {
                    // A press in a lane with nothing nearby: a ghost tap breaks the streak and costs a little ground.
                    int lane = s.chart().lanes()[s.chart().size() - 1];
                    float before = s.meter();
                    int ghostsBefore = s.participant(a).misses();
                    s.input(a, (lane + 1) % 4, h.getLevel().getGameTime());
                    h.assertTrue(s.meter() < before, "ghost tap costs ground (" + before + " -> " + s.meter() + ")");
                    h.assertTrue(s.participant(a).streak() == 0 && s.participant(a).misses() == ghostsBefore, "breaks the streak, not a counted miss");
                    // A time claimed far in the future is not trusted.
                    // A time claimed far in the future is not trusted: it is judged at arrival (nothing due yet, so a ghost tap).
                    ClashParticipant pb = s.participant(b);
                    int perfectsBefore = pb.perfects();
                    s.input(b, s.chart().lanes()[0], s.startTick() + s.chart().times()[0]);
                    h.assertTrue(pb.perfects() == perfectsBefore, "a claimed perfect time in the future is not accepted");
                })
                .thenWaitUntil(() -> h.assertTrue(s.phase() == ClashSession.Phase.ENDED, "clash still resolves"))
                .thenSucceed();
    }

    // --- Domain counter: the Awakening button answers an opening domain ---

    private static TrainingDummy opener(GameTestHelper h, double x, double z) {
        TrainingDummy a = gojo(h, x, z, 0.6f);
        var c = dev.rick.jjk.core.ability.Casters.get(a);
        c.enterAwakening();
        c.setAwakening(c.maxAwakening());
        return a;
    }

    private static TrainingDummy fullMeter(GameTestHelper h, double x, double z) {
        TrainingDummy b = gojo(h, x, z, 0.6f);
        var c = dev.rick.jjk.core.ability.Casters.get(b);
        c.setAwakening(c.maxAwakening());
        return b;
    }

    /** Solo practice: /jjk dummy domain makes a dummy open any domain, and the Awakening button answers it. */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 200, batch = "jjk-test:clash_b")
    public void dummyDomainCommandCanBeCounteredIntoAClash(GameTestHelper h) {
        floor(h);
        String[][] domains = {{"gojo"}, {"hakari"}, {"yuji"}};
        dev.rick.jjk.core.domain.DomainDefinition[] defs = {dev.rick.jjk.gojo.UnlimitedVoid.INSTANCE,
                dev.rick.jjk.hakari.IdleDeathGamble.INSTANCE, dev.rick.jjk.yuji.MalevolentShrine.INSTANCE};
        for (int i = 0; i < 3; i++) {
            TrainingDummy opener = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(2, 1, 1 + i * 3));
            opener.setMode(TrainingDummy.Mode.STAND);
            TrainingDummy me = fullMeter(h, 6, 1 + i * 3);
            var d = dev.rick.jjk.command.JJKCommand.openDummyDomain(opener, defs[i], domains[i][0], 0.5f);
            h.assertTrue(d != null, "the dummy opens " + defs[i].displayName());
            var mc = dev.rick.jjk.core.ability.Casters.get(me);
            h.assertTrue(dev.rick.jjk.core.domain.DomainCounter.canCounter(mc), "a counter window for " + defs[i].displayName());
            h.assertTrue(mc.input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null), "the Awakening button counters (" + mc.lastRefusal + ")");
            var mine = DomainManager.ownedBy(me);
            h.assertTrue(mine != null && mine.clash() != null && mine.clash() == d.clash(), "countering " + defs[i].displayName() + " starts a clash");
            ClashManager.cancel(mine.clash());
            DomainManager.cancel(mine, dev.rick.jjk.core.domain.DomainInstance.EndReason.CANCELLED);
            DomainManager.cancel(d, dev.rick.jjk.core.domain.DomainInstance.EndReason.CANCELLED);
            opener.discard();
            me.discard();
        }
        h.succeed();
    }

    /** Gojo answers Sukuna's Malevolent Shrine with Infinite Void: the shrine still opens and the two clash. */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 200, batch = "jjk-test:clash_a")
    public void gojoCountersMalevolentShrine(GameTestHelper h) {
        floor(h);
        TrainingDummy sukuna = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(2, 1, 4));
        sukuna.setMode(TrainingDummy.Mode.STAND);
        CharacterService.assign(sukuna, Characters.get(dev.rick.jjk.yuji.YujiCharacter.ID));
        ClashManager.setBotSkill(sukuna, 0.6f);
        var cs = dev.rick.jjk.core.ability.Casters.get(sukuna);
        cs.setNoCost(true);
        cs.enterAwakening();
        TrainingDummy gojo = fullMeter(h, 6, 4);
        var cg = dev.rick.jjk.core.ability.Casters.get(gojo);
        h.startSequence()
                .thenIdle(40)
                .thenExecute(() -> h.assertTrue(cs.input(dev.rick.jjk.core.ability.AbilitySlot.SKILL_4, true, 0, 0, null), "Sukuna opens Malevolent Shrine (" + cs.lastRefusal + ")"))
                .thenIdle(3)
                .thenExecute(() -> h.assertTrue(cg.input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null), "Gojo counters (" + cg.lastRefusal + ")"))
                .thenIdle(2)
                .thenExecute(() -> h.assertTrue(cs.isCasting() || DomainManager.ownedBy(sukuna) != null,
                        "Sukuna's opening survives the counter (casting=" + cs.isCasting() + ")"))
                .thenWaitUntil(() -> h.assertTrue(DomainManager.ownedBy(sukuna) != null, "Malevolent Shrine expands"))
                .thenExecute(() -> {
                    ClashSession s = DomainManager.ownedBy(sukuna).clash();
                    h.assertTrue(s != null && DomainManager.ownedBy(gojo) != null && s == DomainManager.ownedBy(gojo).clash(), "the two domains clash");
                })
                .thenSucceed();
    }

    /** Vessel answers Infinite Void with the King of Curses and Malevolent Shrine at once, into a clash. */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 200, batch = "jjk-test:clash_b")
    public void yujiCountersWithMalevolentShrine(GameTestHelper h) {
        floor(h);
        TrainingDummy a = opener(h, 2, 4);
        TrainingDummy b = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(6, 1, 4));
        b.setMode(TrainingDummy.Mode.STAND);
        CharacterService.assign(b, Characters.get(dev.rick.jjk.yuji.YujiCharacter.ID));
        ClashManager.setBotSkill(b, 0.6f);
        var ca = dev.rick.jjk.core.ability.Casters.get(a);
        var cb = dev.rick.jjk.core.ability.Casters.get(b);
        cb.setAwakening(cb.maxAwakening());
        h.assertTrue(ca.input(dev.rick.jjk.core.ability.AbilitySlot.SKILL_4, true, 0, 0, null), "Gojo opens Infinite Void");
        h.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    h.assertTrue(cb.input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null), "Yuji's Awakening button (" + cb.lastRefusal + ")");
                    h.assertTrue(cb.isAwakened(), "Sukuna takes over at once");
                    var mine = DomainManager.ownedBy(b);
                    h.assertTrue(mine != null && dev.rick.jjk.yuji.MalevolentShrine.ID.equals(mine.definition.id()), "and Malevolent Shrine answers");
                })
                .thenWaitUntil(() -> h.assertTrue(DomainManager.ownedBy(a) != null, "Infinite Void expands"))
                .thenExecute(() -> {
                    ClashSession s = DomainManager.ownedBy(a).clash();
                    h.assertTrue(s != null && s == DomainManager.ownedBy(b).clash(), "the two domains clash");
                })
                .thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 200, batch = "jjk-test:clash_a")
    public void awakeningButtonCountersAnOpeningDomainIntoAClash(GameTestHelper h) {
        floor(h);
        TrainingDummy a = opener(h, 2, 4);
        TrainingDummy b = fullMeter(h, 6, 4);
        var ca = dev.rick.jjk.core.ability.Casters.get(a);
        var cb = dev.rick.jjk.core.ability.Casters.get(b);
        h.assertTrue(ca.input(dev.rick.jjk.core.ability.AbilitySlot.SKILL_4, true, 0, 0, null), "the opener starts their domain");
        h.assertTrue(dev.rick.jjk.core.domain.DomainCounter.canCounter(cb), "a full meter nearby gets a counter window");
        h.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    h.assertTrue(cb.input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null), "the ordinary Awakening button");
                    h.assertTrue(cb.isAwakened(), "awakened instantly, no transformation");
                    h.assertTrue(!Combat.has(b, CombatStatus.AWAKENING), "no lengthy awakening transition");
                    h.assertTrue(DomainManager.ownedBy(b) != null, "their domain opens at once");
                })
                .thenWaitUntil(() -> h.assertTrue(DomainManager.ownedBy(a) != null, "the opener's domain expands"))
                .thenExecute(() -> {
                    ClashSession s = DomainManager.ownedBy(a).clash();
                    h.assertTrue(s != null && s == DomainManager.ownedBy(b).clash(), "the two domains collide into the existing clash");
                })
                .thenSucceed();
    }

    // Padded past the 34-block counter range: a neighbouring plot opening its own domain would offer this test a fresh window.
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 200, batch = "pad40_ClashTests_aLateOrUnchargedPressIsANormalAwakening")
    public void aLateOrUnchargedPressIsANormalAwakening(GameTestHelper h) {
        floor(h);
        TrainingDummy a = opener(h, 2, 4);
        TrainingDummy late = fullMeter(h, 6, 4);
        TrainingDummy empty = gojo(h, 6, 2, 0.6f);
        var ca = dev.rick.jjk.core.ability.Casters.get(a);
        var cLate = dev.rick.jjk.core.ability.Casters.get(late);
        var cEmpty = dev.rick.jjk.core.ability.Casters.get(empty);
        ca.input(dev.rick.jjk.core.ability.AbilitySlot.SKILL_4, true, 0, 0, null);
        h.assertTrue(!dev.rick.jjk.core.domain.DomainCounter.canCounter(cEmpty), "no meter, no counter");
        h.assertTrue(!cEmpty.input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null), "the button does nothing without a full meter");
        h.startSequence()
                .thenIdle(JJKConfig.get().domain.counterWindowTicks + 2)
                .thenExecute(() -> {
                    h.assertTrue(!dev.rick.jjk.core.domain.DomainCounter.canCounter(cLate), "the window has closed");
                    h.assertTrue(cLate.input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null), "pressing still works");
                    h.assertTrue(!cLate.isAwakened() && Combat.has(late, CombatStatus.AWAKENING), "a normal Awakening transition instead");
                    h.assertTrue(DomainManager.ownedBy(late) == null, "no domain from a late press");
                })
                .thenSucceed();
    }
}
