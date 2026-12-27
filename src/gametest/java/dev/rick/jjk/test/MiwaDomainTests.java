package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.domain.DomainCounter;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.gojo.UnlimitedVoid;
import dev.rick.jjk.miwa.MiwaCharacter;
import dev.rick.jjk.miwa.MiwaCombat;
import dev.rick.jjk.miwa.MiwaState;
import dev.rick.jjk.miwa.StillMoon;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Moon on Still Water, R while she waits on the vow: move and you are cut, stand still and you are not. */
public class MiwaDomainTests {
    private static void floor(GameTestHelper h) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, 0, 0, 14, 14);
        for (int x = 0; x < 14; x++) for (int z = 0; z < 14; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static TrainingDummy dummy(GameTestHelper h, double x, double z) {
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(x, 1, z));
        d.setMode(TrainingDummy.Mode.STAND);
        d.setAutoHeal(false);
        d.setOnGround(true);
        return d;
    }

    private static TrainingDummy miwa(GameTestHelper h, double x, double z) {
        TrainingDummy d = dummy(h, x, z);
        CharacterService.assign(d, Characters.get(MiwaCharacter.ID));
        AbilityCaster c = Casters.get(d);
        c.setNoCost(false);
        c.setAwakening(c.maxAwakening());
        return d;
    }

    private static boolean press(TrainingDummy e, AbilitySlot slot) {
        return Casters.get(e).input(slot, true, 0, 0, null);
    }

    /** Paces to and fro where it stands. */
    private static void pace(TrainingDummy t) {
        t.setPos(t.getX() + (t.tickCount / 8 % 2 == 0 ? 0.12 : -0.12), t.getY(), t.getZ());
    }

    @GameTest(maxTicks = 560, padding = 40, environment = "jjk-test:miwa_moon_a")
    public void whoeverMovesInItIsCutAndWhoeverStandsStillIsNot(GameTestHelper h) {
        floor(h);
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        TrainingDummy m = miwa(h, 7, 7), still = dummy(h, 7, 10), pacing = dummy(h, 10, 7), swings = dummy(h, 4, 7);
        for (TrainingDummy t : new TrainingDummy[] {still, pacing, swings}) {
            t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
            t.setHealth(1000);
        }
        h.assertTrue(!(Casters.get(m).ability(AbilitySlot.SKILL_5) instanceof dev.rick.jjk.core.domain.DomainAbility), "it is not hers without the vow");
        DomainInstance[] d = new DomainInstance[1];
        float[] before = new float[2];
        h.onEachTick(() -> {
            if (d[0] != null && d[0].isLive() && !Combat.actionsLocked(pacing)) pace(pacing);
        });
        h.startSequence().thenIdle(20)
                .thenExecute(() -> h.assertTrue(press(m, AbilitySlot.ULTIMATE), "the vow (" + Casters.get(m).lastRefusal + ")"))
                .thenIdle(cfg.absEnterTicks + 2)
                .thenExecute(() -> h.assertTrue(press(m, AbilitySlot.SKILL_5), "her domain (" + Casters.get(m).lastRefusal + ")"))
                .thenWaitUntil(() -> {
                    d[0] = DomainManager.ownedBy(m);
                    h.assertTrue(d[0] != null && d[0].definition == StillMoon.INSTANCE && d[0].phase() == DomainInstance.Phase.ACTIVE, "it opened and sealed");
                })
                .thenExecute(() -> {
                    h.assertTrue(!MiwaState.of(m).absolute && !MiwaState.of(m).batto, "the vow and the circle are over: she can walk");
                    h.assertTrue(Casters.get(m).character().movementMultiplier(Casters.get(m)) >= 1f, "freely");
                    h.assertTrue(Casters.get(m).awakening() <= 0.01f, "and it cost the whole meter");
                })
                .thenIdle(cfg.stillGrace - 4)
                .thenExecute(() -> h.assertTrue(pacing.getHealth() >= 1000, "a moment first to understand where they are"))
                .thenIdle(24)
                .thenExecute(() -> {
                    h.assertTrue(swings.getHealth() >= 1000, "standing, it isn't cut");
                    swings.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    float took = 1000 - pacing.getHealth();
                    h.assertTrue(took >= cfg.stillCut * 4 && took <= cfg.stillCut * 8, "pacing is cut every " + cfg.stillEvery + " ticks (" + took + ")");
                    h.assertTrue(swings.getHealth() < 1000, "a swing is a move too");
                    h.assertTrue(still.getHealth() >= 1000, "whoever stands still isn't touched (" + still.getHealth() + ")");
                })
                .thenWaitUntil(() -> h.assertTrue(d[0].remaining() <= 28, "nearly over"))
                .thenExecute(() -> {
                    h.assertTrue(Casters.get(m).cast() != null, "she is sliding the sword home");
                    before[0] = pacing.getHealth();
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    float last = before[0] - pacing.getHealth();
                    h.assertTrue(last >= cfg.stillLast * 0.9f, "the click takes whoever is moving, hard (" + last + ")");
                    h.assertTrue(still.getHealth() >= 1000, "and nobody else");
                })
                .thenWaitUntil(() -> h.assertTrue(d[0].phase() == DomainInstance.Phase.ENDED, "over"))
                .thenExecute(() -> {
                    h.assertTrue(d[0].endReason() == DomainInstance.EndReason.EXPIRED, "it ran its time (" + d[0].endReason() + ")");
                    h.assertTrue(!Combat.has(m, CombatStatus.BURNOUT) && !Combat.has(m, CombatStatus.SWORD_SEALED), "she has her sword, and nothing to burn out");
                    h.assertBlockPresent(Blocks.STONE, new net.minecraft.core.BlockPos(7, 0, 7));
                })
                .thenSucceed();
    }

    @GameTest(maxTicks = 200, padding = 40, environment = "jjk-test:miwa_moon_b")
    public void aFullMeterAnswersAnotherDomainWithIt(GameTestHelper h) {
        floor(h);
        TrainingDummy m = miwa(h, 4, 7), g = dummy(h, 10, 7);
        CharacterService.assign(g, Characters.get("gojo"));
        h.startSequence().thenIdle(3).thenExecute(() -> {
            DomainInstance v = DomainManager.expand(g, UnlimitedVoid.INSTANCE);
            DomainCounter.opening(g, UnlimitedVoid.INSTANCE);
            press(m, AbilitySlot.ULTIMATE);
            DomainInstance mine = DomainManager.ownedBy(m);
            h.assertTrue(mine != null && mine.definition == StillMoon.INSTANCE, "G answers it with hers");
            h.assertTrue(v.clash() != null && v.clashingWith() == mine, "and they clash");
            h.assertTrue(Casters.get(m).awakening() <= 0.01f && !Casters.get(m).isAwakened(), "for the whole meter");
            DomainManager.cancel(mine, DomainInstance.EndReason.CANCELLED);
            DomainManager.cancel(v, DomainInstance.EndReason.CANCELLED);
        }).thenIdle(60).thenSucceed();
    }

    @GameTest(maxTicks = 200, padding = 40, environment = "jjk-test:miwa_moon_c")
    public void beingThrownAboutIsNotMoving(GameTestHelper h) {
        floor(h);
        TrainingDummy m = miwa(h, 7, 7), t = dummy(h, 7, 9);
        t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        t.setHealth(1000);
        DomainInstance[] d = {null};
        float[] blow = {0};
        h.startSequence().thenIdle(3).thenExecute(() -> d[0] = DomainManager.expand(m, StillMoon.INSTANCE))
                .thenWaitUntil(() -> h.assertTrue(d[0].phase() == DomainInstance.Phase.ACTIVE && d[0].activeAge() > MiwaCombat.cfg().stillGrace + 2, "open"))
                .thenExecute(() -> {
                    dev.rick.jjk.core.combat.HitResolver.resolve(dev.rick.jjk.core.combat.Hit.builder(m, "test_blow").damage(5).hitstun(20)
                            .knockback(dev.rick.jjk.core.combat.Knockback.set(new Vec3(0, 0.1, 0.5))).build(), t);
                    blow[0] = t.getHealth();
                    h.assertTrue(blow[0] < 1000, "her blow lands on someone who won't move");
                })
                .thenIdle(16)
                .thenExecute(() -> {
                    h.assertTrue(t.getHealth() >= blow[0], "and being knocked back by it isn't moving (" + t.getHealth() + " of " + blow[0] + ")");
                    DomainManager.cancel(d[0], DomainInstance.EndReason.CANCELLED);
                }).thenIdle(50).thenSucceed();
    }
}
