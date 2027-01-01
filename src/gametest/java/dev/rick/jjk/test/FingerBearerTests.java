package dev.rick.jjk.test;

import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.bearer.Route;
import dev.rick.jjk.config.JJKConfig;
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
}
