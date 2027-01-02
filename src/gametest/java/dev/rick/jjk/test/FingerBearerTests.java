package dev.rick.jjk.test;

import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.bearer.Route;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The Finger Bearer, while it is still only playing: it finds you, it is behind you without having gone there, and it has one blast. */
public class FingerBearerTests {
    private static TrainingDummy someone(GameTestHelper h, FingerBearer[] it) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -2, -2, 9, 18);
        for (int x = -2; x < 9; x++) for (int z = -2; z < 18; z++) h.setBlock(x, 0, z, Blocks.STONE);
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3, 1, 0.5));
        d.setMode(TrainingDummy.Mode.STAND);
        it[0] = h.spawn(ModEntities.FINGER_BEARER, new Vec3(3, 1, 6.9));
        it[0].setOnly(d);
        return d;
    }

    @GameTest(maxTicks = 100)
    public void standsAndWatches(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        it[0].set(FingerBearer.Mood.WATCH, 100);
        Vec3 from = it[0].position();
        h.runAfterDelay(30, () -> {
            if (it[0].watched() != d) h.fail("it has its eyes on " + it[0].watched());
            if (it[0].position().distanceTo(from) > 0.2) h.fail("it was to stand there");
            h.succeed();
        });
    }

    /** Coming for you, it takes its time, and stops short. */
    @GameTest(maxTicks = 120)
    public void isNeverSeenToHurry(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        it[0].set(FingerBearer.Mood.STROLL, 100);
        Vec3[] was = {it[0].position()};
        Vec3 from = was[0];
        for (int i = 1; i <= 30; i++) h.runAfterDelay(i, () -> {
            double step = it[0].position().subtract(was[0]).horizontalDistance();
            if (step > FingerBearer.STROLLS + 0.02) h.fail("that is hurrying: " + step);
            was[0] = it[0].position();
        });
        h.runAfterDelay(31, () -> {
            if (from.distanceTo(was[0]) < 0.8) h.fail("it only got " + from.distanceTo(was[0]));
            if (was[0].distanceTo(d.position()) > from.distanceTo(d.position())) h.fail("the other way");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void blastsWhoeverIsInFrontOfIt(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        float health = d.getHealth();
        it[0].set(FingerBearer.Mood.BLAST, FingerBearer.LOWERS);
        h.runAfterDelay(FingerBearer.FIRES - 2, () -> {
            if (d.getHealth() < health) h.fail("its hand is only just up");
        });
        h.runAfterDelay(FingerBearer.SPENT, () -> {
            if (d.getHealth() >= health) h.fail("that went right through them");
            if (health - d.getHealth() > 10) h.fail("once, not every tick: " + (health - d.getHealth()));
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void missesWhoeverStepsAside(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        float health = d.getHealth();
        it[0].set(FingerBearer.Mood.BLAST, FingerBearer.LOWERS);
        h.runAfterDelay(FingerBearer.AIMS + 2, () -> d.setPos(d.position().add(3, 0, 0)));
        h.runAfterDelay(FingerBearer.SPENT, () -> {
            if (d.getHealth() < health) h.fail("it had already made up its mind where");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void isBehindYouWithNothingInBetween(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        d.setPos(d.position().add(0, 0, 2.5));
        d.setYRot(0);
        d.setYHeadRot(0);
        float health = d.getHealth();
        it[0].phase(0);
        h.runAfterDelay(FingerBearer.STILL + 2, () -> {
            Vec3 to = it[0].position().subtract(d.position());
            if (to.z > -FingerBearer.NEAR * 0.5 || to.horizontalDistance() > FingerBearer.NEAR + 0.3) h.fail("it was to be behind them, and is " + to + " from them");
            if (!h.getLevel().noCollision(it[0])) h.fail("it is in a wall");
            if (d.getHealth() < health) h.fail("it does no harm yet");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 20)
    public void isAHeadTaller(GameTestHelper h) {
        float tall = ModEntities.FINGER_BEARER.getDimensions().height();
        if (tall < 2.2f || tall > 2.4f) h.fail("a head taller than a player is about 2.3 blocks, not " + tall);
        h.succeed();
    }

    /** Round a wall and round a person, never through either; and where there is no way, it doesn't say there is one. */
    @GameTest(maxTicks = 40)
    public void goesRoundThings(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        for (int x = 0; x < 6; x++) for (int y = 1; y < 5; y++) h.setBlock(x, y, 4, Blocks.STONE);
        d.setPos(h.absoluteVec(new Vec3(6.6, 1, 2.5)));
        h.runAfterDelay(2, () -> {
            var level = h.getLevel();
            Vec3 from = h.absoluteVec(new Vec3(3, 1, 6.5)), to = h.absoluteVec(new Vec3(3, 1, 1));
            var others = Route.between(level, it[0], from, to);
            if (others.isEmpty()) h.fail("it didn't see who is there");
            var way = Route.find(level, others, from, to);
            if (way == null) h.fail("there is a way round");
            double long_ = 0;
            for (int i = 0; i < way.size(); i++) {
                Vec3 p = way.get(i);
                var body = new net.minecraft.world.phys.AABB(p.x - 0.28, p.y + 0.05, p.z - 0.28, p.x + 0.28, p.y + 2, p.z + 0.28);
                if (!level.noCollision(body)) h.fail("through the wall at " + p);
                for (var o : others) if (o.intersects(body)) h.fail("through somebody at " + p);
                if (i == 0) continue;
                double step = p.distanceTo(way.get(i - 1));
                if (step > 0.9) h.fail("a gap of " + step);
                long_ += step;
            }
            if (long_ < 7) h.fail("too short to have gone round: " + long_);
            for (int x = -3; x <= 9; x++) for (int y = 1; y < 6; y++) h.setBlock(x, y, 4, Blocks.STONE);
            for (int x = -3; x <= 9; x++) for (int z = -3; z <= 4; z++) for (int y = 1; y < 6; y++) if (x == -3 || x == 9 || z == -3) h.setBlock(x, y, z, Blocks.STONE);
            if (Route.find(level, List.of(), from, to) != null) h.fail("that is walled off");
            h.succeed();
        });
    }

    private static void hit(GameTestHelper h, TrainingDummy d, FingerBearer it, float damage) {
        HitResolver.resolve(Hit.builder(d, "test").damage(damage).tag(AttackTag.MELEE).noComboScaling().build(), it);
    }

    private static TrainingDummy near(GameTestHelper h, FingerBearer[] it) {
        TrainingDummy d = someone(h, it);
        it[0].setPos(h.absoluteVec(new Vec3(3, 1, 2.6)));
        it[0].setYRot(180);
        d.setYRot(0);
        d.setYHeadRot(0);
        it[0].set(FingerBearer.Mood.WATCH, 400);
        return d;
    }

    /** One swing it isn't there for; the next one is yours. */
    @GameTest(maxTicks = 60)
    public void slipsTheFirstAndNotTheSecond(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = near(h, it);
        float[] health = {0};
        h.runAfterDelay(5, () -> {
            health[0] = it[0].getHealth();
            d.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        });
        h.runAfterDelay(8, () -> {
            if (it[0].mood() != FingerBearer.Mood.SLIP) h.fail("it was to lean out of that, not " + it[0].mood());
            hit(h, d, it[0], 5);
            if (it[0].getHealth() < health[0]) h.fail("that was to go past it");
        });
        h.runAfterDelay(16, () -> {
            d.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
            hit(h, d, it[0], 5);
            if (it[0].getHealth() >= health[0]) h.fail("that one was to go in");
            h.succeed();
        });
    }

    /** With nobody doing anything it does nothing either: not a step. */
    @GameTest(maxTicks = 60)
    public void standsDeadStill(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = near(h, it);
        Vec3 from = it[0].position();
        for (int i = 1; i < 40; i++) h.runAfterDelay(i, () -> {
            if (it[0].mood() != FingerBearer.Mood.WATCH) h.fail("nobody asked for " + it[0].mood());
            if (it[0].position().distanceTo(from) > 0.01) h.fail("it moved");
        });
        h.runAfterDelay(41, h::succeed);
    }

    /** Hide behind your arms and it knocks, and then they are out of the way. */
    @GameTest(maxTicks = 90)
    public void pokesAtAGuard(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = near(h, it);
        dev.rick.jjk.core.combat.Combat.state(d).startGuard(h.getLevel().getGameTime());
        d.setYRot(0);
        h.succeedWhen(() -> {
            d.setYHeadRot(0);
            if (it[0].mood() != FingerBearer.Mood.POKE) h.fail("it has seen that guard");
        });
    }

    /** While it is playing it can't be made to take the last of you. */
    @GameTest(maxTicks = 60)
    public void pullsItsBlowsWhileItPlays(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = near(h, it);
        d.setHealth(d.getMaxHealth() * 0.15f);
        float left = d.getHealth();
        it[0].setMinds(false);
        it[0].set(FingerBearer.Mood.SWAT, FingerBearer.Mood.SWAT.ticks);
        h.runAfterDelay(FingerBearer.Mood.SWAT.lands + 10, () -> {
            if (d.getHealth() < left - 0.01f) h.fail("it was only to knock them about");
            if (d.position().distanceTo(h.absoluteVec(new Vec3(3, 1, 0.5))) < 0.3) h.fail("it was to knock them about");
            h.succeed();
        });
    }

    /** What it lands when it means it: worse than while it plays, and not more than a third of a Yuji at a time. */
    @GameTest(maxTicks = 60)
    public void isMeantToBeLivedThrough(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = near(h, it);
        d.setHealth(d.getMaxHealth());
        float had = d.getHealth();
        it[0].setMinds(false);
        it[0].setCold(true);
        it[0].set(FingerBearer.Mood.SWAT, FingerBearer.Mood.SWAT.ticks);
        h.runAfterDelay(FingerBearer.Mood.SWAT.lands + 10, () -> {
            float took = had - d.getHealth();
            if (took < 3.5f || took > 17 / 3f) h.fail("it took " + took);
            h.succeed();
        });
    }

    /** Hurt it enough and it stops playing; and it only goes down when it has shown that it does. */
    @GameTest(maxTicks = 220)
    public void stopsPlayingAndThenGoesDown(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = near(h, it);
        it[0].setMinds(false);
        h.runAfterDelay(3, () -> {
            if (it[0].cold()) h.fail("so soon?");
            d.setHealth(1);
            hit(h, d, it[0], it[0].getMaxHealth() * 0.35f);
            if (it[0].mood() != FingerBearer.Mood.TURN) h.fail("that was to change its mind, not " + it[0].mood());
        });
        h.runAfterDelay(FingerBearer.Mood.TURN.ticks + 6, () -> {
            if (!it[0].cold()) h.fail("it is still playing");
            if (d.getHealth() < d.getMaxHealth()) h.fail("and that starts with all of them, not " + d.getHealth());
            hit(h, d, it[0], 9999);
            if (it[0].mood() != FingerBearer.Mood.DOWN || !it[0].isAlive()) h.fail("on its knees first");
        });
        h.runAfterDelay(FingerBearer.Mood.TURN.ticks + 10 + FingerBearer.Mood.DOWN.ticks, () -> {
            if (it[0].isAlive()) h.fail("that was the end of it");
            h.succeed();
        });
    }

    /** Run, and it is there before you. */
    @GameTest(maxTicks = 90)
    public void isThereBeforeYou(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        // (The test's own walls would be in its way.)
        for (int x = -2; x < 9; x++) for (int z = -2; z < 18; z++) for (int y = 1; y < 6; y++) h.setBlock(x, y, z, Blocks.AIR);
        it[0].setPos(h.absoluteVec(new Vec3(3, 1, 0.5)));
        d.setPos(h.absoluteVec(new Vec3(3, 1, 4)));
        it[0].set(FingerBearer.Mood.WATCH, 400);
        boolean[] gone = {false};
        for (int i = 1; i < 60; i++) h.runAfterDelay(i, () -> {
            if (gone[0]) return;
            d.setYRot(0);
            d.setYHeadRot(0);
            if (d.getZ() < h.absoluteVec(new Vec3(3, 1, 13)).z) d.setPos(d.position().add(0, 0, 0.26));
            if (it[0].getZ() > d.getZ()) gone[0] = true;
        });
        h.runAfterDelay(61, () -> {
            if (!gone[0]) h.fail("it let them go: " + it[0].mood() + " " + it[0].position().subtract(d.position()) + " " + Route.find(h.getLevel(), List.of(), it[0].position(), d.position()));
            h.succeed();
        });
    }

    /** It does that, with no mind of its own, to whoever is in front of it. */
    private static TrainingDummy does(GameTestHelper h, FingerBearer[] it, FingerBearer.Mood m, boolean cold) {
        TrainingDummy d = near(h, it);
        // (The test's own walls would be in the way.)
        for (int x = -2; x < 9; x++) for (int z = -2; z < 18; z++) for (int y = 1; y < 6; y++) h.setBlock(x, y, z, Blocks.AIR);
        d.setPos(h.absoluteVec(new Vec3(3, 1, 4)));
        it[0].setPos(h.absoluteVec(new Vec3(3, 1, 2)));
        it[0].setMinds(false);
        it[0].setCold(cold);
        it[0].setYRot(0);
        it[0].set(m, m.ticks);
        return d;
    }

    private static int holes(GameTestHelper h) {
        int n = 0;
        for (int x = -2; x < 9; x++) for (int z = -2; z < 18; z++) if (h.getBlockState(new net.minecraft.core.BlockPos(x, 0, z)).isAir()) n++;
        return n;
    }

    /** An ordinary fist: they go flying, and where they come down there is a hole. */
    @GameTest(maxTicks = 120)
    public void whoeverItHitsFliesAndLeavesAHole(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.JAB, false);
        Vec3 from = d.position();
        double[] up = {0};
        boolean[] flew = {false};
        int[] upright = {0};
        h.onEachTick(() -> {
            up[0] = Math.max(up[0], d.getY() - from.y);
            flew[0] |= dev.rick.jjk.bearer.Flung.flying(d);
            if (d.getY() - from.y > 0.3 && !dev.rick.jjk.core.combat.Combat.state(d).has(dev.rick.jjk.core.combat.CombatStatus.LAUNCHED)) upright[0]++;
        });
        h.succeedWhen(() -> {
            h.assertTrue(flew[0] && up[0] > 0.5, "Off their feet: " + up[0]);
            h.assertTrue(upright[0] < 3, "Nobody stands about in the air: " + upright[0]);
            h.assertTrue(holes(h) > 2, "A hole where they land: " + holes(h));
            h.assertTrue(d.position().subtract(from).horizontalDistance() > 2, "And a way off");
        });
    }

    /** Two fingers: no use in that hand for a while. But they can walk. */
    @GameTest(maxTicks = 60)
    public void numbsTheHand(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.SEVER, false);
        h.runAfterDelay(FingerBearer.Mood.SEVER.lands + 8, () -> {
            var s = dev.rick.jjk.core.combat.Combat.state(d);
            h.assertTrue(s.has(dev.rick.jjk.core.combat.CombatStatus.NUMB), "Numb");
            h.assertTrue(!dev.rick.jjk.core.combat.CombatStatus.NUMB.locksMovement, "But not rooted");
            h.succeed();
        });
    }

    /** Behind your arms, its two fingers find nothing. */
    @GameTest(maxTicks = 60)
    public void aGuardKeepsTheHand(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.SEVER, false);
        d.setYRot(180);
        d.setYHeadRot(180);
        dev.rick.jjk.core.combat.Combat.state(d).startGuard(h.getLevel().getGameTime());
        h.runAfterDelay(FingerBearer.Mood.SEVER.lands + 8, () -> {
            h.assertTrue(!dev.rick.jjk.core.combat.Combat.state(d).has(dev.rick.jjk.core.combat.CombatStatus.NUMB), "Still theirs");
            h.succeed();
        });
    }

    /** Your fist in its hand: up you go by it, there you hang, and then it has had enough of you. */
    @GameTest(maxTicks = 100)
    public void holdsThemUp(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.CATCH, true);
        float health = d.getHealth();
        for (int t : new int[] {FingerBearer.UP + 4, FingerBearer.DROPS - 3}) h.runAfterDelay(t, () -> {
            double y = h.relativeVec(d.position()).y;
            h.assertTrue(y > 1 + FingerBearer.HANGS_UP - 0.15, "Off the floor: " + y);
            h.assertTrue(d.distanceTo(it[0]) < 1.6, "And in its hand: " + d.distanceTo(it[0]));
            var state = dev.rick.jjk.core.combat.Combat.state(d);
            h.assertTrue(state.has(dev.rick.jjk.core.combat.CombatStatus.DANGLING) && state.has(dev.rick.jjk.core.combat.CombatStatus.GRABBED), "With nothing they can do about it");
            h.assertTrue(d.getHealth() >= health, "It hasn't hurt them yet");
        });
        h.runAfterDelay(FingerBearer.Mood.CATCH.lands + 8, () -> {
            h.assertTrue(!dev.rick.jjk.core.combat.Combat.state(d).has(dev.rick.jjk.core.combat.CombatStatus.DANGLING), "It let go");
            h.assertTrue(d.getHealth() < health, "And that hurt");
            h.assertTrue(d.distanceTo(it[0]) > 3, "And they are on their way: " + d.distanceTo(it[0]));
            h.succeed();
        });
    }

    /** A punch that isn't one: until it has had its laugh they can't move. When it isn't playing it doesn't do that. */
    @GameTest(maxTicks = 100)
    public void toysWithThem(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.STOP, false);
        float health = d.getHealth();
        var state = dev.rick.jjk.core.combat.Combat.state(d);
        h.runAfterDelay(15, () -> {
            h.assertTrue(state.has(dev.rick.jjk.core.combat.CombatStatus.DREAD) && state.has(dev.rick.jjk.core.combat.CombatStatus.TOYED), "Too frightened to move");
            h.assertTrue(d.getHealth() >= health, "It never touched them");
        });
        h.runAfterDelay(FingerBearer.Mood.STOP.lands + 1, () -> h.assertTrue(!state.has(dev.rick.jjk.core.combat.CombatStatus.DREAD) && !state.has(dev.rick.jjk.core.combat.CombatStatus.TOYED), "And then they can"));
        h.runAfterDelay(FingerBearer.Mood.STOP.ticks + 4, () -> {
            it[0].setCold(true);
            it[0].set(FingerBearer.Mood.TAUNT, FingerBearer.Mood.TAUNT.ticks);
        });
        h.runAfterDelay(FingerBearer.Mood.STOP.ticks + 16, () -> {
            h.assertTrue(!state.has(dev.rick.jjk.core.combat.CombatStatus.DREAD), "No more games");
            h.succeed();
        });
    }

    /** It makes you look at each of those once. After that you can do as you like while it does it. */
    @GameTest(maxTicks = 160)
    public void makesYouLookOnce(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.WATCH, false);
        d.discard();
        var p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.setPos(it[0].position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, it[0].getYRot()).scale(1.6)));
        it[0].setOnly(p);
        var toyed = dev.rick.jjk.core.combat.CombatStatus.TOYED;
        var state = dev.rick.jjk.core.combat.Combat.state(p);
        it[0].set(FingerBearer.Mood.STOP, FingerBearer.Mood.STOP.ticks);
        h.runAfterDelay(18, () -> h.assertTrue(state.has(toyed), "The first time it does"));
        h.runAfterDelay(60, () -> {
            h.assertTrue(!state.has(toyed), "And lets them go");
            it[0].set(FingerBearer.Mood.STOP, FingerBearer.Mood.STOP.ticks);
        });
        h.runAfterDelay(78, () -> {
            h.assertTrue(!state.has(toyed) && !state.has(dev.rick.jjk.core.combat.CombatStatus.DREAD), "Not the second time");
            it[0].set(FingerBearer.Mood.POKE, FingerBearer.Mood.POKE.ticks);
        });
        h.runAfterDelay(84, () -> {
            h.assertTrue(state.has(toyed), "But another one is another one");
            p.discard();
            h.succeed();
        });
    }

    /** Somebody else can make it let go. */
    @GameTest(maxTicks = 100)
    public void letsGoWhenItIsStopped(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.CATCH, true);
        h.runAfterDelay(FingerBearer.UP + 4, () -> it[0].set(FingerBearer.Mood.REEL, 20));
        h.runAfterDelay(FingerBearer.UP + 16, () -> {
            var state = dev.rick.jjk.core.combat.Combat.state(d);
            h.assertTrue(!state.has(dev.rick.jjk.core.combat.CombatStatus.DANGLING) && !state.has(dev.rick.jjk.core.combat.CombatStatus.GRABBED), "It has nobody");
            h.assertTrue(h.relativeVec(d.position()).y < 1.1, "And they are back on their feet");
            h.succeed();
        });
    }

    /** All of it behind one fist: step out of the way and it is the floor that gets it. */
    @GameTest(maxTicks = 100)
    public void itsFistGoesIntoTheFloor(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.PUNCH, true);
        float health = d.getHealth();
        h.runAfterDelay(FingerBearer.THERE + 2, () -> d.setPos(d.position().add(5, 0, 5)));
        h.runAfterDelay(FingerBearer.Mood.PUNCH.lands + 6, () -> {
            h.assertTrue(d.getHealth() == health, "It missed");
            h.assertTrue(holes(h) > 3, "And there is a hole: " + holes(h));
            h.assertTrue(it[0].mood() == FingerBearer.Mood.PUNCH, "And it is still there for a moment");
            h.succeed();
        });
    }

    /** By the collar, and then there is a wall. */
    @GameTest(maxTicks = 100)
    public void takesThemToTheWall(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.DRIVE, true);
        float health = d.getHealth();
        for (int x = -2; x < 9; x++) for (int y = 1; y < 6; y++) h.setBlock(x, y, 13, Blocks.STONE);
        h.runAfterDelay(FingerBearer.Mood.DRIVE.lands + 5, () -> h.assertTrue(dev.rick.jjk.core.combat.Combat.state(d).has(dev.rick.jjk.core.combat.CombatStatus.GRABBED), "It has them"));
        h.runAfterDelay(FingerBearer.MEETS + 3, () -> {
            double z = h.relativeVec(d.position()).z;
            h.assertTrue(z > 11 && z < 13.5, "Against the wall: " + z);
            h.assertTrue(d.getHealth() < health, "And that hurt");
            h.assertTrue(h.getBlockState(new net.minecraft.core.BlockPos(3, 2, 13)).isAir(), "And the wall is none the better for it");
            h.succeed();
        });
    }

    /** It goes on and on, and pushes them away with it. */
    @GameTest(maxTicks = 100)
    public void poursItOn(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.POUR, true);
        d.setPos(h.absoluteVec(new Vec3(3, 1, 7)));
        float[] health = {d.getHealth(), 0};
        h.runAfterDelay(28, () -> health[1] = d.getHealth());
        h.runAfterDelay(FingerBearer.POURED + 2, () -> {
            h.assertTrue(health[1] < health[0], "It burns");
            h.assertTrue(d.getHealth() < health[1], "And goes on burning");
            h.assertTrue(h.relativeVec(d.position()).z > 8, "And they are not where they were");
            h.succeed();
        });
    }

    /** Everybody round it, whichever side they are on. */
    @GameTest(maxTicks = 100)
    public void burstsOnAllSides(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.BURST, true), o = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(1, 1, 2));
        o.setMode(TrainingDummy.Mode.STAND);
        float a = d.getHealth(), b = o.getHealth();
        h.runAfterDelay(FingerBearer.Mood.BURST.lands + 8, () -> {
            h.assertTrue(d.getHealth() < a && o.getHealth() < b, "Both of them");
            h.assertTrue(o.getX() < h.absoluteVec(new Vec3(0.4, 1, 2)).x, "Each their own way");
            h.assertTrue(holes(h) > 3, "And the floor");
            h.succeed();
        });
    }

    /** Its laugh costs them next to nothing but where they stood. */
    @GameTest(maxTicks = 100)
    public void laughsThemOffTheirFeet(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.LAUGH, false);
        float a = d.getHealth();
        Vec3 from = d.position();
        h.runAfterDelay(FingerBearer.Mood.LAUGH.lands + 14, () -> {
            h.assertTrue(a - d.getHealth() < 3, "It is only laughing: " + (a - d.getHealth()));
            h.assertTrue(d.position().subtract(from).horizontalDistance() > 1.5, "All the same");
            h.succeed();
        });
    }

    /** As {@link #does}, with a wall {@code z} along, and a guard up if they like (raised long enough ago not to be a parry). */
    private static TrainingDummy struck(GameTestHelper h, FingerBearer[] it, FingerBearer.Mood mood, boolean guard, int z) {
        TrainingDummy d = does(h, it, mood, true);
        if (z > 0) for (int x = -2; x < 9; x++) for (int y = 1; y < 6; y++) for (int k = 0; k < 2; k++) h.setBlock(x, y, z + k, Blocks.STONE);
        if (guard) {
            var s = dev.rick.jjk.core.combat.Combat.state(d);
            d.setYRot(180);
            d.setYHeadRot(180);
            s.startGuard(h.getLevel().getGameTime() - 20);
            h.onEachTick(() -> {
                d.setYRot(180);
                d.setYHeadRot(180);
            });
        }
        return d;
    }

    /** Behind a guard, all it has doesn't take them off their feet; it takes them a long way back on them. */
    @GameTest(maxTicks = 120)
    public void aGuardKeepsThemOnTheirFeetAllTheWayBack(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = does(h, it, FingerBearer.Mood.WATCH, false);
        h.runAfterDelay(3, () -> dev.rick.jjk.bearer.Flung.braces(h.getLevel(), it[0], d, new Vec3(0, 0, 0.8), 2));
        Vec3 from = d.position();
        double[] up = {0}, fast = {0};
        Vec3[] was = {from};
        boolean[] braced = {false}, down = {false};
        h.onEachTick(() -> {
            up[0] = Math.max(up[0], d.getY() - from.y);
            fast[0] = Math.max(fast[0], d.position().subtract(was[0]).horizontalDistance());
            was[0] = d.position();
            braced[0] |= dev.rick.jjk.bearer.Flung.braced(d);
            down[0] |= dev.rick.jjk.core.combat.Combat.state(d).isDowned();
        });
        h.succeedWhen(() -> {
            h.assertTrue(braced[0] && !dev.rick.jjk.bearer.Flung.braced(d), "Back, and then to a stop");
            h.assertTrue(up[0] < 0.1 && !down[0], "On their feet: " + up[0]);
            h.assertTrue(fast[0] > 0.85, "Hard: " + fast[0]);
            h.assertTrue(d.position().subtract(from).horizontalDistance() > 6, "A long way: " + d.position().subtract(from).horizontalDistance());
            h.assertTrue(d.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FRICTION_MODIFIER) == 1, "And the floor is a floor again");
        });
    }

    /** With a wall close behind them the guard is no help: they go into it, and that hurts. */
    @GameTest(maxTicks = 120)
    public void theWallBehindAGuardIsStillAWall(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = struck(h, it, FingerBearer.Mood.PUNCH, true, 9);
        float health = d.getHealth();
        h.succeedWhen(() -> {
            h.assertTrue(h.getBlockState(new net.minecraft.core.BlockPos(3, 2, 9)).isAir(), "A hole in the wall");
            h.assertTrue(d.getHealth() < health - 0.8f && d.getHealth() > health - 4, "And it hurt: " + (health - d.getHealth()));
        });
    }

    /** Nothing in the way of it: through the air, down, and then along the floor on their back; and then it is over. */
    @GameTest(maxTicks = 160)
    public void theyComeDownAndGoOnOnTheirBack(GameTestHelper h) {
        FingerBearer[] it = {null};
        // (Gently, for it: a test has only so much floor, and only the one chunk of it runs.)
        TrainingDummy d = does(h, it, FingerBearer.Mood.WATCH, false);
        h.runAfterDelay(3, () -> dev.rick.jjk.bearer.Flung.off(h.getLevel(), it[0], d, new Vec3(0, 0, 0.75), 0.9f));
        Vec3[] lay = {null};
        boolean[] over = {false};
        h.onEachTick(() -> {
            boolean on = dev.rick.jjk.bearer.Flung.skidding(d);
            if (on && lay[0] == null) lay[0] = d.position();
            if (on && !dev.rick.jjk.core.combat.Combat.state(d).isDowned()) h.fail("lying down, then");
            over[0] |= lay[0] != null && !on;
        });
        h.succeedWhen(() -> {
            h.assertTrue(lay[0] != null && over[0], "On their back, and then not");
            h.assertTrue(d.position().subtract(lay[0]).horizontalDistance() > 1.2, "Along the floor: " + d.position().subtract(lay[0]).horizontalDistance());
            h.assertTrue(!dev.rick.jjk.core.combat.Combat.state(d).isDowned(), "And up again");
        });
    }

    /** How big the hole in a wall is goes by how fast they were when they got there. */
    @GameTest
    public void aWallGoesByHowFastTheyWere(GameTestHelper h) {
        h.assertTrue(dev.rick.jjk.bearer.Flung.power(0.7) < 0.7 && dev.rick.jjk.bearer.Flung.power(2.5) > 1.8, "Slow is little and fast is a lot");
        h.assertTrue(dev.rick.jjk.bearer.Flung.wide(dev.rick.jjk.bearer.Flung.power(2.5)) > dev.rick.jjk.bearer.Flung.wide(dev.rick.jjk.bearer.Flung.power(0.7)) + 0.8, "And so is the hole");
        h.succeed();
    }
}
