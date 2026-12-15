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
import dev.rick.jjk.miwa.PassingCutAbility;
import dev.rick.jjk.miwa.SimpleDomainAbility;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Kasumi Miwa (New Shadow Style): the stance and its release, the Perfect Draw on someone entering, the branches from
 * the stance (Passing Cut, Piercing Flurry, Scabbard Lure), the parry and its free follow-up, a whiffed parry, the
 * stance breaking under a stun, and off-stance hits taking time off the stance's cooldown.
 */
public class MiwaGameTests {
    private static void floor(GameTestHelper h, int size) {
        JJKConfig.get().general.autoAssignGojo = false;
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 20, batch = "pad8_MiwaGameTests_herKitIsBoundAndTheAwakeningKeyIsEmpty")
    public void herKitIsBoundAndTheAwakeningKeyIsEmpty(GameTestHelper h) {
        floor(h, 6);
        TrainingDummy m = miwa(h, 2, 2, null);
        AbilityCaster c = Casters.get(m);
        Gt.assertValueEqual(h, c.character().id, MiwaCharacter.ID, "New Shadow Style assigned");
        AbilitySlot[] slots = {AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4, AbilitySlot.SKILL_5};
        String[] ids = {"scabbard", "simple_domain", "passing_cut", "piercing_flurry", "iai_step"};
        for (int i = 0; i < slots.length; i++) Gt.assertValueEqual(h, c.ability(slots[i]).id, ids[i], "slot " + slots[i]);
        h.assertTrue(c.ability(AbilitySlot.ULTIMATE) == null, "G is empty");
        double base = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).getBaseValue();
        h.assertTrue(Math.abs(m.getMaxHealth() - base * 0.9) < 0.01, "90% health (" + m.getMaxHealth() + " of " + base + ")");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_releasingTheStanceCutsInsideTheCircleOnly")
    public void releasingTheStanceCutsInsideTheCircleOnly(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy in = dummy(h, 4.5, 6.0);
        TrainingDummy out = dummy(h, 4.5, 11.5);
        TrainingDummy m = miwa(h, 4.5, 4.5, in);
        float inHp = in.getHealth(), outHp = out.getHealth();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance (" + Casters.get(m).lastRefusal + ")");
        h.runAfterDelay(4, () -> {
            h.assertTrue(SimpleDomainAbility.stance(m) != null, "holding the stance");
            release(m, AbilitySlot.SKILL_2);
        });
        h.runAfterDelay(24, () -> {
            h.assertTrue(in.getHealth() < inHp - 4f, "the one inside was cut (" + (inHp - in.getHealth()) + ")");
            Gt.assertValueEqual(h, out.getHealth(), outHp, "the one outside wasn't");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_2) > 100, "the stance's cooldown started when it ended");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 80, batch = "pad8_MiwaGameTests_aPerfectDrawOnSomeoneEnteringHitsHarder")
    public void aPerfectDrawOnSomeoneEnteringHitsHarder(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 12.5);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        AtomicReference<SimpleDomainAbility.Instance> stance = new AtomicReference<>();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(30, () -> {
            stance.set(SimpleDomainAbility.stance(m));
            // Rushes in: inside the circle in one step.
            t.teleportTo(m.getX(), m.getY(), m.getZ() + 2.0);
        });
        h.runAfterDelay(32, () -> release(m, AbilitySlot.SKILL_2));
        h.runAfterDelay(42, () -> {
            float plain = MiwaCombat.cfg().drawDamageMin;
            float dealt = hp - t.getHealth();
            h.assertTrue(stance.get() != null && stance.get().wasPerfect(), "a Perfect Draw");
            h.assertTrue(dealt >= plain * 1.8f, "double the full circle's cut (" + dealt + ")");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_passingCutGoesThroughAndTheCutLandsABeatLater")
    public void passingCutGoesThroughAndTheCutLandsABeatLater(GameTestHelper h) {
        floor(h, 14);
        // Kept near the plot's corner: she ends up behind the target, still inside the plot's ticking chunks.
        TrainingDummy t = dummy(h, 4.5, 2.5);
        TrainingDummy m = miwa(h, 4.5, 0.5, t);
        float hp = t.getHealth();
        Vec3 start = m.position();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(3, () -> h.assertTrue(press(m, AbilitySlot.SKILL_3), "Passing Cut from the stance (" + Casters.get(m).lastRefusal + ")"));
        h.runAfterDelay(7, () -> {
            h.assertTrue(Casters.get(m).cast() instanceof PassingCutAbility.Instance p && p.passed(), "she passed through");
            h.assertTrue(m.getZ() > t.getZ() + 0.5, "she stands behind them (" + m.position() + " vs " + t.position() + ")");
            Gt.assertValueEqual(h, t.getHealth(), hp, "the cut hasn't landed yet");
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(t.getHealth() < hp - 5f, "the cut caught up (" + (hp - t.getHealth()) + ")");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_2) > 0 && Casters.get(m).cooldown(AbilitySlot.SKILL_3) > 0,
                    "the branch ended the stance (both on cooldown)");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_theParryNegatesABlowAndMakesTheFollowUpFree")
    public void theParryNegatesABlowAndMakesTheFollowUpFree(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy a = dummy(h, 4.5, 6.5);
        TrainingDummy m = miwa(h, 4.5, 4.5, a);
        float hp = m.getHealth();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(3, () -> tap(m, AbilitySlot.SKILL_5));
        h.runAfterDelay(5, () -> HitResolver.resolve(Hit.builder(a, "test_blow").type(ModDamageTypes.MELEE).damage(6f).tag(AttackTag.MELEE)
                .origin(a.getEyePosition()).hitstun(10).build(), m));
        h.runAfterDelay(7, () -> {
            Gt.assertValueEqual(h, m.getHealth(), hp, "the blow was parried");
            h.assertTrue(Combat.has(a, CombatStatus.GUARD_BROKEN), "the attacker is staggered");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_5) > 100, "R's full cooldown");
            h.assertTrue(press(m, AbilitySlot.SKILL_3), "the free follow-up (" + Casters.get(m).lastRefusal + ")");
            h.assertTrue(Casters.get(m).cast() instanceof PassingCutAbility.Instance, "Passing Cut on the attacker");
            Gt.assertValueEqual(h, Casters.get(m).cooldown(AbilitySlot.SKILL_3), 0, "free: no cooldown started");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_aWhiffedParryKeepsTheStanceAndCostsOnlyR")
    public void aWhiffedParryKeepsTheStanceAndCostsOnlyR(GameTestHelper h) {
        floor(h, 8);
        TrainingDummy m = miwa(h, 3.5, 3.5, null);
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(3, () -> tap(m, AbilitySlot.SKILL_5));
        h.runAfterDelay(3 + MiwaCombat.cfg().parryTicks + 3, () -> {
            h.assertTrue(SimpleDomainAbility.stance(m) != null, "still in the stance");
            int cd = Casters.get(m).cooldown(AbilitySlot.SKILL_5);
            h.assertTrue(cd > 0 && cd <= MiwaCombat.cfg().parryWhiffCooldown, "R's short cooldown (" + cd + ")");
            release(m, AbilitySlot.SKILL_2);
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 80, batch = "pad8_MiwaGameTests_scabbardLurePullsThemIntoTheCircleAndTheStanceStays")
    public void scabbardLurePullsThemIntoTheCircleAndTheStanceStays(GameTestHelper h) {
        floor(h, 16);
        // Kept near the plot's corner, inside its ticking chunks.
        TrainingDummy t = dummy(h, 1.5, 6.5);
        TrainingDummy m = miwa(h, 1.5, 0.5, t);
        AtomicBoolean seen = new AtomicBoolean();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(3, () -> {
            face(m, t.getBoundingBox().getCenter());
            h.assertTrue(press(m, AbilitySlot.SKILL_1), "Scabbard Lure (" + Casters.get(m).lastRefusal + ")");
        });
        h.succeedWhen(() -> {
            SimpleDomainAbility.Instance s = SimpleDomainAbility.stance(m);
            h.assertTrue(s != null, "the stance stayed up");
            double d = Math.hypot(t.getX() - m.getX(), t.getZ() - m.getZ());
            h.assertTrue(d <= s.radius() + 0.3, "pulled inside the circle (" + d + " vs " + s.radius() + "; hp " + t.getHealth() + ", overlays "
                    + Casters.get(m).overlays().size() + ", scabbard " + Casters.get(m).cooldown(AbilitySlot.SKILL_1) + ")");
            if (!seen.getAndSet(true)) release(m, AbilitySlot.SKILL_2);
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100, batch = "pad8_MiwaGameTests_piercingFlurryEndsKickingThemOffTheBlade")
    public void piercingFlurryEndsKickingThemOffTheBlade(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 4.5, 6.3);
        TrainingDummy m = miwa(h, 4.5, 4.5, t);
        float hp = t.getHealth();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(3, () -> h.assertTrue(press(m, AbilitySlot.SKILL_4), "Piercing Flurry (" + Casters.get(m).lastRefusal + ")"));
        h.runAfterDelay(50, () -> {
            double moved = t.position().distanceTo(new Vec3(m.getX(), t.getY(), m.getZ()));
            h.assertTrue(hp - t.getHealth() > 8f, "the impaling thrust and the kick landed (" + (hp - t.getHealth()) + ")");
            h.assertTrue(moved > 3.5, "kicked off the blade, away from her (" + moved + ")");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_offStanceHitsTakeTimeOffTheStancesCooldown")
    public void offStanceHitsTakeTimeOffTheStancesCooldown(GameTestHelper h) {
        floor(h, 14);
        // Kept near the plot's corner: she ends up behind the target, still inside the plot's ticking chunks.
        TrainingDummy t = dummy(h, 4.5, 3.5);
        TrainingDummy m = miwa(h, 4.5, 0.5, t);
        AbilityCaster c = Casters.get(m);
        c.startCooldown(AbilitySlot.SKILL_2, MiwaCharacter.BASE, 200);
        int before = c.cooldown(AbilitySlot.SKILL_2);
        h.assertTrue(press(m, AbilitySlot.SKILL_3), "off-stance Passing Cut (" + c.lastRefusal + ")");
        h.runAfterDelay(20, () -> {
            int now = c.cooldown(AbilitySlot.SKILL_2);
            h.assertTrue(now <= before - 20 - MiwaCombat.cfg().refundPassing + 2, "refunded (" + before + " -> " + now + ")");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 40, batch = "pad8_MiwaGameTests_aStunBreaksTheStance")
    public void aStunBreaksTheStance(GameTestHelper h) {
        floor(h, 8);
        TrainingDummy m = miwa(h, 3.5, 3.5, null);
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(4, () -> Statuses.apply(m, CombatStatus.HITSTUN, 10));
        h.runAfterDelay(7, () -> {
            h.assertTrue(SimpleDomainAbility.stance(m) == null, "the stance broke");
            h.assertTrue(Casters.get(m).cooldown(AbilitySlot.SKILL_2) > 0, "and its cooldown started");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 40, batch = "pad8_MiwaGameTests_anM1BitesThenDrivesThrough")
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_anM1DrawsTheSwordWhichRestsUntilTheChainLapses")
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_passingCutFromTheStanceLandsAsADelayedMultislash")
    public void passingCutFromTheStanceLandsAsADelayedMultislash(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 2.5);
        TrainingDummy m = miwa(h, 4.5, 0.5, t);
        float hp = t.getHealth();
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "stance");
        h.runAfterDelay(3, () -> h.assertTrue(press(m, AbilitySlot.SKILL_3), "Passing Cut from the stance (" + Casters.get(m).lastRefusal + ")"));
        AtomicReference<Float> afterOpening = new AtomicReference<>();
        h.runAfterDelay(13, () -> afterOpening.set(hp - t.getHealth()));
        h.runAfterDelay(35, () -> {
            float total = hp - t.getHealth();
            h.assertTrue(total > afterOpening.get() + 2f, "the slashes kept landing after the opening cut (" + afterOpening.get() + " -> " + total + ")");
            h.assertTrue(total >= 9f, "the multislash adds up to the full cut (" + total + ")");
            h.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 60, batch = "pad8_MiwaGameTests_anAirM1NearAFoeLocksThemBothInTheAir")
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 30, batch = "pad8_MiwaGameTests_anAirM1AtAGroundedFoeDoesNotLock")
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
}
