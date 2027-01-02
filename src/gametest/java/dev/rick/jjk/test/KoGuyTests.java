package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.curse.KoGuy;
import dev.rick.jjk.curse.KoGuy.Mood;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.progression.tree.Trees;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Set;

/** Ko-Guy's fight: off the walls and at you; what he has you with when it works; and how his cleverness undoes him when it doesn't. */
public class KoGuyTests {
    /** Up out of the way: others here throw theirs thirty blocks, and it isn't to be into this. */
    private static final int UP = 24;
    private KoGuy it;
    private TrainingDummy who;

    /** The two of them, {@code far} apart, in a room. */
    private static KoGuyTests of(GameTestHelper h, double far) {
        JJKConfig.get().general.autoAssignGojo = false;
        KoGuyTests t = new KoGuyTests();
        TestArea.keepTicking(h, -3, -3, 10, 17);
        for (int x = -3; x < 10; x++) for (int z = -3; z < 17; z++) for (int y = -1; y < 10; y++) {
            // (A room there is no getting out of, whatever he does to it: next door somebody else is being tested.)
            boolean side = x == -3 || x == 9 || z == -3 || z == 16;
            h.setBlock(x, UP + y, z, side || y == -1 || y == 9 ? Blocks.BEDROCK : y == 0 ? Blocks.STONE : Blocks.AIR);
        }
        t.who = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3.5, UP + 1, 1.5));
        t.who.setMode(TrainingDummy.Mode.STAND);
        t.it = h.spawn(ModEntities.KO_GUY, new Vec3(3.5, UP + 1, 1.5 + far));
        t.it.setMinds(false);
        t.it.setOnly(t.who);
        t.it.setYRot(180);
        return t;
    }

    private void hit(float damage) {
        HitResolver.resolve(Hit.builder(who, "test").damage(damage).tag(AttackTag.MELEE).noComboScaling().build(), it);
    }

    @GameTest(maxTicks = 120)
    public void springsOffTheWallAndBites(GameTestHelper h) {
        KoGuyTests t = of(h, 7);
        float health = t.who.getHealth();
        boolean[] clung = {false}, bit = {false};
        h.runAfterDelay(3, () -> t.it.springs(h.getLevel(), t.who, 1));
        h.onEachTick(() -> {
            Mood m = t.it.mood();
            if (m == Mood.CLING) {
                clung[0] = true;
                Direction up = t.it.surface();
                Vec3 foot = KoGuy.feet(t.it.position(), up);
                if (h.getLevel().getBlockState(net.minecraft.core.BlockPos.containing(foot.subtract(up.getUnitVec3().scale(0.2)))).isAir()) h.fail("there is nothing under his feet, " + up);
            }
            if (!h.getLevel().noCollision(t.it, t.it.getBoundingBox().deflate(0.1))) h.fail("he is in the wall, at " + m);
            if (m == Mood.BITE) bit[0] = true;
            if (bit[0] && m == Mood.WATCH) {
                if (!clung[0]) h.fail("he was to go by way of somewhere");
                if (t.who.getHealth() > health - 4) h.fail("that was three bites and a throw: " + (health - t.who.getHealth()));
                if (Combat.state(t.who).has(CombatStatus.GRABBED)) h.fail("he still has hold of them");
                h.succeed();
            }
        });
    }

    /** He can't turn in the air. What he bites instead he is stuck in. */
    @GameTest(maxTicks = 120)
    public void isStuckInWhatHeBitesInstead(GameTestHelper h) {
        KoGuyTests t = of(h, 7);
        float health = t.who.getHealth();
        boolean[] stuck = {false};
        h.runAfterDelay(3, () -> t.it.springs(h.getLevel(), t.who, 0));
        h.onEachTick(() -> {
            if (t.it.mood() == Mood.POUNCE) t.who.setPos(h.absoluteVec(new Vec3(8, UP + 1, 1.5)));
            if (t.it.mood() == Mood.STUCK) stuck[0] = true;
            if (stuck[0] && t.it.mood() == Mood.WATCH) {
                if (t.who.getHealth() < health) h.fail("they weren't there any more");
                h.succeed();
            }
        });
    }

    @GameTest(maxTicks = 80)
    public void isSwattedOutOfTheAir(GameTestHelper h) {
        KoGuyTests t = of(h, 8);
        boolean[] done = {false};
        h.runAfterDelay(3, () -> t.it.springs(h.getLevel(), t.who, 1));
        h.onEachTick(() -> {
            if (!done[0] && t.it.mood() == Mood.LEAP && t.it.getY() > t.who.getY() + 0.6) {
                done[0] = true;
                t.hit(5);
                if (t.it.mood() != Mood.FALL) h.fail("he was to come down, not " + t.it.mood());
            }
            if (done[0] && t.it.onGround() && t.it.mood() == Mood.FALL) h.succeed();
        });
    }

    @GameTest(maxTicks = 80)
    public void hasFourArms(GameTestHelper h) {
        KoGuyTests t = of(h, 2.2);
        float health = t.who.getHealth();
        h.runAfterDelay(3, () -> t.it.set(Mood.FLURRY));
        h.runAfterDelay(3 + Mood.FLURRY.ticks, () -> {
            float took = health - t.who.getHealth();
            if (took < 5) h.fail("four fists, and all of them at once: " + took);
            if (took > 14) h.fail("that is too much for one go: " + took);
            h.succeed();
        });
    }

    /** "What's that behind you?" They stepped aside; and it is his tail that is in the floor, and it comes off. */
    @GameTest(maxTicks = 120)
    public void losesHisTail(GameTestHelper h) {
        KoGuyTests t = of(h, 4);
        float health = t.who.getHealth();
        h.runAfterDelay(3, () -> t.it.set(Mood.SLY));
        h.runAfterDelay(3 + 27, () -> t.who.setPos(t.who.position().add(3, 0, 0)));
        h.runAfterDelay(3 + 35, () -> {
            if (t.who.getHealth() < health) h.fail("they had stepped aside");
            if (t.it.mood() != Mood.TAIL) h.fail("it was to be stuck, not " + t.it.mood());
            t.hit(6);
        });
        h.runAfterDelay(3 + 48, () -> t.hit(6));
        h.runAfterDelay(3 + 50, () -> {
            if (t.it.tailed()) h.fail("that was enough to have it off");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80)
    public void stabsWhoeverLooksRound(GameTestHelper h) {
        KoGuyTests t = of(h, 4);
        float health = t.who.getHealth();
        h.runAfterDelay(3, () -> t.it.set(Mood.SLY));
        h.runAfterDelay(3 + 34, () -> {
            if (t.who.getHealth() > health - 4) h.fail("right through them, it was to go: " + (health - t.who.getHealth()));
            if (!t.it.tailed()) h.fail("and out again");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60)
    public void isShutUp(GameTestHelper h) {
        KoGuyTests t = of(h, 3);
        h.runAfterDelay(3, () -> t.it.set(Mood.BRAG));
        h.runAfterDelay(14, () -> {
            if (t.it.says() < 0) h.fail("he was in the middle of saying something");
            t.hit(4);
            if (t.it.mood() != Mood.SHH) h.fail("both hands over his mouth, not " + t.it.mood());
            h.succeed();
        });
    }

    /** On his wings: he gets off the floor, and stays within reach of a good jump. */
    @GameTest(maxTicks = 130)
    public void flies(GameTestHelper h) {
        KoGuyTests t = of(h, 5);
        double[] range = {99, -99};
        h.runAfterDelay(3, () -> t.it.set(Mood.FLUTTER, 70));
        for (int i = 20; i < 62; i++) h.runAfterDelay(i, () -> {
            double y = t.it.getY() - t.who.getY();
            range[0] = Math.min(range[0], y);
            range[1] = Math.max(range[1], y);
        });
        h.runAfterDelay(64, () -> {
            if (range[0] < 0.4 || range[1] > 6) h.fail("between " + range[0] + " and " + range[1]);
            // (Much too heavy for them: he sinks, and is caught.)
            if (range[1] - range[0] < 0.3) h.fail("he hangs there like a lamp: " + range[0] + " to " + range[1]);
            t.hit(5);
            if (t.it.mood() != Mood.FALL || t.it.isNoGravity()) h.fail("down with him");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60)
    public void stopsFindingItFunny(GameTestHelper h) {
        KoGuyTests t = of(h, 3);
        h.runAfterDelay(3, () -> {
            t.hit(t.it.getMaxHealth() * 0.6f);
            if (t.it.mood() != Mood.TURN) h.fail("under half of it he turns, not " + t.it.mood());
        });
        h.runAfterDelay(40, () -> {
            if (!t.it.cold()) h.fail("and is another after it");
            h.succeed();
        });
    }

    /** You can have him in a combination; but not for ever. */
    @GameTest(maxTicks = 140)
    public void getsAHandFree(GameTestHelper h) {
        KoGuyTests t = of(h, 2);
        int[] held = {0};
        h.onEachTick(() -> {
            if (h.getTick() < 4) return;
            if (Combat.state(t.it).isEvading()) {
                if (held[0] < 20) h.fail("that was no time at all: " + held[0]);
                h.succeed();
                return;
            }
            if (h.getTick() % 8 == 0) {
                t.hit(1);
                Statuses.apply(t.it, CombatStatus.HITSTUN, 12);
            }
            if (Combat.state(t.it).actionsLocked()) held[0]++;
        });
    }

    /** The end of him, once; and somebody learns something from it. */
    @GameTest(maxTicks = 120)
    public void isWorthSomething(GameTestHelper h) {
        KoGuyTests t = of(h, 3);
        h.assertTrue(Trees.worth(t.it) == 4, "as much as anything there is: " + Trees.worth(t.it));
        h.runAfterDelay(3, () -> {
            t.it.setHealth(5);
            t.hit(50);
            if (t.it.mood() != Mood.DOWN || !t.it.isAlive()) h.fail("he has something to say first, " + t.it.mood());
            t.hit(50);
            if (!t.it.isAlive()) h.fail("he is down already");
        });
        h.runAfterDelay(3 + Mood.DOWN.ticks + 3, () -> {
            if (!t.it.isRemoved()) h.fail("that was him");
            h.succeed();
        });
    }

    /** Left to himself he does one thing after another, and not the same one. */
    @GameTest(maxTicks = 420)
    public void isNeverStill(GameTestHelper h) {
        KoGuyTests t = of(h, 6);
        t.it.setMinds(true);
        t.who.setHealth(t.who.getMaxHealth());
        Set<Mood> seen = EnumSet.noneOf(Mood.class);
        Vec3 from = t.it.position();
        h.onEachTick(() -> {
            seen.add(t.it.mood());
            if (t.it.position().distanceTo(from) > 40) h.fail("where is he off to?");
        });
        h.runAfterDelay(400, () -> {
            if (seen.size() < 6) h.fail("is that all? " + seen);
            h.succeed();
        });
    }

    /** One that haunts the Hush comes from a little way off, and stands on the ground. */
    @GameTest
    public void comesFromALittleWayOff(GameTestHelper h) {
        var p = h.makeMockServerPlayerInLevel();
        var at = h.absolutePos(new net.minecraft.core.BlockPos(3, 2, 3));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) h.getLevel().getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z);
        p.snapTo(at.getX() + 0.5, h.getLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), at.getZ() + 0.5, 0, 0);
        h.assertTrue(dev.rick.jjk.curse.Haunts.comes(h.getLevel(), p, false), "there was room for him");
        var all = h.getLevel().getEntitiesOfClass(KoGuy.class, p.getBoundingBox().inflate(34), e -> e.tickCount == 0 && e.getY() < p.getY() + 14);
        h.assertTrue(all.size() == 1, "one of them: " + all.size());
        KoGuy k = all.getFirst();
        double far = k.position().subtract(p.position()).horizontalDistance();
        k.discard();
        h.assertTrue(far > 18 && far < 32, "near enough to be heard, and no nearer: " + far);
        h.succeed();
    }
}
