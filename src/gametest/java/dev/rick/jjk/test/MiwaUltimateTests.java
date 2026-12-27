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
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.domain.DomainDefinition;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.entity.HollowPurpleEntity;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.miwa.MiwaCharacter;
import dev.rick.jjk.miwa.MiwaCombat;
import dev.rick.jjk.miwa.MiwaState;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Miwa's ultimate, Never Again, and her Simple Domain against a real domain (docs/MIWA_ULTIMATE_PROMPT.md): what holding a
 * domain off costs, everything she turns aside while she waits, the one swing and what waiting is worth, and its price.
 */
public class MiwaUltimateTests {
    private static final String ARENA = "jjk-test:arena20", ENV = "jjk-test:miwa";

    private static void floor(GameTestHelper h, int size) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -2, -2, size, size);
        for (int x = -2; x < size; x++) for (int z = -2; z < size; z++) {
            h.setBlock(x, 0, z, Blocks.STONE);
            for (int y = 1; y < 8; y++) if (h.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).is(Blocks.BARRIER)) h.setBlock(x, y, z, Blocks.AIR);
        }
    }

    private static TrainingDummy dummy(GameTestHelper h, double x, double z) {
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(x, 1, z));
        d.setMode(TrainingDummy.Mode.STAND);
        d.setAutoHeal(false);
        d.setOnGround(true);
        return d;
    }

    private static TrainingDummy miwa(GameTestHelper h, double x, double z, LivingEntity face, float meter) {
        TrainingDummy d = dummy(h, x, z);
        CharacterService.assign(d, Characters.get(MiwaCharacter.ID));
        AbilityCaster c = Casters.get(d);
        c.setNoCost(false);
        c.setAwakening(meter);
        if (face != null) face(d, face.getBoundingBox().getCenter());
        return d;
    }

    private static float full() {
        return JJKConfig.get().awakening.max;
    }

    private static void face(LivingEntity e, Vec3 target) {
        Vec3 d = target.subtract(e.getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
        e.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
    }

    private static boolean press(LivingEntity e, AbilitySlot slot) {
        return Casters.get(e).input(slot, true, 0, 0, null);
    }

    private static void ult(GameTestHelper h, LivingEntity m) {
        h.assertTrue(press(m, AbilitySlot.ULTIMATE), "Never Again (" + Casters.get(m).lastRefusal + ")");
        h.assertTrue(MiwaState.of(m).absolute, "it guards her at once");
    }

    /** The first tick on which she can swing. */
    private static int ready() {
        return MiwaCombat.cfg().absEnterTicks + 1;
    }

    /** From the press to the cut opening. */
    private static int lands() {
        return MiwaCombat.cfg().neverWind + MiwaCombat.cfg().neverStill;
    }

    /** As if she had waited {@code k} (0..1) of it out. */
    private static void waited(LivingEntity m, float k) {
        MiwaState s = MiwaState.of(m);
        long now = m.level().getGameTime();
        s.absSince = now - Math.round(k * MiwaCombat.cfg().absTicks);
        s.absUntil = s.absSince + MiwaCombat.cfg().absTicks + 1;
    }

    private static HitResult blow(LivingEntity a, LivingEntity t, float damage, AttackTag... more) {
        return HitResolver.resolve(Hit.builder(a, "test_blow").damage(damage).tag(AttackTag.MELEE).tag(more).origin(a.getEyePosition()).build(), t);
    }

    /** A real domain's rules in a small open sphere that builds nothing: neighbouring tests stay out of it. */
    private record Small(DomainDefinition of, int ticks) implements DomainDefinition {
        @Override public String id() { return of.id(); }
        @Override public double radius(LivingEntity o) { return 9; }
        @Override public int duration(LivingEntity o) { return ticks; }
        @Override public int formingTicks() { return 2; }
        @Override public boolean closedBarrier() { return false; }
        @Override public void applySureHit(DomainInstance d, LivingEntity t, int n) { of.applySureHit(d, t, n); }
        @Override public void applyWarded(DomainInstance d, LivingEntity t, int n) { of.applyWarded(d, t, n); }
        @Override public void onRelease(DomainInstance d, LivingEntity t) { of.onRelease(d, t); }
    }

    private static DomainInstance voidDomain(LivingEntity owner, int ticks) {
        return DomainManager.expand(owner, new Small(dev.rick.jjk.gojo.UnlimitedVoid.INSTANCE, ticks));
    }

    // --- The ordinary circle in a domain ---

    @GameTest(maxTicks = 140, padding = 8, structure = ARENA, environment = ENV)
    public void unlimitedVoidDoesNothingToHerUntilTheCircleBurnsOut(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy g = dummy(h, 9.5, 9.5), m = miwa(h, 5.5, 5.5, null, 0);
        float hp = m.getHealth();
        h.assertTrue(press(m, AbilitySlot.SKILL_5), "Batto Circle");
        h.runAfterDelay(8, () -> h.assertTrue(voidDomain(g, 400) != null, "the domain opens"));
        int burn = MiwaCombat.cfg().battoMaxTicks / MiwaCombat.cfg().wardBurn;
        h.runAfterDelay(8 + burn - 8, () -> {
            h.assertTrue(MiwaState.of(m).batto, "still holding");
            h.assertFalse(Combat.has(m, CombatStatus.OVERLOAD), "no overload");
            h.assertValueEqual(m.getHealth(), hp, "no damage");
        });
        h.runAfterDelay(8 + burn + 12, () -> {
            h.assertFalse(MiwaState.of(m).batto, "burnt out three times as fast");
            h.assertTrue(Combat.has(m, CombatStatus.OVERLOAD), "and now the domain has her");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 140, padding = 8, structure = ARENA, environment = ENV)
    public void aPartFilledMeterPaysForTheCircleAndAFullOneIsSaved(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy g = dummy(h, 9.5, 9.5), m = miwa(h, 5.5, 5.5, null, full() / 2), saver = miwa(h, 12.5, 5.5, null, full());
        press(m, AbilitySlot.SKILL_5);
        press(saver, AbilitySlot.SKILL_5);
        long[] left = new long[1];
        h.runAfterDelay(8, () -> voidDomain(g, 400));
        h.runAfterDelay(14, () -> left[0] = MiwaState.of(m).battoUntil - h.getLevel().getGameTime());
        h.runAfterDelay(44, () -> {
            float meter = Casters.get(m).awakening();
            h.assertTrue(meter < full() * 0.35f && meter > 0, "it is draining (" + meter + ")");
            h.assertTrue(Math.abs(MiwaState.of(m).battoUntil - h.getLevel().getGameTime() - left[0]) <= 1, "the circle's own time stands still");
            Casters.get(m).gainAwakening(20);
            h.assertValueEqual(Casters.get(m).awakening(), meter, "and she gains none meanwhile");
            h.assertValueEqual(Casters.get(saver).awakening(), full(), "a full one is never touched");
        });
        // Half a bar lasted about 3 s; then the burn.
        h.runAfterDelay(100, () -> {
            h.assertValueEqual(Casters.get(m).awakening(), 0f, "spent");
            h.assertTrue(MiwaState.of(m).batto, "it held all that time");
            h.assertFalse(MiwaState.of(saver).batto, "the one who saved hers is out of time");
            h.succeed();
        });
    }

    // --- The vow and the wait ---

    @GameTest(maxTicks = 300, padding = 8, structure = ARENA, environment = ENV)
    public void itNeedsAFullMeterRunsItsTimeAndSwingsByItself(GameTestHelper h) {
        floor(h, 12);
        TrainingDummy t = dummy(h, 5.5, 8.5), m = miwa(h, 5.5, 5.5, t, full() - 5);
        AbilityCaster c = Casters.get(m);
        h.assertFalse(press(m, AbilitySlot.ULTIMATE), "refused short of a full meter");
        c.setAwakening(full());
        ult(h, m);
        h.assertValueEqual(c.awakening(), 0f, "all of it spent");
        h.assertFalse(c.isAwakened(), "she never awakens");
        float hp = t.getHealth();
        Vec3 stood = m.position();
        h.runAfterDelay(40, () -> {
            // (R is her domain: MiwaDomainTests.)
            for (AbilitySlot slot : new AbilitySlot[] {AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4, AbilitySlot.DASH}) press(m, slot);
            h.assertTrue(MiwaState.of(m).absolute && Casters.get(m).cast() == null, "no other key does anything");
            h.assertFalse(c.character().canMelee(c), "nor does her sword come out for a swing");
            c.gainAwakening(30);
            h.assertValueEqual(c.awakening(), 0f, "no meter while it is up");
        });
        int end = MiwaCombat.cfg().absEnterTicks + MiwaCombat.cfg().absTicks;
        h.runAfterDelay(end - 3, () -> h.assertTrue(MiwaState.of(m).absolute && t.getHealth() == hp && m.position().distanceTo(stood) < 0.1, "still waiting where she stood"));
        h.runAfterDelay(end + lands() + 3, () -> h.assertTrue(t.getHealth() < hp - 5, "and then it swings by itself"));
        h.runAfterDelay(end + lands() + MiwaCombat.cfg().neverLook + 4, () -> {
            h.assertFalse(MiwaState.of(m).batto || MiwaState.of(m).absolute, "over, and the stance with it");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = ARENA, environment = ENV)
    public void everythingThatComesAtHerIsTurnedAside(GameTestHelper h) {
        floor(h, 12);
        TrainingDummy a = dummy(h, 5.5, 7.5), m = miwa(h, 5.5, 5.5, a, full());
        ult(h, m);
        float hp = m.getHealth(), ahp = a.getHealth();
        MiwaState s = MiwaState.of(m);
        // (From the first tick of the vow.)
        h.runAfterDelay(4, () -> {
            blow(a, m, 8);
            h.assertValueEqual(m.getHealth(), hp, "guarded while she makes it");
        });
        h.runAfterDelay(34, () -> {
            blow(a, m, 8);
            h.assertTrue(Combat.has(a, CombatStatus.GUARD_BROKEN), "a blow parried, and its owner staggered");
            blow(a, m, 8, AttackTag.UNBLOCKABLE, AttackTag.HEAVY);
            dev.rick.jjk.hakari.HakariCombat.execute(a, m, "test_finisher", "hit_light");
            HitResolver.resolve(Hit.builder(a, "granite_blast").damage(6).tag(AttackTag.TECHNIQUE, AttackTag.UNBLOCKABLE).origin(a.getEyePosition()).build(), m);
            h.assertTrue(a.getHealth() < ahp, "a small beam goes back at whoever fired it");
            HitResolver.resolve(Hit.builder(a, "test_sure").type(ModDamageTypes.SURE_HIT).damage(6).tag(AttackTag.SURE_HIT, AttackTag.UNBLOCKABLE).build(), m);
            for (int i = 0; i < 20; i++) blow(a, m, 8);
            h.assertValueEqual(m.getHealth(), hp, "none of it touched her");
            h.assertTrue(s.absolute && !s.spending, "and none of it cost her the swing");
            m.hurtServer(h.getLevel(), h.getLevel().damageSources().fall(), 3f);
            h.assertTrue(m.getHealth() < hp, "the world still hurts");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, padding = 8, structure = ARENA, environment = ENV)
    public void anArrowIsSentBackAtWhoeverShotIt(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy a = dummy(h, 5.5, 13.5), m = miwa(h, 5.5, 4.5, a, full());
        ult(h, m);
        float hp = m.getHealth(), ahp = a.getHealth();
        h.runAfterDelay(12, () -> {
            var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(EntityTypes.ARROW, h.getLevel());
            arrow.setOwner(a);
            arrow.setPos(a.getEyePosition().add(0, 0, -1));
            Vec3 d = m.getBoundingBox().getCenter().add(0, 0.4, 0).subtract(arrow.position());
            arrow.shoot(d.x, d.y, d.z, 2.5f, 0);
            h.getLevel().addFreshEntity(arrow);
        });
        h.runAfterDelay(45, () -> {
            h.assertValueEqual(m.getHealth(), hp, "it never reached her");
            h.assertTrue(MiwaState.of(m).absolute, "and she is still waiting");
            h.assertTrue(a.getHealth() < ahp, "and it came back to them");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 70, padding = 8, structure = ARENA, environment = ENV)
    public void aGrabGetsThroughAndBreaksTheVow(GameTestHelper h) {
        floor(h, 10);
        TrainingDummy m = miwa(h, 4.5, 4.5, null, full());
        ult(h, m);
        h.runAfterDelay(34, () -> Statuses.apply(m, CombatStatus.GRABBED, 6));
        h.runAfterDelay(37, () -> {
            MiwaState s = MiwaState.of(m);
            h.assertFalse(s.absolute || s.batto, "over");
            h.assertFalse(s.sealed(h.getLevel().getGameTime()) || Combat.has(m, CombatStatus.SWORD_SEALED), "she never swung, so she pays nothing");
            h.succeed();
        });
    }

    // --- The swing ---

    @GameTest(maxTicks = 100, padding = 8, structure = ARENA, environment = ENV)
    public void theLongerSheWaitsTheFartherAndHarderItCuts(GameTestHelper h) {
        floor(h, 19);
        // Two lanes, the same two distances in each: hasty on the left, all of it on the right.
        TrainingDummy near = miwa(h, 4.5, 6.5, null, 0), far = dummy(h, 4.5, 14.5), quick = miwa(h, 4.5, 2.5, near, full());
        TrainingDummy near2 = miwa(h, 14.5, 6.5, null, 0), far2 = dummy(h, 14.5, 14.5), late = miwa(h, 14.5, 2.5, near2, full());
        float n = near.getHealth(), n2 = near2.getHealth(), f = far.getHealth(), f2 = far2.getHealth();
        ult(h, quick);
        ult(h, late);
        double[] from = new double[2];
        h.runAfterDelay(ready(), () -> {
            waited(quick, 0);
            waited(late, 0.99f);
            from[0] = quick.getZ();
            from[1] = late.getZ();
            press(quick, AbilitySlot.ULTIMATE);
            press(late, AbilitySlot.ULTIMATE);
        });
        h.runAfterDelay(ready() + lands() - 2, () -> {
            h.assertTrue(near.getHealth() == n && near2.getHealth() == n2, "she is past them and nothing has happened yet");
            h.assertTrue(Combat.has(near2, CombatStatus.STOPPED), "they stand where they were cut");
            double a = quick.getZ() - from[0], b = late.getZ() - from[1];
            h.assertTrue(Math.abs(a - MiwaCombat.cfg().neverReachMin) < 1, "six blocks at once (" + a + ")");
            h.assertTrue(b > 12.5, "right across the field when she has waited (" + b + ")");
        });
        h.runAfterDelay(ready() + lands() + 2, () -> {
            float hasty = n - near.getHealth(), whole = n2 - near2.getHealth();
            h.assertTrue(Math.abs(hasty / near.getMaxHealth() - MiwaCombat.cfg().neverShareMin) < 0.03f, "a quarter of them at once (" + hasty + ")");
            h.assertTrue(Math.abs(whole / near2.getMaxHealth() - MiwaCombat.cfg().neverShare) < 0.03f, "more than half of them at the end (" + whole + ")");
            h.assertValueEqual(far.getHealth(), f, "the hasty one never got there");
            h.assertTrue(far2.getHealth() < f2, "everyone along the line at once");
            h.assertTrue(Combat.has(near2, CombatStatus.KNOCKDOWN) && !Combat.has(near2, CombatStatus.STOPPED), "knocked down, and let go");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100, padding = 8, structure = ARENA, environment = ENV)
    public void aGuardSoftensAHastySwingAndNeverAFullOne(GameTestHelper h) {
        floor(h, 19);
        TrainingDummy a = miwa(h, 4.5, 6.5, null, 0), quick = miwa(h, 4.5, 2.5, a, full());
        TrainingDummy b = miwa(h, 14.5, 6.5, null, 0), late = miwa(h, 14.5, 2.5, b, full());
        float ahp = a.getHealth(), bhp = b.getHealth();
        ult(h, quick);
        ult(h, late);
        face(a, quick.getEyePosition());
        face(b, late.getEyePosition());
        h.runAfterDelay(ready() - 8, () -> {
            press(a, AbilitySlot.GUARD);
            press(b, AbilitySlot.GUARD);
        });
        h.runAfterDelay(ready(), () -> {
            h.assertTrue(Combat.isGuarding(a) && Combat.isGuarding(b), "both guard");
            waited(quick, 0);
            waited(late, 0.99f);
            press(quick, AbilitySlot.ULTIMATE);
            press(late, AbilitySlot.ULTIMATE);
        });
        h.runAfterDelay(ready() + lands() + 2, () -> {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            float soft = (ahp - a.getHealth()) / a.getMaxHealth(), hard = (bhp - b.getHealth()) / b.getMaxHealth();
            h.assertTrue(Math.abs(soft - cfg.neverShareMin * cfg.neverGuardShare) < 0.03f, "most of a hasty one held (" + soft + ")");
            h.assertTrue(Math.abs(hard - cfg.neverShare) < 0.03f, "nothing of a full one (" + hard + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100, padding = 8, structure = ARENA, environment = ENV)
    public void steppingOffTheLineIFramesOrAWallSaveThem(GameTestHelper h) {
        floor(h, 19);
        TrainingDummy m = miwa(h, 4.5, 2.5, null, full());
        TrainingDummy in = dummy(h, 4.5, 6.5), evading = dummy(h, 4.5, 8.5), aside = dummy(h, 7.2, 7.5);
        TrainingDummy m2 = miwa(h, 14.5, 2.5, null, full()), walled = dummy(h, 14.5, 12.5);
        float ihp = in.getHealth(), ehp = evading.getHealth(), shp = aside.getHealth(), whp = walled.getHealth();
        face(m, m.getEyePosition().add(0, 0, 5));
        face(m2, m2.getEyePosition().add(0, 0, 5));
        ult(h, m);
        ult(h, m2);
        h.runAfterDelay(ready(), () -> {
            for (int x = 11; x <= 18; x++) for (int y = 1; y <= 5; y++) h.setBlock(x, y, 8, Blocks.STONE);
            waited(m, 0.9f);
            waited(m2, 0.9f);
            Statuses.apply(evading, CombatStatus.EVADING, 12);
            press(m, AbilitySlot.ULTIMATE);
            press(m2, AbilitySlot.ULTIMATE);
        });
        h.runAfterDelay(ready() + lands() + 2, () -> {
            h.assertTrue(in.getHealth() < ihp, "on the line");
            h.assertValueEqual(evading.getHealth(), ehp, "i-frames as she crosses");
            h.assertValueEqual(aside.getHealth(), shp, "three blocks to the side");
            h.assertValueEqual(walled.getHealth(), whp, "behind a wall");
            h.assertTrue(h.relativePos(m2.blockPosition()).getZ() < 8, "which stopped her too");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 460, padding = 8, structure = ARENA, environment = ENV)
    public void afterwardsTheSwordStaysInItsSheath(GameTestHelper h) {
        floor(h, 19);
        TrainingDummy m = miwa(h, 4.5, 3.5, null, full()), t = dummy(h, 14.5, 14.5);
        face(m, m.getEyePosition().add(0, 0, 5));
        ult(h, m);
        AbilityCaster c = Casters.get(m);
        float drawn = c.character().melee(c).damageMultiplier();
        h.runAfterDelay(ready(), () -> press(m, AbilitySlot.ULTIMATE));
        int over = ready() + lands() + MiwaCombat.cfg().neverLook + 3, back = over + MiwaCombat.cfg().neverSealTicks;
        h.runAfterDelay(over, () -> {
            h.assertTrue(Combat.has(m, CombatStatus.SWORD_SEALED), "it stays home");
            for (AbilitySlot slot : new AbilitySlot[] {AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4, AbilitySlot.SKILL_5}) press(m, slot);
            c.setAwakening(full());
            press(m, AbilitySlot.ULTIMATE);
            h.assertTrue(c.cast() == null && !MiwaState.of(m).batto && !MiwaState.of(m).absolute, "no key draws it");
            c.setAwakening(0);
            h.assertValueEqual(c.character().melee(c).damageMultiplier(), drawn * MiwaCombat.cfg().sealedDamage, "the sheath hits half as hard");
            h.assertTrue(c.character().canMelee(c), "but she can still hit with it");
        });
        h.runAfterDelay(over + 10, () -> {
            press(m, AbilitySlot.GUARD);
            h.assertTrue(Combat.isGuarding(m), "and guard");
            Casters.get(m).input(AbilitySlot.GUARD, false, 0, 0, null);
        });
        h.runAfterDelay(back + 4, () -> {
            h.assertFalse(Combat.has(m, CombatStatus.SWORD_SEALED), "hers again");
            h.assertValueEqual(c.character().melee(c).damageMultiplier(), drawn, "as sharp as ever");
            m.setPos(t.getX(), t.getY(), t.getZ() - 2.5);
            face(m, t.getBoundingBox().getCenter());
            h.assertTrue(press(m, AbilitySlot.SKILL_1), "and her moves with it (" + c.lastRefusal + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 220, padding = 8, structure = ARENA, environment = ENV)
    public void aDomainDoesNothingToHerWhileSheWaitsAndTheSwingReachesItsOwner(GameTestHelper h) {
        floor(h, 18);
        TrainingDummy m = miwa(h, 8.5, 5.5, null, full()), g = dummy(h, 8.5, 11.5);
        face(m, g.getBoundingBox().getCenter());
        float hp = g.getHealth(), mine = m.getHealth();
        voidDomain(g, 400);
        // (Overloaded meanwhile: the vow has to be made before the domain seals.)
        ult(h, m);
        h.runAfterDelay(70, () -> {
            h.assertFalse(Combat.has(m, CombatStatus.OVERLOAD), "no overload");
            h.assertValueEqual(m.getHealth(), mine, "untouched");
            h.assertTrue(MiwaState.of(m).absolute, "still waiting");
            press(m, AbilitySlot.ULTIMATE);
        });
        h.runAfterDelay(72 + lands(), () -> {
            h.assertTrue(g.getHealth() < hp - 10, "on its owner (" + (hp - g.getHealth()) + ")");
            h.succeed();
        });
    }

    // --- The return ---

    @GameTest(maxTicks = 80, padding = 8, structure = ARENA, environment = ENV)
    public void anotherUltimateIsTakenWholeAndSentBackAfterThem(GameTestHelper h) {
        floor(h, 18);
        TrainingDummy a = dummy(h, 5.5, 14.5), m = miwa(h, 5.5, 4.5, a, full());
        ult(h, m);
        float hp = m.getHealth(), ahp = a.getHealth();
        Runnable strike = () -> HitResolver.resolve(Hit.builder(a, "test_ultimate").damage(20).tag(AttackTag.ULTIMATE, AttackTag.TECHNIQUE, AttackTag.UNBLOCKABLE,
                AttackTag.BYPASS_INFINITY).noComboScaling().origin(a.getEyePosition()).build(), m);
        h.runAfterDelay(12, () -> {
            strike.run();
            h.assertTrue(MiwaState.of(m).spending, "she answers it");
            a.teleportTo(a.getX() + 6, a.getY(), a.getZ());
        });
        // Its later hits don't land either.
        h.runAfterDelay(20, strike);
        h.runAfterDelay(44, () -> {
            h.assertTrue(MiwaState.of(m).absolute && !MiwaState.of(m).spending, "and she goes on waiting");
            strike.run();
            h.assertValueEqual(m.getHealth(), hp, "none of it touched her");
            float dealt = ahp - a.getHealth(), want = Math.min(20 * MiwaCombat.cfg().absReturnShare, a.getMaxHealth() * MiwaCombat.cfg().absCap);
            h.assertTrue(Math.abs(dealt - want) < want * 0.2f, "it found them (" + dealt + " of " + want + ")");
            h.succeed();
        });
    }

    // --- The deflect ---

    private static TrainingDummy ryu(GameTestHelper h, double x, double z, LivingEntity at) {
        TrainingDummy r = dummy(h, x, z);
        CharacterService.assign(r, Characters.get(dev.rick.jjk.ryu.RyuCharacter.ID));
        Casters.get(r).setNoCost(true);
        face(r, at.getBoundingBox().getCenter());
        return r;
    }

    @GameTest(maxTicks = 160, padding = 24, structure = ARENA, environment = "jjk-test:miwa_beam_a")
    public void aBeamComesStraightBackAtWhoeverFiredIt(GameTestHelper h) {
        floor(h, 18);
        TrainingDummy m = miwa(h, 6.5, 3.5, null, full());
        TrainingDummy r = ryu(h, 6.5, 14.5, m), behind = dummy(h, 6.5, 0.5);
        // As wide as it came (five blocks): it catches someone 2.2 off its middle, and not someone 3.6 off it.
        TrainingDummy edge = dummy(h, 8.7, 17.3), clear = dummy(h, 2.9, 17.3);
        float ehp = edge.getHealth(), chp = clear.getHealth();
        float hp = m.getHealth(), rhp = r.getHealth(), bhp = behind.getHealth();
        h.assertTrue(press(r, AbilitySlot.ULTIMATE), "Every Last Drop (" + Casters.get(r).lastRefusal + ")");
        int fires = JJKConfig.get().ryu.eldCharge;
        h.runAfterDelay(Math.max(1, fires - 12), () -> {
            face(m, r.getBoundingBox().getCenter());
            ult(h, m);
        });
        h.runAfterDelay(fires + 60, () -> {
            h.assertValueEqual(m.getHealth(), hp, "it stopped at her blade");
            h.assertValueEqual(behind.getHealth(), bhp, "and went no further");
            float dealt = rhp - r.getHealth();
            h.assertTrue(dealt > 10, "it came back (" + dealt + ")");
            h.assertTrue(dealt <= r.getMaxHealth() * MiwaCombat.cfg().absCap + 1, "capped (" + dealt + ")");
            h.assertTrue(edge.getHealth() < ehp, "as wide as the beam it was");
            h.assertValueEqual(clear.getHealth(), chp, "and no wider");
            h.assertTrue(MiwaState.of(m).absolute, "and she still has her swing");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 160, padding = 24, structure = ARENA, environment = "jjk-test:miwa_beam_b")
    public void tiltingTheBladeTurnsTheBeamTwiceAsFarOntoABystander(GameTestHelper h) {
        floor(h, 18);
        TrainingDummy m = miwa(h, 12.5, 3.5, null, full());
        TrainingDummy r = ryu(h, 12.5, 14.5, m);
        // She faces +z; the bystander stands square to her right (-x), where a 45 degree tilt sends it.
        TrainingDummy by = dummy(h, 5.5, 3.5);
        float bhp = by.getHealth(), rhp = r.getHealth();
        press(r, AbilitySlot.ULTIMATE);
        int fires = JJKConfig.get().ryu.eldCharge;
        h.runAfterDelay(Math.max(1, fires - 12), () -> {
            face(m, r.getBoundingBox().getCenter());
            ult(h, m);
            MiwaState.of(m).steer = new float[] {1, 0};
        });
        h.runAfterDelay(fires + 60, () -> {
            h.assertTrue(by.getHealth() < bhp - 5, "the bystander is cut (" + (bhp - by.getHealth()) + ")");
            h.assertTrue(rhp - r.getHealth() < bhp, "whoever fired it only while it still pointed at them");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 120, padding = 24, structure = ARENA, environment = "jjk-test:miwa_beam_c")
    public void hollowPurpleIsHeldOnTheBladeAndThrownBack(GameTestHelper h) {
        floor(h, 18);
        TrainingDummy g = dummy(h, 6.5, 15.5), m = miwa(h, 6.5, 3.5, g, full());
        ult(h, m);
        float hp = m.getHealth(), ghp = g.getHealth();
        HollowPurpleEntity[] p = new HollowPurpleEntity[1];
        h.runAfterDelay(12, () -> p[0] = HollowPurpleEntity.fire(h.getLevel(), g, g.getEyePosition().add(0, 0, -2), m.getBoundingBox().getCenter().subtract(g.getEyePosition()), 1.2));
        h.runAfterDelay(30, () -> {
            h.assertTrue(MiwaState.of(m).spending && !p[0].isRemoved(), "caught, and held");
            h.assertTrue(p[0].distanceTo(m) < 4.5, "at the blade (" + p[0].distanceTo(m) + ")");
            h.assertTrue(press(m, AbilitySlot.ULTIMATE), "G lets it go");
        });
        h.runAfterDelay(70, () -> {
            h.assertValueEqual(m.getHealth(), hp, "it never touched her");
            float dealt = ghp - g.getHealth();
            h.assertTrue(dealt > 10 && dealt <= g.getMaxHealth() * MiwaCombat.cfg().absCap + 1, "it went back (" + dealt + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 5, padding = 8, structure = ARENA, environment = ENV)
    public void theBladeIsATrueMirror(GameTestHelper h) {
        Vec3 back = new Vec3(0, 0.1, 1).normalize();
        h.assertTrue(dev.rick.jjk.miwa.AbsoluteDeflect.mirror(back, 0, 0).distanceTo(back) < 1e-6, "square: straight back");
        for (float t : new float[] {10, 25, 45}) {
            Vec3 r = dev.rick.jjk.miwa.AbsoluteDeflect.mirror(back, t, 0);
            h.assertTrue(Math.abs(Math.toDegrees(Math.acos(r.dot(back))) - 2 * t) < 0.01, "tilted " + t + ": turned twice that");
            h.assertTrue(r.x < 0, "to her right (facing south, west)");
            h.assertTrue(dev.rick.jjk.miwa.AbsoluteDeflect.mirror(back, 0, t).y > back.y, "and up is up");
            h.assertTrue(dev.rick.jjk.miwa.AbsoluteDeflect.mirror(back, 0, -t).y >= -0.2501, "never into the ground at her feet");
        }
        h.succeed();
    }

    /** Clients count statuses down themselves: one the server keeps refreshing has to be sent again before theirs runs out. */
    @GameTest(maxTicks = 5, padding = 8, structure = ARENA, environment = ENV)
    public void aRefreshedStatusNeverRunsOutOnTheClients(GameTestHelper h) {
        var server = new dev.rick.jjk.core.combat.CombatState();
        var client = new dev.rick.jjk.core.combat.CombatState();
        int sent = 0;
        for (int t = 0; t < 100; t++) {
            server.apply(CombatStatus.BATTO, t == 0 ? 20 : 10);
            if (server.consumeDirty()) {
                client.load(server.snapshot(), false);
                sent++;
            }
            h.assertTrue(client.has(CombatStatus.BATTO), "still up on the client at tick " + t);
            server.tick();
            client.tick();
        }
        h.assertTrue(sent < 20, "without a packet every tick (" + sent + ")");
        h.succeed();
    }

    /** The clock on her wait stands still while a beam is on her blade. */
    @GameTest(maxTicks = 60, padding = 8, structure = ARENA, environment = ENV)
    public void theWaitStandsStillWhileHerHandsAreFull(GameTestHelper h) {
        floor(h, 18);
        TrainingDummy a = dummy(h, 5.5, 14.5), m = miwa(h, 5.5, 4.5, a, full());
        ult(h, m);
        float[] was = new float[1];
        h.runAfterDelay(ready() + 6, () -> {
            was[0] = MiwaState.of(m).patience(h.getLevel().getGameTime());
            HitResolver.resolve(Hit.builder(a, "test_ultimate").damage(20).tag(AttackTag.ULTIMATE, AttackTag.TECHNIQUE, AttackTag.UNBLOCKABLE).origin(a.getEyePosition()).build(), m);
            h.assertTrue(MiwaState.of(m).spending, "she answers it");
        });
        h.runAfterDelay(ready() + 16, () -> {
            h.assertTrue(MiwaState.of(m).spending, "still at it");
            float now = MiwaState.of(m).patience(h.getLevel().getGameTime());
            h.assertTrue(Math.abs(now - was[0]) < 0.02f, "no time has passed for the vow (" + was[0] + " to " + now + ")");
            h.succeed();
        });
    }

    /** A cow at full health: even the hastiest Never Again kills it outright. */
    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void neverAgainKillsACow(GameTestHelper h) {
        floor(h, 19);
        var cow = cow(h, 5.5, 6.5);
        TrainingDummy m = miwa(h, 5.5, 2.5, null, full());
        face(m, m.getEyePosition().add(0, 0, 5));
        ult(h, m);
        h.runAfterDelay(ready(), () -> press(m, AbilitySlot.ULTIMATE));
        h.runAfterDelay(ready() + lands() + 2, () -> {
            h.assertFalse(cow.isAlive(), "the cow is dead (" + cow.getHealth() + " left)");
            h.succeed();
        });
    }

    /** A true Perfect Draw that leaves someone nearly dead goes on: the point into the ground, and ripped up through them. */
    @GameTest(maxTicks = 100, padding = 8, structure = ARENA, environment = ENV)
    public void aTruePerfectDrawFinishesWhoeverItLeavesNearlyDead(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy t = dummy(h, 4.5, 11.5), m = miwa(h, 4.5, 4.5, t, 0);
        t.setHealth(MiwaCombat.cfg().truePerfectDamage + 3);
        h.assertTrue(press(m, AbilitySlot.SKILL_5), "Batto Circle");
        // (Just inside: that is what makes it a true one.)
        h.runAfterDelay(20, () -> t.teleportTo(m.getX(), m.getY(), m.getZ() + 2.6));
        h.runAfterDelay(22, () -> h.assertTrue(press(m, AbilitySlot.SKILL_1), "Perfect Draw (" + Casters.get(m).lastRefusal + ")"));
        int snap = 22 + MiwaCombat.cfg().perfectStill + 2 + MiwaCombat.cfg().perfectSnapDelay;
        h.runAfterDelay(snap + 4, () -> {
            h.assertTrue(t.isAlive() && t.getHealth() > 0, "the draw alone doesn't");
            h.assertTrue(Combat.has(t, CombatStatus.STOPPED), "held there meanwhile");
        });
        h.runAfterDelay(snap + MiwaCombat.cfg().perfectRipWind + 4, () -> {
            h.assertTrue(!t.isAlive() || t.getHealth() <= 0 || t.isRemoved(), "the rip does (" + t.getHealth() + ")");
            h.succeed();
        });
    }

    /** And so does the ordinary circle's, even on one she has been hitting (the combo wears damage down). */
    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void theCirclesPerfectDrawKillsACow(GameTestHelper h) {
        floor(h, 14);
        var cow = cow(h, 4.5, 7.0);
        TrainingDummy m = miwa(h, 4.5, 4.5, null, 0);
        h.assertTrue(press(m, AbilitySlot.SKILL_5), "Batto Circle (" + Casters.get(m).lastRefusal + ")");
        h.runAfterDelay(20, () -> {
            for (int i = 0; i < 6; i++) Combat.state(cow).registerComboHit(m.getUUID(), h.getLevel().getGameTime(), 200, 1);
            face(m, cow.getBoundingBox().getCenter());
            h.assertTrue(press(m, AbilitySlot.SKILL_1), "Perfect Draw (" + Casters.get(m).lastRefusal + ")");
        });
        h.runAfterDelay(20 + MiwaCombat.cfg().perfectStill + 8, () -> {
            h.assertFalse(cow.isAlive(), "the cow is dead (" + cow.getHealth() + " left)");
            h.succeed();
        });
    }

    private static net.minecraft.world.entity.LivingEntity cow(GameTestHelper h, double x, double z) {
        var cow = h.spawn(net.minecraft.world.entity.EntityTypes.COW, new Vec3(x, 2, z));
        cow.setNoAi(true);
        return cow;
    }
}
