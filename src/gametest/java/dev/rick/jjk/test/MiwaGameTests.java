package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.miwa.MiwaCharacter;
import dev.rick.jjk.miwa.MiwaCombat;
import dev.rick.jjk.miwa.MiwaState;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Kasumi Miwa (New Shadow Style), the overhauled kit (docs/MIWA_MOVESET.md): both movesets on the four keys, Batto Circle
 * (entering, leaving, lapsing, breaking, its Simple Domain against a sure-hit), every move's hits and movement, the
 * hit-confirm gates (a dodged opening cut ends Crosscut Pursuit and Batto Rush), the true Perfect Draw read at the press,
 * the parry and its free follow-up, the refund, and the M1s.
 */
public class MiwaGameTests {
    private static void floor(GameTestHelper h, int size) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -2, -2, size, size);
        for (int x = -2; x < size; x++) for (int z = -2; z < size; z++) {
            h.setBlock(x, 0, z, Blocks.STONE);
            // The plot's own barrier ring would stop the scabbard and the kicks.
            for (int y = 1; y < 8; y++) if (h.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).is(Blocks.BARRIER)) h.setBlock(x, y, z, Blocks.AIR);
        }
    }

    private static TrainingDummy dummy(GameTestHelper h, double x, double z) {
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(x, 1, z));
        d.setMode(TrainingDummy.Mode.STAND);
        d.setAutoHeal(false);
        return d;
    }

    /** Miwa (real cooldowns: they are what several tests check), facing {@code face}. */
    private static TrainingDummy miwa(GameTestHelper h, double x, double z, LivingEntity face) {
        TrainingDummy d = dummy(h, x, z);
        d.setOnGround(true);
        CharacterService.assign(d, Characters.get(MiwaCharacter.ID));
        AbilityCaster c = Casters.get(d);
        c.setNoCost(false);
        c.setEnergy(c.maxEnergy());
        if (face != null) face(d, face.getBoundingBox().getCenter());
        return d;
    }

    private static void face(LivingEntity e, Vec3 target) {
        Vec3 d = target.subtract(e.getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
        e.setXRot(pitch);
    }

    private static boolean press(LivingEntity e, AbilitySlot slot) {
        return Casters.get(e).input(slot, true, 0, 0, null);
    }

    private static void release(LivingEntity e, AbilitySlot slot) {
        Casters.get(e).input(slot, false, 0, 0, null);
    }

    private static void tap(LivingEntity e, AbilitySlot slot) {
        press(e, slot);
        release(e, slot);
    }


    private static String cast(LivingEntity m) {
        var c = Casters.get(m).cast();
        return c == null || c.isFinished() ? "" : c.ability.id;
    }

    /** Enters Batto Circle and waits out the plant. */
    private static void enter(GameTestHelper h, LivingEntity m) {
        h.assertTrue(press(m, AbilitySlot.SKILL_5), "Batto Circle (" + Casters.get(m).lastRefusal + ")");
    }

    @GameTest(maxTicks = 30, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void bothMovesetsAreBoundOnTheSameKeys(GameTestHelper h) {
        floor(h, 6);
        TrainingDummy m = miwa(h, 2, 2, null);
        AbilityCaster c = Casters.get(m);
        h.assertValueEqual(c.character().id, MiwaCharacter.ID, "New Shadow Style assigned");
        AbilitySlot[] slots = {AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4, AbilitySlot.SKILL_5};
        String[] base = {"three_beat", "evening_moon", "piercing_advance", "crosscut_pursuit", "batto_circle"};
        String[] batto = {"perfect_draw", "batto_parry", "rising_moon", "batto_rush", "batto_circle"};
        for (int i = 0; i < slots.length; i++) h.assertValueEqual(c.ability(slots[i]).id, base[i], "slot " + slots[i]);
        h.assertValueEqual(c.ability(AbilitySlot.ULTIMATE).id, "absolute_batto", "G");
        h.assertValueEqual(c.maxEnergy(), 0f, "no cursed energy");
        double hp = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).getBaseValue();
        h.assertTrue(Math.abs(m.getMaxHealth() - hp * 0.9) < 0.01, "90% health");
        enter(h, m);
        h.runAfterDelay(2, () -> {
            h.assertValueEqual(c.mode(), MiwaCharacter.BATTO, "the stance's moveset");
            for (int i = 0; i < slots.length; i++) h.assertValueEqual(c.ability(slots[i]).id, batto[i], "stance slot " + slots[i]);
            h.assertTrue(Combat.has(m, CombatStatus.BATTO), "synced for clients (the circle, the stance pose)");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void pressingRAgainLeavesTheStanceAndStartsItsCooldown(GameTestHelper h) {
        floor(h, 6);
        TrainingDummy m = miwa(h, 2, 2, null);
        enter(h, m);
        h.runAfterDelay(4, () -> h.assertValueEqual(Casters.get(m).cooldown(AbilitySlot.SKILL_5, MiwaCharacter.BASE), 0,
                "no cooldown while it is up"));
        h.runAfterDelay(12, () -> {
            h.assertTrue(MiwaState.of(m).batto, "still up");
            press(m, AbilitySlot.SKILL_5);
            h.assertFalse(MiwaState.of(m).batto, "left");
            h.assertFalse(Combat.has(m, CombatStatus.BATTO), "status cleared");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_5) > 150, "its cooldown started as it ended");
            h.assertValueEqual(Casters.get(m).mode(), MiwaCharacter.BASE, "back to the normal moveset");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void inTheStanceSheIsRootedAndADashLeavesIt(GameTestHelper h) {
        floor(h, 12);
        TrainingDummy m = miwa(h, 4.5, 4.5, null);
        enter(h, m);
        h.runAfterDelay(10, () -> {
            h.assertTrue(m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < 1e-4, "can't walk");
            h.assertTrue(m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH) < 1e-4, "can't jump");
            h.assertTrue(press(m, AbilitySlot.DASH), "a dash (" + Casters.get(m).lastRefusal + ")");
            h.assertFalse(MiwaState.of(m).batto, "left the stance");
        });
        h.runAfterDelay(13, () -> {
            h.assertTrue(m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH) > 0.1, "free again");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 220, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void theStanceLapsesWhenItsTimeRunsOut(GameTestHelper h) {
        floor(h, 6);
        TrainingDummy m = miwa(h, 2, 2, null);
        enter(h, m);
        int end = MiwaCombat.cfg().battoEnterTicks + MiwaCombat.cfg().battoMaxTicks;
        h.runAfterDelay(end - 4, () -> h.assertTrue(MiwaState.of(m).batto, "up until its time is over, with nothing to pay"));
        h.runAfterDelay(end + 4, () -> {
            h.assertFalse(MiwaState.of(m).batto, "lapsed");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_5) > 0, "cooldown started");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void aStunBreaksTheStance(GameTestHelper h) {
        floor(h, 8);
        TrainingDummy m = miwa(h, 3.5, 3.5, null);
        enter(h, m);
        h.runAfterDelay(10, () -> Statuses.apply(m, CombatStatus.HITSTUN, 10));
        h.runAfterDelay(13, () -> {
            h.assertFalse(MiwaState.of(m).batto, "the stance broke");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_5) > 0, "and its cooldown started");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void asASimpleDomainItTurnsEverySureHitAside(GameTestHelper h) {
        floor(h, 10);
        TrainingDummy a = dummy(h, 6.5, 6.5);
        TrainingDummy m = miwa(h, 3.5, 3.5, null);
        enter(h, m);
        h.runAfterDelay(10, () -> {
            float hp = m.getHealth();
            for (int i = 0; i < 4; i++) {
                HitResolver.resolve(Hit.builder(a, "test_sure_hit").type(ModDamageTypes.SURE_HIT).damage(6f).tag(AttackTag.SURE_HIT, AttackTag.UNBLOCKABLE)
                        .origin(a.getEyePosition()).build(), m);
            }
            h.assertValueEqual(m.getHealth(), hp, "every sure-hit was neutralised");
            h.assertTrue(MiwaState.of(m).batto, "and the circle holds (its time is what a domain wears down)");
            press(m, AbilitySlot.SKILL_5);
            HitResolver.resolve(Hit.builder(a, "test_sure_hit").type(ModDamageTypes.SURE_HIT).damage(6f).tag(AttackTag.SURE_HIT, AttackTag.UNBLOCKABLE)
                    .origin(a.getEyePosition()).build(), m);
            h.assertTrue(m.getHealth() < hp, "without the circle it lands");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void threeBeatFormLandsThreeCutsAndTheLastPopsThemUp(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 6.8);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        int[] at = MiwaCombat.cfg().beatTicks;
        AtomicReference<Float> afterOne = new AtomicReference<>();
        AtomicReference<Vec3> before3 = new AtomicReference<>();
        h.assertTrue(press(m, AbilitySlot.SKILL_1), "Three-Beat Form (" + Casters.get(m).lastRefusal + ")");
        h.runAfterDelay(at[0] - 1, () -> h.assertValueEqual(t.getHealth(), hp, "nothing before the first beat"));
        h.runAfterDelay(at[0] + 1, () -> afterOne.set(hp - t.getHealth()));
        h.runAfterDelay(at[1] + 1, () -> h.assertTrue(hp - t.getHealth() > afterOne.get() + 0.5f, "the second beat is its own hit"));
        h.runAfterDelay(at[2] - 1, () -> {
            before3.set(t.position());
            h.assertTrue(t.distanceTo(m) < 3.2, "the first two keep them in front of her (" + t.distanceTo(m) + ")");
        });
        h.runAfterDelay(at[2] + 10, () -> {
            h.assertTrue(afterOne.get() > 1f, "the first beat landed (" + afterOne.get() + ")");
            h.assertTrue(hp - t.getHealth() > 10f, "all three landed (" + (hp - t.getHealth()) + ")");
            h.assertTrue(t.getY() - before3.get().y > 1.0, "the third lifted them (" + (t.getY() - before3.get().y) + ")");
            h.assertTrue(t.distanceTo(m) < 4.2, "in front of her, not away (" + t.distanceTo(m) + ")");
            h.assertValueEqual(cast(m), "", "and she is free to follow");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void aPerfectDrawPressedAsTheyCrossInIsTheTrueOne(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 4.5, 12.5);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        enter(h, m);
        h.runAfterDelay(20, () -> t.teleportTo(m.getX(), m.getY(), m.getZ() + 2.6));
        h.runAfterDelay(23, () -> {
            face(m, t.getBoundingBox().getCenter());
            h.assertTrue(press(m, AbilitySlot.SKILL_1), "Perfect Draw (" + Casters.get(m).lastRefusal + ")");
        });
        h.runAfterDelay(23 + MiwaCombat.cfg().perfectStill + 4, () -> {
            float dealt = hp - t.getHealth();
            h.assertTrue(dealt >= MiwaCombat.cfg().truePerfectDamage * 0.9f, "the true draw's damage (" + dealt + ")");
            h.assertFalse(MiwaState.of(m).batto, "the draw ended the stance");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_5, MiwaCharacter.BASE) > 0, "and its cooldown started");
        });
        h.runAfterDelay(23 + MiwaCombat.cfg().perfectStill + 12, () -> {
            h.assertTrue(Combat.has(t, CombatStatus.KNOCKDOWN), "the true draw knocks them down");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void aPerfectDrawOnSomeoneAlreadyInsideIsThePlainOne(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 7.0);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        enter(h, m);
        h.runAfterDelay(20, () -> h.assertTrue(press(m, AbilitySlot.SKILL_1), "Perfect Draw (" + Casters.get(m).lastRefusal + ")"));
        h.runAfterDelay(20 + MiwaCombat.cfg().perfectStill + 1, () -> h.assertValueEqual(t.getHealth(), hp, "the still beat: nothing yet"));
        h.runAfterDelay(20 + MiwaCombat.cfg().perfectStill + 6, () -> {
            float dealt = hp - t.getHealth();
            h.assertTrue(dealt > 4f && dealt < MiwaCombat.cfg().truePerfectDamage * 0.85f, "the plain draw (" + dealt + ")");
            h.assertFalse(Combat.has(t, CombatStatus.KNOCKDOWN), "no knockdown");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void piercingAdvanceReallyTravelsAndStrikesOnce(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 2.5, 7.5);
        TrainingDummy m = miwa(h, 2.5, 1.5, t);
        float hp = t.getHealth();
        Vec3 start = m.position();
        h.assertTrue(press(m, AbilitySlot.SKILL_3), "Piercing Advance (" + Casters.get(m).lastRefusal + ")");
        h.runAfterDelay(MiwaCombat.cfg().advanceWindup - 1, () -> h.assertTrue(m.position().distanceTo(start) < 0.3, "the coil: rooted"));
        h.runAfterDelay(MiwaCombat.cfg().advanceWindup + MiwaCombat.cfg().advanceLungeTicks + 3, () -> {
            h.assertTrue(m.position().distanceTo(start) > 3.0, "her body travelled (" + m.position().distanceTo(start) + ")");
            float dealt = hp - t.getHealth();
            h.assertTrue(dealt > 3f && dealt < MiwaCombat.cfg().advanceDamage * 1.6f, "one thrust, struck once (" + dealt + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void risingMoonLaunchesThemStraightUp(GameTestHelper h) {
        floor(h, 12);
        TrainingDummy t = dummy(h, 4.5, 6.8);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        double y0 = t.getY();
        enter(h, m);
        h.runAfterDelay(10, () -> h.assertTrue(press(m, AbilitySlot.SKILL_3), "Rising Moon (" + Casters.get(m).lastRefusal + ")"));
        h.runAfterDelay(10 + MiwaCombat.cfg().risingWindup + 5, () -> {
            h.assertTrue(t.getY() > y0 + 1.2, "launched (" + (t.getY() - y0) + ")");
            h.assertFalse(MiwaState.of(m).batto, "the draw ended the stance");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_5, MiwaCharacter.BASE) > 0, "and its cooldown started");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void crosscutPursuitClosesInPivotsAndFinishesHardest(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 4.5, 9.0);
        TrainingDummy m = miwa(h, 4.5, 4.0, t);
        float hp = t.getHealth();
        int[] at = MiwaCombat.cfg().crosscutTicks;
        AtomicReference<Float> two = new AtomicReference<>();
        AtomicReference<Vec3> side = new AtomicReference<>();
        h.assertTrue(press(m, AbilitySlot.SKILL_4), "Crosscut Pursuit (" + Casters.get(m).lastRefusal + ")");
        h.runAfterDelay(at[0] + 1, () -> h.assertTrue(hp - t.getHealth() > 1f, "cut 1 on arrival (" + (hp - t.getHealth()) + ")"));
        h.runAfterDelay(at[1] + 1, () -> {
            two.set(hp - t.getHealth());
            side.set(m.position().subtract(t.position()));
        });
        h.runAfterDelay(at[2] + 8, () -> {
            Vec3 approach = new Vec3(0, 0, -1);
            Vec3 s = side.get();
            double ang = Math.toDegrees(Math.acos(Mth.clamp((s.x * approach.x + s.z * approach.z) / Math.max(1e-3, Math.hypot(s.x, s.z)), -1, 1)));
            h.assertTrue(ang > 100, "she went through them (" + Math.round(ang) + " deg from where she came in)");
            float third = hp - t.getHealth() - two.get();
            h.assertTrue(third > two.get() * 0.6f, "the finisher is the biggest blow (" + two.get() + " then " + third + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void aDodgedOpeningCutEndsThePursuit(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 4.5, 7.5);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        Statuses.apply(t, CombatStatus.EVADING, 60);
        h.assertTrue(press(m, AbilitySlot.SKILL_4), "Crosscut Pursuit");
        int[] at = MiwaCombat.cfg().crosscutTicks;
        h.runAfterDelay(at[0] + MiwaCombat.cfg().crosscutEndTicks + 2, () -> {
            h.assertValueEqual(t.getHealth(), hp, "nothing landed");
            h.assertValueEqual(cast(m), "", "it broke off into its recovery, not swinging on (would run to " + (at[2] + MiwaCombat.cfg().crosscutEndTicks) + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void battoRushSpendsTheStanceAndTheCutsOpenAfterTheNoto(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 4.5, 8.5);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        AtomicReference<Float> atFinisher = new AtomicReference<>();
        AtomicReference<Vec3> held = new AtomicReference<>();
        enter(h, m);
        h.runAfterDelay(10, () -> {
            h.assertTrue(press(m, AbilitySlot.SKILL_4), "Batto Rush (" + Casters.get(m).lastRefusal + ")");
            h.assertFalse(MiwaState.of(m).batto, "the stance is spent on it");
        });
        h.runAfterDelay(10 + cfg.rushPrep - 1, () -> h.assertValueEqual(t.getHealth(), hp, "the preparation: nothing yet"));
        h.runAfterDelay(10 + cfg.rushFinisherTick + 1, () -> {
            atFinisher.set(hp - t.getHealth());
            held.set(t.position());
            h.assertTrue(atFinisher.get() > 4f, "the passes and the finisher landed (" + atFinisher.get() + ")");
        });
        h.runAfterDelay(10 + cfg.rushFinisherTick + cfg.rushDelay - 1, () ->
                h.assertTrue(t.position().distanceTo(held.get()) < 0.6, "held where she cut them until the noto"));
        h.runAfterDelay(10 + cfg.rushFinisherTick + cfg.rushDelay + 6, () -> {
            float total = hp - t.getHealth();
            h.assertTrue(total > atFinisher.get() + 2f, "then the delayed cuts opened (" + atFinisher.get() + " -> " + total + ")");
            h.assertTrue(t.position().distanceTo(held.get()) > 1.0, "and threw them (" + t.position().distanceTo(held.get()) + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void battoRushBreaksOffWhenTheFirstCutFindsNothing(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 4.5, 8.0);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        enter(h, m);
        h.runAfterDelay(10, () -> {
            Statuses.apply(t, CombatStatus.EVADING, 60);
            h.assertTrue(press(m, AbilitySlot.SKILL_4), "Batto Rush");
        });
        h.runAfterDelay(10 + cfg.rushFinisherTick + cfg.rushDelay + 4, () -> {
            h.assertValueEqual(t.getHealth(), hp, "nothing landed, no delayed reaction");
            h.assertValueEqual(cast(m), "", "broken off");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void theParryNegatesABlowAndMakesTheFollowUpFree(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy a = dummy(h, 4.5, 6.5);
        TrainingDummy m = miwa(h, 4.5, 4.5, a);
        float hp = m.getHealth();
        enter(h, m);
        h.runAfterDelay(10, () -> h.assertTrue(press(m, AbilitySlot.SKILL_2), "the parry (" + Casters.get(m).lastRefusal + ")"));
        h.runAfterDelay(12, () -> HitResolver.resolve(Hit.builder(a, "test_blow").type(ModDamageTypes.MELEE).damage(6f).tag(AttackTag.MELEE)
                .origin(a.getEyePosition()).hitstun(10).build(), m));
        h.runAfterDelay(14, () -> {
            h.assertValueEqual(m.getHealth(), hp, "the blow was parried");
            h.assertTrue(Combat.has(a, CombatStatus.GUARD_BROKEN), "the attacker is staggered");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_2) > 100, "2's full cooldown");
            h.assertTrue(press(m, AbilitySlot.SKILL_3), "the free follow-up (" + Casters.get(m).lastRefusal + ")");
            h.assertValueEqual(cast(m), "rising_moon", "Rising Moon on the attacker");
            h.assertValueEqual(Casters.get(m).cooldown(AbilitySlot.SKILL_3), 0, "free: no cooldown started");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void aWhiffedParryKeepsTheStanceAndCostsOnlyTwo(GameTestHelper h) {
        floor(h, 8);
        TrainingDummy m = miwa(h, 3.5, 3.5, null);
        enter(h, m);
        h.runAfterDelay(10, () -> press(m, AbilitySlot.SKILL_2));
        h.runAfterDelay(10 + MiwaCombat.cfg().parryTicks + 3, () -> {
            h.assertTrue(MiwaState.of(m).batto, "still in the stance");
            int cd = Casters.get(m).cooldown(AbilitySlot.SKILL_2);
            h.assertTrue(cd > 0 && cd <= MiwaCombat.cfg().parryWhiffCooldown, "2's short cooldown (" + cd + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void offStanceFinishersTakeTimeOffTheStancesCooldown(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 6.8);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        AbilityCaster c = Casters.get(m);
        c.startCooldown(AbilitySlot.SKILL_5, MiwaCharacter.BASE, 200);
        int before = c.cooldown(AbilitySlot.SKILL_5);
        h.assertTrue(press(m, AbilitySlot.SKILL_1), "Three-Beat Form (" + c.lastRefusal + ")");
        int end = MiwaCombat.cfg().beatTicks[2] + 2;
        h.runAfterDelay(end, () -> {
            int now = c.cooldown(AbilitySlot.SKILL_5);
            h.assertTrue(now <= before - end - MiwaCombat.cfg().refundBeat + 2, "refunded (" + before + " -> " + now + ")");
            h.succeed();
        });
    }

    /** Evening Moon in front of them: nothing at the flash, the cut on the click, and they are left open. */
    @GameTest(maxTicks = 60, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void eveningMoonCutsOnTheClickAndLeavesThemOpen(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 8.0);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "Evening Moon (" + Casters.get(m).lastRefusal + ")");
        h.assertValueEqual(cast(m), "evening_moon", "2");
        int click = MiwaCombat.cfg().moonClickTick;
        h.runAfterDelay(click - 1, () -> {
            h.assertValueEqual(t.getHealth(), hp, "nothing yet at the flash");
            h.assertFalse(Combat.has(m, CombatStatus.KATANA), "the sword is never out of its scabbard");
        });
        h.runAfterDelay(click + 2, () -> h.assertTrue(t.getHealth() < hp, "the cut lands on the click"));
        // She is free again while they are still staggered: 1 or 3 follows.
        h.runAfterDelay(MiwaCombat.cfg().moonHitEnd + 3, () -> {
            h.assertTrue(cast(m).isEmpty(), "she is free (" + cast(m) + ")");
            h.assertTrue(Combat.has(t, CombatStatus.HITSTUN), "they are still open");
            h.assertTrue(press(m, AbilitySlot.SKILL_1), "Three-Beat Form follows (" + Casters.get(m).lastRefusal + ")");
            h.succeed();
        });
    }

    /** It comes in under a guard: two of them break one, and a miss keeps her down longer than a hit. */
    @GameTest(maxTicks = 90, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void eveningMoonWearsAGuardAndAMissLeavesHerDown(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 8.0);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        CharacterService.assign(t, Characters.get(MiwaCharacter.ID));
        TrainingDummy alone = miwa(h, 12.5, 2.5, null);
        Vec3 face = m.position().subtract(t.position());
        t.setYRot((float) Math.toDegrees(Math.atan2(-face.x, face.z)));
        t.setYHeadRot(t.getYRot());
        h.assertTrue(Casters.get(t).input(AbilitySlot.GUARD, true, 0, 0, null), "guard up");
        float hp = t.getHealth();
        h.runAfterDelay(8, () -> {
            press(m, AbilitySlot.SKILL_2);
            press(alone, AbilitySlot.SKILL_2);
        });
        h.runAfterDelay(8 + MiwaCombat.cfg().moonClickTick + 2, () -> {
            h.assertValueEqual(t.getHealth(), hp, "the guard held it");
            int worn = Combat.state(t).guardHitsTaken();
            h.assertTrue(worn >= MiwaCombat.cfg().moonGuardDamage, "but it is badly worn (" + worn + ")");
        });
        h.runAfterDelay(8 + MiwaCombat.cfg().moonHitEnd + 3, () -> h.assertValueEqual(cast(alone), "evening_moon", "a miss: still down in the crouch"));
        h.runAfterDelay(8 + MiwaCombat.cfg().moonMissEnd + 3, () -> {
            h.assertTrue(cast(alone).isEmpty(), "up again");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void anM1BitesThenDrivesThrough(GameTestHelper h) {
        floor(h, 8);
        TrainingDummy t = dummy(h, 3.5, 4.5);
        TrainingDummy m = miwa(h, 3.5, 2.5, t);
        AtomicReference<Vec3> pushed = new AtomicReference<>();
        h.runAfterDelay(3, () -> {
            HitResolver.resolve(Hit.builder(m, "miwa_light_1").type(ModDamageTypes.MELEE).damage(4f).tag(AttackTag.MELEE)
                    .origin(m.getEyePosition()).knockback(dev.rick.jjk.core.combat.Knockback.set(new Vec3(0, 0.3, 0.6)))
                    .hitstun(10).fx("miwa_hit_light", 1f).build(), t);
            pushed.set(t.position());
            // The blade has met resistance: both held, the push waiting.
            h.assertTrue(dev.rick.jjk.core.fx.BlackFlash.held(t), "the blow bites (held)");
            h.assertTrue(t.getDeltaMovement().lengthSqr() < 1e-6, "its knockback waits");
        });
        h.runAfterDelay(3 + MiwaCombat.cfg().biteTicks + 4, () -> {
            h.assertFalse(dev.rick.jjk.core.fx.BlackFlash.held(t), "then lets go");
            h.assertTrue(t.position().distanceTo(pushed.get()) > 0.3, "and drives them off (" + t.position().distanceTo(pushed.get()) + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void anM1DrawsTheSwordWhichRestsUntilTheChainLapses(GameTestHelper h) {
        floor(h, 8);
        TrainingDummy m = miwa(h, 3.5, 3.5, null);
        h.assertFalse(Combat.has(m, CombatStatus.KATANA), "sheathed to start");
        h.runAfterDelay(2, () -> {
            dev.rick.jjk.core.combat.melee.MeleeSystem.light(m, Casters.get(m), 0, -1);
            h.assertTrue(Combat.has(m, CombatStatus.KATANA), "the first M1 draws it");
        });
        h.runAfterDelay(2 + 12, () -> h.assertTrue(Combat.has(m, CombatStatus.KATANA), "it rests where the swing ended, still out"));
        h.runAfterDelay(2 + JJKConfig.get().melee.chainResetTicks + 8, () -> {
            h.assertFalse(Combat.has(m, CombatStatus.KATANA), "the chain lapsed: slid home");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void anAirM1NearAFoeLocksThemBothInTheAir(GameTestHelper h) {
        floor(h, 10);
        TrainingDummy t = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3.5, 5, 6.0));
        t.setMode(TrainingDummy.Mode.STAND);
        t.setAutoHeal(false);
        TrainingDummy m = miwa(h, 3.5, 3.5, t);
        m.teleportTo(m.getX(), t.getY(), m.getZ());
        face(m, t.getBoundingBox().getCenter());
        AtomicReference<Double> y0 = new AtomicReference<>();
        h.runAfterDelay(1, () -> {
            dev.rick.jjk.core.combat.melee.MeleeSystem.light(m, Casters.get(m), dev.rick.jjk.core.net.MeleeInputPayload.FLAG_AIRBORNE, -1);
            h.assertTrue(dev.rick.jjk.core.combat.melee.MeleeAirLock.locked(Casters.get(m)), "the air M1 locked onto them");
            h.assertTrue(m.distanceTo(t) < 2.6, "snapped in front of them (" + m.distanceTo(t) + ")");
            y0.set(m.getY());
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(Math.abs(m.getY() - y0.get()) < 0.4, "she hangs there (" + (m.getY() - y0.get()) + ")");
            h.assertTrue(Math.abs(t.getY() - y0.get()) < 0.6, "and so do they (" + (t.getY() - y0.get()) + ")");
        });
        h.runAfterDelay(34, () -> {
            h.assertFalse(dev.rick.jjk.core.combat.melee.MeleeAirLock.locked(Casters.get(m)), "with no more swings it lets go");
            h.assertTrue(m.getY() < y0.get() - 0.5, "and she falls as usual (" + (m.getY() - y0.get()) + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 30, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void anAirM1AtAGroundedFoeDoesNotLock(GameTestHelper h) {
        floor(h, 10);
        TrainingDummy t = dummy(h, 3.5, 6.0);
        TrainingDummy m = miwa(h, 3.5, 3.5, t);
        m.teleportTo(m.getX(), m.getY() + 1.5, m.getZ());
        h.runAfterDelay(4, () -> {
            h.assertTrue(t.onGround(), "they stand on the ground");
            face(m, t.getBoundingBox().getCenter());
            dev.rick.jjk.core.combat.melee.MeleeSystem.light(m, Casters.get(m), dev.rick.jjk.core.net.MeleeInputPayload.FLAG_AIRBORNE, -1);
            h.assertFalse(dev.rick.jjk.core.combat.melee.MeleeAirLock.locked(Casters.get(m)), "a jump at a grounded foe doesn't lock");
            h.succeed();
        });
    }

    /** One move after another as soon as she is free: each of them has to land on someone who never got out of the last. */
    private static void route(GameTestHelper h, boolean stance, AbilitySlot... keys) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 6.5, 7.4);
        TrainingDummy m = miwa(h, 6.5, 5.0, t);
        if (stance) enter(h, m);
        int[] n = {0}, free = {0};
        boolean[] stunned = {true};
        float[] before = {t.getHealth()};
        h.onEachTick(() -> {
            if (h.getTick() < 14) return;
            if (n[0] > 0 && !cast(m).isEmpty()) {
                // Until the next move's first hit they must still be held by the one before.
                if (n[0] > 1 && t.getHealth() == before[0]) stunned[0] &= Combat.has(t, CombatStatus.HITSTUN) || Combat.has(t, CombatStatus.LAUNCHED);
                return;
            }
            if (n[0] > 0) h.assertTrue(t.getHealth() < before[0], "move " + n[0] + " of the route landed");
            h.assertTrue(stunned[0], "they got out before move " + n[0] + " hit");
            if (n[0] == keys.length) {
                h.succeed();
                return;
            }
            before[0] = t.getHealth();
            face(m, t.getBoundingBox().getCenter());
            h.assertTrue(press(m, keys[n[0]]), "move " + (n[0] + 1) + " (" + Casters.get(m).lastRefusal + ")");
            release(m, keys[n[0]]);
            n[0]++;
        });
    }

    @GameTest(maxTicks = 160, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void eveningMoonOpensThreeBeatWhichOpensCrosscut(GameTestHelper h) {
        route(h, false, AbilitySlot.SKILL_2, AbilitySlot.SKILL_1, AbilitySlot.SKILL_4);
    }

    @GameTest(maxTicks = 160, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void eveningMoonOpensPiercingAdvance(GameTestHelper h) {
        route(h, false, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3);
    }

    @GameTest(maxTicks = 160, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void crosscutCatchesWhoeverRisingMoonLaunched(GameTestHelper h) {
        route(h, true, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4);
    }
}
