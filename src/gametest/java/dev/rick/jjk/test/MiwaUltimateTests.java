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
 * Miwa's ultimate, Absolute Batto Circle, and her Simple Domain against a real domain (docs/MIWA_ULTIMATE_PROMPT.md): what
 * holding a domain off costs, everything the ring turns aside and stores, and the ways of spending the cuts.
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
        h.assertTrue(press(m, AbilitySlot.ULTIMATE), "Absolute Batto Circle (" + Casters.get(m).lastRefusal + ")");
        h.assertTrue(MiwaState.of(m).absolute, "it is up at once");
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
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "Batto Circle");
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
        press(m, AbilitySlot.SKILL_2);
        press(saver, AbilitySlot.SKILL_2);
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

    // --- The ring ---

    @GameTest(maxTicks = 260, padding = 8, structure = ARENA, environment = ENV)
    public void itNeedsAFullMeterRunsItsTimeAndLetsGoByItself(GameTestHelper h) {
        floor(h, 12);
        TrainingDummy t = dummy(h, 5.5, 8.5), m = miwa(h, 5.5, 5.5, t, full() - 5);
        AbilityCaster c = Casters.get(m);
        h.assertFalse(press(m, AbilitySlot.ULTIMATE), "refused short of a full meter");
        c.setAwakening(full());
        ult(h, m);
        h.assertValueEqual(c.awakening(), 0f, "all of it spent");
        h.assertFalse(c.isAwakened(), "she never awakens");
        float hp = t.getHealth();
        h.runAfterDelay(20, () -> {
            h.assertFalse(press(m, AbilitySlot.SKILL_4), "Batto Rush is locked");
            press(m, AbilitySlot.SKILL_2);
            h.assertTrue(MiwaState.of(m).absolute, "2 does nothing");
            c.gainAwakening(30);
            h.assertValueEqual(c.awakening(), 0f, "no meter while it is up");
        });
        int end = MiwaCombat.cfg().absEnterTicks + MiwaCombat.cfg().absTicks;
        h.runAfterDelay(end - 3, () -> h.assertTrue(MiwaState.of(m).absolute && t.getHealth() == hp, "still up, nothing let go yet"));
        h.runAfterDelay(end + 14, () -> h.assertTrue(t.getHealth() < hp - 5, "released on whoever is in the ring"));
        h.runAfterDelay(end + 40, () -> {
            h.assertFalse(MiwaState.of(m).batto, "and the stance ended with it");
            h.assertTrue(c.cooldown(AbilitySlot.SKILL_2) > 0, "its cooldown running");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, padding = 8, structure = ARENA, environment = ENV)
    public void everythingThatComesAtHerIsTurnedAsideAndStored(GameTestHelper h) {
        floor(h, 12);
        TrainingDummy a = dummy(h, 5.5, 7.5), m = miwa(h, 5.5, 5.5, a, full());
        ult(h, m);
        float hp = m.getHealth(), ahp = a.getHealth();
        MiwaState s = MiwaState.of(m);
        h.runAfterDelay(12, () -> {
            blow(a, m, 8);
            h.assertValueEqual(s.cuts, 1, "a blow parried");
            h.assertTrue(Combat.has(a, CombatStatus.GUARD_BROKEN), "and its owner staggered");
            blow(a, m, 8, AttackTag.UNBLOCKABLE, AttackTag.HEAVY);
            h.assertValueEqual(s.cuts, 2, "an unblockable one too");
            dev.rick.jjk.hakari.HakariCombat.execute(a, m, "test_finisher", "hit_light");
            h.assertValueEqual(s.cuts, 3, "a finisher is only a blow");
            HitResolver.resolve(Hit.builder(a, "granite_blast").damage(6).tag(AttackTag.TECHNIQUE, AttackTag.UNBLOCKABLE).origin(a.getEyePosition()).build(), m);
            h.assertValueEqual(s.cuts, 4, "a small beam bounced");
            h.assertTrue(a.getHealth() < ahp, "back at whoever fired it");
            HitResolver.resolve(Hit.builder(a, "test_sure").type(ModDamageTypes.SURE_HIT).damage(6).tag(AttackTag.SURE_HIT, AttackTag.UNBLOCKABLE).build(), m);
            h.assertValueEqual(s.cuts, 5, "a sure-hit");
            h.assertValueEqual(m.getHealth(), hp, "none of it touched her");
            for (int i = 0; i < 20; i++) blow(a, m, 8);
            h.assertValueEqual(s.cuts, MiwaCombat.cfg().absMaxCuts, "never past the cap");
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
            h.assertValueEqual(MiwaState.of(m).cuts, 1, "stored");
            h.assertTrue(a.getHealth() < ahp, "and it came back to them");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 90, padding = 8, structure = ARENA, environment = ENV)
    public void crossingTheRingIsDrawnOnAtMostOncePerBeat(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy t = dummy(h, 5.5, 14.0), m = miwa(h, 5.5, 4.5, t, full());
        ult(h, m);
        float hp = t.getHealth();
        Vec3 in = new Vec3(m.getX(), m.getY(), m.getZ() + 4), outside = t.position();
        h.runAfterDelay(12, () -> t.teleportTo(in.x, in.y, in.z));
        h.runAfterDelay(14, () -> {
            h.assertTrue(t.getHealth() < hp, "drawn on as they crossed");
            h.assertValueEqual(MiwaState.of(m).cuts, 1, "a cut stored");
            t.teleportTo(outside.x, outside.y, outside.z);
        });
        float[] after = new float[1];
        h.runAfterDelay(17, () -> {
            after[0] = t.getHealth();
            t.teleportTo(in.x, in.y, in.z);
        });
        h.runAfterDelay(20, () -> {
            h.assertValueEqual(t.getHealth(), after[0], "not again so soon");
            t.teleportTo(outside.x, outside.y, outside.z);
        });
        h.runAfterDelay(50, () -> t.teleportTo(in.x, in.y, in.z));
        h.runAfterDelay(53, () -> {
            h.assertTrue(t.getHealth() < after[0], "but again later");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40, padding = 8, structure = ARENA, environment = ENV)
    public void aGrabGetsThroughAndEndsIt(GameTestHelper h) {
        floor(h, 10);
        TrainingDummy m = miwa(h, 4.5, 4.5, null, full());
        ult(h, m);
        h.runAfterDelay(12, () -> Statuses.apply(m, CombatStatus.GRABBED, 6));
        h.runAfterDelay(15, () -> {
            h.assertFalse(MiwaState.of(m).absolute || MiwaState.of(m).batto, "over, and the cuts with it");
            h.succeed();
        });
    }

    // --- The release ---

    @GameTest(maxTicks = 80, padding = 8, structure = ARENA, environment = ENV)
    public void aGuardHoldsASmallReleaseAndABigOneBreaksIt(GameTestHelper h) {
        floor(h, 16);
        TrainingDummy a = miwa(h, 4.5, 6.5, null, 0), small = miwa(h, 4.5, 4.5, a, full());
        TrainingDummy b = miwa(h, 14.5, 14.5, null, 0), big = miwa(h, 14.5, 12.5, b, full());
        // (Little enough health that the cap decides what they lose.)
        b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
        b.setHealth(b.getMaxHealth());
        float ahp = a.getHealth(), bhp = b.getHealth();
        ult(h, small);
        ult(h, big);
        face(a, small.getEyePosition());
        face(b, big.getEyePosition());
        press(a, AbilitySlot.GUARD);
        press(b, AbilitySlot.GUARD);
        h.runAfterDelay(20, () -> {
            h.assertTrue(Combat.isGuarding(a) && Combat.isGuarding(b), "both guard");
            MiwaState.of(small).cuts = MiwaCombat.cfg().absGuardBreakCuts - 1;
            MiwaState.of(big).cuts = MiwaCombat.cfg().absGuardBreakCuts;
            h.assertTrue(press(small, AbilitySlot.ULTIMATE) && press(big, AbilitySlot.ULTIMATE), "G again");
        });
        h.runAfterDelay(20 + MiwaCombat.cfg().absReleasePrep - 2, () -> h.assertValueEqual(b.getHealth(), bhp, "the warning first"));
        h.runAfterDelay(20 + MiwaCombat.cfg().absReleasePrep + 4, () -> {
            h.assertValueEqual(a.getHealth(), ahp, "held on the guard");
            float dealt = bhp - b.getHealth();
            h.assertTrue(dealt > b.getMaxHealth() * 0.5f, "broken through (" + dealt + ")");
            h.assertTrue(dealt <= b.getMaxHealth() * MiwaCombat.cfg().absCap + 0.6f, "capped (" + dealt + ")");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 220, padding = 8, structure = ARENA, environment = ENV)
    public void insideADomainItLastsAsLongAsTheDomainAndGoesForItsOwner(GameTestHelper h) {
        floor(h, 18);
        TrainingDummy g = dummy(h, 8.5, 15.0), m = miwa(h, 8.5, 5.5, g, full());
        float hp = g.getHealth(), mine = m.getHealth();
        Vec3 stood = m.position();
        DomainInstance[] d = new DomainInstance[1];
        // The domain's centre is its owner: opened from the middle, then they back off to its edge.
        g.teleportTo(m.getX(), g.getY(), m.getZ() + 5);
        d[0] = voidDomain(g, 130);
        h.runAfterDelay(6, () -> {
            g.teleportTo(m.getX(), g.getY(), m.getZ() + 9.5);
            face(m, g.getBoundingBox().getCenter());
        });
        // (Overloaded meanwhile: the ring has to be up before the domain seals.)
        ult(h, m);
        h.runAfterDelay(60, () -> {
            MiwaState s = MiwaState.of(m);
            h.assertTrue(s.cuts >= 5 && s.cuts <= 9, "the domain's pressure and its own small hits alone charged her (" + s.cuts + ")");
            h.assertTrue(s.absRadius < 4.2 && s.absRadius > 2.5, "the ring closes in with the domain's time (" + s.absRadius + ")");
            h.assertFalse(Combat.has(m, CombatStatus.OVERLOAD), "no overload");
            h.assertValueEqual(g.getHealth(), hp, "nothing let go yet");
        });
        h.runAfterDelay(131, () -> {
            h.assertTrue(g.getHealth() < hp - 10, "let go before it closed, on the owner (" + (hp - g.getHealth()) + ")");
            h.assertTrue(m.position().distanceTo(stood) > 4, "she ran them down across it (" + m.position().distanceTo(stood) + ")");
            h.assertValueEqual(m.getHealth(), mine, "untouched throughout");
        });
        h.runAfterDelay(160, h::succeed);
    }

    @GameTest(maxTicks = 80, padding = 8, structure = ARENA, environment = ENV)
    public void afterAReleaseInsideADomainTheOrdinaryCircleHolds(GameTestHelper h) {
        floor(h, 14);
        TrainingDummy g = dummy(h, 5.5, 8.5), m = miwa(h, 5.5, 5.5, g, full());
        voidDomain(g, 400);
        ult(h, m);
        h.runAfterDelay(20, () -> h.assertTrue(press(m, AbilitySlot.ULTIMATE), "let go"));
        h.runAfterDelay(60, () -> {
            MiwaState s = MiwaState.of(m);
            h.assertTrue(s.batto && !s.absolute, "back in the ordinary circle");
            h.assertFalse(Combat.has(m, CombatStatus.OVERLOAD), "which still wards her");
            h.succeed();
        });
    }

    // --- Perfect Draw ---

    @GameTest(maxTicks = 200, padding = 8, structure = ARENA, environment = ENV)
    public void theDrawWalksDownWhoeverSheLockedOnThroughTheirGuard(GameTestHelper h) {
        floor(h, 19);
        TrainingDummy t = miwa(h, 5.5, 17.0, null, 0), m = miwa(h, 5.5, 2.5, t, full());
        ult(h, m);
        float hp = t.getHealth();
        face(t, m.getEyePosition());
        press(t, AbilitySlot.GUARD);
        h.runAfterDelay(12, () -> {
            m.setXRot(-89);
            h.assertFalse(press(m, AbilitySlot.SKILL_1), "nobody in sight: refused");
            h.assertTrue(MiwaState.of(m).absolute && !MiwaState.of(m).spending, "and nothing spent");
            h.assertTrue(Combat.isGuarding(t), "they guard");
            MiwaState.of(m).cuts = 4;
            face(m, t.getBoundingBox().getCenter());
            h.assertTrue(press(m, AbilitySlot.SKILL_1), "locked on (" + Casters.get(m).lastRefusal + ")");
        });
        // They try to slip aside as she comes; and nothing they press gets them out of it.
        h.runAfterDelay(16, () -> t.teleportTo(t.getX() + 3, t.getY(), t.getZ()));
        Vec3[] at = new Vec3[1];
        h.runAfterDelay(20, () -> at[0] = t.position());
        for (int when : new int[] {24, 48, 72, 96}) h.runAfterDelay(when, () -> {
            h.assertTrue(Combat.has(t, CombatStatus.STOPPED), "held at " + when);
            for (AbilitySlot slot : new AbilitySlot[] {AbilitySlot.DASH, AbilitySlot.SKILL_1, AbilitySlot.GUARD}) h.assertFalse(press(t, slot), slot + " at " + when);
            h.assertTrue(t.position().distanceTo(at[0]) < 0.2, "where they stood at " + when);
            h.assertValueEqual(t.getHealth(), hp, "not touched yet at " + when);
        });
        // On foot, not in a rush: still short of them half way through the walk, and never through them.
        h.runAfterDelay(72, () -> {
            double gap = m.distanceTo(t);
            h.assertTrue(gap > 3 && gap < 6.7, "walking up to them (" + gap + ")");
        });
        h.runAfterDelay(132, () -> {
            float dealt = hp - t.getHealth();
            float want = Math.min(MiwaCombat.cfg().absDrawDamage + 4 * MiwaCombat.cfg().absCutDamage, t.getMaxHealth() * MiwaCombat.cfg().absDrawCap);
            h.assertTrue(Math.abs(dealt - want) < want * 0.15f, "the draw and its cuts (" + dealt + " of " + want + ")");
            h.assertTrue(Combat.has(t, CombatStatus.KNOCKDOWN), "knocked down");
        });
        h.runAfterDelay(150, () -> {
            h.assertFalse(MiwaState.of(m).batto, "it ended the ultimate");
            h.assertFalse(Combat.has(t, CombatStatus.STOPPED), "and let them go");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 170, padding = 8, structure = ARENA, environment = ENV)
    public void onlyIFramesOrAWallSaveThemFromTheDraw(GameTestHelper h) {
        floor(h, 19);
        TrainingDummy t = dummy(h, 3.5, 10.5), m = miwa(h, 3.5, 3.5, t, full());
        TrainingDummy t2 = dummy(h, 14.5, 12.5), m2 = miwa(h, 14.5, 3.5, t2, full());
        ult(h, m);
        ult(h, m2);
        float hp = t.getHealth(), hp2 = t2.getHealth();
        h.runAfterDelay(12, () -> {
            h.assertTrue(press(m, AbilitySlot.SKILL_1) && press(m2, AbilitySlot.SKILL_1), "both locked on");
            Statuses.apply(t, CombatStatus.EVADING, 130);
            for (int x = 11; x <= 18; x++) for (int y = 1; y <= 5; y++) h.setBlock(x, y, 8, Blocks.STONE);
        });
        h.runAfterDelay(135, () -> {
            h.assertValueEqual(t.getHealth(), hp, "i-frames");
            h.assertValueEqual(t2.getHealth(), hp2, "a wall");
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
        // Its later hits don't land either, after the circle has shattered too.
        h.runAfterDelay(20, strike);
        h.runAfterDelay(44, () -> {
            h.assertFalse(MiwaState.of(m).batto, "the circle shattered");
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
            h.assertFalse(MiwaState.of(m).batto, "and that was the ultimate");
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

    /** A cow at full health, with no cuts stored: the locked-on Perfect Draw kills it outright. */
    @GameTest(maxTicks = 170, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void theUltimatesPerfectDrawKillsACow(GameTestHelper h) {
        floor(h, 19);
        var cow = cow(h, 5.5, 11.0);
        TrainingDummy m = miwa(h, 5.5, 2.5, null, full());
        ult(h, m);
        h.runAfterDelay(12, () -> {
            MiwaState.of(m).cuts = 0;
            face(m, cow.getBoundingBox().getCenter());
            h.assertTrue(press(m, AbilitySlot.SKILL_1), "locked on (" + Casters.get(m).lastRefusal + ")");
        });
        h.runAfterDelay(140, () -> {
            h.assertFalse(cow.isAlive(), "the cow is dead (" + cow.getHealth() + " left)");
            h.succeed();
        });
    }

    /** And so does the ordinary circle's, even on one she has been hitting (the combo wears damage down). */
    @GameTest(maxTicks = 80, padding = 8, structure = "jjk-test:arena20", environment = "jjk-test:miwa")
    public void theCirclesPerfectDrawKillsACow(GameTestHelper h) {
        floor(h, 14);
        var cow = cow(h, 4.5, 7.0);
        TrainingDummy m = miwa(h, 4.5, 4.5, null, 0);
        h.assertTrue(press(m, AbilitySlot.SKILL_2), "Batto Circle (" + Casters.get(m).lastRefusal + ")");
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
