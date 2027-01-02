package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.curse.Shaggy;
import dev.rick.jjk.curse.Shaggy.Mood;
import dev.rick.jjk.curse.ShaggyArm;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.progression.tree.Trees;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The Roppongi Curse's fight: what it does to you, and what becomes of it when it reaches for you once too often. */
public class ShaggyTests {
    /** Up out of the way of everybody else here, in a room there is no getting out of. */
    private static final int UP = 24;
    private Shaggy it;
    private TrainingDummy who;

    private static ShaggyTests of(GameTestHelper h, double far) {
        JJKConfig.get().general.autoAssignGojo = false;
        ShaggyTests t = new ShaggyTests();
        TestArea.keepTicking(h, -3, -3, 10, 17);
        for (int x = -3; x < 10; x++) for (int z = -3; z < 17; z++) for (int y = -1; y < 8; y++) {
            boolean side = x == -3 || x == 9 || z == -3 || z == 16;
            h.setBlock(x, UP + y, z, side || y == -1 || y == 7 ? Blocks.BEDROCK : y == 0 ? Blocks.STONE : Blocks.AIR);
        }
        t.who = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3.5, UP + 1, 2.5));
        t.who.setMode(TrainingDummy.Mode.STAND);
        t.it = h.spawn(ModEntities.SHAGGY, new Vec3(3.5, UP + 1, 2.5 + far));
        t.it.setMinds(false);
        t.it.setOnly(t.who);
        t.it.setYRot(180);
        return t;
    }

    private void hit(LivingEntity on, float damage) {
        HitResolver.resolve(Hit.builder(who, "test").damage(damage).tag(AttackTag.MELEE).noComboScaling().build(), on);
    }

    private List<ShaggyArm> arms(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ShaggyArm.class, it.getBoundingBox().inflate(20));
    }

    @GameTest(maxTicks = 60)
    public void rakesWithBothArms(GameTestHelper h) {
        ShaggyTests t = of(h, 2.3);
        float health = t.who.getHealth();
        float[] first = {0};
        h.runAfterDelay(3, () -> t.it.set(Mood.RAKE));
        h.runAfterDelay(3 + 17, () -> first[0] = health - t.who.getHealth());
        h.runAfterDelay(3 + 27, () -> {
            if (first[0] < 2) h.fail("the first of them: " + first[0]);
            if (health - t.who.getHealth() < first[0] + 2) h.fail("and the other: " + (health - t.who.getHealth()));
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void takesAHostageAndThrowsThem(GameTestHelper h) {
        ShaggyTests t = of(h, 2.3);
        float health = t.who.getHealth();
        boolean[] held = {false};
        h.runAfterDelay(3, () -> t.it.set(Mood.GRAB));
        h.onEachTick(() -> {
            if (t.it.mood() == Mood.HOLD) held[0] = true;
            if (!held[0] || t.it.mood() != Mood.WATCH) return;
            if (Combat.state(t.who).has(CombatStatus.GRABBED)) h.fail("it still has hold of them");
            if (health - t.who.getHealth() < 4) h.fail("three times it squeezed: " + (health - t.who.getHealth()));
            h.succeed();
        });
    }

    /** Hit it while it reaches, and its arm comes off; it runs; it has to stop for breath; and then it is anybody's. */
    @GameTest(maxTicks = 200)
    public void losesAnArmAndIsRunDown(GameTestHelper h) {
        ShaggyTests t = of(h, 3);
        h.runAfterDelay(3, () -> t.it.set(Mood.GRAB));
        h.runAfterDelay(8, () -> t.hit(t.it, 13));
        h.runAfterDelay(20, () -> {
            if (t.it.armed()) h.fail("that was enough to have it off");
            if (t.arms(h).size() != 1) h.fail("it is lying there somewhere: " + t.arms(h).size());
            // (And there is nothing to be had from it.)
            float health = t.it.getHealth();
            t.hit(t.arms(h).getFirst(), 50);
            if (t.it.getHealth() < health || t.it.mood() != Mood.MAIMED) h.fail("it felt that");
        });
        boolean[] ran = {false};
        h.onEachTick(() -> {
            if (t.it.mood() == Mood.FLEE) ran[0] = true;
            if (t.it.mood() != Mood.PANT) return;
            if (!ran[0]) h.fail("it was to run first");
            t.it.setHealth(5);
            t.hit(t.it, 8);
            if (t.it.mood() != Mood.DOWN) h.fail("that was the end of it, " + t.it.mood());
            h.succeed();
        });
    }

    @GameTest(maxTicks = 120)
    public void rollsIntoAWallAndLiesThere(GameTestHelper h) {
        ShaggyTests t = of(h, 5);
        float health = t.who.getHealth();
        h.runAfterDelay(3, () -> t.it.set(Mood.ROLL));
        h.runAfterDelay(3 + Mood.ROLL.lands + 1, () -> t.who.setPos(t.who.position().add(4, 0, 0)));
        h.onEachTick(() -> {
            if (h.getTick() < 24 || t.it.mood() != Mood.DIZZY) return;
            if (t.who.getHealth() < health) h.fail("they had stepped aside");
            h.succeed();
        });
    }

    /** "Don't hurt me": come near enough, and it does the hurting. */
    @GameTest(maxTicks = 60)
    public void doesntMeanIt(GameTestHelper h) {
        ShaggyTests t = of(h, 5);
        float health = t.who.getHealth();
        h.runAfterDelay(3, () -> t.it.set(Mood.PLEAD));
        h.runAfterDelay(20, () -> {
            if (t.it.mood() != Mood.PLEAD) h.fail("it was to stay there, " + t.it.mood());
            t.who.setPos(t.it.position().add(0, 0, -2));
        });
        h.runAfterDelay(36, () -> {
            if (t.who.getHealth() > health - 3) h.fail("it was waiting for that: " + (health - t.who.getHealth()));
            h.succeed();
        });
    }

    @GameTest(maxTicks = 140)
    public void getsAwayInTheEnd(GameTestHelper h) {
        ShaggyTests t = of(h, 2);
        int[] held = {0};
        h.onEachTick(() -> {
            if (h.getTick() < 4) return;
            if (Combat.state(t.it).isEvading()) {
                if (held[0] < 20) h.fail("that was no time at all: " + held[0]);
                h.succeed();
                return;
            }
            if (h.getTick() % 8 == 0) {
                t.hit(t.it, 1);
                Statuses.apply(t.it, CombatStatus.HITSTUN, 12);
            }
            if (Combat.state(t.it).actionsLocked()) held[0]++;
        });
    }

    @GameTest(maxTicks = 100)
    public void isWorthLessThanKoGuy(GameTestHelper h) {
        ShaggyTests t = of(h, 3);
        h.assertTrue(Trees.worth(t.it) == 2, "two: " + Trees.worth(t.it));
        h.runAfterDelay(3, () -> {
            t.it.setHealth(5);
            t.hit(t.it, 50);
            if (t.it.mood() != Mood.DOWN || !t.it.isAlive()) h.fail("not all at once, " + t.it.mood());
        });
        h.runAfterDelay(3 + Mood.DOWN.ticks + 3, () -> {
            if (!t.it.isRemoved()) h.fail("that was it");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 420)
    public void isUpToSomething(GameTestHelper h) {
        ShaggyTests t = of(h, 5);
        t.it.setMinds(true);
        Set<Mood> seen = EnumSet.noneOf(Mood.class);
        h.onEachTick(() -> seen.add(t.it.mood()));
        h.runAfterDelay(400, () -> {
            if (seen.size() < 4) h.fail("is that all? " + seen);
            h.succeed();
        });
    }
}
